package co.yixiang.yshop.module.order.service.workpayroll;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.util.json.JsonUtils;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.WorkPayrollVO.*;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.*;
import co.yixiang.yshop.module.order.dal.mysql.workpayroll.*;
import co.yixiang.yshop.module.order.service.accounting.DineSalesReportService;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;

/** 管理员登记实际出勤，确认后才计薪；不采集员工定位。 */
@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class WorkAttendanceService {
    private final WorkPayrollPolicyMapper policies;
    private final WorkHourlyRateMapper rates;
    private final WorkAttendanceMapper attendance;
    private final WorkAttendanceAuditMapper audits;
    private final AdminUserApi users;
    private final StaffShopScope staffScope;

    @Transactional(readOnly = true)
    public WorkPayrollPolicyDO policy(Long requestedShop) {
        Long shop = staffScope.resolve(requestedShop);
        return policies.selectOne(WorkPayrollPolicyDO::getShopId, shop);
    }

    public WorkPayrollPolicyDO activate(Long requestedShop) {
        Long shop = staffScope.resolve(requestedShop);
        var current = policies.selectOne(WorkPayrollPolicyDO::getShopId, shop);
        if (current != null) return current;
        var row = new WorkPayrollPolicyDO();
        row.setShopId(shop); row.setEffectiveFrom(LocalDateTime.now().withNano(0));
        policies.insert(row);
        return row;
    }

    private WorkPayrollPolicyDO lockPolicy(Long shop) {
        var row = policies.selectOne(new LambdaQueryWrapper<WorkPayrollPolicyDO>()
                .eq(WorkPayrollPolicyDO::getShopId, shop).last("FOR UPDATE"));
        if (row == null) throw new ServiceException(400, "请先启用新版工资，历史不自动重算");
        return row;
    }

    @Transactional(readOnly = true)
    public List<WorkHourlyRateDO> rates(Long requestedShop) {
        Long shop = staffScope.resolve(requestedShop);
        return rates.selectList(new LambdaQueryWrapper<WorkHourlyRateDO>()
                .eq(WorkHourlyRateDO::getShopId, shop).orderByDesc(WorkHourlyRateDO::getEffectiveFrom));
    }

    public void addRate(RateRequest req) {
        Long shop = staffScope.resolve(req.shopId());
        var policy = lockPolicy(shop);
        users.validateUser(req.employeeId());
        if (req.effectiveFrom().isBefore(policy.getEffectiveFrom()))
            throw new ServiceException(400, "时薪不能早于新版生效时间");
        var latest = rates.selectList(new LambdaQueryWrapper<WorkHourlyRateDO>()
                .eq(WorkHourlyRateDO::getShopId, shop).eq(WorkHourlyRateDO::getEmployeeId, req.employeeId())
                .orderByDesc(WorkHourlyRateDO::getEffectiveFrom).last("LIMIT 1"));
        if (!latest.isEmpty() && !req.effectiveFrom().isAfter(latest.get(0).getEffectiveFrom()))
            throw new ServiceException(400, "调薪生效时间必须晚于已有时薪记录");
        if (attendance.selectCount(new LambdaQueryWrapper<WorkAttendanceDO>()
                .eq(WorkAttendanceDO::getShopId, shop).eq(WorkAttendanceDO::getEmployeeId, req.employeeId())
                .ge(WorkAttendanceDO::getStartTime, req.effectiveFrom())) > 0)
            throw new ServiceException(409, "该时间之后已有出勤，请使用后续生效时间，不能回刷历史时薪");
        var row = new WorkHourlyRateDO(); row.setShopId(shop); row.setEmployeeId(req.employeeId());
        row.setEffectiveFrom(req.effectiveFrom()); row.setHourlyRate(req.hourlyRate()); rates.insert(row);
    }

    @Transactional(readOnly = true)
    public List<WorkAttendanceDO> list(ReportQueryVO query) {
        Long shop = staffScope.resolve(query.getShopId());
        var rule = new BusinessDayRule("06:00"); var range = DineSalesReportService.range(query, rule);
        return attendance.selectList(new LambdaQueryWrapper<WorkAttendanceDO>()
                .eq(WorkAttendanceDO::getShopId, shop).lt(WorkAttendanceDO::getStartTime, rule.startsAt(range[1].plusDays(1)))
                .gt(WorkAttendanceDO::getEndTime, rule.startsAt(range[0])).orderByDesc(WorkAttendanceDO::getStartTime));
    }

    public WorkAttendanceDO save(AttendanceRequest req) {
        Long shop = staffScope.resolve(req.shopId()); var policy = lockPolicy(shop);
        users.validateUser(req.employeeId());
        if (!req.endTime().isAfter(req.startTime()) || req.endTime().isAfter(LocalDateTime.now())
                || req.startTime().isBefore(policy.getEffectiveFrom()))
            throw new ServiceException(400, "请登记新版生效后已实际完成的上下班时间");
        var rate = rates.selectList(new LambdaQueryWrapper<WorkHourlyRateDO>()
                .eq(WorkHourlyRateDO::getShopId, shop).eq(WorkHourlyRateDO::getEmployeeId, req.employeeId())
                .le(WorkHourlyRateDO::getEffectiveFrom, req.startTime())
                .orderByDesc(WorkHourlyRateDO::getEffectiveFrom).last("LIMIT 1"));
        if (rate.isEmpty()) throw new ServiceException(400, "实际上班时间没有有效时薪，请先配置时薪");
        var row = new WorkAttendanceDO(); String before = null;
        if (req.id() != null) {
            row = attendance.selectById(req.id());
            if (row == null || !shop.equals(row.getShopId())) throw new ServiceException(404, "出勤记录不存在");
            if (!java.util.Objects.equals(row.getVersion(), req.expectedVersion()))
                throw new ServiceException(409, "出勤记录已变化，请刷新");
            before = JsonUtils.toJsonString(row);
        }
        long overlap = attendance.selectCount(new LambdaQueryWrapper<WorkAttendanceDO>()
                .eq(WorkAttendanceDO::getEmployeeId, req.employeeId())
                .ne(req.id() != null, WorkAttendanceDO::getId, req.id())
                .lt(WorkAttendanceDO::getStartTime, req.endTime()).gt(WorkAttendanceDO::getEndTime, req.startTime()));
        if (overlap > 0) throw new ServiceException(409, "该员工已有重叠出勤记录，请核对");
        row.setShopId(shop); row.setEmployeeId(req.employeeId()); row.setStartTime(req.startTime()); row.setEndTime(req.endTime());
        row.setRateId(rate.get(0).getId()); row.setHourlyRate(rate.get(0).getHourlyRate());
        row.setStatus(0); row.setReason(req.reason()); row.setConfirmedBy(null);
        row.setVersion(req.id() == null ? 0 : row.getVersion() + 1);
        if (req.id() == null) attendance.insert(row);
        else if (attendance.update(row, new LambdaUpdateWrapper<WorkAttendanceDO>().eq(WorkAttendanceDO::getId, row.getId())
                .eq(WorkAttendanceDO::getVersion, req.expectedVersion()).set(WorkAttendanceDO::getConfirmedBy, null)) != 1)
            throw new ServiceException(409, "出勤记录已变化，请刷新");
        audit(row, before, "SAVE_DRAFT", req.reason());
        return row;
    }

    public WorkAttendanceDO completeShift(WorkShiftDO shift, LocalDateTime end) {
        Long shop=staffScope.resolve(shift.getShopId()); var policy=lockPolicy(shop);
        if (!end.isAfter(shift.getStartTime()) || shift.getStartTime().isBefore(policy.getEffectiveFrom()))
            throw new ServiceException(400,"下班时间必须晚于上班时间，请稍后再记录");
        long overlap=attendance.selectCount(new LambdaQueryWrapper<WorkAttendanceDO>()
                .eq(WorkAttendanceDO::getEmployeeId,shift.getEmployeeId())
                .lt(WorkAttendanceDO::getStartTime,end).gt(WorkAttendanceDO::getEndTime,shift.getStartTime()));
        if (overlap>0) throw new ServiceException(409,"已有重叠出勤记录，请先核对，不能重复计薪");
        var row=new WorkAttendanceDO(); row.setShopId(shop); row.setEmployeeId(shift.getEmployeeId());
        row.setStartTime(shift.getStartTime()); row.setEndTime(end);
        row.setRateId(shift.getRateId()); row.setHourlyRate(shift.getHourlyRate());
        row.setStatus(0); row.setVersion(0); row.setReason("管理员实时上下班登记");
        attendance.insert(row); audit(row,null,"SHIFT_COMPLETED",row.getReason()); return row;
    }

    public void confirm(Long id, ConfirmRequest req) {
        Long shop = staffScope.resolve(req.shopId()); lockPolicy(shop);
        var row = attendance.selectById(id);
        if (row == null || !shop.equals(row.getShopId())) throw new ServiceException(404, "出勤记录不存在");
        if (row.getStatus() == 1 && row.getVersion() == req.expectedVersion() + 1) return;
        if (row.getStatus() != 0 || !row.getVersion().equals(req.expectedVersion()))
            throw new ServiceException(409, "出勤记录已变化，请刷新");
        String before = JsonUtils.toJsonString(row);
        row.setStatus(1); row.setConfirmedBy(SecurityFrameworkUtils.getLoginUserId()); row.setVersion(row.getVersion() + 1);
        attendance.updateById(row); audit(row, before, "CONFIRM", row.getReason());
    }

    @Transactional(readOnly = true)
    public List<WorkAttendanceAuditDO> history(Long id, Long requestedShop) {
        Long shop = staffScope.resolve(requestedShop);
        return audits.selectList(new LambdaQueryWrapper<WorkAttendanceAuditDO>()
                .eq(WorkAttendanceAuditDO::getShopId, shop).eq(WorkAttendanceAuditDO::getAttendanceId, id)
                .orderByAsc(WorkAttendanceAuditDO::getId));
    }

    private void audit(WorkAttendanceDO row, String before, String action, String reason) {
        var audit = new WorkAttendanceAuditDO(); audit.setShopId(row.getShopId()); audit.setAttendanceId(row.getId());
        audit.setOperatorId(SecurityFrameworkUtils.getLoginUserId()); audit.setAction(action); audit.setReason(reason);
        audit.setBeforeData(before); audit.setAfterData(JsonUtils.toJsonString(row)); audits.insert(audit);
    }
}
