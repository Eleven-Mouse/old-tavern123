package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.DineProductionEventDO;
import co.yixiang.yshop.module.order.dal.mysql.accounting.DineReportingMapper;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/** 出品查询只读劳动事实，不依赖工资汇总或工资启用时间。 */
@Service
@RequiredArgsConstructor
public class ProductionStatisticsService {
    private final DineReportingMapper reporting;
    private final StaffShopScope scope;
    private final AdminUserApi users;
    public record Result(List<Map<String,Object>> rows,List<DineProductionEventDO> events) {}
    @Transactional(readOnly=true)
    public Result report(ReportQueryVO query) {
        if (query.getProductId()!=null || query.getCategoryId()!=null || query.getTableId()!=null || query.getServerId()!=null)
            throw new co.yixiang.yshop.framework.common.exception.ServiceException(400,"出杯统计仅支持营业日筛选");
        Long shop=scope.resolve(query.getShopId());
        var range=DineSalesReportService.range(query,new BusinessDayRule("06:00"));
        var events=reporting.output(shop,range[0],range[1]);
        Map<String,Map<String,Object>> grouped=new TreeMap<>();
        var names=users.getUserMap(events.stream().map(DineProductionEventDO::getMakerId).distinct().toList());
        for (var e:events) {
            String key=e.getBusinessDate()+":"+e.getMakerId();
            var row=grouped.computeIfAbsent(key,k -> {
                var r=new LinkedHashMap<String,Object>(); r.put("statDate",e.getBusinessDate().toString()); r.put("makerId",e.getMakerId());
                r.put("employeeName",names.containsKey(e.getMakerId()) ? names.get(e.getMakerId()).getNickname() : "员工"+e.getMakerId());
                r.put("cupCount",0); r.put("pendingQuantity",0); return r;
            });
            if ("06:00".equals(e.getDayStart())) row.put("cupCount",Math.addExact((int)row.get("cupCount"),e.getQuantity()));
            else
                row.put("pendingQuantity",Math.addExact((int)row.get("pendingQuantity"),e.getQuantity()));
        }
        return new Result(new ArrayList<>(grouped.values()),events);
    }
}
