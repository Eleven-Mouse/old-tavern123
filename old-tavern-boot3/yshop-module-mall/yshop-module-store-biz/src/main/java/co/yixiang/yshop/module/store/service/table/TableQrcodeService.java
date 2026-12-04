package co.yixiang.yshop.module.store.service.table;

import jakarta.servlet.http.HttpServletResponse;

import java.util.List;

import co.yixiang.yshop.module.store.controller.admin.table.vo.TableQrcodeRespVO;

/**
 * 桌码 Service 接口
 *
 * 小程序码 scene = "t=<qrToken>"（微信 getUnlimited 接口，scene 上限 32 字符，
 * 因此 qr_token 统一为 30 位），page = 点单页 pages/menu/menu
 *
 * @author yshop
 */
public interface TableQrcodeService {

    /**
     * 获得单个桌码（PNG base64）
     *
     * @param tableId 桌台id
     * @return 桌码信息
     */
    TableQrcodeRespVO getQrcode(Long tableId);

    /**
     * 批量导出桌码 zip（每桌一张 PNG，可直接打印）
     *
     * @param shopId   门店id
     * @param response HTTP 响应
     */
    void batchExport(Long shopId, HttpServletResponse response) throws java.io.IOException;

    /**
     * 批量获得桌码列表
     *
     * @param shopId 门店id
     * @return 桌码列表（生成失败的 qrcodeBase64 为空）
     */
    List<TableQrcodeRespVO> getQrcodeList(Long shopId);

}
