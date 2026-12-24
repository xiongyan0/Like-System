package com.xiongyan.like.common.thumb;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * 点赞 Redis 数据结构的 key/field 约定。
 * 用户状态 Hash 的 field 是 blogId，value 是已点赞标记 1。
 */
public final class ThumbRedisKeys {

    public static final String PENDING_COUNT_PREFIX = "thumb:pending-count:";
    private static final DateTimeFormatter SLICE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC);

    private ThumbRedisKeys() {
    }

    /** 用户点赞状态 Hash：field 为 blogId。 */
    public static String userThumbKey(long userId) {
        return "thumb:user:" + userId;
    }

    /** 单篇博客尚待落库的点赞增减量，field 为时间片 key。 */
    public static String pendingCountKey(long blogId) {
        return PENDING_COUNT_PREFIX + blogId;
    }

    /** 待同步操作 Hash：每个时间片一个 key，包含日期，避免跨日重名。 */
    public static String tempThumbKey(Instant time, long intervalSeconds) {
        if (intervalSeconds <= 0) {
            throw new IllegalArgumentException("时间片长度必须大于 0");
        }
        long sliceStart = Math.floorDiv(time.getEpochSecond(), intervalSeconds) * intervalSeconds;
        return "thumb:temp:" + SLICE_FORMAT.format(Instant.ofEpochSecond(sliceStart));
    }

    /** 待同步操作的 field：同一时间片内，一个用户和博客只有一个净变化。 */
    public static String tempThumbField(long userId, long blogId) {
        return userId + ":" + blogId;
    }
}
