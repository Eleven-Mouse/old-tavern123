package co.yixiang.yshop.module.order.service.salary;

import co.yixiang.yshop.module.order.dal.dataobject.salary.BartenderSalaryStatDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.salary.BartenderSalaryStatMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 以出品确认时间作为营业日，按主调分别计算月度封顶。 */
@Service
public class BartenderSalaryServiceImpl implements BartenderSalaryService {

    private static final BigDecimal DAILY_BASE = BigDecimal.valueOf(200);
    private static final BigDecimal MONTHLY_CAP = BigDecimal.valueOf(5000);

    @Resource private StoreOrderMapper orderMapper;
    @Resource private StoreOrderCartInfoMapper itemMapper;
    @Resource private BartenderSalaryStatMapper statMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recalculate(YearMonth month) {
        LocalDateTime start = month.atDay(1).atStartOfDay();
        LocalDateTime end = month.plusMonths(1).atDay(1).atStartOfDay();
        statMapper.delete(new LambdaQueryWrapper<BartenderSalaryStatDO>()
                .ge(BartenderSalaryStatDO::getStatDate, month.atDay(1))
                .lt(BartenderSalaryStatDO::getStatDate, month.plusMonths(1).atDay(1)));
        List<StoreOrderDO> orders = orderMapper.selectList(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getDineType, 1));
        if (orders.isEmpty()) return;
        Map<Long, Long> shopIds = orders.stream().collect(Collectors.toMap(StoreOrderDO::getId, StoreOrderDO::getShopId));
        List<StoreOrderCartInfoDO> items = itemMapper.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                .in(StoreOrderCartInfoDO::getOid, shopIds.keySet())
                .isNotNull(StoreOrderCartInfoDO::getMakerId)
                .ge(StoreOrderCartInfoDO::getMadeTime, start).lt(StoreOrderCartInfoDO::getMadeTime, end)
                .gt(StoreOrderCartInfoDO::getNumber, 0));
        Map<DailyMaker, Integer> cups = new HashMap<>();
        for (StoreOrderCartInfoDO item : items) {
            Long shopId = shopIds.get(item.getOid());
            if (shopId == null) continue;
            DailyMaker key = new DailyMaker(shopId, item.getMakerId(), item.getMadeTime().toLocalDate());
            cups.merge(key, item.getNumber(), Integer::sum);
        }
        Map<Maker, BigDecimal> monthTotals = new HashMap<>();
        cups.entrySet().stream().sorted(Map.Entry.comparingByKey(Comparator.comparing(DailyMaker::statDate)))
                .forEach(entry -> save(entry.getKey(), entry.getValue(), monthTotals));
    }

    @Override
    public List<Map<String, Object>> getMonth(YearMonth month, Long shopId) {
        List<BartenderSalaryStatDO> stats = statMapper.selectList(new LambdaQueryWrapper<BartenderSalaryStatDO>()
                .eq(shopId != null && shopId > 0, BartenderSalaryStatDO::getShopId, shopId)
                .ge(BartenderSalaryStatDO::getStatDate, month.atDay(1))
                .lt(BartenderSalaryStatDO::getStatDate, month.plusMonths(1).atDay(1)));
        return stats.stream().collect(Collectors.groupingBy(BartenderSalaryStatDO::getMakerId)).entrySet().stream().map(entry -> {
            List<BartenderSalaryStatDO> daily = new ArrayList<>(entry.getValue());
            daily.sort(Comparator.comparing(BartenderSalaryStatDO::getStatDate));
            Map<String, Object> row = new HashMap<>();
            row.put("makerId", entry.getKey());
            row.put("cupCount", daily.stream().map(BartenderSalaryStatDO::getCupCount).reduce(0, Integer::sum));
            row.put("workDays", daily.size());
            row.put("baseAmount", daily.stream().map(BartenderSalaryStatDO::getBaseAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
            row.put("tierAmount", daily.stream().map(BartenderSalaryStatDO::getTierAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
            row.put("totalAmount", daily.stream().map(BartenderSalaryStatDO::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
            return row;
        }).sorted(Comparator.comparing(row -> (BigDecimal) row.get("totalAmount"), Comparator.reverseOrder())).toList();
    }

    @Override
    public List<Map<String, Object>> getDaily(LocalDate startDate, LocalDate endDate, Long shopId) {
        return statMapper.selectList(new LambdaQueryWrapper<BartenderSalaryStatDO>()
                        .eq(shopId != null && shopId > 0, BartenderSalaryStatDO::getShopId, shopId)
                        .ge(BartenderSalaryStatDO::getStatDate, startDate)
                        .le(BartenderSalaryStatDO::getStatDate, endDate))
                .stream().sorted(Comparator.comparing(BartenderSalaryStatDO::getStatDate)
                        .thenComparing(BartenderSalaryStatDO::getMakerId))
                .map(stat -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("statDate", stat.getStatDate());
                    row.put("makerId", stat.getMakerId());
                    row.put("cupCount", stat.getCupCount());
                    row.put("baseAmount", stat.getBaseAmount());
                    row.put("tierAmount", stat.getTierAmount());
                    row.put("totalAmount", stat.getTotalAmount());
                    return row;
                }).toList();
    }

    private void save(DailyMaker key, int cupCount, Map<Maker, BigDecimal> monthTotals) {
        BigDecimal tier = cupCount >= 50 ? BigDecimal.valueOf(300) : cupCount >= 30 ? BigDecimal.valueOf(200)
                : cupCount >= 15 ? BigDecimal.valueOf(100) : BigDecimal.ZERO;
        BigDecimal raw = DAILY_BASE.add(tier);
        Maker maker = new Maker(key.shopId(), key.makerId());
        BigDecimal paidBefore = monthTotals.getOrDefault(maker, BigDecimal.ZERO);
        BigDecimal total = raw.min(MONTHLY_CAP.subtract(paidBefore).max(BigDecimal.ZERO));
        monthTotals.put(maker, paidBefore.add(total));
        BartenderSalaryStatDO stat = new BartenderSalaryStatDO();
        stat.setShopId(key.shopId()); stat.setMakerId(key.makerId()); stat.setStatDate(key.statDate()); stat.setCupCount(cupCount);
        stat.setBaseAmount(DAILY_BASE.min(total)); stat.setTierAmount(total.subtract(stat.getBaseAmount())); stat.setTotalAmount(total);
        statMapper.insert(stat);
    }

    private record DailyMaker(Long shopId, Long makerId, LocalDate statDate) { }
    private record Maker(Long shopId, Long makerId) { }
}
