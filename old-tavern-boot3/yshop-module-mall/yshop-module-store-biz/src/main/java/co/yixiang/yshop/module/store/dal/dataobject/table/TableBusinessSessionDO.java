package co.yixiang.yshop.module.store.dal.dataobject.table;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;

/** 营业会话独立于扫码访问令牌；保留换桌、并桌后的历史归属。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_table_business_session")
public class TableBusinessSessionDO extends BaseDO {
    @TableId private Long id;
    private Long tableId;
    private Long shopId;
    private String tableCode;
    private Long primaryOrderId;
    private Long mergedIntoId;
    private LocalDateTime openedTime;
    private LocalDateTime closedTime;
}
