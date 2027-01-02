package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRespVO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.UtilityClass;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;

/**
 * SPSS 导出工具类：将答卷写为数据文件 data.csv，并生成导入数据、设置标签的语法脚本 import.sps
 *
 * 字符串变量的宽度、动态选项的编码在写入数据时才能确定，因此必须先写完数据，再写语法脚本
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveySpssExportUtils {

    /**
     * 数据文件名
     */
    public static final String DATA_FILENAME = "data.csv";
    /**
     * 语法脚本文件名
     */
    public static final String SYNTAX_FILENAME = "import.sps";

    /**
     * 答卷编号的变量名；匿名问卷，或没有选择导出答卷编号时，值为导出序号
     */
    private static final String VARIABLE_ID = "RESPID";
    /**
     * 固定列的变量名，Key 为列 Key
     */
    private static final Map<String, String> BASE_VARIABLE_NAMES = MapUtil.<String, String>builder()
            .put(SurveyAnswerExportUtils.COLUMN_VERSION, "VERSION")
            .put(SurveyAnswerExportUtils.COLUMN_STATUS, "STATUS")
            .put(SurveyAnswerExportUtils.COLUMN_AUDIT_STATUS, "AUDIT_STATUS")
            .put(SurveyAnswerExportUtils.COLUMN_CHANNEL, "CHANNEL")
            .put(SurveyAnswerExportUtils.COLUMN_USER, "USER_NAME")
            .put(SurveyAnswerExportUtils.COLUMN_WECHAT_OPENID, "WECHAT_OPENID")
            .put(SurveyAnswerExportUtils.COLUMN_DEPT, "DEPT_NAME")
            .put(SurveyAnswerExportUtils.COLUMN_START_TIME, "START_TIME")
            .put(SurveyAnswerExportUtils.COLUMN_END_TIME, "SUBMIT_TIME")
            .put(SurveyAnswerExportUtils.COLUMN_DURATION, "DURATION")
            .put(SurveyAnswerExportUtils.COLUMN_SWITCH_SCREEN_COUNT, "SWITCH_SCREEN_COUNT")
            .put(SurveyAnswerExportUtils.COLUMN_USER_IP, "USER_IP")
            .put(SurveyAnswerExportUtils.COLUMN_IP_REGION, "IP_REGION")
            .put(SurveyAnswerExportUtils.COLUMN_USER_AGENT, "USER_AGENT")
            .put(SurveyAnswerExportUtils.COLUMN_OS, "OS")
            .put(SurveyAnswerExportUtils.COLUMN_BROWSER, "BROWSER")
            .put(SurveyAnswerExportUtils.COLUMN_EXT_VALUE, "EXT_VALUE")
            .put(SurveyAnswerExportUtils.COLUMN_TOTAL_SCORE, "TOTAL_SCORE")
            .put(SurveyAnswerExportUtils.COLUMN_LEVEL_NAME, "LEVEL_NAME")
            .put(SurveyAnswerExportUtils.COLUMN_CHECK_IN_CODE, "CHECK_IN_CODE")
            .put(SurveyAnswerExportUtils.COLUMN_CHECK_IN_TIME, "CHECK_IN_TIME")
            .put(SurveyAnswerExportUtils.COLUMN_REVIEW_REMARK, "REVIEW_REMARK").build();
    /**
     * 值为数值的固定列
     */
    private static final Set<String> NUMERIC_BASE_COLUMNS = new HashSet<>(Arrays.asList(
            SurveyAnswerExportUtils.COLUMN_VERSION, SurveyAnswerExportUtils.COLUMN_DURATION,
            SurveyAnswerExportUtils.COLUMN_SWITCH_SCREEN_COUNT, SurveyAnswerExportUtils.COLUMN_TOTAL_SCORE));

    /**
     * 字符串变量的最大宽度，单位：字节
     */
    private static final int STRING_MAX_BYTES = 32767;
    /**
     * 变量标签的最大长度，单位：字节；SPSS 上限为 256，预留引号转义与单行 256 字节的限制
     */
    private static final int VARIABLE_LABEL_MAX_BYTES = 240;
    /**
     * 值标签的最大长度，单位：字节
     */
    private static final int VALUE_LABEL_MAX_BYTES = 120;
    /**
     * 数值变量的最小、最大宽度与最多小数位数
     */
    private static final int NUMBER_MIN_WIDTH = 8;
    private static final int NUMBER_MAX_WIDTH = 40;
    private static final int NUMBER_MAX_SCALE = 16;

    /**
     * SPSS 变量，对应数据文件的一列
     *
     * @author 芋道源码
     */
    @RequiredArgsConstructor
    public static class Variable {

        /**
         * 变量名，只含大写字母、数字与下划线
         */
        @Getter
        private final String name;
        /**
         * 变量标签
         */
        private final String label;
        /**
         * 是否为数值变量
         */
        private final boolean numeric;
        /**
         * 取值函数：入参为一行数据，没有值时返回空
         */
        private final Function<Row, Object> valueFunction;
        /**
         * 值标签，Key 为编码；没有时为空。动态选项会在写入数据时追加
         */
        private final Map<Integer, String> valueLabels;

        /**
         * 已写入数据的最大宽度；字符串为字节数，数值为整数部分的位数
         */
        private int width = 1;
        /**
         * 已写入数据的最大小数位数
         */
        private int scale = 0;

        /**
         * 获得单元格的内容，并记录宽度
         */
        private String getText(Row row) {
            Object value = valueFunction.apply(row);
            if (numeric) {
                BigDecimal number = SurveyValueUtils.toDecimal(value);
                if (number == null) {
                    return "";
                }
                number = new BigDecimal(SurveyValueUtils.formatNumber(number));
                width = Math.max(width, number.precision() - number.scale() + (number.signum() < 0 ? 1 : 0));
                scale = Math.max(scale, number.scale());
                return number.toPlainString();
            }
            // SPSS 按行读取，引号内也不能换行
            String text = value instanceof String ? (String) value : SurveyValueUtils.toText(value);
            text = subByBytes(ExcelUtils.toSafeText(text.replaceAll("[\\r\\n\\t]+", " ")), STRING_MAX_BYTES);
            width = Math.max(width, StrUtil.utf8Bytes(text).length);
            return text;
        }

        /**
         * 获得变量格式，如 F8.0、A120
         */
        private String getFormat() {
            if (!numeric) {
                return "A" + width;
            }
            int decimals = Math.min(scale, NUMBER_MAX_SCALE);
            int totalWidth = width + (decimals > 0 ? decimals + 1 : 0);
            return "F" + Math.min(Math.max(totalWidth, NUMBER_MIN_WIDTH), NUMBER_MAX_WIDTH) + "." + decimals;
        }

    }

    /**
     * 一行数据
     *
     * @author 芋道源码
     */
    @RequiredArgsConstructor
    private static class Row {

        /**
         * 导出序号，从 1 开始
         */
        private final int no;
        /**
         * 答卷
         */
        private final SurveyAnswerRespVO answer;
        /**
         * 答卷所属版本的题目，Key 为题目 Key
         */
        private final Map<String, SurveyQuestion> questionMap;

        /**
         * 获得题目的答案；该版本没有此题或没有作答时返回空
         */
        private Object getAnswer(String questionKey) {
            return questionMap.containsKey(questionKey) ? answer.getAnswers().get(questionKey) : null;
        }

    }

    /**
     * SPSS 变量的构建器：跨版本合并后的题目按题型拆成一个或多个变量
     *
     * @author 芋道源码
     */
    @RequiredArgsConstructor
    private static class VariableBuilder {

        /**
         * 已构建的变量
         */
        private final List<Variable> variables = new ArrayList<>();

        /**
         * 添加固定列；第一列始终为答卷编号或导出序号
         */
        void addBaseColumns(List<SurveyAnswerExportUtils.BaseColumn> baseColumns) {
            boolean hasId = anyMatch(baseColumns, column -> SurveyAnswerExportUtils.COLUMN_ID.equals(column.getKey()));
            add(VARIABLE_ID, hasId ? "答卷编号" : "导出序号", false,
                    row -> hasId ? String.valueOf(row.answer.getId()) : String.valueOf(row.no));
            for (SurveyAnswerExportUtils.BaseColumn column : baseColumns) {
                if (!SurveyAnswerExportUtils.COLUMN_ID.equals(column.getKey())) {
                    add(BASE_VARIABLE_NAMES.get(column.getKey()), column.getTitle(),
                            NUMERIC_BASE_COLUMNS.contains(column.getKey()), row -> column.getValueFunction().apply(row.answer));
                }
            }
        }

        /**
         * 按题型添加一道题的变量
         *
         * @param name 变量名，如 Q1
         */
        void addQuestion(SurveyMergedQuestionRespBO merged, String name) {
            SurveyQuestion question = merged.getQuestion();
            String title = SurveyAnswerUtils.toSingleLineText(question.getTitle())
                    + (merged.getRemoved() ? SurveyAnswerExportUtils.REMOVED_SUFFIX : "");
            switch (SurveyQuestionTypeEnum.of(question.getType())) { // 合并后的题目均为已知题型
                case RADIO:
                case IMAGE_RADIO:
                case BOOLEAN:
                case SELECT_RADIO:
                    addSingleChoice(merged, name, title);
                    break;
                case CHECKBOX:
                case IMAGE_CHECKBOX:
                case SELECT_CHECKBOX:
                case IMAGE_HOTSPOT:
                    addMultipleChoice(merged, name, title);
                    break;
                case RATE:
                case SCALE:
                case NPS:
                case SLIDER:
                case INPUT_NUMBER:
                case FORMULA:
                    add(name, title, true, row -> {
                        Object answer = row.getAnswer(question.getKey());
                        return answer instanceof Map ? SurveyValueUtils.getScoreValue(answer) : answer;
                    });
                    if (Boolean.TRUE.equals(merged.getHistoryScoreInput()) || SurveyValueUtils.hasScoreInput(question)) {
                        add(name + "_REASON", title + " - " + SurveyAnswerExportUtils.SUB_HEAD_REASON, false,
                                row -> SurveyValueUtils.getScoreReason(row.getAnswer(question.getKey())));
                    }
                    break;
                default:
                    addTexts(merged, name, title);
            }
        }

        /**
         * 单选：从 1 开始编码，编码与选项的对应关系写入值标签
         */
        private void addSingleChoice(SurveyMergedQuestionRespBO merged, String name, String title) {
            String questionKey = merged.getQuestion().getKey();
            List<SurveyOption> options = SurveyAnswerUtils.getOptions(merged.getQuestion());
            Map<String, Integer> codes = new HashMap<>();
            Map<Integer, String> valueLabels = new LinkedHashMap<>();
            options.forEach(option -> {
                codes.put(option.getKey(), codes.size() + 1);
                valueLabels.put(codes.size(), getOptionLabel(merged, option));
            });
            variables.add(new Variable(name, title, true, row -> {
                Object answer = row.getAnswer(questionKey);
                String key = CollUtil.getFirst(SurveyAnswerUtils.getChoiceKeys(answer));
                if (StrUtil.isEmpty(key)) {
                    return null;
                }
                // 动态选项被删除后没有定义，追加编码，避免丢失答案
                return BigDecimal.valueOf(codes.computeIfAbsent(key, k -> {
                    int code = codes.size() + 1;
                    valueLabels.put(code, SurveyAnswerUtils.getChoiceLabel(options, answer, k));
                    return code;
                }));
            }, valueLabels));
            addOtherText(merged, name, title);
        }

        /**
         * 多选：每个选项一个变量，选中为 1，未选为 0，没有作答时留空
         */
        private void addMultipleChoice(SurveyMergedQuestionRespBO merged, String name, String title) {
            String questionKey = merged.getQuestion().getKey();
            List<SurveyOption> options = SurveyAnswerUtils.getOptions(merged.getQuestion());
            for (int i = 0; i < options.size(); i++) {
                SurveyOption option = options.get(i);
                Map<Integer, String> valueLabels = new LinkedHashMap<>();
                valueLabels.put(0, "未选");
                valueLabels.put(1, "已选");
                variables.add(new Variable(name + "_" + (i + 1), title + " - " + getOptionLabel(merged, option), true, row -> {
                    List<String> keys = SurveyAnswerUtils.getChoiceKeys(row.getAnswer(questionKey));
                    return keys.isEmpty() ? null : keys.contains(option.getKey()) ? BigDecimal.ONE : BigDecimal.ZERO;
                }, valueLabels));
            }
            if (Boolean.TRUE.equals(merged.getDynamicOption())) {
                // 动态选项被删除后没有对应的变量，输出文案，避免丢失答案
                Set<String> optionKeys = convertSet(options, SurveyOption::getKey);
                add(name + "_UNMATCHED", title + " - " + SurveyAnswerExportUtils.SUB_HEAD_UNMATCHED, false, row -> {
                    Object answer = row.getAnswer(questionKey);
                    return StrUtil.join("，", convertList(SurveyAnswerUtils.getChoiceKeys(answer),
                            key -> SurveyAnswerUtils.getChoiceLabel(options, answer, key), key -> !optionKeys.contains(key)));
                });
            }
            addOtherText(merged, name, title);
        }

        /**
         * 添加「其他」选项的补充文本
         */
        private void addOtherText(SurveyMergedQuestionRespBO merged, String name, String title) {
            if (!Boolean.TRUE.equals(merged.getHistoryOther()) && !CollUtil.contains(
                    SurveyAnswerUtils.getOptions(merged.getQuestion()), option -> Boolean.TRUE.equals(option.getOther()))) {
                return;
            }
            add(name + "_TEXT", title + " - " + SurveyAnswerExportUtils.SUB_HEAD_OTHER_TEXT, false, row -> StrUtil.join("，",
                    convertList(SurveyValueUtils.asMap(SurveyValueUtils.asMap(
                            row.getAnswer(merged.getQuestion().getKey())).get("texts")).values(), SurveyValueUtils::toText)));
        }

        /**
         * 其它题型输出文本，拆列规则与 Excel 一致，如矩阵每行一个变量
         */
        private void addTexts(SurveyMergedQuestionRespBO merged, String name, String title) {
            List<SurveyAnswerExportUtils.QuestionColumn> columns = SurveyAnswerExportUtils.buildQuestionColumns(
                    Collections.singletonList(merged), false, null);
            for (int i = 0; i < columns.size(); i++) {
                SurveyAnswerExportUtils.QuestionColumn column = columns.get(i);
                // 整题一列时，两级表头相同
                boolean single = column.getHeads().get(0).equals(column.getHeads().get(1));
                add(single ? name : name + "_" + (i + 1), single ? title : title + " - " + column.getHeads().get(1), false, row -> {
                    Object answer = row.getAnswer(column.getQuestionKey());
                    return answer == null ? null : column.getValueFunction().apply(
                            row.questionMap.get(column.getQuestionKey()), Collections.emptyMap(), answer);
                });
            }
        }

        /**
         * 添加没有值标签的变量
         */
        private void add(String name, String label, boolean numeric, Function<Row, Object> valueFunction) {
            variables.add(new Variable(name, label, numeric, valueFunction, Collections.emptyMap()));
        }

        /**
         * 获得选项文案，已删除的选项带标记
         */
        private static String getOptionLabel(SurveyMergedQuestionRespBO merged, SurveyOption option) {
            return StrUtil.blankToDefault(SurveyAnswerUtils.toSingleLineText(option.getLabel()), option.getKey())
                    + (merged.getRemovedOptionKeys().contains(option.getKey()) ? SurveyAnswerExportUtils.REMOVED_SUFFIX : "");
        }

    }

    /**
     * 构建 SPSS 变量；变量名中的题号与 Excel 表头一致，已删除的题目使用 D1、D2 等单独编号
     *
     * @param baseColumns 固定列
     * @param questions 跨版本合并后的题目
     * @param columnKeys 要导出的题目 Key，为空时导出全部
     * @return 变量列表；写入数据时会记录宽度与动态选项，因此每次导出都要重新构建
     */
    public static List<Variable> buildVariables(List<SurveyAnswerExportUtils.BaseColumn> baseColumns,
                                                Collection<SurveyMergedQuestionRespBO> questions,
                                                Collection<String> columnKeys) {
        VariableBuilder builder = new VariableBuilder();
        builder.addBaseColumns(baseColumns);
        int no = 0;
        int removedNo = 0;
        for (SurveyMergedQuestionRespBO merged : questions) {
            // 跳过不导出的题目；放在计算题号之后，保持与问卷题号一致
            String name = merged.getRemoved() ? "D" + ++removedNo : "Q" + ++no;
            if (SurveyAnswerExportUtils.isColumnSelected(columnKeys, merged.getQuestion().getKey())) {
                builder.addQuestion(merged, name);
            }
        }
        return builder.variables;
    }

    /**
     * 写入数据文件的表头，即变量名；带 UTF-8 BOM
     */
    public static void writeDataHead(Writer writer, List<Variable> variables) throws IOException {
        writer.write("\uFEFF");
        SurveyAnswerExportUtils.writeCsvLine(writer, convertList(variables, Variable::getName));
    }

    /**
     * 写入一份答卷
     *
     * @param writer 输出，需使用 UTF-8 编码
     * @param variables 变量列表
     * @param no 导出序号，从 1 开始
     * @param answer 答卷
     * @param questionMap 答卷所属版本的题目，Key 为题目 Key
     */
    public static void writeDataRow(Writer writer, List<Variable> variables, int no, SurveyAnswerRespVO answer,
                                    Map<String, SurveyQuestion> questionMap) throws IOException {
        Row row = new Row(no, answer, questionMap);
        SurveyAnswerExportUtils.writeCsvLine(writer, convertList(variables, variable -> variable.getText(row)));
    }

    /**
     * 写入语法脚本；必须在数据写完后调用。带 UTF-8 BOM，SPSS 据此识别编码，避免中文标签乱码
     *
     * @param writer 输出，需使用 UTF-8 编码
     * @param variables 变量列表
     */
    public static void writeSyntax(Writer writer, List<Variable> variables) throws IOException {
        // 1. 读取数据
        writer.write("\uFEFF");
        writeLine(writer, "* 请先解压，再打开本文件并运行全部语法.");
        writeLine(writer, "* 提示找不到 data.csv 时，请去掉下一行开头的星号，并改为解压后的目录.");
        writeLine(writer, "* CD 'C:\\survey'.");
        writeLine(writer, "SET DECIMAL=DOT.");
        writeLine(writer, "GET DATA");
        writeLine(writer, "  /TYPE=TXT");
        writeLine(writer, "  /FILE='" + DATA_FILENAME + "'");
        writeLine(writer, "  /ENCODING='UTF8'");
        writeLine(writer, "  /ARRANGEMENT=DELIMITED");
        writeLine(writer, "  /DELCASE=LINE");
        writeLine(writer, "  /DELIMITERS=\",\"");
        writeLine(writer, "  /QUALIFIER='\"'");
        writeLine(writer, "  /FIRSTCASE=2");
        writeLine(writer, "  /VARIABLES=");
        for (int i = 0; i < variables.size(); i++) {
            Variable variable = variables.get(i);
            writeLine(writer, "    " + variable.name + " " + variable.getFormat() + (i == variables.size() - 1 ? "." : ""));
        }
        // 2. 变量标签；标签单独一行，避免超出单行长度
        for (Variable variable : variables) {
            writeLine(writer, "VARIABLE LABELS " + variable.name);
            writeLine(writer, "  " + quote(variable.label, VARIABLE_LABEL_MAX_BYTES) + ".");
        }
        // 3. 值标签
        for (Variable variable : variables) {
            if (MapUtil.isEmpty(variable.valueLabels)) {
                continue;
            }
            writer.write("VALUE LABELS " + variable.name);
            for (Map.Entry<Integer, String> entry : variable.valueLabels.entrySet()) {
                writer.write("\r\n  " + entry.getKey() + " " + quote(entry.getValue(), VALUE_LABEL_MAX_BYTES));
            }
            writeLine(writer, ".");
        }
        writeLine(writer, "EXECUTE.");
    }

    /**
     * 写入一行语法
     */
    private static void writeLine(Writer writer, String line) throws IOException {
        writer.write(line + "\r\n");
    }

    /**
     * 转为语法中的字符串：去掉控制字符，超长时截断，单引号写两遍
     */
    private static String quote(String text, int maxBytes) {
        String label = subByBytes(text.replaceAll("\\p{Cntrl}+", " "), maxBytes);
        return "'" + label.replace("'", "''") + "'";
    }

    /**
     * 按 UTF-8 字节数截断，不会截断半个字符
     */
    private static String subByBytes(String text, int maxBytes) {
        int bytes = 0;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            int length = Character.charCount(codePoint);
            bytes += text.substring(i, i + length).getBytes(StandardCharsets.UTF_8).length;
            if (bytes > maxBytes) {
                return text.substring(0, i);
            }
            i += length;
        }
        return text;
    }

}
