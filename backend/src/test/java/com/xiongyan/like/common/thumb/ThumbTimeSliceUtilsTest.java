package com.xiongyan.like.common.thumb;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThumbTimeSliceUtilsTest {

    private static final String KEY = "thumb:temp:20261126080010";
    private static final long START = Instant.parse("2026-11-26T08:00:10Z").getEpochSecond();

    /** 固定传入时刻，验证结束前一秒、恰好结束和结束后的行为，无需等待真实时间。 */
    @Test
    void closesExactlyAtEndOfSlice() {
        assertEquals(START, ThumbTimeSliceUtils.parseStartEpochSecond(KEY, 10));
        assertFalse(ThumbTimeSliceUtils.isClosed(KEY, 10, START - 1));
        assertFalse(ThumbTimeSliceUtils.isClosed(KEY, 10, START + 9));
        assertTrue(ThumbTimeSliceUtils.isClosed(KEY, 10, START + 10));
        assertTrue(ThumbTimeSliceUtils.isClosed(KEY, 10, START + 11));
    }

    /** 非法日期、错误前缀和未对齐的起点均属于非法输入，不能被当成可落库片。 */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "thumb:user:12",
            "thumb:temp:bad-time",
            "thumb:temp:20260230080010",
            "thumb:temp:20261126080013"
    })
    void rejectsInvalidKeys(String key) {
        assertThrows(IllegalArgumentException.class,
                () -> ThumbTimeSliceUtils.isClosed(key, 10, START + 100));
    }

    /** 同一个 key 能否对齐取决于调用方传入的时间片配置。 */
    @Test
    void usesSuppliedInterval() {
        assertTrue(ThumbTimeSliceUtils.isClosed(KEY, 10, START + 20));
        assertThrows(IllegalArgumentException.class,
                () -> ThumbTimeSliceUtils.isClosed(KEY, 20, START + 20));
    }

    /** 配置必须为正数，避免除零或产生无效时间片。 */
    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void rejectsNonPositiveIntervals(long intervalSeconds) {
        assertThrows(IllegalArgumentException.class,
                () -> ThumbTimeSliceUtils.isClosed(KEY, intervalSeconds, START + 100));
    }
}
