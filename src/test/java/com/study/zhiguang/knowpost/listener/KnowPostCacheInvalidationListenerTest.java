package com.study.zhiguang.knowpost.listener;

import com.study.zhiguang.cache.config.CacheProperties;
import com.study.zhiguang.knowpost.cache.KnowPostCacheInvalidator;
import com.study.zhiguang.knowpost.event.KnowPostCacheInvalidationEvent;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.TaskScheduler;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KnowPostCacheInvalidationListenerTest {

    @Test
    void schedulesSecondInvalidationWithoutBlockingCaller() {
        TaskScheduler scheduler = mock(TaskScheduler.class);
        KnowPostCacheInvalidator invalidator = mock(KnowPostCacheInvalidator.class);
        CacheProperties properties = new CacheProperties();
        properties.getInvalidation().setDelayMs(500);
        AtomicReference<Runnable> scheduled = new AtomicReference<>();
        when(scheduler.schedule(org.mockito.ArgumentMatchers.any(Runnable.class),
                org.mockito.ArgumentMatchers.any(Instant.class)))
                .thenAnswer(invocation -> {
                    scheduled.set(invocation.getArgument(0));
                    return null;
                });

        KnowPostCacheInvalidationListener listener =
                new KnowPostCacheInvalidationListener(scheduler, properties, invalidator);
        listener.afterCommit(new KnowPostCacheInvalidationEvent(42L));

        org.junit.jupiter.api.Assertions.assertNotNull(scheduled.get());
        scheduled.get().run();
        verify(invalidator).invalidate(42L);
    }
}
