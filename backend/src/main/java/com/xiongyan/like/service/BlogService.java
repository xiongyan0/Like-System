package com.xiongyan.like.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiongyan.like.model.dto.BlogPageRequest;
import com.xiongyan.like.model.dto.BlogPageResponse;
import com.xiongyan.like.model.dto.BlogRequest;
import com.xiongyan.like.model.entity.Blog;

public interface BlogService extends IService<Blog> {

    Blog createBlog(BlogRequest request, Long userId);

    boolean updateBlog(Long blogId, BlogRequest request, Long userId);

    boolean deleteBlog(Long blogId, Long userId);

    BlogPageResponse pageBlogs(BlogPageRequest request);
}
