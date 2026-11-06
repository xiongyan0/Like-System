package com.xiongyan.like.controller;

import com.xiongyan.like.common.AuthTokenManager;
import com.xiongyan.like.common.Result;
import com.xiongyan.like.entity.User;
import com.xiongyan.like.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户相关接口。
 */
@RestController
@RequestMapping("/user")
public class UserController {

    private final UserService userService;
    private final AuthTokenManager authTokenManager;

    public UserController(UserService userService, AuthTokenManager authTokenManager) {
        this.userService = userService;
        this.authTokenManager = authTokenManager;
    }

    /**
     * 使用已有用户 ID 登录，并返回后续请求使用的 Token。
     */
    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        User user = userService.getById(request.userId());
        if (user == null) {
            return Result.error(400, "用户不存在");
        }

        String token = authTokenManager.createToken(user.getId());
        return Result.success(new LoginResponse(token, user));
    }

    /**
     * 登录请求参数。当前用户表没有密码字段，因此基础版本使用用户 ID 登录。
     */
    public record LoginRequest(@NotNull(message = "用户 ID 不能为空") Long userId) {
    }

    /**
     * 登录成功后的响应数据。
     */
    public record LoginResponse(String token, User user) {
    }
}
