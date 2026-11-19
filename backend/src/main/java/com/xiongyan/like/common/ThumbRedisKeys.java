package com.xiongyan.like.common;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * 点赞 Redis 数据结构的 key/field 约定。
 * 用户状态 Hash 在当前版本仍保存 thumbId；切换为 Redis 先写时才改为点赞标记。
 */
public final class ThumbRedisKeys {

    private static final DateTimeFormatter SLICE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC);

    private ThumbRedisKeys() {
    }

    /** 用户点赞状态 Hash：field 为 blogId。 */
    public static String userThumb(long userId) {
        return "thumb:user:" + userId;
    }

    /** 待同步操作 Hash：每个时间片一个 key，包含日期，避免跨日重名。 */
    public static String pendingOperations(Instant time, long intervalSeconds) {
        if (intervalSeconds <= 0) {
            throw new IllegalArgumentException("时间片长度必须大于 0");
        }
        long sliceStart = Math.floorDiv(time.getEpochSecond(), intervalSeconds) * intervalSeconds;
        return "thumb:temp:" + SLICE_FORMAT.format(Instant.ofEpochSecond(sliceStart));
    }

    /** 待同步操作的 field：同一时间片内，一个用户和博客只有一个净变化。 */
    public static String pendingField(long userId, long blogId) {
        return userId + ":" + blogId;
    }
}
