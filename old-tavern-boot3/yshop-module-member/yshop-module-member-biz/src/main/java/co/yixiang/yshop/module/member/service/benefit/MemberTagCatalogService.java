package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.member.controller.admin.benefit.MemberTagController;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.*;
import co.yixiang.yshop.module.member.dal.dataobject.operation.*;
import co.yixiang.yshop.module.member.dal.mysql.benefit.*;
import co.yixiang.yshop.module.member.dal.mysql.operation.*;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class MemberTagCatalogService {
    @Resource private MemberTagDefinitionMapper definitions;
    @Resource private MemberTagDefinitionLogMapper definitionLogs;
    @Resource private MemberTagMapper tags;
    @Resource private MemberQualificationMapper qualifications;
    @Resource private MemberOperationMapper operations;
    @Resource private MemberPointService points;
    @Resource private com.fasterxml.jackson.databind.ObjectMapper json;

    public List<MemberTagDefinitionDO> list() {
        return definitions.selectList(new LambdaQueryWrapper<MemberTagDefinitionDO>()
                .orderByDesc(MemberTagDefinitionDO::getEnabled).orderByAsc(MemberTagDefinitionDO::getId));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(MemberTagController.Save req, Long operatorId) {
        var definition = req.id() == null ? new MemberTagDefinitionDO() : lockDefinition(req.id());
        String beforePayload = cn.hutool.json.JSONUtil.toJsonStr(definition);
        if (req.id() != null && !req.version().equals(definition.getVersion())) throw fail("标签已变化，请刷新后重试");
        // 已使用标签的可见范围不直接修改，避免将历史店内标签批量公开。
        if (req.id() != null && !req.customerVisible().equals(definition.getCustomerVisible())
                && tags.selectCount(MemberTagDO::getDefinitionId, req.id()) > 0) throw fail("标签已被会员使用，不能改变可见范围；请另建标签");
        String name = req.name().trim();
        if (name.isEmpty()) throw fail("标签名称不能为空");
        definition.setName(name); definition.setCustomerVisible(req.customerVisible()); definition.setEnabled(req.enabled());
        definition.setVersion(req.id() == null ? 0 : definition.getVersion() + 1);
        definition.setOperatorId(operatorId); definition.setUpdateTime(LocalDateTime.now());
        try {
            if (req.id() == null) { definition.setCreateTime(LocalDateTime.now()); definitions.insert(definition); }
            else {
                definitions.updateById(definition);
                var update = new MemberTagDO(); update.setTag(name);
                tags.update(update, new LambdaQueryWrapper<MemberTagDO>().eq(MemberTagDO::getDefinitionId, definition.getId()));
            }
        } catch (DuplicateKeyException ex) { throw fail("同一可见范围内已有该标签，请使用其他名称"); }
        var log = new MemberTagDefinitionLogDO(); log.setDefinitionId(definition.getId()); log.setBeforePayload(beforePayload);
        log.setPayload(cn.hutool.json.JSONUtil.toJsonStr(definition)); log.setOperatorId(operatorId); log.setCreateTime(LocalDateTime.now()); definitionLogs.insert(log);
        return definition.getId();
    }

    public record Selection(int version, List<Long> tagIds) {}

    @Transactional(rollbackFor = Exception.class)
    public Selection selection(Long memberId) {
        points.lockMember(memberId);
        var q = qualifications.selectById(memberId);
        return new Selection(q == null ? 0 : q.getVersion(), tags.selectListByMemberId(memberId).stream().map(MemberTagDO::getDefinitionId).toList());
    }

    @Transactional(rollbackFor = Exception.class)
    public void bind(MemberTagController.Bind req, Long operatorId) {
        points.lockMember(req.memberId());
        var ids = req.tagIds().stream().distinct().sorted().toList();
        String payload;
        try { payload = json.writeValueAsString(req); }
        catch (com.fasterxml.jackson.core.JsonProcessingException ex) { throw fail("标签保存内容无法记录，请重新读取后重试"); }
        var previous = operations.selectOne(MemberOperationDO::getRequestId, req.requestId());
        if (previous != null) {
            if (!req.memberId().equals(previous.getMemberId()) || !"TAGS".equals(previous.getAction()) || !payload.equals(previous.getPayload())) throw fail("请求编号已用于其他操作");
            return;
        }
        var q = qualifications.selectById(req.memberId());
        if (req.version() != (q == null ? 0 : q.getVersion())) throw fail("会员资料已变化，请重新读取标签后保存");
        var old = tags.selectListByMemberId(req.memberId());
        var existingIds = old.stream().map(MemberTagDO::getDefinitionId).toList();
        List<MemberTagDefinitionDO> selected = new ArrayList<>();
        for (Long id : ids) {
            var definition = lockDefinition(id);
            if (!definition.getVersion().equals(req.tagVersions().get(id))) throw fail("标签定义已变化，请重新读取后核对名称和可见范围");
            if (!Boolean.TRUE.equals(definition.getEnabled()) && !existingIds.contains(id)) throw fail("停用标签不能新增绑定，请重新选择");
            selected.add(definition);
        }
        tags.delete(MemberTagDO::getMemberId, req.memberId());
        for (var definition : selected) {
            var tag = new MemberTagDO(); tag.setMemberId(req.memberId()); tag.setDefinitionId(definition.getId());
            tag.setTag(definition.getName()); tag.setCustomerVisible(definition.getCustomerVisible()); tags.insert(tag);
        }
        if (q == null) {
            q = new MemberQualificationDO(); q.setId(req.memberId()); q.setLevelName("普通会员"); q.setDiscount(BigDecimal.ONE); q.setVersion(1); qualifications.insert(q);
        } else { q.setVersion(q.getVersion() + 1); qualifications.updateById(q); }
        var audit = new MemberOperationDO(); audit.setRequestId(req.requestId()); audit.setMemberId(req.memberId()); audit.setAction("TAGS");
        audit.setPayload(payload); audit.setBeforePayload(cn.hutool.json.JSONUtil.toJsonStr(old)); audit.setOperatorId(operatorId); audit.setCreateTime(LocalDateTime.now()); operations.insert(audit);
    }

    private MemberTagDefinitionDO lockDefinition(Long id) {
        var definition = definitions.selectOne(new LambdaQueryWrapper<MemberTagDefinitionDO>()
                .eq(MemberTagDefinitionDO::getId, id).last("FOR UPDATE"));
        if (definition == null) throw fail("标签不存在，请刷新后重试");
        return definition;
    }
    private ServiceException fail(String message) { return new ServiceException(409, message); }
}
