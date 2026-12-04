package co.yixiang.yshop.module.order.api.member;

import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.MemberConsumptionMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
public class MemberConsumptionApiImpl implements MemberConsumptionApi {
    @Resource private MemberConsumptionMapper consumptionMapper;

    @Override
    public PageResult<MemberConsumptionDTO> getPage(Long memberId, PageParam page) {
        long total = consumptionMapper.count(memberId);
        if (total == 0) return PageResult.empty();
        long offset = (long) (page.getPageNo() - 1) * page.getPageSize();
        return new PageResult<>(consumptionMapper.selectRows(memberId, page.getPageSize(), offset), total);
    }
}
