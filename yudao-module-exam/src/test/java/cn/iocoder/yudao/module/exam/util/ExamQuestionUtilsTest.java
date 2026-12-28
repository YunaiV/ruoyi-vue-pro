package cn.iocoder.yudao.module.exam.util;

import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportItemRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionDifficultyEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ExamQuestionUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamQuestionUtilsTest {

    @Test
    public void testNormalize() {
        // 准备参数：判断题携带了无关的选项，题干包含脚本
        ExamQuestionSaveReqVO reqVO = new ExamQuestionSaveReqVO().setType(ExamQuestionTypeEnum.JUDGE.getType())
                .setStem("<p onclick=\"x()\">题干</p><script>alert(1)</script>").setOptions(buildOptions("A", "B"))
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setValues(Arrays.asList(" TRUE ", "")).setText("无关"));

        // 调用
        ExamQuestionUtils.normalize(reqVO);
        // 断言
        assertEquals("<p>题干</p>", reqVO.getStem());
        assertNull(reqVO.getOptions());
        assertNull(reqVO.getStandardAnswer().getText());
        assertEquals(Collections.singletonList("TRUE"), reqVO.getStandardAnswer().getValues());
        assertEquals(new BigDecimal("2"), reqVO.getDefaultScore());
        assertTrue(ExamQuestionUtils.validate(reqVO).isEmpty());
    }

    @Test
    public void testValidate_single() {
        // 调用，并断言：选项不连续
        assertError(buildChoice(ExamQuestionTypeEnum.SINGLE, "A", "A", "C"), "缺少选项 B");

        // 调用，并断言：答案不在选项中
        assertError(buildChoice(ExamQuestionTypeEnum.SINGLE, "D", "A", "B"), "不在选项中");

        // 调用，并断言：选项数量不足
        assertError(buildChoice(ExamQuestionTypeEnum.SINGLE, "A", "A"), "选项数量必须在");

        // 调用，并断言：单选题有多个答案
        assertError(buildChoice(ExamQuestionTypeEnum.SINGLE, "AB", "A", "B"), "单选题只能有 1 个");
    }

    @Test
    public void testValidate_multiple() {
        // 调用，并断言：答案不足 2 个
        assertError(buildChoice(ExamQuestionTypeEnum.MULTIPLE, "A", "A", "B"), "至少有 2 个标准答案");

        // 调用，并断言：漏选判分方式不在枚举中
        assertError(buildChoice(ExamQuestionTypeEnum.MULTIPLE, "AB", "A", "B", "C")
                .setScoreRule(new ExamQuestionDO.ScoreRule().setPartialScoreMode(3)), "漏选判分方式不正确");

        // 调用，并断言：正确；没有设置判分方式时，默认漏选得一半分，与前端表单一致
        ExamQuestionSaveReqVO reqVO = buildChoice(ExamQuestionTypeEnum.MULTIPLE, "AB", "A", "B", "C");
        assertTrue(validate(reqVO).isEmpty());
        assertEquals(ExamPartialScoreModeEnum.HALF.getMode(), reqVO.getScoreRule().getPartialScoreMode());
    }

    @Test
    public void testValidate_optionsContainNull() {
        // 准备参数：选项列表中间有 null 元素
        ExamQuestionSaveReqVO reqVO = new ExamQuestionSaveReqVO().setType(ExamQuestionTypeEnum.SINGLE.getType())
                .setStem("题干").setOptions(Arrays.asList(new ExamQuestionDO.Option("A", "甲"), null,
                        new ExamQuestionDO.Option("C", "丙")))
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("A")));

        // 调用，并断言：返回业务提示，不抛出 NPE
        assertError(reqVO, "缺少选项 B");
    }

    @Test
    public void testNormalize_plainTextOption() {
        // 准备参数：选项包含尖括号、小于号与首尾空白
        ExamQuestionSaveReqVO reqVO = new ExamQuestionSaveReqVO().setType(ExamQuestionTypeEnum.SINGLE.getType())
                .setStem("题干").setOptions(Arrays.asList(new ExamQuestionDO.Option("A", " List<String> "),
                        new ExamQuestionDO.Option("B", "a < 10")))
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("A")));

        // 调用
        List<String> errors = validate(reqVO);
        // 断言：选项按纯文本保留，不被清洗或转义
        assertTrue(errors.isEmpty(), errors.toString());
        assertEquals("List<String>", reqVO.getOptions().get(0).getContent());
        assertEquals("a < 10", reqVO.getOptions().get(1).getContent());
    }

    @Test
    public void testNormalize_blankAnalysis() {
        // 准备参数
        ExamQuestionSaveReqVO reqVO = buildChoice(ExamQuestionTypeEnum.SINGLE, "A", "A", "B").setAnalysis(null);

        // 调用
        ExamQuestionUtils.normalize(reqVO);
        // 断言：解析为空时归一为空字符串，保证更新时可以清空
        assertEquals("", reqVO.getAnalysis());
    }

    @Test
    public void testValidate_judge() {
        // 准备参数
        ExamQuestionSaveReqVO reqVO = new ExamQuestionSaveReqVO().setType(ExamQuestionTypeEnum.JUDGE.getType())
                .setStem("题干").setStandardAnswer(new ExamQuestionDO.StandardAnswer()
                        .setValues(Collections.singletonList("MAYBE")));

        // 调用，并断言：答案不是对或错
        assertError(reqVO, "判断题的标准答案必须是");
    }

    @Test
    public void testValidate_essay() {
        // 准备参数：开启关键词初评，但没有填写关键词
        ExamQuestionSaveReqVO reqVO = new ExamQuestionSaveReqVO().setType(ExamQuestionTypeEnum.ESSAY.getType())
                .setStem("题干").setStandardAnswer(new ExamQuestionDO.StandardAnswer().setText("参考答案"))
                .setScoreRule(new ExamQuestionDO.ScoreRule().setKeywordAutoScore(true));

        // 调用，并断言
        assertError(reqVO, "至少填写 1 个关键词");
    }

    @Test
    public void testValidate_invalidType() {
        // 准备参数
        ExamQuestionSaveReqVO reqVO = new ExamQuestionSaveReqVO().setType(99).setStem("题干")
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer());

        // 调用，并断言
        assertError(reqVO, "题型不正确");
    }

    @Test
    public void testValidate_blank() {
        // 准备参数
        ExamQuestionSaveReqVO reqVO = new ExamQuestionSaveReqVO().setType(ExamQuestionTypeEnum.BLANK.getType())
                .setStem("<p>甲____乙_____</p>")
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setBlanks(Collections.singletonList(Arrays.asList("1", "一"))));

        // 调用，并断言：空位与答案的数量不一致
        assertError(reqVO, "题干有 2 个空位，标准答案有 1 个");

        // 调用，并断言：题干没有空位
        assertError(reqVO.setStem("没有空位"), "至少包含 1 个空位");
    }

    @Test
    public void testValidate_score() {
        // 调用，并断言
        assertError(buildChoice(ExamQuestionTypeEnum.SINGLE, "A", "A", "B").setDefaultScore(BigDecimal.ZERO), "分值必须");
        assertError(buildChoice(ExamQuestionTypeEnum.SINGLE, "A", "A", "B")
                .setDefaultScore(new BigDecimal("1.555")), "分值必须");
        assertError(buildChoice(ExamQuestionTypeEnum.SINGLE, "A", "A", "B")
                .setDefaultScore(new BigDecimal("1000.01")), "分值必须");
    }

    @Test
    public void testIsAutoMark() {
        // 调用，并断言
        assertTrue(ExamQuestionUtils.isAutoMark(ExamQuestionTypeEnum.BLANK.getType(), null));
        assertFalse(ExamQuestionUtils.isAutoMark(ExamQuestionTypeEnum.ESSAY.getType(), null));
        assertTrue(ExamQuestionUtils.isAutoMark(ExamQuestionTypeEnum.ESSAY.getType(),
                new ExamQuestionDO.ScoreRule().setKeywordAutoScore(true)));
    }

    @Test
    public void testParse_blankText() {
        // 调用，并断言
        assertTrue(ExamQuestionUtils.parseText(null).isEmpty());
        assertTrue(ExamQuestionUtils.parseText(" \n\n ").isEmpty());
    }

    @Test
    public void testParse_single() {
        // 准备参数
        String text = "1. 火警电话是？\nA. 110\nB. 119\nC. 120\n答案：B\n解析：119 为火警电话";

        // 调用
        ExamQuestionSaveReqVO question = parseOne(text).getQuestion();
        // 断言
        assertEquals(ExamQuestionTypeEnum.SINGLE.getType(), question.getType());
        assertEquals("火警电话是？", question.getStem());
        assertEquals(3, question.getOptions().size());
        assertEquals("119", question.getOptions().get(1).getContent());
        assertEquals(Collections.singletonList("B"), question.getStandardAnswer().getValues());
        assertEquals("119 为火警电话", question.getAnalysis());
        assertEquals(ExamQuestionDifficultyEnum.MEDIUM.getDifficulty(), question.getDifficulty());
    }

    @Test
    public void testParse_multipleInferredByAnswer() {
        // 调用：没有标注题型，按答案的数量推断；答案乱序、包含分隔符
        ExamQuestionSaveReqVO question = parseOne("1、下列属于灭火器的有\nA、干粉\nB、水基\nC、汽油\n答案：B、 A").getQuestion();
        // 断言
        assertEquals(ExamQuestionTypeEnum.MULTIPLE.getType(), question.getType());
        assertEquals(Arrays.asList("A", "B"), question.getStandardAnswer().getValues());
    }

    @Test
    public void testParse_fullWidthCharacters() {
        // 调用：全角题号、选项、空格
        ExamQuestionSaveReqVO question = parseOne(
                "（１）　以下正确的是\nＡ．甲\nＢ．乙\n【答案】Ａ").getQuestion();
        // 断言
        assertEquals("以下正确的是", question.getStem());
        assertEquals(Arrays.asList("甲", "乙"), Arrays.asList(question.getOptions().get(0).getContent(),
                question.getOptions().get(1).getContent()));
        assertEquals(Collections.singletonList("A"), question.getStandardAnswer().getValues());
    }

    @Test
    public void testParse_optionsInOneLine() {
        // 调用：选项在同一行，使用 Tab、多个空格分隔
        ExamQuestionSaveReqVO question = parseOne("1. 题干\nA. 甲\tB. 乙    C. 丙  D. 丁 戊\n答案:C").getQuestion();
        // 断言
        assertEquals(4, question.getOptions().size());
        assertEquals("丁 戊", question.getOptions().get(3).getContent());
    }

    @Test
    public void testParse_multiLineStemAndOption() {
        // 调用：题干、选项换行
        ExamQuestionSaveReqVO question = parseOne("1. 第一行\n第二行\nA. 甲\n甲的补充\nB. 乙\n答案：A").getQuestion();
        // 断言：题干转换成富文本，选项保留纯文本换行
        assertEquals("第一行<br>第二行", question.getStem());
        assertEquals("甲\n甲的补充", question.getOptions().get(0).getContent());
    }

    @Test
    public void testParse_plainTextOption() {
        // 调用：选项包含尖括号、小于号
        ExamQuestionSaveReqVO question = parseOne("1. Java 中的泛型列表是\nA. List<String>\nB. a < 10\n答案：A")
                .getQuestion();
        // 断言：选项保留原始纯文本，不转义
        assertEquals("List<String>", question.getOptions().get(0).getContent());
        assertEquals("a < 10", question.getOptions().get(1).getContent());
    }

    @Test
    public void testParse_bracketLineAfterAnswer() {
        // 调用：答案已有内容后，又出现 [B] 形式的行
        ExamQuestionImportItemRespVO item = parseOne("1. [简答] 说明原因\n答案：参考如下\n[B]");
        // 断言：[B] 作为答案正文追加，不覆盖已有答案
        assertEquals("参考如下\n[B]", item.getQuestion().getStandardAnswer().getText());
    }

    @Test
    public void testParse_tagsInStem() {
        // 调用
        ExamQuestionSaveReqVO question = parseOne(
                "1. [多选][4分]【困难】[漏选得半分] 题干 [保留]\nA. 甲\nB. 乙\nC. 丙\n答案：AB").getQuestion();
        // 断言：可识别的标记被提取，其它保留
        assertEquals(ExamQuestionTypeEnum.MULTIPLE.getType(), question.getType());
        assertEquals(new BigDecimal("4"), question.getDefaultScore());
        assertEquals(ExamQuestionDifficultyEnum.HARD.getDifficulty(), question.getDifficulty());
        assertEquals(ExamPartialScoreModeEnum.HALF.getMode(), question.getScoreRule().getPartialScoreMode());
        assertEquals("题干 [保留]", question.getStem());
    }

    @Test
    public void testParse_judge() {
        // 调用，并断言：不同写法的判断题答案
        for (String value : Arrays.asList("对", "正确", "√", "T", "true", "是")) {
            ExamQuestionSaveReqVO question = parseOne("1. 地球是圆的\n答案：" + value).getQuestion();
            assertEquals(ExamQuestionTypeEnum.JUDGE.getType(), question.getType());
            assertEquals(Collections.singletonList("TRUE"), question.getStandardAnswer().getValues());
        }
        for (String value : Arrays.asList("错", "错误", "×", "F", "false", "否", "x")) {
            assertEquals(Collections.singletonList("FALSE"),
                    parseOne("1. 地球是方的\n答案：" + value).getQuestion().getStandardAnswer().getValues());
        }
    }

    @Test
    public void testParse_blankWithEquivalentAnswers() {
        // 调用：; 分隔多个空，| 分隔等价答案，中文标点同样支持
        ExamQuestionSaveReqVO question = parseOne("1. 首都是____，简称____\n答案：北京|北京市；京｜燕；").getQuestion();
        // 断言
        assertEquals(ExamQuestionTypeEnum.BLANK.getType(), question.getType());
        assertEquals(Arrays.asList(Arrays.asList("北京", "北京市"), Arrays.asList("京", "燕")),
                question.getStandardAnswer().getBlanks());
    }

    @Test
    public void testParse_essayWithMeta() {
        // 准备参数
        String text = "1. 简述触电急救\n答案：先断电\n1. 再检查\n2. 后呼救\n关键词：断电，检查、呼救\n知识点：用电安全\n难度：简单\n分值：10分";

        // 调用
        List<ExamQuestionImportItemRespVO> items = ExamQuestionUtils.parseText(text);
        // 断言：答案中 1./2. 分点不会拆成新的试题，且简答题参考答案保持纯文本
        assertEquals(1, items.size());
        ExamQuestionImportItemRespVO item = items.get(0);
        assertEquals(ExamQuestionTypeEnum.ESSAY.getType(), item.getQuestion().getType());
        assertTrue(item.getQuestion().getStandardAnswer().getText().contains("1. 再检查\n2. 后呼救"));
    }

    @Test
    public void testParse_essaySingleSubNumberFollowedByTaggedQuestion() {
        // 准备参数：简答仅含 1 个编号分点后无空行紧接带题型标签的第 2 题
        String text = "1. [简答] 说明步骤\n答案：先断电\n1. 再检查\n2. [简答] 下一题\n答案：再呼救";

        // 调用
        List<ExamQuestionImportItemRespVO> items = ExamQuestionUtils.parseText(text);
        // 断言：带题型标签的第 2 题必须识别为新题，不能吞并覆盖第 1 题答案
        assertEquals(2, items.size());
        assertEquals("先断电\n1. 再检查", items.get(0).getQuestion().getStandardAnswer().getText());
        assertEquals("再呼救", items.get(1).getQuestion().getStandardAnswer().getText());
    }

    @Test
    public void testParse_analysisWithNumberedLines() {
        // 准备参数：第 5 题的解析包含 1. 2. 分点
        String text = "5. 题干五\nA. 甲\nB. 乙\n答案：A\n解析：\n1. 原因一\n2. 原因二\n6. 题干六\nA. 甲\nB. 乙\n答案：B";

        // 调用
        List<ExamQuestionImportItemRespVO> items = ExamQuestionUtils.parseText(text);
        // 断言
        assertEquals(2, items.size());
        assertEquals("1. 原因一<br>2. 原因二", items.get(0).getQuestion().getAnalysis());
        assertEquals("题干六", items.get(1).getQuestion().getStem());
    }

    @Test
    public void testParse_analysisStartsWithOptionKey() {
        // 调用：解析中以 A. 开头的行，不会识别为选项
        ExamQuestionSaveReqVO question = parseOne("1. 题干\nA. 甲\nB. 乙\n答案：A\n答案解析：如下\nA. 甲正确\nB. 乙错误").getQuestion();
        // 断言
        assertEquals(2, question.getOptions().size());
        assertEquals("如下<br>A. 甲正确<br>B. 乙错误", question.getAnalysis());
    }

    @Test
    public void testParse_sectionTitle() {
        // 准备参数：大题标题作为默认题型，题号重新开始
        String text = "一、单选题（每题 2 分）\n1. 甲\nA. 1\nB. 2\n答案：A\n\n二、判断题\n1. 乙\n答案：错";

        // 调用
        List<ExamQuestionImportItemRespVO> items = ExamQuestionUtils.parseText(text);
        // 断言
        assertEquals(2, items.size());
        assertEquals(ExamQuestionTypeEnum.SINGLE.getType(), items.get(0).getQuestion().getType());
        assertEquals(ExamQuestionTypeEnum.JUDGE.getType(), items.get(1).getQuestion().getType());
        assertEquals(8, items.get(1).getStartLine());
        assertEquals(9, items.get(1).getEndLine());
    }

    @Test
    public void testParse_withoutNumber() {
        // 调用：没有题号，使用空行分隔
        List<ExamQuestionImportItemRespVO> items = ExamQuestionUtils.parseText("题干一\nA. 甲\nB. 乙\n答案：A\n\n题干二\nA. 丙\nB. 丁\n答案：B");
        // 断言
        assertEquals(2, items.size());
        assertEquals("题干二", items.get(1).getQuestion().getStem());
    }

    @Test
    public void testParse_decimalIsNotNumber() {
        // 调用：3.14 是题干的内容，不是题号
        List<ExamQuestionImportItemRespVO> items = ExamQuestionUtils.parseText("1. 圆周率约为\n3.14 正确吗\n答案：对");
        // 断言
        assertEquals(1, items.size());
        assertEquals("圆周率约为<br>3.14 正确吗", items.get(0).getQuestion().getStem());
    }

    @Test
    public void testParse_bracketAnswerAndWindowsLineBreak() {
        // 调用
        ExamQuestionSaveReqVO question = parseOne("第1题：题干\r\n(A) 甲\r\n(B) 乙\r\n[B]\r\n").getQuestion();
        // 断言
        assertEquals("题干", question.getStem());
        assertEquals(Collections.singletonList("B"), question.getStandardAnswer().getValues());
    }

    @Test
    public void testParse_errors() {
        // 调用，并断言：缺少答案
        assertTrue(parseOne("1. 题干\nA. 甲\nB. 乙").getErrors().contains("缺少答案行"));

        // 调用，并断言：答案无法识别
        assertTrue(parseOne("1. 题干\nA. 甲\nB. 乙\n答案：甲乙").getErrors().get(0).contains("无法识别选择题答案"));

        // 调用，并断言：难度、分值无法识别
        ExamQuestionImportItemRespVO item = parseOne("1. 题干\nA. 甲\nB. 乙\n答案：A\n难度：超难\n分值：很多");
        assertEquals(2, item.getErrors().size());
    }

    @Test
    public void testParse_escapeHtml() {
        // 调用：文本中的标签按内容展示，不会作为 HTML 执行
        ExamQuestionSaveReqVO question = parseOne("1. <script>alert(1)</script> 的作用\n答案：执行脚本").getQuestion();
        // 断言
        assertFalse(question.getStem().contains("<script>"));
        assertEquals("<script>alert(1)</script> 的作用", ExamHtmlUtils.toText(question.getStem()));
    }

    @Test
    public void testParseScoreRule() {
        // 准备参数
        ExamQuestionSaveReqVO question = new ExamQuestionSaveReqVO();
        question.setStandardAnswer(ExamQuestionUtils.parseAnswer(ExamQuestionTypeEnum.ESSAY.getType(), "断电", new ArrayList<>()));

        // 调用
        List<String> errors = ExamQuestionUtils.parseScoreRule("允许附件；关键词:断电,隔离；不存在的规则", question);
        // 断言
        assertEquals(1, errors.size());
        assertTrue(question.getAllowAttachment());
        assertTrue(question.getScoreRule().getKeywordAutoScore());
        assertEquals(Arrays.asList("断电", "隔离"), question.getStandardAnswer().getKeywords());
    }

    @Test
    public void testParseScoreRule_partialScore() {
        // 准备参数
        ExamQuestionSaveReqVO question = new ExamQuestionSaveReqVO();

        // 调用，并断言
        assertTrue(ExamQuestionUtils.parseScoreRule("漏选得半分", question).isEmpty());
        assertEquals(ExamPartialScoreModeEnum.HALF.getMode(), question.getScoreRule().getPartialScoreMode());

        // 调用，并断言：不支持固定得分
        assertEquals(1, ExamQuestionUtils.parseScoreRule("漏选得1.5分", question).size());
    }

    @Test
    public void testParseScore() {
        // 调用，并断言
        assertEquals(new BigDecimal("2.5"), ExamQuestionUtils.parseScore("2.5 分"));
        assertNull(ExamQuestionUtils.parseScore("-1"));
        assertNull(ExamQuestionUtils.parseScore("两分"));
    }

    @Test
    public void testParseAllowAttachment() {
        // 调用，并断言：中英文写法，忽略大小写
        List<String> errors = new ArrayList<>();
        assertTrue(ExamQuestionUtils.parseAllowAttachment("是", errors));
        assertTrue(ExamQuestionUtils.parseAllowAttachment(" YES ", errors));
        assertFalse(ExamQuestionUtils.parseAllowAttachment("不允许", errors));
        assertFalse(ExamQuestionUtils.parseAllowAttachment("N", errors));
        assertFalse(ExamQuestionUtils.parseAllowAttachment(null, errors));
        assertTrue(errors.isEmpty());

        // 调用，并断言：无法识别时追加错误
        assertFalse(ExamQuestionUtils.parseAllowAttachment("可能", errors));
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("无法识别允许附件值“可能”"));
    }

    private void assertError(ExamQuestionSaveReqVO reqVO, String message) {
        List<String> errors = validate(reqVO);
        assertTrue(errors.stream().anyMatch(error -> error.contains(message)), errors.toString());
    }

    private List<String> validate(ExamQuestionSaveReqVO reqVO) {
        ExamQuestionUtils.normalize(reqVO);
        return ExamQuestionUtils.validate(reqVO);
    }

    private ExamQuestionSaveReqVO buildChoice(ExamQuestionTypeEnum type, String answer, String... keys) {
        return new ExamQuestionSaveReqVO().setType(type.getType()).setStem("题干").setOptions(buildOptions(keys))
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setValues(Arrays.asList(answer.split(""))));
    }

    private List<ExamQuestionDO.Option> buildOptions(String... keys) {
        ExamQuestionDO.Option[] options = new ExamQuestionDO.Option[keys.length];
        for (int i = 0; i < keys.length; i++) {
            options[i] = new ExamQuestionDO.Option(keys[i], "选项 " + keys[i]);
        }
        return Arrays.asList(options);
    }

    private ExamQuestionImportItemRespVO parseOne(String text) {
        List<ExamQuestionImportItemRespVO> items = ExamQuestionUtils.parseText(text);
        assertEquals(1, items.size());
        return items.get(0);
    }

}
