package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.module.order.controller.admin.reporting.SalesLine;
import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class SalesAllocationTest {
    @Test void pennyRemainderUsesStableItemIdAndDoesNotLoseMoney(){
        var first=line(3,"1","0.01");var second=line(2,"1","0.01");var third=line(1,"1","0.01");
        SalesAllocation.apply(List.of(first,second,third));assertEquals(new BigDecimal("0.01"),third.getSalesAmount());assertEquals(new BigDecimal("0.00"),first.getSalesAmount());
        assertEquals(new BigDecimal("0.01"),first.getSalesAmount().add(second.getSalesAmount()).add(third.getSalesAmount()));
    }
    @Test void proportionalAllocationKeepsOrderTotalAcrossManyLines(){
        var lines=new ArrayList<SalesLine>();for(int id=1;id<=200;id++)lines.add(line(id,String.valueOf(id),"123.45"));
        SalesAllocation.apply(lines);assertEquals(new BigDecimal("123.45"),lines.stream().map(SalesLine::getSalesAmount).reduce(BigDecimal.ZERO,BigDecimal::add));
    }
    @Test void allFreeGiftKeepsItsCostAndPositiveReceiptWithoutWeightsIsUnknown(){
        var gift=line(1,"0","0");gift.setUnitCost(new BigDecimal("12"));SalesAllocation.apply(List.of(gift));assertEquals(new BigDecimal("-12.00"),gift.getGrossProfit());
        gift.setSettledAmount(new BigDecimal("1"));SalesAllocation.apply(List.of(gift));assertNull(gift.getSalesAmount());assertNull(gift.getGrossProfit());assertTrue(gift.getDataNote().contains("无法分摊"));
    }
    @Test void missingReceiptOrInvalidPriceDoesNotBecomeZeroRevenue(){
        var row=line(1,"1","1");row.setSettledAmount(null);SalesAllocation.apply(List.of(row));assertNull(row.getSalesAmount());
        row.setSettledAmount(BigDecimal.ONE);row.setPrice(new BigDecimal("-1"));SalesAllocation.apply(List.of(row));assertNull(row.getSalesAmount());
    }
    @Test void historicalCostMissingStaysUnknownWhileZeroIsKnown(){
        var row=line(1,"10","8");row.setUnitCost(null);SalesAllocation.apply(List.of(row));assertNull(row.getGrossProfit());
        row.setUnitCost(BigDecimal.ZERO);SalesAllocation.apply(List.of(row));assertEquals(new BigDecimal("8.00"),row.getGrossProfit());
    }
    @Test void queryRejectsPartialReversedOrOverlongDates(){
        try(var factory=Validation.buildDefaultValidatorFactory()){
            var validator=factory.getValidator();var q=new ReportQueryVO();q.setStartDate(LocalDate.of(2026,10,21));assertFalse(validator.validate(q).isEmpty());
            q.setEndDate(LocalDate.of(2026,10,20));assertFalse(validator.validate(q).isEmpty());q.setEndDate(LocalDate.of(2027,10,22));assertFalse(validator.validate(q).isEmpty());
            q.setEndDate(LocalDate.of(2026,10,21));assertTrue(validator.validate(q).isEmpty());q.setCategoryId("10 OR 1=1");assertFalse(validator.validate(q).isEmpty());
        }
    }
    private SalesLine line(long id,String price,String paid){var line=new SalesLine();line.setItemId(id);line.setOrderId(1L);line.setQuantity(1);line.setPrice(new BigDecimal(price));line.setSettledAmount(new BigDecimal(paid));line.setUnitCost(BigDecimal.ZERO);line.setUnitName("杯");return line;}
}
