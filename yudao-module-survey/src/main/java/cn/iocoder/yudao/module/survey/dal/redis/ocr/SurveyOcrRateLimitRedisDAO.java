package cn.iocoder.yudao.module.survey.dal.redis.ocr;

import cn.hutool.core.util.ObjUtil;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Collections;

import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.OCR_RATE_LIMIT;

/**
 * OCR 识别限频的 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class SurveyOcrRateLimitRedisDAO {

    /**
     * 统计时长
     */
    private static final Duration DURATION = Duration.ofSeconds(60);

    /**
     * 登记成功
     */
    private static final Long RESULT_SUCCESS = 1L;

    /**
     * 未达到上限时，次数加 1；首次登记时设置过期时间，两者需在同一个脚本内，避免产生不过期的计数
     *
     * KEYS[1] 计数键；ARGV：上限、过期毫秒数
     * 返回：1 成功；0 已达上限
     */
    private static final RedisScript<Long> ACQUIRE_SCRIPT = new DefaultRedisScript<>(
            "local count = tonumber(redis.call('GET', KEYS[1]) or '0') "
                    + "if count >= tonumber(ARGV[1]) then return 0 end "
                    + "if redis.call('INCR', KEYS[1]) == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[2]) end "
                    + "return 1", Long.class);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 登记 1 次识别
     *
     * @param rateLimitKey 限频对象，例如 ip:127.0.0.1、user:1、survey:1024
     * @param maxCount 每分钟的最大次数
     * @return 是否允许识别
     */
    public boolean tryAcquire(String rateLimitKey, Integer maxCount) {
        Long result = stringRedisTemplate.execute(ACQUIRE_SCRIPT, Collections.singletonList(formatKey(rateLimitKey)),
                String.valueOf(maxCount), String.valueOf(DURATION.toMillis()));
        return ObjUtil.equal(result, RESULT_SUCCESS);
    }

    private static String formatKey(String rateLimitKey) {
        return String.format(OCR_RATE_LIMIT, rateLimitKey);
    }

}
