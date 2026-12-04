package co.yixiang.yshop.module.store.service.tablet;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.dal.mysql.tablet.TabletReadMapper;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TabletStoreScopeTest {
    @Test void usesTableAssociationAndRejectsInconsistentData() {
        var read = mock(TabletReadMapper.class);
        var scope = new TabletStoreScope(read);
        when(read.tableShopIds()).thenReturn(List.of(8L), List.of(), List.of(8L, 9L));
        assertEquals(8L, scope.tableShopId());
        assertThrows(ServiceException.class, scope::tableShopId);
        assertThrows(ServiceException.class, scope::tableShopId);
    }
}
