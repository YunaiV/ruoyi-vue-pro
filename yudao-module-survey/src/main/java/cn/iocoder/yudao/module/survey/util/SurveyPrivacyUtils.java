package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.ReUtil;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import lombok.experimental.UtilityClass;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 问卷隐私工具类：匿名答卷的身份隐藏、公开统计的原文隐藏，以及凭证比较
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyPrivacyUtils {

    /**
     * 高频词可以公开的最少出现次数；次数过少时，词语往往就是某个人的作答原文
     */
    private static final int PUBLIC_WORD_MIN_COUNT = 3;
    /**
     * 疑似联系方式或证件号的词语：包含 @，或者包含 5 位及以上数字，数字之间允许有一个分隔符
     */
    private static final Pattern SENSITIVE_WORD_PATTERN = Pattern.compile("@|(?:\\d\\D?){5}");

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
                .setExtValue(null).setChannelCode(null).setStartTime(null).setCheckInCode(null).setCheckInTime(null)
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
     * 隐藏分题统计中的原始作答：清空最近作答内容与成员、部门名单，只保留可公开的高频词
     *
     * 姓名、电话等短文本会整体成为一个词语，因此只公开多次出现、且不像联系方式或证件号的词语；
     * 颜色选择题的色值可能全为数字，只限制出现次数
     *
     * @param stats 分题统计列表，会被修改
     */
    public static void hideTexts(List<SurveyQuestionStatRespVO> stats) {
        for (SurveyQuestionStatRespVO stat : stats) {
            stat.setTexts(null);
            SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(stat.getType());
            if (type != null && type.isOrganizationSelect()) {
                stat.setOptions(Collections.emptyList());
            }
            if (stat.getWords() != null) {
                stat.setWords(CollectionUtils.filterList(stat.getWords(),
                        word -> word.getCount() >= PUBLIC_WORD_MIN_COUNT
                                && (type == SurveyQuestionTypeEnum.COLOR
                                || !ReUtil.contains(SENSITIVE_WORD_PATTERN, word.getWord()))));
            }
        }
    }

    /**
     * 固定时间比较，避免通过响应耗时逐位猜测凭证
     */
    public static boolean equalsConstantTime(String expected, String actual) {
        return expected != null && actual != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }

}
