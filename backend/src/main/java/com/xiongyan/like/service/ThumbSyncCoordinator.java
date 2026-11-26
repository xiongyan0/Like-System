package com.xiongyan.like.service;

/** 协调正常同步和补偿同步，按时间顺序处理 Redis 中已结束的点赞时间片。 */
public interface ThumbSyncCoordinator {

    /**
     * 查找并同步最早的若干个已结束时间片。
     *
     * @param maxSlices 本轮最多处理的时间片数量，必须大于零
     * @return 本轮实际落库的时间片数量
     */
    int syncClosedSlices(int maxSlices);
}
