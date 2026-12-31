package cn.iocoder.yudao.module.survey.util;

import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import org.junit.jupiter.api.Test;

import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.map;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyShareQueryUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyShareQueryUtilsTest {

    @Test
    public void testIsWritable() {
        // 调用，并断言：普通题目可以修改
        assertTrue(SurveyShareQueryUtils.isWritable(buildQuestion(SurveyQuestionTypeEnum.INPUT_TEXT)));
        assertTrue(SurveyShareQueryUtils.isWritable(buildQuestion(SurveyQuestionTypeEnum.INPUT_MOBILE)));

        // 调用，并断言：成员、部门与随机编号只读
        assertFalse(SurveyShareQueryUtils.isWritable(buildQuestion(SurveyQuestionTypeEnum.USER_SELECT)));
        assertFalse(SurveyShareQueryUtils.isWritable(buildQuestion(SurveyQuestionTypeEnum.DEPT_SELECT)));
        assertFalse(SurveyShareQueryUtils.isWritable(buildQuestion(SurveyQuestionTypeEnum.RANDOM_NUMBER)));

        // 调用，并断言：需要短信验证码的手机号，不能绕过校验直接修改
        assertFalse(SurveyShareQueryUtils.isWritable(
                buildQuestion(SurveyQuestionTypeEnum.INPUT_MOBILE).setProps(map("verifySms", true))));
    }

    private static SurveyQuestion buildQuestion(SurveyQuestionTypeEnum type) {
        return new SurveyQuestion().setKey("q_1").setType(type.getType());
    }

}
