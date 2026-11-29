package com.xiongyan.like.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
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
        @DefaultValue("true") boolean recordStats) {

    /**
     * 提前校验容量与 TTL，避免配置错误到业务请求阶段才暴露。
     */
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
}
