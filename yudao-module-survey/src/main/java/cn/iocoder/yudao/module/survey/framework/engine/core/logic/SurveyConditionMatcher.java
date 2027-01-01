package cn.iocoder.yudao.module.survey.framework.engine.core.logic;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCellTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyLogicOperatorEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerNormalizer;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLogicCondition;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLogicRule;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.survey.enums.survey.SurveyLogicOperatorEnum.*;
import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.*;

/**
 * 逻辑条件匹配器
 *
 * 未答时除 not_answered 外一律不成立；缺少比较值或操作符不适用时不成立
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyConditionMatcher {

    /**
     * 选项、文本类左值可用的操作符
     */
    private static final List<SurveyLogicOperatorEnum> KEY_OPERATORS = Arrays.asList(EQ, NE, IN, NOT_IN,
            CONTAINS, NOT_CONTAINS);
    /**
     * 数值、日期时间类左值可用的操作符
     */
    private static final List<SurveyLogicOperatorEnum> NUMBER_OPERATORS = Arrays.asList(EQ, NE, IN, NOT_IN,
            GT, GTE, LT, LTE, BETWEEN);

    /**
     * 条件左值，按形态决定比较方式
     *
     * @author 芋道源码
     */
    static class Operand {

        /**
         * 形态：NUMBER 数值，ORDERED 可按字符串序比较的日期时间，TEXT 文本，KEYS 选项集合，PATH 级联路径，NONE 只能判断是否已答
         *
         * @author 芋道源码
         */
        enum Kind { NUMBER, ORDERED, TEXT, KEYS, PATH, NONE }

        /**
         * 形态
         */
        private final Kind kind;
        /**
         * 左值，类型由形态决定
         */
        private final Object value;
        /**
         * 填空项的文本格式，其它左值为空
         */
        private final String format;

        Operand(Kind kind, Object value) {
            this(kind, value, null);
        }

        Operand(Kind kind, Object value, String format) {
            this.kind = kind;
            this.value = value;
            this.format = format;
        }

    }

    /**
     * 规则的条件是否成立；没有条件时视为成立
     *
     * @param rule 规则
     * @param questionMap 题目 Map
     * @param answers 可见题归一化后的答案
     * @return 是否成立
     */
    static boolean matches(SurveyLogicRule rule, Map<String, SurveyQuestion> questionMap, Map<String, Object> answers) {
        List<SurveyLogicCondition> conditions = rule.getConditions();
        if (CollUtil.isEmpty(conditions)) {
            return true;
        }
        if ("any".equals(rule.getMatch())) {
            return conditions.stream().anyMatch(condition -> matches(condition, questionMap, answers));
        }
        return conditions.stream().allMatch(condition -> matches(condition, questionMap, answers));
    }

    /**
     * 判断一条条件是否成立
     */
    private static boolean matches(SurveyLogicCondition condition, Map<String, SurveyQuestion> questionMap,
                                   Map<String, Object> answers) {
        SurveyQuestion question = questionMap.get(condition.getQuestionKey());
        Object answer = answers.get(condition.getQuestionKey());
        Operand operand = question != null && answer != null
                ? getOperand(question, answer, condition.getRowKey(), condition.getColKey()) : null;
        SurveyLogicOperatorEnum operator = SurveyLogicOperatorEnum.of(condition.getOp());
        if (operator == NOT_ANSWERED) {
            return operand == null;
        }
        if (operand == null || operator == null) {
            return false;
        }
        return operator == ANSWERED || compare(question, operand, operator, condition.getValue());
    }

    /**
     * 取条件左值
     *
     * @return 左值；对应的行、列、填空项未答时返回 null
     */
    private static Operand getOperand(SurveyQuestion question, Object answer, String rowKey, String columnKey) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type.isChoice()) {
            return new Operand(Operand.Kind.KEYS, asKeys(asMap(answer).get("keys")));
        }
        if (type.isNumber() || type == SurveyQuestionTypeEnum.FORMULA) {
            return new Operand(Operand.Kind.NUMBER, getScoreValue(answer));
        }
        if (type.isText()) {
            return new Operand(Operand.Kind.TEXT, answer);
        }
        if (type.isFixedMatrix()) {
            return getMatrixOperand(question, type, answer, rowKey, columnKey);
        }
        String subKey = StrUtil.isNotEmpty(columnKey) ? columnKey : rowKey;
        switch (type) {
            case DATE:
            case TIME:
                return new Operand(Operand.Kind.ORDERED, answer);
            case DATE_RANGE:
                return new Operand(Operand.Kind.ORDERED, asMap(answer).get("start"));
            case CASCADER:
            case ADDRESS:
                return new Operand(Operand.Kind.PATH, asKeys(asMap(answer).get("paths")));
            case SORT:
                if (StrUtil.isEmpty(subKey)) {
                    return new Operand(Operand.Kind.NONE, null);
                }
                int index = asKeys(answer).indexOf(subKey);
                return index < 0 ? null : new Operand(Operand.Kind.NUMBER, BigDecimal.valueOf(index + 1));
            case PROPORTION:
                if (StrUtil.isEmpty(subKey)) {
                    return new Operand(Operand.Kind.NONE, null);
                }
                BigDecimal number = toDecimal(asMap(answer).get(subKey));
                return number == null ? null : new Operand(Operand.Kind.NUMBER, number);
            case MULTI_BLANK:
            case HORZ_BLANK:
                if (StrUtil.isEmpty(subKey)) {
                    return new Operand(Operand.Kind.NONE, null);
                }
                return getCellOperand(question, findAxis(question.getBlanks(), subKey), asMap(answer).get(subKey));
            default:
                return new Operand(Operand.Kind.NONE, null);
        }
    }

    /**
     * 获得矩阵题中，条件指定行列的取值
     */
    private static Operand getMatrixOperand(SurveyQuestion question, SurveyQuestionTypeEnum type, Object answer,
                                            String rowKey, String columnKey) {
        if (StrUtil.isEmpty(rowKey)) {
            return new Operand(Operand.Kind.NONE, null);
        }
        Object row = asMap(answer).get(rowKey);
        if (row == null) {
            return null;
        }
        switch (type) {
            case MATRIX_RADIO:
                return new Operand(Operand.Kind.KEYS, Collections.singletonList(toText(row)));
            case MATRIX_CHECKBOX:
                return new Operand(Operand.Kind.KEYS, asKeys(row));
            case MATRIX_SCALE:
            case MATRIX_RATE:
            case MATRIX_SLIDER:
                return new Operand(Operand.Kind.NUMBER, toDecimal(row));
            default:
                if (StrUtil.isEmpty(columnKey)) {
                    return new Operand(Operand.Kind.NONE, null);
                }
                return getCellOperand(question, findAxis(question.getCols(), columnKey), asMap(row).get(columnKey));
        }
    }

    /**
     * 按单元格类型获得取值，未作答时返回空
     */
    private static Operand getCellOperand(SurveyQuestion question, SurveyAxis axis, Object cell) {
        if (axis == null || cell == null) {
            return null;
        }
        switch (getCellType(question, axis)) {
            case NUMBER:
                return new Operand(Operand.Kind.NUMBER, toDecimal(cell));
            case DATE:
                return new Operand(Operand.Kind.ORDERED, cell);
            case SELECT:
            case RADIO:
                return new Operand(Operand.Kind.KEYS, Collections.singletonList(toText(cell)));
            case CHECKBOX:
                return new Operand(Operand.Kind.KEYS, asKeys(cell));
            default:
                return new Operand(Operand.Kind.TEXT, cell, isBlankQuestion(question) ? axis.getFormat() : null);
        }
    }

    /**
     * 按取值类型比较答案与期望值
     */
    @SuppressWarnings("unchecked")
    private static boolean compare(SurveyQuestion question, Operand operand, SurveyLogicOperatorEnum operator, Object expected) {
        List<Object> items = expected instanceof Collection ? asList(expected) : Collections.singletonList(expected);
        switch (operand.kind) {
            case NUMBER:
                List<BigDecimal> numbers = new ArrayList<>();
                for (Object item : items) {
                    BigDecimal number = toDecimal(item);
                    if (number != null) {
                        numbers.add(number);
                    }
                }
                return compareOrdered((BigDecimal) operand.value, numbers, operator);
            case ORDERED:
                return compareOrdered((String) operand.value, toTexts(null, items), operator);
            case TEXT:
                List<String> texts = convertList(items,
                        item -> SurveyAnswerNormalizer.normalizeFormatText(operand.format, toText(item)));
                return compareText((String) operand.value, toTexts(question.getType(), texts), operator);
            case KEYS:
                return compareKeys((List<String>) operand.value, toTexts(null, items), operator);
            case PATH:
                return comparePath((List<String>) operand.value, toTexts(null, items), operator);
            default:
                return false;
        }
    }

    /**
     * 比较值转文本，空值忽略；手机号等按题型归一化，与答案写法保持一致
     */
    private static List<String> toTexts(String type, List<?> items) {
        List<String> texts = new ArrayList<>();
        for (Object item : items) {
            String text = SurveyAnswerNormalizer.normalizeText(type, toText(item));
            if (text != null) {
                texts.add(text);
            }
        }
        return texts;
    }

    /**
     * 比较可排序的值，如数字、日期
     */
    private static <T extends Comparable<T>> boolean compareOrdered(T actual, List<T> values, SurveyLogicOperatorEnum operator) {
        if (values.isEmpty()) {
            return false;
        }
        int order = actual.compareTo(values.get(0));
        switch (operator) {
            case EQ:
                return order == 0;
            case NE:
                return order != 0;
            case IN:
                return values.stream().anyMatch(value -> actual.compareTo(value) == 0);
            case NOT_IN:
                return values.stream().allMatch(value -> actual.compareTo(value) != 0);
            case GT:
                return order > 0;
            case GTE:
                return order >= 0;
            case LT:
                return order < 0;
            case LTE:
                return order <= 0;
            case BETWEEN:
                return values.size() == 2 && order >= 0 && actual.compareTo(values.get(1)) <= 0;
            default:
                return false;
        }
    }

    /**
     * 比较文本
     */
    private static boolean compareText(String actual, List<String> values, SurveyLogicOperatorEnum operator) {
        if (values.isEmpty()) {
            return false;
        }
        switch (operator) {
            case EQ:
                return actual.equals(values.get(0));
            case NE:
                return !actual.equals(values.get(0));
            case IN:
                return values.contains(actual);
            case NOT_IN:
                return !values.contains(actual);
            case CONTAINS:
                return values.stream().allMatch(actual::contains);
            case NOT_CONTAINS:
                return !values.stream().allMatch(actual::contains);
            default:
                return false;
        }
    }

    /**
     * 比较选项 Key 列表
     */
    private static boolean compareKeys(List<String> actual, List<String> values, SurveyLogicOperatorEnum operator) {
        if (values.isEmpty()) {
            return false;
        }
        switch (operator) {
            case EQ:
                return new HashSet<>(actual).equals(new HashSet<>(values));
            case NE:
                return !new HashSet<>(actual).equals(new HashSet<>(values));
            case IN:
                return CollUtil.containsAny(actual, values);
            case NOT_IN:
                return !CollUtil.containsAny(actual, values);
            case CONTAINS:
                return actual.containsAll(values);
            case NOT_CONTAINS:
                return !actual.containsAll(values);
            default:
                return false;
        }
    }

    /**
     * 级联比较：相等与属于只看末级，包含看整条路径；比较值写成路径时 eq 取其末级
     */
    private static boolean comparePath(List<String> actual, List<String> values, SurveyLogicOperatorEnum operator) {
        if (values.isEmpty()) {
            return false;
        }
        String last = actual.get(actual.size() - 1);
        switch (operator) {
            case EQ:
                return last.equals(values.get(values.size() - 1));
            case NE:
                return !last.equals(values.get(values.size() - 1));
            case IN:
                return values.contains(last);
            case NOT_IN:
                return !values.contains(last);
            case CONTAINS:
                return actual.containsAll(values);
            case NOT_CONTAINS:
                return !actual.containsAll(values);
            default:
                return false;
        }
    }

    /**
     * 获得条件可用的比较操作符，不含 answered、not_answered
     *
     * @return 操作符列表；只能判断是否已答时为空
     */
    public static List<SurveyLogicOperatorEnum> getOperators(SurveyQuestion question, String rowKey, String columnKey) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type.isChoice() || type.isText()) {
            return KEY_OPERATORS;
        }
        if (type.isNumber()) {
            return NUMBER_OPERATORS;
        }
        String subKey = StrUtil.isNotEmpty(columnKey) ? columnKey : rowKey;
        boolean hasRow = StrUtil.isNotEmpty(rowKey);
        switch (type) {
            case CASCADER:
            case ADDRESS:
                return KEY_OPERATORS;
            case FORMULA:
            case DATE:
            case TIME:
            case DATE_RANGE:
                return NUMBER_OPERATORS;
            case MULTI_BLANK:
            case HORZ_BLANK:
                return getCellOperators(question, findAxis(question.getBlanks(), subKey));
            case SORT:
            case PROPORTION:
                return StrUtil.isNotEmpty(subKey) ? NUMBER_OPERATORS : Collections.emptyList();
            case MATRIX_RADIO:
            case MATRIX_CHECKBOX:
                return hasRow ? KEY_OPERATORS : Collections.emptyList();
            case MATRIX_SCALE:
            case MATRIX_RATE:
            case MATRIX_SLIDER:
                return hasRow ? NUMBER_OPERATORS : Collections.emptyList();
            case MATRIX_INPUT:
            case MATRIX_NUMBER:
            case MATRIX_SELECT:
            case MATRIX_MIXED:
                return hasRow ? getCellOperators(question, findAxis(question.getCols(), columnKey)) : Collections.emptyList();
            default:
                return Collections.emptyList();
        }
    }

    /**
     * 获得单元格支持的条件操作符
     */
    private static List<SurveyLogicOperatorEnum> getCellOperators(SurveyQuestion question, SurveyAxis axis) {
        if (axis == null) {
            return Collections.emptyList();
        }
        return ObjectUtils.equalsAny(getCellType(question, axis), SurveyCellTypeEnum.NUMBER, SurveyCellTypeEnum.DATE)
                ? NUMBER_OPERATORS : KEY_OPERATORS;
    }

    /**
     * 获得条件值可取的 Key
     *
     * @return 选项或矩阵列的 Key；条件值不是 Key 时返回 null
     */
    public static List<String> getValueKeys(SurveyQuestion question, String columnKey) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null) {
            return null;
        }
        if (type.isChoice()) {
            return getOptionKeys(question.getOptions());
        }
        switch (type) {
            case CASCADER:
                List<String> keys = new ArrayList<>();
                collectNestedKeys(question.getOptions(), keys);
                return keys;
            case MATRIX_RADIO:
            case MATRIX_CHECKBOX:
                return getAxisKeys(question.getCols());
            case MATRIX_SELECT:
            case MATRIX_MIXED:
                SurveyAxis col = findAxis(question.getCols(), columnKey);
                return col != null && getCellType(question, col).isChoice()
                        ? getOptionKeys(getCellOptions(question, col)) : null;
            default:
                return null;
        }
    }

    /**
     * 收集各级选项的 Key
     */
    private static void collectNestedKeys(List<SurveyOption> options, List<String> keys) {
        for (SurveyOption option : CollUtil.emptyIfNull(options)) {
            keys.add(option.getKey());
            collectNestedKeys(option.getChildren(), keys);
        }
    }

}
