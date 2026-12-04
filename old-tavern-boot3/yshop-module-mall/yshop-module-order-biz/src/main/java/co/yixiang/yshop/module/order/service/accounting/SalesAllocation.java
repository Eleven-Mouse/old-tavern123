package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.module.order.controller.admin.reporting.SalesLine;
import java.math.*;
import java.util.*;

/** 先分整单实收，再筛商品；按最大余数分配分币，明细ID用于同余数稳定排序。 */
public final class SalesAllocation {
    private SalesAllocation() {}
    public static void apply(List<SalesLine> lines) {
        BigDecimal sum=BigDecimal.ZERO;
        for(var row:lines){
            row.setSalesAmount(null);row.setCostAmount(null);row.setGrossProfit(null);
            var original=row.getPrice()==null?null:row.getPrice().multiply(BigDecimal.valueOf(row.getQuantity()==null?0:row.getQuantity()));
            row.setOriginalAmount(original);
            if(original!=null&&original.signum()>=0) sum=sum.add(original);
        }
        var paid=lines.get(0).getSettledAmount();
        boolean valid=paid!=null&&paid.signum()>=0&&lines.stream().allMatch(r->r.getItemId()!=null&&r.getOriginalAmount()!=null&&r.getOriginalAmount().signum()>=0);
        if(valid&&(sum.signum()>0||paid.signum()==0)) {
            BigInteger cents=paid.movePointRight(2).setScale(0,RoundingMode.HALF_UP).toBigIntegerExact();
            BigInteger used=BigInteger.ZERO;var remainders=new HashMap<Long,BigDecimal>();
            for(var row:lines){
                BigDecimal exact=sum.signum()==0?BigDecimal.ZERO:new BigDecimal(cents).multiply(row.getOriginalAmount()).divide(sum,20,RoundingMode.DOWN);
                BigInteger floor=exact.toBigInteger();used=used.add(floor);row.setSalesAmount(new BigDecimal(floor,2));remainders.put(row.getItemId(),exact.subtract(new BigDecimal(floor)));
            }
            var ranked=lines.stream().sorted(Comparator.comparing((SalesLine r)->remainders.get(r.getItemId())).reversed().thenComparing(SalesLine::getItemId)).toList();
            int remaining=cents.subtract(used).intValueExact();
            for(int i=0;i<remaining;i++){var row=ranked.get(i);row.setSalesAmount(row.getSalesAmount().add(new BigDecimal("0.01")));}
        }
        for(var row:lines){
            if(row.getUnitCost()!=null&&row.getQuantity()!=null)row.setCostAmount(row.getUnitCost().multiply(BigDecimal.valueOf(row.getQuantity())));
            if(row.getCostAmount()!=null&&row.getSalesAmount()!=null)row.setGrossProfit(row.getSalesAmount().subtract(row.getCostAmount()));
            var notes=new ArrayList<String>();
            if(row.getUnitCost()==null)notes.add("成本快照缺失");if(row.getUnitName()==null||row.getUnitName().isBlank())notes.add("单位快照缺失，杯数待核对");
            if(row.getSalesAmount()==null)notes.add("实收无法分摊，需核对原始明细/金额");row.setDataNote(String.join("；",notes));
        }
    }
}
