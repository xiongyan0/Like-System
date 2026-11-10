package com.xiongyan.like.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiongyan.like.model.dto.request.BlogPageRequest;
import com.xiongyan.like.model.dto.response.BlogPageResponse;
import com.xiongyan.like.model.dto.request.BlogRequest;
import com.xiongyan.like.model.entity.Blog;
import com.xiongyan.like.model.vo.BlogVO;

public interface BlogService extends IService<Blog> {

    BlogVO createBlog(BlogRequest request, Long userId);

    BlogVO updateBlog(Long blogId, BlogRequest request, Long userId);

    boolean deleteBlog(Long blogId, Long userId);

    BlogPageResponse pageBlogs(BlogPageRequest request);

    BlogVO getBlogVOById(Long blogId);
}
