package com.study.zhiguang.knowpost.listener;

import com.study.zhiguang.cache.config.CacheProperties;
import com.study.zhiguang.knowpost.cache.KnowPostCacheInvalidator;
import com.study.zhiguang.knowpost.event.KnowPostCacheInvalidationEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;

@Component
public class KnowPostCacheInvalidationListener {
    private static final Logger log = LoggerFactory.getLogger(KnowPostCacheInvalidationListener.class);

    private final TaskScheduler scheduler;
    private final CacheProperties properties;
    private final KnowPostCacheInvalidator invalidator;

    public KnowPostCacheInvalidationListener(
            @Qualifier("knowPostCacheInvalidationScheduler") TaskScheduler scheduler,
            CacheProperties properties,
            KnowPostCacheInvalidator invalidator) {
        this.scheduler = scheduler;
        this.properties = properties;
        this.invalidator = invalidator;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void afterCommit(KnowPostCacheInvalidationEvent event) {
        long delayMs = Math.max(0L, properties.getInvalidation().getDelayMs());
        try {
            scheduler.schedule(() -> {
                try {
                    invalidator.invalidate(event.postId());
                } catch (Exception e) {
                    log.error("知文缓存延迟第二删执行失败，postId={}", event.postId(), e);
                }
            }, Instant.now().plusMillis(delayMs));
        } catch (Exception e) {
            log.error("知文缓存延迟第二删调度失败，postId={}", event.postId(), e);
        }
    }
}
