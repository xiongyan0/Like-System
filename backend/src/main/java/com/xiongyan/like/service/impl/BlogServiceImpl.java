package com.xiongyan.like.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.xiongyan.like.model.dto.BlogPageRequest;
import com.xiongyan.like.model.dto.BlogRequest;
import com.xiongyan.like.model.entity.Blog;
import com.xiongyan.like.model.vo.BlogVO;
import com.xiongyan.like.model.vo.BlogPageVO;
import com.xiongyan.like.mapper.BlogMapper;
import com.xiongyan.like.service.BlogService;
import org.springframework.stereotype.Service;

@Service
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements BlogService {

    /**
     * 创建博客，并记录当前登录用户为发布者。
     */
    @Override
    public BlogVO createBlog(BlogRequest request, Long userId) {
        if (request == null || request.getTitle() == null || request.getTitle().isBlank()) {
            throw new IllegalArgumentException("博客标题不能为空");
        }
        Blog blog = new Blog();
        blog.setUserId(userId);
        blog.setTitle(request.getTitle());
        blog.setContent(request.getContent());
        blog.setLikeCount(0L);
        save(blog);
        return toBlogVO(blog);
    }

    /**
     * 修改博客；只有博客发布者可以修改。
     */
    @Override
    public BlogVO updateBlog(Long blogId, BlogRequest request, Long userId) {
        if (request == null || request.getTitle() == null || request.getTitle().isBlank()) {
            throw new IllegalArgumentException("博客标题不能为空");
        }
        Blog blog = getById(blogId);
        if (blog == null || !userId.equals(blog.getUserId())) {
            return null;
        }
        blog.setTitle(request.getTitle());
        blog.setContent(request.getContent());
        return updateById(blog) ? toBlogVO(blog) : null;
    }

    /**
     * 删除博客；只有博客发布者可以删除。
     */
    @Override
    public boolean deleteBlog(Long blogId, Long userId) {
        Blog blog = getById(blogId);
        if (blog == null || !userId.equals(blog.getUserId())) {
            return false;
        }
        return removeById(blogId);
    }

    /**
     * 分页查询博客，分页参数由 MyBatis-Plus 分页插件处理。
     */
    @Override
    public BlogPageVO pageBlogs(BlogPageRequest request) {
        // 统一设置每页 10 条，前端只需要传入页码即可。
        Page<Blog> page = page(new Page<>(request.getCurrent(), 10));
        return new BlogPageVO(
                page.getRecords().stream().map(this::toBlogVO).toList(),
                page.getCurrent(),
                page.getSize(),
                page.getTotal(),
                page.getPages()
        );
    }

    /**
     * 查询博客详情并转换为只面向前端的展示对象。
     */
    @Override
    public BlogVO getBlogVOById(Long blogId) {
        Blog blog = getById(blogId);
        return blog == null ? null : toBlogVO(blog);
    }

    /**
     * 将数据库实体转换为博客展示对象，避免直接暴露 userId、updateTime 等字段。
     */
    private BlogVO toBlogVO(Blog blog) {
        BlogVO blogVO = new BlogVO();
        blogVO.setId(blog.getId());
        blogVO.setTitle(blog.getTitle());
        blogVO.setContent(blog.getContent());
        blogVO.setLikeCount(blog.getLikeCount());
        blogVO.setCreateTime(blog.getCreateTime());
        return blogVO;
    }

    /**
     * 增加博客点赞数。
     */
    @Override
    public boolean createThumb(Long blogId) {
        UpdateWrapper<Blog> wrapper = new UpdateWrapper<>();
        wrapper.eq("id", blogId).setSql("like_count = like_count + 1");
        return update(wrapper);
    }

    /**
     * 减少博客点赞数。
     */
    @Override
    public boolean cancelThumb(Long blogId) {
        UpdateWrapper<Blog> wrapper = new UpdateWrapper<>();
        wrapper.eq("id", blogId)
                .gt("like_count", 0)
                .setSql("like_count = like_count - 1");
        return update(wrapper);
    }
}
