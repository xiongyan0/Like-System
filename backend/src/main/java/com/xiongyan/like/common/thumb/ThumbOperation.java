package com.xiongyan.like.common.thumb;

/** 待同步 Hash 的 value：相对于时间片开始时的点赞净变化。 */
public enum ThumbOperation {
    LIKE(1),
    UNLIKE(-1),
    UNCHANGED(0);

    private final int value;

    ThumbOperation(int value) {
        this.value = value;
    }

    /** 返回写入 Redis Hash 的数值。 */
    public int value() {
        return value;
    }
}
