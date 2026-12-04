package co.yixiang.yshop.module.infra.api.file;

import co.yixiang.yshop.module.infra.dal.dataobject.file.FileConfigDO;
import co.yixiang.yshop.module.infra.framework.file.core.client.db.DBFileClientConfig;
import co.yixiang.yshop.module.infra.service.file.FileConfigService;
import co.yixiang.yshop.module.infra.service.file.ProductThumbnailService;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ProductThumbnailApiImpl implements ProductThumbnailApi {

    private static final Pattern FILE_URL = Pattern.compile("^(https?://[^/?#]+(?:/[^?#]*)?)/admin-api/infra/file/([1-9][0-9]{0,18})/get/([0-9a-f]{64}\\.(?:jpg|jpeg|png))$");
    private final FileConfigService configs;
    private final ProductThumbnailService thumbnails;

    public ProductThumbnailApiImpl(FileConfigService configs, ProductThumbnailService thumbnails) {
        this.configs = configs;
        this.thumbnails = thumbnails;
    }

    @Override
    public boolean prepare(String imageUrl) throws IOException {
        FileRef ref = resolve(imageUrl);
        return ref != null && thumbnails.prepare(ref.configId(), ref.name());
    }

    @Override
    public byte[] get(String imageUrl) {
        FileRef ref = resolve(imageUrl);
        return ref == null ? null : thumbnails.get(ref.configId(), ref.name());
    }

    private FileRef resolve(String imageUrl) {
        if (imageUrl == null) return null;
        Matcher match = FILE_URL.matcher(imageUrl);
        if (!match.matches()) return null;
        long id;
        try {
            id = Long.parseLong(match.group(2));
        } catch (NumberFormatException e) {
            return null;
        }
        FileConfigDO config = configs.getFileConfig(id);
        if (config == null || !(config.getConfig() instanceof DBFileClientConfig db) || db.getDomain() == null) return null;
        String domain = db.getDomain().replaceAll("/+$", "");
        return domain.equals(match.group(1)) ? new FileRef(id, match.group(3)) : null;
    }

    private record FileRef(long configId, String name) { }
}
