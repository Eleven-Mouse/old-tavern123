package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.ConsumptionLotteryEntryDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.ConsumptionLotteryEntryMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.ConsumptionLotteryOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.dineorder.ConsumptionLotteryDrawService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/consumption-lottery")
@RequiredArgsConstructor
public class AppConsumptionLotteryController {
    private final ConsumptionLotteryEntryMapper entries;
    private final ConsumptionLotteryOrderMapper snapshots;
    private final StoreOrderMapper orders;
    private final ConsumptionLotteryDrawService draws;

    @GetMapping("/page") @PreAuthenticated
    public CommonResult<PageResult<Map<String, Object>>> page(@Valid PageParam page) {
        var result = entries.selectPage(page, new LambdaQueryWrapper<ConsumptionLotteryEntryDO>()
                .eq(ConsumptionLotteryEntryDO::getMemberId, getLoginUserId())
                .eq(ConsumptionLotteryEntryDO::getQualified, 1).orderByDesc(ConsumptionLotteryEntryDO::getId));
        return success(new PageResult<>(result.getList().stream().map(this::describe).toList(), result.getTotal()));
    }

    @PostMapping("/draw") @PreAuthenticated
    public CommonResult<Map<String, Object>> draw(@RequestParam Long id) {
        return success(describe(draws.draw(id, getLoginUserId())));
    }

    private Map<String, Object> describe(ConsumptionLotteryEntryDO entry) {
        var snapshot = snapshots.selectById(entry.getLotteryOrderId());
        var order = orders.selectById(entry.getOrderId());
        if (snapshot == null || order == null) throw new IllegalStateException("抽奖记录关联缺失");
        long remaining = Math.max(0, Duration.between(LocalDateTime.now(), snapshot.getDeadlineAt()).toMillis());
        String status = entry.getPrizeAmount() != null ? "WON" : remaining > 0 ? "PENDING" : "EXPIRED";
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", entry.getId()); result.put("orderNo", order.getOrderId());
        result.put("status", status); result.put("remainingMillis", remaining);
        result.put("deadlineAt", snapshot.getDeadlineAt()); result.put("prizeAmount", entry.getPrizeAmount());
        result.put("grantStatus", entry.getPrizeAmount() == null ? null : "DONE".equals(entry.getGrantStatus()) ? "DONE" : "PENDING");
        return result;
    }
}
