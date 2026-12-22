package com.xiongyan.like.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xiongyan.like.cache.ThumbStatusCache;
import com.xiongyan.like.cache.ThumbStatusKey;
import com.xiongyan.like.common.response.ErrorCode;
import com.xiongyan.like.common.thumb.ThumbLuaResult;
import com.xiongyan.like.common.thumb.ThumbLuaScripts;
import com.xiongyan.like.common.thumb.ThumbRedisKeys;
import com.xiongyan.like.mapper.BlogMapper;
import com.xiongyan.like.model.entity.Thumb;
import com.xiongyan.like.mapper.ThumbMapper;
import com.xiongyan.like.service.ThumbService;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.redis.core.script.RedisScript;

@Service
public class ThumbServiceImpl extends ServiceImpl<ThumbMapper, Thumb> implements ThumbService {

    private final BlogMapper blogMapper;
    private final StringRedisTemplate redisTemplate;
    private final ThumbStatusCache thumbStatusCache;
    private final long intervalSeconds;

    public ThumbServiceImpl(BlogMapper blogMapper, StringRedisTemplate redisTemplate,
                            ThumbStatusCache thumbStatusCache,
                            @Value("${thumb.sync.interval-seconds}") long intervalSeconds) {
        this.blogMapper = blogMapper;
        this.redisTemplate = redisTemplate;
        this.thumbStatusCache = thumbStatusCache;
        if (intervalSeconds <= 0) {
            throw new IllegalArgumentException("点赞时间片长度必须大于 0");
        }
        this.intervalSeconds = intervalSeconds;
    }

    /**
     * 点赞：先校验博客存在，再用 Lua 原子更新 Redis 当前状态和待同步操作。
     */
    @Override
    public ErrorCode createThumb(Long blogId, Long userId) {
        // 博客是否存在仍由 MySQL 校验，避免对不存在的博客写入 Redis。
        if (blogMapper.selectById(blogId) == null) {
            return ErrorCode.BLOG_NOT_FOUND;
        }
        // 检查时间片 并 执行lua脚本
        Long code = executeInOpenSlice(ThumbLuaScripts.LIKE, blogId, userId);
        return switch (ThumbLuaResult.fromCode(code)) {
            case SUCCESS -> null;
            case ALREADY_LIKED -> ErrorCode.BLOG_ALREADY_THUMBED;
            default -> throw new IllegalStateException("点赞脚本返回了异常状态: " + code);
        };
    }

    /**
     * 取消点赞：Lua 原子检查 Redis 当前状态、删除点赞字段并记录待同步操作。
     */
    @Override
    public ErrorCode cancelThumb(Long blogId, Long userId) {
        // 博客存在性校验
        if (blogMapper.selectById(blogId) == null) {
            return ErrorCode.BLOG_NOT_FOUND;
        }
        // 检查时间片 并 执行lua脚本
        Long code = executeInOpenSlice(ThumbLuaScripts.UNLIKE, blogId, userId);
        return switch (ThumbLuaResult.fromCode(code)) {
            case SUCCESS -> null;
            case NOT_LIKED -> ErrorCode.BLOG_NOT_THUMBED;
            default -> throw new IllegalStateException("取消点赞脚本返回了异常状态: " + code);
        };
    }

    /**
     * 时间片已关闭时换到当前片重试；检查和写入仍由同一 Lua 脚本完成。
     */
    private Long executeInOpenSlice(RedisScript<Long> script, Long blogId, Long userId) {
        try {
            return executeWithSliceRetry(script, blogId, userId);
        } finally {
            // Lua 才是写入判断依据。本地旧值与进行中的旧加载必须在返回写请求前失效。
            // 重复请求也清理；异常时可能已写入 Redis 但响应丢失，因此保守失效更安全。
            thumbStatusCache.invalidate(new ThumbStatusKey(userId, blogId));
        }
    }

    /** 执行 Lua；碰到已结束时间片时换用当前片重试，不通过本地缓存预判状态。 */
    private Long executeWithSliceRetry(RedisScript<Long> script, Long blogId, Long userId) {
        // 1. 时间片关闭后最多重试3次
        for (int attempt = 0; attempt < 3; attempt++) {
            // 2. 获取当前时刻 和 当前时间片结束时刻
            Instant now = Instant.now();
            long end = Math.floorDiv(now.getEpochSecond(), intervalSeconds) * intervalSeconds + intervalSeconds;
            // 3. 使用redisTemplate 调用 Lua 脚本完成 是否已点赞的检查，并更新 2 个 hash
            // Arrays.asList 里面为 key1、key2，之后依次为 argv1、argv2、argv3
            Long code = redisTemplate.execute(script,
                    Arrays.asList(ThumbRedisKeys.userThumbKey(userId),
                            ThumbRedisKeys.tempThumbKey(now, intervalSeconds)),
                    blogId.toString(), ThumbRedisKeys.tempThumbField(userId, blogId), Long.toString(end));
            // 4. 若时间片未关闭，则返回；已关闭则重试
            if (ThumbLuaResult.fromCode(code) != ThumbLuaResult.TIME_SLICE_CLOSED) {
                return code;
            }
        }
        throw new IllegalStateException("连续遇到已关闭的点赞时间片，请检查应用与 Redis 时间");
    }

    /**
     * 查询指定用户是否点赞过指定博客；未登录用户不具备点赞状态。
     */
    @Override
    public boolean hasThumb(Long blogId, Long userId) {
        if (userId == null) {
            return false;
        }
        ThumbStatusKey key = new ThumbStatusKey(userId, blogId);
        // true 和 false 均为命中；只有未命中才执行加载器，异常不转成 false。
        // Redis 是当前状态来源，不能从尚未同步的 MySQL 回填。
        return thumbStatusCache.getOrLoad(key, () -> Objects.requireNonNull(
                redisTemplate.opsForHash().hasKey(ThumbRedisKeys.userThumbKey(userId), blogId.toString()),
                "Redis 点赞状态查询未返回结果"));
    }

    /**
     * 一次读取当前页各博客的 Redis 点赞状态；缺失的字段视为未点赞。
     */
    @Override
    public Map<Long, Boolean> batchHasThumb(List<Long> blogIds, Long userId) {
        Map<Long, Boolean> result = new HashMap<>();
        if (blogIds == null || blogIds.isEmpty()) {
            return result;
        }
        if (userId == null) {
            blogIds.forEach(id -> result.put(id, false));
            return result;
        }
        List<ThumbStatusKey> keys = blogIds.stream().distinct()
                .map(id -> new ThumbStatusKey(userId, id)).toList();
        Map<ThumbStatusKey, Boolean> statuses = thumbStatusCache.getOrLoadBatch(keys, missing -> {
            List<Object> fields = missing.stream().map(key -> (Object) Long.toString(key.blogId())).toList();
            List<Object> values = Objects.requireNonNull(redisTemplate.opsForHash().multiGet(
                    ThumbRedisKeys.userThumbKey(userId), fields), "Redis 点赞状态查询未返回结果");
            if (values.size() != missing.size()) throw new IllegalStateException("Redis 返回数量不匹配");
            Map<ThumbStatusKey, Boolean> loaded = new HashMap<>();
            for (int i = 0; i < missing.size(); i++) loaded.put(missing.get(i), values.get(i) != null);
            return loaded;
        });
        statuses.forEach((key, value) -> result.put(key.blogId(), value));
        return result;
    }
}
