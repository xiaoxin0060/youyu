package com.xiaoxin.youyu.constant;

import java.time.Duration;

/**
 * Redis Key常量
 *
 * @author xiaoxin
 */
public interface RedisConstant{
    // 用户登录数据
    String USER_LOGIN_DATA = "loginUser:profile";

    /**
     * 用户登录数据过期时间，和Spring session 一致
     */
    Duration USER_LOGIN_EXPIRE_TIME = Duration.ofDays(1);

    /**
     * 基础 TTL（比如 24 小时），抖动范围（5~15 分钟）
     */
    Duration BASE_TTL = Duration.ofHours(24);
    int JITTER_MIN_MINUTES = 0;
    int JITTER_MAX_MINUTES = 60;

    /**
     * 互斥锁 TTL（秒），尽量覆盖一次 DB 回源 + 回填的时间
     */
    Duration MUTEX_TTL = Duration.ofSeconds(5);

    /**
     * 空值缓存 TTL（秒）：短 TTL 防止穿透
     */
    Duration NIL_TTL = Duration.ofSeconds(60);
    /**
     * 空值缓存字段名
     */
    String NIL_FIELD = "__nil__";

    /**
     * 延迟双删的延迟（毫秒）
     */
    long DOUBLE_DELETE_DELAY_MS = 300L;

    /**
     * 用户登录缓存构建锁
     */
    String USER_LOGIN_LOCK = "youyu:login:cache:lock";
}
