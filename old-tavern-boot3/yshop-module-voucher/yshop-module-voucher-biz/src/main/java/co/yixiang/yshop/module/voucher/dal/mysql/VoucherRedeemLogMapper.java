package co.yixiang.yshop.module.voucher.dal.mysql;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.voucher.dal.dataobject.VoucherRedeemLogDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import java.math.BigDecimal;
@Mapper public interface VoucherRedeemLogMapper extends BaseMapperX<VoucherRedeemLogDO> {
    @Select("select count(1) from yshop_voucher_redeem_log where action=2 and deleted=0")
    long selectRedeemCount();
    @Select("select coalesce(sum(amount), 0) from yshop_voucher_redeem_log where action=2 and deleted=0")
    BigDecimal selectRedeemAmount();
}
