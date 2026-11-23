package com.xiongyan.like.job;

import com.xiongyan.like.common.ThumbRedisKeys;
import com.xiongyan.like.service.ThumbBatchSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 按点赞时间片的长度定期同步刚结束的时间片。
 * 实际落库、批次去重和成功后的 Redis 清理统一由 ThumbBatchSyncService 负责。
 */
@Component
public class ThumbSyncJob {

    private static final Logger log = LoggerFactory.getLogger(ThumbSyncJob.class);

    private final ThumbBatchSyncService thumbBatchSyncService;
    private final long intervalSeconds;

    public ThumbSyncJob(ThumbBatchSyncService thumbBatchSyncService,
                        @Value("${thumb.sync.interval-seconds}") long intervalSeconds) {
        this.thumbBatchSyncService = thumbBatchSyncService;
        this.intervalSeconds = intervalSeconds;
    }

    /**
     * 每隔一个时间片检查一次上一个时间片；若本次同步失败，保留临时 Hash 供后续补偿任务重试。
     */
    @Scheduled(fixedRateString = "#{${thumb.sync.interval-seconds} * 1000}")
    public void syncPreviousTimeSlice() {
        // 1. 计算当前时间片的起点；上一个时间片的起点 = 当前起点 - 时间片长度。
        Instant now = Instant.now();
        long currentStart = Math.floorDiv(now.getEpochSecond(), intervalSeconds) * intervalSeconds;
        Instant previousStart = Instant.ofEpochSecond(currentStart - intervalSeconds);

        // 2. 得到 待同步Hash 的 key。
        String tempThumbKey = ThumbRedisKeys.tempThumbKey(previousStart, intervalSeconds);

        // 3. 落库服务负责读取净变化、事务更新 MySQL，并在提交后删除 Redis 临时记录。
        // 异常由调度器记录；此处不删除临时数据，后续可以安全重试。
        try {
            boolean applied = thumbBatchSyncService.syncTimeSlice(tempThumbKey);
            if (applied) {
                log.info("点赞时间片同步完成: {}", tempThumbKey);
            }
        } catch (Exception e) {
            log.error("点赞时间片同步失败，保留临时数据等待补偿: {}", tempThumbKey, e);
        }
    }
}
