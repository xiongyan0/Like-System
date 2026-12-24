package com.xiongyan.like.service;

import com.xiongyan.like.common.thumb.ThumbRedisKeys;
import com.xiongyan.like.common.thumb.ThumbLuaScripts;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class BlogLikeCountService implements ApplicationRunner {

    private final StringRedisTemplate redis;
    private final JdbcClient jdbc;

    public BlogLikeCountService(StringRedisTemplate redis, JdbcClient jdbc) {
        this.redis = redis;
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments ignored) {
        try (var slices = redis.scan(ScanOptions.scanOptions().match("thumb:temp:*").count(100).build())) {
            slices.forEachRemaining(key -> redis.execute(ThumbLuaScripts.INDEX_PENDING_COUNTS, List.of(key),
                    ThumbRedisKeys.PENDING_COUNT_PREFIX));
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<Long, Long> counts(List<Long> blogIds) {
        if (blogIds.isEmpty()) {
            return Map.of();
        }

        // 先采集 Redis，再读取 MySQL。Redis 中已清除的时间片必已提交。
        List<Object> replies = redis.executePipelined((RedisCallback<Object>) connection -> {
            for (Long blogId : blogIds) {
                byte[] key = redis.getStringSerializer().serialize(ThumbRedisKeys.pendingCountKey(blogId));
                connection.hashCommands().hGetAll(key);
            }
            return null;
        });
        Set<String> batches = new HashSet<>();
        List<Map<?, ?>> pending = replies.stream()
                .<Map<?, ?>>map(reply -> (Map<?, ?>) reply)
                .toList();
        for (Map<?, ?> entry : pending) {
            entry.keySet().forEach(key -> batches.add(key.toString()));
        }

        // 总数与批次标记在同一个 MySQL 快照里读取。
        Map<Long, Long> counts = jdbc.sql("SELECT id, like_count FROM blog WHERE id IN (:ids)")
                .param("ids", blogIds).query((row, index) -> Map.entry(row.getLong("id"), row.getLong("like_count")))
                .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        Set<String> applied = batches.isEmpty() ? Set.of() : new HashSet<>(
                jdbc.sql("SELECT batch_key FROM thumb_sync_batch WHERE batch_key IN (:batches)")
                        .param("batches", batches).query(String.class).list());

        for (int i = 0; i < blogIds.size(); i++) {
            long delta = pending.get(i).entrySet().stream()
                    .filter(entry -> !applied.contains(entry.getKey().toString()))
                    .mapToLong(entry -> Long.parseLong(entry.getValue().toString()))
                    .sum();
            counts.computeIfPresent(blogIds.get(i), (id, count) -> Math.max(0, count + delta));
        }
        return counts;
    }
}
