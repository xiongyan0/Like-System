package com.xiongyan.like.model.vo;

import lombok.Data;

/**
 * 用户展示对象，只返回接口需要的用户信息。
 */
@Data
public class UserVO {

    private Long id;
    private String nickname;
}
