package cn.iocoder.yudao.module.survey.util;

import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyTextStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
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
        assertNull(result.getCheckInCode());
        assertNull(result.getCheckInTime());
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
    public void testHideTexts() {
        // 准备参数：选择题没有高频词；文本题包含普通词语、低频姓名、电话、邮箱与证件号
        SurveyQuestionStatRespVO choice = new SurveyQuestionStatRespVO().setQuestionKey("q_1");
        SurveyQuestionStatRespVO text = new SurveyQuestionStatRespVO().setQuestionKey("q_2").setAnswerCount(30L)
                .setTexts(Collections.singletonList(new SurveyTextStatRespVO(1L, "张三", LocalDateTime.now())))
                .setWords(Arrays.asList(new SurveyQuestionStatRespVO.WordItem("增加座位", 5L),
                        new SurveyQuestionStatRespVO.WordItem("前 3 名", 3L),
                        new SurveyQuestionStatRespVO.WordItem("13800138000", 5L),
                        new SurveyQuestionStatRespVO.WordItem("138-0013-8000", 5L),
                        new SurveyQuestionStatRespVO.WordItem("a@iocoder.cn", 5L),
                        new SurveyQuestionStatRespVO.WordItem("33010219900101001X", 5L),
                        new SurveyQuestionStatRespVO.WordItem("张三", 2L)));

        // 调用
        SurveyPrivacyUtils.hideTexts(Arrays.asList(choice, text));
        // 断言：清空作答内容，只保留多次出现的普通词语
        assertNull(choice.getWords());
        assertNull(text.getTexts());
        assertEquals(30L, text.getAnswerCount());
        assertEquals(Arrays.asList("增加座位", "前 3 名"),
                convertList(text.getWords(), SurveyQuestionStatRespVO.WordItem::getWord));
    }

    @Test
    public void testHideTexts_color() {
        // 准备参数：色值只由数字组成、色值次数过少
        SurveyQuestionStatRespVO color = new SurveyQuestionStatRespVO().setQuestionKey("q_1").setType("color")
                .setWords(Arrays.asList(new SurveyQuestionStatRespVO.WordItem("#123456", 5L),
                        new SurveyQuestionStatRespVO.WordItem("#FF0000", 2L)));

        // 调用
        SurveyPrivacyUtils.hideTexts(Collections.singletonList(color));
        // 断言：色值不视为号码，次数过少的仍不公开
        assertEquals(Collections.singletonList("#123456"),
                convertList(color.getWords(), SurveyQuestionStatRespVO.WordItem::getWord));
    }

    @Test
    public void testHideTexts_organizationSelect() {
        // 准备参数
        SurveyQuestionStatRespVO radio = new SurveyQuestionStatRespVO().setQuestionKey("q_1").setType("radio")
                .setOptions(Collections.singletonList(new SurveyQuestionStatRespVO.Option().setLabel("满意")));
        SurveyQuestionStatRespVO user = new SurveyQuestionStatRespVO().setQuestionKey("q_2").setType("user_select")
                .setAnswerCount(1L)
                .setOptions(Collections.singletonList(new SurveyQuestionStatRespVO.Option().setLabel("张三")));

        // 调用
        SurveyPrivacyUtils.hideTexts(Arrays.asList(radio, user));
        // 断言：不公开成员名单，只保留作答人数
        assertEquals(1, radio.getOptions().size());
        assertTrue(user.getOptions().isEmpty());
        assertEquals(1L, user.getAnswerCount());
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
