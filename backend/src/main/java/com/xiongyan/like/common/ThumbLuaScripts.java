package com.xiongyan.like.common;

import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

/** 集中管理点赞业务的 Lua 脚本；当前只定义脚本，尚未接入点赞接口。 */
public final class ThumbLuaScripts {

    private ThumbLuaScripts() {
    }

    /**
     * 点赞脚本：原子完成重复点赞校验、记录待同步变化、标记当前用户已点赞。
     * KEYS[1]：用户点赞状态 Hash，例如 thumb:user:12。
     * KEYS[2]：当前时间片的待同步 Hash，例如 thumb:temp:20261119022030。
     * ARGV[1]：博客 ID，作为用户状态 Hash 的 field。
     * ARGV[2]：userId:blogId，作为待同步 Hash 的 field。
     * 返回：1 成功；-1 已点赞；-3 临时记录的旧值不符合预期。
     */
    public static final RedisScript<Long> LIKE = new DefaultRedisScript<>("""
            -- 1. 已点赞直接拒绝，避免同一用户重复点赞。
            if redis.call('HEXISTS', KEYS[1], ARGV[1]) == 1 then
                return -1
            end
            -- 2. 读取这个时间片内的净变化；没有记录时视为 0。
            local previous = tonumber(redis.call('HGET', KEYS[2], ARGV[2]) or '0')
            -- 未点赞状态下只允许 0（首次点赞）或 -1（本时间片曾取消）。
            if previous ~= 0 and previous ~= -1 then
                return -3
            end
            -- 3. 净变化加 1：0→1，或 -1→0（取消后又点赞，相互抵消）。
            redis.call('HSET', KEYS[2], ARGV[2], previous + 1)
            -- 4. 记录当前点赞状态；两次写入在同一个脚本中执行。
            redis.call('HSET', KEYS[1], ARGV[1], '1')
            return 1
            """, Long.class);

    /**
     * 取消点赞脚本：原子完成已点赞校验、记录待同步变化、移除当前点赞状态。
     * KEYS[1]：用户点赞状态 Hash，例如 thumb:user:12。
     * KEYS[2]：当前时间片的待同步 Hash，例如 thumb:temp:20261119022030。
     * ARGV[1]：博客 ID，作为用户状态 Hash 的 field。
     * ARGV[2]：userId:blogId，作为待同步 Hash 的 field。
     * 返回：1 成功；-2 未点赞；-3 临时记录的旧值不符合预期。
     */
    public static final RedisScript<Long> UNLIKE = new DefaultRedisScript<>("""
            -- 1. 未点赞直接拒绝，避免重复取消。
            if redis.call('HEXISTS', KEYS[1], ARGV[1]) == 0 then
                return -2
            end
            -- 2. 读取这个时间片内的净变化；没有记录时视为 0。
            local previous = tonumber(redis.call('HGET', KEYS[2], ARGV[2]) or '0')
            -- 已点赞状态下只允许 0（首次取消）或 1（本时间片曾点赞）。
            if previous ~= 0 and previous ~= 1 then
                return -3
            end
            -- 3. 净变化减 1：0→-1，或 1→0（点赞后又取消，相互抵消）。
            redis.call('HSET', KEYS[2], ARGV[2], previous - 1)
            -- 4. 删除当前点赞状态；两次修改在同一个脚本中执行。
            redis.call('HDEL', KEYS[1], ARGV[1])
            return 1
            """, Long.class);
}
