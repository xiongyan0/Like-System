package com.xiongyan.like.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiongyan.like.model.dto.BlogPageRequest;
import com.xiongyan.like.model.dto.BlogPageResponse;
import com.xiongyan.like.model.dto.BlogRequest;
import com.xiongyan.like.model.entity.Blog;
import com.xiongyan.like.mapper.BlogMapper;
import com.xiongyan.like.service.BlogService;
import org.springframework.stereotype.Service;

@Service
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements BlogService {

    /**
     * 创建博客，并记录当前登录用户为发布者。
     */
    @Override
    public Blog createBlog(BlogRequest request, Long userId) {
        validateRequest(request);
        Blog blog = new Blog();
        blog.setUserId(userId);
        blog.setTitle(request.getTitle());
        blog.setContent(request.getContent());
        blog.setLikeCount(0L);
        save(blog);
        return blog;
    }

    /**
     * 修改博客；只有博客发布者可以修改。
     */
    @Override
    public boolean updateBlog(Long blogId, BlogRequest request, Long userId) {
        validateRequest(request);
        Blog blog = getById(blogId);
        if (blog == null || !userId.equals(blog.getUserId())) {
            return false;
        }
        blog.setTitle(request.getTitle());
        blog.setContent(request.getContent());
        return updateById(blog);
    }

    /**
     * 校验博客标题和内容，避免依赖 Controller 的参数校验注解。
     */
    private void validateRequest(BlogRequest request) {
        if (request == null || request.getTitle() == null || request.getTitle().isBlank()) {
            throw new IllegalArgumentException("博客标题不能为空");
        }
        if (request.getContent() == null || request.getContent().isBlank()) {
            throw new IllegalArgumentException("博客内容不能为空");
        }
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
    public BlogPageResponse pageBlogs(BlogPageRequest request) {
        // 统一设置每页 10 条，前端只需要传入页码即可。
        Page<Blog> page = page(new Page<>(request.getCurrent(), 10));
        return new BlogPageResponse(
                page.getRecords(),
                page.getCurrent(),
                page.getSize(),
                page.getTotal(),
                page.getPages()
        );
    }
}
