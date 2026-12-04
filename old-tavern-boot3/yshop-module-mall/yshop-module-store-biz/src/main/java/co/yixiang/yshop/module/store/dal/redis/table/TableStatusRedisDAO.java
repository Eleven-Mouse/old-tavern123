package co.yixiang.yshop.module.store.dal.redis.table;

import cn.hutool.json.JSONUtil;
import co.yixiang.yshop.framework.redis.core.RedisKeyDefine;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;
import co.yixiang.yshop.module.store.dal.redis.RedisKeyConstants;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.Map;

/**
 * 桌台实时状态 Redis DAO
 *
 * key = table:status:{shopId}（Hash，field=tableId，value=状态JSON）
 * 仅作实时展示与推送加速，MySQL 为事实源；所有操作失败只记日志，不阻断主流程
 *
 * @author yshop
 */
@Slf4j
@Repository
public class TableStatusRedisDAO implements RedisKeyConstants {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private static String key(Long shopId) {
        return String.format(TABLE_STATUS_KEY.getKeyTemplate(), shopId);
    }

    /**
     * 写入/更新单个桌台状态
     */
    public void upsert(Long shopId, TableDO table) {
        try {
            stringRedisTemplate.opsForHash().put(key(shopId), String.valueOf(table.getId()),
                    JSONUtil.toJsonStr(table));
        } catch (Exception ex) {
            log.warn("[upsert][桌台状态缓存写入失败({}/{})]", shopId, table.getId(), ex);
        }
    }

    /**
     * 移除单个桌台状态
     */
    public void remove(Long shopId, Long tableId) {
        try {
            stringRedisTemplate.opsForHash().delete(key(shopId), String.valueOf(tableId));
        } catch (Exception ex) {
            log.warn("[remove][桌台状态缓存删除失败({}/{})]", shopId, tableId, ex);
        }
    }

    /**
     * 整体覆写某门店全部桌台状态（重建缓存）
     */
    public void rebuild(Long shopId, Map<Long, TableDO> tables) {
        try {
            String redisKey = key(shopId);
            Map<String, String> hash = new HashMap<>();
            tables.forEach((tableId, table) -> hash.put(String.valueOf(tableId), JSONUtil.toJsonStr(table)));
            if (hash.isEmpty()) {
                stringRedisTemplate.delete(redisKey);
                return;
            }
            // 先删后写，保证与 MySQL 事实源一致
            stringRedisTemplate.delete(redisKey);
            stringRedisTemplate.opsForHash().putAll(redisKey, hash);
        } catch (Exception ex) {
            log.warn("[rebuild][桌台状态缓存重建失败({})]", shopId, ex);
        }
    }

    /**
     * 读取某门店全部桌台状态，Redis 异常时返回空 Map（由调用方回源 MySQL）
     */
    public Map<String, String> getMap(Long shopId) {
        try {
            Map<Object, Object> entries = stringRedisTemplate.opsForHash().entries(key(shopId));
            Map<String, String> result = new HashMap<>();
            entries.forEach((field, value) -> result.put(String.valueOf(field), String.valueOf(value)));
            return result;
        } catch (Exception ex) {
            log.warn("[getMap][桌台状态缓存读取失败({})]", shopId, ex);
            return new HashMap<>();
        }
    }

}
