package co.yixiang.yshop.module.system.api.social;

import co.yixiang.yshop.module.system.api.social.dto.SocialWxJsapiSignatureRespDTO;
import co.yixiang.yshop.module.system.api.social.dto.SocialWxPhoneNumberInfoRespDTO;
import co.yixiang.yshop.module.system.enums.social.SocialTypeEnum;

/**
 * 社交应用的 API 接口
 *
 * @author yshop
 */
public interface SocialClientApi {

    /**
     * 获得社交平台的授权 URL
     *
     * @param socialType 社交平台的类型 {@link SocialTypeEnum}
     * @param userType 用户类型
     * @param redirectUri 重定向 URL
     * @return 社交平台的授权 URL
     */
    String getAuthorizeUrl(Integer socialType, Integer userType, String redirectUri);

    /**
     * 创建微信公众号 JS SDK 初始化所需的签名
     *
     * @param userType 用户类型
     * @param url 访问的 URL 地址
     * @return 签名
     */
    SocialWxJsapiSignatureRespDTO createWxMpJsapiSignature(Integer userType, String url);

    /**
     * 获得微信小程序的手机信息
     *
     * @param userType 用户类型
     * @param phoneCode 手机授权码
     * @return 手机信息
     */
    SocialWxPhoneNumberInfoRespDTO getWxMaPhoneNumberInfo(Integer userType, String phoneCode);

    /**
     * 获得微信小程序码（getUnlimited 接口，数量不限）
     *
     * @param userType 用户类型
     * @param scene 场景参数（最长 32 字符）
     * @param page 页面路径（必须已发布的小程序页面）
     * @param envVersion 要打开的小程序版本：formal 正式版 / trial 体验版 / develop 开发版
     * @return 小程序码图片 PNG 字节
     */
    byte[] getWxMaCodeUnlimitedBytes(Integer userType, String scene, String page, String envVersion);

}
