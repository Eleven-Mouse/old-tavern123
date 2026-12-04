package co.yixiang.yshop.module.order.controller.admin.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.ConsumptionLotteryAdminMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.Map;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/consumption-lottery")
@RequiredArgsConstructor
public class ConsumptionLotteryAdminController {
    private final ConsumptionLotteryAdminMapper mapper;

    @GetMapping("/page") @PreAuthorize("@ss.hasPermission('order:dine-order:query-all') and @ss.hasPermission('member:user:query')")
    public CommonResult<PageResult<Map<String, Object>>> page(
            @RequestParam(defaultValue = "1") int pageNo, @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) String orderNo, @RequestParam(required = false) Long memberId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime start,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime end,
            @RequestParam(required = false) String status) {
        if (pageNo < 1 || pageSize < 1 || pageSize > 100 || (status != null && !status.isBlank()
                && !java.util.Set.of("PENDING", "WON", "EXPIRED", "INELIGIBLE").contains(status)))
            throw new IllegalArgumentException("抽奖查询参数无效");
        var now = LocalDateTime.now();
        long count = mapper.count(orderNo, memberId, start, end, status, now);
        return success(new PageResult<>(mapper.rows(orderNo, memberId, start, end, status, now, pageSize,
                (long) (pageNo - 1) * pageSize), count));
    }
}
