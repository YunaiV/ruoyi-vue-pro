package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Map;

import static cn.iocoder.yudao.module.survey.framework.engine.core.SurveyEngineTestUtils.newMap;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyRandomNumberUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyRandomNumberUtilsTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 31);

    @Test
    public void testGenerate_ruleType() {
        // 调用，并断言：未设置时为日期 + 6 位数字
        assertTrue(generate(null).matches("20261231-\\d{6}"));
        assertTrue(generate(newMap("prefix", "BM-", "ruleType", "date_random", "length", 4)).matches("BM-20261231-\\d{4}"));

        // 调用，并断言：纯数字、大写字母与数字
        assertTrue(generate(newMap("ruleType", "random_digits", "length", 12)).matches("\\d{12}"));
        assertTrue(generate(newMap("prefix", "A_", "ruleType", "random_alnum", "length", 8)).matches("A_[0-9A-Z]{8}"));
    }

    @Test
    public void testGetRuleError() {
        // 调用，并断言：边界取值合法
        for (Map<String, Object> props : Arrays.asList(null, newMap("prefix", "Aa0-_"), newMap("prefix", "1234567890123456"),
                newMap("length", 4), newMap("length", 12), newMap("ruleType", "random_alnum"))) {
            assertNull(SurveyRandomNumberUtils.getRuleError(buildQuestion(props)), String.valueOf(props));
        }

        // 调用，并断言：前缀过长或含其它字符、规则未知、长度越界或不是整数
        for (Map<String, Object> props : Arrays.asList(newMap("prefix", "12345678901234567"), newMap("prefix", "A B"),
                newMap("ruleType", "uuid"), newMap("length", 3), newMap("length", 13), newMap("length", 4.5),
                newMap("length", "abc"))) {
            assertNotNull(SurveyRandomNumberUtils.getRuleError(buildQuestion(props)), String.valueOf(props));
        }
    }

    @Test
    public void testIsShowOnResult() {
        // 调用，并断言：默认展示
        assertTrue(SurveyRandomNumberUtils.isShowOnResult(buildQuestion(null)));
        assertTrue(SurveyRandomNumberUtils.isShowOnResult(buildQuestion(newMap("showOnResult", true))));
        assertFalse(SurveyRandomNumberUtils.isShowOnResult(buildQuestion(newMap("showOnResult", false))));
    }

    private static String generate(Map<String, Object> props) {
        return SurveyRandomNumberUtils.generate(buildQuestion(props), DATE);
    }

    private static SurveyQuestion buildQuestion(Map<String, Object> props) {
        return new SurveyQuestion().setKey("q_1").setType("random_number").setTitle("编号").setProps(props);
    }

}
