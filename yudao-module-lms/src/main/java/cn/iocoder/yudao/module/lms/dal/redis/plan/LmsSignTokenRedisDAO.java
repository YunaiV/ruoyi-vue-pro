package cn.iocoder.yudao.module.lms.dal.redis.plan;

import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;

import static cn.iocoder.yudao.module.lms.dal.redis.RedisKeyConstants.SIGN_TOKEN;

/**
 * LMS 签到令牌的 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class LmsSignTokenRedisDAO {

    /**
     * 令牌有效期
     */
    public static final Duration TOKEN_TIMEOUT = Duration.ofMinutes(5);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 写入签到令牌，旧令牌立即失效
     *
     * @param scheduleId 排课编号
     * @param code       6 位数字口令
     */
    public void set(Long scheduleId, String code) {
        stringRedisTemplate.opsForValue().set(String.format(SIGN_TOKEN, scheduleId), code, TOKEN_TIMEOUT);
    }

    /**
     * 查询签到令牌
     *
     * @param scheduleId 排课编号
     * @return 6 位数字口令；未生成或已过期时返回 null
     */
    public String get(Long scheduleId) {
        return stringRedisTemplate.opsForValue().get(String.format(SIGN_TOKEN, scheduleId));
    }

    /**
     * 删除签到令牌
     *
     * @param scheduleId 排课编号
     */
    public void delete(Long scheduleId) {
        stringRedisTemplate.delete(String.format(SIGN_TOKEN, scheduleId));
    }

}
