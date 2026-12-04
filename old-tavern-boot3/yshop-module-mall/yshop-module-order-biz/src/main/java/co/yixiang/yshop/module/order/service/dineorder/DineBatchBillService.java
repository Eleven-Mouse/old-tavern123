package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.api.dineorder.*;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.*;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.*;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.math.BigDecimal;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class DineBatchBillService implements TableBillV2Api {
    private final TableBillApi bills;
    private final StoreOrderMapper orders;
    private final DineOrderBatchMapper batches;
    private final StoreOrderCartInfoMapper items;
    private final com.fasterxml.jackson.databind.ObjectMapper json;

    public Bill getCurrentBill(Long tableId) {
        return assemble(bills.getCurrentBill(tableId));
    }

    @Override
    public Bill getBillForToken(Long tableId, String token) {
        // 委托凭证绑定的营业会话读取，不能按桌号猜测最近一轮账单。
        return assemble(bills.getBillForToken(tableId, token));
    }

    private Bill assemble(TableBillApi.Bill summary) {
        List<Batch> result = new ArrayList<>();
        for (var row : summary.orders()) {
            var order = orders.selectOne(StoreOrderDO::getOrderId, row.orderNo());
            if (!DineBatchService.enabled(order)) continue;
            var details = items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getOid, order.getId()));
            for (var batch : batches.selectList(new LambdaQueryWrapper<DineOrderBatchDO>()
                    .eq(DineOrderBatchDO::getOrderId, order.getId()).orderByAsc(DineOrderBatchDO::getBatchNo))) {
                var projected = details.stream().filter(x -> Objects.equals(x.getBatchId(), batch.getId()) && x.getNumber() > 0)
                        .map(x -> new TableBillApi.Item(x.getId(), x.getTitle(), x.getSpec(), x.getNumber(), x.getPrice(),
                                x.getPrice().multiply(BigDecimal.valueOf(x.getNumber())), x.getImage(), mask(x.getCartInfo()))).toList();
                result.add(new Batch(batch.getId(), batch.getBatchNo(), row.orderNo(), batch.getState(), mask(batch.getRemark()),
                        batch.getCreateTime(), batch.getOriginalAmount(), batch.getPayableAmount(), projected, submitted(batch, projected)));
            }
        }
        return new Bill(summary, result);
    }
    private List<TableBillApi.Item> submitted(DineOrderBatchDO batch, List<TableBillApi.Item> current) {
        if (batch.getSubmittedItems() == null) return current;
        try {
            List<TableBillApi.Item> original = json.readValue(batch.getSubmittedItems(), new com.fasterxml.jackson.core.type.TypeReference<List<TableBillApi.Item>>() {});
            return original.stream().map(i -> new TableBillApi.Item(i.id(), i.title(), i.spec(), i.number(), i.unitPrice(), i.lineAmount(), i.image(), mask(i.remark()))).toList();
        } catch (Exception ex) { throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "原始点单记录无法读取，请联系服务员核对"); }
    }
    private static String mask(String value) { return value == null ? "" : value.replaceAll("\\d{7,}", "***"); }
}
