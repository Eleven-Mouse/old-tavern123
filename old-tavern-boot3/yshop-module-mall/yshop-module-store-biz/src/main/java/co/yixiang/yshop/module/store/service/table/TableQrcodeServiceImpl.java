package co.yixiang.yshop.module.store.service.table;

import cn.hutool.core.util.ZipUtil;
import co.yixiang.yshop.framework.common.util.servlet.ServletUtils;
import co.yixiang.yshop.module.store.controller.admin.table.vo.TableQrcodeRespVO;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;
import co.yixiang.yshop.module.system.api.social.SocialClientApi;
import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.*;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.store.enums.ErrorCodeConstants.TABLE_QR_GENERATE_FAIL;

/**
 * 桌码 Service 实现类
 *
 * @author yshop
 */
@Slf4j
@Service
public class TableQrcodeServiceImpl implements TableQrcodeService {

    private static final String MENU_PAGE = "pages/menu/menu";

    /**
     * 小程序码指向的版本：formal 正式版 / trial 体验版 / develop 开发版
     */
    @Value("${yshop.table.qrcode-env-version:formal}")
    private String envVersion;

    @Resource
    private TableService tableService;
    @Resource
    private SocialClientApi socialClientApi;

    @Override
    public TableQrcodeRespVO getQrcode(Long tableId) {
        TableDO table = tableService.getTable(tableId);
        if (table == null) {
            throw exception(TABLE_QR_GENERATE_FAIL);
        }
        return buildQrcode(table);
    }

    @Override
    public List<TableQrcodeRespVO> getQrcodeList(Long shopId) {
        List<TableQrcodeRespVO> result = new ArrayList<>();
        for (TableDO table : tableService.getTableList(shopId)) {
            result.add(buildQrcode(table));
        }
        return result;
    }

    @Override
    public void batchExport(Long shopId, HttpServletResponse response) throws java.io.IOException {
        List<TableQrcodeRespVO> qrcodes = getQrcodeList(shopId);
        // 每桌一个 PNG，文件名 = 区域-桌号；生成失败的写同 placeholders 文本便于排查
        Map<String, byte[]> files = new TreeMap<>();
        List<String> failed = new ArrayList<>();
        for (TableQrcodeRespVO qrcode : qrcodes) {
            String fileName = (qrcode.getAreaName() == null ? "" : qrcode.getAreaName() + "-") + qrcode.getTableCode();
            if (qrcode.getQrcodeBase64() != null) {
                files.put(fileName + ".png", Base64.getDecoder().decode(qrcode.getQrcodeBase64()));
            } else {
                failed.add(fileName + "（qrToken=" + qrcode.getQrToken() + "）：小程序码生成失败，请检查小程序配置");
            }
        }
        if (!failed.isEmpty()) {
            files.put("生成失败清单.txt", String.join("\n", failed).getBytes());
        }
        // 构建 zip 包（参照 CodegenController.downloadCodegen 模式）
        String[] paths = files.keySet().toArray(new String[0]);
        ByteArrayInputStream[] ins = files.values().stream().map(ByteArrayInputStream::new)
                .toArray(ByteArrayInputStream[]::new);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ZipUtil.zip(outputStream, paths, ins);
        ServletUtils.writeAttachment(response, "桌码-" + (shopId == null ? "all" : shopId) + ".zip",
                outputStream.toByteArray());
    }

    private TableQrcodeRespVO buildQrcode(TableDO table) {
        TableQrcodeRespVO vo = new TableQrcodeRespVO();
        vo.setTableId(table.getId());
        vo.setTableCode(table.getTableCode());
        vo.setAreaName(table.getAreaName());
        vo.setQrToken(table.getQrToken());
        try {
            byte[] bytes = socialClientApi.getWxMaCodeUnlimitedBytes(
                    UserTypeEnum.MEMBER.getValue(), "t=" + table.getQrToken(), MENU_PAGE, envVersion);
            vo.setQrcodeBase64(Base64.getEncoder().encodeToString(bytes));
        } catch (Exception ex) {
            // 未配置小程序 / 小程序未发布时降级：返回空图片，前端用 H5 链接二维码兜底
            log.warn("[buildQrcode][桌台({}) 小程序码生成失败，降级为 H5 链接二维码]", table.getId(), ex);
        }
        return vo;
    }

}
