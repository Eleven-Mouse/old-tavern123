package co.yixiang.yshop.module.voucher.service;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.voucher.controller.vo.*;
import co.yixiang.yshop.module.voucher.dal.dataobject.*;
import java.util.*;
public interface VoucherService {
    VoucherCheckDO preCheck(VoucherCheckReqVO reqVO, Long operatorId);
    VoucherRedeemLogDO check(VoucherCheckReqVO reqVO, Long operatorId);
    void cancel(VoucherCancelReqVO reqVO, Long operatorId);
    PageResult<VoucherRedeemLogDO> getPage(VoucherPageReqVO reqVO);
    List<VoucherRedeemLogDO> getTodayHistory(Long operatorId);
    int importExcel(List<VoucherImportExcelVO> rows);
    int expireVouchers();
    Map<String, Object> getStats();
}
