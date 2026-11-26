package com.xiongyan.like.controller;

import com.xiongyan.like.common.response.BaseResponse;
import com.xiongyan.like.common.response.ErrorCode;
import com.xiongyan.like.common.response.ResultUtils;
import com.xiongyan.like.model.entity.User;
import com.xiongyan.like.service.ThumbService;
import com.xiongyan.like.service.UserService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 点赞和取消点赞接口。
 */
@RestController
@RequestMapping("/blog/{blogId}/thumb")
public class ThumbController {

    private final ThumbService thumbService;
    private final UserService userService;

    public ThumbController(ThumbService thumbService, UserService userService) {
        this.thumbService = thumbService;
        this.userService = userService;
    }

    /**
     * 创建点赞记录。
     */
    @PostMapping
    public BaseResponse<Void> createThumb(
            @PathVariable Long blogId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        User user = userService.getLoginUser(authorization);
        if (user == null) {
            return ResultUtils.error(ErrorCode.UNAUTHORIZED);
        }

        ErrorCode errorCode = thumbService.createThumb(blogId, user.getId());
        return errorCode == null
                ? ResultUtils.success()
                : ResultUtils.error(errorCode);
    }

    /**
     * 删除点赞记录。
     */
    @DeleteMapping
    public BaseResponse<Void> cancelThumb(
            @PathVariable Long blogId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        User user = userService.getLoginUser(authorization);
        if (user == null) {
            return ResultUtils.error(ErrorCode.UNAUTHORIZED);
        }

        ErrorCode errorCode = thumbService.cancelThumb(blogId, user.getId());
        return errorCode == null
                ? ResultUtils.success()
                : ResultUtils.error(errorCode);
    }
}
