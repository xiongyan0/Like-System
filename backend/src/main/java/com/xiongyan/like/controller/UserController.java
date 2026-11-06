package com.xiongyan.like.controller;

import com.xiongyan.like.common.AuthTokenManager;
import com.xiongyan.like.common.BaseResponse;
import com.xiongyan.like.common.ErrorCode;
import com.xiongyan.like.common.ResultUtils;
import com.xiongyan.like.model.dto.LoginRequest;
import com.xiongyan.like.model.dto.LoginResponse;
import com.xiongyan.like.model.entity.User;
import com.xiongyan.like.service.UserService;
import jakarta.validation.Valid;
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
    public BaseResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        User user = userService.getById(request.userId());
        if (user == null) {
            return ResultUtils.error(ErrorCode.USER_NOT_FOUND);
        }

        // 优先复用已有 Token，避免同一用户每次登录都产生新的 Token。
        String token = authTokenManager.getToken(user.getId());
        if (token == null) {
            token = authTokenManager.createToken(user.getId());
        }
        return ResultUtils.success(new LoginResponse(token, user));
    }

    /**
     * 获取当前登录用户。
     *
     * <p>客户端需要在请求头中传递 Authorization: Bearer &lt;token&gt;。</p>
     */
    @GetMapping("get/login")
    public BaseResponse<User> getLoginUser(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        User user = userService.getLoginUser(authorization);
        if (user == null) {
            return ResultUtils.error(ErrorCode.UNAUTHORIZED);
        }
        return ResultUtils.success(user);
    }
}
