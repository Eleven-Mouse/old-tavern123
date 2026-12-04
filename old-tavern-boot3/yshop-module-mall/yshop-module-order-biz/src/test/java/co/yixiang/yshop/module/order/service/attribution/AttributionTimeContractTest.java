package co.yixiang.yshop.module.order.service.attribution;

import co.yixiang.yshop.framework.jackson.core.databind.TimestampLocalDateTimeSerializer;
import co.yixiang.yshop.framework.jackson.core.databind.TimestampLocalDateTimeDeserializer;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.WorkPayrollVO;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.WorkAttendanceDO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;

class AttributionTimeContractTest {
    private ObjectMapper mapper() {
        var module=new SimpleModule();module.addSerializer(LocalDateTime.class,TimestampLocalDateTimeSerializer.INSTANCE);
        module.addDeserializer(LocalDateTime.class,TimestampLocalDateTimeDeserializer.INSTANCE);
        return new ObjectMapper().registerModule(new JavaTimeModule()).registerModule(module);
    }
    @Test void invitationExpiryIsStringEvenWithActualProjectTimestampModule() throws Exception {
        var value=new CustomerAttributionService.Invitation("abcdefghijklmnopqrst",LocalDateTime.of(2026,10,21,23,0));
        var json=mapper().readTree(mapper().writeValueAsString(value));assertEquals("2026-10-21 23:00:00",json.get("expiresAt").asText());
    }
    @Test void adminAttendanceStringTimesRoundTripWithActualProjectTimestampModule() throws Exception {
        var mapper=mapper();var expected=LocalDateTime.of(2026,10,21,18,0);
        var rate=mapper.readValue("{\"shopId\":1,\"employeeId\":3,\"hourlyRate\":25,\"effectiveFrom\":\"2026-10-21 18:00:00\"}",WorkPayrollVO.RateRequest.class);
        assertEquals(expected,rate.effectiveFrom());
        var attendance=mapper.readValue("{\"shopId\":1,\"employeeId\":3,\"startTime\":\"2026-10-21 18:00:00\",\"endTime\":\"2026-10-22 02:00:00\",\"reason\":\"实际出勤\"}",WorkPayrollVO.AttendanceRequest.class);
        assertEquals(expected,attendance.startTime());assertEquals(expected.plusHours(8),attendance.endTime());
        var row=new WorkAttendanceDO();row.setStartTime(expected);row.setEndTime(expected.plusHours(8));
        assertEquals("2026-10-21 18:00:00",mapper.readTree(mapper.writeValueAsString(row)).get("startTime").asText());
    }
}
