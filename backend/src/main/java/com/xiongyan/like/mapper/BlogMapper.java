package com.xiongyan.like.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xiongyan.like.model.entity.Blog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Map;

@Mapper
public interface BlogMapper extends BaseMapper<Blog> {

    /**
     * 一条 SQL 更新多个博客的点赞数，各博客分别增加对应的净变化量。
     * 仅传入非零变化量；若博客不存在或更新后为负数，该博客不会被更新。
     *
     * @param changes 博客 ID 到点赞数净变化量的映射
     * @return 实际更新的博客行数，调用方用它校验本批次是否全部成功
     */
    int batchUpdateLikeCount(@Param("changes") Map<Long, Long> changes);
}
