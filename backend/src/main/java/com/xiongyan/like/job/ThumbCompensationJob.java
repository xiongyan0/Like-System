package com.xiongyan.like.job;

import com.xiongyan.like.service.ThumbSyncCoordinator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定期补偿因停机、同步异常或任务延迟而遗留的点赞时间片。 */
@Component
public class ThumbCompensationJob {

    private static final Logger log = LoggerFactory.getLogger(ThumbCompensationJob.class);

    private final ThumbSyncCoordinator thumbSyncCoordinator;
    private final int maxSlices;

    public ThumbCompensationJob(ThumbSyncCoordinator thumbSyncCoordinator,
                                @Value("${thumb.sync.compensation-max-slices}") int maxSlices) {
        this.thumbSyncCoordinator = thumbSyncCoordinator;
        this.maxSlices = maxSlices;
    }

    /** 每轮最多补偿指定数量的旧片；失败片保留，下一轮继续从最早片处理。 */
    @Scheduled(fixedDelayString = "${thumb.sync.compensation-interval-ms}",
            initialDelayString = "${thumb.sync.compensation-interval-ms}")
    public void compensate() {
        try {
            // 执行补偿任务 并 返回成功执行的条目数
            int applied = thumbSyncCoordinator.syncClosedSlices(maxSlices);
            if (applied > 0) {
                log.info("点赞时间片补偿完成，本轮处理 {} 个", applied);
            }
        } catch (Exception e) {
            log.error("点赞时间片补偿失败，未处理的临时数据保留等待下次重试", e);
        }
    }
}
