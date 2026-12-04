package co.yixiang.yshop.module.voucher.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import lombok.*;
import java.math.BigDecimal;

@TableName("yshop_voucher_redeem_log") @Data @Builder @NoArgsConstructor @AllArgsConstructor
public class VoucherRedeemLogDO extends BaseDO {
    @TableId private Long id;
    private Long voucherCheckId; private Long orderId; private Long tableSessionId; private Integer action;
    private BigDecimal amount; private Integer beforeStatus; private Integer afterStatus; private Long operatorId;
    private String reason; private String platformRequestId;
}
