package com.xiongyan.like.cache;

import com.xiongyan.like.config.ThumbCacheProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class ThumbStatusCacheTest {

    /** 相同 ID 组合可以命中，其他用户或博客不能串用；false 不是未命中。 */
    @Test
    void distinguishesMissingPositiveAndNegativeStates() {
        ThumbStatusCache cache = cache(true, true, new AtomicLong());
        ThumbStatusKey key = new ThumbStatusKey(12, 101);
        assertNull(cache.getIfPresent(key));
        cache.put(key, true);
        assertEquals(Boolean.TRUE, cache.getIfPresent(new ThumbStatusKey(12, 101)));
        assertNull(cache.getIfPresent(new ThumbStatusKey(13, 101)));
        assertNull(cache.getIfPresent(new ThumbStatusKey(12, 102)));
        cache.put(key, false);
        assertEquals(Boolean.FALSE, cache.getIfPresent(key));
    }

    /** 写入后 30 秒过期；第 29 秒的读取不能为旧值续期。 */
    @Test
    void expiresAfterWriteWithoutExtendingOnRead() {
        AtomicLong nanos = new AtomicLong();
        ThumbStatusCache cache = cache(true, true, nanos);
        ThumbStatusKey key = new ThumbStatusKey(1, 1);
        cache.put(key, false);
        nanos.set(Duration.ofSeconds(29).toNanos());
        assertEquals(Boolean.FALSE, cache.getIfPresent(key));
        nanos.set(Duration.ofSeconds(30).toNanos());
        assertNull(cache.getIfPresent(key));
    }

    /** 关闭缓存时既不写入也不命中，后续查询可以继续走 Redis。 */
    @Test
    void bypassesCacheWhenDisabled() {
        ThumbStatusCache cache = cache(false, true, new AtomicLong());
        ThumbStatusKey key = new ThumbStatusKey(1, 1);
        cache.put(key, true);
        assertNull(cache.getIfPresent(key));
        assertEquals(0, cache.estimatedSize());
        assertEquals(0, cache.stats().requestCount());
    }

    /** 单条失效不影响其他条目；全量失效移除所有本地状态。 */
    @Test
    void invalidatesOneOrAllEntries() {
        ThumbStatusCache cache = cache(true, true, new AtomicLong());
        ThumbStatusKey first = new ThumbStatusKey(1, 1);
        ThumbStatusKey second = new ThumbStatusKey(1, 2);
        cache.put(first, true);
        cache.put(second, false);
        cache.invalidate(first);
        assertNull(cache.getIfPresent(first));
        assertEquals(Boolean.FALSE, cache.getIfPresent(second));
        cache.invalidateAll();
        assertNull(cache.getIfPresent(second));
    }

    /** 分别验证统计开启和关闭，负结果也计作缓存命中。 */
    @Test
    void recordsStatsOnlyWhenConfigured() {
        ThumbStatusKey key = new ThumbStatusKey(1, 1);
        ThumbStatusCache enabled = cache(true, true, new AtomicLong());
        enabled.getIfPresent(key);
        enabled.put(key, false);
        enabled.getIfPresent(key);
        assertEquals(1, enabled.stats().missCount());
        assertEquals(1, enabled.stats().hitCount());

        ThumbStatusCache disabled = cache(true, false, new AtomicLong());
        disabled.put(key, true);
        assertEquals(Boolean.TRUE, disabled.getIfPresent(key));
        assertEquals(0, disabled.stats().requestCount());
    }

    /** 非法 ID 不能构造业务缓存键。 */
    @Test
    void rejectsInvalidIds() {
        assertThrows(IllegalArgumentException.class, () -> new ThumbStatusKey(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new ThumbStatusKey(1, -1));
    }

    private ThumbStatusCache cache(boolean enabled, boolean recordStats, AtomicLong nanos) {
        return new ThumbStatusCache(
                new ThumbCacheProperties(enabled, 100, Duration.ofSeconds(30), recordStats),
                nanos::get);
    }
}
