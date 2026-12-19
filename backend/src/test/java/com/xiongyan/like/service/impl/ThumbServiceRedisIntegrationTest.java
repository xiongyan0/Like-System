package com.xiongyan.like.service.impl;

import com.xiongyan.like.cache.ThumbStatusCache;
import com.xiongyan.like.cache.ThumbStatusKey;
import com.xiongyan.like.common.response.ErrorCode;
import com.xiongyan.like.config.ThumbCacheProperties;
import com.xiongyan.like.mapper.BlogMapper;
import com.xiongyan.like.model.entity.Blog;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 显式设置 REDIS_TEST_PORT 后才运行，必须指向单独的临时 Redis，不运行后台落库任务。
 * 状态读取与 Lua 均使用真实 Redis；博客存在性用模拟 Mapper，不访问 MySQL。
 */
@EnabledIfEnvironmentVariable(named = "REDIS_TEST_PORT", matches = "[0-9]+")
class ThumbServiceRedisIntegrationTest {

    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redis;

    @BeforeAll
    static void connect() {
        int port = Integer.parseInt(System.getenv("REDIS_TEST_PORT"));
        connectionFactory = new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", port));
        connectionFactory.afterPropertiesSet();
        redis = new StringRedisTemplate(connectionFactory);
        try (var connection = connectionFactory.getConnection()) {
            assertEquals("PONG", connection.ping());
        }
    }

    @AfterAll
    static void disconnect() {
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
    }

    /** 使用真实 Lua 验证未点赞→点赞→取消的闭环，以及每一步的本地命中和写后失效。 */
    @Test
    void readsAndWritesRealRedisWithLocalInvalidation() {
        long userId = newUserId();
        long blogId = 101L;
        ThumbStatusCache cache = cache(true, Duration.ofSeconds(30));
        ThumbServiceImpl service = service(cache);
        ThumbStatusKey key = new ThumbStatusKey(userId, blogId);

        assertFalse(service.hasThumb(blogId, userId));
        assertFalse(service.hasThumb(blogId, userId));
        assertEquals(1, cache.stats().missCount());
        assertEquals(1, cache.stats().hitCount());

        assertNull(service.createThumb(blogId, userId));
        assertNull(cache.getIfPresent(key));
        assertEquals("1", redis.opsForHash().get("thumb:user:" + userId, "101"));
        assertTrue(service.hasThumb(blogId, userId));
        assertTrue(service.hasThumb(blogId, userId));
        assertEquals(ErrorCode.BLOG_ALREADY_THUMBED, service.createThumb(blogId, userId));

        assertNull(service.cancelThumb(blogId, userId));
        assertNull(cache.getIfPresent(key));
        assertFalse(redis.opsForHash().hasKey("thumb:user:" + userId, "101"));
        assertFalse(service.hasThumb(blogId, userId));
        assertFalse(service.hasThumb(blogId, userId));
        assertEquals(ErrorCode.BLOG_NOT_THUMBED, service.cancelThumb(blogId, userId));
    }

    /** 关闭缓存后，直接修改 Redis 的下一次查询立刻可见，不留下本地条目。 */
    @Test
    void disabledCacheAlwaysReadsRealRedis() {
        long userId = newUserId();
        ThumbStatusCache cache = cache(false, Duration.ofSeconds(30));
        ThumbServiceImpl service = service(cache);
        try {
            assertFalse(service.hasThumb(101L, userId));
            redis.opsForHash().put("thumb:user:" + userId, "101", "1");
            assertTrue(service.hasThumb(101L, userId));
            assertEquals(0, cache.estimatedSize());
        } finally {
            redis.opsForHash().delete("thumb:user:" + userId, "101");
        }
    }

    /** TTL 到期后重新读取真实 Redis；等待只用于集成测试，精确边界由可控时钟单测验证。 */
    @Test
    void reloadsRealRedisAfterExpiration() {
        long userId = newUserId();
        ThumbStatusCache cache = cache(true, Duration.ofMillis(150));
        ThumbServiceImpl service = service(cache);
        try {
            assertFalse(service.hasThumb(101L, userId));
            redis.opsForHash().put("thumb:user:" + userId, "101", "1");
            org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(3))
                    .until(() -> service.hasThumb(101L, userId));
        } finally {
            redis.opsForHash().delete("thumb:user:" + userId, "101");
        }
    }

    /** 只模拟博客存在性，真实执行 service、缓存和 Lua。 */
    private ThumbServiceImpl service(ThumbStatusCache cache) {
        BlogMapper blogs = mock(BlogMapper.class);
        when(blogs.selectById(101L)).thenReturn(new Blog());
        return new ThumbServiceImpl(blogs, redis, cache, 10);
    }

    private ThumbStatusCache cache(boolean enabled, Duration ttl) {
        return new ThumbStatusCache(new ThumbCacheProperties(enabled, 100, ttl, true));
    }

    private long newUserId() {
        return ThreadLocalRandom.current().nextLong(1_000_000_000_000L, 2_000_000_000_000L);
    }
}
