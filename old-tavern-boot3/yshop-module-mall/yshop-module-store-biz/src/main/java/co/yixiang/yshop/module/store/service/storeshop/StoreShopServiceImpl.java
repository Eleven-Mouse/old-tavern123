package co.yixiang.yshop.module.store.service.storeshop;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.date.DateUtil;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;

import java.util.*;
import co.yixiang.yshop.module.store.controller.admin.storeshop.vo.*;
import co.yixiang.yshop.module.store.dal.dataobject.storeshop.StoreShopDO;
import co.yixiang.yshop.framework.common.pojo.PageResult;

import co.yixiang.yshop.module.store.convert.storeshop.StoreShopConvert;
import co.yixiang.yshop.module.store.dal.mysql.storeshop.StoreShopMapper;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.store.enums.ErrorCodeConstants.*;

/**
 * 门店管理 Service 实现类
 *
 * @author yshop
 */
@Service
@Validated
public class StoreShopServiceImpl implements StoreShopService {

    @Resource
    private StoreShopMapper shopMapper;

    @Override
    public Long createShop(StoreShopCreateReqVO createReqVO) {
        if (shopMapper.selectCount() > 0) throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "单店系统只能维护现有店铺");
        createReqVO.setAdminId(Collections.emptyList());
        // 插入
        StoreShopDO shop = StoreShopConvert.INSTANCE.convert(createReqVO);
        Integer status = doShopStatus(shop.getStartTime(),shop.getEndTime());
        shop.setStatus(status);
        shopMapper.insert(shop);
        // 返回
        return shop.getId();
    }

    @Override
    public void updateShop(StoreShopUpdateReqVO updateReqVO) {

        updateReqVO.setAdminId(null);
        // 校验存在
        validateShopExists(updateReqVO.getId());
        // 更新
        StoreShopDO updateObj = StoreShopConvert.INSTANCE.convert(updateReqVO);
        Integer status = doShopStatus(updateObj.getStartTime(),updateObj.getEndTime());
        updateObj.setStatus(status);
        shopMapper.updateById(updateObj);
    }


    /**
     * 处理营业时间
     * @param startTime
     * @param endTime
     * @return
     */
    private Integer doShopStatus(Date startTime,Date endTime){
        Date now = new Date();
        Integer sH = DateUtil.hour(startTime,true);
        Integer sM = DateUtil.minute(startTime);
        Integer eH = DateUtil.hour(endTime,true);
        Integer eM = DateUtil.minute(endTime);
        Integer nH = DateUtil.hour(now,true);
        Integer nM = DateUtil.minute(now);
        if(nH < sH){
            return 0;
        }else if(eH < nH){
            return 0;
        }else if(nH == sH && sM > nM){
            return 0;
        }else if(eH == nH && eM < nM){
            return 0;
        } else{
            return 1;
        }
    }

    @Override
    public void deleteShop(Long id) {
        throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "单店系统不允许删除店铺及业务关联");
    }

    private void validateShopExists(Long id) {
        if (shopMapper.selectById(id) == null) {
            throw exception(SHOP_NOT_EXISTS);
        }
    }

    @Override
    public StoreShopDO getShop(Long id) {
        return shopMapper.selectById(id);
    }

    @Override
    public List<StoreShopDO> getShopList() {
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        LambdaQueryWrapper<StoreShopDO> wrapper = new LambdaQueryWrapper<>();
        if(shopId == 0) {
            wrapper.ge(StoreShopDO::getId,shopId);
        }else {
            wrapper.eq(StoreShopDO::getId,shopId);
        }
        return shopMapper.selectList(wrapper);
    }

    @Override
    public PageResult<StoreShopDO> getShopPage(StoreShopPageReqVO pageReqVO) {
        return shopMapper.selectPage(pageReqVO);
    }

    @Override
    public List<StoreShopDO> getShopList(StoreShopExportReqVO exportReqVO) {
        return shopMapper.selectList(exportReqVO);
    }

}
