package com.xiongyan.like.common.thumb;

import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

/** 集中管理点赞业务的 Lua 脚本。 */
public final class ThumbLuaScripts {

    private ThumbLuaScripts() {
    }

    /**
     * 点赞脚本：原子完成重复点赞校验、记录待同步变化、标记当前用户已点赞。
     * KEYS[1]：用户点赞状态 Hash，例如 thumb:user:12。
     * KEYS[2]：当前时间片的待同步 Hash，例如 thumb:temp:20261119022030。
     * KEYS[3]：博客按时间片保存的未落库计数。
     * ARGV[1]：博客 ID，作为用户状态 Hash 的 field。
     * ARGV[2]：userId:blogId，作为待同步 Hash 的 field。
     * ARGV[3]：时间片结束时的 Unix 秒数。
     * 返回：1 成功；-1 已点赞；-3 临时记录的旧值不符合预期；-4 时间片已关闭。
     */
    public static final RedisScript<Long> LIKE = new DefaultRedisScript<>("""
            -- 写入前使用 Redis 的时间检查，防止迟到请求重新写入已同步的时间片。
            if tonumber(redis.call('TIME')[1]) >= tonumber(ARGV[3]) then
                return -4
            end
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
            redis.call('HINCRBY', KEYS[3], KEYS[2], 1)
            redis.call('HSET', KEYS[2], ARGV[2], previous + 1)
            -- 4. 记录当前点赞状态。
            redis.call('HSET', KEYS[1], ARGV[1], '1')
            return 1
            """, Long.class);

    /**
     * 取消点赞脚本：原子完成已点赞校验、记录待同步变化、移除当前点赞状态。
     * KEYS[1]：用户点赞状态 Hash，例如 thumb:user:12。
     * KEYS[2]：当前时间片的待同步 Hash，例如 thumb:temp:20261119022030。
     * KEYS[3]：博客按时间片保存的未落库计数。
     * ARGV[1]：博客 ID，作为用户状态 Hash 的 field。
     * ARGV[2]：userId:blogId，作为待同步 Hash 的 field。
     * ARGV[3]：时间片结束时的 Unix 秒数。
     * 返回：1 成功；-2 未点赞；-3 临时记录的旧值不符合预期；-4 时间片已关闭。
     */
    public static final RedisScript<Long> UNLIKE = new DefaultRedisScript<>("""
            -- 当前时间片关闭后不写入，交由调用方换到新时间片重试。
            if tonumber(redis.call('TIME')[1]) >= tonumber(ARGV[3]) then
                return -4
            end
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
            redis.call('HINCRBY', KEYS[3], KEYS[2], -1)
            redis.call('HSET', KEYS[2], ARGV[2], previous - 1)
            -- 4. 删除当前点赞状态。
            redis.call('HDEL', KEYS[1], ARGV[1])
            return 1
            """, Long.class);

    /** 用旧时间片中的用户净变化重建博客计数索引，同一时间片可以重复执行。 */
    public static final RedisScript<Long> INDEX_PENDING_COUNTS = new DefaultRedisScript<>("""
            local entries = redis.call('HGETALL', KEYS[1])
            local counts = {}
            for i = 1, #entries, 2 do
                local blogId = string.match(entries[i], '^%d+:(%d+)$')
                local delta = tonumber(entries[i + 1])
                if blogId and (delta == -1 or delta == 0 or delta == 1) then
                    counts[blogId] = (counts[blogId] or 0) + delta
                end
            end
            for blogId, delta in pairs(counts) do
                local key = ARGV[1] .. blogId
                if delta == 0 then
                    redis.call('HDEL', key, KEYS[1])
                else
                    redis.call('HSET', key, KEYS[1], delta)
                end
            end
            return 1
            """, Long.class);

    /** 与时间片索引重建互斥地删除已落库的数据，允许安全重试。 */
    public static final RedisScript<Long> CLEAR_SYNCED_SLICE = new DefaultRedisScript<>("""
            for i = 2, #KEYS do
                redis.call('HDEL', KEYS[i], KEYS[1])
            end
            return redis.call('DEL', KEYS[1])
            """, Long.class);
}
