package cn.iocoder.yudao.module.survey.util;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.map;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link SurveyAnswerUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyAnswerUtilsTest {

    @Test
    public void testFormat_score() {
        for (String type : Arrays.asList("rate", "nps")) {
            // 准备参数
            SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType(type);

            // 调用，并断言：有补充说明时一并展示
            assertEquals("1 分（座位偏少）", SurveyAnswerUtils.format(question,
                    map("value", new BigDecimal("1"), "reason", "座位偏少")));
            // 调用，并断言：没有补充说明时只有分值
            assertEquals("4", SurveyAnswerUtils.format(question, new BigDecimal("4")));
            assertEquals("4", SurveyAnswerUtils.format(question, map("value", 4)));
            assertEquals("", SurveyAnswerUtils.format(question, null));
        }
    }

    @Test
    public void testFormat_subformScore() {
        // 准备参数
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType("subform").setChildren(
                Collections.singletonList(new SurveyQuestion().setKey("s1").setType("rate").setTitle("评分")));

        // 调用，并断言
        assertEquals("1 分（座位偏少）", SurveyAnswerUtils.formatColumn(question,
                Collections.singletonList(map("s1", map("value", 1, "reason", "座位偏少"))), "s1"));
    }

}
