package com.xiongyan.like.service.impl;

import com.xiongyan.like.common.thumb.ThumbTimeSliceUtils;
import com.xiongyan.like.service.ThumbTimeSliceService;
import com.xiongyan.like.service.ThumbSyncCoordinator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.stereotype.Service;

import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.NavigableSet;
import java.util.TreeSet;

/**
 * 从 Redis 查找未清理的临时 Hash，并在同一把 MySQL 命名锁下按时间顺序落库。
 * 正常任务与补偿任务都通过这个入口运行，避免先处理取消、后处理更早的点赞。
 * 命名锁占用一个数据库连接，落库事务使用另一个连接；连接池至少需要两个连接。
 */
@Service
public class ThumbSyncCoordinatorImpl implements ThumbSyncCoordinator {

    private static final Logger log = LoggerFactory.getLogger(ThumbSyncCoordinatorImpl.class);
    private static final String TEMP_PATTERN = "thumb:temp:*";
    private static final String LOCK_NAME = "like_system.thumb_sync";

    private final StringRedisTemplate redisTemplate;
    private final JdbcTemplate jdbcTemplate;
    private final ThumbTimeSliceService thumbTimeSliceService;
    private final long intervalSeconds;

    public ThumbSyncCoordinatorImpl(StringRedisTemplate redisTemplate, JdbcTemplate jdbcTemplate,
                                    ThumbTimeSliceService thumbTimeSliceService,
                                    @Value("${thumb.sync.interval-seconds}") long intervalSeconds) {
        this.redisTemplate = redisTemplate;
        this.jdbcTemplate = jdbcTemplate;
        this.thumbTimeSliceService = thumbTimeSliceService;
        this.intervalSeconds = intervalSeconds;
    }

    /**
     * 一轮处理最多 maxSlices 个时间片；已有其他任务执行时直接跳过本轮。
     * 命名锁由当前数据库连接持有，直到全部处理完毕才释放。
     */
    @Override
    public int syncClosedSlices(int maxSlices) {
        if (maxSlices <= 0 || intervalSeconds <= 0) {
            throw new IllegalArgumentException("时间片长度和每轮处理上限必须大于零");
        }
        return jdbcTemplate.execute((ConnectionCallback<Integer>) connection -> {
            // 1. 以非阻塞方式获取全局命名锁，避免多个实例或两类任务交叉落库。
            try (Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery("SELECT GET_LOCK('" + LOCK_NAME + "', 0)")) {
                if (!result.next() || result.getInt(1) != 1) {
                    return 0;
                }
            }

            try {
                // 2. 在锁内扫描并按时间排序，保证比当前片更早的待同步片先落库。
                NavigableSet<String> keys = findOldestClosedSlices(maxSlices);
                int applied = 0;
                for (String key : keys) {
                    // 3. 任何一片失败都停止本轮，后面的片等待下一轮，避免跨片乱序。
                    // syncTimeSlice 完成一次时间片落库事务 和 提交后的 Redis 清理。
                    try {
                        if (thumbTimeSliceService.syncTimeSlice(key)) {
                            applied++;
                        }
                    } catch (Exception e) {
                        throw new IllegalStateException("点赞时间片同步失败: " + key, e);
                    }
                }
                return applied;
            } finally {
                // 4. MySQL 命名锁与连接绑定，必须在归还连接前释放。
                try (Statement statement = connection.createStatement()) {
                    statement.execute("SELECT RELEASE_LOCK('" + LOCK_NAME + "')");
                }
            }
        });
    }

    /** 用 SCAN 迭代 Redis key，
     * 保留时间最早的 maxSlices 个已关闭时间片。
     */
    private NavigableSet<String> findOldestClosedSlices(int maxSlices) {
        // treeset 底层为红黑树，元素有序。
        NavigableSet<String> oldest = new TreeSet<>();
        // 一轮扫描只取一次当前时间，使所有 key 使用相同的结束判断时刻。
        long nowEpochSecond = Instant.now().getEpochSecond();
        // SCAN 分批遍历，避免 KEYS 命令一次性阻塞 Redis；count 是扫描提示值。
        // TEMP_PATTERN 是暂存表的命名规则，只有匹配成功的会被返回
        ScanOptions options = ScanOptions.scanOptions().match(TEMP_PATTERN).count(500).build();
        try (Cursor<String> cursor = redisTemplate.scan(options)) {
            while (cursor.hasNext()) {
                String key = cursor.next();
                if (!isClosedSlice(key, nowEpochSecond)) {
                    continue;
                }
                oldest.add(key);
                if (oldest.size() > maxSlices) {
                    oldest.pollLast();
                }
            }
        }
        return oldest;
    }

    /** 校验 key 的时间格式和时间片边界；
     * 当前仍接收写入的片不参与同步。
     */
    private boolean isClosedSlice(String key, long nowEpochSecond) {
        try {
            // 公共方法只负责规则；扫描遇到非法 key 时，由协调器记录日志并跳过。
            return ThumbTimeSliceUtils.isClosed(key, intervalSeconds, nowEpochSecond);
        } catch (IllegalArgumentException e) {
            log.warn("跳过非法时间片 key: {}，原因: {}", key, e.getMessage());
            return false;
        }
    }
}
