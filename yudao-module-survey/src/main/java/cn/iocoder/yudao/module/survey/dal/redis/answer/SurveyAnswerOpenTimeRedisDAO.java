package cn.iocoder.yudao.module.survey.dal.redis.answer;

import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.ANSWER_OPEN_TIME;

/**
 * 填写人打开表单时间的 Redis DAO，用于在服务端确认作答用时，不依赖前端上报
 *
 * @author 芋道源码
 */
@Repository
public class SurveyAnswerOpenTimeRedisDAO {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 首次打开时记录时间；已存在时不覆盖、不续期，避免重复打开后重新计时
     *
     * @param surveyId 问卷编号
     * @param identity 填写人标识，参见 {@link #buildIdentity(Long, Long, SurveyRespondentDO, String, String)}
     * @param openTime 打开时间；此前暂存过的，由调用方扣除已累计的作答用时
     * @param timeout 过期时间
     */
    public void setIfAbsent(Long surveyId, String identity, LocalDateTime openTime, Duration timeout) {
        stringRedisTemplate.opsForValue().setIfAbsent(formatKey(surveyId, identity),
                String.valueOf(LocalDateTimeUtil.toEpochMilli(openTime)), timeout);
    }

    /**
     * 获得首次打开表单的时间
     *
     * @param surveyId 问卷编号
     * @param identity 填写人标识
     * @return 首次打开时间，没有记录或已过期时返回空
     */
    public LocalDateTime get(Long surveyId, String identity) {
        String value = stringRedisTemplate.opsForValue().get(formatKey(surveyId, identity));
        return StrUtil.isNotEmpty(value) ? LocalDateTimeUtil.of(Long.parseLong(value)) : null;
    }

    /**
     * 删除记录，下次打开时重新计时
     *
     * @param surveyId 问卷编号
     * @param identity 填写人标识
     */
    public void delete(Long surveyId, String identity) {
        stringRedisTemplate.delete(formatKey(surveyId, identity));
    }

    /**
     * 构建填写人标识：依次按内部员工、外部白名单、微信号、设备识别
     *
     * @param surveyId 问卷编号，参与微信 openid 的散列
     * @param userId 内部员工编号，可为空
     * @param respondent 填报对象，可为空
     * @param wechatOpenid 微信 openid，可为空
     * @param deviceId 设备标识，可为空
     * @return 填写人标识；都为空时无法识别，返回空
     */
    public static String buildIdentity(Long surveyId, Long userId, SurveyRespondentDO respondent,
                                       String wechatOpenid, String deviceId) {
        String identity = SurveyAnswerDraftRedisDAO.buildIdentity(userId, respondent);
        if (identity != null) {
            return identity;
        }
        if (StrUtil.isNotEmpty(wechatOpenid)) {
            return "w:" + DigestUtil.sha256Hex(surveyId + ":" + wechatOpenid);
        }
        return StrUtil.isNotEmpty(deviceId) ? "d:" + deviceId : null;
    }

    private static String formatKey(Long surveyId, String identity) {
        return String.format(ANSWER_OPEN_TIME, surveyId, identity);
    }

}
