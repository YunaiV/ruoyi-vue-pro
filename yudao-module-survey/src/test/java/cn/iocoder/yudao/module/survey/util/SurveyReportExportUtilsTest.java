package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyEvaluationStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsOverviewRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsTrendRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyTextStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.statistics.SurveyStatCardEnum;
import cn.iocoder.yudao.module.survey.service.statistics.bo.SurveyStatisticsReportRespBO;
import org.apache.poi.util.Units;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFPicture;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyReportExportUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyReportExportUtilsTest {

    private static final LocalDateTime TIME = LocalDateTime.of(2026, 1, 10, 10, 30, 15);

    @Test
    public void testBuildDocx_overview() throws IOException {
        // 准备参数
        SurveyDO survey = new SurveyDO().setTitle("<p>满意度&amp;调查</p>").setDescription("<p>第一行</p>\n第二行");
        SurveyStatisticsReportRespBO report = buildReport();

        // 调用
        XWPFDocument document = buildDocument(survey, report, false, null);
        // 断言：报告头
        List<String> texts = getTexts(document);
        assertEquals("满意度&调查", texts.get(0));
        assertEquals("第一行", texts.get(1));
        assertEquals("第二行", texts.get(2));
        assertTrue(texts.get(3).matches("导出时间：\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}"), texts.get(3));
        // 断言：概览；没有图片时附趋势说明
        assertTable(document.getTables().get(0),
                Arrays.asList("有效答卷数", "累计浏览数", "完成率", "今日新增", "平均作答用时", "有效答卷占比"),
                Arrays.asList("8", "20", "40.0%", "1", "2 分 5 秒", "80.0%"));
        assertTrue(texts.contains("近 2 天共回收 8 份有效答卷，单日最多 5 份（2026-01-10）。"));
        // 断言：没有测评与题目时，章节连续编号
        assertTrue(texts.contains("一、回收概览"));
        assertTrue(texts.contains("二、分题统计"));
        assertTrue(texts.contains("暂无可统计的题目"));
        assertEquals(1, document.getTables().size());
    }

    @Test
    public void testBuildDocx_tableStyle() throws IOException {
        // 调用
        XWPFDocument document = buildDocument(buildSurvey(), buildReport(), false, null);
        // 断言：表头浅灰底加粗，数据行不加粗，细边框
        XWPFTable table = document.getTables().get(0);
        assertEquals("F2F2F2", table.getRow(0).getCell(0).getColor());
        assertTrue(table.getRow(0).getCell(0).getParagraphs().get(0).getRuns().get(0).isBold());
        assertNull(table.getRow(1).getCell(0).getColor());
        assertFalse(table.getRow(1).getCell(0).getParagraphs().get(0).getRuns().get(0).isBold());
        assertEquals(XWPFTable.XWPFBorderType.SINGLE, table.getInsideHBorderType());
        assertEquals(4, table.getInsideHBorderSize());
        assertEquals(60, table.getCellMarginTop());
        assertEquals(100, table.getCellMarginLeft());
    }

    @Test
    public void testBuildDocx_evaluation() throws IOException {
        // 准备参数
        SurveyEvaluationStatRespVO evaluation = new SurveyEvaluationStatRespVO().setCount(4L)
                .setAvg(new BigDecimal("76.50")).setMax(new BigDecimal("98")).setMin(new BigDecimal("32"))
                .setLevels(Collections.singletonList(
                        new SurveyEvaluationStatRespVO.Level("l_1", "优秀", 3L, new BigDecimal("0.75"))))
                .setDimensions(Collections.singletonList(new SurveyEvaluationStatRespVO.Dimension("d_1", "沟通能力",
                        new BigDecimal("15.2"), new BigDecimal("20"), new BigDecimal("76"))));
        SurveyStatisticsReportRespBO report = buildReport().setEvaluation(evaluation);

        // 调用
        XWPFDocument document = buildDocument(buildSurvey(), report, false,
                Collections.singletonMap(SurveyReportExportUtils.CHART_EVALUATION, buildPng(20, 10)));
        // 断言
        assertTrue(getTexts(document).contains("二、测评汇总"));
        assertTrue(getTexts(document).contains("三、分题统计"));
        assertTable(document.getTables().get(1), Arrays.asList("测评答卷数", "均分", "最高分", "最低分"),
                Arrays.asList("4", "76.5", "98", "32"));
        assertTable(document.getTables().get(2), Arrays.asList("等级", "人数", "占比"),
                Arrays.asList("优秀", "3", "75.0%"));
        assertTable(document.getTables().get(3), Arrays.asList("维度", "均分", "满分", "得分率"),
                Arrays.asList("沟通能力", "15.2", "20", "76.0%"));
        assertEquals(1, getPictures(document).size());
    }

    @Test
    public void testBuildDocx_evaluationEmpty() throws IOException {
        // 准备参数：开启了测评，但没有测评数据
        SurveyStatisticsReportRespBO report = buildReport().setEvaluation(new SurveyEvaluationStatRespVO().setCount(0L));

        // 调用
        XWPFDocument document = buildDocument(buildSurvey(), report, false, null);
        // 断言
        assertFalse(getTexts(document).contains("二、测评汇总"));
    }

    @Test
    public void testBuildDocx_choice() throws IOException {
        // 准备参数：单选题，以及已删除的级联题
        SurveyStatisticsReportRespBO report = buildReport().setQuestions(Arrays.asList(
                buildStat("q_1", "radio", SurveyStatCardEnum.CHOICE).setOptions(Arrays.asList(
                        buildOption("m", "男", 3L, "0.75"), buildOption("f", "女", 0L, "0"),
                        buildOption("x", "保密", 1L, "0.25").setRemoved(true))),
                buildStat("q_2", "cascader", SurveyStatCardEnum.CHOICE).setRemoved(true).setLevels(Arrays.asList(
                        Collections.singletonList(buildOption("a", "A 区", 1L, "1")),
                        Collections.singletonList(buildOption("a1", "A1 栋", 1L, "1"))))));

        // 调用
        XWPFDocument document = buildDocument(buildSurvey(), report, false, null);
        // 断言：小标题
        List<String> texts = getTexts(document);
        assertTrue(texts.contains("1. 题目 q_1（单选，有效作答 4 份）"), texts.toString());
        assertTrue(texts.stream().anyMatch(text -> text.startsWith("2. 题目 q_2（")
                && text.endsWith("，有效作答 4 份，已删除）")), texts.toString());
        // 断言：选项分布
        assertTable(document.getTables().get(1), Arrays.asList("选项", "数量", "占比"),
                Arrays.asList("男", "3", "75.0%"), Arrays.asList("女", "0", "0.0%"),
                Arrays.asList("保密（已删除）", "1", "25.0%"));
        // 断言：级联逐级输出
        assertTable(document.getTables().get(2), Arrays.asList("第 1 级选项", "数量", "占比"),
                Arrays.asList("A 区", "1", "100.0%"));
        assertTable(document.getTables().get(3), Arrays.asList("第 2 级选项", "数量", "占比"),
                Arrays.asList("A1 栋", "1", "100.0%"));
    }

    @Test
    public void testBuildDocx_hideEmpty() throws IOException {
        // 准备参数
        SurveyStatisticsReportRespBO report = buildReport().setQuestions(Collections.singletonList(
                buildStat("q_1", "radio", SurveyStatCardEnum.CHOICE).setOptions(Arrays.asList(
                        buildOption("m", "男", 3L, "0.75"), buildOption("f", "女", 0L, "0"),
                        buildOption("x", "保密", 1L, "0.25").setRemoved(true)))));

        // 调用
        XWPFDocument document = buildDocument(buildSurvey(), report, true, null);
        // 断言
        assertTable(document.getTables().get(1), Arrays.asList("选项", "数量", "占比"),
                Arrays.asList("男", "3", "75.0%"), Arrays.asList("保密（已删除）", "1", "25.0%"));
    }

    @Test
    public void testBuildDocx_scoreAndNumber() throws IOException {
        // 准备参数
        SurveyQuestionStatRespVO.Score score = new SurveyQuestionStatRespVO.Score().setAvg(new BigDecimal("8.25"))
                .setMedian(new BigDecimal("8.5")).setStdDev(new BigDecimal("1.48")).setNps(new BigDecimal("25"))
                .setPromoters(2L).setPassives(1L).setDetractors(1L).setDistributions(Arrays.asList(
                        buildScoreItem("9", 0L, "0"), buildScoreItem("10", 4L, "1")));
        SurveyStatisticsReportRespBO report = buildReport().setQuestions(Arrays.asList(
                buildStat("q_1", "nps", SurveyStatCardEnum.SCORE).setScore(score),
                buildStat("q_2", "input_number", SurveyStatCardEnum.NUMBER).setNumber(
                        new SurveyQuestionStatRespVO.NumberStat().setMin(new BigDecimal("20"))
                                .setMax(new BigDecimal("31.5")).setAvg(new BigDecimal("25.75")))));

        // 调用
        XWPFDocument document = buildDocument(buildSurvey(), report, true, null);
        // 断言：NPS 指标与分值分布
        assertTable(document.getTables().get(1),
                Arrays.asList("NPS", "推荐者", "中立者", "贬损者", "均分", "中位数", "标准差"),
                Arrays.asList("25", "2", "1", "1", "8.25", "8.5", "1.48"));
        assertTable(document.getTables().get(2), Arrays.asList("分值", "数量", "占比"),
                Arrays.asList("10 分", "4", "100.0%"));
        // 断言：数值，没有合计时展示占位
        assertTable(document.getTables().get(3), Arrays.asList("平均值", "最小值", "最大值", "合计"),
                Arrays.asList("25.75", "20", "31.5", "-"));
    }

    @Test
    public void testBuildDocx_matrixAndSort() throws IOException {
        // 准备参数：第二行没有「不满意」列
        SurveyQuestionStatRespVO.Matrix matrix = new SurveyQuestionStatRespVO.Matrix().setRows(Arrays.asList(
                buildMatrixRow("r1", "食堂", buildOption("c1", "满意", 1L, "0.5"), buildOption("c2", "不满意", 1L, "0.5"))
                        .setAvg(new BigDecimal("4.5")),
                buildMatrixRow("r2", "班车", buildOption("c1", "满意", 2L, "1"))));
        SurveyStatisticsReportRespBO report = buildReport().setQuestions(Arrays.asList(
                buildStat("q_1", "matrix_radio", SurveyStatCardEnum.MATRIX).setMatrix(matrix),
                buildStat("q_2", "sort", SurveyStatCardEnum.SORT).setSorts(Arrays.asList(
                        buildSort("a", "甲", "1.5", "2", 0L, 2L), buildSort("b", "乙", "2.5", "1", 2L, 0L))),
                buildStat("q_3", "proportion", SurveyStatCardEnum.SORT).setSorts(Collections.singletonList(
                        buildSort("a", "甲", "45", null)))));

        // 调用
        XWPFDocument document = buildDocument(buildSurvey(), report, false, null);
        // 断言：矩阵
        assertTable(document.getTables().get(1), Arrays.asList("行", "满意", "不满意", "作答数", "均分"),
                Arrays.asList("食堂", "1（50.0%）", "1（50.0%）", "2", "4.5"),
                Arrays.asList("班车", "2（100.0%）", "-", "2", "-"));
        // 断言：排序按综合得分从高到低
        assertTable(document.getTables().get(2), Arrays.asList("选项", "综合得分", "平均名次", "第 1 名", "第 2 名"),
                Arrays.asList("乙", "2.5", "1", "2", "0"), Arrays.asList("甲", "1.5", "2", "0", "2"));
        // 断言：比重
        assertTable(document.getTables().get(3), Arrays.asList("选项", "平均比重"), Arrays.asList("甲", "45"));
    }

    @Test
    public void testBuildDocx_matrixManyColumns() throws IOException {
        // 准备参数：9 列，其中 1 列没有人选
        SurveyQuestionStatRespVO.Option[] cells = new SurveyQuestionStatRespVO.Option[10];
        for (int i = 0; i < cells.length; i++) {
            cells[i] = buildOption("c" + i, "列" + i, i == 0 ? 0L : 1L, "0.1");
        }
        SurveyStatisticsReportRespBO report = buildReport().setQuestions(Collections.singletonList(
                buildStat("q_1", "matrix_radio", SurveyStatCardEnum.MATRIX).setMatrix(new SurveyQuestionStatRespVO.Matrix()
                        .setRows(Collections.singletonList(buildMatrixRow("r1", "食堂", cells))))));

        // 调用
        XWPFDocument document = buildDocument(buildSurvey(), report, true, null);
        // 断言：列过多时，逐个单元格纵向列出
        assertTable(document.getTables().get(1), Arrays.asList("行", "作答数"), Arrays.asList("食堂", "2"));
        List<List<String>> rows = getRows(document.getTables().get(2));
        assertEquals(Arrays.asList("行", "选项", "数量", "占比"), rows.get(0));
        assertEquals(Arrays.asList("食堂", "列1", "1", "10.0%"), rows.get(1));
        assertEquals(10, rows.size());
    }

    @Test
    public void testBuildDocx_text() throws IOException {
        // 准备参数
        SurveyStatisticsReportRespBO report = buildReport().setQuestions(Arrays.asList(
                buildStat("q_1", "input_text", SurveyStatCardEnum.LIST)
                        .setWords(Collections.singletonList(new SurveyQuestionStatRespVO.WordItem("增加座位", 5L)))
                        .setTexts(Collections.singletonList(new SurveyTextStatRespVO(1L, "希望增加座位", TIME))),
                buildStat("q_2", "input_text", SurveyStatCardEnum.LIST)));

        // 调用
        XWPFDocument document = buildDocument(buildSurvey(), report, false, null);
        // 断言
        assertTable(document.getTables().get(1), Arrays.asList("高频词", "出现次数"), Arrays.asList("增加座位", "5"));
        assertTable(document.getTables().get(2), Arrays.asList("最近的作答内容", "提交时间"),
                Arrays.asList("希望增加座位", "2026-01-10 10:30"));
        assertTrue(getTexts(document).contains("暂无作答内容"));
    }

    @Test
    public void testBuildDocx_textAnonymous() throws IOException {
        // 准备参数
        SurveyStatisticsReportRespBO report = buildReport().setQuestions(Collections.singletonList(
                buildStat("q_1", "input_text", SurveyStatCardEnum.LIST)
                        .setTexts(Collections.singletonList(new SurveyTextStatRespVO(null, "希望增加座位", TIME)))));
        report.getOverview().setAnonymous(true);

        // 调用
        XWPFDocument document = buildDocument(buildSurvey(), report, false, null);
        // 断言：提交时间只精确到天
        assertTable(document.getTables().get(1), Arrays.asList("最近的作答内容", "提交时间"),
                Arrays.asList("希望增加座位", "2026-01-10"));
    }

    @Test
    public void testBuildDocx_image() throws IOException {
        // 准备参数：趋势图较宽，题目图很高
        SurveyStatisticsReportRespBO report = buildReport().setQuestions(Collections.singletonList(
                buildStat("q_1", "radio", SurveyStatCardEnum.CHOICE)
                        .setOptions(Collections.singletonList(buildOption("m", "男", 4L, "1")))));
        Map<String, String> images = new HashMap<>();
        images.put(SurveyReportExportUtils.CHART_TREND, "data:image/png;base64," + buildPng(200, 100));
        images.put("q_1", buildPng(100, 400));

        // 调用
        XWPFDocument document = buildDocument(buildSurvey(), report, false, images);
        // 断言：内容与原图一致，有趋势图时不再附说明
        List<XWPFPicture> pictures = getPictures(document);
        assertEquals(2, pictures.size());
        assertArrayEquals(Base64.getDecoder().decode(buildPng(200, 100)), pictures.get(0).getPictureData().getData());
        assertTrue(getTexts(document).stream().noneMatch(text -> text.startsWith("近 2 天")));
        // 断言：宽 14.5 厘米，保持宽高比
        assertSize(pictures.get(0), 14.5, 7.25);
        // 断言：过高时按 21 厘米高整体缩小
        assertSize(pictures.get(1), 5.25, 21);
    }

    @Test
    public void testBuildDocx_imageInvalid() throws IOException {
        // 准备参数：不是 Base64、不是 PNG、只有文件头、宽度为 0、超过 2 MB
        byte[] png = Base64.getDecoder().decode(buildPng(10, 10));
        byte[] zeroWidth = png.clone();
        Arrays.fill(zeroWidth, 16, 20, (byte) 0);
        List<String> images = Arrays.asList("", "不是图片", "data:image/png;base64", encode("<svg></svg>".getBytes()),
                encode(Arrays.copyOf(png, 8)), encode(zeroWidth), encode(Arrays.copyOf(png, 2 * 1024 * 1024 + 1)));

        // 调用，并断言：忽略图片，正常生成文档
        for (String image : images) {
            XWPFDocument document = buildDocument(buildSurvey(), buildReport(), false,
                    Collections.singletonMap(SurveyReportExportUtils.CHART_TREND, image));
            assertTrue(document.getAllPictures().isEmpty());
            assertTrue(getTexts(document).stream().anyMatch(text -> text.startsWith("近 2 天")));
        }
    }

    private static XWPFDocument buildDocument(SurveyDO survey, SurveyStatisticsReportRespBO report, boolean hideEmpty,
                                              Map<String, String> images) throws IOException {
        byte[] content = SurveyReportExportUtils.buildDocx(survey, report, hideEmpty, images);
        return new XWPFDocument(new ByteArrayInputStream(content));
    }

    private static SurveyDO buildSurvey() {
        return new SurveyDO().setTitle("满意度调查");
    }

    private static SurveyStatisticsReportRespBO buildReport() {
        SurveyStatisticsOverviewRespVO overview = new SurveyStatisticsOverviewRespVO().setAnonymous(false)
                .setAnswerCount(8L).setInvalidCount(1L).setScreenedCount(1L).setTodayCount(1L).setViewCount(20L)
                .setRecoveryRate(new BigDecimal("0.4")).setAvgDuration(new BigDecimal("125"));
        return new SurveyStatisticsReportRespBO().setOverview(overview).setQuestions(Collections.emptyList())
                .setTrends(Arrays.asList(new SurveyStatisticsTrendRespVO(TIME.minusDays(1), 3L),
                        new SurveyStatisticsTrendRespVO(TIME, 5L)));
    }

    private static SurveyQuestionStatRespVO buildStat(String questionKey, String type, SurveyStatCardEnum card) {
        return new SurveyQuestionStatRespVO().setQuestionKey(questionKey).setTitle("题目 " + questionKey).setType(type)
                .setCard(card.name()).setAnswerCount(4L).setMultiple(false).setRemoved(false);
    }

    private static SurveyQuestionStatRespVO.Option buildOption(String key, String label, Long count, String rate) {
        return new SurveyQuestionStatRespVO.Option().setKey(key).setLabel(label).setCount(count)
                .setRate(new BigDecimal(rate)).setRemoved(false);
    }

    private static SurveyQuestionStatRespVO.ScoreItem buildScoreItem(String value, Long count, String rate) {
        return new SurveyQuestionStatRespVO.ScoreItem().setValue(new BigDecimal(value)).setCount(count)
                .setRate(new BigDecimal(rate));
    }

    private static SurveyQuestionStatRespVO.MatrixRow buildMatrixRow(String key, String label,
                                                                     SurveyQuestionStatRespVO.Option... cells) {
        return new SurveyQuestionStatRespVO.MatrixRow().setKey(key).setLabel(label).setAnswerCount(2L)
                .setCells(Arrays.asList(cells)).setRemoved(false);
    }

    private static SurveyQuestionStatRespVO.Sort buildSort(String key, String label, String score, String avgRank,
                                                           Long... ranks) {
        return new SurveyQuestionStatRespVO.Sort().setKey(key).setLabel(label).setScore(new BigDecimal(score))
                .setAvgRank(avgRank != null ? new BigDecimal(avgRank) : null).setRanks(Arrays.asList(ranks))
                .setRemoved(false);
    }

    /**
     * 生成真实的 PNG 图片，返回 Base64
     */
    private static String buildPng(int width, int height) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", output);
        return encode(output.toByteArray());
    }

    private static String encode(byte[] content) {
        return Base64.getEncoder().encodeToString(content);
    }

    private static List<String> getTexts(XWPFDocument document) {
        return convertList(document.getParagraphs(), XWPFParagraph::getText);
    }

    private static List<XWPFPicture> getPictures(XWPFDocument document) {
        List<XWPFPicture> pictures = new ArrayList<>();
        document.getParagraphs().forEach(paragraph -> paragraph.getRuns().forEach(run ->
                pictures.addAll(run.getEmbeddedPictures())));
        return pictures;
    }

    private static List<List<String>> getRows(XWPFTable table) {
        return convertList(table.getRows(), SurveyReportExportUtilsTest::getCells);
    }

    private static List<String> getCells(XWPFTableRow row) {
        return convertList(row.getTableCells(), cell -> cell.getText());
    }

    /**
     * 断言表格的全部内容，首行为表头
     */
    @SafeVarargs
    private static void assertTable(XWPFTable table, List<String>... expected) {
        assertEquals(CollUtil.newArrayList(expected), getRows(table));
    }

    /**
     * 断言图片的展示尺寸，单位：厘米
     */
    private static void assertSize(XWPFPicture picture, double width, double height) {
        assertEquals(width, picture.getWidth() * Units.EMU_PER_POINT / Units.EMU_PER_CENTIMETER, 0.01);
        assertEquals(height, picture.getDepth() * Units.EMU_PER_POINT / Units.EMU_PER_CENTIMETER, 0.01);
    }

}
