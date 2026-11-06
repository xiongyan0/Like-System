package com.xiongyan.like.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xiongyan.like.model.entity.Thumb;
import com.xiongyan.like.mapper.ThumbMapper;
import com.xiongyan.like.service.ThumbService;
import org.springframework.stereotype.Service;

@Service
public class ThumbServiceImpl extends ServiceImpl<ThumbMapper, Thumb> implements ThumbService {
}
