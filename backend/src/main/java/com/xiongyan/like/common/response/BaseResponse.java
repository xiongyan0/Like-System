package com.xiongyan.like.common.response;

/**
 * 通用接口返回结构，只负责描述响应数据，不负责创建响应对象。
 */
public record BaseResponse<T>(int code, String message, T data) {
}
