package cn.iocoder.yudao.module.survey.util;

import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import org.apache.poi.wp.usermodel.HeaderFooterType;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyWordPrintUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyWordPrintUtilsTest {

    @Test
    public void testIsValidTemplate() throws IOException {
        // 调用，并断言：Word 文档
        assertTrue(SurveyWordPrintUtils.isValidTemplate(toBytes(new XWPFDocument())));
        // 调用，并断言：不是压缩包、损坏的压缩包，或为空
        assertFalse(SurveyWordPrintUtils.isValidTemplate("text".getBytes()));
        assertFalse(SurveyWordPrintUtils.isValidTemplate(new byte[]{0x50, 0x4B, 0x03, 0x04, 1, 2, 3}));
        assertFalse(SurveyWordPrintUtils.isValidTemplate(new byte[0]));
    }

    @Test
    public void testRender_allPositions() throws IOException {
        // 准备参数：正文、表格、嵌套表格、页眉与页脚
        XWPFDocument template = new XWPFDocument();
        addRuns(template.createParagraph(), "标题：{{surveyTitle}}");
        XWPFTable table = template.createTable(1, 2);
        addRuns(table.getRow(0).getCell(0).getParagraphs().get(0), "姓名 {{ q_1 }}");
        XWPFTableCell cell = table.getRow(0).getCell(1);
        XWPFTable nestedTable = cell.insertNewTbl(cell.getParagraphs().get(0).getCTP().newCursor());
        addRuns(nestedTable.createRow().createCell().addParagraph(), "嵌套 {{q_2}}");
        addRuns(template.createHeader(HeaderFooterType.DEFAULT).createParagraph(), "页眉 {{q_1}}");
        addRuns(template.createFooter(HeaderFooterType.DEFAULT).createParagraph(), "页脚 {{q_2}}");

        // 调用
        String text = renderText(toBytes(template), variables("surveyTitle", "报名表", "q_1", "芋艿", "q_2", "研发"));
        // 断言
        for (String expected : Arrays.asList("标题：报名表", "姓名 芋艿", "嵌套 研发", "页眉 芋艿", "页脚 研发")) {
            assertTrue(text.contains(expected), expected + "：" + text);
        }
        assertFalse(text.contains("{{"));
    }

    @Test
    public void testRender_splitRun() throws IOException {
        // 准备参数：两个占位符分别被拆到多个 Run，且在同一个 Run 中首尾相接
        XWPFDocument template = new XWPFDocument();
        XWPFParagraph paragraph = template.createParagraph();
        addRuns(paragraph, "姓名：{", "{q_", "1}}，部门：{{", "q_2", "}}。");
        XWPFRun startRun = paragraph.getRuns().get(0);
        startRun.setBold(true);
        startRun.setColor("FF0000");
        startRun.setFontSize(18);
        startRun.setFontFamily("SimSun");
        paragraph.getRuns().get(2).setItalic(true);

        // 调用
        XWPFParagraph result = render(toBytes(template), variables("q_1", "芋艿", "q_2", "研发部")).getParagraphs().get(0);
        // 断言：内容写入占位符开始的 Run，其余 Run 只去掉占位符的部分
        assertEquals(Arrays.asList("姓名：芋艿", "", "，部门：研发部", "", "。"),
                Arrays.asList(getText(result, 0), getText(result, 1), getText(result, 2), getText(result, 3), getText(result, 4)));
        // 断言：格式不变
        XWPFRun resultRun = result.getRuns().get(0);
        assertTrue(resultRun.isBold());
        assertEquals("FF0000", resultRun.getColor());
        assertEquals(18, resultRun.getFontSizeAsDouble());
        assertEquals("SimSun", resultRun.getFontFamily());
        assertTrue(result.getRuns().get(2).isItalic());
        assertFalse(result.getRuns().get(2).isBold());
    }

    @Test
    public void testRender_multiLine() throws IOException {
        // 准备参数：占位符前后都有文字，首尾有空格
        XWPFDocument template = new XWPFDocument();
        addRuns(template.createParagraph(), "建议：{{q_1}} 完");

        // 调用
        XWPFRun run = render(toBytes(template), variables("q_1", "第一行\n\n第三行")).getParagraphs().get(0).getRuns().get(0);
        // 断言：换行转为 w:br，后续文字仍在最后
        assertEquals("建议：第一行\n\n第三行 完", run.text());
        assertEquals(2, run.getCTR().sizeOfBrArray());
        assertEquals(" 完", run.getCTR().getTArray(2).getStringValue().substring(3));
    }

    @Test
    public void testRender_unknown() throws IOException {
        // 准备参数：已删除的题目、未知变量，以及被换行隔开的占位符
        XWPFDocument template = new XWPFDocument();
        addRuns(template.createParagraph(), "[{{q_deleted}}] {{company}} {{ }} {q_1}");
        XWPFRun run = template.createParagraph().createRun();
        run.setText("{{q");
        run.addBreak();
        run.setText("_1}}");

        // 调用
        List<XWPFParagraph> paragraphs = render(toBytes(template), variables("q_1", "芋艿")).getParagraphs();
        // 断言：已删除的题目替换为空串，其它内容保持原样
        assertEquals("[] {{company}} {{ }} {q_1}", paragraphs.get(0).getText());
        assertEquals("{{q\n_1}}", paragraphs.get(1).getText());
    }

    @Test
    public void testRender_valueWithPlaceholder() throws IOException {
        // 准备参数
        XWPFDocument template = new XWPFDocument();
        addRuns(template.createParagraph(), "{{q_1}}-{{q_2}}");

        // 调用，并断言：答案中的占位符与特殊字符保持原样
        assertEquals("{{q_2}} $1 <b>&-乙", render(toBytes(template), variables("q_1", "{{q_2}} $1 <b>&", "q_2", "乙"))
                .getParagraphs().get(0).getText());
    }

    @Test
    public void testBuildVariables_success() {
        // 准备参数
        SurveyAnswerRespVO answer = buildAnswer();

        // 调用
        Map<String, String> variables = buildVariables(answer, false);
        // 断言：系统变量
        assertEquals("员工报名表", variables.get("surveyTitle"));
        assertEquals("1024", variables.get("answerId"));
        assertEquals("芋艿", variables.get("userName"));
        assertEquals("研发部", variables.get("deptName"));
        assertEquals("2026-01-10 10:30:15", variables.get("submitTime"));
        assertEquals("120秒", variables.get("duration"));
        assertEquals("微信群", variables.get("channelName"));
        assertEquals("88.5", variables.get("totalScore"));
        assertEquals("优秀", variables.get("levelName"));
        assertEquals("已通过", variables.get("auditStatus"));
        assertEquals("A1B2C3", variables.get("checkInCode"));
        assertEquals("2026-01-11 09:00:00", variables.get("checkInTime"));
        // 断言：题目；未作答与已删除的为空串，换行统一且去掉控制字符
        assertEquals("男", variables.get("q_1"));
        assertEquals("第一行\n第二行", variables.get("q_2"));
        assertEquals("", variables.get("q_3"));
        assertEquals("", variables.get("q_old"));
    }

    @Test
    public void testBuildVariables_empty() {
        // 调用
        Map<String, String> variables = buildVariables(new SurveyAnswerRespVO().setId(1L), false);
        // 断言：没有值时为空串，不会输出 null
        for (String name : Arrays.asList("userName", "deptName", "submitTime", "duration", "channelName", "totalScore",
                "levelName", "checkInCode", "checkInTime", "q_1", "q_2", "q_3", "q_old")) {
            assertEquals("", variables.get(name), name);
        }
        assertEquals("无需审核", variables.get("auditStatus"));
    }

    @Test
    public void testBuildVariables_auditStatus() {
        // 调用，并断言
        assertEquals("待审核", buildVariables(buildAnswer().setAuditStatus(
                SurveyAnswerAuditStatusEnum.PENDING.getStatus()), false).get("auditStatus"));
        assertEquals("已拒绝", buildVariables(buildAnswer().setAuditStatus(
                SurveyAnswerAuditStatusEnum.REJECTED.getStatus()), false).get("auditStatus"));
    }

    @Test
    public void testRender_anonymous() throws IOException {
        // 准备参数
        XWPFDocument template = new XWPFDocument();
        addRuns(template.createParagraph(), "[{{answerId}}{{userName}}{{deptName}}{{channelName}}{{checkInCode}}{{checkInTime}}]"
                + "{{submitTime}} {{q_1}} {{totalScore}}");

        // 调用：即使答卷中带有身份信息，也不输出
        String text = renderText(toBytes(template), buildVariables(buildAnswer(), true));
        // 断言：提交时间只精确到天，答案正常输出
        assertEquals("[]2026-01-10 男 88.5", text.trim());
    }

    @Test
    public void testBuildSampleTemplate() throws IOException {
        // 准备参数：包含不可作答的文字说明
        SurveySchema schema = new SurveySchema().setQuestions(Arrays.asList(
                question("q_1", "radio", "<b>性别</b>"), question("q_2", "description", "说明"),
                question("q_3", "input_text", "建议")));

        // 调用：实名
        String text = extractText(new XWPFDocument(new ByteArrayInputStream(
                SurveyWordPrintUtils.buildSampleTemplate(schema, false))));
        // 断言
        for (String expected : Arrays.asList("{{surveyTitle}}", "{{answerId}}", "{{userName}}", "{{submitTime}}",
                "{{totalScore}}", "{{checkInCode}}", "1. 性别\t{{q_1}}", "2. 建议\t{{q_3}}")) {
            assertTrue(text.contains(expected), expected + "：" + text);
        }
        assertFalse(text.contains("{{q_2}}"));

        // 调用：匿名
        byte[] anonymousTemplate = SurveyWordPrintUtils.buildSampleTemplate(schema, true);
        String anonymousText = extractText(new XWPFDocument(new ByteArrayInputStream(anonymousTemplate)));
        // 断言：不含身份类占位符
        for (String name : Arrays.asList("answerId", "userName", "deptName", "channelName", "checkInCode", "checkInTime")) {
            assertFalse(anonymousText.contains(name), name);
        }
        assertTrue(anonymousText.contains("{{submitTime}}"));
        // 断言：示例模板可以直接用于套打
        assertFalse(renderText(anonymousTemplate, buildVariables(buildAnswer(), true)).contains("{{"));
    }

    // ========== 构造数据 ==========

    private static Map<String, String> buildVariables(SurveyAnswerRespVO answer, boolean anonymous) {
        SurveyDO survey = new SurveyDO().setTitle("<b>员工</b>报名表").setChannels(Collections.singletonList(
                new SurveyDO.Channel().setCode("wechat").setName("微信群")));
        Map<String, SurveyQuestion> questionMap = new LinkedHashMap<>();
        questionMap.put("q_1", question("q_1", "radio", "性别").setOptions(Collections.singletonList(
                new SurveyOption().setKey("m").setLabel("男"))));
        questionMap.put("q_2", question("q_2", "input_textarea", "建议"));
        questionMap.put("q_3", question("q_3", "input_text", "备注"));
        return SurveyWordPrintUtils.buildVariables(survey, answer, anonymous,
                Arrays.asList("q_1", "q_2", "q_3", "q_old"), questionMap);
    }

    private static SurveyAnswerRespVO buildAnswer() {
        Map<String, Object> answers = new HashMap<>();
        answers.put("q_1", Collections.singletonMap("keys", Collections.singletonList("m")));
        answers.put("q_2", "第一行\r\n第二\u0000行");
        return new SurveyAnswerRespVO().setId(1024L).setUserName("芋艿").setDeptName("研发部").setChannelCode("wechat")
                .setEndTime(LocalDateTime.of(2026, 1, 10, 10, 30, 15)).setDuration(120)
                .setTotalScore(new BigDecimal("88.50")).setLevelName("优秀")
                .setAuditStatus(SurveyAnswerAuditStatusEnum.APPROVED.getStatus())
                .setCheckInCode("A1B2C3").setCheckInTime(LocalDateTime.of(2026, 1, 11, 9, 0)).setAnswers(answers);
    }

    private static SurveyQuestion question(String key, String type, String title) {
        return new SurveyQuestion().setKey(key).setType(type).setTitle(title);
    }

    private static Map<String, String> variables(String... values) {
        Map<String, String> variables = new HashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            variables.put(values[i], values[i + 1]);
        }
        return variables;
    }

    private static void addRuns(XWPFParagraph paragraph, String... texts) {
        for (String text : texts) {
            paragraph.createRun().setText(text);
        }
    }

    private static byte[] toBytes(XWPFDocument document) throws IOException {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            document.write(output);
            return output.toByteArray();
        }
    }

    private static XWPFDocument render(byte[] template, Map<String, String> variables) throws IOException {
        return new XWPFDocument(new ByteArrayInputStream(SurveyWordPrintUtils.render(template, variables)));
    }

    private static String renderText(byte[] template, Map<String, String> variables) throws IOException {
        return extractText(render(template, variables));
    }

    private static String extractText(XWPFDocument document) throws IOException {
        try (XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
            return extractor.getText();
        }
    }

    private static String getText(XWPFParagraph paragraph, int index) {
        return paragraph.getRuns().get(index).text();
    }

}
