package cn.iocoder.yudao.module.survey.framework.engine.core.statistics;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyCrossStatRespVO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveySystemKeyEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerUtils;
import cn.iocoder.yudao.module.survey.util.SurveyStatUtils;
import lombok.AllArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.STATISTICS_CROSS_INVALID;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.STATISTICS_CROSS_TOO_LARGE;

/**
 * 交叉分析的条件解析与列联表计算，一个行变量对一个列变量
 *
 * @author 芋道源码
 */
public class SurveyCrossStatBuilder {

    /**
     * 单元格总数上限
     */
    static final int MAX_CELL_COUNT = 3000;

    /**
     * 跨版本合并后的题目，Key 为题目 Key
     */
    private final Map<String, SurveyMergedQuestionRespBO> questionMap;
    /**
     * 是否匿名问卷
     */
    private final boolean anonymous;
    /**
     * 行变量
     */
    private final Axis rowAxis;
    /**
     * 列变量
     */
    private final Axis colAxis;

    /**
     * 同时答了行变量与列变量的答卷数
     */
    private long sampleCount;
    /**
     * 各行的答卷数，Key 为行变量的取值；多选会让一份答卷落入多格，行、列合计不能由单元格相加
     */
    private final Map<String, Long> rowCounts = new HashMap<>();
    /**
     * 各列的答卷数，Key 为列变量的取值
     */
    private final Map<String, Long> colCounts = new HashMap<>();
    /**
     * 各单元格的答卷数，Key 为行变量、列变量的取值
     */
    private final Map<List<String>, Long> cellCounts = new HashMap<>();

    /**
     * 解析后的行变量或列变量
     *
     * @author 芋道源码
     */
    @AllArgsConstructor
    private static class Axis {

        /**
         * 前端传入的编码
         */
        private final String code;
        /**
         * 变量标题
         */
        private final String title;
        /**
         * 统计明细的题目、行、列 Key
         */
        private final List<String> itemKey;
        /**
         * 题目定义的取值名；系统变量为空，分值类题目为空 Map
         */
        private final Map<String, String> definedLabels;
        /**
         * 已从最新版本删除的取值
         */
        private final Set<String> removedValues;
        /**
         * 计入样本的答卷中实际出现的取值
         */
        private final Set<String> actualValues = new HashSet<>();
        /**
         * 答案中的取值名快照，用于已下线的动态选项
         */
        private final Map<String, String> snapshotLabels = new HashMap<>();

        /**
         * 获得一份答卷在该变量上的明细
         */
        private List<SurveyItem> getItems(List<SurveyItem> items) {
            return filterList(items, item -> itemKey.equals(
                    Arrays.asList(item.getQuestionKey(), item.getRowKey(), item.getColumnKey())));
        }

        /**
         * 记录一份答卷实际出现的取值
         */
        private void addActualValues(List<SurveyItem> items) {
            items.forEach(item -> {
                actualValues.add(item.getValue());
                if (StrUtil.isNotEmpty(item.getLabel())) {
                    snapshotLabels.put(item.getValue(), item.getLabel());
                }
            });
        }

    }

    /**
     * @param questionMap 跨版本合并后的题目
     * @param anonymous 是否匿名问卷
     * @param rowCode 行变量编码
     * @param colCode 列变量编码
     */
    public SurveyCrossStatBuilder(Map<String, SurveyMergedQuestionRespBO> questionMap, boolean anonymous,
                           String rowCode, String colCode) {
        // 矩阵的不同行、级联的不同层属于同一道题
        if (getQuestionKey(rowCode).equals(getQuestionKey(colCode))) {
            throw exception(STATISTICS_CROSS_INVALID, "行变量与列变量不能是同一道题");
        }
        this.questionMap = questionMap;
        this.anonymous = anonymous;
        this.rowAxis = parseAxis(rowCode);
        this.colAxis = parseAxis(colCode);
    }

    // ==================== 变量 ====================

    /**
     * 解析变量编码：系统键、题目 Key、题目 Key.行 Key（级联为题目 Key.L1 至 L4，省略时取第 1 层）
     */
    private Axis parseAxis(String code) {
        SurveySystemKeyEnum systemKey = SurveySystemKeyEnum.of(code);
        if (systemKey == SurveySystemKeyEnum.CHANNEL || systemKey == SurveySystemKeyEnum.DEPT) {
            if (anonymous) {
                throw exception(STATISTICS_CROSS_INVALID, "匿名问卷不支持按" + systemKey.getName() + "分析");
            }
            return new Axis(code, systemKey.getName(), Arrays.asList(code, "", ""), null, Collections.emptySet());
        }
        if (systemKey == SurveySystemKeyEnum.LEVEL) {
            return new Axis(code, systemKey.getName(), Arrays.asList(SurveySystemKeyEnum.TOTAL.getKey(), "",
                    SurveyItemProjector.COLUMN_LEVEL), null, Collections.emptySet());
        }
        return parseQuestionAxis(code);
    }

    /**
     * 获得变量编码所属的题目 Key，系统键返回编码本身
     */
    private static String getQuestionKey(String code) {
        return StrUtil.subBefore(code, ".", false);
    }

    /**
     * 解析题目变量，编码可包含矩阵行或级联层级
     */
    private Axis parseQuestionAxis(String code) {
        String questionKey = getQuestionKey(code);
        String subKey = StrUtil.subAfter(code, ".", false);
        SurveyMergedQuestionRespBO merged = questionMap.get(questionKey);
        if (merged == null) {
            throw exception(STATISTICS_CROSS_INVALID, "题目不存在");
        }
        SurveyQuestion question = merged.getQuestion();
        String title = SurveyAnswerUtils.toSingleLineText(question.getTitle());
        switch (SurveyQuestionTypeEnum.of(question.getType())) { // 合并后的题目均为已知题型
            case RADIO:
            case CHECKBOX:
            case IMAGE_RADIO:
            case IMAGE_CHECKBOX:
            case IMAGE_HOTSPOT:
            case BOOLEAN:
            case SELECT_RADIO:
            case SELECT_CHECKBOX:
                validateSubKey(subKey.isEmpty(), title);
                return new Axis(code, title, Arrays.asList(questionKey, "", ""),
                        getLabels(SurveyAnswerUtils.getOptions(question)), merged.getRemovedOptionKeys());
            case CASCADER:
                String level = StrUtil.blankToDefault(subKey, "L1");
                List<SurveyOption> options = getCascaderOptions(question, level);
                validateSubKey(CollUtil.isNotEmpty(options), title);
                return new Axis(code, title, Arrays.asList(questionKey, "", level),
                        getLabels(options), merged.getRemovedOptionKeys());
            case RATE:
            case SCALE:
            case NPS:
            case SLIDER:
                validateSubKey(subKey.isEmpty(), title);
                return new Axis(code, title, Arrays.asList(questionKey, "", ""),
                        Collections.emptyMap(), Collections.emptySet());
            case MATRIX_RADIO:
            case MATRIX_CHECKBOX:
                return new Axis(code, title + " - " + getRowLabel(question, subKey, title),
                        Arrays.asList(questionKey, subKey, ""),
                        getLabels(SurveyAnswerUtils.getColAsOptions(question)), merged.getRemovedColumnKeys());
            case MATRIX_SCALE:
            case MATRIX_RATE:
            case MATRIX_SLIDER:
                return new Axis(code, title + " - " + getRowLabel(question, subKey, title),
                        Arrays.asList(questionKey, subKey, ""), Collections.emptyMap(), Collections.emptySet());
            default:
                throw exception(STATISTICS_CROSS_INVALID, "「" + title + "」不支持交叉分析");
        }
    }

    /**
     * 校验行或层级存在
     */
    private static void validateSubKey(boolean valid, String title) {
        if (!valid) {
            throw exception(STATISTICS_CROSS_INVALID, "「" + title + "」的行或层级不存在");
        }
    }

    /**
     * 获得矩阵行的名称，并校验行存在
     */
    private static String getRowLabel(SurveyQuestion question, String rowKey, String title) {
        Map<String, String> labels = convertMap(question.getRows(), SurveyAxis::getKey,
                row -> SurveyAnswerUtils.toSingleLineText(row.getLabel()));
        validateSubKey(labels.containsKey(rowKey), title);
        return labels.get(rowKey);
    }

    /**
     * 获得级联题指定层级的全部选项
     */
    private static List<SurveyOption> getCascaderOptions(SurveyQuestion question, String level) {
        List<SurveyOption> current = CollUtil.emptyIfNull(question.getOptions());
        for (int i = 1; CollUtil.isNotEmpty(current); i++) {
            if (("L" + i).equals(level)) {
                return current;
            }
            List<SurveyOption> children = new ArrayList<>();
            current.forEach(option -> children.addAll(CollUtil.emptyIfNull(option.getChildren())));
            current = children;
        }
        return Collections.emptyList();
    }

    /**
     * 获得选项 Key 与名称的对应关系
     */
    private static Map<String, String> getLabels(List<SurveyOption> options) {
        return convertMap(options, SurveyOption::getKey, option -> SurveyAnswerUtils.toSingleLineText(option.getLabel()),
                (v1, v2) -> v1, LinkedHashMap::new);
    }

    // ==================== 列联表 ====================

    /**
     * 累加一份答卷，只计同时答了行变量与列变量的
     *
     * @param items 该答卷的全部统计明细
     */
    public void add(List<SurveyItem> items) {
        List<SurveyItem> rowItems = rowAxis.getItems(items);
        List<SurveyItem> colItems = colAxis.getItems(items);
        if (rowItems.isEmpty() || colItems.isEmpty()) {
            return;
        }
        rowAxis.addActualValues(rowItems);
        colAxis.addActualValues(colItems);
        Set<String> rowValues = convertSet(rowItems, SurveyItem::getValue);
        Set<String> colValues = convertSet(colItems, SurveyItem::getValue);
        sampleCount++;
        colValues.forEach(colValue -> colCounts.merge(colValue, 1L, Long::sum));
        for (String rowValue : rowValues) {
            rowCounts.merge(rowValue, 1L, Long::sum);
            colValues.forEach(colValue -> cellCounts.merge(Arrays.asList(rowValue, colValue), 1L, Long::sum));
        }
    }

    /**
     * 构建交叉表
     *
     * @param systemLabelFunction 系统变量的取值名：入参为变量编码、实际出现的取值，返回「取值 → 名称」，可包含未出现的取值
     * @return 交叉表
     */
    public SurveyCrossStatRespVO build(BiFunction<String, Set<String>, Map<String, String>> systemLabelFunction) {
        Map<String, String> rowLabels = getAxisLabels(rowAxis, systemLabelFunction);
        Map<String, String> colLabels = getAxisLabels(colAxis, systemLabelFunction);
        if ((long) rowLabels.size() * colLabels.size() > MAX_CELL_COUNT) {
            throw exception(STATISTICS_CROSS_TOO_LARGE);
        }
        return new SurveyCrossStatRespVO().setSampleCount(sampleCount)
                .setRowTitle(rowAxis.title).setColTitle(colAxis.title)
                .setCols(convertList(colLabels.entrySet(),
                        entry -> new SurveyCrossStatRespVO.Col(entry.getKey(), entry.getValue())))
                .setRows(convertList(rowLabels.entrySet(),
                        entry -> buildRow(entry.getKey(), entry.getValue(), colLabels.keySet())));
    }

    /**
     * 确定变量的取值名：题目定义的在前，去掉已删除且没人选的；再补上定义之外实际出现的
     */
    private static Map<String, String> getAxisLabels(
            Axis axis, BiFunction<String, Set<String>, Map<String, String>> systemLabelFunction) {
        Map<String, String> definedLabels = axis.definedLabels != null ? axis.definedLabels
                : systemLabelFunction.apply(axis.code, axis.actualValues);
        Map<String, String> labels = new LinkedHashMap<>();
        definedLabels.forEach((value, label) -> {
            if (!axis.removedValues.contains(value) || axis.actualValues.contains(value)) {
                labels.put(value, label);
            }
        });
        List<String> otherValues = filterList(axis.actualValues, value -> !labels.containsKey(value));
        otherValues.sort(SurveyCrossStatBuilder::compareValue);
        otherValues.forEach(value -> labels.put(value, axis.snapshotLabels.getOrDefault(value, value)));
        return labels;
    }

    /**
     * 分值按大小排，其余按字符串排
     */
    private static int compareValue(String value1, String value2) {
        return NumberUtil.isNumber(value1) && NumberUtil.isNumber(value2)
                ? new BigDecimal(value1).compareTo(new BigDecimal(value2)) : value1.compareTo(value2);
    }

    /**
     * 构建交叉表的一行
     */
    private SurveyCrossStatRespVO.Row buildRow(String rowValue, String label, Set<String> colValues) {
        long total = rowCounts.getOrDefault(rowValue, 0L);
        return new SurveyCrossStatRespVO.Row().setKey(rowValue).setLabel(label).setTotal(total)
                .setCells(convertList(colValues, colValue -> {
                    long count = cellCounts.getOrDefault(Arrays.asList(rowValue, colValue), 0L);
                    return new SurveyCrossStatRespVO.Cell(count, SurveyStatUtils.rate(count, total),
                            SurveyStatUtils.rate(count, colCounts.getOrDefault(colValue, 0L)));
                }));
    }

}
