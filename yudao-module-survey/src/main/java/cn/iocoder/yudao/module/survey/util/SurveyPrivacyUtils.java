package cn.iocoder.yudao.module.survey.util;

import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import lombok.experimental.UtilityClass;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * 问卷隐私工具类：匿名答卷的身份隐藏，以及凭证比较
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyPrivacyUtils {

    /**
     * 隐藏匿名答卷的身份信息
     *
     * 匿名答卷的身份字段照常落库；答卷列表、详情、导出、统计、推送等对外展示的地方，都必须先经过本方法。
     * 提交时间只保留到日期，避免按提交时刻关联到填写人
     *
     * @param answer 答卷，不会被修改
     * @return 匿名时返回隐藏身份后的新对象，实名时返回原对象
     */
    public static SurveyAnswerDO hideIdentity(SurveyAnswerDO answer) {
        if (!answer.getAnonymous()) {
            return answer;
        }
        SurveyAnswerDO result = BeanUtils.toBean(answer, SurveyAnswerDO.class)
                .setUserId(null).setDeptId(null).setRespondentId(null).setUserIp(null).setUserAgent(null)
                .setExtValue(null).setChannelCode(null).setStartTime(null)
                .setEndTime(LocalDateTimeUtils.getDayBeginTime(answer.getEndTime()));
        result.setCreator(null).setUpdater(null).setCreateTime(null).setUpdateTime(null);
        return result;
    }

    /**
     * 隐藏匿名答卷的身份信息，参见 {@link #hideIdentity(SurveyAnswerDO)}
     */
    public static List<SurveyAnswerDO> hideIdentity(List<SurveyAnswerDO> answers) {
        return CollectionUtils.convertList(answers, SurveyPrivacyUtils::hideIdentity);
    }

    /**
     * 固定时间比较，避免通过响应耗时逐位猜测凭证
     */
    public static boolean equalsConstantTime(String expected, String actual) {
        return expected != null && actual != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }

}
