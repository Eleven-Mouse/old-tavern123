package co.yixiang.yshop.module.order.api.attribution;

import co.yixiang.yshop.module.order.dal.dataobject.attribution.CustomerAttributionDO;
import co.yixiang.yshop.module.order.dal.mysql.attribution.CustomerAttributionMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CustomerOwnerApiImpl implements CustomerOwnerApi {
    private final CustomerAttributionMapper owners;
    private final AdminUserApi users;

    @Override
    public Owner findOwner(Long memberId) {
        CustomerAttributionDO row = owners.selectOne(new LambdaQueryWrapper<CustomerAttributionDO>()
                .eq(CustomerAttributionDO::getMemberId, memberId).last("FOR UPDATE"));
        if (row == null) return null;
        var employee = users.getUser(row.getEmployeeId());
        return new Owner(row.getShopId(), row.getEmployeeId(), employee == null ? "员工" + row.getEmployeeId() : employee.getNickname());
    }
}
