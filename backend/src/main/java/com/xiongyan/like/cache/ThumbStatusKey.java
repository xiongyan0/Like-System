package com.xiongyan.like.cache;

/** 不可变的点赞状态组合键；record 按两个 ID 自动生成 equals 和 hashCode。 */
public record ThumbStatusKey(long userId, long blogId) {

    /** 拒绝无效 ID，防止将不同的非法请求写成可复用缓存。 */
    public ThumbStatusKey {
        if (userId <= 0 || blogId <= 0) {
            throw new IllegalArgumentException("用户 ID 和博客 ID 必须大于零");
        }
    }
}
