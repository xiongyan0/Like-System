package com.xiongyan.like.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xiongyan.like.common.ErrorCode;
import com.xiongyan.like.common.ThumbRedisKeys;
import com.xiongyan.like.mapper.BlogMapper;
import com.xiongyan.like.model.entity.Blog;
import com.xiongyan.like.model.entity.Thumb;
import com.xiongyan.like.mapper.ThumbMapper;
import com.xiongyan.like.service.ThumbService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ThumbServiceImpl extends ServiceImpl<ThumbMapper, Thumb> implements ThumbService {

    private final BlogMapper blogMapper;
    private final StringRedisTemplate redisTemplate;

    public ThumbServiceImpl(BlogMapper blogMapper, StringRedisTemplate redisTemplate) {
        this.blogMapper = blogMapper;
        this.redisTemplate = redisTemplate;
    }

    /** 按用户组织点赞缓存，同一用户的博客 ID 都作为该 Hash 的 field。 */
    private String redisKey(Long userId) {
        return ThumbRedisKeys.userThumb(userId);
    }

    /**
     * 点赞：校验博客和重复记录后，在同一个事务中新增点赞记录并增加点赞数。
     */
    @Override
    @Transactional
    public ErrorCode createThumb(Long blogId, Long userId) {
        // 1. 先确认博客存在，再复用点赞状态查询（Redis 优先、未命中查 MySQL）。
        if (blogMapper.selectById(blogId) == null) {
            return ErrorCode.BLOG_NOT_FOUND;
        }
        if (hasThumb(blogId, userId)) {
            return ErrorCode.BLOG_ALREADY_THUMBED;
        }

        // 2. blog表：增加1个点赞
        Thumb thumb = new Thumb();
        thumb.setBlogId(blogId);
        thumb.setUserId(userId);
        // MyBatis-Plus 的更新条件构造器，描述需要修改的条目和内容
        UpdateWrapper<Blog> wrapper = new UpdateWrapper<>();
        wrapper.eq("id", blogId).setSql("like_count = like_count + 1");
        if (blogMapper.update(null, wrapper) != 1) {
            return ErrorCode.BLOG_NOT_FOUND;
        }
        // 3. thumb表 新增对应点赞记录
        save(thumb);
        // 数据库事务成功提交后再写缓存，避免回滚时 Redis 留下不存在的点赞。
        syncAfterCommit(() -> redisTemplate.opsForHash().put(redisKey(userId), blogId.toString(), thumb.getId().toString()));
        return null;
    }

    /**
     * 取消点赞：直接查询 MySQL 中的点赞记录，确认后删除；
     * 数据库提交成功后再清除对应的 Redis 缓存。
     */
    @Override
    @Transactional
    public ErrorCode cancelThumb(Long blogId, Long userId) {
        // 1. 确认博客存在，并从 MySQL 查询当前用户的点赞记录。
        if (blogMapper.selectById(blogId) == null) {
            return ErrorCode.BLOG_NOT_FOUND;
        }
        // 2. 从 MySQL 取得记录 ID 用于删除。
        Thumb thumb = lambdaQuery().eq(Thumb::getBlogId, blogId)
                .eq(Thumb::getUserId, userId).one();
        if (thumb == null) {
            return ErrorCode.BLOG_NOT_THUMBED;
        }

        // 3. 在数据库事务中减少点赞数，并按 ID + 用户 + 博客删除记录。
        UpdateWrapper<Blog> wrapper = new UpdateWrapper<>();
        wrapper.eq("id", blogId).gt("like_count", 0)
                .setSql("like_count = like_count - 1");

        if (blogMapper.update(null, wrapper) != 1) {
            return ErrorCode.BLOG_NOT_THUMBED;
        }
        LambdaQueryWrapper<Thumb> deleteCondition = new LambdaQueryWrapper<Thumb>()
                .eq(Thumb::getId, thumb.getId())
                .eq(Thumb::getUserId, userId)
                .eq(Thumb::getBlogId, blogId);
        if (!remove(deleteCondition)) {
            // 前一步已修改点赞数，必须抛异常才能回滚整个数据库事务。
            throw new IllegalStateException("删除点赞记录失败，已回滚点赞数更新");
        }
        // 数据库事务成功提交后再移除对应博客的缓存字段。
        syncAfterCommit(() -> redisTemplate.opsForHash().delete(redisKey(userId), blogId.toString()));
        return null;
    }

    /**
     * 查询指定用户是否点赞过指定博客；未登录用户不具备点赞状态。
     */
    @Override
    public boolean hasThumb(Long blogId, Long userId) {
        if (userId == null) {
            return false;
        }
        // 命中 Redis 时直接返回；未命中时还要兼容历史数据库记录。
        Boolean cached = redisTemplate.opsForHash().hasKey(redisKey(userId), blogId.toString());
        if (Boolean.TRUE.equals(cached)) {
            return true;
        }
        // 兼容 Redis 启用前已经存在的数据库记录，并把命中结果回填缓存。
        Thumb thumb = lambdaQuery().eq(Thumb::getBlogId, blogId)
                .eq(Thumb::getUserId, userId).one();
        if (thumb != null) {
            redisTemplate.opsForHash().put(redisKey(userId), blogId.toString(), thumb.getId().toString());
            return true;
        }
        return false;
    }

    /**
     * 一次读取当前页各博客的点赞状态；缓存缺失的部分通过一条数据库查询回填。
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
        List<Object> values = redisTemplate.opsForHash().multiGet(redisKey(userId), hashKeys);

        // 将redis的命中结果放到 result；收集未命中的id，后续到 mysql 进一步查询
        Set<Long> missing = new java.util.HashSet<>();
        for (int i = 0; i < blogIds.size(); i++) {
            boolean exists = values.get(i) != null;
            result.put(blogIds.get(i), exists);
            if (!exists) missing.add(blogIds.get(i));
        }
        if (!missing.isEmpty()) {
            List<Thumb> thumbs = lambdaQuery().in(Thumb::getBlogId, missing)
                    .eq(Thumb::getUserId, userId).list();
            thumbs.forEach(thumb -> {
                result.put(thumb.getBlogId(), true);
                redisTemplate.opsForHash().put(redisKey(userId), thumb.getBlogId().toString(), thumb.getId().toString());
            });
        }
        return result;
    }

    /**
     * 将缓存更新延迟到数据库事务提交后执行；无事务时立即执行。
     * @param action 要执行的 Redis 更新操作
     */
    private void syncAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { action.run(); }
            });
        } else {
            action.run();
        }
    }
}
