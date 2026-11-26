package com.xiongyan.like.common.thumb;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/** 点赞时间片的公共解析与校验规则；配置和当前时间均由调用方传入。 */
public final class ThumbTimeSliceUtils {

    private static final String TEMP_PREFIX = "thumb:temp:";
    private static final DateTimeFormatter SLICE_FORMAT = DateTimeFormatter.ofPattern("uuuuMMddHHmmss")
            .withResolverStyle(ResolverStyle.STRICT);

    private ThumbTimeSliceUtils() {
    }

    /**
     * 校验 key 前缀、时间格式和起点对齐规则，返回起点的 Unix 秒数（UTC）。
     * @param key 待同步 Hash 的 key
     * @param intervalSeconds 时间片长度，单位为秒，必须大于零
     * @throws IllegalArgumentException 配置或 key 不合法时抛出
     */
    public static long parseStartEpochSecond(String key, long intervalSeconds) {
        if (intervalSeconds <= 0) {
            throw new IllegalArgumentException("时间片长度必须大于零");
        }
        if (key == null || !key.startsWith(TEMP_PREFIX)) {
            throw new IllegalArgumentException("非法临时时间片 key: " + key);
        }
        long start;
        try {
            // 严格解析真实存在的日期，统一按 UTC 转换，避免依赖服务器所在时区。
            start = LocalDateTime.parse(key.substring(TEMP_PREFIX.length()), SLICE_FORMAT)
                    .toEpochSecond(ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("时间片格式不正确: " + key, e);
        }
        // 起点对齐和是否结束是两个独立条件，例如 10 秒片的起点不能为 08:00:13。
        if (Math.floorMod(start, intervalSeconds) != 0) {
            throw new IllegalArgumentException("时间片起点与配置未对齐: " + key);
        }
        return start;
    }

    /**
     * 校验 key 并判断时间片是否已结束；恰好到结束时刻也视为已结束。
     * @param key 待同步 Hash 的 key
     * @param intervalSeconds 时间片长度，单位为秒
     * @param nowEpochSecond 调用方提供的当前 Unix 秒数，便于一轮扫描统一判断时刻
     * @return 合法且已结束返回 true；合法但未结束返回 false
     * @throws IllegalArgumentException 配置或 key 不合法时抛出，由调用方决定跳过或终止
     */
    public static boolean isClosed(String key, long intervalSeconds, long nowEpochSecond) {
        long start = parseStartEpochSecond(key, intervalSeconds);
        // 先比较起点，再比较经过的秒数，避免 start + intervalSeconds 溢出。
        return nowEpochSecond >= start && nowEpochSecond - start >= intervalSeconds;
    }
}
