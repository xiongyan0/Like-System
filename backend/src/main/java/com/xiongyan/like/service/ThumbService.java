package com.xiongyan.like.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.xiongyan.like.common.response.ErrorCode;
import com.xiongyan.like.model.entity.Thumb;

import java.util.List;
import java.util.Map;

public interface ThumbService extends IService<Thumb> {

    ErrorCode createThumb(Long blogId, Long userId);

    ErrorCode cancelThumb(Long blogId, Long userId);

    boolean hasThumb(Long blogId, Long userId);

    /**
     * 批量查询当前用户对指定博客的点赞状态；未登录时全部返回 false。
     * @param blogIds 当前页的博客 ID
     * @param userId 当前用户 ID，未登录时为 null
     * @return 博客 ID 到点赞状态的映射
     */
    Map<Long, Boolean> batchHasThumb(List<Long> blogIds, Long userId);
}
