package cn.iocoder.yudao.module.survey.dal.redis.answer;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.crypto.digest.DigestUtil;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.function.Supplier;

import static cn.hutool.core.date.DatePattern.PURE_DATETIME_FORMATTER;
import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.DEVICE_LIMIT;
import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.IP_LIMIT;
import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.WECHAT_LIMIT;

/**
 * 单 IP、单设备、单微信号提交次数的 Redis DAO
 *
 * 计数与过期时间在同一个 Lua 脚本内设置，避免进程在两步之间中断后留下不过期的计数键
 *
 * @author 芋道源码
 */
@Repository
public class SurveyIpLimitRedisDAO {

    /**
     * 占用成功
     */
    private static final Long RESULT_SUCCESS = 1L;
    /**
     * 计数键不存在，需要先从数据库查询已提交的次数
     */
    private static final Long RESULT_ABSENT = -1L;

    /**
     * 未达到上限时，次数加 1
     *
     * KEYS[1] 计数键；ARGV：上限、过期毫秒数、初始次数（-1 表示未知）
     * 返回：1 成功；0 已达上限；-1 计数键不存在，且初始次数未知
     */
    private static final RedisScript<Long> ACQUIRE_SCRIPT = new DefaultRedisScript<>(
            "local count = redis.call('GET', KEYS[1]) "
                    + "if not count then "
                    + "  if tonumber(ARGV[3]) < 0 then return -1 end "
                    + "  count = ARGV[3] "
                    + "  redis.call('SET', KEYS[1], count, 'PX', ARGV[2]) "
                    + "end "
                    + "if tonumber(count) >= tonumber(ARGV[1]) then return 0 end "
                    + "redis.call('INCR', KEYS[1]) "
                    + "return 1", Long.class);
    /**
     * 计数键存在且大于 0 时，次数减 1；已过期时不处理，避免产生没有过期时间的负数键
     */
    private static final RedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "local count = redis.call('GET', KEYS[1]) "
                    + "if count and tonumber(count) > 0 then return redis.call('DECR', KEYS[1]) end "
                    + "return 0", Long.class);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 占用 1 次提交次数
     *
     * @param key 计数键，参见 {@link #formatKey(Long, Integer, LocalDateTime, String)}、
     *            {@link #formatDeviceKey(Long, Integer, LocalDateTime, String)}、
     *            {@link #formatWechatKey(Long, Integer, LocalDateTime, String)}
     * @param limit 上限
     * @param timeout 过期时间
     * @param usedCountSupplier 计数键不存在时，获得已提交的次数
     * @return 是否成功
     */
    public boolean tryAcquire(String key, Integer limit, Duration timeout, Supplier<Long> usedCountSupplier) {
        Long result = acquire(key, limit, timeout, RESULT_ABSENT);
        if (ObjUtil.equal(result, RESULT_ABSENT)) {
            result = acquire(key, limit, timeout, usedCountSupplier.get());
        }
        return ObjUtil.equal(result, RESULT_SUCCESS);
    }

    /**
     * 退回 1 次提交次数，用于占用后提交失败
     *
     * @param key 计数键
     */
    public void release(String key) {
        stringRedisTemplate.execute(RELEASE_SCRIPT, Collections.singletonList(key));
    }

    /**
     * 获得已占用的提交次数，不存在时为 0；只用于提前提示，不能代替占用
     */
    public Long getCount(String key) {
        String count = stringRedisTemplate.opsForValue().get(key);
        return count != null ? Long.parseLong(count) : 0L;
    }

    public static String formatKey(Long surveyId, Integer period, LocalDateTime beginTime, String ip) {
        return String.format(IP_LIMIT, surveyId, period, formatBeginTime(beginTime), ip);
    }

    public static String formatDeviceKey(Long surveyId, Integer period, LocalDateTime beginTime, String deviceId) {
        return String.format(DEVICE_LIMIT, surveyId, period, formatBeginTime(beginTime), deviceId);
    }

    /**
     * 格式化微信号的计数键；只保存散列，避免匿名问卷通过计数键得知谁填过，同一微信号在不同问卷的散列也不同
     */
    public static String formatWechatKey(Long surveyId, Integer period, LocalDateTime beginTime, String openid) {
        return String.format(WECHAT_LIMIT, surveyId, period, formatBeginTime(beginTime),
                DigestUtil.sha256Hex(surveyId + ":" + openid));
    }

    /**
     * 格式化周期开始时间；不限周期时为空串
     */
    private static String formatBeginTime(LocalDateTime beginTime) {
        return beginTime != null ? beginTime.format(PURE_DATETIME_FORMATTER) : "";
    }

    private Long acquire(String key, Integer limit, Duration timeout, Long initialCount) {
        return stringRedisTemplate.execute(ACQUIRE_SCRIPT, Collections.singletonList(key),
                String.valueOf(limit), String.valueOf(timeout.toMillis()), String.valueOf(initialCount));
    }

}
