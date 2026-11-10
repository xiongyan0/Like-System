package com.xiongyan.like.model.dto;

import com.xiongyan.like.model.entity.Blog;

import java.util.List;

/**
 * 博客分页查询响应结果，避免 Controller 直接暴露 MyBatis-Plus 的 Page 对象。
 */
public record BlogPageResponse(
        List<Blog> records,
        long current,
        long size,
        long total,
        long pages
) {
}
