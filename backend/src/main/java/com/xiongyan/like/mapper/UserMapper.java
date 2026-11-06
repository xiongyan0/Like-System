package com.xiongyan.like.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xiongyan.like.model.entity.User;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapper<User> {
}
