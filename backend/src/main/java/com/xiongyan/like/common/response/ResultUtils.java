package com.xiongyan.like.common.response;

/**
 * 统一返回结果创建工具类。
 */
public final class ResultUtils {

    private ResultUtils() {
    }

    /**
     * 创建成功响应。
     */
    public static <T> BaseResponse<T> success(T data) {
        return new BaseResponse<>(0, "ok", data);
    }

    /**
     * 创建无业务数据的成功响应。
     */
    public static <T> BaseResponse<T> success() {
        return success(null);
    }

    /**
     * 根据统一错误码创建失败响应。
     */
    public static <T> BaseResponse<T> error(ErrorCode errorCode) {
        return new BaseResponse<>(errorCode.getCode(), errorCode.getMessage(), null);
    }

    /**
     * 使用指定错误信息创建失败响应。
     */
    public static <T> BaseResponse<T> error(ErrorCode errorCode, String message) {
        return new BaseResponse<>(errorCode.getCode(), message, null);
    }
}
