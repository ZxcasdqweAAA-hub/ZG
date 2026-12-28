package com.study.zhiguang.knowpost.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.study.zhiguang.knowpost.api.dto.FeedPageResponse;
import com.study.zhiguang.knowpost.api.dto.KnowPostDetailResponse;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Set;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KnowPostCacheInvalidatorTest {

    @Test
    void deletesDetailItemIndexedSkeletonAndLocalPage() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        when(redis.opsForSet()).thenReturn(setOperations);

        long postId = 42L;
        long hour = System.currentTimeMillis() / 3600000L;
        String localKey = "feed:public:20:1:v1";
        String idsKey = "feed:public:ids:20:" + hour + ":1";
        when(setOperations.members("feed:public:index:" + postId + ":" + hour))
                .thenReturn(Set.of("local|" + localKey, "ids|" + idsKey));
        when(setOperations.members("feed:public:index:" + postId + ":" + (hour - 1)))
                .thenReturn(Set.of());

        Cache<String, FeedPageResponse> feedCache = Caffeine.newBuilder().build();
        Cache<String, KnowPostDetailResponse> detailCache = Caffeine.newBuilder().build();
        feedCache.put(localKey, new FeedPageResponse(java.util.List.of(), 1, 20, false));

        new KnowPostCacheInvalidator(redis, feedCache, detailCache).invalidate(postId);

        verify(redis).delete("knowpost:detail:42:v1");
        verify(redis).delete("feed:item:42");
        verify(redis).delete(idsKey);
        verify(redis).delete(idsKey + ":hasMore");
        verify(redis).delete("feed:public:index:" + postId + ":" + hour);
        verify(redis, times(6)).delete(anyString());
        org.junit.jupiter.api.Assertions.assertNull(feedCache.getIfPresent(localKey));
    }
}
