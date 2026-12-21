package com.xiongyan.like.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BlogSearchRequest(
        @NotBlank(message = "请输入搜索标题")
        @Size(max = 128, message = "搜索标题最多 128 个字符")
        String title
) {
}
