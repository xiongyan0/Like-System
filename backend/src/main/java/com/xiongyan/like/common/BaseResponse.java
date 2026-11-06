package com.xiongyan.like.common;

public record BaseResponse<T>(int code, String message, T data) {

    public static <T> BaseResponse<T> success(T data) {
        return new BaseResponse<>(0, "ok", data);
    }

    public static <T> BaseResponse<T> success() {
        return success(null);
    }

    /**
     * 返回失败结果，统一封装业务错误信息。
     */
    public static <T> BaseResponse<T> error(int code, String message) {
        return new BaseResponse<>(code, message, null);
    }

    /**
     * 根据统一错误码生成失败结果。
     */
    public static <T> BaseResponse<T> error(ErrorCode errorCode) {
        return error(errorCode.getCode(), errorCode.getMessage());
    }
}
