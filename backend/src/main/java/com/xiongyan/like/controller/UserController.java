package com.xiongyan.like.controller;

import com.xiongyan.like.common.AuthTokenManager;
import com.xiongyan.like.common.Result;
import com.xiongyan.like.entity.User;
import com.xiongyan.like.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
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
     * 获取当前登录用户。
     *
     * <p>客户端需要在请求头中传递 Authorization: Bearer &lt;token&gt;。</p>
     */
    @GetMapping("/me")
    public Result<User> getCurrentUser(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        String token = extractToken(authorization);
        Long userId = authTokenManager.getUserId(token);
        if (userId == null) {
            return Result.error(401, "未登录或登录已失效");
        }

        User user = userService.getById(userId);
        if (user == null) {
            return Result.error(401, "当前用户不存在");
        }
        return Result.success(user);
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
