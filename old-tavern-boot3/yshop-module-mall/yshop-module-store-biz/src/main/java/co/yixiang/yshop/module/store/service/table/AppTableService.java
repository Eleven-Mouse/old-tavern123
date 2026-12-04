package co.yixiang.yshop.module.store.service.table;

import java.util.List;

import co.yixiang.yshop.module.store.controller.app.table.vo.AppTableVO;

/**
 * 用户 APP - 桌台 Service 接口
 *
 * @author yshop
 */
public interface AppTableService {

    /**
     * 扫桌码：解析桌台，空台自动开台，返回桌台信息
     *
     * @param qrToken 桌码令牌
     * @return 桌台信息（含桌号/状态/当前订单摘要）
     */
    AppTableVO scan(String qrToken);

    /** 校验顾客桌台会话，过期或与桌台不匹配时拒绝下单。 */
    void validateSession(Long tableId, String sessionToken);

    /** 将已创建订单关联到本次桌台会话，供审计与清台失效处理。 */
    void attachSessionOrder(String sessionToken, Long tableId);

    /** 员工代客下单时签发桌台会话，不依赖顾客扫描桌码。 */
    String createStaffSession(Long tableId);

    /**
     * 桌台列表及实时状态（服务员端）
     *
     * @param shopId 门店id
     * @return 桌台列表
     */
    List<AppTableVO> getTableList(Long shopId);

}
