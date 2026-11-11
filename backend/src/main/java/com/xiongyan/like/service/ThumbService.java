package com.xiongyan.like.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.xiongyan.like.common.ErrorCode;
import com.xiongyan.like.model.entity.Thumb;

public interface ThumbService extends IService<Thumb> {

    ErrorCode createThumb(Long blogId, Long userId);

    ErrorCode cancelThumb(Long blogId, Long userId);

    boolean hasThumb(Long blogId, Long userId);
}
