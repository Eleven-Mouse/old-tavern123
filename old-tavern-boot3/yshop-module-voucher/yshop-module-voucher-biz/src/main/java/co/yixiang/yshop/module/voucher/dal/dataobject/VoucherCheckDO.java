package co.yixiang.yshop.module.voucher.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("yshop_voucher_check") @Data @Builder @NoArgsConstructor @AllArgsConstructor
public class VoucherCheckDO extends BaseDO {
    @TableId private Long id;
    private String voucherCode; private String platform; private String productName;
    private BigDecimal voucherAmount; private BigDecimal usedAmount; private Integer status;
    private Long orderId; private String tableCode; private Long checkerId; private LocalDateTime checkTime;
    private Integer verifyStatus; private LocalDateTime verifyTime; private LocalDateTime expireTime;
    private String cancelReason; private String importBatchNo; private Integer version;
}
