package co.yixiang.yshop.module.store.service.setting;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.util.json.JsonUtils;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.store.api.setting.OfflinePaymentCodeApi;
import co.yixiang.yshop.module.store.dal.dataobject.setting.OfflinePaymentCodeDO;
import co.yixiang.yshop.module.store.dal.mysql.setting.OfflinePaymentCodeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OfflinePaymentCodeService implements OfflinePaymentCodeApi {
    /** 收款码图片不限制张数；上限仅约束 JSON 总长度，与列类型 text 容量对齐。 */
    private static final int MAX_STORE_LENGTH = 60000;

    private final OfflinePaymentCodeMapper mapper;

    @Override
    public String getCode(Long shopId) {
        OfflinePaymentCodeDO value = mapper.selectOne(OfflinePaymentCodeDO::getShopId, shopId);
        return value == null ? "" : value.getCodeUrl();
    }

    public String getForAdmin(Long shopId) {
        checkShop(shopId);
        return getCode(shopId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(Long shopId, String codeUrl) {
        checkShop(shopId);
        String normalized = normalize(codeUrl);
        OfflinePaymentCodeDO value = mapper.selectOne(OfflinePaymentCodeDO::getShopId, shopId);
        if (value == null) {
            value = new OfflinePaymentCodeDO();
            value.setShopId(shopId);
            value.setCodeUrl(normalized);
            mapper.insert(value);
        } else {
            value.setCodeUrl(normalized);
            mapper.updateById(value);
        }
    }

    /**
     * 入参兼容历史单张裸 URL 与多张 JSON 数组两种格式，统一归一化为 JSON 数组字符串存储；
     * 读取端（getCode）继续返回原始字符串，由展示端按数组或单 URL 解析。
     */
    private String normalize(String codeUrl) {
        if (codeUrl == null || codeUrl.isBlank()) {
            return "";
        }
        List<String> codes;
        if (codeUrl.trim().startsWith("[")) {
            try {
                codes = JsonUtils.parseArray(codeUrl, String.class);
            } catch (Exception e) {
                throw new ServiceException(400, "收款码图片格式不正确，请重新上传");
            }
        } else {
            codes = List.of(codeUrl);
        }
        List<String> cleaned = codes.stream()
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .distinct()
                .toList();
        if (cleaned.isEmpty()) {
            return "";
        }
        String json = JsonUtils.toJsonString(cleaned);
        if (json.length() > MAX_STORE_LENGTH) {
            throw new ServiceException(400, "收款码图片内容过长，请减少图片数量");
        }
        return json;
    }

    private void checkShop(Long shopId) {
        Long allowed = SecurityFrameworkUtils.getLoginUser().getShopId();
        if (allowed != null && allowed > 0 && !allowed.equals(shopId)) {
            throw new ServiceException(403, "不能管理其他门店的收款码");
        }
    }
}
