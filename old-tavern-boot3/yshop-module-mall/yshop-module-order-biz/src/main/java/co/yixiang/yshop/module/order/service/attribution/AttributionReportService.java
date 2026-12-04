package co.yixiang.yshop.module.order.service.attribution;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.admin.attribution.*;
import co.yixiang.yshop.module.order.dal.dataobject.attribution.CustomerAttributionDO;
import co.yixiang.yshop.module.order.dal.mysql.attribution.*;
import co.yixiang.yshop.module.order.service.accounting.DineSalesReportService;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class AttributionReportService {
    private final CustomerAttributionMapper owners;
    private final CustomerAttributionQueryMapper queries;
    private final StaffShopScope staffScope;
    public record Result(Long shopId, @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") LocalDate startDate,
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") LocalDate endDate,
            List<AttributionSummaryVO> employees, List<AttributionSaleVO> lines) {}

    public Result report(AttributionQueryVO query) {
        Long shop = staffScope.resolve(query.getShopId());
        if (query.getProductId() != null || query.getCategoryId() != null || query.getTableId() != null || query.getServerId() != null)
            throw new ServiceException(400, "归属业绩仅支持门店、营业日和归属员工筛选");
        var range = DineSalesReportService.range(query, new BusinessDayRule("06:00"));
        var lines = queries.sales(shop, range[0], range[1]).stream()
                .filter(r -> query.getEmployeeId() == null || query.getEmployeeId().equals(r.getEmployeeId())).toList();
        lines.forEach(r -> r.setRepeatPurchase(r.getBusinessDate().isAfter(r.getBoundDate())));
        var bindings = owners.selectList(new LambdaQueryWrapper<CustomerAttributionDO>()
                .eq(CustomerAttributionDO::getShopId, shop).ge(CustomerAttributionDO::getBusinessDate, range[0])
                .le(CustomerAttributionDO::getBusinessDate, range[1])
                .eq(query.getEmployeeId() != null, CustomerAttributionDO::getEmployeeId, query.getEmployeeId()));
        var newClients = bindings.stream().collect(Collectors.groupingBy(CustomerAttributionDO::getEmployeeId, Collectors.counting()));
        var grouped = lines.stream().collect(Collectors.groupingBy(AttributionSaleVO::getEmployeeId));
        Set<Long> employees = new TreeSet<>(grouped.keySet()); employees.addAll(newClients.keySet());
        var rows = employees.stream().map(employee -> summarize(employee, newClients.getOrDefault(employee, 0L), grouped.getOrDefault(employee, List.of()))).toList();
        return new Result(shop, range[0], range[1], rows, lines);
    }

    static AttributionSummaryVO summarize(Long employee, long newClients, List<AttributionSaleVO> lines) {
        var valid = lines.stream().filter(r -> r.getAmount() != null && r.getAmount().signum() > 0).toList();
        var repeat = valid.stream().filter(r -> Boolean.TRUE.equals(r.getRepeatPurchase())).toList();
        var row = new AttributionSummaryVO(); row.setEmployeeId(employee); row.setNewClients(newClients);
        row.setConsumingMembers(valid.stream().map(AttributionSaleVO::getMemberReference).distinct().count());
        row.setOrderCount((long) valid.size()); row.setUnknownAmountOrders(lines.stream().filter(r -> r.getAmount() == null).count());
        row.setKnownAmount(sum(valid)); row.setAmount(row.getUnknownAmountOrders() > 0 ? null : row.getKnownAmount());
        row.setRepeatMembers(repeat.stream().map(AttributionSaleVO::getMemberReference).distinct().count());
        row.setRepeatOrders((long) repeat.size());
        boolean pendingRepeat = lines.stream().anyMatch(r -> Boolean.TRUE.equals(r.getRepeatPurchase()) && r.getAmount() == null);
        row.setRepeatAmount(pendingRepeat ? null : sum(repeat));
        return row;
    }
    private static BigDecimal sum(List<AttributionSaleVO> lines) {
        return lines.stream().map(AttributionSaleVO::getAmount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
