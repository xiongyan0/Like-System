package com.xiongyan.like.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.xiongyan.like.model.entity.User;

public interface UserService extends IService<User> {

    /**
     * 根据 Authorization 请求头获取当前登录用户。
     *
     * @param authorization 标准 Bearer Token 请求头
     * @return 当前用户；未登录或用户不存在时返回 null
     */
    User getLoginUser(String authorization);
}
