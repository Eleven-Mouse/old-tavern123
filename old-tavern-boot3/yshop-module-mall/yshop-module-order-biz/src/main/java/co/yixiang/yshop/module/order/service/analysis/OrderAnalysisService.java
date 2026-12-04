package co.yixiang.yshop.module.order.service.analysis;

import co.yixiang.yshop.module.order.controller.admin.analysis.vo.OrderAnalysisQueryReqVO;
import co.yixiang.yshop.module.order.controller.admin.analysis.vo.OrderAnalysisExportExcelVO;
import co.yixiang.yshop.module.order.controller.admin.analysis.vo.ProductRankQueryReqVO;

import java.util.List;
import java.util.Map;

public interface OrderAnalysisService {
    List<Map<String, Object>> weekSales(OrderAnalysisQueryReqVO query);
    Map<String, Object> monthSales(OrderAnalysisQueryReqVO query);
    List<Map<String, Object>> productAnalysis(OrderAnalysisQueryReqVO query);
    List<Map<String, Object>> productRank(ProductRankQueryReqVO query);
    List<Map<String, Object>> tableAnalysis(OrderAnalysisQueryReqVO query);
    List<Map<String, Object>> serverAnalysis(OrderAnalysisQueryReqVO query);
    List<OrderAnalysisExportExcelVO> exportRows(OrderAnalysisQueryReqVO query);
}
