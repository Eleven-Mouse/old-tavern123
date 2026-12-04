package co.yixiang.yshop.module.store.api.setting;

/**
 * 堂食线下收款码。只保存商户提供的二维码图片地址，不处理支付。
 * 返回值为 JSON 数组字符串（如 ["url1","url2"]），兼容历史单张裸 URL；
 * 展示端按“先试 JSON 数组、失败按单 URL”解析。
 */
public interface OfflinePaymentCodeApi {
    String getCode(Long shopId);
}
