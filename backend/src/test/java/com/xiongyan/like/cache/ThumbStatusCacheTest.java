package com.xiongyan.like.cache;

import com.xiongyan.like.config.ThumbCacheProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.awaitility.Awaitility.await;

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

    @Test
    void batchLoadDoesNotRestoreValueInvalidatedDuringLoad() {
        ThumbStatusCache cache = cache(true, true, new AtomicLong());
        ThumbStatusKey key = new ThumbStatusKey(1, 1);
        var result = cache.getOrLoadBatch(java.util.List.of(key), keys -> {
            cache.invalidate(key);
            return java.util.Map.of(key, true);
        });
        assertTrue(result.get(key));
        assertNull(cache.getIfPresent(key));
    }

    @Test
    void sharesTopKAcrossSingleAndBatchReadsAndCountsEachBatchKeyOnce() {
        ThumbStatusCache cache = cacheWithOneHotKey();
        ThumbStatusKey first = new ThumbStatusKey(1, 1);
        ThumbStatusKey second = new ThumbStatusKey(1, 2);
        assertFalse(cache.getOrLoad(first, () -> false));
        assertEquals(Boolean.FALSE, cache.getIfPresent(first));
        var statuses = cache.getOrLoadBatch(List.of(first, second, second), keys -> {
            assertEquals(List.of(second), keys);
            return Map.of(second, true);
        });
        assertEquals(Map.of(first, false, second, true), statuses);
        assertNull(cache.getIfPresent(second));

        cache.getOrLoad(second, () -> true); // 2 次访问，和 first 并列。
        assertNull(cache.getIfPresent(second));
        cache.getOrLoad(second, () -> true); // 第 3 次访问，进入 Top K。
        assertEquals(Boolean.TRUE, cache.getIfPresent(second));

        cache.invalidate(first);
        assertFalse(cache.getOrLoad(first, () -> false));
        assertNull(cache.getIfPresent(first)); // 已离开 Top K，查到的值不再回填。
    }

    @Test
    void checksTopKAgainWhenRedisLoadCompletes() {
        ThumbStatusCache cache = cacheWithOneHotKey();
        ThumbStatusKey first = new ThumbStatusKey(1, 1);
        ThumbStatusKey second = new ThumbStatusKey(1, 2);
        assertFalse(cache.getOrLoad(first, () -> {
            cache.getOrLoad(second, () -> true);
            cache.getOrLoad(second, () -> true);
            return false;
        }));
        assertNull(cache.getIfPresent(first));
        assertEquals(Boolean.TRUE, cache.getIfPresent(second));
    }

    private ThumbStatusCache cacheWithOneHotKey() {
        var hotKeys = new ThumbCacheProperties.HotKeys(1, 4, 2048, 1.08);
        return new ThumbStatusCache(new ThumbCacheProperties(true, 100, Duration.ofSeconds(30), true, hotKeys));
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

    /** 多个并发请求共享同一次加载，返回 false 也能在后续查询中命中。 */
    @Test
    void mergesConcurrentLoadsAndCachesNegativeResult() throws Exception {
        ThumbStatusCache cache = cache(true, true, new AtomicLong());
        ThumbStatusKey key = new ThumbStatusKey(1, 1);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        try (var executor = Executors.newFixedThreadPool(2)) {
            try {
                var first = executor.submit(() -> cache.getOrLoad(key, () -> {
                    calls.incrementAndGet();
                    entered.countDown();
                    waitFor(release);
                    return false;
                }));
                assertTrue(entered.await(3, TimeUnit.SECONDS));
                var second = executor.submit(() -> cache.getOrLoad(key, () -> {
                    calls.incrementAndGet();
                    return true;
                }));
                // 等第二个请求实际完成未命中检查，确保测试覆盖并发合并，而非顺序命中。
                await().atMost(Duration.ofSeconds(3)).until(() -> cache.stats().missCount() == 2);
                assertFalse(second.isDone());
                release.countDown();
                assertFalse(first.get(3, TimeUnit.SECONDS));
                assertFalse(second.get(3, TimeUnit.SECONDS));
                assertFalse(cache.getOrLoad(key, () -> fail("负结果应直接命中")));
                assertEquals(1, calls.get());
            } finally {
                release.countDown();
            }
        }
    }

    /** 人为固定“读到旧值→失效→新值回填→旧加载结束”的顺序，覆盖单条及全量失效。 */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void invalidationPreventsStaleRefillAndDoesNotBlockNewReads(boolean all) throws Exception {
        ThumbStatusCache cache = cache(true, true, new AtomicLong());
        ThumbStatusKey key = new ThumbStatusKey(1, 1);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            try {
                var oldRead = executor.submit(() -> cache.getOrLoad(key, () -> {
                    entered.countDown();
                    waitFor(release);
                    return true;
                }));
                assertTrue(entered.await(3, TimeUnit.SECONDS));
                if (all) {
                    cache.invalidateAll();
                } else {
                    cache.invalidate(key);
                }
                // 失效后的请求不应等待旧任务，也不应共享它的旧结果。
                assertFalse(cache.getOrLoad(key, () -> false));
                release.countDown();
                assertTrue(oldRead.get(3, TimeUnit.SECONDS));
                assertEquals(Boolean.FALSE, cache.getIfPresent(key));
            } finally {
                release.countDown();
            }
        }
    }

    /** Redis 异常不能缓存成 false；失败任务要移除，下一次可以重新加载。 */
    @Test
    void propagatesFailureAndAllowsRetry() {
        ThumbStatusCache cache = cache(true, true, new AtomicLong());
        ThumbStatusKey key = new ThumbStatusKey(1, 1);
        IllegalStateException failure = new IllegalStateException("模拟 Redis 故障");
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> cache.getOrLoad(key, () -> { throw failure; })));
        assertNull(cache.getIfPresent(key));
        assertTrue(cache.getOrLoad(key, () -> true));
    }

    /** 关闭缓存后每次调用加载器，不保存状态，也不使用共享加载任务。 */
    @Test
    void disabledCacheLoadsEveryTime() {
        ThumbStatusCache cache = cache(false, true, new AtomicLong());
        ThumbStatusKey key = new ThumbStatusKey(1, 1);
        assertTrue(cache.getOrLoad(key, () -> true));
        assertFalse(cache.getOrLoad(key, () -> false));
        assertNull(cache.getIfPresent(key));
    }

    /** 测试线程等待必须有上限，失败时不让构建无限挂起。 */
    private static void waitFor(CountDownLatch latch) {
        try {
            assertTrue(latch.await(3, TimeUnit.SECONDS), "并发测试等待超时");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
