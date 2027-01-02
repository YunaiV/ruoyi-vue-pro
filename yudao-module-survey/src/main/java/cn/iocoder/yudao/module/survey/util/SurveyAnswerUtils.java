package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HtmlUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.ip.core.Area;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerFilterLogicEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerFilterOperatorEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveySystemKeyEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCellTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyDateGranularityEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerNormalizer;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyFormatUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerFilterReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.ANSWER_FILTER_INVALID;
import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.*;

/**
 * 问卷答案工具类：答案翻译为文本、答案形态比较、按题目筛选答卷
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyAnswerUtils {

    /**
     * 多选、名单类内容的分隔符
     */
    private static final String ITEM_SEPARATOR = "，";
    /**
     * 行、填空项之间的分隔符
     */
    private static final String GROUP_SEPARATOR = "；";

    /**
     * 投影值的最大长度，更长的文本不投影原文
     */
    private static final int FILTER_VALUE_MAX_LENGTH = 128;

    /**
     * 值的种类，决定可用的操作符与比较方式
     *
     * @author 芋道源码
     */
    private enum ValueKind {

        /**
         * 选项 Key，只判断是否选中
         */
        OPTION(SurveyAnswerFilterOperatorEnum.EQ, SurveyAnswerFilterOperatorEnum.NE,
                SurveyAnswerFilterOperatorEnum.IS_NULL, SurveyAnswerFilterOperatorEnum.NOT_NULL),
        /**
         * 数值，按数值列比较
         */
        NUMBER(SurveyAnswerFilterOperatorEnum.EQ, SurveyAnswerFilterOperatorEnum.NE,
                SurveyAnswerFilterOperatorEnum.GT, SurveyAnswerFilterOperatorEnum.GTE,
                SurveyAnswerFilterOperatorEnum.LT, SurveyAnswerFilterOperatorEnum.LTE,
                SurveyAnswerFilterOperatorEnum.BETWEEN,
                SurveyAnswerFilterOperatorEnum.IS_NULL, SurveyAnswerFilterOperatorEnum.NOT_NULL),
        /**
         * 日期、时间，格式定长，按字符串比较
         */
        DATE(SurveyAnswerFilterOperatorEnum.EQ, SurveyAnswerFilterOperatorEnum.NE, SurveyAnswerFilterOperatorEnum.LIKE,
                SurveyAnswerFilterOperatorEnum.GTE, SurveyAnswerFilterOperatorEnum.LTE,
                SurveyAnswerFilterOperatorEnum.BETWEEN,
                SurveyAnswerFilterOperatorEnum.IS_NULL, SurveyAnswerFilterOperatorEnum.NOT_NULL),
        /**
         * 文本
         */
        TEXT(SurveyAnswerFilterOperatorEnum.EQ, SurveyAnswerFilterOperatorEnum.NE,
                SurveyAnswerFilterOperatorEnum.LIKE, SurveyAnswerFilterOperatorEnum.NOT_LIKE,
                SurveyAnswerFilterOperatorEnum.IS_NULL, SurveyAnswerFilterOperatorEnum.NOT_NULL);

        /**
         * 可用的操作符
         */
        private final List<SurveyAnswerFilterOperatorEnum> operators;

        ValueKind(SurveyAnswerFilterOperatorEnum... operators) {
            this.operators = Arrays.asList(operators);
        }

    }

    // ==================== 答案文本 ====================

    /**
     * 把答案翻译为文本
     *
     * @param question 题目，选项文案以它为准
     * @param answer 答案
     * @return 文本；没有作答时返回空串
     */
    public static String format(SurveyQuestion question, Object answer) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (answer == null || type == null) {
            return toText(answer);
        }
        if (type.isChoice()) {
            return formatChoice(getOptions(question), answer);
        }
        switch (type) {
            case RATE:
            case NPS:
                return formatScore(answer);
            case CASCADER:
                return formatCascader(question.getOptions(), asList(asMap(answer).get("paths")));
            case ADDRESS:
                return formatAddress(asMap(answer));
            case USER_SELECT:
            case DEPT_SELECT:
                return formatOrganizationSelect(asMap(answer));
            case SORT:
                return StrUtil.join(" > ", convertList(asList(answer),
                        key -> getOptionLabel(question.getOptions(), toText(key))));
            case PROPORTION:
                return formatOptionMap(question.getOptions(), asMap(answer));
            case DATE_RANGE:
                return toText(asMap(answer).get("start")) + " ~ " + toText(asMap(answer).get("end"));
            case BOOKING:
                return formatBooking(asMap(answer));
            case LOCATION:
                return formatLocation(asMap(answer));
            case UPLOAD:
                return StrUtil.join(ITEM_SEPARATOR, convertList(asList(answer), file ->
                        StrUtil.blankToDefault(toText(asMap(file).get("name")), toText(asMap(file).get("url")))));
            case MULTI_BLANK:
            case HORZ_BLANK:
                return formatAxisMap(question.getBlanks(), null, asMap(answer));
            case MATRIX_RADIO:
            case MATRIX_CHECKBOX:
                return formatMatrixChoice(question, asMap(answer));
            case MATRIX_SCALE:
            case MATRIX_RATE:
            case MATRIX_SLIDER:
                return formatAxisMap(question.getRows(), null, asMap(answer));
            case MATRIX_INPUT:
            case MATRIX_NUMBER:
            case MATRIX_SELECT:
            case MATRIX_MIXED:
                return formatMatrixCells(question, asMap(answer));
            case MATRIX_AUTO:
            case SUBFORM:
                return formatRows(question, asList(answer));
            default:
                return toText(answer);
        }
    }

    /**
     * 翻译评分、NPS 答案；有补充说明时一并展示
     */
    private static String formatScore(Object answer) {
        String reason = getScoreReason(answer);
        return reason != null ? toText(getScoreValue(answer)) + " 分（" + reason + "）"
                : toText(answer instanceof Map ? getScoreValue(answer) : answer);
    }

    /**
     * 把答案中的某一列翻译为文本：填空题的填空项，矩阵、自增矩阵、子表单的列
     *
     * @param question 题目
     * @param answer 答案
     * @param columnKey 填空项、列或子题 Key
     * @return 文本；多行时按分隔符连接
     */
    public static String formatColumn(SurveyQuestion question, Object answer, String columnKey) {
        if (answer instanceof Collection) {
            List<String> texts = convertList(asList(answer), row -> formatCell(question, columnKey, asMap(row).get(columnKey)));
            texts.removeIf(StrUtil::isEmpty);
            return StrUtil.join(GROUP_SEPARATOR, texts);
        }
        Map<String, Object> answers = asMap(answer);
        if (answers.containsKey(columnKey)) {
            return formatCell(question, columnKey, answers.get(columnKey));
        }
        List<String> texts = new ArrayList<>();
        for (Object row : answers.values()) {
            if (row instanceof Map) {
                texts.add(formatCell(question, columnKey, asMap(row).get(columnKey)));
            }
        }
        texts.removeIf(StrUtil::isEmpty);
        return StrUtil.join(GROUP_SEPARATOR, texts);
    }

    /**
     * 翻译矩阵单元格、填空项或子表单子题的值
     *
     * @param question 所属题目
     * @param columnKey 列、填空项或子题 Key
     * @param value 值
     * @return 文本
     */
    public static String formatCell(SurveyQuestion question, String columnKey, Object value) {
        if (value == null) {
            return "";
        }
        // 1. 子表单：按子题的题型翻译
        SurveyQuestion child = CollUtil.findOne(CollUtil.emptyIfNull(question.getChildren()),
                item -> StrUtil.equals(item.getKey(), columnKey));
        if (child != null) {
            return format(child, value);
        }
        // 2. 矩阵：列有自己的选项时用列选项，否则用题目的公共选项
        SurveyAxis col = CollUtil.findOne(CollUtil.emptyIfNull(question.getCols()),
                item -> StrUtil.equals(item.getKey(), columnKey));
        List<SurveyOption> options = getCellOptions(question, col);
        if (CollUtil.isNotEmpty(options)) {
            return formatChoice(options, value);
        }
        return value instanceof Collection ? StrUtil.join(ITEM_SEPARATOR, convertList(asList(value),
                SurveyValueUtils::toText)) : toText(value);
    }

    /**
     * 获得选择题的选项；判断题没有自定义选项时用「是、否」
     */
    public static List<SurveyOption> getOptions(SurveyQuestion question) {
        if (CollUtil.isEmpty(question.getOptions()) && SurveyQuestionTypeEnum.BOOLEAN.getType().equals(question.getType())) {
            return Arrays.asList(new SurveyOption().setKey("true").setLabel("是"),
                    new SurveyOption().setKey("false").setLabel("否"));
        }
        return CollUtil.emptyIfNull(question.getOptions());
    }

    /**
     * 获得选中的选项 Key；兼容 {keys} 对象、Key 数组和单个 Key 三种单元格形态
     */
    public static List<String> getChoiceKeys(Object answer) {
        if (answer == null) {
            return Collections.emptyList();
        }
        if (answer instanceof Map) {
            return getChoiceKeys(asMap(answer).get("keys"));
        }
        if (answer instanceof Collection) {
            return convertList(asList(answer), SurveyValueUtils::toText);
        }
        return Collections.singletonList(toText(answer));
    }

    /**
     * 获得选项文案，找不到时返回 Key
     */
    public static String getOptionLabel(List<SurveyOption> options, String key) {
        SurveyOption option = CollUtil.findOne(CollUtil.emptyIfNull(options),
                item -> StrUtil.equals(item.getKey(), key));
        return option != null ? toSingleLineText(option.getLabel()) : key;
    }

    /**
     * 判断题目是否开启了「答案不可重复」；题型不支持时不生效
     */
    public static boolean isNotRepeat(SurveyQuestion question) {
        return SurveyQuestionTypeEnum.isNotRepeatSupported(question.getType()) && isTrueProp(question, PROP_NOT_REPEAT);
    }

    /**
     * 获得「答案不可重复」的比对值：数值去尾零，邮箱转小写，手机号、证件号统一写法，文本去首尾空白
     *
     * @param question 题目
     * @param answer 答案，可为空
     * @return 比对值；没有作答时返回 null
     */
    public static String getNotRepeatValue(SurveyQuestion question, Object answer) {
        Object value = SurveyAnswerNormalizer.normalize(question, answer);
        return value != null ? StrUtil.emptyToNull(SurveyTextUtils.trimBlank(toText(value))) : null;
    }

    /**
     * 统一核销码的写法：去首尾空白，转大写
     *
     * @param checkInCode 核销码，可为空
     * @return 核销码；为空时返回 null
     */
    public static String normalizeCheckInCode(String checkInCode) {
        return StrUtil.isNotBlank(checkInCode) ? checkInCode.trim().toUpperCase() : null;
    }

    /**
     * 富文本转为单行纯文本，用于表头、选项名等展示
     *
     * 去标签规则同 {@link SurveyTextUtils#toPlainText(String)}；它只解码与前端约定的实体且保留换行，
     * 这里解码全部 HTML 实体，并把连续空白合并为一个空格
     *
     * @param html 富文本
     * @return 单行纯文本；为空时返回空串
     */
    public static String toSingleLineText(String html) {
        if (StrUtil.isEmpty(html)) {
            return "";
        }
        return StrUtil.trim(HtmlUtil.unescape(SurveyTextUtils.stripTags(html)).replaceAll("\\s+", " "));
    }

    /**
     * 选择题：多选按顺序连接，「其他」带上补充文本
     */
    private static String formatChoice(List<SurveyOption> options, Object answer) {
        return StrUtil.join(ITEM_SEPARATOR, convertList(getChoiceKeys(answer), key -> formatChoiceKey(options, answer, key)));
    }

    /**
     * 翻译选择题的一个选中项，「其他」带上补充文本
     *
     * @param options 选项
     * @param answer 该题答案
     * @param key 选中的选项 Key
     * @return 文本
     */
    public static String formatChoiceKey(List<SurveyOption> options, Object answer, String key) {
        String text = toText(asMap(asMap(answer).get("texts")).get(key));
        String label = getChoiceLabel(options, answer, key);
        return StrUtil.isEmpty(text) ? label : label + "：" + text;
    }

    /**
     * 获得选择题选中项的文案，不含补充文本；依次取选项的当前文案、答案中的文案快照、选项 Key
     *
     * @param options 选项
     * @param answer 该题答案
     * @param key 选中的选项 Key
     * @return 文案
     */
    public static String getChoiceLabel(List<SurveyOption> options, Object answer, String key) {
        return findOption(options, key) != null ? getOptionLabel(options, key)
                : StrUtil.emptyToDefault(toText(asMap(asMap(answer).get("labels")).get(key)), key);
    }

    /**
     * 级联：按层取文案
     */
    private static String formatCascader(List<SurveyOption> options, List<Object> paths) {
        List<String> labels = new ArrayList<>();
        List<SurveyOption> current = options;
        for (Object item : paths) {
            String key = toText(item);
            labels.add(getOptionLabel(current, key));
            SurveyOption option = CollUtil.findOne(CollUtil.emptyIfNull(current),
                    node -> StrUtil.equals(node.getKey(), key));
            current = option != null ? option.getChildren() : null;
        }
        return StrUtil.join(" / ", labels);
    }

    /**
     * 省市区：行政码翻译为地区名，再接详细地址
     */
    private static String formatAddress(Map<String, Object> answer) {
        List<String> names = convertList(asList(answer.get("paths")), code -> getAreaName(toText(code)));
        String detail = toText(answer.get("detail"));
        if (StrUtil.isNotEmpty(detail)) {
            names.add(detail);
        }
        return StrUtil.join(" ", names);
    }

    /**
     * 成员、部门：展示提交时的名称快照，没有名称时展示编号
     */
    private static String formatOrganizationSelect(Map<String, Object> answer) {
        List<Object> ids = asList(answer.get("ids"));
        List<Object> names = asList(answer.get("names"));
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            texts.add(StrUtil.blankToDefault(toText(CollUtil.get(names, i)), toText(ids.get(i))));
        }
        return StrUtil.join(ITEM_SEPARATOR, texts);
    }

    /**
     * 获得地区名，找不到时返回行政码
     */
    private static String getAreaName(String code) {
        Area area = NumberUtil.isInteger(code) ? AreaUtils.getArea(Integer.valueOf(code)) : null;
        return area != null ? area.getName() : code;
    }

    /**
     * 比重：选项：数值
     */
    private static String formatOptionMap(List<SurveyOption> options, Map<String, Object> answer) {
        List<String> texts = new ArrayList<>();
        for (SurveyOption option : CollUtil.emptyIfNull(options)) {
            if (answer.get(option.getKey()) != null) {
                texts.add(toSingleLineText(option.getLabel()) + "：" + toText(answer.get(option.getKey())));
            }
        }
        return StrUtil.join(ITEM_SEPARATOR, texts);
    }

    /**
     * 预约：yyyy-MM-dd HH:mm-HH:mm
     */
    private static String formatBooking(Map<String, Object> answer) {
        String date = toText(answer.get("date"));
        String slot = toText(answer.get("slot"));
        if (date.length() == 8) {
            date = date.substring(0, 4) + "-" + date.substring(4, 6) + "-" + date.substring(6);
        }
        if (slot.length() == 9) {
            slot = slot.substring(0, 2) + ":" + slot.substring(2, 7) + ":" + slot.substring(7);
        }
        return StrUtil.trim(date + " " + slot);
    }

    /**
     * 定位：优先地址，否则经纬度
     */
    private static String formatLocation(Map<String, Object> answer) {
        String addr = toText(answer.get("addr"));
        if (StrUtil.isNotEmpty(addr) || CollUtil.isEmpty(answer)) {
            return addr;
        }
        return toText(answer.get("lng")) + "," + toText(answer.get("lat"));
    }

    /**
     * 行（填空项）：值
     */
    private static String formatAxisMap(List<SurveyAxis> axes, List<SurveyOption> options, Map<String, Object> answer) {
        List<String> texts = new ArrayList<>();
        for (SurveyAxis axis : CollUtil.emptyIfNull(axes)) {
            Object value = answer.get(axis.getKey());
            if (value == null) {
                continue;
            }
            texts.add(toSingleLineText(axis.getLabel()) + "："
                    + (options != null ? formatChoice(options, value) : toText(value)));
        }
        return StrUtil.join(GROUP_SEPARATOR, texts);
    }

    /**
     * 矩阵单选、多选：列当作选项翻译
     */
    private static String formatMatrixChoice(SurveyQuestion question, Map<String, Object> answer) {
        return formatAxisMap(question.getRows(), getColAsOptions(question), answer);
    }

    /**
     * 把矩阵列转为选项
     */
    public static List<SurveyOption> getColAsOptions(SurveyQuestion question) {
        return convertList(question.getCols(), col -> new SurveyOption().setKey(col.getKey()).setLabel(col.getLabel()));
    }

    /**
     * 行 × 列的矩阵
     */
    private static String formatMatrixCells(SurveyQuestion question, Map<String, Object> answer) {
        List<String> texts = new ArrayList<>();
        for (SurveyAxis row : CollUtil.emptyIfNull(question.getRows())) {
            String text = formatRowCells(question, asMap(answer.get(row.getKey())));
            if (StrUtil.isNotEmpty(text)) {
                texts.add(toSingleLineText(row.getLabel()) + "（" + text + "）");
            }
        }
        return StrUtil.join(GROUP_SEPARATOR, texts);
    }

    /**
     * 自增矩阵、子表单
     */
    private static String formatRows(SurveyQuestion question, List<Object> rows) {
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            String text = formatRowCells(question, asMap(rows.get(i)));
            if (StrUtil.isNotEmpty(text)) {
                texts.add("第 " + (i + 1) + " 行（" + text + "）");
            }
        }
        return StrUtil.join(GROUP_SEPARATOR, texts);
    }

    /**
     * 一行内的各列：列名：值
     */
    private static String formatRowCells(SurveyQuestion question, Map<String, Object> cells) {
        Map<String, String> colLabels = getColLabels(question);
        List<String> texts = new ArrayList<>();
        colLabels.forEach((columnKey, label) -> {
            String text = formatCell(question, columnKey, cells.get(columnKey));
            if (StrUtil.isNotEmpty(text)) {
                texts.add(label + "：" + text);
            }
        });
        return StrUtil.join(ITEM_SEPARATOR, texts);
    }

    /**
     * 获得列（子题、填空项）的文案，按定义顺序
     *
     * @param question 题目
     * @return 文案 Map，Key 为列、子题或填空项 Key
     */
    public static Map<String, String> getColLabels(SurveyQuestion question) {
        if (CollUtil.isNotEmpty(question.getChildren())) {
            return convertMap(question.getChildren(), SurveyQuestion::getKey,
                    child -> toSingleLineText(child.getTitle()), (v1, v2) -> v1, LinkedHashMap::new);
        }
        List<SurveyAxis> axes = CollUtil.isNotEmpty(question.getBlanks()) ? question.getBlanks() : question.getCols();
        return convertMap(axes, SurveyAxis::getKey,
                axis -> toSingleLineText(axis.getLabel()), (v1, v2) -> v1, LinkedHashMap::new);
    }

    // ==================== 答案形态 ====================

    /**
     * 判断两个题目的答案形态是否一致；只比较双方都有的列、填空项与子题
     *
     * 同一个题目 Key 在不同版本的答案形态必须一致，否则历史答卷无法按新题型展示与统计
     *
     * @param left 题目
     * @param right 另一个题目
     * @return 是否一致
     */
    public static boolean isSameShape(SurveyQuestion left, SurveyQuestion right) {
        if (ObjUtil.notEqual(getShape(left.getType()), getShape(right.getType()))) {
            return false;
        }
        return isSameCellTypes(left.getCols(), right.getCols())
                && isSameCellTypes(left.getBlanks(), right.getBlanks())
                && isSameChildren(left.getChildren(), right.getChildren());
    }

    /**
     * 获得题型的答案形态，形态相同的题型可以互换
     */
    private static String getShape(String type) {
        SurveyQuestionTypeEnum typeEnum = SurveyQuestionTypeEnum.of(type);
        if (typeEnum == null) {
            return type;
        }
        if (typeEnum.isChoice()) {
            return "choice";
        }
        // 颜色选择的答案只能是色值，不能与其它文本题互换
        if (typeEnum.isText() && typeEnum != SurveyQuestionTypeEnum.COLOR) {
            return "text";
        }
        if (typeEnum.isNumber() || typeEnum == SurveyQuestionTypeEnum.FORMULA) {
            return "number";
        }
        switch (typeEnum) {
            case MULTI_BLANK:
            case HORZ_BLANK:
                return "blank";
            case MATRIX_SCALE:
            case MATRIX_RATE:
            case MATRIX_SLIDER:
                return "matrix_row_number";
            default:
                return type;
        }
    }

    /**
     * 判断双方都有的列或填空项，单元格形态是否一致
     */
    private static boolean isSameCellTypes(List<SurveyAxis> lefts, List<SurveyAxis> rights) {
        Map<String, SurveyAxis> rightMap = convertMap(CollUtil.emptyIfNull(rights), SurveyAxis::getKey);
        for (SurveyAxis left : CollUtil.emptyIfNull(lefts)) {
            SurveyAxis right = rightMap.get(left.getKey());
            if (right != null && ObjUtil.notEqual(getCellShape(left), getCellShape(right))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 获得列或填空项的单元格形态；下拉与单选的单元格答案相同，视为同一种
     */
    private static String getCellShape(SurveyAxis axis) {
        String type = StrUtil.blankToDefault(axis.getType(), SurveyCellTypeEnum.TEXT.getType());
        return SurveyCellTypeEnum.SELECT.getType().equals(type) ? SurveyCellTypeEnum.RADIO.getType() : type;
    }

    /**
     * 判断双方都有的子题，答案形态是否一致
     */
    private static boolean isSameChildren(List<SurveyQuestion> lefts, List<SurveyQuestion> rights) {
        Map<String, SurveyQuestion> rightMap = convertMap(CollUtil.emptyIfNull(rights), SurveyQuestion::getKey);
        for (SurveyQuestion left : CollUtil.emptyIfNull(lefts)) {
            SurveyQuestion right = rightMap.get(left.getKey());
            if (right != null && !isSameShape(left, right)) {
                return false;
            }
        }
        return true;
    }

    // ==================== 按题目筛选 ====================

    /**
     * 解析筛选条件，题目、操作符或比较值不合法时抛出异常
     *
     * @param json 条件的 JSON 数组，可为空
     * @param questionMap 跨版本合并后的题目
     * @return 筛选条件；没有条件时返回空列表
     */
    public static List<SurveyAnswerFilterReqBO> parseFilters(String json, Map<String, SurveyMergedQuestionRespBO> questionMap) {
        if (StrUtil.isBlank(json)) {
            return Collections.emptyList();
        }
        List<SurveyAnswerFilterReqBO> filters;
        try {
            filters = JsonUtils.parseArray(json, SurveyAnswerFilterReqBO.class);
        } catch (RuntimeException e) {
            throw exception(ANSWER_FILTER_INVALID, "格式不正确");
        }
        List<SurveyAnswerFilterReqBO> result = new ArrayList<>();
        for (SurveyAnswerFilterReqBO filter : filters) {
            if (filter == null || StrUtil.hasEmpty(filter.getQuestionKey(), filter.getOperator())) {
                throw exception(ANSWER_FILTER_INVALID, "题目、比较方式不能为空");
            }
            result.add(buildFilter(filter, questionMap));
        }
        return result;
    }

    /**
     * 校验单个条件，并把比较值归一化为投影的写法；数值由服务端计算，不采用前端传入的 numberValue
     */
    private static SurveyAnswerFilterReqBO buildFilter(SurveyAnswerFilterReqBO filter,
                                                       Map<String, SurveyMergedQuestionRespBO> questionMap) {
        // 1. 校验题目与操作符
        String questionKey = filter.getQuestionKey();
        SurveyQuestion question = null;
        if (!questionKey.startsWith("$")) {
            SurveyMergedQuestionRespBO merged = questionMap.get(questionKey);
            if (merged == null) {
                throw exception(ANSWER_FILTER_INVALID, "题目不存在");
            }
            question = merged.getQuestion();
        }
        ValueKind kind = question != null ? getValueKind(question, filter.getColumnKey())
                : getSystemValueKind(questionKey, filter.getColumnKey());
        SurveyAnswerFilterOperatorEnum operator = SurveyAnswerFilterOperatorEnum.of(filter.getOperator());
        if (!kind.operators.contains(operator)) {
            throw exception(ANSWER_FILTER_INVALID, "题目不支持该比较方式");
        }

        // 2. 归一化比较值；「为空」「不为空」忽略传入的比较值
        SurveyAnswerFilterReqBO result = new SurveyAnswerFilterReqBO().setQuestionKey(questionKey)
                .setRowKey(filter.getRowKey()).setColumnKey(filter.getColumnKey()).setOperator(filter.getOperator());
        if (operator.isUnary()) {
            return result;
        }
        if (kind == ValueKind.NUMBER) {
            BigDecimal number = parseNumber(filter.getValue());
            result.setNumberValue(number).setValue(toText(number));
            if (operator.isRange()) {
                BigDecimal endNumber = parseNumber(filter.getValue2());
                validateRange(number.compareTo(endNumber) <= 0);
                result.setNumberValue2(endNumber).setValue2(toText(endNumber));
            }
            return result;
        }
        result.setValue(parseValue(question, filter.getColumnKey(), filter.getValue()));
        if (operator.isRange()) {
            String endValue = parseValue(question, filter.getColumnKey(), filter.getValue2());
            if (!isDateOrTimePair(result.getValue(), endValue)) {
                throw exception(ANSWER_FILTER_INVALID, "起始值、结束值必须是日期或时间");
            }
            validateRange(result.getValue().compareTo(endValue) <= 0);
            result.setValue2(endValue);
        }
        return result;
    }

    /**
     * 解析数值比较值
     */
    private static BigDecimal parseNumber(String value) {
        validateValueNotEmpty(value);
        if (!NumberUtil.isNumber(value)) {
            throw exception(ANSWER_FILTER_INVALID, "比较值必须是数字");
        }
        return NumberUtil.toBigDecimal(value);
    }

    /**
     * 解析文本、选项、日期比较值，并归一化为投影的写法
     *
     * @param question 题目；系统投影键没有题目，为空
     */
    private static String parseValue(SurveyQuestion question, String columnKey, String value) {
        validateValueNotEmpty(value);
        String result = question != null ? normalizeValue(question, columnKey, value) : value;
        if (result.isEmpty() || result.codePointCount(0, result.length()) > FILTER_VALUE_MAX_LENGTH) {
            throw exception(ANSWER_FILTER_INVALID, "比较值长度必须在 1 到 " + FILTER_VALUE_MAX_LENGTH + " 之间");
        }
        return result;
    }

    private static void validateValueNotEmpty(String value) {
        if (StrUtil.isEmpty(value)) {
            throw exception(ANSWER_FILTER_INVALID, "比较值不能为空");
        }
    }

    private static void validateRange(boolean ordered) {
        if (!ordered) {
            throw exception(ANSWER_FILTER_INVALID, "起始值不能大于结束值");
        }
    }

    /**
     * 判断起止值是否为相同填写粒度的日期，或同为时间
     */
    private static boolean isDateOrTimePair(String value, String endValue) {
        return Arrays.stream(SurveyDateGranularityEnum.values()).anyMatch(granularity ->
                SurveyFormatUtils.isDate(value, granularity) && SurveyFormatUtils.isDate(endValue, granularity))
                || (SurveyFormatUtils.isTime(value) && SurveyFormatUtils.isTime(endValue));
    }

    /**
     * 获得题目（或其某一列）的值种类
     */
    private static ValueKind getValueKind(SurveyQuestion question, String columnKey) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null) {
            return ValueKind.TEXT;
        }
        if (type.isChoice()) {
            return ValueKind.OPTION;
        }
        if (type.isNumber()) {
            return ValueKind.NUMBER;
        }
        switch (type) {
            case CASCADER:
            case ADDRESS:
            case USER_SELECT:
            case DEPT_SELECT:
            case MATRIX_RADIO:
            case MATRIX_CHECKBOX:
            case MATRIX_SELECT:
                return ValueKind.OPTION;
            case FORMULA:
            case SORT:
            case PROPORTION:
            case MATRIX_SCALE:
            case MATRIX_RATE:
            case MATRIX_SLIDER:
            case MATRIX_NUMBER:
            case UPLOAD:
            case SIGNATURE:
                return ValueKind.NUMBER;
            case DATE:
            case TIME:
            case DATE_RANGE:
            case BOOKING:
                return ValueKind.DATE;
            case MULTI_BLANK:
            case HORZ_BLANK:
                return getAxisValueKind(question.getBlanks(), columnKey);
            case MATRIX_MIXED:
            case MATRIX_AUTO:
                return getAxisValueKind(question.getCols(), columnKey);
            case SUBFORM:
                SurveyQuestion child = getChild(question, columnKey);
                return child != null ? getValueKind(child, null) : ValueKind.TEXT;
            default:
                return ValueKind.TEXT;
        }
    }

    /**
     * 按列类型获得值种类；未指定列时各列类型不一，只按文本匹配
     */
    private static ValueKind getAxisValueKind(List<SurveyAxis> axes, String columnKey) {
        SurveyAxis axis = findAxis(axes, columnKey);
        SurveyCellTypeEnum type = axis != null ? SurveyCellTypeEnum.of(axis.getType()) : null;
        if (type == null) {
            return ValueKind.TEXT;
        }
        switch (type) {
            case NUMBER:
                return ValueKind.NUMBER;
            case SELECT:
            case RADIO:
            case CHECKBOX:
                return ValueKind.OPTION;
            case DATE:
                return ValueKind.DATE;
            default:
                return ValueKind.TEXT;
        }
    }

    /**
     * 获得系统投影键的值种类
     */
    private static ValueKind getSystemValueKind(String questionKey, String columnKey) {
        SurveySystemKeyEnum systemKey = SurveySystemKeyEnum.of(questionKey);
        if (systemKey == null) {
            throw exception(ANSWER_FILTER_INVALID, "题目不存在");
        }
        switch (systemKey) {
            case CHANNEL:
            case DEVICE:
            case DEPT:
                return ValueKind.OPTION;
            case TOTAL:
                return SurveyItemProjector.COLUMN_LEVEL.equals(columnKey) ? ValueKind.OPTION : ValueKind.NUMBER;
            case DURATION:
            case DIM:
                return ValueKind.NUMBER;
            default:
                throw exception(ANSWER_FILTER_INVALID, "题目不存在");
        }
    }

    /**
     * 按投影规则归一化比较值：手机号去空格与短横线，邮箱转小写，证件号去空格转大写，色值转大写
     */
    private static String normalizeValue(SurveyQuestion question, String columnKey, String value) {
        SurveyQuestion child = getChild(question, columnKey);
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(child != null ? child.getType() : question.getType());
        if (type == null) {
            return value;
        }
        switch (type) {
            case INPUT_MOBILE:
                return value.replaceAll("[\\s-]", "");
            case INPUT_EMAIL:
                return value.trim().toLowerCase(Locale.ROOT);
            case INPUT_ID_CARD:
                return value.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
            case COLOR:
                return StrUtil.nullToEmpty(SurveyAnswerNormalizer.normalizeText(type.getType(), value));
            default:
                return value;
        }
    }

    /**
     * 获得子表单的子题，不存在时返回 null
     */
    private static SurveyQuestion getChild(SurveyQuestion question, String columnKey) {
        return CollUtil.findOne(CollUtil.emptyIfNull(question.getChildren()),
                item -> StrUtil.equals(item.getKey(), columnKey));
    }

    /**
     * 在内存里匹配一份答卷，须满足全部条件
     *
     * @param filters 筛选条件
     * @param items 该答卷的统计明细
     * @return 是否匹配
     */
    public static boolean matchFilters(List<SurveyAnswerFilterReqBO> filters, Collection<SurveyItem> items) {
        return matchFilters(filters, SurveyAnswerFilterLogicEnum.AND.getLogic(), items);
    }

    /**
     * 在内存里匹配一份答卷
     *
     * @param filters 筛选条件
     * @param filterLogic 条件之间的关系，参见 {@link SurveyAnswerFilterLogicEnum}；为空时须满足全部条件
     * @param items 该答卷的统计明细
     * @return 是否匹配
     */
    public static boolean matchFilters(List<SurveyAnswerFilterReqBO> filters, String filterLogic,
                                       Collection<SurveyItem> items) {
        if (SurveyAnswerFilterLogicEnum.isOr(filterLogic)) {
            return filters.stream().anyMatch(filter -> matchFilterCondition(filter, items));
        }
        return filters.stream().allMatch(filter -> matchFilterCondition(filter, items));
    }

    /**
     * 判断答卷是否满足单个条件；多选、未指定行列时会定位到多行明细，否定条件要求每一行都不符合
     */
    private static boolean matchFilterCondition(SurveyAnswerFilterReqBO filter, Collection<SurveyItem> items) {
        List<SurveyItem> targets = filterList(items, item -> isFilterTarget(filter, item));
        SurveyAnswerFilterOperatorEnum operator = SurveyAnswerFilterOperatorEnum.of(filter.getOperator());
        switch (operator) {
            case IS_NULL:
                return !anyMatch(targets, item -> StrUtil.isNotEmpty(item.getValue()));
            case NOT_NULL:
                // 超长文本的明细值固定为 1，同样算已作答
                return anyMatch(targets, item -> StrUtil.isNotEmpty(item.getValue()));
            case NE:
                // 超长文本一定不等于比较值，未作答也算不等于
                return !anyMatch(targets, item -> matchItem(filter, SurveyAnswerFilterOperatorEnum.EQ, item));
            case NOT_LIKE:
                // 超长文本的明细没有原文，无法确认不包含，保守按不匹配处理
                return !anyMatch(targets, item -> isLongText(item)
                        || matchItem(filter, SurveyAnswerFilterOperatorEnum.LIKE, item));
            default:
                return anyMatch(targets, item -> matchItem(filter, operator, item));
        }
    }

    /**
     * 判断明细是否为条件指定的题目、行、列；未指定行、列时不限制
     */
    private static boolean isFilterTarget(SurveyAnswerFilterReqBO filter, SurveyItem item) {
        String columnKey = isLongText(item) ? item.getLongColumnKey() : item.getColumnKey();
        return filter.getQuestionKey().equals(item.getQuestionKey())
                && (StrUtil.isEmpty(filter.getRowKey()) || filter.getRowKey().equals(item.getRowKey()))
                && (StrUtil.isEmpty(filter.getColumnKey()) || filter.getColumnKey().equals(columnKey));
    }

    private static boolean isLongText(SurveyItem item) {
        return SurveyItemProjector.COLUMN_LONG.equals(item.getColumnKey());
    }

    /**
     * 判断一行明细是否符合比较值；数值条件按 numberValue 比较，其余按 value 比较，超长文本没有原文，总是不符合
     */
    private static boolean matchItem(SurveyAnswerFilterReqBO filter, SurveyAnswerFilterOperatorEnum operator,
                                     SurveyItem item) {
        if (isLongText(item)) {
            return false;
        }
        if (operator == SurveyAnswerFilterOperatorEnum.LIKE) {
            return item.getValue().contains(filter.getValue());
        }
        boolean number = filter.getNumberValue() != null;
        if (number && item.getNumberValue() == null) {
            return false;
        }
        int compare = number ? item.getNumberValue().compareTo(filter.getNumberValue())
                : item.getValue().compareTo(filter.getValue());
        switch (operator) {
            case GT:
                return compare > 0;
            case GTE:
                return compare >= 0;
            case LT:
                return compare < 0;
            case LTE:
                return compare <= 0;
            case BETWEEN:
                return compare >= 0 && (number ? item.getNumberValue().compareTo(filter.getNumberValue2())
                        : item.getValue().compareTo(filter.getValue2())) <= 0;
            default:
                return compare == 0;
        }
    }

}
