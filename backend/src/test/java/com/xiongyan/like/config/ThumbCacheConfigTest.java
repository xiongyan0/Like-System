package com.xiongyan.like.config;

import com.xiongyan.like.cache.ThumbStatusCache;
import com.xiongyan.like.cache.ThumbStatusKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class ThumbCacheConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ThumbCacheConfig.class);

    /** 不连接 Redis/MySQL，仅验证 Spring 能绑定默认配置并装配缓存组件。 */
    @Test
    void createsCacheWithDefaults() {
        runner.run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(ThumbStatusCache.class);
            ThumbCacheProperties properties = context.getBean(ThumbCacheProperties.class);
            assertThat(properties.enabled()).isTrue();
            assertThat(properties.maximumSize()).isEqualTo(10000);
            assertThat(properties.expireAfterWrite()).isEqualTo(Duration.ofSeconds(30));
            assertThat(properties.recordStats()).isTrue();
        });
    }

    /** 验证外部配置覆盖默认值，尤其是关闭开关后基础组件确实绕过缓存。 */
    @Test
    void bindsCustomSettingsAndDisablesCaching() {
        runner.withPropertyValues("thumb.cache.enabled=false", "thumb.cache.maximum-size=20",
                "thumb.cache.expire-after-write=5s", "thumb.cache.record-stats=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    ThumbCacheProperties properties = context.getBean(ThumbCacheProperties.class);
                    assertThat(properties.maximumSize()).isEqualTo(20);
                    assertThat(properties.expireAfterWrite()).isEqualTo(Duration.ofSeconds(5));
                    assertThat(properties.recordStats()).isFalse();
                    ThumbStatusCache cache = context.getBean(ThumbStatusCache.class);
                    ThumbStatusKey key = new ThumbStatusKey(1, 1);
                    cache.put(key, true);
                    assertThat(cache.getIfPresent(key)).isNull();
                });
    }

    /** 无效容量或 TTL 必须在启动阶段失败，不能静默采用错误配置。 */
    @ParameterizedTest
    @ValueSource(strings = {"thumb.cache.maximum-size=0", "thumb.cache.maximum-size=-1",
            "thumb.cache.expire-after-write=0s", "thumb.cache.expire-after-write=-1s"})
    void rejectsInvalidSettings(String setting) {
        runner.withPropertyValues(setting).run(context -> assertThat(context).hasFailed());
    }
}
