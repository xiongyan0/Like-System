package com.xiongyan.like.model.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 新增或修改博客的请求参数。
 */
public record BlogRequest(
        @NotBlank(message = "博客标题不能为空")
        String title,
        @NotBlank(message = "博客内容不能为空")
        String content
) {
}
