package co.yixiang.yshop.module.voucher.service;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.util.object.BeanUtils;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.voucher.controller.vo.*;
import co.yixiang.yshop.module.voucher.dal.mysql.VoucherReconciliationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class VoucherReconciliationService {
    private final VoucherReconciliationMapper mapper;
    public record Result(List<VoucherReconciliationRow> list, long total, VoucherReconciliationSummary summary) {}

    public Result page(VoucherReconciliationQueryVO query) {
        Long shopId = scope();
        normalize(query);
        var summary = mapper.summary(query, shopId);
        var list = mapper.rows(query, shopId, (query.getPageNo().longValue() - 1) * query.getPageSize(), query.getPageSize());
        return new Result(list, summary.getRecordCount(), summary);
    }

    public List<VoucherReconciliationExcelVO> export(VoucherReconciliationQueryVO query) {
        Long shopId = scope();
        normalize(query);
        return mapper.rows(query, shopId, 0, null).stream().map(row -> {
            var excel = BeanUtils.toBean(row, VoucherReconciliationExcelVO.class);
            excel.setResultLabel(row.getResultLabel());
            excel.setPlatformReceipt("未留存平台核销凭证，请向平台核对");
            return excel;
        }).toList();
    }

    private Long scope() {
        var user = SecurityFrameworkUtils.getLoginUser();
        if (user == null || !UserTypeEnum.ADMIN.getValue().equals(user.getUserType())) throw new ServiceException(403, "仅员工可查看验券对账");
        return user.getShopId();
    }

    private void normalize(VoucherReconciliationQueryVO query) {
        if (query.getTableCode() != null) query.setTableCode(query.getTableCode().trim());
    }
}
