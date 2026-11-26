package com.xiongyan.like.common.thumb;

/** 点赞 Lua 脚本的返回码；与临时 Hash 中的净变化值是两种不同的数据。 */
public enum ThumbLuaResult {
    SUCCESS(1),
    ALREADY_LIKED(-1),
    NOT_LIKED(-2),
    INVALID_TEMP_STATE(-3),
    TIME_SLICE_CLOSED(-4);

    private final long code;

    ThumbLuaResult(long code) {
        this.code = code;
    }

    /** 返回 Lua 脚本使用的整数码。 */
    public long code() {
        return code;
    }

    /** 将 Redis 返回的整数转换成业务结果；未知码不能默认为成功。 */
    public static ThumbLuaResult fromCode(Long code) {
        if (code != null) {
            for (ThumbLuaResult result : values()) {
                if (result.code == code) {
                    return result;
                }
            }
        }
        throw new IllegalStateException("未知的点赞 Lua 返回码: " + code);
    }
}
