package co.yixiang.yshop.module.store.dal.dataobject.tablet;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_tablet_device")
public class TabletDeviceDO extends BaseDO {
    @TableId private Long id;
    private String deviceCode;
    private String name;
    private Long shopId;
    private Long ownerId;
    private String pairingHash;
    private LocalDateTime pairingExpires;
    private String tokenHash;
    private LocalDateTime tokenExpires;
    private Boolean revoked;
}
