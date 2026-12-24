package com.xiongyan.like.service.impl;

import com.xiongyan.like.cache.ThumbStatusCache;
import com.xiongyan.like.cache.ThumbStatusKey;
import com.xiongyan.like.common.thumb.ThumbRedisKeys;
import com.xiongyan.like.job.ThumbCompensationJob;
import com.xiongyan.like.job.ThumbSyncJob;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 显式设置 RUN_HTTP_INTEGRATION=true 和 REDIS_TEST_PORT 后运行。
 * 启动完整应用并发起真实 HTTP 请求，使用配置中的 MySQL 和专用临时 Redis。
 * 禁用两类后台同步，只验证本次单实例缓存链路，避免扫描或修改历史待同步数据。
 */
@EnabledIfEnvironmentVariable(named = "RUN_HTTP_INTEGRATION", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${REDIS_TEST_PORT}",
        "thumb.cache.enabled=true"
})
class ThumbCacheHttpIntegrationTest {

    @MockitoBean private ThumbSyncJob syncJob;
    @MockitoBean private ThumbCompensationJob compensationJob;
    @Autowired private TestRestTemplate http;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private StringRedisTemplate redis;
    @Autowired private ThumbStatusCache cache;

    /** 登录、新建博客、重复读、点赞、取消均经真实 HTTP；finally 只清理本测试创建的数据。 */
    @Test
    void verifiesSingleInstanceCacheThroughRealHttp() {
        GeneratedKeyHolder holder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO `user`(nickname) VALUES (?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, "cache-http-integration-test");
            return statement;
        }, holder);
        long userId = holder.getKey().longValue();
        Long blogId = null;
        try {
            // TestRestTemplate 的根地址已包含应用的 /api 上下文路径，不能重复拼接。
            var login = http.postForEntity("/user/login?userId=" + userId, null, Map.class);
            assertSuccess(login.getBody());
            String authorization = login.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            assertNotNull(authorization);
            HttpHeaders headers = new HttpHeaders();
            headers.set(HttpHeaders.AUTHORIZATION, authorization);

            var created = http.exchange("/blog", HttpMethod.POST,
                    new HttpEntity<>(Map.of("title", "缓存 HTTP 集成验证", "content", "测试完成后清理"), headers), Map.class);
            assertSuccess(created.getBody());
            blogId = ((Number) data(created.getBody()).get("id")).longValue();
            ThumbStatusKey key = new ThumbStatusKey(userId, blogId);
            String path = "/blog/" + blogId;

            // 创建博客本身不读取点赞状态；首次详情读取回源，第二次命中本地 false。
            long initialHits = cache.stats().hitCount();
            assertFalse(readStatus(path, headers));
            assertFalse(readStatus(path, headers));
            assertTrue(cache.stats().hitCount() > initialHits);
            assertEquals(Boolean.FALSE, cache.getIfPresent(key));

            assertSuccess(http.exchange(path + "/thumb", HttpMethod.POST,
                    new HttpEntity<>(headers), Map.class).getBody());
            assertNull(cache.getIfPresent(key));
            assertTrue(readStatus(path, headers));
            assertTrue(readStatus(path, headers));
            assertEquals(0L, jdbc.queryForObject("SELECT like_count FROM blog WHERE id = ?", Long.class, blogId));
            assertEquals(1L, readCount(path, new HttpHeaders()));
            assertEquals(1L, findListCount(blogId));

            // 模拟 MySQL 已提交而 Redis 尚未清理，计数不能把同一批再加一次。
            String pending = redis.opsForHash().keys(ThumbRedisKeys.pendingCountKey(blogId))
                    .iterator().next().toString();
            try {
                jdbc.update("INSERT INTO thumb_sync_batch(batch_key) VALUES (?)", pending);
                jdbc.update("UPDATE blog SET like_count = 1 WHERE id = ?", blogId);
                assertEquals(1L, readCount(path, headers));
                assertEquals(1L, findListCount(blogId));
            } finally {
                jdbc.update("UPDATE blog SET like_count = 0 WHERE id = ?", blogId);
                jdbc.update("DELETE FROM thumb_sync_batch WHERE batch_key = ?", pending);
            }

            assertSuccess(http.exchange(path + "/thumb", HttpMethod.DELETE,
                    new HttpEntity<>(headers), Map.class).getBody());
            assertNull(cache.getIfPresent(key));
            assertFalse(readStatus(path, headers));
            assertFalse(readStatus(path, headers));
            assertEquals(0L, readCount(path, headers));
            assertEquals(0L, findListCount(blogId));
        } finally {
            // 从未运行落库任务；只删除本测试组合的字段，不清空 Redis 数据库或其他时间片。
            if (blogId != null) {
                String pair = userId + ":" + blogId;
                try (var cursor = redis.scan(ScanOptions.scanOptions().match("thumb:temp:*").count(100).build())) {
                    while (cursor.hasNext()) {
                        redis.opsForHash().delete(cursor.next(), pair);
                    }
                }
                redis.opsForHash().delete("thumb:user:" + userId, blogId.toString());
                redis.delete(ThumbRedisKeys.pendingCountKey(blogId));
                cache.invalidate(new ThumbStatusKey(userId, blogId));
                jdbc.update("DELETE FROM thumb WHERE user_id = ? AND blog_id = ?", userId, blogId);
                jdbc.update("DELETE FROM blog WHERE id = ?", blogId);
            }
            jdbc.update("DELETE FROM `user` WHERE id = ?", userId);
        }
    }

    private boolean readStatus(String path, HttpHeaders headers) {
        var response = http.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), Map.class);
        assertSuccess(response.getBody());
        return (Boolean) data(response.getBody()).get("hasThumb");
    }

    private long readCount(String path, HttpHeaders headers) {
        var response = http.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), Map.class);
        assertSuccess(response.getBody());
        return ((Number) data(response.getBody()).get("likeCount")).longValue();
    }

    private long findListCount(long blogId) {
        Map<?, ?> body = http.getForObject("/blog/page?current=1&title=缓存 HTTP 集成验证", Map.class);
        assertSuccess(body);
        return ((List<?>) data(body).get("records")).stream()
                .map(item -> (Map<?, ?>) item)
                .filter(item -> ((Number) item.get("id")).longValue() == blogId)
                .mapToLong(item -> ((Number) item.get("likeCount")).longValue())
                .findFirst().orElseThrow();
    }

    private void assertSuccess(Map<?, ?> body) {
        assertNotNull(body);
        assertInstanceOf(Number.class, body.get("code"), body.toString());
        assertEquals(0, ((Number) body.get("code")).intValue(), body.toString());
    }

    private Map<?, ?> data(Map<?, ?> body) {
        return (Map<?, ?>) body.get("data");
    }
}
