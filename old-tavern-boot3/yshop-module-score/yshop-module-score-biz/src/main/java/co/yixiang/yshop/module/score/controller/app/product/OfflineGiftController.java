package co.yixiang.yshop.module.score.controller.app.product;

import co.yixiang.yshop.framework.common.pojo.*;
import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.score.dal.dataobject.offline.OfflineRedemptionDO;
import co.yixiang.yshop.module.score.dal.dataobject.scoreproduct.ScoreProductDO;
import co.yixiang.yshop.module.score.dal.mysql.offline.OfflineRedemptionMapper;
import co.yixiang.yshop.module.score.dal.mysql.scoreproduct.ScoreProductMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/score/offline")
public class OfflineGiftController {
    @Resource private ScoreProductMapper products;
    @Resource private OfflineRedemptionMapper orders;
    @GetMapping("/gifts") @PreAuthenticated
    public CommonResult<PageResult<ScoreProductDO>> gifts(@Valid PageParam page) {
        return success(products.selectPage(page, new LambdaQueryWrapper<ScoreProductDO>().eq(ScoreProductDO::getIsSwitch, 1).orderByDesc(ScoreProductDO::getId)));
    }
    @GetMapping("/history") @PreAuthenticated
    public CommonResult<PageResult<OfflineRedemptionDO>> history(@Valid PageParam page) {
        return success(orders.selectPage(page, new LambdaQueryWrapper<OfflineRedemptionDO>().eq(OfflineRedemptionDO::getMemberId, getLoginUserId()).orderByDesc(OfflineRedemptionDO::getId)));
    }
}
