package co.yixiang.yshop.module.store.api.table;

import co.yixiang.yshop.module.store.service.table.TableService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TableLookupApiImpl implements TableLookupApi {
    private final TableService tables;

    @Override
    public Long getShopId(Long tableId) {
        var table = tableId == null ? null : tables.getTable(tableId);
        return table == null ? null : table.getShopId();
    }
}
