package cn.iocoder.yudao.module.survey.framework.engine.core.score;

import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.survey.framework.engine.core.SurveyEngineTestUtils.newMap;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyScoreEngine} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyScoreEngineTest {

    /**
     * d1 为图文说明；q2 不计分；q3 选「乙」时才显示；计分规则的顺序与题序不同
     */
    private static final String SCHEMA = "{\"questions\":["
            + "{\"key\":\"d1\",\"type\":\"description\",\"title\":\"说明\"},"
            + "{\"key\":\"q1\",\"type\":\"radio\",\"title\":\"<p>你的&nbsp;<b>选择</b></p>\",\"options\":["
            + "{\"key\":\"a\",\"label\":\"<i>甲</i>\"},{\"key\":\"b\",\"label\":\"乙\",\"other\":true}]},"
            + "{\"key\":\"q2\",\"type\":\"input_text\",\"title\":\"姓名\"},"
            + "{\"key\":\"q3\",\"type\":\"radio\",\"title\":\"隐藏题\",\"options\":[{\"key\":\"h\",\"label\":\"丙\"}]},"
            + "{\"key\":\"q4\",\"type\":\"checkbox\",\"title\":\"{{q2}} 认为正确的是\",\"options\":["
            + "{\"key\":\"c\",\"label\":\"红\"},{\"key\":\"d\",\"label\":\"黄\"},{\"key\":\"e\",\"label\":\"蓝\"}]},"
            + "{\"key\":\"q5\",\"type\":\"matrix_radio\",\"title\":\"满意度\","
            + "\"rows\":[{\"key\":\"r1\",\"label\":\"食堂\"},{\"key\":\"r2\",\"label\":\"班车\"}],"
            + "\"cols\":[{\"key\":\"c1\",\"label\":\"满意\"},{\"key\":\"c2\",\"label\":\"不满意\"}]},"
            + "{\"key\":\"q6\",\"type\":\"input_number\",\"title\":\"数量\",\"props\":{\"min\":0,\"max\":10}}],"
            + "\"logicRules\":[{\"id\":\"l1\",\"action\":\"show\",\"targets\":[\"q3\"],\"match\":\"all\","
            + "\"conditions\":[{\"questionKey\":\"q1\",\"op\":\"in\",\"value\":[\"b\"]}]}],"
            + "\"evaluation\":{\"enabled\":true,\"showQuestionDetail\":true,\"items\":["
            + "{\"questionKey\":\"q6\",\"mode\":\"NUMBER_VALUE\",\"factor\":0.5},"
            + "{\"questionKey\":\"q5\",\"mode\":\"MATRIX_ROW\",\"scores\":{\"c1\":3,\"c2\":-1}},"
            + "{\"questionKey\":\"q4\",\"mode\":\"ALL_CORRECT\",\"correctKeys\":[\"c\",\"d\"],\"fullScore\":4},"
            + "{\"questionKey\":\"q3\",\"mode\":\"OPTION_SUM\",\"scores\":{\"h\":8}},"
            + "{\"questionKey\":\"q1\",\"mode\":\"OPTION_SUM\",\"scores\":{\"a\":5,\"b\":2}}],"
            + "\"dimensions\":[],\"levels\":[]}}";

    private final SurveySchema schema = SurveySchemaUtils.parse(SCHEMA);

    @Test
    public void testScore_questionDetail() {
        // 准备参数
        Map<String, Object> answers = newMap("q1", newMap("keys", Collections.singletonList("a")), "q2", "芋艿",
                "q4", newMap("keys", Arrays.asList("c", "d")), "q5", newMap("r1", "c1", "r2", "c2"), "q6", 7);

        // 调用
        SurveyScoreResult result = score(answers);
        // 断言：按题序返回可见的计分题；隐藏题跳过且不占题号，不计分的题目与图文说明不返回，前者占题号
        List<SurveyScoreResult.Question> questions = result.getQuestions();
        assertEquals(Arrays.asList("q1", "q4", "q5", "q6"),
                convertList(questions, SurveyScoreResult.Question::getQuestionKey));
        assertEquals(Arrays.asList(1, 3, 4, 5), convertList(questions, SurveyScoreResult.Question::getNumber));
        // 断言：四种计分方式
        assertQuestion(questions.get(0), "你的 选择", "5.00", "0.00", "5.00", "甲", true);
        assertQuestion(questions.get(1), "芋艿 认为正确的是", "4.00", "0.00", "4.00", "红，黄", true);
        assertQuestion(questions.get(2), "满意度", "2.00", "-2.00", "6.00", "食堂：满意；班车：不满意", false);
        assertQuestion(questions.get(3), "数量", "3.50", "0.00", "5.00", "7", false);
        // 断言：各题得分合计为总分
        assertEquals(result.getTotal(), questions.stream().map(SurveyScoreResult.Question::getScore)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    public void testScore_questionDetailShown() {
        // 准备参数：选「乙」并补充说明，显示 q3；其余题目答错或未答
        Map<String, Object> answers = newMap("q1", newMap("keys", Collections.singletonList("b"),
                "texts", newMap("b", "<b>补充</b>")), "q4", newMap("keys", Collections.singletonList("c")));

        // 调用
        List<SurveyScoreResult.Question> questions = score(answers).getQuestions();
        // 断言：用户输入按字面保留，未作答为空串
        assertEquals(Arrays.asList(1, 3, 4, 5, 6), convertList(questions, SurveyScoreResult.Question::getNumber));
        assertQuestion(questions.get(0), "你的 选择", "2.00", "0.00", "5.00", "乙：<b>补充</b>", false);
        assertQuestion(questions.get(1), "隐藏题", "0.00", "0.00", "8.00", "", false);
        assertQuestion(questions.get(2), "____ 认为正确的是", "0.00", "0.00", "4.00", "红", false);
        assertQuestion(questions.get(3), "满意度", "0.00", "-2.00", "6.00", "", false);
        assertQuestion(questions.get(4), "数量", "0.00", "0.00", "5.00", "", false);
    }

    @Test
    public void testScore_questionDetailZeroMax() {
        // 准备参数：全部选项都不得分，理论最高分为 0
        schema.getEvaluation().getItems().forEach(item -> item.setScores(Collections.emptyMap()));

        // 调用
        List<SurveyScoreResult.Question> questions = score(
                newMap("q1", newMap("keys", Collections.singletonList("a")))).getQuestions();
        // 断言：不算满分
        assertQuestion(questions.get(0), "你的 选择", "0.00", "0.00", "0.00", "甲", false);
    }

    @Test
    public void testScore_questionDetailDisabled() {
        // 准备参数
        Map<String, Object> answers = newMap("q1", newMap("keys", Collections.singletonList("a")));

        // 调用，并断言：未设置或关闭时不返回明细，总分不受影响
        for (Boolean showQuestionDetail : Arrays.asList(null, false)) {
            schema.getEvaluation().setShowQuestionDetail(showQuestionDetail);
            SurveyScoreResult result = score(answers);
            assertNull(result.getQuestions());
            assertEquals(new BigDecimal("5.00"), result.getTotal());
        }
    }

    @Test
    public void testRange_questionDetail() {
        // 调用
        SurveyScoreResult range = SurveyScoreEngine.range(schema);
        // 断言：只算理论分，不返回明细
        assertNull(range.getQuestions());
        assertEquals(new BigDecimal("28.00"), range.getMax());
        assertEquals(new BigDecimal("-2.00"), range.getMin());
    }

    private SurveyScoreResult score(Map<String, Object> answers) {
        return SurveyScoreEngine.score(schema, SurveyLogicEngine.evaluate(schema, answers), answers);
    }

    private static void assertQuestion(SurveyScoreResult.Question question, String title, String score, String min,
                                       String max, String answerText, boolean fullScore) {
        assertEquals(title, question.getTitle());
        assertEquals(new BigDecimal(score), question.getScore());
        assertEquals(new BigDecimal(min), question.getMin());
        assertEquals(new BigDecimal(max), question.getMax());
        assertEquals(answerText, question.getAnswerText());
        assertEquals(fullScore, question.getFullScore());
    }

}
