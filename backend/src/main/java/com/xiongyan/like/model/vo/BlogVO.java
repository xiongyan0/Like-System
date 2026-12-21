package com.xiongyan.like.model.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 博客展示对象，只返回前端需要的字段，不直接暴露数据库实体。
 */
@Data
public class BlogVO {

    private Long id;
    private String title;
    private String content;
    private Long likeCount;
    /** 当前用户是否已经点赞。未登录时返回 false。 */
    private Boolean hasThumb;
    private boolean editable;
    private LocalDateTime createTime;
}
