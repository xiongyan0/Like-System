package com.xiongyan.like.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xiongyan.like.common.auth.AuthTokenManager;
import com.xiongyan.like.model.entity.User;
import com.xiongyan.like.mapper.UserMapper;
import com.xiongyan.like.service.UserService;
import org.springframework.stereotype.Service;

@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private final AuthTokenManager authTokenManager;

    public UserServiceImpl(AuthTokenManager authTokenManager) {
        this.authTokenManager = authTokenManager;
    }

    /**
     * 解析请求头中的 Token，并查询对应的用户。
     */
    @Override
    public User getLoginUser(String authorization) {
        String token = extractToken(authorization);
        Long userId = authTokenManager.getUserId(token);
        if (userId == null) {
            return null;
        }
        return getById(userId);
    }

    /**
     * 从标准 Bearer 请求头中提取 Token。
     */
    private String extractToken(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        return authorization.substring("Bearer ".length()).trim();
    }
}
