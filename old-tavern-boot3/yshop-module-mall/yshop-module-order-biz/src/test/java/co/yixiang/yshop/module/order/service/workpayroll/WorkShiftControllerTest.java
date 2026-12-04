package co.yixiang.yshop.module.order.service.workpayroll;

import co.yixiang.yshop.module.order.controller.admin.workpayroll.WorkShiftController;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.WorkShiftDO;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class WorkShiftControllerTest {
    @Test void routesUseAdminAuthorityAndDoNotAcceptClientTimes() throws Exception {
        var service=mock(WorkShiftService.class); when(service.active()).thenReturn(List.of());
        var row=new WorkShiftDO(); row.setId(1L); when(service.start(3L,"clock-request")).thenReturn(row);
        var mvc=MockMvcBuilders.standaloneSetup(new WorkShiftController(service)).build();
        mvc.perform(get("/order/work-shifts/active")).andExpect(status().isOk());
        mvc.perform(post("/order/work-shifts/start").contentType("application/json").content("{\"employeeId\":3,\"requestId\":\"clock-request\"}")).andExpect(status().isOk());
        verify(service).start(3L,"clock-request");
        var auth=WorkShiftController.class.getAnnotation(PreAuthorize.class).value();
        assertTrue(auth.contains("salary:attendance:manage")); assertTrue(auth.contains("isAuthenticated()"));
        assertEquals(List.of("employeeId","requestId"),java.util.Arrays.stream(WorkShiftController.Start.class.getRecordComponents()).map(java.lang.reflect.RecordComponent::getName).toList());
    }
}
