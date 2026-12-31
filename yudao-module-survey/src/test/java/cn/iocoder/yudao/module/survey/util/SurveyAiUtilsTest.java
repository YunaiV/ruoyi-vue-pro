package cn.iocoder.yudao.module.survey.util;

import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiFormulaReqVO;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.part.ReasoningPart;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.AI_RESULT_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link SurveyAiUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyAiUtilsTest {

    /**
     * 可引用的题目：普通题、矩阵子项、多行列表
     */
    private static final List<SurveyAiFormulaReqVO.Reference> REFERENCES = Arrays.asList(
            new SurveyAiFormulaReqVO.Reference().setToken("{q_1}").setLabel("单价").setList(false),
            new SurveyAiFormulaReqVO.Reference().setToken("{q_2.r_1.c_1}").setLabel("数量").setList(false),
            new SurveyAiFormulaReqVO.Reference().setToken("{q_3.c_1}").setLabel("金额").setList(true));

    @Test
    public void testParseFormula_success() {
        // 调用，并断言：四则运算、聚合函数与代码块写法
        assertEquals("({q_1} + 1) * {q_2.r_1.c_1}", parseFormula("({q_1} + 1) * {q_2.r_1.c_1}"));
        assertEquals("ROUND(SUM({q_3.c_1}, {q_1}) / 3, 2)", parseFormula("ROUND(SUM({q_3.c_1}, {q_1}) / 3, 2)"));
        assertEquals("{q_1}", SurveyAiUtils.parseFormula("```json\n{\"expression\":\"{q_1}\"}\n```", REFERENCES));
    }

    @Test
    public void testParseFormula_tokenInvalid() {
        // 调用，并断言异常：题目不存在、子项不存在、缺少子项
        assertFormulaInvalid("{q_9}");
        assertFormulaInvalid("{q_2.r_1.c_9} + {q_1}");
        assertFormulaInvalid("{q_2}");

        // 调用，并断言异常：多行列表没有直接放在聚合函数内
        assertFormulaInvalid("{q_3.c_1} * {q_1}");
        assertFormulaInvalid("ROUND({q_3.c_1}, 2)");
        assertFormulaInvalid("SUM({q_3.c_1} * {q_1})");
    }

    @Test
    public void testParseFormula_syntaxInvalid() {
        // 调用，并断言异常：语法错误、不支持的函数、空公式
        assertFormulaInvalid("{q_1} +");
        assertFormulaInvalid("= {q_1}");
        assertFormulaInvalid("POW({q_1}, 2)");
        assertFormulaInvalid("");

        // 调用，并断言异常：不是约定的 JSON
        for (String text : Arrays.asList(null, "", "{q_1} * 2", "{}", "{\"expression\":null}", "[]")) {
            assertServiceException(() -> SurveyAiUtils.parseFormula(text, REFERENCES), AI_RESULT_INVALID);
        }
    }

    @Test
    public void testGetReasoningText() {
        // 准备参数：元数据中的思考内容为累计值
        AssistantMessage message = AssistantMessage.builder().content("正文")
                .properties(Collections.singletonMap("reasoningContent", "先分析再设计"))
                .reasoning(Arrays.asList(ReasoningPart.of("再"), new ReasoningPart(null, "设计", null, Collections.emptyMap())))
                .build();

        // 调用，并断言：只取本次新增的内容，没有原文时取摘要
        assertEquals("再设计", SurveyAiUtils.getReasoningText(message));
        assertEquals("", SurveyAiUtils.getReasoningText(new AssistantMessage("正文")));
    }

    private static String parseFormula(String expression) {
        return SurveyAiUtils.parseFormula("{\"expression\":\"" + expression + "\"}", REFERENCES);
    }

    private static void assertFormulaInvalid(String expression) {
        assertServiceException(() -> parseFormula(expression), AI_RESULT_INVALID);
    }

}
