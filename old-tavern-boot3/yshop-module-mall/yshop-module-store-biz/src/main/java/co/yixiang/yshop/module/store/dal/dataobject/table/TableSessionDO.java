package co.yixiang.yshop.module.store.dal.dataobject.table;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 顾客扫桌码后取得的短期桌台会话。 */
@TableName("yshop_table_session")
@KeySequence("yshop_table_session_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TableSessionDO extends BaseDO {

    @TableId
    private Long id;
    private Long tableId;
    private String sessionToken;
    private Long orderId;
    /** 凭证所属营业会话，关闭后也不能解析到该桌新一轮消费。 */
    private Long businessSessionId;
    private LocalDateTime expireTime;
    private LocalDateTime closedTime;
}
