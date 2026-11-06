package com.xiongyan.like.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@TableName("user")
@Data
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String nickname;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

}
