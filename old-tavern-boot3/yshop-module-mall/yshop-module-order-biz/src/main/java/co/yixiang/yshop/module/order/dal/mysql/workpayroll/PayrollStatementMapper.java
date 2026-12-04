package co.yixiang.yshop.module.order.dal.mysql.workpayroll;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.PayrollStatementDO;
import co.yixiang.yshop.module.order.dal.dataobject.socialreward.SocialRewardSubmissionDO;
import org.apache.ibatis.annotations.*;
import java.time.LocalDate;
import java.util.List;

@Mapper
public interface PayrollStatementMapper extends BaseMapperX<PayrollStatementDO> {
    @Select("SELECT COUNT(*) FROM yshop_work_shift WHERE shop_id=#{shop} AND employee_id=#{employee} "
            + "AND active_slot=1 AND start_time<#{cutoff} AND deleted=0")
    long unfinishedShifts(@Param("shop") Long shop,@Param("employee") Long employee,@Param("cutoff") java.time.LocalDateTime cutoff);

    @Select("SELECT * FROM yshop_social_reward_submission r WHERE r.shop_id=#{shop} AND r.employee_id=#{employee} "
            + "AND r.status=1 AND r.deleted=0 AND r.business_date<=#{end} AND NOT EXISTS "
            + "(SELECT 1 FROM yshop_payroll_reward_source c WHERE c.reward_id=r.id) ORDER BY r.id")
    List<SocialRewardSubmissionDO> unpaidRewards(@Param("shop") Long shop, @Param("employee") Long employee, @Param("end") LocalDate end);

    @Insert("INSERT INTO yshop_payroll_reward_source(reward_id,statement_id) VALUES(#{reward},#{statement})")
    void claimReward(@Param("reward") Long reward, @Param("statement") Long statement);

    @Select("SELECT id FROM yshop_work_payroll_policy WHERE shop_id=#{shop} AND deleted=0 FOR UPDATE")
    Long lockPolicy(@Param("shop") Long shop);
}
