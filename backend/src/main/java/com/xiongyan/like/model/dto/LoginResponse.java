package com.xiongyan.like.model.dto;

import com.xiongyan.like.model.entity.User;

/**
 * 用户登录成功后的响应数据。
 */
public record LoginResponse(String token, User user) {
}
