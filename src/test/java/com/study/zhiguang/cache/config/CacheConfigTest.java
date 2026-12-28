package com.study.zhiguang.cache.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.study.zhiguang.knowpost.api.dto.FeedPageResponse;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

class CacheConfigTest {

    @Test
    void publicFeedEntrySupportsDynamicTtlExtension() {
        CacheProperties properties = new CacheProperties();
        properties.getL2().getPublicCfg().setTtlSeconds(15);
        Cache<String, FeedPageResponse> cache = new CacheConfig().feedPublicCache(properties);
        String key = "feed:public:20:1:v1";
        cache.put(key, new FeedPageResponse(List.of(), 1, 20, false));

        var policy = cache.policy().expireVariably().orElseThrow();
        policy.setExpiresAfter(key, 35, TimeUnit.SECONDS);

        long remaining = policy.getExpiresAfter(key, TimeUnit.SECONDS).orElseThrow();
        assertTrue(remaining >= 34, "公共 Feed 本地页应支持将单条 TTL 延长到目标值");
    }
}
