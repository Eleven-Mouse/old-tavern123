package co.yixiang.yshop.module.infra.api.file;

import co.yixiang.yshop.module.infra.dal.dataobject.file.FileConfigDO;
import co.yixiang.yshop.module.infra.framework.file.core.client.db.DBFileClientConfig;
import co.yixiang.yshop.module.infra.service.file.FileConfigService;
import co.yixiang.yshop.module.infra.service.file.ProductThumbnailService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductThumbnailApiImplTest {
    @Test
    void acceptsOnlyConfiguredDatabaseDomainAndHashPath() throws Exception {
        FileConfigService configs = mock(FileConfigService.class);
        ProductThumbnailService service = mock(ProductThumbnailService.class);
        DBFileClientConfig config = new DBFileClientConfig();
        config.setDomain("https://example.test");
        when(configs.getFileConfig(4L)).thenReturn(new FileConfigDO().setConfig(config));
        String name = "a".repeat(64) + ".jpg";
        when(service.prepare(4L, name)).thenReturn(true);
        ProductThumbnailApiImpl api = new ProductThumbnailApiImpl(configs, service);
        assertTrue(api.prepare("https://example.test/admin-api/infra/file/4/get/" + name));
        assertFalse(api.prepare("https://other.test/admin-api/infra/file/4/get/" + name));
        assertFalse(api.prepare("https://example.test/admin-api/infra/file/4/get/../secret.jpg"));
        assertFalse(api.prepare("https://example.test/admin-api/infra/file/4/get/" + name + "?x=1"));
        verify(service, times(1)).prepare(4L, name);
    }
}
