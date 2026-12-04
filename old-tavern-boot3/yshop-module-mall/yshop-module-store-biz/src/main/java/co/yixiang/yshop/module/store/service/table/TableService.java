package co.yixiang.yshop.module.store.service.table;

import java.util.List;

import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.store.controller.admin.table.vo.*;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;

/**
 * 桌台管理 Service 接口
 *
 * @author yshop
 */
public interface TableService {

    Long createTable(TableCreateReqVO createReqVO);

    void updateTable(TableUpdateReqVO updateReqVO);

    void deleteTable(Long id);

    TableDO getTable(Long id);

    PageResult<TableDO> getTablePage(TablePageReqVO pageReqVO);

    List<TableDO> getTableList(Long shopId);

    /**
     * 下单前校验桌台，空台自动开台
     *
     * @param tableId 桌台id
     * @param shopId  门店id（一致性校验）
     * @return 桌台（保证已开台）
     */
    TableDO validateForOrder(Long tableId, Long shopId);

    /**
     * 订单挂桌：置为已下单并关联订单
     *
     * @param tableId 桌台id
     * @param orderId 订单id（yshop_store_order 主键）
     */
    void attachOrder(Long tableId, Long orderId);

    /**
     * 推进桌台状态（订单状态推进联动）
     *
     * @param tableId 桌台id
     * @param status  目标状态，见 TableStatusEnum
     */
    void updateTableStatus(Long tableId, Integer status);

    /** 堂食订单确认到账后清台。 */
    void settleOrder(Long tableId, Long orderId);

    /**
     * 桌台操作：换桌/并桌/分桌/清台
     *
     * @param reqVO 操作参数
     */
    void operate(TableOperateReqVO reqVO);

    /**
     * 重置桌码（更换 qr_token，旧码失效）
     *
     * @param tableId 桌台id
     * @return 新 qr_token
     */
    String resetQrToken(Long tableId);

    /**
     * 以 MySQL 为事实源重建某门店桌台状态缓存
     */
    void rebuildStatusCache(Long shopId);

    /**
     * 重建全部门店桌台状态缓存（启动/定时对账用）
     */
    void rebuildAllStatusCache();

}
