package cn.iocoder.yudao.module.exam.util;

import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.bo.ExamScoreResultRespBO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ExamScoreUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamScoreUtilsTest {

    @Test
    public void testEvaluate_empty() {
        // 调用，并断言：空、空数组、全部为空白，都按未作答处理
        for (List<String> userAnswer : Arrays.asList(null, Collections.<String>emptyList(), Arrays.asList("", "  "))) {
            assertResult(evaluate(ExamQuestionTypeEnum.SINGLE, values("A"), null, "5", userAnswer),
                    ExamAnswerResultEnum.WRONG, "0");
        }

        // 调用，并断言：简答题未作答时，不需要人工阅卷
        ExamScoreResultRespBO result = evaluate(ExamQuestionTypeEnum.ESSAY, new ExamQuestionDO.StandardAnswer(), null, "5", null);
        assertResult(result, ExamAnswerResultEnum.WRONG, "0");
        assertFalse(result.getManual());
    }

    @Test
    public void testEvaluate_single() {
        // 调用，并断言
        assertResult(evaluate(ExamQuestionTypeEnum.SINGLE, values("B"), null, "2", answer("B")),
                ExamAnswerResultEnum.RIGHT, "2");
        assertResult(evaluate(ExamQuestionTypeEnum.SINGLE, values("B"), null, "2", answer("A")),
                ExamAnswerResultEnum.WRONG, "0");

        // 调用，并断言：单选题提交多个选项
        assertResult(evaluate(ExamQuestionTypeEnum.SINGLE, values("B"), null, "2", answer("A", "B")),
                ExamAnswerResultEnum.WRONG, "0");
    }

    @Test
    public void testEvaluate_judge() {
        // 调用，并断言
        assertResult(evaluate(ExamQuestionTypeEnum.JUDGE, values("FALSE"), null, "1", answer("FALSE")),
                ExamAnswerResultEnum.RIGHT, "1");
        assertResult(evaluate(ExamQuestionTypeEnum.JUDGE, values("FALSE"), null, "1", answer("TRUE")),
                ExamAnswerResultEnum.WRONG, "0");
    }

    @Test
    public void testEvaluate_answerMissing() {
        // 调用，并断言：没有标准答案时，不会报错
        assertResult(evaluate(ExamQuestionTypeEnum.SINGLE, null, null, "2", answer("A")),
                ExamAnswerResultEnum.WRONG, "0");
    }

    @Test
    public void testEvaluate_multipleRight() {
        // 调用，并断言：与选择的顺序无关
        assertResult(evaluateMultiple(ExamPartialScoreModeEnum.NONE, "4", "C", "A", "B"),
                ExamAnswerResultEnum.RIGHT, "4");
    }

    @Test
    public void testEvaluate_multipleWrongOption() {
        // 调用，并断言：有错选时，任何规则都不得分
        for (ExamPartialScoreModeEnum mode : ExamPartialScoreModeEnum.values()) {
            assertResult(evaluateMultiple(mode, "4", "A", "B", "D"), ExamAnswerResultEnum.WRONG, "0");
        }

        // 调用，并断言：全选
        assertResult(evaluateMultiple(ExamPartialScoreModeEnum.HALF, "4", "A", "B", "C", "D"),
                ExamAnswerResultEnum.WRONG, "0");
    }

    @Test
    public void testEvaluate_multiplePartialNone() {
        // 调用，并断言
        assertResult(evaluateMultiple(ExamPartialScoreModeEnum.NONE, "4", "A"),
                ExamAnswerResultEnum.WRONG, "0");
    }

    @Test
    public void testEvaluate_multiplePartialHalf() {
        // 调用，并断言
        assertResult(evaluateMultiple(ExamPartialScoreModeEnum.HALF, "4", "A"),
                ExamAnswerResultEnum.PARTIAL, "2");

        // 调用，并断言：四舍五入，保留 2 位小数
        assertResult(evaluateMultiple(ExamPartialScoreModeEnum.HALF, "2.25", "A", "B"),
                ExamAnswerResultEnum.PARTIAL, "1.13");
    }

    @Test
    public void testEvaluate_multiplePartialRatio() {
        // 调用，并断言
        assertResult(evaluateMultiple(ExamPartialScoreModeEnum.RATIO, "4", "A"),
                ExamAnswerResultEnum.PARTIAL, "1.33");
        assertResult(evaluateMultiple(ExamPartialScoreModeEnum.RATIO, "4", "A", "C"),
                ExamAnswerResultEnum.PARTIAL, "2.67");
    }

    @Test
    public void testEvaluate_scoreRemark() {
        // 调用，并断言：选择题
        assertEquals("未作答", evaluateMultiple(ExamPartialScoreModeEnum.HALF, "4").getScoreRemark());
        assertEquals("全部选对", evaluateMultiple(ExamPartialScoreModeEnum.HALF, "4", "A", "B", "C").getScoreRemark());
        assertEquals("有错选", evaluateMultiple(ExamPartialScoreModeEnum.HALF, "4", "A", "D").getScoreRemark());
        assertEquals("漏选不得分", evaluateMultiple(ExamPartialScoreModeEnum.NONE, "4", "A").getScoreRemark());
        assertEquals("漏选得部分分（命中 2/3）",
                evaluateMultiple(ExamPartialScoreModeEnum.RATIO, "4", "A", "B").getScoreRemark());

        // 调用，并断言：填空题、简答题
        assertEquals("填对部分空（命中 1/2）", evaluate(ExamQuestionTypeEnum.BLANK, blanks(
                Collections.singletonList("甲"), Collections.singletonList("乙")), null, "4",
                answer("甲", "丙")).getScoreRemark());
        assertEquals("等待人工阅卷", evaluate(ExamQuestionTypeEnum.ESSAY, new ExamQuestionDO.StandardAnswer(),
                null, "10", answer("作答")).getScoreRemark());
    }

    @Test
    public void testEvaluate_multipleWithoutRule() {
        // 调用，并断言：没有规则时，漏选不得分
        assertResult(evaluate(ExamQuestionTypeEnum.MULTIPLE, values("A", "B"), null, "4", answer("A")),
                ExamAnswerResultEnum.WRONG, "0");
    }

    @Test
    public void testEvaluate_blankOrdered() {
        // 准备参数
        ExamQuestionDO.StandardAnswer answer = blanks(Arrays.asList("北京", "北京市"), Collections.singletonList("京"));

        // 调用，并断言：等价答案、前后空格
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, null, "4", answer(" 北京市 ", "京")),
                ExamAnswerResultEnum.RIGHT, "4");

        // 调用，并断言：部分正确，按空给分
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, null, "4", answer("", "京")),
                ExamAnswerResultEnum.PARTIAL, "2");

        // 调用，并断言：顺序不同
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, null, "4", answer("京", "北京")),
                ExamAnswerResultEnum.WRONG, "0");

        // 调用，并断言：作答数量少于、多于空位数量
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, null, "4", answer("北京")),
                ExamAnswerResultEnum.PARTIAL, "2");
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, null, "4", answer("北京", "京", "多余")),
                ExamAnswerResultEnum.RIGHT, "4");
    }

    @Test
    public void testEvaluate_blankIgnoreCase() {
        // 准备参数
        ExamQuestionDO.StandardAnswer answer = blanks(Collections.singletonList("Java"));

        // 调用，并断言：默认忽略大小写
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, null, "2", answer("JAVA")),
                ExamAnswerResultEnum.RIGHT, "2");

        // 调用，并断言：区分大小写
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, new ExamQuestionDO.ScoreRule().setIgnoreCase(false), "2",
                answer("JAVA")), ExamAnswerResultEnum.WRONG, "0");

        // 调用，并断言：始终忽略首尾空格
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, null, "2", answer(" Java ")),
                ExamAnswerResultEnum.RIGHT, "2");
    }

    @Test
    public void testEvaluate_blankUnordered() {
        // 准备参数：“甲”同时符合两个空，“乙”只符合第一个空，需要计算最大匹配
        ExamQuestionDO.StandardAnswer answer = blanks(Arrays.asList("甲", "乙"), Collections.singletonList("甲"));
        ExamQuestionDO.ScoreRule rule = new ExamQuestionDO.ScoreRule().setBlankOrdered(false);

        // 调用，并断言
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "3", answer("甲", "乙")),
                ExamAnswerResultEnum.RIGHT, "3");

        // 调用，并断言：重复填写同一个答案，不会重复得分
        ExamQuestionDO.StandardAnswer answer2 = blanks(Collections.singletonList("甲"), Collections.singletonList("乙"),
                Collections.singletonList("丙"));
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer2, rule, "3", answer("丙", "丙", "丙")),
                ExamAnswerResultEnum.PARTIAL, "1");
    }

    @Test
    public void testEvaluate_blankContain() {
        // 准备参数：第 1 空包含空白的备选答案
        ExamQuestionDO.StandardAnswer answer = blanks(Arrays.asList("Java", " "), Collections.singletonList("氧气"));

        // 调用，并断言：默认精确匹配
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, null, "4", answer("使用 java 语言", "氧气")),
                ExamAnswerResultEnum.PARTIAL, "2");

        // 调用，并断言：包含匹配，默认忽略大小写
        ExamQuestionDO.ScoreRule rule = new ExamQuestionDO.ScoreRule().setBlankContain(true);
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "4", answer("使用 java 语言", "纯氧")),
                ExamAnswerResultEnum.PARTIAL, "2");
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "4", answer("使用 java 语言", "是氧气。")),
                ExamAnswerResultEnum.RIGHT, "4");

        // 调用，并断言：空白的作答、空白的备选答案，都不会命中
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "4", answer("C 语言", " ")),
                ExamAnswerResultEnum.WRONG, "0");

        // 调用，并断言：包含匹配，区分大小写
        rule.setIgnoreCase(false);
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "4", answer("使用 java 语言", "")),
                ExamAnswerResultEnum.WRONG, "0");
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "4", answer("使用 Java 语言", "")),
                ExamAnswerResultEnum.PARTIAL, "2");
    }

    @Test
    public void testEvaluate_blankWeights() {
        // 准备参数
        ExamQuestionDO.StandardAnswer answer = blanks(Collections.singletonList("甲"), Collections.singletonList("乙"),
                Collections.singletonList("丙"));
        ExamQuestionDO.ScoreRule rule = new ExamQuestionDO.ScoreRule().setBlankWeights(weights("1", "2", "3"));

        // 调用，并断言：按填对的权重占比得分，判分说明仍为空数
        ExamScoreResultRespBO result = evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "6", answer("甲", "错", "丙"));
        assertResult(result, ExamAnswerResultEnum.PARTIAL, "4");
        assertEquals("填对部分空（命中 2/3）", result.getScoreRemark());

        // 调用，并断言：全部填对、没有填对
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "6", answer("甲", "乙", "丙")),
                ExamAnswerResultEnum.RIGHT, "6");
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "6", answer("乙", "甲", "错")),
                ExamAnswerResultEnum.WRONG, "0");

        // 调用，并断言：试卷修改分值后，按权重等比换算，四舍五入保留 2 位小数
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "10", answer("甲", "", "")),
                ExamAnswerResultEnum.PARTIAL, "1.67");
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "10", answer("", "", "丙")),
                ExamAnswerResultEnum.PARTIAL, "5");
    }

    @Test
    public void testEvaluate_blankWeightsFallback() {
        // 准备参数
        ExamQuestionDO.StandardAnswer answer = blanks(Collections.singletonList("甲"), Collections.singletonList("乙"));

        // 调用，并断言：权重为空，或与空位数量不一致时，每空均分
        for (List<BigDecimal> weights : Arrays.asList(null, Collections.<BigDecimal>emptyList(), weights("1", "2", "3"))) {
            assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer,
                            new ExamQuestionDO.ScoreRule().setBlankWeights(weights), "4", answer("甲", "错")),
                    ExamAnswerResultEnum.PARTIAL, "2");
        }
    }

    @Test
    public void testEvaluate_blankUnorderedWeights() {
        // 准备参数：“甲”同时符合权重 1 和权重 9 的空
        ExamQuestionDO.StandardAnswer answer = blanks(Arrays.asList("甲", "乙"), Collections.singletonList("甲"));
        ExamQuestionDO.ScoreRule rule = new ExamQuestionDO.ScoreRule().setBlankOrdered(false)
                .setBlankWeights(weights("1", "9"));

        // 调用，并断言：优先匹配高权重的空，与作答的位置无关
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "10", answer("甲", "错")),
                ExamAnswerResultEnum.PARTIAL, "9");
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "10", answer("错", "甲")),
                ExamAnswerResultEnum.PARTIAL, "9");
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer, rule, "10", answer("甲", "乙")),
                ExamAnswerResultEnum.RIGHT, "10");

        // 调用，并断言：高权重的空先占用“甲”后，需要让给只符合“甲”的空，自己换成“乙”
        ExamQuestionDO.StandardAnswer answer2 = blanks(Arrays.asList("甲", "乙"), Collections.singletonList("甲"),
                Collections.singletonList("丙"));
        rule.setBlankWeights(weights("5", "3", "2"));
        assertResult(evaluate(ExamQuestionTypeEnum.BLANK, answer2, rule, "10", answer("甲", "乙", "错")),
                ExamAnswerResultEnum.PARTIAL, "8");
    }

    @Test
    public void testEvaluate_blankUnorderedWeightsOptimal() {
        // 准备参数：固定种子，随机生成 4 个空位的备选答案、权重与作答
        Random random = new Random(7L);
        for (int round = 0; round < 300; round++) {
            List<List<String>> blanks = new ArrayList<>();
            List<BigDecimal> weights = new ArrayList<>();
            List<String> userAnswer = new ArrayList<>();
            int totalWeight = 0;
            for (int i = 0; i < 4; i++) {
                blanks.add(answer("答案" + random.nextInt(5), "答案" + random.nextInt(5)));
                int weight = random.nextInt(9) + 1;
                weights.add(BigDecimal.valueOf(weight));
                totalWeight += weight;
                userAnswer.add("答案" + random.nextInt(5));
            }
            ExamQuestionDO.ScoreRule rule = new ExamQuestionDO.ScoreRule().setBlankOrdered(false).setBlankWeights(weights);

            // 调用：满分等于总权重，因此得分就是命中的权重之和
            ExamScoreResultRespBO result = evaluate(ExamQuestionTypeEnum.BLANK,
                    new ExamQuestionDO.StandardAnswer().setBlanks(blanks), rule, String.valueOf(totalWeight), userAnswer);
            // 断言：与穷举全部匹配方式的最大权重一致
            assertEquals(0, getMaxWeight(blanks, weights, userAnswer, 0, new boolean[4]).compareTo(result.getScore()),
                    "空位：" + blanks + "，权重：" + weights + "，作答：" + userAnswer);
        }
    }

    /**
     * 穷举从第 blankIndex 个空位开始的全部匹配方式，返回最大的权重之和
     */
    private static BigDecimal getMaxWeight(List<List<String>> blanks, List<BigDecimal> weights, List<String> userAnswer,
                                           int blankIndex, boolean[] used) {
        if (blankIndex == blanks.size()) {
            return BigDecimal.ZERO;
        }
        BigDecimal max = getMaxWeight(blanks, weights, userAnswer, blankIndex + 1, used);
        for (int i = 0; i < userAnswer.size(); i++) {
            if (used[i] || !blanks.get(blankIndex).contains(userAnswer.get(i))) {
                continue;
            }
            used[i] = true;
            max = max.max(weights.get(blankIndex).add(getMaxWeight(blanks, weights, userAnswer, blankIndex + 1, used)));
            used[i] = false;
        }
        return max;
    }

    @Test
    public void testEvaluate_essayManual() {
        // 调用
        ExamScoreResultRespBO result = evaluate(ExamQuestionTypeEnum.ESSAY,
                new ExamQuestionDO.StandardAnswer().setKeywords(answer("断电")), null, "10", answer("先断电"));
        // 断言：没有开启关键词初评
        assertResult(result, ExamAnswerResultEnum.NONE, "0");
        assertTrue(result.getManual());
    }

    @Test
    public void testEvaluate_essayKeyword() {
        // 准备参数
        ExamQuestionDO.StandardAnswer answer = new ExamQuestionDO.StandardAnswer().setKeywords(answer("断电", "CPR", "120"));
        ExamQuestionDO.ScoreRule rule = new ExamQuestionDO.ScoreRule().setKeywordAutoScore(true);

        // 调用，并断言
        assertResult(evaluate(ExamQuestionTypeEnum.ESSAY, answer, rule, "10", answer("<p>先断电，再 cpr，并拨打 120</p>")),
                ExamAnswerResultEnum.RIGHT, "10");
        assertResult(evaluate(ExamQuestionTypeEnum.ESSAY, answer, rule, "10", answer("先断电")),
                ExamAnswerResultEnum.PARTIAL, "3.33");
        assertResult(evaluate(ExamQuestionTypeEnum.ESSAY, answer, rule, "10", answer("不知道")),
                ExamAnswerResultEnum.WRONG, "0");

        // 调用，并断言：关键词出现在标签属性、附件地址时，不得分
        assertResult(evaluate(ExamQuestionTypeEnum.ESSAY, answer, rule, "10",
                answer("<a title=\"断电\">无</a>", "https://127.0.0.1/断电.png")), ExamAnswerResultEnum.WRONG, "0");
    }

    @Test
    public void testEvaluate_essaySynonym() {
        // 准备参数：第 1 个得分点有 3 个同义词，中英文竖线混用，并包含空白项
        ExamQuestionDO.StandardAnswer answer = new ExamQuestionDO.StandardAnswer()
                .setKeywords(answer("断电|切断电源｜Power Off| ", "120"));
        ExamQuestionDO.ScoreRule rule = new ExamQuestionDO.ScoreRule().setKeywordAutoScore(true);

        // 调用，并断言：命中任一同义词即可，忽略大小写；命中多个同义词只算 1 个得分点
        for (String text : Arrays.asList("先断电", "先切断电源", "power off first", "断电，即切断电源")) {
            ExamScoreResultRespBO result = evaluate(ExamQuestionTypeEnum.ESSAY, answer, rule, "10", answer(text));
            assertResult(result, ExamAnswerResultEnum.PARTIAL, "5");
            assertEquals("命中部分关键词（命中 1/2）", result.getScoreRemark());
        }
        assertResult(evaluate(ExamQuestionTypeEnum.ESSAY, answer, rule, "10", answer("<p>切断电源，拨打 120</p>")),
                ExamAnswerResultEnum.RIGHT, "10");

        // 调用，并断言：空白的同义词不会命中
        assertResult(evaluate(ExamQuestionTypeEnum.ESSAY, answer, rule, "10", answer("不 知 道")),
                ExamAnswerResultEnum.WRONG, "0");
    }

    @Test
    public void testEvaluate_essayWeights() {
        // 准备参数
        ExamQuestionDO.StandardAnswer answer = new ExamQuestionDO.StandardAnswer()
                .setKeywords(answer("断电|切断电源", "施救", "120"));
        ExamQuestionDO.ScoreRule rule = new ExamQuestionDO.ScoreRule().setKeywordAutoScore(true)
                .setKeywordWeights(weights("5", "3", "1"));

        // 调用，并断言：按命中的权重占比得分
        ExamScoreResultRespBO result = evaluate(ExamQuestionTypeEnum.ESSAY, answer, rule, "10", answer("切断电源后拨打 120"));
        assertResult(result, ExamAnswerResultEnum.PARTIAL, "6.67");
        assertEquals("命中部分关键词（命中 2/3）", result.getScoreRemark());

        // 调用，并断言：全部命中、没有命中
        assertResult(evaluate(ExamQuestionTypeEnum.ESSAY, answer, rule, "10", answer("断电，施救，120")),
                ExamAnswerResultEnum.RIGHT, "10");
        assertResult(evaluate(ExamQuestionTypeEnum.ESSAY, answer, rule, "10", answer("不知道")),
                ExamAnswerResultEnum.WRONG, "0");

        // 调用，并断言：权重与得分点数量不一致时，按均分处理
        rule.setKeywordWeights(weights("5", "3"));
        assertResult(evaluate(ExamQuestionTypeEnum.ESSAY, answer, rule, "10", answer("断电")),
                ExamAnswerResultEnum.PARTIAL, "3.33");
    }

    @Test
    public void testGetResultByScore() {
        // 准备参数
        BigDecimal fullScore = new BigDecimal("10.00");

        // 调用，并断言
        assertEquals(ExamAnswerResultEnum.WRONG.getResult(),
                ExamScoreUtils.getResultByScore(new BigDecimal("0.00"), fullScore));
        assertEquals(ExamAnswerResultEnum.PARTIAL.getResult(),
                ExamScoreUtils.getResultByScore(new BigDecimal("9.99"), fullScore));
        assertEquals(ExamAnswerResultEnum.RIGHT.getResult(),
                ExamScoreUtils.getResultByScore(BigDecimal.TEN, fullScore));
    }

    @Test
    public void testNormalizeAnswer() {
        // 调用，并断言：选择题去重、排序
        assertEquals(answer("A", "C"), ExamScoreUtils.normalizeAnswer(
                ExamQuestionTypeEnum.MULTIPLE.getType(), answer("C", "", "A", "C")));

        // 调用，并断言：填空题保留空位的位置
        assertEquals(answer("", "乙"), ExamScoreUtils.normalizeAnswer(
                ExamQuestionTypeEnum.BLANK.getType(), Arrays.asList(null, "乙")));

        // 调用，并断言：未作答
        assertTrue(ExamScoreUtils.normalizeAnswer(ExamQuestionTypeEnum.BLANK.getType(), answer("", "")).isEmpty());
    }

    @Test
    public void testEvaluateQuestion_correction() {
        // 准备参数：单选题原答案为 A，考生选择 B
        ExamAnswerQuestionDO question = new ExamAnswerQuestionDO().setFullScore(new BigDecimal("2"))
                .setUserAnswer(answer("B")).setSnapshot(new ExamQuestionDO.Snapshot()
                        .setType(ExamQuestionTypeEnum.SINGLE.getType()).setStandardAnswer(values("A")));

        // 调用，并断言：没有勘误时，按原答案判分
        assertResult(ExamScoreUtils.evaluateQuestion(question, null), ExamAnswerResultEnum.WRONG, "0");

        // 调用，并断言：勘误为 B 后，按新答案判分，并写回快照
        assertResult(ExamScoreUtils.evaluateQuestion(question, new ExamExaminationDO.Correction()
                .setStandardAnswer(values("B"))), ExamAnswerResultEnum.RIGHT, "2");
        assertEquals(answer("B"), question.getSnapshot().getStandardAnswer().getValues());

        // 调用，并断言：全员满分时，不看作答
        ExamScoreResultRespBO result = ExamScoreUtils.evaluateQuestion(question.setUserAnswer(answer("C")),
                new ExamExaminationDO.Correction().setFullScore(true));
        assertResult(result, ExamAnswerResultEnum.RIGHT, "2");
        assertFalse(result.getManual());
    }

    private ExamScoreResultRespBO evaluateMultiple(ExamPartialScoreModeEnum mode, String fullScore, String... userAnswer) {
        ExamQuestionDO.ScoreRule rule = new ExamQuestionDO.ScoreRule().setPartialScoreMode(mode.getMode());
        return evaluate(ExamQuestionTypeEnum.MULTIPLE, values("A", "B", "C"), rule, fullScore, answer(userAnswer));
    }

    private ExamScoreResultRespBO evaluate(ExamQuestionTypeEnum type, ExamQuestionDO.StandardAnswer answer, ExamQuestionDO.ScoreRule rule,
                                       String fullScore, List<String> userAnswer) {
        ExamQuestionDO.Snapshot snapshot = new ExamQuestionDO.Snapshot().setType(type.getType()).setStandardAnswer(answer)
                .setScoreRule(rule);
        return ExamScoreUtils.evaluate(snapshot, userAnswer, new BigDecimal(fullScore));
    }

    private void assertResult(ExamScoreResultRespBO result, ExamAnswerResultEnum resultEnum, String score) {
        assertEquals(resultEnum.getResult(), result.getResult());
        assertEquals(0, new BigDecimal(score).compareTo(result.getScore()), "实际得分：" + result.getScore());
    }

    private static ExamQuestionDO.StandardAnswer values(String... values) {
        return new ExamQuestionDO.StandardAnswer().setValues(Arrays.asList(values));
    }

    @SafeVarargs
    private static ExamQuestionDO.StandardAnswer blanks(List<String>... blanks) {
        return new ExamQuestionDO.StandardAnswer().setBlanks(Arrays.asList(blanks));
    }

    private static List<BigDecimal> weights(String... weights) {
        List<BigDecimal> result = new ArrayList<>();
        for (String weight : weights) {
            result.add(new BigDecimal(weight));
        }
        return result;
    }

    private static List<String> answer(String... values) {
        return Arrays.asList(values);
    }

}
