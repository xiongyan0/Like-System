package com.xiongyan.like.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xiongyan.like.common.ErrorCode;
import com.xiongyan.like.model.entity.Thumb;
import com.xiongyan.like.service.BlogService;
import com.xiongyan.like.mapper.ThumbMapper;
import com.xiongyan.like.service.ThumbService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ThumbServiceImpl extends ServiceImpl<ThumbMapper, Thumb> implements ThumbService {

    private final BlogService blogService;

    public ThumbServiceImpl(BlogService blogService) {
        this.blogService = blogService;
    }

    /**
     * 点赞：校验博客和重复记录后，在同一个事务中新增点赞记录并增加点赞数。
     */
    @Override
    @Transactional
    public ErrorCode thumb(Long blogId, Long userId) {
        if (blogService.getById(blogId) == null) {
            return ErrorCode.BLOG_NOT_FOUND;
        }
        if (lambdaQuery().eq(Thumb::getBlogId, blogId)
                .eq(Thumb::getUserId, userId).one() != null) {
            return ErrorCode.BLOG_ALREADY_THUMBED;
        }

        Thumb thumb = new Thumb();
        thumb.setBlogId(blogId);
        thumb.setUserId(userId);
        save(thumb);
        blogService.increaseLikeCount(blogId);
        return null;
    }

    /**
     * 取消点赞：校验点赞记录后，在同一个事务中删除记录并减少点赞数。
     */
    @Override
    @Transactional
    public ErrorCode cancelThumb(Long blogId, Long userId) {
        if (blogService.getById(blogId) == null) {
            return ErrorCode.BLOG_NOT_FOUND;
        }
        Thumb thumb = lambdaQuery().eq(Thumb::getBlogId, blogId)
                .eq(Thumb::getUserId, userId).one();
        if (thumb == null) {
            return ErrorCode.BLOG_NOT_THUMBED;
        }

        removeById(thumb.getId());
        blogService.decreaseLikeCount(blogId);
        return null;
    }
}
