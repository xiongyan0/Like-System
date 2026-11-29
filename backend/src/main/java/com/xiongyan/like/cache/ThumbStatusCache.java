package com.xiongyan.like.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import com.xiongyan.like.config.ThumbCacheProperties;

import java.util.Objects;

/**
 * 本地点赞状态缓存的基础组件，只管理 L1，不读取 Redis、不判断热点。
 * null 表示未命中，true 表示已点赞，false 表示已缓存的未点赞状态。
 * 单次操作支持并发使用，但与 Redis 的一致性仍需后续失效和加载保护机制。
 */
public final class ThumbStatusCache {

    private final boolean enabled;
    private final Cache<ThumbStatusKey, Boolean> localCache;

    /**
     * 对外使用的构造方法：根据配置创建本地缓存。
     * 单调时钟用于计算“经过多久”，不受手动修改系统日期的影响。
     */
    public ThumbStatusCache(ThumbCacheProperties properties) {
        // this(...) 调用下面的双参数构造方法，使用 Caffeine 提供的系统计时时钟。
        this(properties, Ticker.systemTicker());
    }

    /**
     * 包内允许测试传入可控时钟，准确验证过期边界，无需真实等待。
     */
    ThumbStatusCache(ThumbCacheProperties properties, Ticker ticker) {

        Objects.requireNonNull(properties, "缓存配置不能为空");
        // 1. 保存缓存开关
        this.enabled = properties.enabled();
        // 2. 创建“构建器”，设置缓存规则
        Caffeine<Object, Object> builder = Caffeine.newBuilder()
                .maximumSize(properties.maximumSize())
                .expireAfterWrite(properties.expireAfterWrite())
                .ticker(Objects.requireNonNull(ticker, "缓存时钟不能为空"));
        // 3. 按配置开启命中、未命中等统计
        if (properties.recordStats()) {
            builder.recordStats();
        }
        // 4. 创建缓存，保存到成员变量中
        this.localCache = builder.build();
    }

    /**
     * 返回key的结果；
     * 关闭缓存后统一返回 null，供后续业务自然回源 Redis。
     */
    public Boolean getIfPresent(ThumbStatusKey key) {
        Objects.requireNonNull(key, "缓存键不能为空");
        return enabled ? localCache.getIfPresent(key) : null;
    }

    /**
     * 写入已知 key-value，false 同样是有效缓存值；
     * 热点准入由后续调用方决定。
     */
    public void put(ThumbStatusKey key, boolean hasThumb) {
        Objects.requireNonNull(key, "缓存键不能为空");
        if (enabled) {
            localCache.put(key, hasThumb);
        }
    }

    /**
     * 删除指定key；后续写入链路和失效监听器可复用此入口。
     */
    public void invalidate(ThumbStatusKey key) {
        localCache.invalidate(Objects.requireNonNull(key, "缓存键不能为空"));
    }

    /**
     * 清空本实例缓存；后续订阅连接异常时可用来丢弃可能过时的状态。
     */
    public void invalidateAll() {
        localCache.invalidateAll();
    }

    /**
     * 返回估计条目数，可能短暂包含尚未清理的过期条目。
     */
    public long estimatedSize() {
        return localCache.estimatedSize();
    }

    /**
     * 获取统计快照；未开启统计时返回零值统计，不影响读写。
     */
    public CacheStats stats() {
        return localCache.stats();
    }
}
