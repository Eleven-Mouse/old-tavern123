package co.yixiang.yshop.module.store.service.storeshop;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.controller.admin.storeshop.vo.StoreShopCreateReqVO;
import co.yixiang.yshop.module.store.controller.admin.storeshop.vo.StoreShopUpdateReqVO;
import co.yixiang.yshop.module.store.dal.dataobject.storeshop.StoreShopDO;
import co.yixiang.yshop.module.store.dal.mysql.storeshop.StoreShopMapper;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.Date;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StoreShopSingleStoreTest {
    final StoreShopMapper shops=mock(StoreShopMapper.class);
    final StoreShopServiceImpl service=new StoreShopServiceImpl();
    @BeforeEach void setup() { ReflectionTestUtils.setField(service,"shopMapper",shops); }

    @Test void updatingShopWithoutAdminBindingDoesNotFailOrRewriteLegacyBinding() {
        when(shops.selectById(1L)).thenReturn(new StoreShopDO().setId(1L));
        var req=new StoreShopUpdateReqVO(); req.setId(1L); req.setStartTime(new Date()); req.setEndTime(new Date());
        service.updateShop(req);
        verify(shops).updateById(argThat((StoreShopDO shop)->shop.getId().equals(1L) && shop.getAdminId()==null));
    }
    @Test void legacyPayloadCannotChangeAdminAssociation() {
        when(shops.selectById(1L)).thenReturn(new StoreShopDO().setId(1L));
        var req=new StoreShopUpdateReqVO(); req.setId(1L); req.setStartTime(new Date()); req.setEndTime(new Date()); req.setAdminId(List.of("999"));
        service.updateShop(req);
        verify(shops).updateById(argThat((StoreShopDO shop)->shop.getAdminId()==null));
    }
    @Test void cannotCreateSecondShopOrDeleteOnlyShop() {
        when(shops.selectCount()).thenReturn(1L);
        assertThrows(ServiceException.class,()->service.createShop(new StoreShopCreateReqVO()));
        assertThrows(ServiceException.class,()->service.deleteShop(1L));
        verify(shops,never()).deleteById(anyLong());
    }
}
