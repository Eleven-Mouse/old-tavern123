package co.yixiang.yshop.module.store.dal.dataobject.reservation;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;

@TableName("yshop_member_reservation") @Data @EqualsAndHashCode(callSuper = true)
public class MemberReservationDO extends BaseDO {
    @TableId private Long id;
    private Long memberId; private Long shopId; private Integer reservationType; private Long tableId;
    private LocalDateTime arriveTime; private Integer partySize; private String productItems; private String contactMobile;
    private String remark; private Integer status; private Long confirmedBy; private LocalDateTime confirmedTime; private String cancelReason;
    /** 会员预约在处理队列中的优先级快照。 */
    private Integer priority;
}
