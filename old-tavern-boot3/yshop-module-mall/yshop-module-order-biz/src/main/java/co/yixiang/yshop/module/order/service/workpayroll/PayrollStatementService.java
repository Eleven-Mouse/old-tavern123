package co.yixiang.yshop.module.order.service.workpayroll;

import cn.hutool.crypto.digest.DigestUtil;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.util.json.JsonUtils;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.PayrollStatementVO.*;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.WorkPayrollRow;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.*;
import co.yixiang.yshop.module.order.dal.dataobject.socialreward.SocialRewardSubmissionDO;
import co.yixiang.yshop.module.order.dal.mysql.workpayroll.*;
import co.yixiang.yshop.module.order.dal.mysql.accounting.DineReportingMapper;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** 复用工时计算；冻结金额以快照为准，后续更正仅生成差额工资单。 */
@Service
@RequiredArgsConstructor
@Transactional(rollbackFor=Exception.class)
public class PayrollStatementService {
    private final PayrollStatementMapper statements;
    private final PayrollProfileMapper profiles;
    private final PayrollEntryMapper entries;
    private final WorkAttendanceService attendance;
    private final DineReportingMapper reporting;
    private final StaffShopScope scope;
    private final AdminUserApi users;
    private static final BusinessDayRule RULE = new BusinessDayRule("06:00");
    public record Detail(PayrollStatementDO statement, List<PayrollEntryDO> entries, BigDecimal paidAmount,
            BigDecimal periodOutstanding, long openIssues) {}
    public record Configuration(Long shopId, WorkPayrollPolicyDO policy) {}
    public record WorkspaceRow(PayrollStatementDO statement, BigDecimal paidAmount, long openIssues, boolean checked) {}
    private record Calculation(String snapshot, String fingerprint, BigDecimal base, BigDecimal tier,
            BigDecimal reward, List<SocialRewardSubmissionDO> rewards) {
        BigDecimal total() { return base.add(tier).add(reward); }
    }

    public Long employee() {
        scope.resolve(null);
        Long id = SecurityFrameworkUtils.getLoginUserId(); users.validateUser(id); return id;
    }

    @Transactional(readOnly=true)
    public Configuration configuration() {
        Long shop=scope.resolve(null); return new Configuration(shop,attendance.policy(shop));
    }

    @Transactional(readOnly=true)
    public List<PayrollProfileDO> profiles() {
        return profiles.selectList(new LambdaQueryWrapper<PayrollProfileDO>().eq(PayrollProfileDO::getShopId, scope.resolve(null))
                .orderByAsc(PayrollProfileDO::getEmployeeId, PayrollProfileDO::getEffectiveFrom));
    }

    public void addProfile(Profile req) {
        Long shop = scope.resolve(null); lock(shop); users.validateUser(req.employeeId());
        if (req.cupBonus() && !req.hourlyPay()) throw error("主调杯量奖金须同时配置工时工资");
        var current = profiles().stream().filter(p -> p.getEmployeeId().equals(req.employeeId())).toList();
        if (current.stream().anyMatch(p -> !req.effectiveFrom().isAfter(p.getEffectiveFrom())))
            throw error("资格生效日必须晚于该员工已有资格记录");
        if (list(req.employeeId()).stream().anyMatch(s -> "FROZEN".equals(s.getStatus())
                && !req.effectiveFrom().isAfter(YearMonth.parse(s.getMonth()).atEndOfMonth())))
            throw error("不能回刷已冻结期间的计薪资格");
        var row = new PayrollProfileDO(); row.setShopId(shop); row.setEmployeeId(req.employeeId());
        row.setEffectiveFrom(req.effectiveFrom()); row.setHourlyPay(req.hourlyPay()); row.setCupBonus(req.cupBonus()); row.setReason(req.reason());
        profiles.insert(row);
    }

    @Transactional(readOnly=true)
    public List<PayrollStatementDO> list(Long employee) {
        return statements.selectList(new LambdaQueryWrapper<PayrollStatementDO>().eq(PayrollStatementDO::getShopId, scope.resolve(null))
                .eq(employee != null, PayrollStatementDO::getEmployeeId, employee).orderByDesc(PayrollStatementDO::getId));
    }

    @Transactional(readOnly=true)
    public List<PayrollStatementDO> exportStatements(String month, Long employee) {
        return statements.selectList(new LambdaQueryWrapper<PayrollStatementDO>()
                .eq(PayrollStatementDO::getShopId, scope.resolve(null)).eq(PayrollStatementDO::getMonth, month)
                .eq(employee != null, PayrollStatementDO::getEmployeeId, employee)
                .orderByAsc(PayrollStatementDO::getEmployeeId, PayrollStatementDO::getRevision));
    }

    @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public List<WorkspaceRow> workspace(String month) {
        var rows=statements.selectList(new LambdaQueryWrapper<PayrollStatementDO>()
                .select(PayrollStatementDO.class,f -> !"snapshot".equals(f.getProperty()))
                .eq(PayrollStatementDO::getShopId,scope.resolve(null)).eq(month!=null,PayrollStatementDO::getMonth,month)
                .orderByDesc(PayrollStatementDO::getId));
        if (rows.isEmpty()) return List.of();
        var all=entries.selectList(new LambdaQueryWrapper<PayrollEntryDO>()
                .in(PayrollEntryDO::getStatementId,rows.stream().map(PayrollStatementDO::getId).toList()));
        var grouped=all.stream().collect(java.util.stream.Collectors.groupingBy(PayrollEntryDO::getStatementId));
        return rows.stream().map(row -> {
            var history=grouped.getOrDefault(row.getId(),List.of());
            long checked=history.stream().filter(e -> "CHECKED".equals(e.getAction())).mapToLong(PayrollEntryDO::getId).max().orElse(0);
            long changed=history.stream().filter(e -> List.of("GENERATE","SUBMIT","ISSUE").contains(e.getAction()))
                    .mapToLong(PayrollEntryDO::getId).max().orElse(0);
            return new WorkspaceRow(row,paid(history),openIssues(history),checked>changed);
        }).toList();
    }

    public PayrollStatementDO generate(Generate req) {
        Long shop = scope.resolve(null); lock(shop); users.validateUser(req.employeeId());
        var previous = period(req.employeeId(), req.month());
        if (previous.stream().anyMatch(s -> "REVIEW".equals(s.getStatus()))) throw error("该期间已有待核对工资单，请先退回或完成审核");
        var calc = calculate(shop, req.employeeId(), req.month());
        if (calc.total().signum() == 0 && previous.stream().anyMatch(s -> "FROZEN".equals(s.getStatus()))
                && calc.base().signum() == 0 && calc.tier().signum() == 0 && calc.reward().signum() == 0)
            throw error("该期间没有新的待结算金额");
        var row = previous.stream().filter(s -> "DRAFT".equals(s.getStatus())).findFirst().orElseGet(PayrollStatementDO::new);
        if (row.getId() == null) {
            row.setShopId(shop); row.setEmployeeId(req.employeeId()); row.setMonth(req.month());
            row.setRevision(previous.stream().mapToInt(PayrollStatementDO::getRevision).max().orElse(0)+1);
            row.setVersion(0); row.setStatus("DRAFT");
        } else row.setVersion(row.getVersion()+1);
        var user = users.getUser(req.employeeId()); row.setEmployeeName(user == null ? "员工"+req.employeeId() : user.getNickname());
        row.setFingerprint(calc.fingerprint()); row.setSnapshot(calc.snapshot()); row.setBaseAmount(calc.base()); row.setTierAmount(calc.tier());
        row.setRewardAmount(calc.reward()); row.setTotalAmount(calc.total()); row.setGeneratedBy(employee());
        if (row.getId() == null) statements.insert(row); else statements.updateById(row);
        audit(row.getId(), "GENERATE", "按当前来源生成工资或补差快照", null); return row;
    }

    @Transactional(readOnly=true)
    public Detail detail(Long id, boolean mine) {
        var row = require(id, mine); var history = history(id);
        return new Detail(row, history, paid(history), outstanding(row), openIssues(history));
    }

    public void transition(Long id, Action req, String action) {
        Long shop = scope.resolve(null); lock(shop); var row = require(id, false); version(row, req.version());
        if ("SUBMIT".equals(action)) {
            if (!"DRAFT".equals(row.getStatus())) throw error("仅草稿可提交核对");
            row.setStatus("REVIEW");
        } else if ("RETURN".equals(action)) {
            if (!"REVIEW".equals(row.getStatus())) throw error("仅待核对工资单可退回");
            row.setStatus("DRAFT");
        } else if ("APPROVE".equals(action)) {
            if (!"REVIEW".equals(row.getStatus()) || openIssues(history(id)) > 0) throw error("请先提交核对并处理全部异议");
            if (row.getEmployeeId().equals(employee())) throw new ServiceException(403,"不能审核自己的工资单");
            var calc = calculate(shop, row.getEmployeeId(), row.getMonth());
            if (!row.getFingerprint().equals(calc.fingerprint())) throw error("来源已变化，请退回并重新生成工资单");
            for (var reward : calc.rewards()) statements.claimReward(reward.getId(), id);
            row.setStatus("FROZEN"); row.setApprovedBy(employee());
        } else throw error("不支持的工资单操作");
        row.setVersion(row.getVersion()+1); statements.updateById(row); audit(id, action, req.reason(), null);
    }

    public void feedback(Long id, Action req, boolean issue) {
        Long shop = scope.resolve(null); lock(shop); var row = require(id, true); version(row,req.version());
        if (!List.of("REVIEW","FROZEN").contains(row.getStatus())) throw error("工资单尚未提交核对");
        audit(id, issue ? "ISSUE" : "CHECKED", req.reason(), null);
        row.setVersion(row.getVersion()+1); statements.updateById(row);
    }

    public void resolve(Long id, Long issueId, Action req) {
        Long shop=scope.resolve(null); lock(shop); var row=require(id,false); version(row,req.version());
        var issue=entries.selectById(issueId);
        if (issue==null || !id.equals(issue.getStatementId()) || !"ISSUE".equals(issue.getAction())) throw error("异议不存在");
        if (history(id).stream().anyMatch(e -> issueId.equals(e.getReversedEntryId()))) return;
        audit(id,"RESOLVE",req.reason(),issueId); row.setVersion(row.getVersion()+1); statements.updateById(row);
    }

    public void pay(Long id, Payment req) {
        Long shop=scope.resolve(null); lock(shop); var row=require(id,false);
        var old = entries.selectOne(PayrollEntryDO::getRequestId,req.requestId());
        if (old!=null) {
            if (!id.equals(old.getStatementId()) || !"PAY".equals(old.getAction()) || req.amount().compareTo(old.getAmount())!=0
                    || !req.paidDate().equals(old.getPaidDate()) || !req.reference().equals(old.getReference()) || !req.reason().equals(old.getReason()))
                throw error("请求编号已用于其他发放记录");
            return;
        }
        if (!"FROZEN".equals(row.getStatus()) || req.paidDate().isAfter(LocalDate.now())) throw error("仅已冻结工资单可登记实际发放");
        if (openIssues(history(id))>0) throw error("请先处理工资异议");
        if (req.amount().compareTo(row.getTotalAmount().subtract(paid(history(id))))>0 || req.amount().compareTo(outstanding(row))>0)
            throw error("发放金额超过工资单或该期间待发金额");
        var e = entry(id,"PAY",req.reason()); e.setAmount(req.amount()); e.setPaidDate(req.paidDate());
        e.setReference(req.reference()); e.setRequestId(req.requestId()); entries.insert(e);
    }

    public void reverse(Long id, Long paymentId, Reverse req) {
        Long shop=scope.resolve(null); lock(shop); require(id,false);
        var old=entries.selectOne(PayrollEntryDO::getRequestId,req.requestId());
        if (old!=null) {
            if (!id.equals(old.getStatementId()) || !paymentId.equals(old.getReversedEntryId()) || !"REVERSE".equals(old.getAction())
                    || !req.reason().equals(old.getReason())) throw error("请求编号已用于其他冲正记录");
            return;
        }
        var payment=entries.selectById(paymentId);
        if (payment==null || !id.equals(payment.getStatementId()) || !"PAY".equals(payment.getAction())) throw error("发放记录不存在");
        if (history(id).stream().anyMatch(e -> paymentId.equals(e.getReversedEntryId()))) throw error("该发放记录已冲正");
        var e=entry(id,"REVERSE",req.reason()); e.setAmount(payment.getAmount().negate()); e.setReversedEntryId(paymentId);
        e.setRequestId(req.requestId()); entries.insert(e);
    }

    public String resolvePaymentRequest(Long id, Reverse req) {
        Long shop=scope.resolve(null); lock(shop); require(id,false);
        var old=entries.selectOne(PayrollEntryDO::getRequestId,req.requestId());
        if (old!=null) {
            if (!id.equals(old.getStatementId()) || !List.of("PAY","CANCEL_PAY").contains(old.getAction())) throw error("请求编号已用于其他操作");
            return old.getAction();
        }
        // 同一把锁下留下终止标记，阻止迟到的原发放请求再次入账。
        var e=entry(id,"CANCEL_PAY",req.reason()); e.setRequestId(req.requestId()); entries.insert(e); return "CANCEL_PAY";
    }

    private Calculation calculate(Long shop,Long employee,String month) {
        var ym=YearMonth.parse(month); var start=ym.atDay(1);
        var end=ym.atEndOfMonth().isBefore(RULE.dateOf(LocalDateTime.now())) ? ym.atEndOfMonth() : RULE.dateOf(LocalDateTime.now()).minusDays(1);
        if (end.isBefore(start)) throw error("请选择至少已有一个完整营业日的月份");
        if (statements.unfinishedShifts(shop,employee,RULE.startsAt(end.plusDays(1)))>0)
            throw error("该计薪期间存在尚未结束的班次，请先核对上下班记录，不能按零工时结算");
        var policy=attendance.policy(shop); var query=new ReportQueryVO(); query.setShopId(shop); query.setStartDate(start); query.setEndDate(end);
        var work=attendance.list(query).stream().filter(a -> employee.equals(a.getEmployeeId())).sorted(Comparator.comparing(WorkAttendanceDO::getId)).toList();
        var events=reporting.output(shop,start,end).stream().filter(e -> employee.equals(e.getMakerId())
                && !e.getCompletedTime().isBefore(policy.getEffectiveFrom())).toList();
        if (events.stream().anyMatch(e -> !"06:00".equals(e.getDayStart())))
            throw error("存在营业日分界待核对的出品，请先处理");
        var standards=profiles().stream().filter(p -> employee.equals(p.getEmployeeId()) && !p.getEffectiveFrom().isAfter(end)).toList();
        if (standards.isEmpty()) throw error("请先配置员工工时工资和主调奖金资格");
        var daily=WorkPayrollCalculator.daily(work,events,start,end,policy.getEffectiveFrom());
        for (var day:daily) {
            var p=standards.stream().filter(s -> !s.getEffectiveFrom().isAfter(day.getStatDate()))
                    .max(Comparator.comparing(PayrollProfileDO::getEffectiveFrom)).orElseThrow(() -> error("部分营业日缺少计薪资格"));
            if (p.getHourlyPay() && day.getBaseAmount()==null) throw error("实际出勤未完整确认，不能按零元结算");
            if (!p.getHourlyPay() && (day.getWorkedSeconds()>0 || day.getPendingRecords()>0)) throw error("已有出勤与仅奖励资格不一致，请核对");
            if (!p.getHourlyPay()) day.setBaseAmount(BigDecimal.ZERO);
            if (!p.getCupBonus()) day.setTierAmount(BigDecimal.ZERO);
            day.setTotalAmount(day.getBaseAmount().add(day.getTierAmount()));
        }
        var frozen=period(employee,month).stream().filter(s -> "FROZEN".equals(s.getStatus())).toList();
        BigDecimal base=daily.stream().map(WorkPayrollRow::getBaseAmount).reduce(BigDecimal.ZERO,BigDecimal::add)
                .subtract(frozen.stream().map(PayrollStatementDO::getBaseAmount).reduce(BigDecimal.ZERO,BigDecimal::add));
        BigDecimal tier=daily.stream().map(WorkPayrollRow::getTierAmount).reduce(BigDecimal.ZERO,BigDecimal::add)
                .subtract(frozen.stream().map(PayrollStatementDO::getTierAmount).reduce(BigDecimal.ZERO,BigDecimal::add));
        var rewards=statements.unpaidRewards(shop,employee,end);
        BigDecimal reward=rewards.stream().map(SocialRewardSubmissionDO::getRewardAmount).reduce(BigDecimal.ZERO,BigDecimal::add);
        var snapshot=new LinkedHashMap<String,Object>(); snapshot.put("ruleVersion","HOURLY_06_30_60_100_UNCAPPED_V1");
        snapshot.put("cutoff",end.toString()); snapshot.put("attendance",work); snapshot.put("production",events);
        snapshot.put("profiles",standards); snapshot.put("daily",daily); snapshot.put("rewards",rewards);
        snapshot.put("previousStatements",frozen.stream().map(PayrollStatementDO::getId).toList());
        snapshot.put("baseDelta",base); snapshot.put("tierDelta",tier); snapshot.put("rewardAmount",reward);
        snapshot.put("commission","消费提成规则未定，未纳入");
        String json=JsonUtils.toJsonString(snapshot);
        return new Calculation(json,DigestUtil.sha256Hex(json),base,tier,reward,rewards);
    }

    private void lock(Long shop) { if (statements.lockPolicy(shop)==null) throw error("请先启用新版工资并配置时薪"); }
    private List<PayrollStatementDO> period(Long employee,String month) { return list(employee).stream().filter(s -> month.equals(s.getMonth())).toList(); }
    private PayrollStatementDO require(Long id,boolean mine) {
        Long shop=scope.resolve(null); var row=statements.selectById(id);
        if (row==null || !shop.equals(row.getShopId())) throw new ServiceException(404,"工资单不存在");
        if (mine && !row.getEmployeeId().equals(employee())) throw new ServiceException(403,"只能查看本人薪酬");
        if (mine && "DRAFT".equals(row.getStatus())) throw new ServiceException(404,"工资单尚未提交核对");
        return row;
    }
    private List<PayrollEntryDO> history(Long id) { return entries.selectList(new LambdaQueryWrapper<PayrollEntryDO>()
            .eq(PayrollEntryDO::getStatementId,id).orderByAsc(PayrollEntryDO::getId)); }
    static BigDecimal paid(List<PayrollEntryDO> history) { return history.stream().filter(e -> List.of("PAY","REVERSE").contains(e.getAction()))
            .map(PayrollEntryDO::getAmount).reduce(BigDecimal.ZERO,BigDecimal::add); }
    static long openIssues(List<PayrollEntryDO> history) { return history.stream().filter(e -> "ISSUE".equals(e.getAction())
            && history.stream().noneMatch(r -> "RESOLVE".equals(r.getAction()) && e.getId().equals(r.getReversedEntryId()))).count(); }
    private BigDecimal outstanding(PayrollStatementDO row) {
        var frozen=period(row.getEmployeeId(),row.getMonth()).stream().filter(s -> "FROZEN".equals(s.getStatus())).toList();
        return frozen.stream().map(s -> s.getTotalAmount().subtract(paid(history(s.getId())))).reduce(BigDecimal.ZERO,BigDecimal::add);
    }
    private void version(PayrollStatementDO row,Integer version) { if (!row.getVersion().equals(version)) throw error("工资单已变化，请刷新"); }
    private PayrollEntryDO entry(Long id,String action,String reason) { var e=new PayrollEntryDO(); e.setStatementId(id); e.setOperatorId(employee()); e.setAction(action); e.setReason(reason); return e; }
    private void audit(Long id,String action,String reason,Long reference) { var e=entry(id,action,reason); e.setReversedEntryId(reference); entries.insert(e); }
    private static ServiceException error(String message) { return new ServiceException(409,message); }
}
