package com.xiongyan.like.config;

import com.xiongyan.like.cache.ThumbStatusCache;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 集中装配本地缓存；暂不启用 Spring Cache 注解，后续显式组合 Redis 查询逻辑。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ThumbCacheProperties.class)
public class ThumbCacheConfig {

    /**
     * 开关关闭时仍保留组件，由组件统一执行“读取未命中、写入跳过”的行为。
     */
    @Bean
    public ThumbStatusCache thumbStatusCache(ThumbCacheProperties properties) {
        return new ThumbStatusCache(properties);
    }
}
