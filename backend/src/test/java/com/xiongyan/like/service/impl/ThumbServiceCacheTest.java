package com.xiongyan.like.service.impl;

import com.xiongyan.like.cache.ThumbStatusCache;
import com.xiongyan.like.cache.ThumbStatusKey;
import com.xiongyan.like.common.response.ErrorCode;
import com.xiongyan.like.config.ThumbCacheProperties;
import com.xiongyan.like.mapper.BlogMapper;
import com.xiongyan.like.model.entity.Blog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ThumbServiceCacheTest {

    private final BlogMapper blogs = mock(BlogMapper.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final HashOperations<String, Object, Object> hashes = mock(HashOperations.class);
    private final ThumbStatusCache cache = new ThumbStatusCache(
            new ThumbCacheProperties(true, 100, Duration.ofSeconds(30), true));
    private final ThumbServiceImpl service = new ThumbServiceImpl(blogs, redis, cache, 10);
    private final ThumbStatusKey key = new ThumbStatusKey(1, 101);

    @BeforeEach
    void setUp() {
        when(redis.opsForHash()).thenReturn(hashes);
        when(blogs.selectById(101L)).thenReturn(new Blog());
    }

    /** 单条查询缓存负结果，未登录查询不访问 Redis。 */
    @Test
    void cachesNegativeResultAndSkipsAnonymousReads() {
        when(hashes.hasKey("thumb:user:1", "101")).thenReturn(false);
        assertFalse(service.hasThumb(101L, null));
        verifyNoInteractions(hashes);
        assertFalse(service.hasThumb(101L, 1L));
        assertFalse(service.hasThumb(101L, 1L));
        verify(hashes, times(1)).hasKey("thumb:user:1", "101");
    }

    /** 即使本地状态相反，也必须执行 Lua；写后删除旧值，下一次重新读取 Redis。 */
    @Test
    void invalidatesAfterLikeAndUnlikeWithoutUsingCacheToJudgeWrites() {
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(1L);
        cache.put(key, true);
        assertNull(service.createThumb(101L, 1L));
        assertNull(cache.getIfPresent(key));
        when(hashes.hasKey("thumb:user:1", "101")).thenReturn(true);
        assertTrue(service.hasThumb(101L, 1L));
        cache.put(key, false);
        assertNull(service.cancelThumb(101L, 1L));
        assertNull(cache.getIfPresent(key));
        when(hashes.hasKey("thumb:user:1", "101")).thenReturn(false);
        assertFalse(service.hasThumb(101L, 1L));
        verify(redis, times(2)).execute(any(RedisScript.class), anyList(), any(Object[].class));
    }

    /** 已点赞错误和网络异常也保守失效，避免沿用与 Redis 不一致的本地值。 */
    @Test
    void invalidatesOnRejectedOrUncertainWrites() {
        cache.put(key, false);
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(-1L);
        assertEquals(ErrorCode.BLOG_ALREADY_THUMBED, service.createThumb(101L, 1L));
        assertNull(cache.getIfPresent(key));
        cache.put(key, true);
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .thenThrow(new IllegalStateException("响应丢失"));
        assertThrows(IllegalStateException.class, () -> service.cancelThumb(101L, 1L));
        assertNull(cache.getIfPresent(key));
    }

    /** 查询故障及异常空结果不能伪装成未点赞，后续请求仍然可以重试。 */
    @Test
    void doesNotCacheReadFailures() {
        when(hashes.hasKey("thumb:user:1", "101"))
                .thenThrow(new IllegalStateException("Redis 不可用")).thenReturn(null).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> service.hasThumb(101L, 1L));
        assertThrows(NullPointerException.class, () -> service.hasThumb(101L, 1L));
        assertTrue(service.hasThumb(101L, 1L));
    }

    @Test
    void batchReadsOnlyCacheMisses() {
        cache.put(key, true);
        when(hashes.multiGet(eq("thumb:user:1"), eq(List.of("102"))))
                .thenReturn(java.util.Arrays.asList((Object) null));
        var result = service.batchHasThumb(List.of(101L, 102L), 1L);
        assertTrue(result.get(101L));
        assertFalse(result.get(102L));
        assertFalse(service.batchHasThumb(List.of(101L, 102L), 1L).get(102L));
        verify(hashes, times(1)).multiGet(eq("thumb:user:1"), eq(List.of("102")));
    }
}
