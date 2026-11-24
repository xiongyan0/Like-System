package com.xiongyan.like.service.impl;

import com.xiongyan.like.mapper.BlogMapper;
import com.xiongyan.like.service.ThumbBatchSyncService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 将一个已结束的临时点赞时间片安全写入 MySQL；定时任务和补偿任务复用此入口。
 * 数据库中的批次标记与点赞变更一起提交，重复调用不会重复增减点赞数。
 */
@Service
public class ThumbBatchSyncServiceImpl implements ThumbBatchSyncService {

    private static final String TEMP_PREFIX = "thumb:temp:";
    // 限制单条 CASE SQL 的长度和参数数量，避免高并发时间片生成过大的 SQL。
    private static final int BLOG_COUNT_BATCH_SIZE = 200;
    private static final DateTimeFormatter SLICE_FORMAT = DateTimeFormatter.ofPattern("uuuuMMddHHmmss")
            .withResolverStyle(ResolverStyle.STRICT);

    private final StringRedisTemplate redisTemplate;
    private final JdbcTemplate jdbcTemplate;
    private final BlogMapper blogMapper;
    private final TransactionTemplate transactionTemplate;
    private final long intervalSeconds;

    public ThumbBatchSyncServiceImpl(StringRedisTemplate redisTemplate, JdbcTemplate jdbcTemplate,
                                 BlogMapper blogMapper,
                                 TransactionTemplate transactionTemplate,
                                 @Value("${thumb.sync.interval-seconds}") long intervalSeconds) {
        this.redisTemplate = redisTemplate;
        this.jdbcTemplate = jdbcTemplate;
        this.blogMapper = blogMapper;
        this.transactionTemplate = transactionTemplate;
        this.intervalSeconds = intervalSeconds;
    }

    /**
     * 处理一个完整时间片。只有时间片结束后才能调用，避免读取时仍有请求写入。
     * @param tempThumbKey 例如 thumb:temp:20261120022030
     * @return true 表示本次完成落库；false 表示无数据或该批次已处理
     */
    @Override
    public boolean syncTimeSlice(String tempThumbKey) {
        ensureClosedSlice(tempThumbKey);
        // 1. 取出key对应的 field->value 集合
        Map<Object, Object> raw = redisTemplate.opsForHash().entries(tempThumbKey);
        if (raw.isEmpty()) {
            return false;
        }
        // 2. 先依次解析，分别收集 thumb表 和 blog表 用到的操作信息。
        Map<Long, Long> countChanges = new HashMap<>();
        Map<String, Integer> operations = new HashMap<>();
        raw.forEach((field, value) -> {
            // 3. 解析 userid 和 blogid
            String pair = field.toString();
            String[] ids = pair.split(":", -1);
            if (ids.length != 2) {
                throw new IllegalArgumentException("非法临时点赞字段: " + pair);
            }
            long userId = Long.parseLong(ids[0]);
            long blogId = Long.parseLong(ids[1]);
            // 4. 解析 value
            int change = Integer.parseInt(value.toString());
            if (userId <= 0 || blogId <= 0 || change < -1 || change > 1) {
                throw new IllegalArgumentException("非法临时点赞操作: " + pair + "=" + value);
            }
            // 5. 收集每个{userid, blogid} 对应的value值。同一个key的value会覆盖，因此只收集最后一次的记录
            // 收集 每个blog对应的value值（value = merge(change,sum））
            operations.put(pair, change);
            countChanges.merge(blogId, (long) change, Long::sum);
        });

        // 6. 执行数据库事务并取出执行结果
        Boolean applied = transactionTemplate.execute(status -> {
            // 7. INSERT IGNORE 受 batch_key 主键保护，只有成功插入标记的事务才能修改业务表
            int claimed = jdbcTemplate.update("INSERT IGNORE INTO thumb_sync_batch(batch_key) VALUES (?)", tempThumbKey);
            if (claimed == 0) {
                return false;
            }
            // 8.更新点赞表：遍历操作列表，跳过抵消的操作
            for (Map.Entry<String, Integer> item : operations.entrySet()) {
                int change = item.getValue();
                if (change == 0) {
                    continue;
                }
                String[] ids = item.getKey().split(":", 2);
                long userId = Long.parseLong(ids[0]);
                long blogId = Long.parseLong(ids[1]);
                // 9. 根据 change 的值判断是 插入 还是 删除 操作
                int rows = change == 1
                        ? jdbcTemplate.update("INSERT INTO thumb(user_id, blog_id) VALUES (?, ?)", userId, blogId)
                        : jdbcTemplate.update("DELETE FROM thumb WHERE user_id = ? AND blog_id = ?", userId, blogId);
                // 10. redis和db不一致时抛异常：点赞但是db已有记录，或者取消但是db无记录
                if (rows != 1) {
                    throw new IllegalStateException("点赞关系与临时记录不一致: " + item.getKey());
                }
            }
            // 11. 按博客汇总后的净变化分批更新；任一博客未更新就回滚整个时间片。
            batchUpdateBlogCounts(countChanges);
            return true;
        });

        // 数据库事务已提交（或批次早已提交）后才清理 Redis；清理失败可重试。
        redisTemplate.delete(tempThumbKey);
        return Boolean.TRUE.equals(applied);
    }

    /**
     * 分批执行自定义 SQL，避免按博客逐条发送 UPDATE，也避免单条 SQL 过大。
     * 此方法在 syncTimeSlice 的数据库事务内调用。
     */
    private void batchUpdateBlogCounts(Map<Long, Long> countChanges) {
        Map<Long, Long> batch = new LinkedHashMap<>();
        for (Map.Entry<Long, Long> entry : countChanges.entrySet()) {
            // 同一博客的点赞与取消可能相互抵消；净变化为 0 时无需更新。
            if (entry.getValue() == 0) {
                continue;
            }
            batch.put(entry.getKey(), entry.getValue());
            if (batch.size() == BLOG_COUNT_BATCH_SIZE) {
                updateBlogCountBatch(batch);
                batch.clear();
            }
        }
        // 处理不足一批的剩余博客；空批次不生成 CASE SQL。
        if (!batch.isEmpty()) {
            updateBlogCountBatch(batch);
        }
    }

    /** 执行一批点赞数更新，并校验所有博客都已成功更新。 */
    private void updateBlogCountBatch(Map<Long, Long> batch) {
        // 调用mapper层执行 更新数据库操作，并返回更新的行数
        int rows = blogMapper.batchUpdateLikeCount(batch);
        if (rows != batch.size()) {
            throw new IllegalStateException("博客点赞数批量更新失败，预期 " + batch.size() + " 行，实际 " + rows + " 行");
        }
    }

    /**
     * 在落库前确认这个 Redis 临时 Hash 对应一个合法、已经结束的时间片。
     */
    private void ensureClosedSlice(String key) {
        // 1. key不为空 且是 时间片hash的key（前缀为thumb:temp:）
        if (key == null || !key.startsWith(TEMP_PREFIX)) {
            throw new IllegalArgumentException("非法临时时间片 key: " + key);
        }
        // 2. 根据 key 解析出当前时间，并转为秒数
        LocalDateTime start = LocalDateTime.parse(key.substring(TEMP_PREFIX.length()), SLICE_FORMAT);
        long epoch = start.toEpochSecond(ZoneOffset.UTC);
        // 3.检查时间片是否合法 以及 当前时刻 是否超出 时间片结束时刻
        if (intervalSeconds <= 0 || Math.floorMod(epoch, intervalSeconds) != 0
                || epoch + intervalSeconds > Instant.now().getEpochSecond()) {
            throw new IllegalArgumentException("时间片尚未结束或配置不匹配: " + key);
        }
    }
}
