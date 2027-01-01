package cn.iocoder.yudao.module.survey.dal.redis.survey;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.List;

import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.HTTP_OPTIONS;
import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.HTTP_OPTIONS_FAIL;

/**
 * 外部接口选项的 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class SurveyHttpOptionRedisDAO {

    /**
     * 选项的缓存时长
     */
    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    /**
     * 拉取失败后，不再重复请求的时长
     */
    private static final Duration FAIL_TIMEOUT = Duration.ofSeconds(10);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 获得缓存的选项
     *
     * @param cacheKey 缓存键，由接口配置计算的摘要
     * @return 选项列表，没有缓存时返回 null
     */
    public List<SurveyOption> get(String cacheKey) {
        String value = stringRedisTemplate.opsForValue().get(formatKey(HTTP_OPTIONS, cacheKey));
        return StrUtil.isEmpty(value) ? null : JsonUtils.parseArray(value, SurveyOption.class);
    }

    /**
     * 缓存选项
     *
     * @param cacheKey 缓存键
     * @param options 选项列表
     */
    public void set(String cacheKey, List<SurveyOption> options) {
        stringRedisTemplate.opsForValue().set(formatKey(HTTP_OPTIONS, cacheKey), JsonUtils.toJsonString(options), TIMEOUT);
    }

    /**
     * 判断最近是否拉取失败
     *
     * @param cacheKey 缓存键
     * @return 是否拉取失败
     */
    public boolean isFailed(String cacheKey) {
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(formatKey(HTTP_OPTIONS_FAIL, cacheKey)));
    }

    /**
     * 记录拉取失败
     *
     * @param cacheKey 缓存键
     */
    public void setFailed(String cacheKey) {
        stringRedisTemplate.opsForValue().set(formatKey(HTTP_OPTIONS_FAIL, cacheKey), "1", FAIL_TIMEOUT);
    }

    private static String formatKey(String keyFormat, String cacheKey) {
        return String.format(keyFormat, cacheKey);
    }

}
