package cn.iocoder.yudao.module.survey.dal.redis.share;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;

import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.PREVIEW_CODE;

/**
 * 草稿预览码的 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class SurveyPreviewCodeRedisDAO {

    /**
     * 预览码的有效时长
     */
    private static final Duration TIMEOUT = Duration.ofMinutes(30);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 创建预览码
     *
     * @param tenantId 租户编号
     * @param surveyId 问卷编号
     * @return 预览码
     */
    public String create(Long tenantId, Long surveyId) {
        String code = IdUtil.fastSimpleUUID();
        stringRedisTemplate.opsForValue().set(formatKey(code), tenantId + ":" + surveyId, TIMEOUT);
        return code;
    }

    /**
     * 获得预览码对应的问卷
     *
     * @param code 预览码
     * @return 预览码，不存在或已过期时返回空
     */
    public SurveyPreviewCode get(String code) {
        String value = stringRedisTemplate.opsForValue().get(formatKey(code));
        if (StrUtil.isEmpty(value)) {
            return null;
        }
        String[] parts = value.split(":");
        return new SurveyPreviewCode(Long.valueOf(parts[0]), Long.valueOf(parts[1]));
    }

    private static String formatKey(String code) {
        return String.format(PREVIEW_CODE, code);
    }

    /**
     * 草稿预览码
     *
     * @author 芋道源码
     */
    @Data
    @AllArgsConstructor
    public static class SurveyPreviewCode {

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
