package com.xiongyan.like.common.auth;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 管理登录 Token 与用户 ID 的对应关系。
 *
 * <p>当前项目处于基础功能阶段，Token 暂存于应用内存中。生产环境通常会将
 * Token 保存到 Redis，并设置过期时间，以支持多实例部署和登录状态持久化。</p>
 */
@Component
public class AuthTokenManager {

    private final Map<String, Long> tokenUserMap = new ConcurrentHashMap<>();
    private final Map<Long, String> userTokenMap = new ConcurrentHashMap<>();

    /**
     * 根据用户 ID 获取已经存在的 Token。
     */
    public String getToken(Long userId) {
        return userTokenMap.get(userId);
    }

    /**
     * 为用户生成一个随机 Token，并保存 Token 与用户 ID 的关系。
     */
    public String createToken(Long userId) {
        String token = UUID.randomUUID().toString().replace("-", "");
        tokenUserMap.put(token, userId);
        userTokenMap.put(userId, token);
        return token;
    }

    /**
     * 根据 Token 获取用户 ID；Token 不存在时返回 null。
     */
    public Long getUserId(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        return tokenUserMap.get(token);
    }
}
