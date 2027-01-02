package cn.iocoder.yudao.module.survey.dal.redis.answer;

import cn.hutool.core.util.StrUtil;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.UPLOAD_SIZE;

/**
 * 单个问卷累计上传附件大小的 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class SurveyUploadSizeRedisDAO {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 获得累计上传的字节数
     *
     * @param surveyId 问卷编号
     * @return 字节数，没有上传过时返回 0
     */
    public long get(Long surveyId) {
        String value = stringRedisTemplate.opsForValue().get(formatKey(surveyId));
        return StrUtil.isNotEmpty(value) ? Long.parseLong(value) : 0L;
    }

    /**
     * 增加累计上传的字节数
     *
     * @param surveyId 问卷编号
     * @param size 本次上传的字节数
     */
    public void increment(Long surveyId, long size) {
        stringRedisTemplate.opsForValue().increment(formatKey(surveyId), size);
    }

    /**
     * 删除累计记录
     *
     * @param surveyId 问卷编号
     */
    public void delete(Long surveyId) {
        stringRedisTemplate.delete(formatKey(surveyId));
    }

    private static String formatKey(Long surveyId) {
        return String.format(UPLOAD_SIZE, surveyId);
    }

}
