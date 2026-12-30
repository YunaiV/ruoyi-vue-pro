package cn.iocoder.yudao.module.survey.dal.redis.share;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;

import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.PREVIEW_TOKEN;

/**
 * 草稿预览令牌的 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class SurveyPreviewTokenRedisDAO {

    /**
     * 令牌的有效时长
     */
    private static final Duration TIMEOUT = Duration.ofMinutes(30);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 创建预览令牌
     *
     * @param tenantId 租户编号
     * @param surveyId 问卷编号
     * @return 令牌
     */
    public String create(Long tenantId, Long surveyId) {
        String token = IdUtil.fastSimpleUUID();
        stringRedisTemplate.opsForValue().set(formatKey(token), tenantId + ":" + surveyId, TIMEOUT);
        return token;
    }

    /**
     * 获得预览令牌对应的问卷
     *
     * @param token 令牌
     * @return 预览令牌，不存在或已过期时返回空
     */
    public SurveyPreviewToken get(String token) {
        String value = stringRedisTemplate.opsForValue().get(formatKey(token));
        if (StrUtil.isEmpty(value)) {
            return null;
        }
        String[] parts = value.split(":");
        return new SurveyPreviewToken(Long.valueOf(parts[0]), Long.valueOf(parts[1]));
    }

    private static String formatKey(String token) {
        return String.format(PREVIEW_TOKEN, token);
    }

    /**
     * 草稿预览令牌
     *
     * @author 芋道源码
     */
    @Data
    @AllArgsConstructor
    public static class SurveyPreviewToken {

        /**
         * 租户编号
         */
        private Long tenantId;
        /**
         * 问卷编号
         */
        private Long surveyId;

    }

}
