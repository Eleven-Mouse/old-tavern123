package co.yixiang.yshop.module.member.dal.mysql.benefit;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberTagDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface MemberTagMapper extends BaseMapperX<MemberTagDO> {
    default List<MemberTagDO> selectListByMemberId(Long memberId) { return selectList(MemberTagDO::getMemberId, memberId); }
}
