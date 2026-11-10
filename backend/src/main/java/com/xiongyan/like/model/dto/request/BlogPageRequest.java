package com.xiongyan.like.model.dto.request;

import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 博客分页查询请求参数。
 */
@Data
public class BlogPageRequest {

    /** 当前页码，默认查询第 1 页。 */
    @Min(value = 1, message = "页码必须大于 0")
    private long current = 1;
}
