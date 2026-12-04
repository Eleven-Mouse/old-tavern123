package co.yixiang.yshop.module.system.service.permission;

import co.yixiang.yshop.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;
import co.yixiang.yshop.module.system.dal.dataobject.oauth2.OAuth2RefreshTokenDO;
import co.yixiang.yshop.module.system.dal.mysql.oauth2.OAuth2AccessTokenMapper;
import co.yixiang.yshop.module.system.dal.mysql.oauth2.OAuth2RefreshTokenMapper;
import co.yixiang.yshop.module.system.dal.redis.oauth2.OAuth2AccessTokenRedisDAO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class StaffSessionRevocationService {
    @Resource private OAuth2AccessTokenMapper tokens;
    @Resource private OAuth2RefreshTokenMapper refreshTokens;
    @Resource private OAuth2AccessTokenRedisDAO cache;

    public void revoke(Long userId) {
        var scope = new LambdaQueryWrapper<OAuth2AccessTokenDO>().eq(OAuth2AccessTokenDO::getUserId, userId)
                .eq(OAuth2AccessTokenDO::getUserType, 2);
        Set<String> values = tokens.selectList(scope).stream().map(OAuth2AccessTokenDO::getAccessToken).collect(Collectors.toSet());
        tokens.delete(scope);
        refreshTokens.delete(new LambdaQueryWrapper<OAuth2RefreshTokenDO>().eq(OAuth2RefreshTokenDO::getUserId, userId)
                .eq(OAuth2RefreshTokenDO::getUserType, 2));
        if (values.isEmpty()) return;
        if (!TransactionSynchronizationManager.isSynchronizationActive()) { cache.deleteList(values); return; }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { cache.deleteList(values); }
        });
    }
}
