package com.xiongyan.like.common;

public record Result<T>(int code, String message, T data) {

    public static <T> Result<T> success(T data) {

        return new Result<>(0, "ok", data);
    }

    public static <T> Result<T> success() {

        return success(null);
    }

    /**
     * 返回失败结果，统一封装业务错误信息。
     */
    public static <T> Result<T> error(int code, String message) {

        return new Result<>(code, message, null);
    }
}
