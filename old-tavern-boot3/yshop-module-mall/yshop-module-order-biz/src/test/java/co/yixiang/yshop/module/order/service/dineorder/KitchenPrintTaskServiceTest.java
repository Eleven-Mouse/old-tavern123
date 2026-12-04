package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.KitchenPrintTaskDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.KitchenPrintTaskMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class KitchenPrintTaskServiceTest {
    @BeforeAll
    static void initializeMapping() {
        var config = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        var assistant = new org.apache.ibatis.builder.MapperBuilderAssistant(config, "test");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, KitchenPrintTaskDO.class);
    }

    @Test
    void adminListDoesNotExposeClaimTokenOrSnapshot() throws Exception {
        KitchenPrintTaskMapper mapper = mock(KitchenPrintTaskMapper.class);
        KitchenPrintTaskDO task = new KitchenPrintTaskDO(); task.setId(1L); task.setClaimToken("secret"); task.setSnapshot("private");
        when(mapper.selectPage(any(PageParam.class), any())).thenReturn(new PageResult<>(List.of(task), 1L));
        var page = new KitchenPrintTaskService(mapper).page(new PageParam(), null);
        String serialized = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(page);
        assertFalse(serialized.contains("secret"));
        assertFalse(serialized.contains("private"));
        assertThrows(ServiceException.class, () -> new KitchenPrintTaskService(mapper).page(new PageParam(), "INVALID"));
    }

    @Test
    void adminQueryRequiresDedicatedPermissionAndIsDisabledByDefault() throws Exception {
        var controller = co.yixiang.yshop.module.order.controller.admin.kitchenprint.KitchenPrintAdminController.class;
        var condition = controller.getAnnotation(org.springframework.boot.autoconfigure.condition.ConditionalOnProperty.class);
        assertNotNull(condition);
        assertFalse(condition.matchIfMissing());
        var method = controller.getMethod("page", PageParam.class, String.class);
        var permission = method.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class);
        assertNotNull(permission);
        assertTrue(permission.value().contains("order:kitchen-print:query"));
        var reprint = controller.getMethod("reprint", Long.class, co.yixiang.yshop.module.order.controller.admin.kitchenprint.KitchenPrintAdminController.Reprint.class);
        assertTrue(reprint.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class).value().contains("order:kitchen-print:reprint"));
        var worker = co.yixiang.yshop.module.order.controller.admin.kitchenprint.KitchenPrintWorkerController.class;
        assertFalse(worker.getAnnotation(org.springframework.boot.autoconfigure.condition.ConditionalOnProperty.class).matchIfMissing());
        assertTrue(worker.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class).value().contains("order:kitchen-print:worker"));
    }
    @Test
    void firstTaskCarriesBatchIdentityAndSnapshot() {
        KitchenPrintTaskMapper mapper = mock(KitchenPrintTaskMapper.class);
        new KitchenPrintTaskService(mapper).createFirst(3L, 4L, "snapshot");
        var captured = org.mockito.ArgumentCaptor.forClass(KitchenPrintTaskDO.class);
        verify(mapper).insert(captured.capture());
        assertEquals(4L, captured.getValue().getOriginalBatchId());
        assertEquals("PENDING", captured.getValue().getState());
        assertEquals("snapshot", captured.getValue().getSnapshot());
    }

    @Test
    void claimReturnsTaskOnlyAfterSuccessfulConditionalUpdate() {
        KitchenPrintTaskMapper mapper = mock(KitchenPrintTaskMapper.class);
        KitchenPrintTaskDO task = new KitchenPrintTaskDO(); task.setId(1L);
        when(mapper.selectOne(any())).thenReturn(task);
        when(mapper.update(isNull(), any())).thenReturn(0, 1);
        KitchenPrintTaskDO claimed = new KitchenPrintTaskService(mapper).claim(7L);
        assertNotNull(claimed);
        assertEquals("CLAIMED", claimed.getState());
        assertEquals(7L, claimed.getClaimOwner());
        assertNotNull(claimed.getClaimToken());
    }

    @Test
    void lostClaimCannotBeReportedAsSubmitted() {
        KitchenPrintTaskMapper mapper = mock(KitchenPrintTaskMapper.class);
        when(mapper.update(isNull(), any())).thenReturn(0);
        KitchenPrintTaskService service = new KitchenPrintTaskService(mapper);
        assertThrows(ServiceException.class, () -> service.report(1L, 7L, "token", true));
        assertThrows(ServiceException.class, () -> service.report(1L, 7L, "", true));
    }

    @Test
    void competingWorkerDoesNotReceiveTask() {
        KitchenPrintTaskMapper mapper = mock(KitchenPrintTaskMapper.class);
        KitchenPrintTaskDO task = new KitchenPrintTaskDO(); task.setId(1L);
        when(mapper.selectOne(any())).thenReturn(task);
        when(mapper.update(isNull(), any())).thenReturn(0, 0);
        assertNull(new KitchenPrintTaskService(mapper).claim(8L));
    }
}
