package com.xiongyan.like.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.xiongyan.like.model.dto.BlogPageRequest;
import com.xiongyan.like.model.dto.BlogRequest;
import com.xiongyan.like.model.entity.Blog;
import com.xiongyan.like.model.vo.BlogVO;
import com.xiongyan.like.model.vo.BlogPageVO;

public interface BlogService extends IService<Blog> {

    BlogVO createBlog(BlogRequest request, Long userId);

    BlogVO updateBlog(Long blogId, BlogRequest request, Long userId);

    boolean deleteBlog(Long blogId, Long userId);

    BlogPageVO pageBlogs(BlogPageRequest request);

    BlogVO getBlogVOById(Long blogId);

    /**
     * 增加博客点赞数。
     */
    boolean increaseLikeCount(Long blogId);

    /**
     * 减少博客点赞数。
     */
    boolean decreaseLikeCount(Long blogId);
}
