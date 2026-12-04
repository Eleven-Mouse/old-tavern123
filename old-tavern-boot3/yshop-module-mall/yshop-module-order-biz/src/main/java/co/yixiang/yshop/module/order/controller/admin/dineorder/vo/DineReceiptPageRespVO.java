package co.yixiang.yshop.module.order.controller.admin.dineorder.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import java.util.List;

@Data
@AllArgsConstructor
public class DineReceiptPageRespVO {
    private List<DineReceiptRespVO> list;
    private Long total;
    private DineReceiptSummaryVO summary;
}
