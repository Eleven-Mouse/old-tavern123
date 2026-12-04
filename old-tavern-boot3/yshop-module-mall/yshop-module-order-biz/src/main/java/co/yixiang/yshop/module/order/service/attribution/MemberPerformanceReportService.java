package co.yixiang.yshop.module.order.service.attribution;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.admin.attribution.AttributionQueryVO;
import co.yixiang.yshop.module.order.dal.mysql.attribution.MemberPerformanceQueryMapper;
import co.yixiang.yshop.module.order.service.accounting.DineSalesReportService;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MemberPerformanceReportService {
    private final MemberPerformanceQueryMapper mapper;
    private final StaffShopScope scope;

    @Transactional(readOnly = true)
    public List<MemberPerformanceQueryMapper.Row> report(AttributionQueryVO query) {
        Long shop = scope.resolve(query.getShopId());
        if (query.getProductId() != null || query.getCategoryId() != null || query.getTableId() != null || query.getServerId() != null)
            throw new ServiceException(400, "会员业绩仅支持门店、营业日和归属员工筛选");
        var range = DineSalesReportService.range(query, new BusinessDayRule("06:00"));
        return mapper.list(shop, query.getEmployeeId(), range[0], range[1]);
    }
}
