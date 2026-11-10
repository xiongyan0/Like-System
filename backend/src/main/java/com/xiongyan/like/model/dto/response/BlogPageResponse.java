package com.xiongyan.like.model.dto.response;

import com.xiongyan.like.model.vo.BlogVO;

import java.util.List;

/**
 * 博客分页查询响应结果，避免 Controller 直接暴露 MyBatis-Plus 的 Page 对象。
 */
public record BlogPageResponse(
        List<BlogVO> records,
        long current,
        long size,
        long total,
        long pages
) {
}
