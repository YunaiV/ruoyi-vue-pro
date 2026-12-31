package cn.iocoder.yudao.module.survey.dal.redis.share;

import cn.hutool.core.util.ObjUtil;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Collections;

import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.SHARE_FAIL;

/**
 * 访问密码、查询密码、数据同步 API 密钥、公开统计报表密码等凭证失败锁定，以及短信验证码发送限频的 Redis DAO
 *
 * 先登记再校验，校验通过后撤销，并发试错也不会超过上限；计数与过期时间在同一个 Lua 脚本内设置
 *
 * @author 芋道源码
 */
@Repository
public class SurveyShareFailRedisDAO {

    /**
     * 场景：公开统计报表的访问密码
     */
    public static final String SCENE_REPORT = "report";
    /**
     * 场景：数据同步 API 的密钥
     */
    public static final String SCENE_SYNC = "sync";
    /**
     * 场景：公开填报发送短信验证码；每次发送都计数，不撤销
     */
    // TODO @AI：为什么这里要计数噢？
    public static final String SCENE_SMS = "sms";

    /**
     * 登记成功
     */
    private static final Long RESULT_SUCCESS = 1L;

    /**
     * 未达到上限时，次数加 1；首次登记时设置过期时间
     *
     * KEYS[1] 计数键；ARGV：上限、过期毫秒数
     * 返回：1 成功；0 已达上限
     */
    private static final RedisScript<Long> ATTEMPT_SCRIPT = new DefaultRedisScript<>(
            "local count = tonumber(redis.call('GET', KEYS[1]) or '0') "
                    + "if count >= tonumber(ARGV[1]) then return 0 end "
                    + "if redis.call('INCR', KEYS[1]) == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[2]) end "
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
     * 校验凭证前，登记 1 次尝试
     *
     * @param scene 场景
     * @param object 对象
     * @param maxCount 失败次数上限
     * @param duration 统计时长，达到上限后在到期前不再允许校验
     * @return 是否允许校验
     */
    public boolean tryAttempt(String scene, String object, Integer maxCount, Duration duration) {
        Long result = stringRedisTemplate.execute(ATTEMPT_SCRIPT, Collections.singletonList(formatKey(scene, object)),
                String.valueOf(maxCount), String.valueOf(duration.toMillis()));
        return ObjUtil.equal(result, RESULT_SUCCESS);
    }

    /**
     * 凭证校验通过，撤销本次登记
     *
     * @param scene 场景
     * @param object 对象
     */
    public void releaseAttempt(String scene, String object) {
        stringRedisTemplate.execute(RELEASE_SCRIPT, Collections.singletonList(formatKey(scene, object)));
    }

    /**
     * 凭证校验通过，清除全部失败次数
     *
     * @param scene 场景
     * @param object 对象
     */
    public void clearAttempt(String scene, String object) {
        stringRedisTemplate.delete(formatKey(scene, object));
    }

    private static String formatKey(String scene, String object) {
        return String.format(SHARE_FAIL, scene, object);
    }

}
