package co.yixiang.yshop.module.infra.service.file;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.crypto.digest.DigestUtil;
import co.yixiang.yshop.module.infra.dal.dataobject.file.FileContentDO;
import co.yixiang.yshop.module.infra.dal.mysql.file.FileContentMapper;
import co.yixiang.yshop.module.infra.dal.mysql.file.ProductThumbnailLockMapper;
import co.yixiang.yshop.module.infra.framework.file.core.enums.FileStorageEnum;
import co.yixiang.yshop.module.infra.framework.file.core.utils.ProductThumbnailUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class ProductThumbnailService {

    private static final Pattern ORIGINAL_NAME = Pattern.compile("[0-9a-f]{64}\\.(jpg|jpeg|png)");
    private static final String PREFIX = "product-thumbnails/v1/";
    private final ProductThumbnailLockMapper lockMapper;
    private final FileContentMapper contentMapper;

    public ProductThumbnailService(ProductThumbnailLockMapper lockMapper, FileContentMapper contentMapper) {
        this.lockMapper = lockMapper;
        this.contentMapper = contentMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean prepare(Long configId, String originalName) throws IOException {
        if (configId == null || originalName == null || !ORIGINAL_NAME.matcher(originalName).matches()) return false;
        Integer storage = lockMapper.lockStorage(configId);
        if (!FileStorageEnum.DB.getStorage().equals(storage)) return false;
        String fileId = lockMapper.latestFileId(configId, originalName);
        if (fileId == null) return false;
        String thumbnailPath = PREFIX + originalName + "/" + fileId;
        List<FileContentDO> originals = contentMapper.selectListByConfigIdAndPath(configId, originalName);
        if (originals.isEmpty()) return false;
        byte[] original = originals.get(0).getContent();
        String expectedHash = originalName.substring(0, 64);
        for (FileContentDO file : originals) {
            if (file.getContent() == null || !DigestUtil.sha256Hex(file.getContent()).equals(expectedHash)) return false;
        }
        if (CollUtil.isNotEmpty(contentMapper.selectListByConfigIdAndPath(configId, thumbnailPath))) return true;
        byte[] thumbnail = ProductThumbnailUtils.create(original);
        if (thumbnail == null) return false;
        boolean isPng = thumbnail.length >= 2 && thumbnail[0] == (byte) 0x89 && thumbnail[1] == 'P';
        if (isPng != originalName.endsWith(".png")) return false;
        contentMapper.insert(new FileContentDO().setConfigId(configId).setPath(thumbnailPath).setContent(thumbnail));
        return true;
    }

    public byte[] get(Long configId, String originalName) {
        if (configId == null || originalName == null || !ORIGINAL_NAME.matcher(originalName).matches()) return null;
        String fileId = lockMapper.latestFileId(configId, originalName);
        if (fileId == null) return null;
        List<FileContentDO> files = contentMapper.selectListByConfigIdAndPath(configId, PREFIX + originalName + "/" + fileId);
        return files.size() == 1 ? files.get(0).getContent() : null;
    }
}
