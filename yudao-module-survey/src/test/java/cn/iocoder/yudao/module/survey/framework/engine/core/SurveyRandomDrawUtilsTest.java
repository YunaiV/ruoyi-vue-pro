package cn.iocoder.yudao.module.survey.framework.engine.core;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyI18nConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyRandomDrawUtils;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.survey.framework.engine.core.SurveyEngineTestUtils.newMap;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyRandomDrawUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyRandomDrawUtilsTest {

    @Test
    public void testDraw() {
        // 准备参数
        SurveySchema schema = buildSchema();
        List<String> order = Arrays.asList("q_1", "q_2", "q_3", "q_4");

        // 调用，并断言：多次抽取都包含固定题与 2 道随机题，且保持题序
        Set<List<String>> results = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            List<String> keys = SurveyRandomDrawUtils.draw(schema);
            assertEquals(3, keys.size());
            assertTrue(keys.contains("q_2"));
            assertTrue(SurveyRandomDrawUtils.isValid(schema, keys));
            for (int j = 1; j < keys.size(); j++) {
                assertTrue(order.indexOf(keys.get(j - 1)) < order.indexOf(keys.get(j)), keys.toString());
            }
            results.add(keys);
        }
        // 断言：3 种组合都会出现
        assertEquals(3, results.size());
    }

    @Test
    public void testIsValid() {
        SurveySchema schema = buildSchema();

        // 调用，并断言：顺序不影响
        assertTrue(SurveyRandomDrawUtils.isValid(schema, Arrays.asList("q_4", "q_2", "q_1")));

        // 调用，并断言：为空、缺少固定题、数量不符、重复、题目不存在或不可作答
        assertFalse(SurveyRandomDrawUtils.isValid(schema, null));
        assertFalse(SurveyRandomDrawUtils.isValid(schema, Arrays.asList("q_1", "q_3", "q_4")));
        assertFalse(SurveyRandomDrawUtils.isValid(schema, Arrays.asList("q_1", "q_2")));
        assertFalse(SurveyRandomDrawUtils.isValid(schema, Arrays.asList("q_1", "q_2", "q_3", "q_4")));
        assertFalse(SurveyRandomDrawUtils.isValid(schema, Arrays.asList("q_1", "q_2", "q_3", "q_3")));
        assertFalse(SurveyRandomDrawUtils.isValid(schema, Arrays.asList("q_1", "q_2", "q_3", "q_none")));
        assertFalse(SurveyRandomDrawUtils.isValid(schema, Arrays.asList("q_1", "q_2", "q_3", "p_1")));
    }

    @Test
    public void testBuildDrawnSchema_i18n() {
        // 准备参数
        SurveyI18nConfig i18n = new SurveyI18nConfig().setDefaultLocale("zh-CN").setLocales(Arrays.asList("zh-CN", "en-US"));
        SurveySchema schema = buildSchema().setI18n(i18n);

        // 调用，并断言：抽题后保留多语言
        assertEquals(i18n, SurveyRandomDrawUtils.buildDrawnSchema(schema, Arrays.asList("q_1", "q_2", "q_3")).getI18n());
    }

    @Test
    public void testBuildAnswerSchema() {
        SurveySchema schema = buildSchema();

        // 调用，并断言：保留固定题、修改前后作答过的随机题，以及展示题
        SurveySchema result = SurveyRandomDrawUtils.buildAnswerSchema(schema,
                Arrays.asList(newMap("q_1", "甲", "q_3", ""), newMap("q_4", "丁")));
        assertEquals(Arrays.asList("q_1", "p_1", "q_2", "q_4"), convertList(result.getQuestions(), SurveyQuestion::getKey));
        assertEquals(5, schema.getQuestions().size());

        // 调用，并断言：没有开启时原样返回
        schema.getStyle().setRandomDrawEnabled(false);
        assertSame(schema, SurveyRandomDrawUtils.buildAnswerSchema(schema, Collections.emptyList()));
    }

    @Test
    public void testBuildAnswerSchema_drawnKeys() {
        // 准备参数：抽中 q_1、q_3，但只回答了 q_1
        SurveySchema schema = buildSchema();
        List<String> drawnKeys = Arrays.asList("q_1", "q_2", "q_3");
        List<Map<String, Object>> answersList = Collections.singletonList(newMap("q_1", "甲"));

        // 调用，并断言：以保存的结果为准，没有作答的 q_3 仍然保留
        assertEquals(Arrays.asList("q_1", "p_1", "q_2", "q_3"), convertList(
                SurveyRandomDrawUtils.buildAnswerSchema(schema, drawnKeys, answersList).getQuestions(), SurveyQuestion::getKey));

        // 调用，并断言：没有保存时按答案推断
        assertEquals(Arrays.asList("q_1", "p_1", "q_2"), convertList(
                SurveyRandomDrawUtils.buildAnswerSchema(schema, null, answersList).getQuestions(), SurveyQuestion::getKey));

        // 调用，并断言：没有开启时原样返回
        schema.getStyle().setRandomDrawEnabled(false);
        assertSame(schema, SurveyRandomDrawUtils.buildAnswerSchema(schema, drawnKeys, answersList));
    }

    /**
     * 构建问卷：q_2 固定，从 q_1、q_3、q_4 中抽取 2 题
     */
    private static SurveySchema buildSchema() {
        return new SurveySchema().setQuestions(Arrays.asList(buildQuestion("q_1", "input_text"), buildQuestion("p_1", "pagination"),
                        buildQuestion("q_2", "input_text"), buildQuestion("q_3", "input_text"), buildQuestion("q_4", "input_text")))
                .setStyle(new SurveyStyleConfig().setRandomDrawEnabled(true).setRandomDrawCount(2)
                        .setFixedQuestionKeys(Collections.singletonList("q_2")));
    }

    private static SurveyQuestion buildQuestion(String key, String type) {
        return new SurveyQuestion().setKey(key).setType(type).setTitle(key);
    }

}
