package com.xiongyan.like.common.response;

/**
 * 统一管理业务错误码，避免在 Controller 中直接使用数字和错误文案。
 */
public enum ErrorCode {

    USER_NOT_FOUND(400, "用户不存在"),
    BLOG_NOT_FOUND(404, "博客不存在"),
    BLOG_NO_PERMISSION(403, "无权操作该博客"),
    UNAUTHORIZED(401, "未登录、登录已失效或当前用户不存在"),
    BLOG_ALREADY_THUMBED(409, "已经点赞过该博客"),
    BLOG_NOT_THUMBED(400, "尚未点赞该博客");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
