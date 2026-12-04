package co.yixiang.yshop.module.order.dal.dataobject.attribution;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_customer_invitation")
public class CustomerInvitationDO extends BaseDO {
    @TableId private Long id;
    private Long shopId;
    private Long employeeId;
    private String tokenHash;
    private java.time.LocalDateTime expiresAt;
    private Long usedBy;
}
