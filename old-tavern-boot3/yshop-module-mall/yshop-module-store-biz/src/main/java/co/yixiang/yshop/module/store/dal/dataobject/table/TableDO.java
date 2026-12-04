package co.yixiang.yshop.module.store.dal.dataobject.table;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.*;
import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import lombok.*;

/**
 * 桌台管理 DO
 *
 * @author yshop
 */
@TableName("yshop_table")
@KeySequence("yshop_table_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TableDO extends BaseDO {

    /**
     * 桌台id
     */
    @TableId
    private Long id;
    /**
     * 门店id（关联 yshop_store_shop，单店默认 1）
     */
    private Long shopId;
    /**
     * 桌号，区域字母+序号：A01/A02/B01
     */
    private String tableCode;
    /**
     * 区域名：大厅/卡座/吧台位
     */
    private String areaName;
    /**
     * 桌码令牌（重置桌码即更换）
     */
    private String qrToken;
    /**
     * 状态：0空台/1已开台/2已下单/3制作中/4已出品部分上桌/5待结账/6已结账
     *
     * 枚举 {@link co.yixiang.yshop.module.store.enums.TableStatusEnum}
     */
    private Integer status;
    /**
     * 当前关联订单id（空台为 null）
     */
    private Long currentOrderId;
    /**
     * 开台时间
     */
    private LocalDateTime openedTime;
    /**
     * 排序
     */
    private Integer sort;
    /**
     * 备注
     */
    private String remark;

}
