package com.xiongyan.like.job;

import com.xiongyan.like.service.ThumbSyncCoordinator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 按点赞时间片的长度定期触发同步；优先处理最早的遗漏片，保持跨片顺序。
 */
@Component
public class ThumbSyncJob {

    private static final Logger log = LoggerFactory.getLogger(ThumbSyncJob.class);

    private final ThumbSyncCoordinator thumbSyncCoordinator;

    public ThumbSyncJob(ThumbSyncCoordinator thumbSyncCoordinator) {
        this.thumbSyncCoordinator = thumbSyncCoordinator;
    }

    /**
     * 每隔一个时间片处理最早的一个已结束时间片；失败时记录错误并留待重试。
     */
    @Scheduled(fixedRateString = "#{${thumb.sync.interval-seconds} * 1000}")
    public void syncOldestClosedSlice() {
        // 协调器扫描已结束的临时 Hash，并与补偿任务共享全局锁和时间顺序。
        try {
            int applied = thumbSyncCoordinator.syncClosedSlices(1);
            if (applied > 0) {
                log.info("点赞时间片同步完成，本轮处理 {} 个", applied);
            }
        } catch (Exception e) {
            log.error("点赞时间片同步失败，临时数据保留等待重试", e);
        }
    }
}
