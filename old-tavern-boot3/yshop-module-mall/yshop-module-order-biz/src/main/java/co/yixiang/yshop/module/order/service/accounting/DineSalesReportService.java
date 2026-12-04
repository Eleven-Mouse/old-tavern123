package co.yixiang.yshop.module.order.service.accounting;

import com.fasterxml.jackson.annotation.JsonFormat;

import co.yixiang.yshop.module.product.api.accounting.ProductAccountingApi;

import co.yixiang.yshop.module.order.controller.admin.reporting.*;
import co.yixiang.yshop.module.order.dal.mysql.accounting.DineReportingMapper;
import co.yixiang.yshop.module.store.api.setting.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly=true)
public class DineSalesReportService {
    private final DineReportingMapper mapper;
    private final StoreBusinessDayApi businessDays;
    private final ProductAccountingApi products;
    private final StaffShopScope staffScope;
    public record Summary(long orderCount,int quantity,int cupCount,int unknownUnitQuantity,long missingCostLines,long unallocatedLines,BigDecimal salesAmount,BigDecimal knownSalesAmount,BigDecimal costAmount,BigDecimal grossProfit) {}
    public record Group(Long id,String name,Summary summary,BigDecimal averageAmount,Integer peakHour,long customerCount,long bindingEventCount) {}
    public record Result(@JsonFormat(shape=JsonFormat.Shape.STRING,pattern="yyyy-MM-dd") LocalDate startDate,@JsonFormat(shape=JsonFormat.Shape.STRING,pattern="yyyy-MM-dd") LocalDate endDate,String dayStart,List<SalesLine> lines,Summary summary,List<Group> products,List<Group> tables,List<Group> servers,List<Group> previousProducts,long excludedUnknownCategoryLines) {}
    private record Selected(List<SalesLine> lines,Set<Long> bindingOrderIds,long unknownCategoryLines) {}

    public Result report(ReportQueryVO query) {
        Long shop=staffScope.resolve(query.getShopId());var rule=businessDays.getRule(shop);var range=range(query,rule);
        var selected=read(query,shop,rule,range[0],range[1]);
        var lines=selected.lines();
        var previous="week".equals(query.getPeriod())?productGroups(read(query,shop,rule,range[0].minusWeeks(1),range[1].minusWeeks(1)).lines(),shop,query):List.<Group>of();
        var servers=new LinkedHashMap<Long,Group>();groups(lines,SalesLine::getServerId,r->String.valueOf(r.getServerId())).forEach(g->servers.put(g.id(),g));
        var orderIds=selected.bindingOrderIds();
        var bindings=mapper.bindings(shop,rule.startsAt(range[0]),rule.startsAt(range[1].plusDays(1))).stream().filter(b->orderIds.contains(b.orderId()))
                .filter(b->query.getServerId()==null||query.getServerId().equals(b.operatorId())).collect(Collectors.groupingBy(DineReportingMapper.Binding::operatorId,Collectors.counting()));
        bindings.forEach((id,count)->{var old=servers.getOrDefault(id,new Group(id,String.valueOf(id),summarize(List.of()),null,null,0,0));servers.put(id,new Group(old.id(),old.name(),old.summary(),old.averageAmount(),old.peakHour(),old.customerCount(),count));});
        return new Result(range[0],range[1],rule.startTime(),lines,summarize(lines),productGroups(lines,shop,query),groups(lines,SalesLine::getTableId,SalesLine::getTableCode),servers.values().stream().sorted(Comparator.comparing(Group::id)).toList(),previous,selected.unknownCategoryLines());
    }

    private Selected read(ReportQueryVO query, Long shop, BusinessDayRule rule, LocalDate start, LocalDate end) {
        var all = mapper.sales(shop, rule.startsAt(start), rule.startsAt(end.plusDays(1)));
        all.stream().collect(Collectors.groupingBy(line -> line.getBatchId() == null ? "order:" + line.getOrderId() : "batch:" + line.getBatchId(), LinkedHashMap::new, Collectors.toList()))
                .values().forEach(SalesAllocation::apply);
        var candidates = all.stream()
                .filter(row -> query.getProductId() == null || query.getProductId().equals(row.getProductId()))
                .filter(row -> query.getTableId() == null || query.getTableId().equals(row.getTableId())).toList();
        long unknown = query.getCategoryId() == null ? 0 : candidates.stream()
                .filter(row -> row.getCategoryId() == null || row.getCategoryId().isBlank())
                .filter(row -> query.getServerId() == null || query.getServerId().equals(row.getServerId())).count();
        var matchingCategory = candidates.stream().filter(row -> query.getCategoryId() == null
                || row.getCategoryId() != null && Arrays.stream(row.getCategoryId().split(","))
                .map(String::trim).anyMatch(query.getCategoryId()::equals)).toList();
        var bindingOrders = matchingCategory.stream().map(SalesLine::getOrderId).collect(Collectors.toSet());
        var lines = matchingCategory.stream().filter(row -> query.getServerId() == null
                || query.getServerId().equals(row.getServerId())).toList();
        return new Selected(lines, bindingOrders, unknown);
    }

    static List<Group> groups(List<SalesLine> lines,Function<SalesLine,Long> key,Function<SalesLine,String> name){
        return lines.stream().filter(r->key.apply(r)!=null).collect(Collectors.groupingBy(key)).entrySet().stream()
                .map(e->{var summary=summarize(e.getValue());var orders=e.getValue().stream().collect(Collectors.toMap(SalesLine::getOrderId,Function.identity(),(a,b)->a));
                    Integer peak=orders.values().stream().filter(r->r.getCreateTime()!=null).collect(Collectors.groupingBy(r->r.getCreateTime().getHour(),Collectors.counting())).entrySet().stream().sorted(Map.Entry.<Integer,Long>comparingByValue().reversed().thenComparing(Map.Entry::getKey)).map(Map.Entry::getKey).findFirst().orElse(null);
                    long members=e.getValue().stream().map(SalesLine::getMemberId).filter(id->id!=null&&id>0).distinct().count();
                    return new Group(e.getKey(),name.apply(e.getValue().get(0)),summary,summary.salesAmount()==null?null:summary.salesAmount().divide(BigDecimal.valueOf(summary.orderCount()),2,java.math.RoundingMode.HALF_UP),peak,members,0);})
                .sorted(Comparator.comparing((Group g)->g.summary().quantity()).reversed().thenComparing(Group::id)).toList();
    }
    private List<Group> productGroups(List<SalesLine> lines,Long shop,ReportQueryVO query){
        var result=new LinkedHashMap<Long,Group>();groups(lines,SalesLine::getProductId,SalesLine::getTitle).forEach(g->result.put(g.id(),g));
        for(var product:products.listOnSale(shop)){
            if(query.getProductId()!=null&&!query.getProductId().equals(product.productId()))continue;
            if(query.getCategoryId()!=null&&(product.categoryId()==null||Arrays.stream(product.categoryId().split(",")).map(String::trim).noneMatch(query.getCategoryId()::equals)))continue;
            result.putIfAbsent(product.productId(),new Group(product.productId(),product.name(),summarize(List.of()),null,null,0,0));
        }
        return result.values().stream().sorted(Comparator.comparing((Group g)->g.summary().quantity()).reversed().thenComparing(Group::id)).toList();
    }
    static Summary summarize(List<SalesLine> lines){
        BigDecimal net=BigDecimal.ZERO,cost=BigDecimal.ZERO;long missing=0,unallocated=0;int quantity=0,cups=0,unknown=0;
        for(var r:lines){int n=r.getQuantity()==null?0:r.getQuantity();quantity+=n;if("杯".equals(r.getUnitName()))cups+=n;else if(r.getUnitName()==null||r.getUnitName().isBlank())unknown+=n;
            if(r.getSalesAmount()==null)unallocated++;else net=net.add(r.getSalesAmount());if(r.getCostAmount()==null)missing++;else cost=cost.add(r.getCostAmount());}
        return new Summary(lines.stream().map(SalesLine::getOrderId).distinct().count(),quantity,cups,unknown,missing,unallocated,unallocated==0?net:null,net,missing==0?cost:null,missing==0&&unallocated==0?net.subtract(cost):null);
    }
    public static LocalDate[] range(ReportQueryVO q,BusinessDayRule rule){
        if(q.getStartDate()!=null)return new LocalDate[]{q.getStartDate(),q.getEndDate()};
        var end=rule.dateOf(LocalDateTime.now());var start="month".equals(q.getPeriod())?end.withDayOfMonth(1):"week".equals(q.getPeriod())?end.with(DayOfWeek.MONDAY):end.minusDays(29);
        return new LocalDate[]{start,end};
    }
}
