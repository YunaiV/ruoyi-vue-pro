package cn.iocoder.yudao.module.survey.dal.redis.answer;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.List;

import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.DRAW_POOL;

/**
 * 卷内随机抽题结果的 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class SurveyDrawPoolRedisDAO {

    /**
     * 抽题结果的保留时长
     */
    private static final Duration TIMEOUT = Duration.ofHours(24);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 保存抽题结果，覆盖原结果并重新计算过期时间
     *
     * @param surveyId 问卷编号
     * @param identity 填写人标识，参见 {@link SurveyAnswerOpenTimeRedisDAO#buildIdentity}
     * @param data 抽题结果
     */
    public void save(Long surveyId, String identity, DrawData data) {
        stringRedisTemplate.opsForValue().set(formatKey(surveyId, identity), JsonUtils.toJsonString(data), TIMEOUT);
    }

    /**
     * 没有抽题结果时才保存，避免同时打开多个页面时互相覆盖
     *
     * @param surveyId 问卷编号
     * @param identity 填写人标识
     * @param data 抽题结果
     * @return 是否保存成功
     */
    public boolean saveIfAbsent(Long surveyId, String identity, DrawData data) {
        return Boolean.TRUE.equals(stringRedisTemplate.opsForValue().setIfAbsent(formatKey(surveyId, identity),
                JsonUtils.toJsonString(data), TIMEOUT));
    }

    /**
     * 获得抽题结果
     *
     * @param surveyId 问卷编号
     * @param identity 填写人标识
     * @return 抽题结果，不存在或已过期时返回空
     */
    public DrawData get(Long surveyId, String identity) {
        return JsonUtils.parseObject(stringRedisTemplate.opsForValue().get(formatKey(surveyId, identity)), DrawData.class);
    }

    /**
     * 删除抽题结果，下次打开时重新抽题
     *
     * @param surveyId 问卷编号
     * @param identity 填写人标识
     */
    public void delete(Long surveyId, String identity) {
        stringRedisTemplate.delete(formatKey(surveyId, identity));
    }

    private static String formatKey(Long surveyId, String identity) {
        return String.format(DRAW_POOL, surveyId, identity);
    }

    /**
     * 抽题结果
     */
    @Data
    public static class DrawData {

        /**
         * 抽题时的版本号
         */
        private Integer version;
        /**
         * 抽中的题目 Key，按题序
         */
        private List<String> drawnQuestionKeys;

    }

}
