package cn.iocoder.yudao.module.survey.util;

import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyPrivacyUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyPrivacyUtilsTest {

    @Test
    public void testHideIdentity_anonymous() {
        // 准备参数
        SurveyAnswerDO answer = buildAnswer(true);

        // 调用
        SurveyAnswerDO result = SurveyPrivacyUtils.hideIdentity(Collections.singletonList(answer)).get(0);
        // 断言：身份字段全部清空，提交时间只保留日期
        assertNull(result.getUserId());
        assertNull(result.getDeptId());
        assertNull(result.getRespondentId());
        assertNull(result.getUserIp());
        assertNull(result.getUserAgent());
        assertNull(result.getExtValue());
        assertNull(result.getChannelCode());
        assertNull(result.getStartTime());
        assertEquals(LocalDateTime.of(2026, 1, 10, 0, 0), result.getEndTime());
        assertNull(result.getCreator());
        assertNull(result.getUpdater());
        assertNull(result.getCreateTime());
        assertNull(result.getUpdateTime());
        // 断言：答案保留，且不修改原对象
        assertEquals(answer.getId(), result.getId());
        assertEquals(answer.getAnswers(), result.getAnswers());
        assertNotNull(answer.getUserId());
        assertNotNull(answer.getUserIp());
    }

    @Test
    public void testHideIdentity_notAnonymous() {
        // 准备参数
        SurveyAnswerDO answer = buildAnswer(false);

        // 调用，并断言：实名答卷原样返回
        assertSame(answer, SurveyPrivacyUtils.hideIdentity(answer));
    }

    @Test
    public void testEqualsConstantTime() {
        assertTrue(SurveyPrivacyUtils.equalsConstantTime("密码 1", "密码 1"));
        assertFalse(SurveyPrivacyUtils.equalsConstantTime("a", "b"));
        assertFalse(SurveyPrivacyUtils.equalsConstantTime(null, "a"));
        assertFalse(SurveyPrivacyUtils.equalsConstantTime("a", null));
        assertFalse(SurveyPrivacyUtils.equalsConstantTime(null, null));
    }

    private static SurveyAnswerDO buildAnswer(boolean anonymous) {
        return randomPojo(SurveyAnswerDO.class, o -> o.setAnonymous(anonymous).setDimensionScores(null)
                .setAnswers(Collections.singletonMap("q_1", "答案")).setEndTime(LocalDateTime.of(2026, 1, 10, 10, 30, 15)));
    }

}
