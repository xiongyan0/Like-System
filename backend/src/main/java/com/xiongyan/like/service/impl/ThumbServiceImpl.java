package com.xiongyan.like.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.xiongyan.like.common.ErrorCode;
import com.xiongyan.like.mapper.BlogMapper;
import com.xiongyan.like.model.entity.Thumb;
import com.xiongyan.like.mapper.ThumbMapper;
import com.xiongyan.like.service.ThumbService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ThumbServiceImpl extends ServiceImpl<ThumbMapper, Thumb> implements ThumbService {

    private final BlogMapper blogMapper;

    public ThumbServiceImpl(BlogMapper blogMapper) {
        this.blogMapper = blogMapper;
    }

    /**
     * 点赞：校验博客和重复记录后，在同一个事务中新增点赞记录并增加点赞数。
     */
    @Override
    @Transactional
    public ErrorCode createThumb(Long blogId, Long userId) {
        if (blogMapper.selectById(blogId) == null) {
            return ErrorCode.BLOG_NOT_FOUND;
        }
        if (lambdaQuery().eq(Thumb::getBlogId, blogId)
                .eq(Thumb::getUserId, userId).one() != null) {
            return ErrorCode.BLOG_ALREADY_THUMBED;
        }

        Thumb thumb = new Thumb();
        thumb.setBlogId(blogId);
        thumb.setUserId(userId);
        UpdateWrapper<com.xiongyan.like.model.entity.Blog> wrapper = new UpdateWrapper<>();
        wrapper.eq("id", blogId).setSql("like_count = like_count + 1");
        if (blogMapper.update(null, wrapper) != 1) {
            return ErrorCode.BLOG_NOT_FOUND;
        }
        save(thumb);
        return null;
    }

    /**
     * 取消点赞：校验点赞记录后，在同一个事务中删除记录并减少点赞数。
     */
    @Override
    @Transactional
    public ErrorCode cancelThumb(Long blogId, Long userId) {
        // 1. 检查 userid 和 blogid
        if (blogMapper.selectById(blogId) == null) {
            return ErrorCode.BLOG_NOT_FOUND;
        }
        Thumb thumb = lambdaQuery().eq(Thumb::getBlogId, blogId)
                .eq(Thumb::getUserId, userId).one();
        if (thumb == null) {
            return ErrorCode.BLOG_NOT_THUMBED;
        }

        // 2. thumb表 移除该用户的点赞
        UpdateWrapper<com.xiongyan.like.model.entity.Blog> wrapper = new UpdateWrapper<>();
        wrapper.eq("id", blogId).gt("like_count", 0)
                .setSql("like_count = like_count - 1");
        if (blogMapper.update(null, wrapper) != 1) {
            return ErrorCode.BLOG_NOT_THUMBED;
        }
        removeById(thumb.getId());
        return null;
    }
}
