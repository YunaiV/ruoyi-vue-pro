package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveySchemaChecker;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyEvaluateResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.buildSchema;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link SurveySchemaUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveySchemaUtilsTest {

    @Test
    public void testParse_shuffle() {
        // 准备参数
        SurveySchema schema = buildShuffleSchema();

        // 调用
        SurveySchema result = SurveySchemaUtils.parse(SurveySchemaUtils.toJson(schema));
        // 断言
        assertEquals(schema, result);
        assertTrue(result.getStyle().getShuffleQuestions());
        assertEquals(true, result.getQuestions().get(0).getProps().get("shuffleOptions"));
        // 断言：答题端获取的内容同样保留
        assertEquals(schema, SurveySchemaUtils.stripForPublic(schema));
    }

    @Test
    public void testParse_shuffleDefault() {
        // 调用，并断言：默认外观关闭，历史内容没有该字段时保持为空
        assertFalse(SurveySchemaUtils.parse(null).getStyle().getShuffleQuestions());
        assertNull(SurveySchemaUtils.parse("{\"style\":{\"theme\":\"blue\"}}").getStyle().getShuffleQuestions());
    }

    @Test
    public void testShuffle_engine() {
        // 准备参数
        SurveySchema schema = buildSchema();
        SurveySchema shuffleSchema = buildShuffleSchema();
        Map<String, Object> answers = new HashMap<>();
        answers.put("q_1", Collections.singletonMap("keys", Collections.singletonList("o_yes")));
        answers.put("q_2", "时间合适");

        // 调用，并断言：随机排序不影响体检、逻辑求值、答案清洗与校验
        assertEquals(SurveySchemaChecker.check(schema), SurveySchemaChecker.check(shuffleSchema));
        SurveyEvaluateResult result = SurveyLogicEngine.evaluate(schema, answers);
        SurveyEvaluateResult shuffleResult = SurveyLogicEngine.evaluate(shuffleSchema, answers);
        assertEquals(result, shuffleResult);
        assertEquals(answers, SurveyAnswerEngine.clean(shuffleSchema, shuffleResult, answers));
        assertTrue(SurveyAnswerEngine.validate(shuffleSchema, shuffleResult, answers).isEmpty());
    }

    private static SurveySchema buildShuffleSchema() {
        SurveySchema schema = buildSchema();
        schema.getStyle().setShuffleQuestions(true);
        schema.getQuestions().get(0).setProps(Collections.singletonMap("shuffleOptions", true));
        return schema;
    }

}
