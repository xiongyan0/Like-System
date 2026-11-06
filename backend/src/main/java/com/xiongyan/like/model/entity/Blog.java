package com.xiongyan.like.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@TableName("blog")
@Data
public class Blog {

    @TableId(type = IdType.AUTO)
    private Long id;
    /** 发布该博客的用户 ID，对应 user.id。 */
    private Long userId;
    private String title;
    private String content;
    private Long likeCount;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

}
