package co.yixiang.yshop.module.order.api.member;

import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class MemberOrderApiImpl implements MemberOrderApi {

    @Resource
    private StoreOrderMapper storeOrderMapper;

    @Override
    public BigDecimal getPaidAmount(Long memberId) {
        return BigDecimal.valueOf(storeOrderMapper.sumPrice(memberId));
    }

}
