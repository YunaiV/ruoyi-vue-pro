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
        // 准备参数：判断题携带了无关的选项，题干为富文本
        ExamQuestionSaveReqVO reqVO = new ExamQuestionSaveReqVO().setType(ExamQuestionTypeEnum.JUDGE.getType())
                .setStem("<p style=\"color: red\">题干</p>").setOptions(buildOptions("A", "B"))
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setValues(Arrays.asList(" TRUE ", "")).setText("无关"));

        // 调用
        ExamQuestionUtils.normalize(reqVO);
        // 断言
        assertEquals("<p style=\"color: red\">题干</p>", reqVO.getStem());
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
        // 断言：选项按纯文本保留，不被转义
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
    public void testNormalize_mediaConfig() {
        // 准备参数：没有音频，但填写了播放上限
        ExamQuestionSaveReqVO reqVO = buildChoice(ExamQuestionTypeEnum.SINGLE, "A", "A", "B")
                .setMediaConfig(new ExamQuestionDO.MediaConfig().setAudioUrl(" ").setAudioPlayLimit(2).setVideoUrl(" /video.mp4 "));

        // 调用
        ExamQuestionUtils.normalize(reqVO);
        // 断言：空白地址归一为 null，并清空播放上限
        assertEquals(new ExamQuestionDO.MediaConfig().setVideoUrl("/video.mp4"), reqVO.getMediaConfig());

        // 调用：音频、视频都没有
        reqVO.setMediaConfig(new ExamQuestionDO.MediaConfig().setAudioUrl("").setVideoUrl(" "));
        ExamQuestionUtils.normalize(reqVO);
        // 断言
        assertNull(reqVO.getMediaConfig());
    }

    @Test
    public void testValidate_mediaConfig() {
        // 准备参数
        ExamQuestionSaveReqVO reqVO = buildChoice(ExamQuestionTypeEnum.SINGLE, "A", "A", "B");
        String maxLengthUrl = "/" + "a".repeat(ExamQuestionDO.MEDIA_URL_MAX_LENGTH - 1);

        // 调用，并断言：地址长度、播放上限在边界上时通过
        reqVO.setMediaConfig(new ExamQuestionDO.MediaConfig().setAudioUrl(maxLengthUrl).setAudioPlayLimit(1)
                .setVideoUrl("http://www.iocoder.cn/video.mp4"));
        assertTrue(validate(reqVO).isEmpty());
        reqVO.getMediaConfig().setAudioPlayLimit(ExamQuestionDO.AUDIO_PLAY_LIMIT_MAX);
        assertTrue(validate(reqVO).isEmpty());

        // 调用，并断言：播放上限超出范围
        reqVO.getMediaConfig().setAudioPlayLimit(0);
        assertError(reqVO, "听力限播次数必须在 1 到 20 之间");
        reqVO.getMediaConfig().setAudioPlayLimit(ExamQuestionDO.AUDIO_PLAY_LIMIT_MAX + 1);
        assertError(reqVO, "听力限播次数必须在 1 到 20 之间");

        // 调用，并断言：地址超长、协议不正确
        reqVO.setMediaConfig(new ExamQuestionDO.MediaConfig().setAudioUrl(maxLengthUrl + "a"));
        assertError(reqVO, "题干音频地址长度不能超过 512 个字符");
        reqVO.setMediaConfig(new ExamQuestionDO.MediaConfig().setVideoUrl("ftp://www.iocoder.cn/video.mp4"));
        assertError(reqVO, "题干视频地址必须以");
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
    public void testNormalizeScoreRule_blank() {
        // 调用，并断言：没有规则时补齐默认值，与历史试题的判分方式一致
        ExamQuestionDO.ScoreRule rule = ExamQuestionUtils.normalizeScoreRule(ExamQuestionTypeEnum.BLANK.getType(), null);
        assertTrue(rule.getBlankOrdered());
        assertTrue(rule.getIgnoreCase());
        assertFalse(rule.getBlankContain());
        assertNull(rule.getBlankWeights());

        // 调用，并断言：权重为空数组、全部未填写时，归一为 null
        for (List<BigDecimal> weights : Arrays.asList(Collections.<BigDecimal>emptyList(), Arrays.<BigDecimal>asList(null, null))) {
            assertNull(ExamQuestionUtils.normalizeScoreRule(ExamQuestionTypeEnum.BLANK.getType(),
                    new ExamQuestionDO.ScoreRule().setBlankWeights(weights)).getBlankWeights());
            assertNull(ExamQuestionUtils.normalizeScoreRule(ExamQuestionTypeEnum.ESSAY.getType(),
                    new ExamQuestionDO.ScoreRule().setKeywordWeights(weights)).getKeywordWeights());
        }

        // 调用，并断言：清空与题型无关的字段
        ExamQuestionDO.ScoreRule source = new ExamQuestionDO.ScoreRule().setBlankContain(true)
                .setBlankWeights(buildWeights("1")).setKeywordWeights(buildWeights("2"));
        rule = ExamQuestionUtils.normalizeScoreRule(ExamQuestionTypeEnum.BLANK.getType(), source);
        assertTrue(rule.getBlankContain());
        assertEquals(buildWeights("1"), rule.getBlankWeights());
        assertNull(rule.getKeywordWeights());
        rule = ExamQuestionUtils.normalizeScoreRule(ExamQuestionTypeEnum.ESSAY.getType(), source);
        assertNull(rule.getBlankContain());
        assertNull(rule.getBlankWeights());
        assertEquals(buildWeights("2"), rule.getKeywordWeights());
    }

    @Test
    public void testNormalize_keywordSynonyms() {
        // 准备参数：中文竖线、空白同义词、重复同义词、空白关键词、重复关键词
        ExamQuestionSaveReqVO reqVO = buildEssay(" 断电 ｜切断电源| |断电", "|｜ ", "", "120", "断电|切断电源");

        // 调用
        ExamQuestionUtils.normalize(reqVO);
        // 断言
        assertEquals(Arrays.asList("断电|切断电源", "120"), reqVO.getStandardAnswer().getKeywords());
    }

    @Test
    public void testSplitSynonyms() {
        // 调用，并断言
        assertEquals(Arrays.asList("断电", "拉闸"), ExamQuestionUtils.splitSynonyms("断电｜ 拉闸 ||断电"));
        assertTrue(ExamQuestionUtils.splitSynonyms(null).isEmpty());
        assertTrue(ExamQuestionUtils.splitSynonyms(" | ").isEmpty());
    }

    @Test
    public void testValidate_blankWeights() {
        // 调用，并断言：数量不一致
        assertError(buildBlank(buildWeights("1")), "每空权重有 1 个，空位有 2 个");

        // 调用，并断言：部分未填写、不大于 0、超过上限、超过 2 位小数
        for (BigDecimal weight : Arrays.asList(null, BigDecimal.ZERO, new BigDecimal("-1"),
                new BigDecimal("1000.01"), new BigDecimal("1.234"))) {
            assertError(buildBlank(Arrays.asList(BigDecimal.ONE, weight)), "每空权重必须全部填写");
        }

        // 调用，并断言：合法；末尾的 0 不计入小数位数
        assertTrue(validate(buildBlank(buildWeights("0.01", "1000"))).isEmpty());
        assertTrue(validate(buildBlank(buildWeights("1.500", "2"))).isEmpty());
        assertTrue(validate(buildBlank(null)).isEmpty());
    }

    @Test
    public void testValidate_keywordWeights() {
        // 调用，并断言：数量不一致；重复的关键词去重后再比较
        ExamQuestionSaveReqVO reqVO = buildEssay("断电", "断电");
        reqVO.setScoreRule(new ExamQuestionDO.ScoreRule().setKeywordAutoScore(true).setKeywordWeights(buildWeights("1", "2")));
        assertError(reqVO, "关键词权重有 2 个，去重后的关键词有 1 个");

        // 调用，并断言：部分未填写、不大于 0
        for (BigDecimal weight : Arrays.asList(null, BigDecimal.ZERO)) {
            reqVO = buildEssay("断电|拉闸", "120");
            reqVO.setScoreRule(new ExamQuestionDO.ScoreRule().setKeywordAutoScore(true)
                    .setKeywordWeights(Arrays.asList(BigDecimal.ONE, weight)));
            assertError(reqVO, "关键词权重必须全部填写");
        }

        // 调用，并断言：合法
        reqVO.getScoreRule().setKeywordWeights(buildWeights("3", "1.5"));
        assertTrue(validate(reqVO).isEmpty());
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
    public void testParseScoreRule_synonymAndContain() {
        // 准备参数
        ExamQuestionSaveReqVO question = buildEssay();

        // 调用：竖线分隔同义词，逗号、顿号分隔得分点
        assertTrue(ExamQuestionUtils.parseScoreRule("关键词:断电|切断电源｜拉闸,施救、120", question).isEmpty());
        ExamQuestionUtils.normalize(question);
        // 断言
        assertEquals(Arrays.asList("断电|切断电源|拉闸", "施救", "120"), question.getStandardAnswer().getKeywords());
        assertTrue(question.getScoreRule().getKeywordAutoScore());

        // 调用，并断言：包含匹配，可以与其它规则组合
        for (String text : Arrays.asList("无序；包含", "无序,包含匹配")) {
            assertTrue(ExamQuestionUtils.parseScoreRule(text, question).isEmpty());
            assertTrue(question.getScoreRule().getBlankContain());
            assertFalse(question.getScoreRule().getBlankOrdered());
        }
    }

    @Test
    public void testParse_synonymAndContain() {
        // 调用，并断言：填空题的规则行、题干标记
        for (String text : Arrays.asList("1. 首都是____\n答案：北京\n规则：包含匹配", "1. [填空][包含匹配] 首都是____\n答案：北京")) {
            ExamQuestionImportItemRespVO item = parseOne(text);
            assertTrue(item.getErrors().isEmpty(), item.getErrors().toString());
            assertEquals("首都是____", item.getQuestion().getStem());
            assertTrue(item.getQuestion().getScoreRule().getBlankContain());
        }

        // 调用：简答题的关键词行，竖线两侧包含空格
        ExamQuestionSaveReqVO question = parseOne("1. [简答] 简述触电急救\n答案：先断电\n关键词：断电 ｜ 切断电源；施救，120").getQuestion();
        ExamQuestionUtils.normalize(question);
        // 断言
        assertEquals(Arrays.asList("断电|切断电源", "施救", "120"), question.getStandardAnswer().getKeywords());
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

    private ExamQuestionSaveReqVO buildBlank(List<BigDecimal> weights) {
        return new ExamQuestionSaveReqVO().setType(ExamQuestionTypeEnum.BLANK.getType()).setStem("____和____")
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setBlanks(
                        Arrays.asList(Collections.singletonList("甲"), Collections.singletonList("乙"))))
                .setScoreRule(new ExamQuestionDO.ScoreRule().setBlankWeights(weights));
    }

    private ExamQuestionSaveReqVO buildEssay(String... keywords) {
        return new ExamQuestionSaveReqVO().setType(ExamQuestionTypeEnum.ESSAY.getType()).setStem("题干")
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setText("参考答案").setKeywords(Arrays.asList(keywords)));
    }

    private List<BigDecimal> buildWeights(String... weights) {
        List<BigDecimal> result = new ArrayList<>();
        for (String weight : weights) {
            result.add(new BigDecimal(weight));
        }
        return result;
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
