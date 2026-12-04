package co.yixiang.yshop.module.member.api.benefit;
import co.yixiang.yshop.module.member.dal.dataobject.operation.MemberQualificationDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberTagDO;
import co.yixiang.yshop.module.member.dal.mysql.operation.MemberQualificationMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberTagMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class MemberServiceCardApiImpl implements MemberServiceCardApi {
    @Resource private MemberQualificationMapper qualifications;
    @Resource private MemberTagMapper tags;
    @Override public Map<Long, Card> cards(List<Long> memberIds) {
        var ids = memberIds.stream().filter(id -> id != null && id > 0).distinct().toList();
        if (ids.isEmpty()) return Map.of();
        var levels = qualifications.selectBatchIds(ids).stream().collect(Collectors.toMap(MemberQualificationDO::getId, q -> q));
        var allTags = tags.selectList(new LambdaQueryWrapper<MemberTagDO>().in(MemberTagDO::getMemberId, ids)).stream().collect(Collectors.groupingBy(MemberTagDO::getMemberId));
        Map<Long, Card> result = new LinkedHashMap<>();
        for (Long id : ids) {
            var q = levels.get(id); boolean active = q != null && (q.getExpireTime() == null || q.getExpireTime().isAfter(LocalDateTime.now()));
            result.put(id, new Card(active ? q.getLevelName() : "普通会员", active ? q.getDiscount() : BigDecimal.ONE,
                    q == null ? null : q.getExpireTime(), allTags.getOrDefault(id, List.of()).stream().map(MemberTagDO::getTag).toList()));
        }
        return result;
    }
}
