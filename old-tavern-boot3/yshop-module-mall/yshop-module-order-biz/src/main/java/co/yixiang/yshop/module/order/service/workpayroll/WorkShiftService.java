package co.yixiang.yshop.module.order.service.workpayroll;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.*;
import co.yixiang.yshop.module.order.dal.mysql.workpayroll.*;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/** 上下班只使用服务端时间，进行中的班次不进入工资事实。 */
@Service
@RequiredArgsConstructor
@Transactional(rollbackFor=Exception.class)
public class WorkShiftService {
    private final WorkShiftMapper shifts;
    private final WorkPayrollPolicyMapper policies;
    private final WorkHourlyRateMapper rates;
    private final WorkAttendanceService attendance;
    private final AdminUserApi users;
    private final StaffShopScope scope;
    Clock clock = Clock.systemDefaultZone();

    @Transactional(readOnly=true)
    public List<WorkShiftDO> active() {
        return shifts.selectList(new LambdaQueryWrapper<WorkShiftDO>().eq(WorkShiftDO::getShopId, scope.resolve(null))
                .eq(WorkShiftDO::getActiveSlot, 1).orderByAsc(WorkShiftDO::getStartTime));
    }

    public WorkShiftDO start(Long employee, String requestId) {
        Long shop=scope.resolve(null); var policy=lock(shop);
        var previous=shifts.selectOne(WorkShiftDO::getStartRequestId, requestId);
        if (previous!=null) {
            if (!shop.equals(previous.getShopId()) || !employee.equals(previous.getEmployeeId()))
                throw new ServiceException(409,"登记编号已被使用，请核对原请求");
            return previous;
        }
        users.validateUser(employee);
        if (shifts.selectCount(new LambdaQueryWrapper<WorkShiftDO>().eq(WorkShiftDO::getEmployeeId,employee)
                .eq(WorkShiftDO::getActiveSlot,1))>0) throw new ServiceException(409,"该员工尚未记录下班，请刷新在岗列表");
        var now=LocalDateTime.now(clock).withNano(0);
        if (now.isBefore(policy.getEffectiveFrom())) throw new ServiceException(400,"尚未到工资规则生效时间");
        var standards=rates.selectList(new LambdaQueryWrapper<WorkHourlyRateDO>().eq(WorkHourlyRateDO::getShopId,shop)
                .eq(WorkHourlyRateDO::getEmployeeId,employee).le(WorkHourlyRateDO::getEffectiveFrom,now)
                .orderByDesc(WorkHourlyRateDO::getEffectiveFrom).last("LIMIT 1"));
        if (standards.isEmpty()) throw new ServiceException(400,"请先设置该员工当前有效的时薪");
        var rate=standards.get(0); var row=new WorkShiftDO();
        row.setShopId(shop); row.setEmployeeId(employee); row.setStartTime(now);
        row.setRateId(rate.getId()); row.setHourlyRate(rate.getHourlyRate());
        row.setStartedBy(SecurityFrameworkUtils.getLoginUserId()); row.setStartRequestId(requestId);
        row.setActiveSlot(1); row.setVersion(0); shifts.insert(row); return row;
    }

    public WorkShiftDO finish(Long id, Integer expectedVersion) {
        Long shop=scope.resolve(null); lock(shop);
        var row=shifts.selectById(id);
        if (row==null || !shop.equals(row.getShopId())) throw new ServiceException(404,"在岗记录不存在");
        if (row.getAttendanceId()!=null) return row;
        if (!java.util.Objects.equals(expectedVersion,row.getVersion())) throw new ServiceException(409,"在岗记录已变化，请刷新");
        var now=LocalDateTime.now(clock).withNano(0);
        var completed=attendance.completeShift(row,now);
        row.setEndTime(now); row.setAttendanceId(completed.getId()); row.setActiveSlot(null);
        row.setFinishedBy(SecurityFrameworkUtils.getLoginUserId()); row.setVersion(row.getVersion()+1);
        if (shifts.update(row,new LambdaUpdateWrapper<WorkShiftDO>().eq(WorkShiftDO::getId,id)
                .eq(WorkShiftDO::getVersion,expectedVersion).set(WorkShiftDO::getActiveSlot,null))!=1)
            throw new ServiceException(409,"在岗记录已变化，请刷新");
        return row;
    }

    private WorkPayrollPolicyDO lock(Long shop) {
        var row=policies.selectOne(new LambdaQueryWrapper<WorkPayrollPolicyDO>().eq(WorkPayrollPolicyDO::getShopId,shop).last("FOR UPDATE"));
        if (row==null) throw new ServiceException(400,"请先启用新版工资");
        return row;
    }
}
