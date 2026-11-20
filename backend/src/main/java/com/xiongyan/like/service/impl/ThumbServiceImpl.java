package com.xiongyan.like.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xiongyan.like.common.ErrorCode;
import com.xiongyan.like.common.ThumbLuaResult;
import com.xiongyan.like.common.ThumbLuaScripts;
import com.xiongyan.like.common.ThumbRedisKeys;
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

@Service
public class ThumbServiceImpl extends ServiceImpl<ThumbMapper, Thumb> implements ThumbService {

    private final BlogMapper blogMapper;
    private final StringRedisTemplate redisTemplate;
    private final long intervalSeconds;

    public ThumbServiceImpl(BlogMapper blogMapper, StringRedisTemplate redisTemplate,
                            @Value("${thumb.sync.interval-seconds}") long intervalSeconds) {
        this.blogMapper = blogMapper;
        this.redisTemplate = redisTemplate;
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
        // Lua 内部完成是否已点赞的检查，并更新 2 个 hash
        // ThumbLuaScripts.LIKE 指出要执行的脚本,并传入	KEYS[1]，KEYS[2]，ARGV[1]，ARGV[2]
        String userThumbKey = ThumbRedisKeys.userThumbKey(userId);
        String tempThumbKey = ThumbRedisKeys.tempThumbKey(Instant.now(), intervalSeconds);
        Long code = redisTemplate.execute(ThumbLuaScripts.LIKE,
                Arrays.asList(userThumbKey, tempThumbKey),
                blogId.toString(), ThumbRedisKeys.tempThumbField(userId, blogId));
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
        // Lua 内部完成是否已点赞的检查，并更新 2 个 hash
        String userThumbKey = ThumbRedisKeys.userThumbKey(userId);
        String tempThumbKey = ThumbRedisKeys.tempThumbKey(Instant.now(), intervalSeconds);
        Long code = redisTemplate.execute(ThumbLuaScripts.UNLIKE,
                Arrays.asList(userThumbKey, tempThumbKey),
                blogId.toString(), ThumbRedisKeys.tempThumbField(userId, blogId));
        return switch (ThumbLuaResult.fromCode(code)) {
            case SUCCESS -> null;
            case NOT_LIKED -> ErrorCode.BLOG_NOT_THUMBED;
            default -> throw new IllegalStateException("取消点赞脚本返回了异常状态: " + code);
        };
    }

    /**
     * 查询指定用户是否点赞过指定博客；未登录用户不具备点赞状态。
     */
    @Override
    public boolean hasThumb(Long blogId, Long userId) {
        if (userId == null) {
            return false;
        }
        // Redis 是当前状态来源；取消点赞后不能用尚未同步的 MySQL 旧记录回填。
        return Boolean.TRUE.equals(redisTemplate.opsForHash().hasKey(
                ThumbRedisKeys.userThumbKey(userId), blogId.toString()));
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
        // HMGET 按传入 field 的顺序返回结果，null 表示该博客未在缓存中。
        List<Object> hashKeys = blogIds.stream().map(Object::toString)
                .map(key -> (Object) key).toList();
        List<Object> values = redisTemplate.opsForHash().multiGet(
                ThumbRedisKeys.userThumbKey(userId), hashKeys);

        // Redis 中的字段存在即为已点赞；不能根据延迟同步的 MySQL 回填缺失字段。
        for (int i = 0; i < blogIds.size(); i++) {
            boolean exists = values.get(i) != null;
            result.put(blogIds.get(i), exists);
        }
        return result;
    }
}
