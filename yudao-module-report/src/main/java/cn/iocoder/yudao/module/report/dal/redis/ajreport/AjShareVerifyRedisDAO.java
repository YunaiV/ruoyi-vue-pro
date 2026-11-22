package cn.iocoder.yudao.module.report.dal.redis.ajreport;

import cn.hutool.core.util.NumberUtil;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;

import static cn.iocoder.yudao.module.report.dal.redis.RedisKeyConstants.AJ_SHARE_VERIFY_FAIL;

/**
 * 分享码输错次数的 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class AjShareVerifyRedisDAO {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * @return 当前累计输错次数，没有记录为 0
     */
    public long getFailureCount(String shareCode) {
        String value = stringRedisTemplate.opsForValue().get(formatKey(shareCode));
        return NumberUtil.isLong(value) ? Long.parseLong(value) : 0L;
    }

    // TODO @AI：lua 脚本，进一步批量操作？
    /**
     * 输错次数加一
     *
     * 第一次输错时开始计时（窗口为锁定时长）；累计达到上限后刷新过期时间，锁定从这一刻起持续 lockSeconds
     *
     * @param shareCode   分享编码
     * @param maxFailures 最多允许输错的次数
     * @param lockSeconds 锁定时长，单位：秒
     * @return 加一后的累计次数
     */
    public long increaseFailure(String shareCode, int maxFailures, int lockSeconds) {
        String key = formatKey(shareCode);
        Long count = stringRedisTemplate.opsForValue().increment(key);
        long result = count == null ? 1L : count;
        if (result == 1L || result >= maxFailures) {
            stringRedisTemplate.expire(key, Duration.ofSeconds(lockSeconds));
        }
        return result;
    }

    /**
     * 口令正确后清零
     */
    public void clearFailure(String shareCode) {
        stringRedisTemplate.delete(formatKey(shareCode));
    }

    private static String formatKey(String shareCode) {
        return String.format(AJ_SHARE_VERIFY_FAIL, shareCode);
    }

}
