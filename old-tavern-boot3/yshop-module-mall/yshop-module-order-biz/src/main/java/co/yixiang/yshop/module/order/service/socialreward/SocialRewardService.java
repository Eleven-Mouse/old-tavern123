package co.yixiang.yshop.module.order.service.socialreward;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.infra.api.file.FileApi;
import co.yixiang.yshop.module.order.controller.admin.socialreward.SocialRewardVO.*;
import co.yixiang.yshop.module.order.dal.dataobject.socialreward.*;
import co.yixiang.yshop.module.order.dal.mysql.socialreward.*;
import co.yixiang.yshop.module.order.service.accounting.DineSalesReportService;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(rollbackFor=Exception.class)
public class SocialRewardService {
    private final SocialRewardActivityMapper activities;
    private final SocialRewardEvidenceMapper evidence;
    private final SocialRewardSubmissionMapper submissions;
    private final FileApi files;
    private final AdminUserApi employees;
    private final StaffShopScope staffScope;
    private static final BusinessDayRule RULE = new BusinessDayRule("06:00");
    public record Evidence(Long id, String fileUrl) {}
    public record Detail(SocialRewardSubmissionDO submission, String fileUrl) {}
    public record Report(List<Summary> employees, List<SocialRewardSubmissionDO> lines) {}

    public List<SocialRewardActivityDO> activities(Long requestedShop, boolean availableOnly) {
        Long shop = scope(requestedShop);
        var query = new LambdaQueryWrapper<SocialRewardActivityDO>().eq(SocialRewardActivityDO::getShopId,shop);
        if (availableOnly) {
            LocalDate day = RULE.dateOf(LocalDateTime.now());
            query.eq(SocialRewardActivityDO::getEnabled,true).le(SocialRewardActivityDO::getStartDate,day).ge(SocialRewardActivityDO::getEndDate,day);
        }
        return activities.selectList(query.orderByDesc(SocialRewardActivityDO::getId));
    }

    public Long save(ActivityRequest req) {
        Long shop = scope(req.shopId());
        if (req.startDate().isAfter(req.endDate())) throw error(400,"活动营业日范围顺序错误");
        SocialRewardActivityDO row;
        if (req.id()==null) { row = new SocialRewardActivityDO(); row.setShopId(shop); row.setVersion(0); }
        else {
            row = lockActivity(req.id()); requireShop(row.getShopId(),shop);
            if (!Objects.equals(row.getVersion(),req.expectedVersion())) throw error(409,"活动已更新，请刷新后修改");
            row.setVersion(row.getVersion()+1);
        }
        row.setTitle(req.title().trim()); row.setRequirements(req.requirements().trim()); row.setRewardAmount(req.rewardAmount());
        row.setStartDate(req.startDate()); row.setEndDate(req.endDate()); row.setEnabled(req.enabled());
        if (req.id()==null) activities.insert(row); else activities.updateById(row);
        return row.getId();
    }

    public Evidence upload(Long requestedShop, MultipartFile file) throws Exception {
        Long shop = scope(requestedShop), employee = employee();
        if (file==null || file.isEmpty() || file.getSize()>5*1024*1024) throw error(400,"请选择不超过5MB的PNG/JPEG截图");
        byte[] bytes = file.getBytes(); String format;
        try (var stream = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw error(400,"截图必须是有效PNG/JPEG图片");
            var reader = readers.next();
            try {
                reader.setInput(stream); format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!Set.of("png","jpeg","jpg").contains(format) || (long)reader.getWidth(0)*reader.getHeight(0)>20_000_000)
                    throw error(400,"截图格式不支持或图片尺寸过大");
                if (reader.read(0)==null) throw error(400,"图片内容无效");
            } finally { reader.dispose(); }
        } catch (ServiceException ex) { throw ex; }
        catch (Exception ex) { throw error(400,"图片内容损坏，请重新选择"); }
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        var existing = evidence.selectList(new LambdaQueryWrapper<SocialRewardEvidenceDO>()
                .eq(SocialRewardEvidenceDO::getShopId,shop).eq(SocialRewardEvidenceDO::getEmployeeId,employee)
                .eq(SocialRewardEvidenceDO::getContentHash,hash));
        if (!existing.isEmpty()) return new Evidence(existing.get(0).getId(),existing.get(0).getFileUrl());
        String name = UUID.randomUUID()+ ("png".equals(format)?".png":".jpg");
        String url = files.createFile(name,"social-reward/"+name,bytes);
        var row = new SocialRewardEvidenceDO(); row.setShopId(shop); row.setEmployeeId(employee); row.setContentHash(hash); row.setFileUrl(url);
        evidence.insert(row); return new Evidence(row.getId(),url);
    }

    public Long submit(SubmitRequest req) {
        // 活动行锁使同员工当天的提交、审核及活动改价串行，金额快照和名额检查一致。
        var activity = lockActivity(req.activityId()); Long shop = scope(activity.getShopId()), employee = employee();
        LocalDate day = RULE.dateOf(LocalDateTime.now());
        if (!Boolean.TRUE.equals(activity.getEnabled()) || day.isBefore(activity.getStartDate()) || day.isAfter(activity.getEndDate()))
            throw error(400,"活动未开放或已结束");
        var proof = evidence.selectById(req.evidenceId());
        if (proof==null || !shop.equals(proof.getShopId()) || !employee.equals(proof.getEmployeeId())) throw error(403,"只能提交本人上传的截图");
        var occupied = submissions.selectList(new LambdaQueryWrapper<SocialRewardSubmissionDO>()
                .eq(SocialRewardSubmissionDO::getActivityId,activity.getId()).eq(SocialRewardSubmissionDO::getEmployeeId,employee)
                .in(SocialRewardSubmissionDO::getStatus,List.of(0,1)).last("FOR UPDATE"));
        if (occupied.stream().anyMatch(r -> day.equals(r.getBusinessDate()))) throw error(409,"本营业日已提交或获奖，请先查看记录");
        if (occupied.stream().anyMatch(r -> proof.getContentHash().equals(r.getContentHash()))) throw error(409,"该截图已用于此活动，不能重复计奖");
        var row = new SocialRewardSubmissionDO(); row.setShopId(shop); row.setActivityId(activity.getId()); row.setEmployeeId(employee);
        row.setEvidenceId(proof.getId()); row.setContentHash(proof.getContentHash()); row.setActivityTitle(activity.getTitle());
        row.setRequirements(activity.getRequirements()); row.setRewardAmount(activity.getRewardAmount()); row.setBusinessDate(day);
        row.setNote(req.note()); row.setStatus(0); submissions.insert(row); return row.getId();
    }

    public void review(Long id, ReviewRequest req) {
        Long shop = scope(req.shopId()), reviewer = employee();
        var first = submissions.selectById(id);
        if (first==null) throw error(404,"提交记录不存在");
        requireShop(first.getShopId(),shop); lockActivity(first.getActivityId());
        var row = submissions.selectOne(new LambdaQueryWrapper<SocialRewardSubmissionDO>().eq(SocialRewardSubmissionDO::getId,id).last("FOR UPDATE"));
        if (reviewer.equals(row.getEmployeeId())) throw error(403,"不能审核自己的提交");
        int target = Boolean.TRUE.equals(req.approved())?1:2;
        if (row.getStatus()!=0) {
            if (row.getStatus()==target) return;
            throw error(409,"已完成审核，不能覆盖原结论");
        }
        if (target==2 && (req.reason()==null || req.reason().isBlank())) throw error(400,"驳回请填写原因");
        row.setStatus(target); row.setReviewerId(reviewer); row.setReviewTime(LocalDateTime.now()); row.setReviewReason(req.reason());
        submissions.updateById(row);
    }

    @Transactional(readOnly=true)
    public List<SocialRewardSubmissionDO> list(Query query, boolean mine) {
        Long shop = scope(query.getShopId());
        if (!query.isDateRangeValid()) throw error(400,"营业日范围必须完整、顺序正确且不超过366天");
        if (query.getProductId()!=null || query.getCategoryId()!=null || query.getTableId()!=null || query.getServerId()!=null)
            throw error(400,"社媒奖励仅支持门店、营业日、员工、活动和状态筛选");
        Long employee = mine ? employee() : query.getEmployeeId();
        if (mine && query.getEmployeeId()!=null && !employee.equals(query.getEmployeeId())) throw error(403,"只能查询本人的提交");
        var dates = DineSalesReportService.range(query,RULE);
        return submissions.selectList(new LambdaQueryWrapper<SocialRewardSubmissionDO>()
                .eq(SocialRewardSubmissionDO::getShopId,shop).eq(employee!=null,SocialRewardSubmissionDO::getEmployeeId,employee)
                .eq(query.getActivityId()!=null,SocialRewardSubmissionDO::getActivityId,query.getActivityId())
                .eq(query.getStatus()!=null,SocialRewardSubmissionDO::getStatus,query.getStatus())
                .ge(SocialRewardSubmissionDO::getBusinessDate,dates[0]).le(SocialRewardSubmissionDO::getBusinessDate,dates[1])
                .orderByDesc(SocialRewardSubmissionDO::getId));
    }

    @Transactional(readOnly=true)
    public Detail detail(Long id, Long requestedShop, boolean mine) {
        Long shop = scope(requestedShop); var row = submissions.selectById(id);
        if (row==null) throw error(404,"提交记录不存在"); requireShop(row.getShopId(),shop);
        if (mine && !employee().equals(row.getEmployeeId())) throw error(403,"只能查看本人的截图");
        var proof = evidence.selectById(row.getEvidenceId());
        return new Detail(row,proof==null?null:proof.getFileUrl());
    }

    @Transactional(readOnly=true)
    public Report report(Query query) {
        var lines = list(query,false); Map<Long,Summary> grouped = new TreeMap<>();
        for (var line : lines) {
            var row = grouped.computeIfAbsent(line.getEmployeeId(),key -> { var s=new Summary(); s.setEmployeeId(key); s.setRewardAmount(BigDecimal.ZERO); return s; });
            if (line.getStatus()==0) row.setPendingCount(row.getPendingCount()+1);
            else if (line.getStatus()==1) { row.setApprovedCount(row.getApprovedCount()+1); row.setRewardAmount(row.getRewardAmount().add(line.getRewardAmount())); }
            else row.setRejectedCount(row.getRejectedCount()+1);
        }
        return new Report(new ArrayList<>(grouped.values()),lines);
    }

    private Long scope(Long shop) { return staffScope.resolve(shop); }
    private Long employee() { Long id = SecurityFrameworkUtils.getLoginUserId(); employees.validateUser(id); return id; }
    private SocialRewardActivityDO lockActivity(Long id) {
        var row = activities.selectOne(new LambdaQueryWrapper<SocialRewardActivityDO>().eq(SocialRewardActivityDO::getId,id).last("FOR UPDATE"));
        if (row==null) throw error(404,"活动不存在"); return row;
    }
    private void requireShop(Long actual, Long allowed) { if (!allowed.equals(actual)) throw error(403,"不能操作其他门店的数据"); }
    private ServiceException error(int code, String message) { return new ServiceException(code,message); }
}
