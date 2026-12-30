package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyEvaluationStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsOverviewRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsTrendRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyTextStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.statistics.SurveyStatCardEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.service.statistics.bo.SurveyStatisticsReportRespBO;
import lombok.SneakyThrows;
import lombok.experimental.UtilityClass;
import org.apache.poi.common.usermodel.PictureType;
import org.apache.poi.util.Units;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.TableRowAlign;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTFonts;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageMar;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

/**
 * 统计报告导出工具类：生成 Word 文档
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyReportExportUtils {

    /**
     * 回收趋势图的 Key
     */
    public static final String CHART_TREND = "$trend";
    /**
     * 测评汇总图的 Key
     */
    public static final String CHART_EVALUATION = "$evaluation";

    /**
     * 单张图片的最大字节数，超出时忽略
     */
    private static final int IMAGE_MAX_SIZE = 2 * 1024 * 1024;
    /**
     * PNG 的文件头
     */
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    /**
     * PNG 首个数据块的类型，紧跟其后的是宽与高
     */
    private static final byte[] PNG_HEADER_CHUNK = {'I', 'H', 'D', 'R'};
    /**
     * PNG 首个数据块类型的位置
     */
    private static final int PNG_HEADER_CHUNK_INDEX = 12;
    /**
     * PNG 宽度的位置，占 4 字节，之后 4 字节为高度
     */
    private static final int PNG_WIDTH_INDEX = 16;
    /**
     * PNG 首个数据块的结束位置
     */
    private static final int PNG_HEADER_END_INDEX = 33;
    /**
     * 图片的宽度，单位：厘米
     */
    private static final double IMAGE_WIDTH = 14.5;
    /**
     * 图片的最大高度，单位：厘米；超出时整体缩小，避免超出一页
     */
    private static final double IMAGE_MAX_HEIGHT = 21;

    /**
     * A4 纸的宽度，单位：1/20 磅
     */
    private static final long PAGE_WIDTH = 11906;
    /**
     * A4 纸的高度，单位：1/20 磅
     */
    private static final long PAGE_HEIGHT = 16838;
    /**
     * 上下页边距，单位：1/20 磅
     */
    private static final long PAGE_VERTICAL_MARGIN = 1440;
    /**
     * 左右页边距，单位：1/20 磅
     */
    private static final long PAGE_HORIZONTAL_MARGIN = 1800;

    /**
     * 正文字体
     */
    private static final String FONT_FAMILY = "微软雅黑";
    /**
     * 正文字号，单位：磅
     */
    private static final int FONT_SIZE = 10;
    /**
     * 表格边框颜色
     */
    private static final String BORDER_COLOR = "BFBFBF";
    /**
     * 表格边框宽度，单位：1/8 磅
     */
    private static final int BORDER_SIZE = 4;
    /**
     * 表头底色
     */
    private static final String HEADER_COLOR = "F2F2F2";
    /**
     * 单元格上下内边距，单位：1/20 磅
     */
    private static final int CELL_VERTICAL_MARGIN = 60;
    /**
     * 单元格左右内边距，单位：1/20 磅
     */
    private static final int CELL_HORIZONTAL_MARGIN = 100;

    /**
     * 矩阵、排序横向展开的最大列数，超出时改为纵向列出或省略，避免列宽过窄
     */
    private static final int EXPAND_MAX_COLUMN_COUNT = 8;
    /**
     * 每道题最多输出的高频词个数
     */
    private static final int WORD_MAX_COUNT = 20;
    /**
     * 单条作答内容的最大字符数
     */
    private static final int TEXT_MAX_LENGTH = 500;
    /**
     * 没有数据的占位
     */
    private static final String EMPTY_VALUE = "-";

    /**
     * 生成 Word 统计报告
     *
     * @param survey 问卷
     * @param report 统计数据
     * @param hideEmpty 是否隐藏没有人选的选项
     * @param chartImages 图表图片，Key 为 {@link #CHART_TREND}、{@link #CHART_EVALUATION} 或题目 Key，
     *                    Value 为 PNG 的 Data URL 或 Base64；可为空，不合法的图片会被忽略
     * @return docx 文件内容
     */
    @SneakyThrows
    public static byte[] buildDocx(SurveyDO survey, SurveyStatisticsReportRespBO report, boolean hideEmpty,
                                   Map<String, String> chartImages) {
        Map<String, String> images = chartImages != null ? chartImages : Collections.emptyMap();
        try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            // 1. 页面与报告头
            initDocument(document);
            addReportHeader(document, survey);

            // 2.1 回收概览
            addSectionTitle(document, "一、回收概览");
            addOverview(document, report, images.get(CHART_TREND));
            // 2.2 测评汇总；没有测评数据时不输出
            SurveyEvaluationStatRespVO evaluation = report.getEvaluation();
            boolean hasEvaluation = evaluation != null && evaluation.getCount() > 0;
            if (hasEvaluation) {
                addSectionTitle(document, "二、测评汇总");
                addEvaluation(document, evaluation, images.get(CHART_EVALUATION));
            }
            // 2.3 分题统计
            addSectionTitle(document, hasEvaluation ? "三、分题统计" : "二、分题统计");
            addQuestions(document, report, hideEmpty, images);

            // 3. 输出
            document.write(output);
            return output.toByteArray();
        }
    }

    // ========== 报告内容 ==========

    /**
     * 输出报告头：标题、说明与导出时间
     */
    private static void addReportHeader(XWPFDocument document, SurveyDO survey) {
        // 1. 标题
        XWPFParagraph title = document.createParagraph();
        title.setAlignment(ParagraphAlignment.CENTER);
        title.setSpacingAfter(200);
        addRun(title, SurveyAnswerUtils.toSingleLineText(survey.getTitle()), 22, true);

        // 2. 说明，保留换行
        String description = SurveyTextUtils.toPlainText(survey.getDescription());
        if (StrUtil.isNotEmpty(description)) {
            StrUtil.split(description, '\n').forEach(line -> addText(document, StrUtil.trim(line)));
        }

        // 3. 导出时间
        XWPFParagraph exportTime = document.createParagraph();
        exportTime.setAlignment(ParagraphAlignment.CENTER);
        addRun(exportTime, "导出时间：" + LocalDateTimeUtil.formatNormal(LocalDateTime.now()), FONT_SIZE, false);
    }

    /**
     * 输出回收概览与近期趋势
     */
    private static void addOverview(XWPFDocument document, SurveyStatisticsReportRespBO report, String trendImage) {
        // 1. 概览
        SurveyStatisticsOverviewRespVO overview = report.getOverview();
        long totalCount = overview.getAnswerCount() + overview.getInvalidCount() + overview.getScreenedCount();
        Map<String, String> metrics = new LinkedHashMap<>();
        metrics.put("有效答卷数", String.valueOf(overview.getAnswerCount()));
        metrics.put("累计浏览数", String.valueOf(overview.getViewCount()));
        metrics.put("完成率", formatRate(overview.getRecoveryRate()));
        metrics.put("今日新增", String.valueOf(overview.getTodayCount()));
        metrics.put("平均作答用时", formatDuration(overview.getAvgDuration()));
        metrics.put("有效答卷占比", totalCount > 0
                ? formatRate(SurveyStatUtils.rate(overview.getAnswerCount(), totalCount)) : EMPTY_VALUE);
        addMetricTable(document, metrics);

        // 2. 趋势；没有图片时输出简要说明
        if (!addImage(document, trendImage) && CollUtil.isNotEmpty(report.getTrends())) {
            addText(document, buildTrendSummary(report.getTrends()));
        }
    }

    /**
     * 构建趋势的简要说明
     */
    private static String buildTrendSummary(List<SurveyStatisticsTrendRespVO> trends) {
        long count = trends.stream().mapToLong(SurveyStatisticsTrendRespVO::getCount).sum();
        String summary = StrUtil.format("近 {} 天共回收 {} 份有效答卷", trends.size(), count);
        if (count == 0) {
            return summary + "。";
        }
        SurveyStatisticsTrendRespVO max = Collections.max(trends,
                Comparator.comparing(SurveyStatisticsTrendRespVO::getCount));
        return StrUtil.format("{}，单日最多 {} 份（{}）。", summary, max.getCount(),
                LocalDateTimeUtil.format(max.getTime(), DatePattern.NORM_DATE_PATTERN));
    }

    /**
     * 输出测评汇总：得分、等级分布与维度均分
     */
    private static void addEvaluation(XWPFDocument document, SurveyEvaluationStatRespVO evaluation, String image) {
        // 1. 得分
        Map<String, String> metrics = new LinkedHashMap<>();
        metrics.put("测评答卷数", String.valueOf(evaluation.getCount()));
        metrics.put("均分", formatNumber(evaluation.getAvg()));
        metrics.put("最高分", formatNumber(evaluation.getMax()));
        metrics.put("最低分", formatNumber(evaluation.getMin()));
        addMetricTable(document, metrics);

        // 2. 等级分布与维度均分；没有设置时不输出
        if (CollUtil.isNotEmpty(evaluation.getLevels())) {
            addTable(document, Arrays.asList("等级", "人数", "占比"), convertList(evaluation.getLevels(), level ->
                    Arrays.asList(level.getName(), String.valueOf(level.getCount()), formatRate(level.getRate()))));
        }
        if (CollUtil.isNotEmpty(evaluation.getDimensions())) {
            addTable(document, Arrays.asList("维度", "均分", "满分", "得分率"),
                    convertList(evaluation.getDimensions(), dimension -> Arrays.asList(dimension.getName(),
                            formatNumber(dimension.getAvgScore()), formatNumber(dimension.getMaxScore()),
                            formatPercent(dimension.getAvgRate()))));
        }

        // 3. 图片
        addImage(document, image);
    }

    /**
     * 按题目顺序输出分题统计
     */
    private static void addQuestions(XWPFDocument document, SurveyStatisticsReportRespBO report, boolean hideEmpty,
                                     Map<String, String> images) {
        if (CollUtil.isEmpty(report.getQuestions())) {
            addText(document, "暂无可统计的题目");
            return;
        }
        boolean anonymous = Boolean.TRUE.equals(report.getOverview().getAnonymous());
        int number = 1;
        for (SurveyQuestionStatRespVO stat : report.getQuestions()) {
            addQuestionTitle(document, stat, number++);
            addImage(document, images.get(stat.getQuestionKey()));
            addQuestionTables(document, stat, hideEmpty, anonymous);
        }
    }

    /**
     * 输出题目小标题
     */
    private static void addQuestionTitle(XWPFDocument document, SurveyQuestionStatRespVO stat, int number) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(stat.getType());
        XWPFParagraph paragraph = document.createParagraph();
        paragraph.setSpacingBefore(240);
        paragraph.setSpacingAfter(100);
        paragraph.setKeepNext(true);
        addRun(paragraph, StrUtil.format("{}. {}（{}，有效作答 {} 份{}）", number, stat.getTitle(),
                type != null ? type.getName() : stat.getType(), stat.getAnswerCount(),
                Boolean.TRUE.equals(stat.getRemoved()) ? "，已删除" : ""), 11, true);
    }

    /**
     * 按统计卡片类型输出表格
     */
    private static void addQuestionTables(XWPFDocument document, SurveyQuestionStatRespVO stat, boolean hideEmpty,
                                          boolean anonymous) {
        switch (SurveyStatCardEnum.valueOf(stat.getCard())) {
            case CHOICE:
                addChoiceTables(document, stat, hideEmpty);
                break;
            case MATRIX:
                addMatrixTable(document, stat, hideEmpty);
                break;
            case SCORE:
                addScoreTables(document, stat, hideEmpty);
                break;
            case NUMBER:
                addNumberTable(document, stat);
                break;
            case SORT:
                addSortTable(document, stat);
                break;
            case LIST:
                addTextTables(document, stat, anonymous);
                break;
        }
    }

    /**
     * 输出选项分布；级联题逐级输出
     */
    private static void addChoiceTables(XWPFDocument document, SurveyQuestionStatRespVO stat, boolean hideEmpty) {
        if (stat.getLevels() == null) {
            addOptionTable(document, "选项", stat.getOptions(), hideEmpty);
            return;
        }
        for (int i = 0; i < stat.getLevels().size(); i++) {
            addOptionTable(document, "第 " + (i + 1) + " 级选项", stat.getLevels().get(i), hideEmpty);
        }
    }

    /**
     * 输出一组选项的数量与占比
     */
    private static void addOptionTable(XWPFDocument document, String name,
                                       List<SurveyQuestionStatRespVO.Option> options, boolean hideEmpty) {
        addTable(document, Arrays.asList(name, "数量", "占比"), convertList(options, option ->
                        Arrays.asList(formatLabel(option.getLabel(), option.getRemoved()),
                                String.valueOf(option.getCount()), formatRate(option.getRate())),
                option -> !hideEmpty || option.getCount() > 0));
    }

    /**
     * 输出评分的指标与分值分布
     */
    private static void addScoreTables(XWPFDocument document, SurveyQuestionStatRespVO stat, boolean hideEmpty) {
        // 1. 指标
        SurveyQuestionStatRespVO.Score score = stat.getScore();
        if (score == null) {
            addText(document, "暂无数据");
            return;
        }
        Map<String, String> metrics = new LinkedHashMap<>();
        if (SurveyQuestionTypeEnum.NPS.getType().equals(stat.getType())) {
            metrics.put("NPS", formatNumber(score.getNps()));
            metrics.put("推荐者", formatCount(score.getPromoters()));
            metrics.put("中立者", formatCount(score.getPassives()));
            metrics.put("贬损者", formatCount(score.getDetractors()));
        }
        metrics.put("均分", formatNumber(score.getAvg()));
        metrics.put("中位数", formatNumber(score.getMedian()));
        metrics.put("标准差", formatNumber(score.getStdDev()));
        addMetricTable(document, metrics);

        // 2. 分值分布
        addTable(document, Arrays.asList("分值", "数量", "占比"), convertList(score.getDistributions(), item ->
                        Arrays.asList(formatNumber(item.getValue()) + " 分", String.valueOf(item.getCount()),
                                formatRate(item.getRate())),
                item -> !hideEmpty || item.getCount() > 0));
    }

    /**
     * 输出数值指标
     */
    private static void addNumberTable(XWPFDocument document, SurveyQuestionStatRespVO stat) {
        SurveyQuestionStatRespVO.NumberStat number = stat.getNumber();
        if (number == null) {
            addText(document, "暂无数据");
            return;
        }
        Map<String, String> metrics = new LinkedHashMap<>();
        metrics.put("平均值", formatNumber(number.getAvg()));
        metrics.put("最小值", formatNumber(number.getMin()));
        metrics.put("最大值", formatNumber(number.getMax()));
        metrics.put("合计", formatNumber(number.getSum()));
        addMetricTable(document, metrics);
    }

    /**
     * 输出矩阵分布；列过多时，改为逐个单元格纵向列出
     */
    private static void addMatrixTable(XWPFDocument document, SurveyQuestionStatRespVO stat, boolean hideEmpty) {
        // 1. 获得各行出现过的列；矩阵下拉各列的选项可能不同，取并集
        List<SurveyQuestionStatRespVO.MatrixRow> rows = stat.getMatrix() != null
                ? CollUtil.emptyIfNull(stat.getMatrix().getRows()) : Collections.emptyList();
        Map<String, String> columns = new LinkedHashMap<>();
        for (SurveyQuestionStatRespVO.MatrixRow row : rows) {
            for (SurveyQuestionStatRespVO.Option cell : CollUtil.emptyIfNull(row.getCells())) {
                if (!hideEmpty || cell.getCount() > 0) {
                    columns.putIfAbsent(cell.getKey(), formatLabel(cell.getLabel(), cell.getRemoved()));
                }
            }
        }
        boolean hasAvg = CollUtil.contains(rows, row -> row.getAvg() != null);
        boolean expand = columns.size() <= EXPAND_MAX_COLUMN_COUNT;

        // 2. 输出各行的作答人数、均分，横向展开时包含各列
        List<String> headers = CollUtil.newArrayList("行");
        if (expand) {
            headers.addAll(columns.values());
        }
        headers.add("作答数");
        if (hasAvg) {
            headers.add("均分");
        }
        addTable(document, headers, convertList(rows, row -> {
            List<String> values = CollUtil.newArrayList(formatLabel(row.getLabel(), row.getRemoved()));
            if (expand) {
                columns.keySet().forEach(columnKey -> values.add(formatMatrixCell(row, columnKey)));
            }
            values.add(formatCount(row.getAnswerCount()));
            if (hasAvg) {
                values.add(formatNumber(row.getAvg()));
            }
            return values;
        }));

        // 3. 列过多时，纵向列出各单元格
        if (!expand) {
            addMatrixCellTable(document, rows, hideEmpty);
        }
    }

    /**
     * 纵向输出矩阵的各单元格
     */
    private static void addMatrixCellTable(XWPFDocument document, List<SurveyQuestionStatRespVO.MatrixRow> rows,
                                           boolean hideEmpty) {
        List<List<String>> values = new ArrayList<>();
        for (SurveyQuestionStatRespVO.MatrixRow row : rows) {
            for (SurveyQuestionStatRespVO.Option cell : CollUtil.emptyIfNull(row.getCells())) {
                if (!hideEmpty || cell.getCount() > 0) {
                    values.add(Arrays.asList(formatLabel(row.getLabel(), row.getRemoved()),
                            formatLabel(cell.getLabel(), cell.getRemoved()), String.valueOf(cell.getCount()),
                            formatRate(cell.getRate())));
                }
            }
        }
        addTable(document, Arrays.asList("行", "选项", "数量", "占比"), values);
    }

    /**
     * 格式化矩阵单元格为「数量（占比）」；该行没有这一列时返回占位
     */
    private static String formatMatrixCell(SurveyQuestionStatRespVO.MatrixRow row, String columnKey) {
        SurveyQuestionStatRespVO.Option cell = CollUtil.findOne(CollUtil.emptyIfNull(row.getCells()),
                item -> columnKey.equals(item.getKey()));
        return cell != null ? cell.getCount() + "（" + formatRate(cell.getRate()) + "）" : EMPTY_VALUE;
    }

    /**
     * 输出排序与比重，按综合得分从高到低排列
     */
    private static void addSortTable(XWPFDocument document, SurveyQuestionStatRespVO stat) {
        List<SurveyQuestionStatRespVO.Sort> sorts = new ArrayList<>(CollUtil.emptyIfNull(stat.getSorts()));
        sorts.sort(Comparator.comparing(SurveyQuestionStatRespVO.Sort::getScore,
                Comparator.nullsFirst(Comparator.naturalOrder())).reversed());
        // 情况一：比重题
        if (SurveyQuestionTypeEnum.PROPORTION.getType().equals(stat.getType())) {
            addTable(document, Arrays.asList("选项", "平均比重"), convertList(sorts, sort ->
                    Arrays.asList(formatLabel(sort.getLabel(), sort.getRemoved()), formatNumber(sort.getScore()))));
            return;
        }

        // 情况二：排序题；名次过多时，只保留平均名次
        int rankCount = sorts.stream().mapToInt(sort -> CollUtil.size(sort.getRanks())).max().orElse(0);
        int showRankCount = rankCount <= EXPAND_MAX_COLUMN_COUNT ? rankCount : 0;
        List<String> headers = CollUtil.newArrayList("选项", "综合得分", "平均名次");
        for (int i = 1; i <= showRankCount; i++) {
            headers.add("第 " + i + " 名");
        }
        addTable(document, headers, convertList(sorts, sort -> {
            List<String> values = CollUtil.newArrayList(formatLabel(sort.getLabel(), sort.getRemoved()),
                    formatNumber(sort.getScore()), formatNumber(sort.getAvgRank()));
            for (int i = 0; i < showRankCount; i++) {
                values.add(String.valueOf(i < CollUtil.size(sort.getRanks()) ? sort.getRanks().get(i) : 0L));
            }
            return values;
        }));
    }

    /**
     * 输出高频词与最近的作答内容
     */
    private static void addTextTables(XWPFDocument document, SurveyQuestionStatRespVO stat, boolean anonymous) {
        // 1. 高频词
        List<SurveyQuestionStatRespVO.WordItem> words = CollUtil.sub(stat.getWords(), 0, WORD_MAX_COUNT);
        if (CollUtil.isNotEmpty(words)) {
            addTable(document, Arrays.asList("高频词", "出现次数"), convertList(words, word ->
                    Arrays.asList(word.getWord(), String.valueOf(word.getCount()))));
        }

        // 2. 最近的作答内容；匿名时提交时间只精确到天
        List<SurveyTextStatRespVO> texts = filterList(stat.getTexts(), text -> StrUtil.isNotBlank(text.getValue()));
        if (CollUtil.isEmpty(texts)) {
            addText(document, "暂无作答内容");
            return;
        }
        String timePattern = anonymous ? DatePattern.NORM_DATE_PATTERN : DatePattern.NORM_DATETIME_MINUTE_PATTERN;
        addTable(document, Arrays.asList("最近的作答内容", "提交时间"), convertList(texts, text ->
                Arrays.asList(SurveyTextUtils.truncate(text.getValue(), TEXT_MAX_LENGTH),
                        LocalDateTimeUtil.format(text.getEndTime(), timePattern))));
    }

    // ========== 文档元素 ==========

    /**
     * 设置 A4 页面与默认字体
     */
    private static void initDocument(XWPFDocument document) {
        // 1. 页面
        CTSectPr section = document.getDocument().getBody().addNewSectPr();
        CTPageSz pageSize = section.addNewPgSz();
        pageSize.setW(BigInteger.valueOf(PAGE_WIDTH));
        pageSize.setH(BigInteger.valueOf(PAGE_HEIGHT));
        CTPageMar pageMargin = section.addNewPgMar();
        pageMargin.setTop(BigInteger.valueOf(PAGE_VERTICAL_MARGIN));
        pageMargin.setBottom(BigInteger.valueOf(PAGE_VERTICAL_MARGIN));
        pageMargin.setLeft(BigInteger.valueOf(PAGE_HORIZONTAL_MARGIN));
        pageMargin.setRight(BigInteger.valueOf(PAGE_HORIZONTAL_MARGIN));

        // 2. 默认字体
        CTFonts fonts = CTFonts.Factory.newInstance();
        fonts.setAscii(FONT_FAMILY);
        fonts.setHAnsi(FONT_FAMILY);
        fonts.setEastAsia(FONT_FAMILY);
        document.createStyles().setDefaultFonts(fonts);
    }

    /**
     * 输出章节标题
     */
    private static void addSectionTitle(XWPFDocument document, String title) {
        XWPFParagraph paragraph = document.createParagraph();
        paragraph.setSpacingBefore(360);
        paragraph.setSpacingAfter(160);
        paragraph.setKeepNext(true);
        addRun(paragraph, title, 15, true);
    }

    /**
     * 输出一段正文
     */
    private static void addText(XWPFDocument document, String text) {
        XWPFParagraph paragraph = document.createParagraph();
        paragraph.setSpacingAfter(100);
        addRun(paragraph, text, FONT_SIZE, false);
    }

    /**
     * 向段落追加文字
     */
    private static void addRun(XWPFParagraph paragraph, String text, int fontSize, boolean bold) {
        XWPFRun run = paragraph.createRun();
        run.setFontSize(fontSize);
        run.setBold(bold);
        run.setText(StrUtil.nullToEmpty(text));
    }

    /**
     * 输出指标表格：首行为指标名，次行为取值
     */
    private static void addMetricTable(XWPFDocument document, Map<String, String> metrics) {
        addTable(document, new ArrayList<>(metrics.keySet()),
                Collections.singletonList(new ArrayList<>(metrics.values())));
    }

    /**
     * 输出表格；没有数据行时，改为输出提示
     */
    private static void addTable(XWPFDocument document, List<String> headers, List<List<String>> rows) {
        if (CollUtil.isEmpty(rows)) {
            addText(document, "暂无数据");
            return;
        }
        // 1. 创建表格
        XWPFTable table = document.createTable(rows.size() + 1, headers.size());
        table.setWidth("100%");
        table.setTableAlignment(TableRowAlign.CENTER);
        table.setCellMargins(CELL_VERTICAL_MARGIN, CELL_HORIZONTAL_MARGIN, CELL_VERTICAL_MARGIN, CELL_HORIZONTAL_MARGIN);
        setTableBorder(table);

        // 2.1 填充表头，跨页时重复
        XWPFTableRow headerRow = table.getRow(0);
        headerRow.setRepeatHeader(true);
        fillTableRow(headerRow, headers, true);
        // 2.2 填充数据
        for (int i = 0; i < rows.size(); i++) {
            fillTableRow(table.getRow(i + 1), rows.get(i), false);
        }

        // 3. 输出空段落，避免相邻的表格合并
        document.createParagraph().setSpacingAfter(0);
    }

    /**
     * 设置表格的细边框
     */
    private static void setTableBorder(XWPFTable table) {
        table.setTopBorder(XWPFTable.XWPFBorderType.SINGLE, BORDER_SIZE, 0, BORDER_COLOR);
        table.setBottomBorder(XWPFTable.XWPFBorderType.SINGLE, BORDER_SIZE, 0, BORDER_COLOR);
        table.setLeftBorder(XWPFTable.XWPFBorderType.SINGLE, BORDER_SIZE, 0, BORDER_COLOR);
        table.setRightBorder(XWPFTable.XWPFBorderType.SINGLE, BORDER_SIZE, 0, BORDER_COLOR);
        table.setInsideHBorder(XWPFTable.XWPFBorderType.SINGLE, BORDER_SIZE, 0, BORDER_COLOR);
        table.setInsideVBorder(XWPFTable.XWPFBorderType.SINGLE, BORDER_SIZE, 0, BORDER_COLOR);
    }

    /**
     * 填充一行单元格；表头加粗并设置底色
     */
    private static void fillTableRow(XWPFTableRow row, List<String> values, boolean header) {
        row.setCantSplitRow(true);
        for (int i = 0; i < values.size(); i++) {
            XWPFTableCell cell = row.getCell(i);
            cell.setVerticalAlignment(XWPFTableCell.XWPFVertAlign.CENTER);
            if (header) {
                cell.setColor(HEADER_COLOR);
            }
            addRun(cell.getParagraphArray(0), values.get(i), FONT_SIZE, header);
        }
    }

    /**
     * 按原始宽高比输出 PNG 图片
     *
     * @param document 文档
     * @param image PNG 的 Data URL 或 Base64，可为空
     * @return 是否已输出；没有图片或图片不合法时返回 false
     */
    @SneakyThrows
    private static boolean addImage(XWPFDocument document, String image) {
        // 1. 解析图片与宽高
        byte[] content = decodePng(image);
        if (content == null) {
            return false;
        }
        ByteBuffer buffer = ByteBuffer.wrap(content);
        int pixelWidth = buffer.getInt(PNG_WIDTH_INDEX);
        int pixelHeight = buffer.getInt(PNG_WIDTH_INDEX + Integer.BYTES);
        if (pixelWidth <= 0 || pixelHeight <= 0) {
            return false;
        }

        // 2. 计算展示尺寸，高度超出一页时整体缩小
        double ratio = (double) pixelHeight / pixelWidth;
        double width = Math.min(IMAGE_WIDTH, IMAGE_MAX_HEIGHT / ratio);
        int widthEmu = Math.max(1, (int) Math.round(width * Units.EMU_PER_CENTIMETER));
        int heightEmu = Math.max(1, (int) Math.round(width * ratio * Units.EMU_PER_CENTIMETER));

        // 3. 输出
        XWPFParagraph paragraph = document.createParagraph();
        paragraph.setAlignment(ParagraphAlignment.CENTER);
        paragraph.setSpacingAfter(100);
        try (ByteArrayInputStream input = new ByteArrayInputStream(content)) {
            paragraph.createRun().addPicture(input, PictureType.PNG, "chart.png", widthEmu, heightEmu);
        }
        return true;
    }

    /**
     * 解码 PNG 图片
     *
     * @param image PNG 的 Data URL 或 Base64，可为空
     * @return 图片内容；为空、过大、不是 Base64 或不是 PNG 时返回 null
     */
    private static byte[] decodePng(String image) {
        if (StrUtil.isEmpty(image)) {
            return null;
        }
        // 1. 解码；先按 Base64 的长度判断大小，避免解码过大的内容
        String base64 = image.startsWith("data:") ? StrUtil.subAfter(image, ',', false) : image;
        if (base64.length() / 4 * 3 > IMAGE_MAX_SIZE + 2) {
            return null;
        }
        byte[] content;
        try {
            content = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException ex) {
            return null;
        }

        // 2. 校验大小、文件头与首个数据块
        if (content.length > IMAGE_MAX_SIZE || content.length < PNG_HEADER_END_INDEX) {
            return null;
        }
        boolean valid = Arrays.equals(PNG_SIGNATURE, Arrays.copyOf(content, PNG_SIGNATURE.length))
                && Arrays.equals(PNG_HEADER_CHUNK, Arrays.copyOfRange(content, PNG_HEADER_CHUNK_INDEX, PNG_WIDTH_INDEX));
        return valid ? content : null;
    }

    // ========== 格式化 ==========

    /**
     * 格式化选项名、行名，已删除时标注
     */
    private static String formatLabel(String label, Boolean removed) {
        return Boolean.TRUE.equals(removed) ? label + "（已删除）" : label;
    }

    /**
     * 格式化人数，为空时返回占位
     */
    private static String formatCount(Long count) {
        return count != null ? String.valueOf(count) : EMPTY_VALUE;
    }

    /**
     * 格式化数值，最多两位小数，为空时返回占位
     */
    private static String formatNumber(BigDecimal value) {
        if (value == null) {
            return EMPTY_VALUE;
        }
        BigDecimal number = value.setScale(2, RoundingMode.HALF_UP);
        return number.signum() == 0 ? "0" : number.stripTrailingZeros().toPlainString();
    }

    /**
     * 格式化占比，入参为 0 至 1 的比值，为空时返回占位
     */
    private static String formatRate(BigDecimal rate) {
        return formatPercent(rate != null ? rate.movePointRight(2) : null);
    }

    /**
     * 格式化百分数，入参为 0 至 100，为空时返回占位
     */
    private static String formatPercent(BigDecimal percent) {
        return percent != null ? percent.setScale(1, RoundingMode.HALF_UP).toPlainString() + "%" : EMPTY_VALUE;
    }

    /**
     * 格式化作答用时，入参单位为秒，为空时返回占位
     */
    private static String formatDuration(BigDecimal seconds) {
        if (seconds == null) {
            return EMPTY_VALUE;
        }
        long total = seconds.setScale(0, RoundingMode.HALF_UP).longValue();
        long hour = total / 3600;
        long minute = total % 3600 / 60;
        long second = total % 60;
        if (hour > 0) {
            return hour + " 小时 " + minute + " 分";
        }
        return minute > 0 ? minute + " 分 " + second + " 秒" : second + " 秒";
    }

}
