package com.xiongyan.like.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xiongyan.like.model.entity.Blog;
import com.xiongyan.like.mapper.BlogMapper;
import com.xiongyan.like.service.BlogService;
import org.springframework.stereotype.Service;

@Service
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements BlogService {
}
