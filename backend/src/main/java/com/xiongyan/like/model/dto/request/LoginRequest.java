package com.xiongyan.like.model.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * 用户登录请求参数。
 */
public record LoginRequest(
        @NotNull(message = "用户 ID 不能为空")
        Long userId
) {
}
