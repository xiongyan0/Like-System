package com.xiongyan.like.model.dto;

import lombok.Data;

/**
 * 新增或修改博客的请求参数。
 */
@Data
public class BlogRequest {

    private String title;
    private String content;
}
