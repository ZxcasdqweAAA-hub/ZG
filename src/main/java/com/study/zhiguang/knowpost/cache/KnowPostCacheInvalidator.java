package com.study.zhiguang.knowpost.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.study.zhiguang.knowpost.api.dto.FeedPageResponse;
import com.study.zhiguang.knowpost.api.dto.KnowPostDetailResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

@Component
public class KnowPostCacheInvalidator {
    private static final Logger log = LoggerFactory.getLogger(KnowPostCacheInvalidator.class);
    private static final int DETAIL_LAYOUT_VERSION = 1;
    private static final String LOCAL_PREFIX = "local|";
    private static final String IDS_PREFIX = "ids|";

    private final StringRedisTemplate redis;
    private final Cache<String, FeedPageResponse> feedPublicCache;
    private final Cache<String, KnowPostDetailResponse> detailCache;

    public KnowPostCacheInvalidator(
            StringRedisTemplate redis,
            @Qualifier("feedPublicCache") Cache<String, FeedPageResponse> feedPublicCache,
            @Qualifier("knowPostDetailCache") Cache<String, KnowPostDetailResponse> detailCache) {
        this.redis = redis;
        this.feedPublicCache = feedPublicCache;
        this.detailCache = detailCache;
    }

    public void invalidate(long postId) {
        String detailKey = "knowpost:detail:" + postId + ":v" + DETAIL_LAYOUT_VERSION;
        deleteRedisKey(detailKey, "详情缓存");
        invalidateLocal(detailCache, detailKey, "本地详情缓存");
        deleteRedisKey("feed:item:" + postId, "Feed 条目缓存");

        long currentHour = System.currentTimeMillis() / 3600000L;
        for (long slot : List.of(currentHour, currentHour - 1)) {
            invalidateIndexedPages(postId, slot);
        }
    }

    private void invalidateIndexedPages(long postId, long hourSlot) {
        String indexKey = "feed:public:index:" + postId + ":" + hourSlot;
        Set<String> members;
        try {
            members = redis.opsForSet().members(indexKey);
        } catch (Exception e) {
            log.warn("读取 Feed 反向索引失败，indexKey={}", indexKey, e);
            return;
        }

        if (members != null) {
            for (String member : members) {
                if (member == null || member.isBlank()) {
                    continue;
                }
                if (member.startsWith(IDS_PREFIX)) {
                    String idsKey = member.substring(IDS_PREFIX.length());
                    deleteRedisKey(idsKey, "Feed 页面骨架");
                    deleteRedisKey(idsKey + ":hasMore", "Feed 分页标志");
                } else {
                    String localKey = member.startsWith(LOCAL_PREFIX)
                            ? member.substring(LOCAL_PREFIX.length())
                            : member; // 兼容已有未加类型前缀的索引成员
                    invalidateLocal(feedPublicCache, localKey, "Feed 本地页面");
                }
            }
        }
        deleteRedisKey(indexKey, "Feed 反向索引");
    }

    private void deleteRedisKey(String key, String cacheName) {
        try {
            redis.delete(key);
        } catch (Exception e) {
            log.warn("删除{}失败，key={}", cacheName, key, e);
        }
    }

    private <V> void invalidateLocal(Cache<String, V> cache, String key, String cacheName) {
        try {
            cache.invalidate(key);
        } catch (Exception e) {
            log.warn("删除{}失败，key={}", cacheName, key, e);
        }
    }
}
