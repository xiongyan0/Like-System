package com.xiongyan.like.controller;

import com.xiongyan.like.common.auth.AuthTokenManager;
import com.xiongyan.like.common.response.BaseResponse;
import com.xiongyan.like.common.response.ErrorCode;
import com.xiongyan.like.common.response.ResultUtils;
import com.xiongyan.like.model.entity.User;
import com.xiongyan.like.model.vo.UserVO;
import com.xiongyan.like.service.UserService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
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
    public BaseResponse<UserVO> login(Long userId, HttpServletResponse response) {
        User user = userService.getById(userId);
        if (user == null) {
            return ResultUtils.error(ErrorCode.USER_NOT_FOUND);
        }

        // 优先复用已有 Token，避免同一用户每次登录都产生新的 Token。
        String token = authTokenManager.getToken(user.getId());
        if (token == null) {
            token = authTokenManager.createToken(user.getId());
        }
        // 响应体返回用户信息，Token 放入响应头，前端仍然可以继续使用 Token 认证。
        response.setHeader("Authorization", "Bearer " + token);
        return ResultUtils.success(toUserVO(user));
    }

    /**
     * 获取当前登录用户。
     *
     * <p>客户端需要在请求头中传递 Authorization: Bearer &lt;token&gt;。</p>
     */
    @GetMapping("get/login")
    public BaseResponse<UserVO> getLoginUser(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        User user = userService.getLoginUser(authorization);
        if (user == null) {
            return ResultUtils.error(ErrorCode.UNAUTHORIZED);
        }
        return ResultUtils.success(toUserVO(user));
    }

    /**
     * 将数据库用户实体转换为接口展示对象。
     */
    private UserVO toUserVO(User user) {
        UserVO userVO = new UserVO();
        userVO.setId(user.getId());
        userVO.setNickname(user.getNickname());
        return userVO;
    }
}
