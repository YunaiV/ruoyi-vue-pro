package cn.iocoder.yudao.module.exam.dal.redis.exam;

import cn.hutool.core.convert.Convert;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;

import static cn.iocoder.yudao.module.exam.dal.redis.RedisKeyConstants.PASSWORD_ERROR;

/**
 * 考场口令的限流 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class ExamPasswordRateLimitRedisDAO {

    /**
     * 最多错误次数
     */
    public static final int MAX_ERROR_COUNT = 5;
    private static final Duration LOCK_DURATION = Duration.ofMinutes(5);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 判断是否已锁定
     *
     * @param examinationId 考试编号
     * @param userId 用户编号
     * @return 是否锁定
     */
    public boolean isLocked(Long examinationId, Long userId) {
        String count = stringRedisTemplate.opsForValue().get(formatKey(examinationId, userId));
        return Convert.toInt(count, 0) >= MAX_ERROR_COUNT;
    }

    /**
     * 增加错误次数
     *
     * @param examinationId 考试编号
     * @param userId 用户编号
     * @return 剩余的可尝试次数
     */
    public int incrementError(Long examinationId, Long userId) {
        String key = formatKey(examinationId, userId);
        Long count = stringRedisTemplate.opsForValue().increment(key);
        stringRedisTemplate.expire(key, LOCK_DURATION);
        return Math.max(MAX_ERROR_COUNT - Convert.toInt(count, 1), 0);
    }

    /**
     * 口令正确后，清空错误次数
     *
     * @param examinationId 考试编号
     * @param userId 用户编号
     */
    public void delete(Long examinationId, Long userId) {
        stringRedisTemplate.delete(formatKey(examinationId, userId));
    }

    private static String formatKey(Long examinationId, Long userId) {
        return String.format(PASSWORD_ERROR, examinationId, userId);
    }

}
