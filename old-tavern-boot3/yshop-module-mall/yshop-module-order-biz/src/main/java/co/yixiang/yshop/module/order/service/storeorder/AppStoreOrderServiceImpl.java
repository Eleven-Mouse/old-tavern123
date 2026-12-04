package co.yixiang.yshop.module.order.service.storeorder;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import co.yixiang.yshop.framework.common.constant.ShopConstants;
import co.yixiang.yshop.framework.common.enums.OrderInfoEnum;
import co.yixiang.yshop.framework.common.enums.PayIdEnum;
import co.yixiang.yshop.framework.common.enums.ShopCommonEnum;
import co.yixiang.yshop.framework.common.exception.ErrorCode;
import co.yixiang.yshop.module.coupon.dal.dataobject.couponuser.CouponUserDO;
import co.yixiang.yshop.module.coupon.service.couponuser.AppCouponUserService;
import co.yixiang.yshop.module.member.controller.app.user.vo.AppUserQueryVo;
import co.yixiang.yshop.module.member.api.benefit.MemberPromotionGiftApi;
import co.yixiang.yshop.module.member.api.benefit.MemberLevelBenefitApi;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.dataobject.useraddress.UserAddressDO;
import co.yixiang.yshop.module.member.dal.dataobject.userbill.UserBillDO;
import co.yixiang.yshop.module.member.enums.BillDetailEnum;
import co.yixiang.yshop.module.member.service.user.MemberUserService;
import co.yixiang.yshop.module.member.service.useraddress.AppUserAddressService;
import co.yixiang.yshop.module.member.service.userbill.UserBillService;
import co.yixiang.yshop.module.message.enums.WechatTempateEnum;
import co.yixiang.yshop.module.message.mq.producer.WeixinNoticeProducer;
import co.yixiang.yshop.module.message.redismq.msg.OrderMsg;
import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import co.yixiang.yshop.module.order.controller.app.order.param.AppPayParam;
import co.yixiang.yshop.module.order.controller.app.order.vo.AppStoreOrderQueryVo;
import co.yixiang.yshop.module.order.convert.storeorder.StoreOrderConvert;
import co.yixiang.yshop.module.order.dal.dataobject.ordernumber.OrderNumberDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.DineRequestDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.ordernumber.OrderNumberMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.DineRequestMapper;
import co.yixiang.yshop.module.order.enums.AppFromEnum;
import co.yixiang.yshop.module.order.enums.DineOrderStateEnum;
import co.yixiang.yshop.module.order.enums.OrderLogEnum;
import co.yixiang.yshop.module.order.enums.OrderStatusEnum;
import co.yixiang.yshop.module.order.enums.PayTypeEnum;
import co.yixiang.yshop.module.order.service.storeorder.dto.StatusDto;
import co.yixiang.yshop.module.order.service.storeordercartinfo.StoreOrderCartInfoService;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import co.yixiang.yshop.module.pay.dal.dataobject.merchantdetails.MerchantDetailsDO;
import co.yixiang.yshop.module.pay.service.merchantdetails.MerchantDetailsService;
import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.dataobject.storeproductattrvalue.StoreProductAttrValueDO;
import co.yixiang.yshop.module.product.service.storeproduct.AppStoreProductService;
import co.yixiang.yshop.module.product.service.storeproductattrvalue.StoreProductAttrValueService;
import co.yixiang.yshop.module.store.convert.storeshop.StoreShopConvert;
import co.yixiang.yshop.module.store.dal.dataobject.storeshop.StoreShopDO;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;
import co.yixiang.yshop.module.store.service.storeshop.AppStoreShopService;
import co.yixiang.yshop.module.store.service.table.TableService;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.egzosn.pay.spring.boot.core.PayServiceManager;
import com.egzosn.pay.spring.boot.core.bean.MerchantPayOrder;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBlockingDeque;
import org.redisson.api.RDelayedQueue;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import co.yixiang.yshop.module.order.service.dineorder.DinePayableAmount;
import java.net.URLEncoder;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.member.enums.ErrorCodeConstants.COUPON_NOT_CONDITION;
import static co.yixiang.yshop.module.member.enums.ErrorCodeConstants.USER_ADDRESS_NOT_EXISTS;
import static co.yixiang.yshop.module.order.enums.ErrorCodeConstants.*;

/**
 * 订单 Service 实现类
 *
 * @author yshop
 */
@Slf4j
@Service
@Validated
public class AppStoreOrderServiceImpl extends ServiceImpl<StoreOrderMapper,StoreOrderDO> implements AppStoreOrderService {

    @Resource
    private StoreOrderMapper storeOrderMapper;
    @Resource
    private DineRequestMapper dineRequestMapper;

    @Resource
    private AppUserAddressService appUserAddressService;
    @Resource
    private MemberUserService userService;
    @Resource
    private AppStoreProductService appStoreProductService;
    @Resource
    private StoreOrderCartInfoService storeOrderCartInfoService;
    @Resource
    private StoreOrderStatusService storeOrderStatusService;
    @Resource
    private co.yixiang.yshop.module.order.service.dineorder.DineOrderService dineOrderService;
    @Resource
    private co.yixiang.yshop.module.order.service.dineorder.DineTableCheckoutService tableCheckout;
    @Resource
    private co.yixiang.yshop.module.order.service.dineorder.DinePaymentGateway dinePaymentGateway;
    @Resource
    private UserBillService billService;
    @Resource
    private PayServiceManager manager;
    @Resource
    private WeixinNoticeProducer weixinNoticeProducer;
    @Resource
    private RedissonClient redissonClient;
    @Resource
    private StoreProductAttrValueService storeProductAttrValueService;
    @Resource
    private AppStoreShopService appStoreShopService;
    @Resource
    private TableService storeTableService;
    @Resource
    private TableRuntimeApi tableRuntimeApi;
    @Resource private co.yixiang.yshop.module.store.api.table.TableBillContextApi tableBillContext;
    @Resource
    private OrderNumberMapper orderNumberMapper;
    @Resource
    private AppCouponUserService appCouponUserService;
    @Resource
    private MemberPromotionGiftApi memberPromotionGiftApi;
    @Resource
    private MemberLevelBenefitApi memberLevelBenefitApi;
    @Resource
    private AsyncStoreOrderService asyncStoreOrderService;
    @Resource
    private MerchantDetailsService merchantDetailsService;

    private static final String LOCK_KEY = "cart:check:stock:lock";
    private static final String STOCK_LOCK_KEY = "cart:do:stock:lock";




    /**
     * 订单信息
     *
     * @param unique 唯一值或者单号
     * @param uid    用户id
     * @return YxStoreOrderQueryVo
     */
    @Override
    public AppStoreOrderQueryVo getOrderInfo(String unique, Long uid) {
        LambdaQueryWrapper<StoreOrderDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(
                i -> i.eq(StoreOrderDO::getOrderId, unique).or().eq(StoreOrderDO::getUnique, unique).or()
                        .eq(StoreOrderDO::getExtendOrderId, unique));
        if (uid != null) {
            wrapper.and(q -> q.eq(StoreOrderDO::getUid, uid).or().apply(
                    "dine_model = 2 AND EXISTS (SELECT 1 FROM yshop_dine_order_batch b WHERE b.order_id=yshop_store_order.id AND b.member_id={0})", uid));
        }

        AppStoreOrderQueryVo appStoreOrderQueryVo = StoreOrderConvert.INSTANCE.convert1(storeOrderMapper.selectOne(wrapper));
        return appStoreOrderQueryVo;
    }


    /**
     * 创建订单
     *
     * @param uid 用户uid
     * @param param    param
     * @return YxStoreOrder
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public Map<String, Object> createOrder(Long uid,  AppOrderParam param) {
        if (OrderLogEnum.ORDER_TAKE_DESK.getValue().equals(param.getOrderType())) {
            throw exception(STORE_ORDER_DESK_NOT);
        }
        return createDineOrderInternal(uid, param);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public Map<String, Object> createDineOrder(Long uid, AppOrderParam param) {
        if(OrderLogEnum.ORDER_TAKE_DESK.getValue().equals(param.getOrderType())
                && StrUtil.isBlank(param.getDeskNumber()) && param.getTableId() == null){
            throw exception(STORE_ORDER_DESK_NOT);
        }
        if (!OrderLogEnum.ORDER_TAKE_DESK.getValue().equals(param.getOrderType())) {
            throw exception(STORE_ORDER_DESK_NOT);
        }
        if (param.getTableId() != null) {
            tableRuntimeApi.lockTables(List.of(param.getTableId()));
            boolean legacySession = storeOrderMapper.selectCount(new LambdaQueryWrapper<StoreOrderDO>()
                    .eq(StoreOrderDO::getTableId, param.getTableId()).eq(StoreOrderDO::getDineType, 1)
                    .and(q -> q.isNull(StoreOrderDO::getDineModel).or().ne(StoreOrderDO::getDineModel, 2))
                    .eq(StoreOrderDO::getPaid, 0).between(StoreOrderDO::getOrderState, 10, 60)) > 0;
            if (!legacySession) throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "新开台请使用新版主订单点餐入口");
            if (storeOrderMapper.selectCount(new LambdaQueryWrapper<StoreOrderDO>()
                    .eq(StoreOrderDO::getTableId, param.getTableId()).eq(StoreOrderDO::getDineModel, 2)
                    .between(StoreOrderDO::getOrderState, 10, 60)) > 0) {
                throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "本桌使用主订单点餐，请更新客户端后重试");
            }
        }
        DineRequestDO existing = dineRequestMapper.selectByRequestId(param.getRequestId());
        if (existing != null) {
            return dineRequestResult(existing);
        }
        int inserted = dineRequestMapper.insertIgnore(param.getRequestId(), param.getTableId(), "SUBMIT");
        DineRequestDO request = dineRequestMapper.selectByRequestId(param.getRequestId());
        if (inserted == 0) {
            return dineRequestResult(request);
        }
        Map<String, Object> result = createDineOrderInternal(uid, param);
        dineRequestMapper.updateOrderId(request.getId(), String.valueOf(result.get("orderId")));
        return result;
    }

    private Map<String, Object> dineRequestResult(DineRequestDO request) {
        if (request.getOrderId() == null) {
            throw exception(ORDER_GEN_FAIL);
        }
        return Map.of("orderId", request.getOrderId());
    }

    private Map<String, Object> createDineOrderInternal(Long uid, AppOrderParam param) {
        // 堂食（桌台）：校验桌台。每次提交均创建独立订单，不把后续点单并入已出单订单。
        TableDO storeTable = null;
        if(OrderLogEnum.ORDER_TAKE_DESK.getValue().equals(param.getOrderType()) && param.getTableId() != null){
            tableRuntimeApi.lockTables(List.of(param.getTableId()));
            tableRuntimeApi.validateAccess(param.getTableId(), param.getTableSessionToken());
            boolean checkoutLocked = storeOrderMapper.selectList(new LambdaQueryWrapper<StoreOrderDO>()
                    .eq(StoreOrderDO::getTableId, param.getTableId()).eq(StoreOrderDO::getDineType, 1)
                    .eq(StoreOrderDO::getOrderState, 60).eq(StoreOrderDO::getPaid, 0)).stream()
                    .anyMatch(co.yixiang.yshop.module.order.service.dineorder.DineSettlementGuard::grouped);
            if (checkoutLocked) throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "本桌正在结账，请完成或撤销结账后再加单");
            storeTable = storeTableService.validateForOrder(param.getTableId(), Long.valueOf(param.getShopId()));
        }
        //转换参数
        List<String> productIds = param.getProductId();
        List<String> numbers = param.getNumber();
        List<String> specs = param.getSpec();


        Integer totalNum = 0;
        List<String> cartIds = new ArrayList<>();

        StoreShopDO storeShopDO = appStoreShopService.getById(param.getShopId());

        BigDecimal sumPrice = BigDecimal.ZERO;
        BigDecimal couponPrice = BigDecimal.ZERO;
        BigDecimal postagePrice = storeShopDO.getDeliveryPrice();
        BigDecimal deductionPrice = BigDecimal.ZERO;

        //对库存检查加锁
        RLock lock = redissonClient.getLock(LOCK_KEY);
        if (lock.tryLock()){
            try {
                for (int i = 0;i < productIds.size();i++){
                    String newSku = StrUtil.replace(specs.get(i),"|",",");
                    appStoreProductService.checkProductStock(uid, Long.valueOf(productIds.get(i)),
                            Integer.valueOf(numbers.get(i)), newSku);
                    totalNum += Integer.valueOf(numbers.get(i));

                    StoreProductAttrValueDO storeProductAttrValue = storeProductAttrValueService
                            .getOne(Wrappers.<StoreProductAttrValueDO>lambdaQuery()
                                    .eq(StoreProductAttrValueDO::getSku, newSku)
                                    .eq(StoreProductAttrValueDO::getProductId, productIds.get(i)));

                    sumPrice = NumberUtil.add(sumPrice, NumberUtil.mul(numbers.get(i),
                            storeProductAttrValue.getPrice().toString()));
                }

            }catch (Exception ex) {
                log.error("[checkProductStock][执行异常]", ex);
                throw exception(new ErrorCode(999999,ex.getMessage()));
            } finally {
                lock.unlock();
            }
        }

        if(StrUtil.isNotBlank(param.getCouponId())){
            CouponUserDO couponUserDO = appCouponUserService.getById(param.getCouponId());
            if(couponUserDO == null || !Objects.equals(couponUserDO.getUserId(), uid.intValue())
                    || !Objects.equals(couponUserDO.getStatus(), ShopCommonEnum.IS_STATUS_0.getValue())
                    || (couponUserDO.getStartTime() != null && couponUserDO.getStartTime().isAfter(LocalDateTime.now()))
                    || (couponUserDO.getEndTime() != null && couponUserDO.getEndTime().isBefore(LocalDateTime.now()))) {
                throw exception(COUPON_NOT_CONDITION);
            }
            if (OrderLogEnum.ORDER_TAKE_DESK.getValue().equals(param.getOrderType())
                    && !Objects.equals(couponUserDO.getType(), 0)) {
                throw exception(COUPON_NOT_CONDITION);
            }
            if(couponUserDO.getLeast().compareTo(sumPrice) > 0) {
                throw exception(COUPON_NOT_CONDITION);
            }
            couponPrice = couponUserDO.getValue();

            //使用了优惠券扣优惠券
            couponUserDO.setStatus(ShopCommonEnum.IS_STATUS_1.getValue());
            appCouponUserService.updateById(couponUserDO);
        }


        BigDecimal payPrice = BigDecimal.ZERO;
        // 仅堂食新单应用等级折扣；优惠券与促销权益仍在折后金额上计算。
        if (ObjectUtil.isNotNull(storeTable) && uid != null && uid > 0) {
            deductionPrice = DinePayableAmount.memberDiscount(sumPrice, memberLevelBenefitApi.getDiscount(uid));
        }
        //计算最终支付价格
        if(OrderLogEnum.ORDER_TAKE_OUT.getValue().equals(param.getOrderType())){
            payPrice = NumberUtil.sub(NumberUtil.add(sumPrice,postagePrice),couponPrice,deductionPrice);
        }else{
            payPrice = NumberUtil.sub(sumPrice,couponPrice,deductionPrice);
        }



        //计算奖励积分
        BigDecimal gainIntegral = BigDecimal.ZERO;

        StoreOrderDO storeOrder = new StoreOrderDO();
        String orderSn = "";
        if(OrderLogEnum.ORDER_TAKE_DESK.getValue().equals(param.getOrderType())
                && StrUtil.isNotBlank(param.getOrderId())){
            //todo 桌面点餐功能 商业版本才有 官网地址：https://www.yixiang.co
        }else{
            //生成分布式唯一值
            orderSn = IdUtil.getSnowflake(0, 0).nextIdStr();

            //添加取餐表
            OrderNumberDO orderNumberDO = OrderNumberDO.builder().orderId(orderSn).build();
            orderNumberMapper.insert(orderNumberDO);

            //组合数据
            LocalDateTime localDateTime = LocalDateTime.now();
            storeOrder.setGetTime(localDateTime.plusMinutes(param.getGettime()));
            storeOrder.setNumberId(orderNumberDO.getId());
            storeOrder.setShopId(storeShopDO.getId());
            storeOrder.setShopName(storeShopDO.getName());
            storeOrder.setUid(uid);
            storeOrder.setOrderId(orderSn);
            //处理如果是外卖 地址
            if(OrderLogEnum.ORDER_TAKE_OUT.getValue().equals(param.getOrderType())){
                if (StrUtil.isEmpty(param.getAddressId())) {
                    throw exception(SELECT_ADDRESS);
                }
                UserAddressDO userAddress = appUserAddressService.getById(param.getAddressId());
                if (ObjectUtil.isNull(userAddress)) {
                    throw exception(USER_ADDRESS_NOT_EXISTS);
                }
                storeOrder.setRealName(userAddress.getRealName());
                storeOrder.setUserPhone(userAddress.getPhone());
                storeOrder.setUserAddress(userAddress.getAddress() + " " + userAddress.getDetail());
            }
            storeOrder.setCartId(StrUtil.join(",", cartIds));
            storeOrder.setTotalNum(totalNum);
            storeOrder.setTotalPrice(sumPrice);
            storeOrder.setTotalPostage(storeShopDO.getDeliveryPrice());

            storeOrder.setCouponId(StrUtil.isBlank(param.getCouponId()) ? 0 : Integer.valueOf(param.getCouponId()));
            storeOrder.setCouponPrice(couponPrice);
            storeOrder.setPayPrice(payPrice);
            storeOrder.setPayPostage(storeShopDO.getDeliveryPrice());
            storeOrder.setDeductionPrice(deductionPrice);
            storeOrder.setPaid(OrderInfoEnum.PAY_STATUS_0.getValue());
            storeOrder.setPayType(param.getPayType());
            storeOrder.setUseIntegral(BigDecimal.ZERO);
            storeOrder.setBackIntegral(BigDecimal.ZERO);
            storeOrder.setGainIntegral(gainIntegral);
            storeOrder.setMark(param.getRemark());
            storeOrder.setCost(BigDecimal.ZERO);
            //storeOrder.setUnique(key);
            storeOrder.setShippingType(OrderInfoEnum.SHIPPIING_TYPE_1.getValue());
            storeOrder.setOrderType(param.getOrderType());
            // 存量开台的兼容下单同样自动接单，不生成调酒师出品记录。
            if(ObjectUtil.isNotNull(storeTable)){
                storeOrder.setDineType(1);
                storeOrder.setTableId(storeTable.getId());
                storeOrder.setTableCode(storeTable.getTableCode());
                storeOrder.setOrderState(20);
                storeOrder.setStateVersion(0);
                storeOrder.setVoucherAmount(BigDecimal.ZERO);
                storeOrder.setGiftAmount(BigDecimal.ZERO);
                storeOrder.setIsTimeout(false);
            }


            boolean res = this.save(storeOrder);
            if (!res) {
                throw exception(ORDER_GEN_FAIL);
            }
            if (ObjectUtil.isNotNull(storeTable) && uid != null && uid > 0) {
                BigDecimal giftAmount = memberPromotionGiftApi.consumeForOrder(uid, storeOrder.getId(), payPrice.max(BigDecimal.ZERO));
                if (giftAmount.signum() > 0) {
                    storeOrder.setGiftAmount(giftAmount);
                    storeOrderMapper.updateById(storeOrder);
                }
            }
        }


        // 减库存加销量
        this.deStockIncSale(productIds,numbers,specs);


        //保存购物车商品信息（堂食同步保存，保证平板/服务员端即时可见；其余异步执行）
        if(ObjectUtil.isNotNull(storeTable)){
            storeOrderCartInfoService.saveCartInfoSync(storeOrder.getId(), storeOrder.getOrderId(),productIds,numbers,specs,param.getItemRemark());
        }else{
            storeOrderCartInfoService.saveCartInfo(storeOrder.getId(), storeOrder.getOrderId(),productIds,numbers,specs,param.getItemRemark());
        }

        // 刷新桌台聚合状态，并把本次订单绑定到当前营业会话。
        if(ObjectUtil.isNotNull(storeTable)){
            tableRuntimeApi.refresh(storeTable.getId(), false);
        }

        storeOrderStatusService.create(uid,storeOrder.getId(), OrderLogEnum.CREATE_ORDER.getValue(),
                OrderLogEnum.CREATE_ORDER.getDesc());
        if (ObjectUtil.isNotNull(storeTable)) {
            dineOrderService.publishOrderSync(storeOrder.getId());
        }

        //堂食点餐不需要
        if(!OrderLogEnum.ORDER_TAKE_DESK.getValue().equals(param.getOrderType())) {
            //加入延时队列，30分钟自动取消
            try {
                RBlockingDeque<Object> blockingDeque = redissonClient.getBlockingDeque(ShopConstants.REDIS_ORDER_OUTTIME_UNPAY_QUEUE );
                RDelayedQueue<Object> delayedQueue = redissonClient.getDelayedQueue(blockingDeque);
                delayedQueue.offer(OrderMsg.builder().orderId(orderSn).build(), ShopConstants.ORDER_OUTTIME_UNPAY, TimeUnit.MINUTES);
                String s = TimeUnit.SECONDS.toSeconds(ShopConstants.ORDER_OUTTIME_UNPAY) + "分钟";
                log.info("添加延时队列成功 ，延迟时间：" + s + "订单编号：" + orderSn);
            } catch (Exception e) {
                log.error("添加延时队列失败：{}",e.getMessage());
            }
        }

        Map<String,Object> map = new HashMap<>();
        map.put("orderId",orderSn);
        return map;
    }

    /** 堂食加单：创建一笔关联当前桌台营业会话的新订单。 */
    @Override
    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public Map<String, Object> addItems(Long uid, AppOrderParam param) {
        if (param.getTableId() == null
                || !OrderLogEnum.ORDER_TAKE_DESK.getValue().equals(param.getOrderType())) {
            throw exception(STORE_ORDER_DESK_NOT);
        }
        return createDineOrder(uid, param);
    }

    /**
     * 查询堂食状态机当前态
     */
    @Override
    public Integer getDineState(String orderId, Long uid) {
        StoreOrderDO order = storeOrderMapper.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getOrderId, orderId)
                .eq(uid != null, StoreOrderDO::getUid, uid));
        if (order == null) {
            throw exception(STORE_ORDER_NOT_EXISTS);
        }
        return order.getOrderState();
    }

    /**
     * 第三方支付
     * @param uid  用户id
     * @param param 订单参数
     * @return
     */
    @Override
    public Map<String, Object> pay(Long uid, AppPayParam param) {
        dinePaymentGateway.requireOnlinePaymentEnabled();
        AppStoreOrderQueryVo orderInfo = getOrderInfo(param.getUni(), uid);
        UserBillDO userBillDO =  billService.getOne(new LambdaQueryWrapper<UserBillDO>().eq(UserBillDO::getUid,uid)
                .eq(UserBillDO::getExtendField,param.getUni()));

        if (ObjectUtil.isNull(orderInfo) && ObjectUtil.isNull(userBillDO)) {
            throw exception(STORE_ORDER_NOT_EXISTS);
        }
        if (orderInfo != null && Integer.valueOf(1).equals(orderInfo.getDineType())) {
            throw exception(DINE_ORDER_USE_CHECKOUT);
        }
        if(ObjectUtil.isNotNull(orderInfo) && orderInfo.getPaid().equals(OrderInfoEnum.PAY_STATUS_1.getValue())) {
            throw exception(ORDER_PAY_FINISH);
        }
        if(ObjectUtil.isNotNull(userBillDO) && userBillDO.getStatus().equals(OrderInfoEnum.PAY_STATUS_1.getValue())) {
            throw exception(ORDER_PAY_FINISH);
        }

        MemberUserDO memberUserDO = userService.getUser(uid);
        Map<String, Object> map = new LinkedHashMap<>();
        BigDecimal price = BigDecimal.ZERO;
        String msg = "";
        String detailsId = "";
        if(orderInfo != null) {
            price = orderInfo.getPayPrice();
            msg = "商品购买";
        }else if(userBillDO != null){
            //todo 充值商业版本才有 官网购买：https://www.yixiang.co
        }
        switch (PayTypeEnum.toType(param.getPaytype())){
            case WEIXIN:
                if(AppFromEnum.H5.getValue().equals(param.getFrom())){
                    detailsId = PayIdEnum.WX_WECHAT.getValue();
                    //todo 如果启用微信H5支付充值 需要另外增加一个配置用于同步跳转页面 比如下面的增加了一个id=5的配置,微信支付公众号与H%配置是一样 基本
//                    if(orderInfo != null) {
//                        detailsId = "4";
//                    }else{
//                        detailsId = "5";
//                    }
                    MerchantPayOrder payOrder = new MerchantPayOrder(detailsId, "MWEB", msg,
                            msg, price, param.getUni());

                    Map<String, Object> payOrderInfo = manager.getOrderInfo(payOrder);
                    MerchantDetailsDO merchantDetailsDO = merchantDetailsService.getMerchantDetails(detailsId);
                    String url = merchantDetailsDO.getReturnUrl();

                    String newUrl = "";
                    try {
                        newUrl =  String.format("%s%s", payOrderInfo.get("mweb_url"), "&redirect_url=" + URLEncoder.encode(url,"UTF-8"));
                    } catch (UnsupportedEncodingException e) {
                        log.error(e.getMessage());
                    }
                    map.put("data",newUrl);
                    map.put("trade_type","MWEB");
                } else if(AppFromEnum.WECHAT.getValue().equals(param.getFrom())){//微信公众号
//                    MerchantPayOrder payOrder = new MerchantPayOrder("4", "JSAPI", msg,
//                            msg, price, param.getUni());
                    MerchantPayOrder payOrder = new MerchantPayOrder(PayIdEnum.WX_WECHAT.getValue(), "JSAPI", msg,
                            msg, price, param.getUni());
                    payOrder.setOpenid(memberUserDO.getOpenid());
                    map.put("data",manager.getOrderInfo(payOrder));
                    map.put("trade_type","W-JSAPI");
                } else {//微信小程序
                    MerchantPayOrder payOrder = new MerchantPayOrder(PayIdEnum.WX_MINIAPP.getValue(), "JSAPI", msg,
                            msg, price, param.getUni());
                    payOrder.setOpenid(memberUserDO.getRoutineOpenid());
                    map.put("data",manager.getOrderInfo(payOrder));
                    map.put("trade_type","JSAPI");

                }
                break;
            case YUE:
                this.yuePay(param.getUni(), uid);
                map.put("status","ok");
                break;
            case ALI:
                //h5支付
                detailsId = PayIdEnum.ALI_H5.getValue();
                //todo 如果启用支付宝H5支付充值 需要另外增加一个配置用于同步跳转页面 比如下面的增加了一个id=6的配置
//                if(orderInfo != null) {
//                    detailsId = "1";
//                }else{
//                    detailsId = "6";
//                }
                MerchantPayOrder payOrder = new MerchantPayOrder(detailsId, "WAP", msg,
                        msg, price, param.getUni());
                map.put("data",manager.toPay(payOrder));

            default:
        }
        return map;
    }

    /**
     * 余额支付
     *
     * @param orderId 订单号
     * @param uid     用户id
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public void yuePay(String orderId, Long uid) {
        throw exception(BALANCE_PAY_DISABLED);
        /* 余额支付逻辑保留用于历史数据审计，不再执行。
        AppStoreOrderQueryVo orderInfo = getOrderInfo(orderId, uid);
        if (ObjectUtil.isNull(orderInfo)) {
            throw exception(STORE_ORDER_NOT_EXISTS);
        }

        if (OrderInfoEnum.PAY_STATUS_1.getValue().equals(orderInfo.getPaid())) {
            throw exception(ORDER_PAY_FINISH);
        }

        AppUserQueryVo userInfo = userService.getAppUser(uid);

        if (userInfo.getNowMoney().compareTo(orderInfo.getPayPrice()) < 0) {
            throw exception(PAY_YUE_NOT);
        }

        userService.decPrice(uid, orderInfo.getPayPrice());

        //支付成功后处理
        this.paySuccess(orderInfo.getOrderId(), PayTypeEnum.YUE.getValue());
        */
    }


    /**
     * 支付成功后操作
     *
     * @param orderId 订单号
     * @param payType 支付方式
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public void paySuccess(String orderId, String payType) {
        paySuccess(orderId, payType, null);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public void paySuccess(String orderId, String payType, BigDecimal paidAmount) {
        if (orderId != null && orderId.startsWith("TB")) {
            tableCheckout.confirmOnline(orderId, payType, paidAmount);
            return;
        }
        StoreOrderDO dineOrder = storeOrderMapper.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getOrderId, orderId).eq(StoreOrderDO::getDineType, 1));
        if (dineOrder != null) {
            dineOrderService.confirmOnlinePayment(orderId, payType, paidAmount);
            return;
        }
        //处理充值与会员卡订单
        UserBillDO userBillDO =  billService.getOne(new LambdaQueryWrapper<UserBillDO>()
                .eq(UserBillDO::getExtendField,orderId));
        if(userBillDO != null) {
            userBillDO.setStatus(ShopCommonEnum.IS_STATUS_1.getValue());
            billService.updateById(userBillDO);
        if(BillDetailEnum.TYPE_1.getValue().equals(userBillDO.getType())){
                //充值
                userService.incMoney(userBillDO.getUid(), userBillDO.getNumber());
            }

            return;
        }

        log.info("orderId:[{}]",orderId);
        AppStoreOrderQueryVo orderInfo = getOrderInfo(orderId, null);
        log.info("orderInfo:[{}]",orderInfo);
        if(orderInfo == null){
            return;
        }

        //更新订单状态
        LambdaQueryWrapper<StoreOrderDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StoreOrderDO::getOrderId, orderId);
        StoreOrderDO storeOrder = new StoreOrderDO();
        storeOrder.setPaid(OrderInfoEnum.PAY_STATUS_1.getValue());
        storeOrder.setPayType(payType);
        storeOrder.setPayTime(LocalDateTime.now());

        this.update(storeOrder, wrapper);

        //增加用户购买次数
        userService.incPayCount(orderInfo.getUid());
        //增加状态
        storeOrderStatusService.create(orderInfo.getUid(),orderInfo.getId(), OrderLogEnum.PAY_ORDER_SUCCESS.getValue(),
                OrderLogEnum.PAY_ORDER_SUCCESS.getDesc());


        MemberUserDO userInfo = userService.getUser(orderInfo.getUid());
        //增加流水
        String payTypeMsg = PayTypeEnum.WEIXIN.getDesc();
        if (PayTypeEnum.YUE.getValue().equals(payType)) {
            payTypeMsg = PayTypeEnum.YUE.getDesc();
        }else if (PayTypeEnum.ALI.getValue().equals(payType)) {
            payTypeMsg = PayTypeEnum.ALI.getDesc();
        }else if(PayTypeEnum.CASH.getValue().equals(payType)){
            payTypeMsg = PayTypeEnum.CASH.getDesc();
        }
        billService.expend(userInfo.getId(), "购买商品",
                BillDetailEnum.CATEGORY_1.getValue(),
                BillDetailEnum.TYPE_3.getValue(),
                orderInfo.getPayPrice().doubleValue(), userInfo.getNowMoney().doubleValue(),
                payTypeMsg + orderInfo.getPayPrice() + "元购买商品");



        //发送消息队列进行推送消息,堂食不需要
        if(!OrderLogEnum.ORDER_TAKE_DESK.getValue().equals(orderInfo.getOrderType()) &&
                userInfo.getLoginType().equals(AppFromEnum.ROUNTINE.getValue())){
            List<StoreOrderCartInfoDO> storeOrderCartInfoDOList = storeOrderCartInfoService
                    .list(new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                    .eq(StoreOrderCartInfoDO::getOid,orderInfo.getId()));
            List<String> names = storeOrderCartInfoDOList.stream().map(StoreOrderCartInfoDO::getTitle)
                    .collect(Collectors.toList());
            String productName = StrUtil.join(",",names);
            weixinNoticeProducer.sendNoticeMessage(orderInfo.getUid(),WechatTempateEnum.PAY_SUCCESS.getValue(),
                    WechatTempateEnum.SUBSCRIBE.getValue(),orderInfo.getOrderId(),
                    "","","","",orderInfo.getId(),orderInfo.getNumberId(),
                    productName,orderInfo.getShopName());
        }


    }

    /**
     * 减库存增加销量
     *
     * @param productIds 商品id
     * @param numbers 商品数量
     * @param specs 商品规格
     */
    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public void deStockIncSale(List<String> productIds,List<String> numbers,List<String> specs) {


        log.info("========减库存增加销量start=========");
        //对库存加锁
        RLock lock = redissonClient.getLock(STOCK_LOCK_KEY);
        if (lock.tryLock()) {
            try {
                for (int i = 0;i < productIds.size();i++){
                    String newSku = StrUtil.replace(specs.get(i),"|",",");
                    appStoreProductService.decProductStock(Integer.valueOf(numbers.get(i)),
                            Long.valueOf(productIds.get(i)),
                            newSku, 0L, "");
                }
            }catch (Exception ex) {
                log.error("[deStockIncSale][执行异常]", ex);
                throw exception(new ErrorCode(999999,ex.getMessage()));
            } finally {
                lock.unlock();
            }
        }
    }


    /**
     * 订单列表
     *
     * @param uid   用户id
     * @param type  OrderStatusEnum
     * @param page  page
     * @param limit limit
     * @return list
     */
    @Override
    public List<AppStoreOrderQueryVo> orderList(Long uid, int type, int page, int limit) {
        LambdaQueryWrapper<StoreOrderDO> wrapper = new LambdaQueryWrapper<>();
        if (uid != null) {
            wrapper.eq(StoreOrderDO::getUid, uid);
        }
        wrapper.eq(StoreOrderDO::getIsSystemDel,ShopCommonEnum.DELETE_0.getValue()).orderByDesc(StoreOrderDO::getId);
       // wrapper.eq(StoreOrderDO::getPaid, OrderInfoEnum.PAY_STATUS_1.getValue())
                //.eq(StoreOrderDO::getRefundStatus, OrderInfoEnum.REFUND_STATUS_0.getValue())
                //.eq(StoreOrderDO::getStatus, OrderInfoEnum.STATUS_0.getValue())
               // .orderByDesc(StoreOrderDO::getId);
        switch (OrderStatusEnum.toType(type)) {
            case STATUS__1:
                break;
            //未支付
            case STATUS_0:
                wrapper.eq(StoreOrderDO::getPaid, OrderInfoEnum.PAY_STATUS_0.getValue())
                        .eq(StoreOrderDO::getRefundStatus, OrderInfoEnum.REFUND_STATUS_0.getValue())
                        .eq(StoreOrderDO::getStatus, OrderInfoEnum.STATUS_0.getValue());
                break;
            //已经支付
            case STATUS_1:
                wrapper.eq(StoreOrderDO::getPaid, OrderInfoEnum.PAY_STATUS_1.getValue())
                        .eq(StoreOrderDO::getRefundStatus, OrderInfoEnum.REFUND_STATUS_0.getValue())
                        .eq(StoreOrderDO::getStatus, OrderInfoEnum.STATUS_0.getValue());
                break;
            //待收货
            case STATUS_2:
                wrapper.eq(StoreOrderDO::getPaid, OrderInfoEnum.PAY_STATUS_1.getValue())
                        .eq(StoreOrderDO::getRefundStatus, OrderInfoEnum.REFUND_STATUS_0.getValue())
                        .eq(StoreOrderDO::getStatus, OrderInfoEnum.STATUS_1.getValue());
                break;
//            //待评价
//            case STATUS_3:
//                wrapper.eq(StoreOrderDO::getPaid, OrderInfoEnum.PAY_STATUS_1.getValue())
//                        .eq(StoreOrderDO::getRefundStatus, OrderInfoEnum.REFUND_STATUS_0.getValue())
//                        .eq(StoreOrderDO::getStatus, OrderInfoEnum.STATUS_2.getValue());
//                break;
            //已完成
            case STATUS_4:
                wrapper.eq(StoreOrderDO::getPaid, OrderInfoEnum.PAY_STATUS_1.getValue())
                        .eq(StoreOrderDO::getRefundStatus, OrderInfoEnum.REFUND_STATUS_0.getValue())
                        .ge(StoreOrderDO::getStatus, OrderInfoEnum.STATUS_2.getValue());
                break;
            //退款
            case STATUS_MINUS_3:
                String[] strs = {"1", "2"};
                wrapper.in(StoreOrderDO::getRefundStatus, Arrays.asList(strs));
                break;
            default:
        }

        Page<StoreOrderDO> pageModel = new Page<>(page, limit);
        IPage<StoreOrderDO> pageList = storeOrderMapper.selectPage(pageModel, wrapper);
        List<AppStoreOrderQueryVo> list = StoreOrderConvert.INSTANCE.convertList01(pageList.getRecords());

        return list.stream().map(this::handleOrder).collect(Collectors.toList());

    }


    /**
     * 我的堂食订单列表（新状态机）
     *
     * @param uid   用户id
     * @param scope 范围：0 当前订单 / 1 历史订单
     * @param page  page
     * @param limit limit
     * @return list
     */
    @Override
    public List<AppStoreOrderQueryVo> dineOrderList(Long uid, int scope, int page, int limit) {
        List<Integer> states = scope == 1
                ? Arrays.asList(DineOrderStateEnum.SETTLED.getValue(), DineOrderStateEnum.CANCELED.getValue(),
                        DineOrderStateEnum.REFUNDED.getValue())
                : Arrays.asList(DineOrderStateEnum.PENDING_CONFIRM.getValue(), DineOrderStateEnum.ORDERED.getValue(),
                        DineOrderStateEnum.MAKING.getValue(), DineOrderStateEnum.READY.getValue(),
                        DineOrderStateEnum.SERVED.getValue(), DineOrderStateEnum.WAIT_SETTLEMENT.getValue());
        LambdaQueryWrapper<StoreOrderDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(q -> q.eq(StoreOrderDO::getUid, uid).or().apply(
                    "dine_model = 2 AND EXISTS (SELECT 1 FROM yshop_dine_order_batch b WHERE b.order_id=yshop_store_order.id AND b.member_id={0})", uid))
                .eq(StoreOrderDO::getIsSystemDel, ShopCommonEnum.DELETE_0.getValue())
                .eq(StoreOrderDO::getDineType, 1)
                .in(StoreOrderDO::getOrderState, states)
                .orderByDesc(StoreOrderDO::getId);
        Page<StoreOrderDO> pageModel = new Page<>(page, limit);
        IPage<StoreOrderDO> pageList = storeOrderMapper.selectPage(pageModel, wrapper);
        List<AppStoreOrderQueryVo> list = StoreOrderConvert.INSTANCE.convertList01(pageList.getRecords());
        return list.stream().map(this::handleOrder).collect(Collectors.toList());
    }

    @Override
    public AppStoreOrderQueryVo getCurrentDineOrder(Long tableId) {
        StoreOrderDO order = storeOrderMapper.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getTableId, tableId)
                .eq(StoreOrderDO::getDineType, 1)
                .in(StoreOrderDO::getOrderState, Arrays.asList(DineOrderStateEnum.PENDING_CONFIRM.getValue(),
                        DineOrderStateEnum.ORDERED.getValue(), DineOrderStateEnum.MAKING.getValue(),
                        DineOrderStateEnum.READY.getValue(), DineOrderStateEnum.SERVED.getValue(),
                        DineOrderStateEnum.WAIT_SETTLEMENT.getValue()))
                .orderByDesc(StoreOrderDO::getId)
                .last("LIMIT 1"));
        return order == null ? null : handleOrder(StoreOrderConvert.INSTANCE.convert1(order));
    }

    @Override
    public AppStoreOrderQueryVo getDineOrderByTable(String orderId, Long tableId) {
        StoreOrderDO order = storeOrderMapper.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getOrderId, orderId)
                .eq(StoreOrderDO::getTableId, tableId)
                .eq(StoreOrderDO::getDineType, 1));
        if (co.yixiang.yshop.module.order.service.dineorder.DineBatchService.enabled(order)
                && !Objects.equals(order.getTableSessionId(), tableBillContext.current(tableId).sessionId())) throw exception(PARAM_ERROR);
        return order == null ? null : handleOrder(StoreOrderConvert.INSTANCE.convert1(order));
    }

    private String dineStateDesc(Integer state) {
        if (state == null) {
            return "";
        }
        for (DineOrderStateEnum e : DineOrderStateEnum.values()) {
            if (e.getValue().equals(state)) {
                return e.getDesc();
            }
        }
        return "";
    }


    /**
     * 处理订单返回的状态
     *
     * @param order order
     * @return YxStoreOrderQueryVo
     */
    @Override
    public AppStoreOrderQueryVo handleOrder(AppStoreOrderQueryVo order) {
        LambdaQueryWrapper<StoreOrderCartInfoDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StoreOrderCartInfoDO::getOid, order.getId());
        List<StoreOrderCartInfoDO> cartInfos = storeOrderCartInfoService.list(wrapper);

        order.setCartInfo(cartInfos);

        StoreShopDO storeShopDO = appStoreShopService.getById(order.getShopId());
        order.setShop(StoreShopConvert.INSTANCE.convert02(storeShopDO));

        long count = storeOrderMapper.selectCount(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getShopId,order.getShopId())
                .lt(StoreOrderDO::getCreateTime,order.getCreateTime())
                .eq(StoreOrderDO::getPaid, OrderInfoEnum.PAY_STATUS_1.getValue())
                .eq(StoreOrderDO::getRefundStatus, OrderInfoEnum.REFUND_STATUS_0.getValue())
                .eq(StoreOrderDO::getStatus, OrderInfoEnum.STATUS_0.getValue()));
        order.setPreNum(count);


        StatusDto statusDTO = new StatusDto();
        if (OrderStatusEnum.STATUS_0.getValue().equals(order.getPaid())) {
            //计算未支付到自动取消订 时间
            int offset = Integer.valueOf(String.valueOf(ShopConstants.ORDER_OUTTIME_UNPAY));
            //Date time = DateUtil.offsetMinute(order.getCreateTime()., offset);
            statusDTO.setYClass("nobuy");
            //statusDTO.setMsg(StrUtil.format("请在{}前完成支付", DateUtil.formatDateTime(time)));
            statusDTO.setType("0");
            statusDTO.setTitle("未支付");
        } else if (OrderInfoEnum.REFUND_STATUS_1.getValue().equals(order.getRefundStatus())) {
            statusDTO.setYClass("state-sqtk");
            statusDTO.setMsg("商家审核中,请耐心等待");
            statusDTO.setType("-1");
            statusDTO.setTitle("申请退款中");
        } else if (OrderInfoEnum.REFUND_STATUS_2.getValue().equals(order.getRefundStatus())) {
            statusDTO.setYClass("state-sqtk");
            statusDTO.setMsg("已为您退款,感谢您的支持");
            statusDTO.setType("-2");
            statusDTO.setTitle("已退款");
        } else if (OrderInfoEnum.STATUS_0.getValue().equals(order.getStatus())) {
            // 拼团 todo
            if (order.getPinkId() > 0) {
            } else {
                statusDTO.setYClass("state-nfh");
                statusDTO.setMsg("商家未发货,请耐心等待");
                statusDTO.setType("1");
                statusDTO.setTitle("制作中");
            }

        } else if (OrderInfoEnum.STATUS_1.getValue().equals(order.getStatus())) {
            if(OrderLogEnum.ORDER_TAKE_OUT.getValue().equals(order.getOrderType())){
                statusDTO.setTitle("配送中");
            }else{
                statusDTO.setTitle("待取餐");
            }
            statusDTO.setYClass("state-ysh");
            statusDTO.setMsg("服务商已发货");
            statusDTO.setType("2");

        } else if (OrderInfoEnum.STATUS_2.getValue().equals(order.getStatus())) {
            if(OrderLogEnum.ORDER_TAKE_OUT.getValue().equals(order.getOrderType())){
                statusDTO.setTitle("已收货");
            }else{
                statusDTO.setTitle("已取餐");
            }
            statusDTO.setYClass("state-ypj");
            statusDTO.setMsg("已收货,快去评价一下吧");
            statusDTO.setType("3");
        } else if (OrderInfoEnum.STATUS_3.getValue().equals(order.getStatus())) {
            statusDTO.setYClass("state-ytk");
            statusDTO.setMsg("交易完成,感谢您的支持");
            statusDTO.setType("4");
            statusDTO.setTitle("交易完成");
        }

        if (PayTypeEnum.WEIXIN.getValue().equals(order.getPayType())) {
            statusDTO.setPayType("微信支付");
        } else if (PayTypeEnum.YUE.getValue().equals(order.getPayType())) {
            statusDTO.setPayType("余额支付");
        } else if (PayTypeEnum.ALI.getValue().equals(order.getPayType())) {
            statusDTO.setPayType("支付宝支付");
        }else {
            statusDTO.setPayType("积分支付");
        }

        // 堂食订单：使用新状态机覆盖旧状态展示，并补充堂食状态字段
        if (Integer.valueOf(1).equals(order.getDineType())) {
            String dineTitle = dineStateDesc(order.getOrderState());
            order.setOrderStateTitle(dineTitle);
            statusDTO.setTitle(dineTitle);
            statusDTO.setMsg(null);
            statusDTO.setType(String.valueOf(order.getOrderState()));
        }

        order.setStatusDto(statusDTO);


        return order;
    }


    /**
     * 订单确认收货
     *
     * @param orderId 单号
     * @param uid     uid
     */
    @Override
    public void takeOrder(String orderId, Long uid) {
        AppStoreOrderQueryVo order = this.getOrderInfo(orderId, uid);
        if (ObjectUtil.isNull(order)) {
            throw exception(STORE_ORDER_NOT_EXISTS);
        }

        if (OrderInfoEnum.PAY_STATUS_0.getValue().equals(order.getPaid())) {
            throw exception(ORDER_STATUS_ERROR);
        }

        if (OrderInfoEnum.STATUS_3.getValue().equals(order.getStatus())){
            throw exception(ORDER_STATUS_FINISH);
        }
        order = handleOrder(order);
//        if (order.getOrderType().equals(OrderLogEnum.ORDER_TAKE_OUT.getValue())
//                && !OrderStatusEnum.STATUS_2.getValue().toString().equals(order.get_status().get_type())) {
//            throw exception(ORDER_STATUS_ERROR);
//        }



        StoreOrderDO storeOrder = new StoreOrderDO();
        storeOrder.setStatus(OrderInfoEnum.STATUS_3.getValue());
        storeOrder.setId(order.getId());
        this.updateById(storeOrder);

        //增加状态
        storeOrderStatusService.create(order.getUid(),order.getId(), OrderLogEnum.TAKE_ORDER_DELIVERY.getValue(), OrderLogEnum.TAKE_ORDER_DELIVERY.getDesc());

        // 兑礼积分仅由店长或管理员人工赠送。


        //分销计算 todo

    }

    /**
     * 申请退款
     *
     * @param explain 退款备注
     * @param Img     图片
     * @param text    理由
     * @param orderId 订单号
     * @param uid     uid
     */
    @Override
    public void orderApplyRefund(String explain, String Img, String text, String orderId, Long uid) {
        AppStoreOrderQueryVo order = this.getOrderInfo(orderId, uid);
        if (ObjectUtil.isNull(order)) {
            throw exception(STORE_ORDER_NOT_EXISTS);
        }

        if (OrderInfoEnum.REFUND_STATUS_2.getValue().equals(order.getRefundStatus())) {
            throw exception(ORDER_REFUNDED);
        }
        if (OrderInfoEnum.REFUND_STATUS_1.getValue().equals(order.getRefundStatus())) {
            throw exception(ORDER_REFUNDING);
        }


        StoreOrderDO storeOrder = new StoreOrderDO();
        storeOrder.setRefundStatus(OrderInfoEnum.REFUND_STATUS_1.getValue());
        storeOrder.setRefundReasonTime(LocalDateTime.now());
        storeOrder.setRefundReasonWapExplain(explain);
        storeOrder.setRefundReasonWapImg(Img);
        storeOrder.setRefundReasonWap(text);
        storeOrder.setId(order.getId());
        this.updateById(storeOrder);

        //增加状态
        storeOrderStatusService.create(order.getUid(),order.getId(),
                OrderLogEnum.REFUND_ORDER_APPLY.getValue(),
                "用户申请退款，原因：" + text);

        //todo 消息推送

    }



    /**
     * 删除订单
     *
     * @param orderId 单号
     * @param uid     uid
     */
    @Override
    public void removeOrder(String orderId, Long uid) {
        AppStoreOrderQueryVo order = this.getOrderInfo(orderId,  uid);
        if (order == null) {
            throw exception(STORE_ORDER_NOT_EXISTS);
        }
        order = handleOrder(order);
        if (!OrderInfoEnum.STATUS_3.getValue().equals(order.getStatus())) {
            throw exception(ORDER_NOT_DELETE);
        }

        this.removeById(order.getId());

        //增加状态
        storeOrderStatusService.create(uid,order.getId(),
                OrderLogEnum.REMOVE_ORDER.getValue(),
                OrderLogEnum.REMOVE_ORDER.getDesc());
    }

    /**
     * 未付款取消订单
     *
     * @param orderId 订单号
     * @param uid     用户id
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public void cancelOrder(String orderId, Long uid) {
        log.info("订单取消：({})",orderId);
        AppStoreOrderQueryVo order = this.getOrderInfo(orderId, uid);
        if (ObjectUtil.isNull(order)) {
            throw exception(STORE_ORDER_NOT_EXISTS);
        }
        if (Integer.valueOf(1).equals(order.getDineType())) {
            throw exception(DINE_ORDER_USE_STATE_CANCEL);
        }
        if (order.getPaid() != 0) {
            throw exception(ORDER_NOT_CANCEL);
        }


        this.regressionStock(order);

        this.regressionCoupon(order, 0);

        storeOrderMapper.deleteById(order.getId());
    }


    /**
     * 退回积分
     *
     * @param order 订单
     */
    private void regressionIntegral(AppStoreOrderQueryVo order, Integer type) {
        if (OrderInfoEnum.PAY_STATUS_1.getValue().equals(order.getPaid())
                || OrderStatusEnum.STATUS_MINUS_2.getValue().equals(order.getStatus())) {
            return;
        }

        if (order.getPayIntegral().compareTo(BigDecimal.ZERO) > 0) {
            order.setUseIntegral(order.getPayIntegral());
        }
        if (order.getUseIntegral().compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }

        if (!OrderStatusEnum.STATUS_MINUS_2.getValue().equals(order.getStatus())
                && !OrderInfoEnum.REFUND_STATUS_2.getValue().equals(order.getRefundStatus())
                && order.getBackIntegral().compareTo(BigDecimal.ZERO) > 0) {
            return;
        }

        MemberUserDO yxUser = userService.getById(order.getUid());

        //增加积分
        BigDecimal newIntegral = NumberUtil.add(order.getUseIntegral(), yxUser.getIntegral());
        yxUser.setIntegral(newIntegral);
        userService.updateById(yxUser);

        //增加流水
        billService.income(yxUser.getId(), "积分回退", BillDetailEnum.CATEGORY_2.getValue(),
                BillDetailEnum.TYPE_8.getValue(),
                order.getUseIntegral().doubleValue(),
                newIntegral.doubleValue(),
                "购买商品失败,回退积分" + order.getUseIntegral(), order.getId().toString());

        //更新回退积分
        StoreOrderDO storeOrder = new StoreOrderDO();
        storeOrder.setBackIntegral(order.getUseIntegral());
        storeOrder.setId(order.getId());
        this.updateById(storeOrder);
    }

    /**
     * 退回优惠券
     *
     * @param order 订单 todo
     */
    private void regressionCoupon(AppStoreOrderQueryVo order, Integer type) {
        if (OrderInfoEnum.PAY_STATUS_1.getValue().equals(order.getPaid())
                || OrderStatusEnum.STATUS_MINUS_2.getValue().equals(order.getStatus())) {
            return;
        }

        if (order.getCouponId() != null && order.getCouponId() > 0) {

            CouponUserDO couponUser = appCouponUserService
                    .getOne(Wrappers.<CouponUserDO>lambdaQuery()
                            .eq(CouponUserDO::getId, order.getCouponId())
                            .eq(CouponUserDO::getStatus, ShopCommonEnum.IS_STATUS_1.getValue())
                            .eq(CouponUserDO::getUserId, order.getUid()));

            if (ObjectUtil.isNotNull(couponUser)) {
                couponUser.setStatus(ShopCommonEnum.IS_STATUS_0.getValue());
                appCouponUserService.updateById(couponUser);
            }
        }
    }

    /**
     * 退回库存
     *
     * @param order 订单
     */
    private void regressionStock(AppStoreOrderQueryVo order) {
        if (OrderInfoEnum.PAY_STATUS_1.getValue().equals(order.getPaid())
                || OrderStatusEnum.STATUS_MINUS_2.getValue().equals(order.getStatus())) {
            return;
        }

        LambdaQueryWrapper<StoreOrderCartInfoDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StoreOrderCartInfoDO::getOid, order.getId());

        List<StoreOrderCartInfoDO> cartInfoList = storeOrderCartInfoService.list(wrapper);
        for (StoreOrderCartInfoDO cartInfo : cartInfoList) {
            String newSku = StrUtil.replace(cartInfo.getSpec(),"|",",");
            appStoreProductService.incProductStock(cartInfo.getNumber(), cartInfo.getProductId()
                    ,newSku, 0L, null);
        }
    }
    














}
