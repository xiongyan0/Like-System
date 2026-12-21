package com.xiongyan.like.model.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 博客分页查询请求参数。
 */
@Data
public class BlogPageRequest {

    /** 当前页码，默认查询第 1 页。 */
    @Min(value = 1, message = "页码必须大于 0")
    private long current = 1;

    @Size(max = 128, message = "搜索标题最多 128 个字符")
    private String title;
}
