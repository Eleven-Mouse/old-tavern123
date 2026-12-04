package co.yixiang.yshop.module.infra.api.file;

import co.yixiang.yshop.module.infra.dal.dataobject.file.FileDO;
import co.yixiang.yshop.module.infra.dal.mysql.file.FileMapper;
import co.yixiang.yshop.module.infra.framework.file.core.utils.ProductThumbnailUtils;
import co.yixiang.yshop.module.infra.service.file.FileService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

@Service
public class BottlePhotoApiImpl implements BottlePhotoApi {
    @Resource private FileMapper files;
    @Resource private FileService fileService;

    @Override
    public byte[] thumbnail(String url) {
        if (url == null || url.isBlank()) return null;
        FileDO file = files.selectOne(new LambdaQueryWrapper<FileDO>().eq(FileDO::getUrl, url)
                .orderByDesc(FileDO::getId).last("LIMIT 1"));
        if (file == null || !url.equals(file.getUrl()) || file.getSize() == null || file.getSize() <= 0 || file.getSize() > 5 * 1024 * 1024) return null;
        try {
            byte[] original = fileService.getFileContent(file.getConfigId(), file.getPath());
            return original == null || original.length > 5 * 1024 * 1024 ? null : ProductThumbnailUtils.create(original);
        } catch (Exception ex) {
            return null;
        }
    }
}
