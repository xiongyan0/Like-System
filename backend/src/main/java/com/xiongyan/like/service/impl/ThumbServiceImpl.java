package com.xiongyan.like.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.xiongyan.like.common.ErrorCode;
import com.xiongyan.like.mapper.BlogMapper;
import com.xiongyan.like.model.entity.Blog;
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
        // 1. 检查 blog是否存在 和 user是否登录
        if (blogMapper.selectById(blogId) == null) {
            return ErrorCode.BLOG_NOT_FOUND;
        }
        if (lambdaQuery().eq(Thumb::getBlogId, blogId)
                .eq(Thumb::getUserId, userId).one() != null) {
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
        return null;
    }

    /**
     * 取消点赞：校验点赞记录后，在同一个事务中删除记录并减少点赞数。
     */
    @Override
    @Transactional
    public ErrorCode cancelThumb(Long blogId, Long userId) {
        // 1. 检查 blog是否存在 和 user是否登录
        if (blogMapper.selectById(blogId) == null) {
            return ErrorCode.BLOG_NOT_FOUND;
        }
        Thumb thumb = lambdaQuery().eq(Thumb::getBlogId, blogId)
                .eq(Thumb::getUserId, userId).one();
        if (thumb == null) {
            return ErrorCode.BLOG_NOT_THUMBED;
        }

        // 2. blog表：点赞数-1
        UpdateWrapper<Blog> wrapper = new UpdateWrapper<>();
        wrapper.eq("id", blogId).gt("like_count", 0)
                .setSql("like_count = like_count - 1");

        if (blogMapper.update(null, wrapper) != 1) {
            return ErrorCode.BLOG_NOT_THUMBED;
        }
        // 3. thumb表 删除对应点赞记录
        removeById(thumb.getId());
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
        return lambdaQuery()
                .eq(Thumb::getBlogId, blogId)
                .eq(Thumb::getUserId, userId)
                .exists();
    }
}
