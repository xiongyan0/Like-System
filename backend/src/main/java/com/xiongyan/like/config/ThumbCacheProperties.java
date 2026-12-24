package com.xiongyan.like.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * 绑定 thumb.cache 配置；缺少配置时使用默认值，非法配置在启动时直接报错。
 */
@ConfigurationProperties(prefix = "thumb.cache")
public record ThumbCacheProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("10000") long maximumSize,
        @DefaultValue("30s") Duration expireAfterWrite,
        @DefaultValue("true") boolean recordStats,
        @DefaultValue HotKeys hotKeys) {

    public ThumbCacheProperties(boolean enabled, long maximumSize, Duration expireAfterWrite, boolean recordStats) {
        this(enabled, maximumSize, expireAfterWrite, recordStats, new HotKeys(1000, 4, 2048, 1.08));
    }

    /**
     * 提前校验容量与 TTL，避免配置错误到业务请求阶段才暴露。
     */
    @ConstructorBinding
    public ThumbCacheProperties {
        if (maximumSize <= 0) {
            throw new IllegalArgumentException("本地缓存容量必须大于零");
        }
        if (expireAfterWrite == null || expireAfterWrite.isZero() || expireAfterWrite.isNegative()) {
            throw new IllegalArgumentException("本地缓存过期时间必须大于零");
        }
        // Caffeine 使用纳秒表示 TTL，提前拒绝无法转换的超大时长。
        expireAfterWrite.toNanos();
    }

    public record HotKeys(
            @DefaultValue("1000") int topK,
            @DefaultValue("4") int depth,
            @DefaultValue("2048") int width,
            @DefaultValue("1.08") double decayBase) {

        public HotKeys {
            if (topK <= 0 || depth <= 0 || width <= 0) {
                throw new IllegalArgumentException("HeavyKeeper 的 Top K、深度和宽度必须大于零");
            }
            if (!Double.isFinite(decayBase) || decayBase <= 1) {
                throw new IllegalArgumentException("HeavyKeeper 的衰减底数必须是大于 1 的有限值");
            }
        }
    }
}
