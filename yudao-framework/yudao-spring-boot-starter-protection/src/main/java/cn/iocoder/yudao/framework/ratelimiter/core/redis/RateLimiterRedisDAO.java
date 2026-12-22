package cn.iocoder.yudao.framework.ratelimiter.core.redis;

import cn.hutool.core.util.ObjUtil;
import lombok.AllArgsConstructor;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RateLimiterConfig;
import org.redisson.api.RateType;
import org.redisson.api.RedissonClient;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * 限流 Redis DAO
 *
 * @author 芋道源码
 */
@AllArgsConstructor
public class RateLimiterRedisDAO {

    /**
     * 限流操作
     *
     * KEY 格式：rate_limiter:%s // 参数由 @RateLimiter 指定的 RateLimiterKeyResolver 生成
     * VALUE 格式：Hash，由 Redisson RRateLimiter 维护限流配置
     * 过期时间：初始化或按新配置重置时设为一个限流窗口；配置相同直接复用时不续期
     */
    private static final String RATE_LIMITER = "rate_limiter:%s";

    private final RedissonClient redissonClient;

    public Boolean tryAcquire(String key, int count, int time, TimeUnit timeUnit) {
        // 1. 获得 RRateLimiter，并设置 rate 速率
        RRateLimiter rateLimiter = getRRateLimiter(key, count, time, timeUnit);
        // 2. 尝试获取 1 个
        return rateLimiter.tryAcquire();
    }

    private static String formatKey(String key) {
        return String.format(RATE_LIMITER, key);
    }

    /**
     * 获得限流器，并按本次注解配置初始化或重置速率
     *
     * 1. 读不到配置时用 trySetRate 初始化。它只在尚无配置时写入；并发时可能返回 false、保留其它请求写入的配置，
     *    这里不检查返回值、也不回读校验，随后同样把过期时间设为本次的一个窗口
     * 2. 已有配置且类型为 OVERALL、速率和窗口都相同时直接复用，不续期
     * 3. 配置不同时用 setRate 按本次配置重置，并把过期时间设为一个窗口
     * 设置过期时间是为了避免长期不用的限流器残留在 Redis 中
     */
    private RRateLimiter getRRateLimiter(String key, long count, int time, TimeUnit timeUnit) {
        String redisKey = formatKey(key);
        RRateLimiter rateLimiter = redissonClient.getRateLimiter(redisKey);
        long rateInterval = timeUnit.toSeconds(time);
        Duration duration = Duration.ofSeconds(rateInterval);
        // 1. 如果不存在，设置 rate 速率
        RateLimiterConfig config = rateLimiter.getConfig();
        if (config == null) {
            rateLimiter.trySetRate(RateType.OVERALL, count, duration);
            // 原因参见 https://t.zsxq.com/lcR0W
            rateLimiter.expire(duration);
            return rateLimiter;
        }
        // 2. 如果存在，并且配置相同，则直接返回
        if (config.getRateType() == RateType.OVERALL
                && ObjUtil.equals(config.getRate(), count)
                && ObjUtil.equals(config.getRateInterval(), TimeUnit.SECONDS.toMillis(rateInterval))) {
            return rateLimiter;
        }
        // 3. 如果存在，并且配置不同，则进行新建
        rateLimiter.setRate(RateType.OVERALL, count, duration);
        // 原因参见 https://t.zsxq.com/lcR0W
        rateLimiter.expire(duration);
        return rateLimiter;
    }

}
