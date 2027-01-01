package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyDateGranularityEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyFormatUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.enums.ReadDefaultReturnEnum;
import org.apache.fesod.sheet.read.listener.ReadListener;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.ANSWER_INVALID;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.IMPORT_FILE_INVALID;

/**
 * 答卷 Excel 导入工具类：生成导入模板，并将单元格映射为各题的答案
 *
 * 只负责识别单元格的写法；必填、范围、选择数量等规则，由答案引擎统一校验
 *
 * @author 芋道源码
 */
@Slf4j
public class SurveyAnswerImportUtils {

    /**
     * 单次最多导入的行数，不含表头、填写说明与空行
     */
    public static final int MAX_ROW_COUNT = 500;

    /**
     * 填写说明行的单元格前缀，导入时据此跳过该行
     */
    private static final String HINT_PREFIX = "【填写说明】";
    /**
     * 填写说明中最多列出的选项数量
     */
    private static final int HINT_OPTION_MAX_COUNT = 30;
    /**
     * 表头中题目标题的最大长度
     */
    private static final int TITLE_MAX_LENGTH = 200;

    /**
     * 多个选项之间的分隔符；最后一个用于排序题，与导出的写法一致
     */
    private static final String ITEM_SEPARATORS = ",，、;；>";
    /**
     * 「其他」选项与补充内容之间的分隔符
     */
    private static final String OTHER_SEPARATORS = "：:";

    /**
     * 日期，年月日之间可用 -、/、. 或中文分隔
     */
    private static final Pattern DATE_PATTERN = Pattern.compile("(\\d{4})[-/.年](\\d{1,2})[-/.月](\\d{1,2})日?");
    /**
     * 年月，可以带日，多余的部分忽略
     */
    private static final Pattern MONTH_PATTERN = Pattern.compile("(\\d{4})[-/.年](\\d{1,2})(?:月|[-/.月]\\d{1,2}日?)?");
    /**
     * 年份，格式 yyyy 或 yyyy年
     */
    private static final Pattern YEAR_PATTERN = Pattern.compile("(\\d{4})年?");
    /**
     * 时间，格式 H:mm 或 H:mm:ss
     */
    private static final Pattern TIME_PATTERN = Pattern.compile("(\\d{1,2})[:：](\\d{2})(?:[:：](\\d{2}))?");
    /**
     * 评分、NPS 的分值，可带补充说明，例如「5」「5 分」「5（服务好）」
     */
    private static final Pattern SCORE_PATTERN = Pattern.compile("(-?\\d+(?:\\.\\d+)?)\\s*分?\\s*(?:[（(](.*)[）)])?", Pattern.DOTALL);

    /**
     * Excel 中的一行
     *
     * @author 芋道源码
     */
    @Data
    @AllArgsConstructor
    public static class ImportRow {

        /**
         * 行号，从 1 开始，与 Excel 中显示的一致
         */
        private Integer rowNum;
        /**
         * 单元格的值，Key 为列下标；文本为 String，数值为 BigDecimal，日期为 LocalDateTime
         */
        private Map<Integer, Object> cells;

    }

    // ==================== 导入模板 ====================

    /**
     * 判断题目是否支持导入；附件、签名、矩阵、子表单等无法用一个单元格表示的题型不支持
     *
     * @param question 题目
     * @return 是否支持
     */
    public static boolean isImportable(SurveyQuestion question) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null) {
            return false;
        }
        if (type.isChoice() || type == SurveyQuestionTypeEnum.SORT) {
            return CollUtil.isNotEmpty(question.getOptions());
        }
        return type.isText() || type.isNumber() || type == SurveyQuestionTypeEnum.DATE
                || type == SurveyQuestionTypeEnum.TIME || type == SurveyQuestionTypeEnum.DATE_RANGE;
    }

    /**
     * 获得支持导入的题目，按题目顺序
     *
     * @param schema 问卷内容
     * @return 题目 Map，Key 为表头文案，由题号与标题组成；没有支持的题目时为空
     */
    public static Map<String, SurveyQuestion> getHeadQuestionMap(SurveySchema schema) {
        Map<String, SurveyQuestion> questionMap = new LinkedHashMap<>();
        List<SurveyQuestion> questions = SurveySchemaUtils.getAnswerableQuestions(schema);
        for (int i = 0; i < questions.size(); i++) {
            SurveyQuestion question = questions.get(i);
            // 不支持导入的题目同样占用题号，保证题号与问卷一致
            if (isImportable(question)) {
                questionMap.put(StrUtil.trim((i + 1) + ". " + getTitle(question)), question);
            }
        }
        return questionMap;
    }

    private static String getTitle(SurveyQuestion question) {
        return StrUtil.trim(SurveyTextUtils.truncate(
                SurveyAnswerUtils.toSingleLineText(question.getTitle()), TITLE_MAX_LENGTH));
    }

    /**
     * 构建导入模板的表头，每道题一列
     *
     * @param headQuestionMap 支持导入的题目，参见 {@link #getHeadQuestionMap(SurveySchema)}
     * @return 表头
     */
    public static List<List<String>> buildHeads(Map<String, SurveyQuestion> headQuestionMap) {
        return convertList(headQuestionMap.keySet(), Collections::singletonList);
    }

    /**
     * 构建导入模板的填写说明行
     *
     * @param headQuestionMap 支持导入的题目，参见 {@link #getHeadQuestionMap(SurveySchema)}
     * @return 填写说明，与表头逐列对应
     */
    public static List<Object> buildHintRow(Map<String, SurveyQuestion> headQuestionMap) {
        return convertList(headQuestionMap.values(), question -> HINT_PREFIX
                + (Boolean.TRUE.equals(question.getRequired()) ? "必填；" : "选填；") + buildHint(question));
    }

    /**
     * 按题型构建填写说明
     */
    private static String buildHint(SurveyQuestion question) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (SurveyValueUtils.isSingleChoice(question)) {
            return "单选，填写选项文案：" + buildOptionHint(question);
        }
        if (SurveyValueUtils.isMultiChoice(question)) {
            return "多选，用逗号分隔：" + buildOptionHint(question);
        }
        switch (type) {
            case SORT:
                return "按先后顺序填写全部选项，用逗号分隔：" + buildOptionHint(question);
            case RATE:
            case NPS:
                return "填写分值" + (SurveyValueUtils.hasScoreInput(question) ? "，补充说明写在括号中，例如 5（服务好）" : "");
            case SCALE:
            case SLIDER:
                return "填写分值";
            case INPUT_NUMBER:
                return "填写数字";
            case INPUT_MOBILE:
                return "填写 11 位手机号";
            case INPUT_EMAIL:
                return "填写邮箱";
            case INPUT_ID_CARD:
                return "填写 18 位身份证号，单元格须设为文本格式";
            case COLOR:
                return "填写 # 开头的 6 位十六进制色值，例如 #FF0000";
            case DATE:
                SurveyDateGranularityEnum granularity = SurveyValueUtils.getDateGranularity(question);
                return "日期格式 " + granularity.getPattern() + "，例如 " + granularity.getExample();
            case TIME:
                return "时间格式 HH:mm，例如 09:30";
            case DATE_RANGE:
                return "日期区间格式 yyyy-MM-dd ~ yyyy-MM-dd，例如 2026-01-01 ~ 2026-01-31";
            default:
                return "填写文本";
        }
    }

    /**
     * 列出可填写的选项；选项过多时只列出前面的部分
     */
    private static String buildOptionHint(SurveyQuestion question) {
        List<SurveyOption> options = question.getOptions();
        String hint = StrUtil.join("、", convertList(CollUtil.sub(options, 0, HINT_OPTION_MAX_COUNT),
                SurveyAnswerImportUtils::getOptionName));
        if (options.size() > HINT_OPTION_MAX_COUNT) {
            hint += " 等 " + options.size() + " 项";
        }
        SurveyOption otherOption = CollUtil.findOne(options, option -> Boolean.TRUE.equals(option.getOther()));
        return otherOption == null ? hint : hint + "；补充内容写在冒号后，例如 " + getOptionName(otherOption) + "：补充内容";
    }

    /**
     * 获得选项在 Excel 中的写法；没有文案时使用选项 Key
     */
    private static String getOptionName(SurveyOption option) {
        return StrUtil.blankToDefault(SurveyAnswerUtils.toSingleLineText(option.getLabel()), option.getKey());
    }

    // ==================== 读取文件 ====================

    /**
     * 读取第一个工作表中有内容的行，包含表头与填写说明；超出导入上限后不再继续读取
     *
     * @param content 文件内容
     * @return 行列表，至少包含表头与一行数据
     */
    public static List<ImportRow> readRows(byte[] content) {
        // 1. 读取；多读取 1 行数据，用于判断是否超出上限
        List<ImportRow> rows = new ArrayList<>();
        int maxReadCount = MAX_ROW_COUNT + 3;
        try {
            FesodSheet.read(new ByteArrayInputStream(content), new ReadListener<Map<Integer, Object>>() {

                @Override
                public void invoke(Map<Integer, Object> cells, AnalysisContext context) {
                    if (!cells.values().stream().allMatch(SurveyAnswerImportUtils::isBlankCell)) {
                        rows.add(new ImportRow(context.readRowHolder().getRowIndex() + 1, cells));
                    }
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) {
                    // 无需处理
                }

                @Override
                public boolean hasNext(AnalysisContext context) {
                    return rows.size() < maxReadCount;
                }

            }).headRowNumber(0).readDefaultReturn(ReadDefaultReturnEnum.ACTUAL_DATA).sheet().doRead();
        } catch (Exception e) {
            log.warn("[readRows][读取导入文件失败]", e);
            throw exception(IMPORT_FILE_INVALID, "请使用下载的模板，并保存为 Excel 格式");
        }
        // 2. 去掉表头下方的填写说明，再校验行数
        if (rows.size() > 1 && isHintRow(rows.get(1))) {
            rows.remove(1);
        }
        if (rows.size() <= 1) {
            throw exception(IMPORT_FILE_INVALID, "没有可导入的数据");
        }
        if (rows.size() - 1 > MAX_ROW_COUNT) {
            throw exception(IMPORT_FILE_INVALID, "单次最多导入 " + MAX_ROW_COUNT + " 行，请拆分后分批导入");
        }
        return rows;
    }

    private static boolean isBlankCell(Object cell) {
        return cell == null || StrUtil.isBlank(cell.toString());
    }

    private static boolean isHintRow(ImportRow row) {
        return row.getCells().values().stream()
                .anyMatch(cell -> cell != null && cell.toString().startsWith(HINT_PREFIX));
    }

    /**
     * 将表头的每一列对应到题目；依次按「题号. 标题」、题目 Key、唯一的标题匹配
     *
     * @param headQuestionMap 支持导入的题目，参见 {@link #getHeadQuestionMap(SurveySchema)}
     * @param headRow 表头行
     * @return 题目 Map，Key 为列下标；存在无法识别或重复的列时抛出异常，避免内容被忽略或错位
     */
    public static Map<Integer, SurveyQuestion> parseHeadRow(Map<String, SurveyQuestion> headQuestionMap, ImportRow headRow) {
        Map<Integer, SurveyQuestion> columnMap = new LinkedHashMap<>();
        headRow.getCells().forEach((index, cell) -> {
            if (isBlankCell(cell)) {
                return;
            }
            String head = toCellText(cell).replaceAll("\\s+", " ");
            SurveyQuestion question = findQuestion(headQuestionMap, head);
            if (question == null) {
                throw exception(IMPORT_FILE_INVALID, "表头「" + SurveyTextUtils.truncate(head, 50)
                        + "」与当前线上版本的题目不一致，请重新下载模板");
            }
            if (columnMap.containsValue(question)) {
                throw exception(IMPORT_FILE_INVALID, "表头「" + SurveyTextUtils.truncate(head, 50) + "」重复");
            }
            columnMap.put(index, question);
        });
        return columnMap;
    }

    private static SurveyQuestion findQuestion(Map<String, SurveyQuestion> headQuestionMap, String head) {
        SurveyQuestion question = headQuestionMap.get(head);
        if (question != null) {
            return question;
        }
        question = CollUtil.findOne(headQuestionMap.values(), item -> head.equals(item.getKey()));
        if (question != null) {
            return question;
        }
        // 标题可能重复，只有一道题匹配时才能确定
        List<SurveyQuestion> questions = convertList(headQuestionMap.values(), item -> item,
                item -> head.equals(getTitle(item)));
        return questions.size() == 1 ? questions.get(0) : null;
    }

    // ==================== 解析答案 ====================

    /**
     * 将一行单元格映射为答案；空单元格视为未作答
     *
     * @param columnMap 每一列对应的题目，参见 {@link #parseHeadRow(Map, ImportRow)}
     * @param row 数据行
     * @return 答案，Key 为题目 Key
     */
    public static Map<String, Object> parseAnswers(Map<Integer, SurveyQuestion> columnMap, ImportRow row) {
        Map<String, Object> answers = new LinkedHashMap<>();
        columnMap.forEach((index, question) -> {
            Object cell = row.getCells().get(index);
            if (!isBlankCell(cell)) {
                answers.put(question.getKey(), parseAnswer(question, cell));
            }
        });
        return answers;
    }

    /**
     * 将单元格的值转为题目的答案；日期、数值无法识别时原样返回，由答案引擎提示格式不正确
     *
     * @param question 题目
     * @param cell 单元格的值，不为空
     * @return 答案
     */
    public static Object parseAnswer(SurveyQuestion question, Object cell) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        String text = toCellText(cell);
        if (type.isChoice()) {
            return parseChoice(question, SurveyValueUtils.isSingleChoice(question), text);
        }
        switch (type) {
            case RATE:
            case NPS:
                return parseScore(text);
            case SCALE:
            case SLIDER:
            case INPUT_NUMBER:
                return parseNumber(text);
            case SORT:
                return new ArrayList<>(parseOptionTexts(question, false, text).keySet());
            case DATE:
                return parseDate(SurveyValueUtils.getDateGranularity(question), cell, text);
            case TIME:
                return parseTime(cell, text);
            case DATE_RANGE:
                return parseDateRange(question, text);
            default:
                return text;
        }
    }

    /**
     * 将单元格的值转为文本；数值不使用科学计数法，避免手机号等长数字失真
     */
    private static String toCellText(Object cell) {
        if (cell instanceof BigDecimal) {
            return SurveyValueUtils.formatNumber((BigDecimal) cell);
        }
        if (cell instanceof Boolean) {
            return Boolean.TRUE.equals(cell) ? "是" : "否";
        }
        if (cell instanceof LocalDateTime) {
            LocalDateTime time = (LocalDateTime) cell;
            return LocalDateTimeUtil.format(time, LocalTime.MIDNIGHT.equals(time.toLocalTime())
                    ? DatePattern.NORM_DATE_PATTERN : DatePattern.NORM_DATETIME_PATTERN);
        }
        return StrUtil.trim(cell.toString());
    }

    private static Object parseNumber(String text) {
        return ObjUtil.defaultIfNull((Object) SurveyValueUtils.toDecimal(text), text);
    }

    private static Object parseScore(String text) {
        Matcher matcher = SCORE_PATTERN.matcher(text);
        if (!matcher.matches()) {
            return text;
        }
        Object score = parseNumber(matcher.group(1));
        if (StrUtil.isBlank(matcher.group(2))) {
            return score;
        }
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("value", score);
        answer.put("reason", StrUtil.trim(matcher.group(2)));
        return answer;
    }

    /**
     * 按填写粒度解析日期；无法识别时原样返回
     */
    private static String parseDate(SurveyDateGranularityEnum granularity, Object cell, String text) {
        if (cell instanceof LocalDateTime) {
            return LocalDateTimeUtil.format((LocalDateTime) cell, granularity.getPattern());
        }
        Matcher matcher;
        switch (granularity) {
            case YEAR:
                matcher = YEAR_PATTERN.matcher(text);
                return matcher.matches() ? matcher.group(1) : text;
            case MONTH:
                matcher = MONTH_PATTERN.matcher(text);
                return matcher.matches() ? matcher.group(1) + "-" + StrUtil.padPre(matcher.group(2), 2, '0') : text;
            case DATETIME:
                return parseDateTime(text);
            default:
                matcher = DATE_PATTERN.matcher(text);
                return matcher.matches() ? formatDate(matcher) : text;
        }
    }

    /**
     * 解析日期时间；没有填写时间时按 0 点，没有填写秒时按 0 秒
     */
    private static String parseDateTime(String text) {
        Matcher matcher = DATE_PATTERN.matcher(text);
        if (!matcher.lookingAt()) {
            return text;
        }
        String time = StrUtil.trim(text.substring(matcher.end()));
        time = time.isEmpty() ? "00:00" : parseTime(null, time);
        return SurveyFormatUtils.isTime(time) ? formatDate(matcher) + " " + SurveyFormatUtils.padTime(time) : text;
    }

    private static String formatDate(Matcher matcher) {
        return matcher.group(1) + "-" + StrUtil.padPre(matcher.group(2), 2, '0')
                + "-" + StrUtil.padPre(matcher.group(3), 2, '0');
    }

    private static String parseTime(Object cell, String text) {
        if (cell instanceof LocalDateTime) {
            LocalDateTime time = (LocalDateTime) cell;
            return LocalDateTimeUtil.format(time, time.getSecond() == 0 ? "HH:mm" : DatePattern.NORM_TIME_PATTERN);
        }
        Matcher matcher = TIME_PATTERN.matcher(text);
        if (!matcher.matches()) {
            return text;
        }
        return StrUtil.padPre(matcher.group(1), 2, '0') + ":" + matcher.group(2)
                + (matcher.group(3) != null ? ":" + matcher.group(3) : "");
    }

    private static Map<String, Object> parseDateRange(SurveyQuestion question, String text) {
        List<String> dates = new ArrayList<>();
        Matcher matcher = DATE_PATTERN.matcher(text);
        while (matcher.find()) {
            dates.add(formatDate(matcher));
        }
        if (dates.size() != 2) {
            throw exception(ANSWER_INVALID, "「" + getTitle(question) + "」格式不正确，请按 2026-01-01 ~ 2026-01-31 填写");
        }
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("start", dates.get(0));
        answer.put("end", dates.get(1));
        return answer;
    }

    private static Map<String, Object> parseChoice(SurveyQuestion question, boolean single, String text) {
        Map<String, String> optionTexts = parseOptionTexts(question, single, text);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("keys", new ArrayList<>(optionTexts.keySet()));
        optionTexts.values().removeIf(StrUtil::isEmpty);
        if (!optionTexts.isEmpty()) {
            answer.put("texts", optionTexts);
        }
        return answer;
    }

    /**
     * 从文本中逐个识别选项，按填写的顺序返回；选项文案自身可以包含分隔符，因此不能直接拆分
     *
     * @param question 题目
     * @param single 是否单选；单选时，冒号后的内容全部作为补充内容
     * @param text 文本
     * @return 补充内容 Map，Key 为选项 Key；没有补充内容时为空串
     */
    private static Map<String, String> parseOptionTexts(SurveyQuestion question, boolean single, String text) {
        Map<String, String> optionTexts = new LinkedHashMap<>();
        // 单元格内的换行也视为分隔符
        String rest = text.replaceAll("[\\r\\n]+", "，").replaceAll("\\s+", " ").trim();
        while (!rest.isEmpty()) {
            // 1. 匹配选项；没有匹配时跳过开头的分隔符，再继续匹配
            SurveyOption option = matchOption(question.getOptions(), rest);
            if (option == null) {
                if (!isSeparator(rest.charAt(0))) {
                    throw exception(ANSWER_INVALID, "「" + getTitle(question) + "」的选项「"
                            + SurveyTextUtils.truncate(rest.substring(0, indexOfSeparator(rest)).trim(), 50) + "」不存在");
                }
                rest = rest.substring(1).trim();
                continue;
            }
            // 2. 「其他」选项，读取冒号后的补充内容
            rest = rest.substring(getMatchedLength(option, rest)).trim();
            String otherText = "";
            if (isOtherText(option, rest)) {
                int end = single ? rest.length() : indexOfSeparator(rest);
                otherText = rest.substring(1, end).trim();
                rest = rest.substring(end);
            }
            optionTexts.put(option.getKey(), otherText);
        }
        return optionTexts;
    }

    /**
     * 匹配文本开头的选项；多个选项都匹配时取最长的，例如「红，黄」优先于「红」
     */
    private static SurveyOption matchOption(List<SurveyOption> options, String text) {
        // 优先匹配文案：动态选项的 Key 可能是数字，会与其它选项的文案相同
        SurveyOption matched = matchOption(options, text, SurveyAnswerImportUtils::getOptionName);
        return matched != null ? matched : matchOption(options, text, SurveyOption::getKey);
    }

    /**
     * 按文案或选项 Key 匹配文本开头的选项，取最长的
     */
    private static SurveyOption matchOption(List<SurveyOption> options, String text,
                                            Function<SurveyOption, String> nameFunction) {
        SurveyOption matched = null;
        int matchedLength = 0;
        for (SurveyOption option : options) {
            String name = nameFunction.apply(option);
            if (name.length() > matchedLength && isOptionPrefix(option, name, text)) {
                matched = option;
                matchedLength = name.length();
            }
        }
        return matched;
    }

    /**
     * 获得文本开头与选项文案或选项 Key 匹配的长度，不匹配时返回 0
     */
    private static int getMatchedLength(SurveyOption option, String text) {
        String name = getOptionName(option);
        if (isOptionPrefix(option, name, text)) {
            return name.length();
        }
        return isOptionPrefix(option, option.getKey(), text) ? option.getKey().length() : 0;
    }

    private static boolean isOptionPrefix(SurveyOption option, String name, String text) {
        if (!text.startsWith(name)) {
            return false;
        }
        String rest = text.substring(name.length()).trim();
        return rest.isEmpty() || isSeparator(rest.charAt(0)) || isOtherText(option, rest);
    }

    private static boolean isOtherText(SurveyOption option, String text) {
        return Boolean.TRUE.equals(option.getOther()) && !text.isEmpty() && OTHER_SEPARATORS.indexOf(text.charAt(0)) >= 0;
    }

    private static boolean isSeparator(char value) {
        return ITEM_SEPARATORS.indexOf(value) >= 0;
    }

    /**
     * 获得首个分隔符的位置，没有时返回文本长度
     */
    private static int indexOfSeparator(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (isSeparator(text.charAt(i))) {
                return i;
            }
        }
        return text.length();
    }

}
