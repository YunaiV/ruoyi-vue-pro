package cn.iocoder.yudao.module.lms.dal.redis.plan;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.module.lms.dal.redis.RedisKeyConstants.SIGN_ERROR;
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
    /**
     * 失败次数的统计窗口
     */
    private static final Duration ERROR_TIMEOUT = Duration.ofMinutes(10);
    /**
     * 统计窗口内允许的失败次数
     */
    private static final int ERROR_LIMIT = 10;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 写入签到令牌，旧令牌立即失效
     *
     * @param scheduleId 排课编号
     * @param signToken  签到令牌
     */
    public void set(Long scheduleId, SignToken signToken) {
        stringRedisTemplate.opsForValue().set(String.format(SIGN_TOKEN, scheduleId),
                JsonUtils.toJsonString(signToken), TOKEN_TIMEOUT);
    }

    /**
     * 查询签到令牌
     *
     * @param scheduleId 排课编号
     * @return 签到令牌；未生成或已过期时返回 null
     */
    public SignToken get(Long scheduleId) {
        String value = stringRedisTemplate.opsForValue().get(String.format(SIGN_TOKEN, scheduleId));
        return JsonUtils.parseObject(value, SignToken.class);
    }

    /**
     * 删除签到令牌
     *
     * @param scheduleId 排课编号
     */
    public void delete(Long scheduleId) {
        stringRedisTemplate.delete(String.format(SIGN_TOKEN, scheduleId));
    }

    /**
     * 占用一次签到尝试；先计数再校验口令，避免并发请求绕过次数限制
     *
     * @param scheduleId 排课编号
     * @param userId     用户编号
     * @return 是否允许继续校验
     */
    public boolean tryAttempt(Long scheduleId, Long userId) {
        String key = String.format(SIGN_ERROR, scheduleId, userId);
        Long count = stringRedisTemplate.opsForValue().increment(key);
        if (count == null) {
            return false;
        }
        // 首次计数，或者上次设置过期时间失败时，补上过期时间
        Long expire = stringRedisTemplate.getExpire(key);
        if (count == 1 || expire == null || expire < 0) {
            stringRedisTemplate.expire(key, ERROR_TIMEOUT);
        }
        return count <= ERROR_LIMIT;
    }

    /**
     * 清空失败次数
     *
     * @param scheduleId 排课编号
     * @param userId     用户编号
     */
    public void clearAttempt(Long scheduleId, Long userId) {
        stringRedisTemplate.delete(String.format(SIGN_ERROR, scheduleId, userId));
    }

    // TODO @AI：签到令牌，为什么不使用 redis key 的 exmpireTime 噢？
    /**
     * 签到令牌
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SignToken {

        /**
         * 6 位数字口令
         */
        private String code;
        /**
         * 过期时间
         */
        private LocalDateTime expireTime;

    }

}
