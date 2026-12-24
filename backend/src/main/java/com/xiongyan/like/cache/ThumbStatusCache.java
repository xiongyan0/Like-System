package com.xiongyan.like.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import com.xiongyan.like.config.ThumbCacheProperties;

import java.util.Objects;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.function.Function;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

/**
 * 本地点赞状态缓存的组件，管理 L1 和本地访问频次，不读取 Redis。
 * null 表示未命中，true 表示已点赞，false 表示已缓存的未点赞状态。
 * 合并同键加载，并让失效操作阻止旧加载回填；跨实例通知由后续模块负责。
 */
public final class ThumbStatusCache {

    private final boolean enabled;
    // 本地缓存
    private final Cache<ThumbStatusKey, Boolean> localCache;
    private final HeavyKeeper hotKeys;

    // 保护热点统计、加载任务登记和缓存失效。
    private final Object lifecycleLock = new Object();

    // 保存正在加载的任务，完成或失效后移除。
    private final Map<ThumbStatusKey, CompletableFuture<Boolean>> loading = new HashMap<>();

    /**
     * 对外使用的构造方法：根据配置创建本地缓存。
     * 单调时钟用于计算“经过多久”，不受手动修改系统日期的影响。
     */
    public ThumbStatusCache(ThumbCacheProperties properties) {
        this(properties, Ticker.systemTicker());
    }

    /** 包内测试使用可控时钟验证 TTL。 */
    ThumbStatusCache(ThumbCacheProperties properties, Ticker ticker) {
        Objects.requireNonNull(properties, "缓存配置不能为空");
        this.hotKeys = new HeavyKeeper(properties.hotKeys());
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
     * cache尝试命中：
     * 命中 则直接返回，
     * 未命中时 获取redis（标记有效才加载） 或者 等待同键请求共享结果。
     * 标记用于标识 该key是否能有回填资格。
     */
    public boolean getOrLoad(ThumbStatusKey key, Supplier<Boolean> loader) {
        Objects.requireNonNull(key, "缓存键不能为空");
        Objects.requireNonNull(loader, "缓存加载器不能为空");

        // 1. cache关闭时直接查redis，且查询结果不能为null
        // loader.get() 是调用该方法时通过 lambda表达式传递的方法，并用 loader记录结果
        if (!enabled) {
            return Objects.requireNonNull(loader.get(), "加载结果不能为 null");
        }

        // 2.否则进入临界区（synchronized），决定由哪个 同key实例 执行任务
        // task 记录执行结果，其他实例会等待结果 并 一起返回
        // owner 记录当前请求是否负责执行这次加载
        CompletableFuture<Boolean> task;
        boolean owner;
        synchronized (lifecycleLock) {
            hotKeys.record(key);
            // 查询本地缓存，命中则直接返回
            Boolean cached = localCache.getIfPresent(key);
            if (cached != null) {
                return cached;
            }
            // task：取出参数为 key 的任务
            task = loading.get(key);
            // owner 为 负责该key的查询任务 的实例
            // 若目前没有实例执行查询任务，则当前线程负责查询 并 放入任务列表。
            // 那么后续线程的 owner 不为空，就不会进行查询操作。
            owner = task == null;
            if (owner) {
                task = new CompletableFuture<>();
                loading.put(key, task);
            }
        }
        // owner不为空，则等待其他任务返回
        if (!owner) {
            return awaitLoad(task);
        }


        // 3. 执行查询操作
        try {
            // 网络读取放在锁外，避免慢查询阻塞任务。
            boolean value = Objects.requireNonNull(loader.get(), "加载结果不能为 null");
            synchronized (lifecycleLock) {
                // 任务对象身份 作为 加载标记；检查和回填与 invalidate 使用同一把锁。
                if (loading.get(key) == task) {
                    if (hotKeys.contains(key)) localCache.put(key, value);
                    loading.remove(key);
                }
            }
            // 放入结果，其他等待线程也会停止等待
            task.complete(value);
            // 负责人线程返回结果
            return value;

            // 4. 查询失败则返回异常，并移除当前任务。其他任务停止等待，
        } catch (RuntimeException | Error e) {
            synchronized (lifecycleLock) {
                loading.remove(key, task);
            }
            task.completeExceptionally(e);
            throw e;
        }
    }

    /** 批量复用同键加载；只对本次负责的未命中键调用批量加载器。 */
    public Map<ThumbStatusKey, Boolean> getOrLoadBatch(List<ThumbStatusKey> keys,
            Function<List<ThumbStatusKey>, Map<ThumbStatusKey, Boolean>> loader) {
        if (!enabled) return loader.apply(keys);
        Map<ThumbStatusKey, Boolean> result = new LinkedHashMap<>();
        Map<ThumbStatusKey, CompletableFuture<Boolean>> owned = new LinkedHashMap<>();
        Map<ThumbStatusKey, CompletableFuture<Boolean>> waiting = new LinkedHashMap<>();
        synchronized (lifecycleLock) {
            for (ThumbStatusKey key : keys) {
                if (result.containsKey(key) || waiting.containsKey(key)) continue;
                hotKeys.record(key);
                Boolean value = localCache.getIfPresent(key);
                if (value != null) { result.put(key, value); continue; }
                CompletableFuture<Boolean> task = loading.get(key);
                if (task == null) {
                    task = new CompletableFuture<>();
                    loading.put(key, task);
                    owned.put(key, task);
                }
                waiting.put(key, task);
            }
        }
        if (!owned.isEmpty()) {
            try {
                Map<ThumbStatusKey, Boolean> values = loader.apply(List.copyOf(owned.keySet()));
                owned.keySet().forEach(key -> Objects.requireNonNull(values.get(key), "加载结果不能为 null"));
                synchronized (lifecycleLock) {
                    owned.forEach((key, task) -> {
                        if (loading.get(key) == task) {
                            if (hotKeys.contains(key)) localCache.put(key, values.get(key));
                            loading.remove(key);
                        }
                    });
                }
                owned.forEach((key, task) -> task.complete(values.get(key)));
            } catch (RuntimeException | Error e) {
                synchronized (lifecycleLock) { owned.forEach((key, task) -> loading.remove(key, task)); }
                owned.values().forEach(task -> task.completeExceptionally(e));
                throw e;
            }
        }
        waiting.forEach((key, task) -> result.put(key, awaitLoad(task)));
        return result;
    }

    /**
     * 等待 同键任务 执行完成
     * 保留原始运行时异常类型，避免对外暴露额外的包装异常。
     */
    private boolean awaitLoad(CompletableFuture<Boolean> task) {
        try {
            return task.join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            if (e.getCause() instanceof Error cause) {
                throw cause;
            }
            throw e;
        }
    }

    /**
     * 写入已知 key-value，缓存值可以为 false。
     * 热点准入由后续调用方决定。
     */
    public void put(ThumbStatusKey key, boolean hasThumb) {
        Objects.requireNonNull(key, "缓存键不能为空");
        if (enabled) {
            synchronized (lifecycleLock) {
                // 显式写入的新状态同样不能被更早的加载结果覆盖。
                loading.remove(key);
                localCache.put(key, hasThumb);
            }
        }
    }

    /**
     * 删除指定key；后续写入链路和失效监听器可复用此入口。
     */
    public void invalidate(ThumbStatusKey key) {
        Objects.requireNonNull(key, "缓存键不能为空");
        synchronized (lifecycleLock) {
            loading.remove(key);
            localCache.invalidate(key);
        }
    }

    /**
     * 清空本实例缓存；后续订阅连接异常时可用来丢弃可能过时的状态。
     */
    public void invalidateAll() {
        synchronized (lifecycleLock) {
            loading.clear();
            localCache.invalidateAll();
        }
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
