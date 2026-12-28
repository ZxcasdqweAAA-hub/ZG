package com.study.zhiguang.cache.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.study.zhiguang.knowpost.api.dto.FeedPageResponse;
import com.study.zhiguang.knowpost.api.dto.KnowPostDetailResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
/*
本地缓存配置
用于在应用进程内缓存分页结果，降低数据库与下游服务压力
 */
@Configuration
public class CacheConfig {

    /**
     * 公共信息流（广场/推荐）分页缓存。
     *
     * <p>键通常由分页游标、页大小、过滤条件等组合而成；值为一页的 {@link FeedPageResponse}。</p>
     *
     * maximumSize 设置最大缓存条目数：当缓存数量超过该值，Caffeine 会根据淘汰策略（默认基于 W-TinyLFU）移除一些条目。
     * expireAfterWrite 设置写入后过期时间：缓存条目在创建或最后一次更新后，经过指定的时间（TTL，秒）后自动过期。
     */
    @Bean("feedPublicCache")
    public Cache<String, FeedPageResponse> feedPublicCache(CacheProperties props) {
        long baseTtlNanos = TimeUnit.SECONDS.toNanos(props.getL2().getPublicCfg().getTtlSeconds());
        return Caffeine.newBuilder()
                .maximumSize(props.getL2().getPublicCfg().getMaxSize())
                .expireAfter(new Expiry<String, FeedPageResponse>() {
                    @Override
                    public long expireAfterCreate(String key, FeedPageResponse value, long currentTime) {
                        return baseTtlNanos;
                    }

                    @Override
                    public long expireAfterUpdate(String key, FeedPageResponse value, long currentTime, long currentDuration) {
                        return currentDuration;
                    }

                    @Override
                    public long expireAfterRead(String key, FeedPageResponse value, long currentTime, long currentDuration) {
                        return currentDuration;
                    }
                })
                .build();
    }

    @Bean("knowPostCacheInvalidationScheduler")
    public TaskScheduler knowPostCacheInvalidationScheduler(CacheProperties props) {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(Math.max(1, props.getInvalidation().getPoolSize()));
        scheduler.setThreadNamePrefix("knowpost-cache-invalidation-");
        scheduler.setDaemon(true);
        scheduler.setWaitForTasksToCompleteOnShutdown(false);
        scheduler.initialize();
        return scheduler;
    }
    /**
     * 我的信息流（个人主页/我的发布等）分页缓存。
     *
     * <p>键通常包含用户标识与分页参数；TTL 与容量由配置项控制。</p>
     */
    @Bean("feedMineCache")
    public Cache<String, FeedPageResponse> feedMineCache(CacheProperties props) {
        return Caffeine.newBuilder()
                .maximumSize(props.getL2().getMineCfg().getMaxSize())
                .expireAfterWrite(Duration.ofSeconds(props.getL2().getMineCfg().getTtlSeconds()))
                .build();
    }

    /**
     * 知文详情本地缓存。
     *
     * <p>键为 knowpost:detail:{id}:v{version}，值为 {@link KnowPostDetailResponse}。</p>
     */
    @Bean("knowPostDetailCache")
    public Cache<String, KnowPostDetailResponse> knowPostDetailCache(CacheProperties props) {
        return Caffeine.newBuilder()
                .maximumSize(props.getL2().getDetailCfg().getMaxSize())
                .expireAfterWrite(Duration.ofSeconds(props.getL2().getDetailCfg().getTtlSeconds()))
                .build();
    }
}
