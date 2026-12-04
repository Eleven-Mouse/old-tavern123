package co.yixiang.yshop.module.order.service.storeorder;

import co.yixiang.yshop.module.order.controller.app.order.param.AppComputeOrderParam;
import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import co.yixiang.yshop.module.order.controller.app.order.param.AppPayParam;
import co.yixiang.yshop.module.order.controller.app.order.vo.AppConfirmOrderVo;
import co.yixiang.yshop.module.order.controller.app.order.vo.AppStoreOrderQueryVo;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import com.baomidou.mybatisplus.extension.service.IService;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 订单 Service 接口
 *
 * @author yshop
 */
public interface AppStoreOrderService extends IService<StoreOrderDO> {



    /**
     * 订单信息
     * @param unique 唯一值或者单号
     * @param uid 用户id
     * @return YxStoreOrderQueryVo
     */
    AppStoreOrderQueryVo getOrderInfo(String unique, Long uid);


    /**
     * 创建订单
     * @param uid 用户uid
     * @param param param
     * @return map
     */
    Map<String, Object> createOrder(Long uid, AppOrderParam param);

    /** 堂食下单；仅由 /dine-order 协议调用。 */
    Map<String, Object> createDineOrder(Long uid, AppOrderParam param);

    /**
     * 堂食加单：创建一笔关联当前桌台营业会话的新订单。
     * @param uid 用户uid
     * @param param param（orderType=desk 且 tableId 必填）
     * @return map
     */
    Map<String, Object> addItems(Long uid, AppOrderParam param);

    /**
     * 查询堂食状态机当前态（order_state）
     * @param orderId 订单号
     * @param uid 用户uid（校验归属，可空）
     * @return order_state：10待确认/20已下单/30制作中/40已出品/50已上桌/60待结账/70已结账/-10已取消/-20退单
     */
    Integer getDineState(String orderId, Long uid);


    /**
     * 第三方支付
     * @param param 订单
     * @param uid 用户id
     */
    Map<String, Object> pay(Long uid, AppPayParam param);


    /**
     * 余额支付
     * @param orderId 订单号
     * @param uid 用户id
     */
    void yuePay(String orderId,Long uid);

    /**
     * 支付成功后操作
     * @param orderId 订单号
     * @param payType 支付方式
     */
    void paySuccess(String orderId,String payType);
    void paySuccess(String orderId, String payType, java.math.BigDecimal amount);


    /**
     * 订单列表
     * @param uid 用户id
     * @param type OrderStatusEnum
     * @param page page
     * @param limit limit
     * @return list
     */
    List<AppStoreOrderQueryVo> orderList(Long uid, int type, int page, int limit);

    /**
     * 我的堂食订单列表（新状态机）
     * @param uid 用户id
     * @param scope 范围：0 当前订单（待确认~待结账）/ 1 历史订单（已结账、已取消、退单）
     * @param page page
     * @param limit limit
     * @return list
     */
    List<AppStoreOrderQueryVo> dineOrderList(Long uid, int scope, int page, int limit);

    /**
     * 查询当前桌台的进行中堂食订单。调用方必须先校验桌台会话。
     */
    AppStoreOrderQueryVo getCurrentDineOrder(Long tableId);

    /**
     * 查询指定桌台的堂食订单。调用方必须先校验桌台会话。
     */
    AppStoreOrderQueryVo getDineOrderByTable(String orderId, Long tableId);

    /**
     * 处理订单返回的状态
     * @param order order
     * @return YxStoreOrderQueryVo
     */
    AppStoreOrderQueryVo handleOrder(AppStoreOrderQueryVo order);

    /**
     * 订单确认收货
     * @param orderId 单号
     * @param uid uid
     */
    void takeOrder(String orderId,Long uid);

    /**
     * 申请退款
     * @param explain 退款备注
     * @param Img 图片
     * @param text 理由
     * @param orderId 订单号
     * @param uid uid
     */
    void orderApplyRefund(String explain,String Img,String text,String orderId, Long uid);

    /**
     * 删除订单
     * @param orderId 单号
     * @param uid uid
     */
    void removeOrder(String orderId,Long uid);

    /**
     * 未付款取消订单
     * @param orderId 订单号
     * @param uid 用户id
     */
    void cancelOrder(String orderId,Long uid);





}
