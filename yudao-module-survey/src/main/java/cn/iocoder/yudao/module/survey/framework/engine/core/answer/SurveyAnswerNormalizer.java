package cn.iocoder.yudao.module.survey.framework.engine.core.answer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyFormatUtils.*;
import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.*;

/**
 * 单题答案归一化：统一形态、剔除无效 Key，未答或形态不符时返回 null
 *
 * 结果再次归一化保持不变，各引擎可以放心重复调用
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyAnswerNormalizer {

    /**
     * 大写的 3 位色值缩写，格式 #RGB
     */
    private static final Pattern SHORT_COLOR_PATTERN = Pattern.compile("#[0-9A-F]{3}");

    /**
     * 规范化题目答案，不限制可用的选项与行
     */
    public static Object normalize(SurveyQuestion question, Object value) {
        return normalize(question, value, null, null);
    }

    /**
     * 归一化单题答案
     *
     * @param question 题目
     * @param value 原始答案
     * @param optionKeys 有效选项 Key，为空时取题目的全部选项
     * @param rowKeys 有效矩阵行 Key，为空时取题目的全部行
     * @return 归一化后的答案；未答返回 null
     */
    public static Object normalize(SurveyQuestion question, Object value, List<String> optionKeys, List<String> rowKeys) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null || type.isStatic() || value == null) {
            return null;
        }
        List<String> options = optionKeys != null ? optionKeys : getOptionKeys(question.getOptions());
        if (type.isChoice()) {
            return normalizeChoice(question, isMultiChoice(question), value,
                    isDynamicOption(question) ? appendUndefinedKeys(question, value, options) : options);
        }
        if (type.isFixedMatrix()) {
            return normalizeMatrix(question, type, value, rowKeys != null ? rowKeys : getAxisKeys(question.getRows()));
        }
        switch (type) {
            case INPUT_TEXT:
            case INPUT_TEXTAREA:
            case INPUT_MOBILE:
            case INPUT_EMAIL:
            case INPUT_ID_CARD:
            case COLOR:
            case DATE:
            case TIME:
            case SIGNATURE:
                return normalizeText(question.getType(), value);
            case RANDOM_NUMBER:
                String number = normalizeText(null, value);
                return number != null ? SurveyTextUtils.trimBlank(number) : null;
            case INPUT_NUMBER:
            case SCALE:
            case SLIDER:
            case FORMULA:
                return toCanonicalDecimal(value);
            case RATE:
                return normalizeScore(question, normalizeRate(getScoreValue(value)), value);
            case NPS:
                return normalizeScore(question, getScoreValue(value), value);
            case CASCADER:
                return normalizeCascader(question, value);
            case ADDRESS:
                return normalizeAddress(question, value);
            case USER_SELECT:
            case DEPT_SELECT:
                return normalizeOrganizationSelect(question, value);
            case SORT:
                List<String> keys = asKeys(value);
                keys.retainAll(options);
                return emptyToNull(keys);
            case PROPORTION:
                return normalizeNumberMap(value, options);
            case MULTI_BLANK:
            case HORZ_BLANK:
                return normalizeCells(question, question.getBlanks(), value);
            case DATE_RANGE:
                return normalizeTextPair(value, "start", "end");
            case BOOKING:
                return normalizeTextPair(value, "date", "slot");
            case MATRIX_AUTO:
            case SUBFORM:
                return normalizeRows(question, type, value);
            case UPLOAD:
                return normalizeFiles(value);
            case LOCATION:
                return normalizeLocation(value);
            default:
                return null;
        }
    }

    /**
     * 归一化文本；手机号、邮箱、身份证、颜色按各自规则统一写法
     */
    public static String normalizeText(String type, Object value) {
        if (!(value instanceof String) || SurveyTextUtils.isBlank((String) value)) {
            return null;
        }
        String text = (String) value;
        if (SurveyQuestionTypeEnum.INPUT_MOBILE.getType().equals(type)) {
            return StrUtil.emptyToNull(SurveyTextUtils.removeBlank(text).replace("-", ""));
        }
        if (SurveyQuestionTypeEnum.INPUT_EMAIL.getType().equals(type)) {
            return SurveyTextUtils.trimBlank(text).toLowerCase(Locale.ROOT);
        }
        if (SurveyQuestionTypeEnum.INPUT_ID_CARD.getType().equals(type)) {
            return SurveyTextUtils.removeBlank(text).replace('x', 'X');
        }
        if (SurveyQuestionTypeEnum.COLOR.getType().equals(type)) {
            return normalizeColor(text);
        }
        return text;
    }

    /**
     * 统一色值的写法：去除首尾空白并转大写，3 位缩写展开为 6 位；不是色值时由校验环节拒绝
     */
    private static String normalizeColor(String text) {
        String color = SurveyTextUtils.trimBlank(text).toUpperCase(Locale.ROOT);
        return SHORT_COLOR_PATTERN.matcher(color).matches() ? color.replaceAll("([0-9A-F])", "$1$1") : color;
    }

    /**
     * 归一化选项的补充内容；设置了格式时，写法与对应的文本题一致
     */
    static String normalizeOtherText(SurveyQuestion question, Object value) {
        return normalizeFormatText(toText(getProp(question, PROP_OTHER_FORMAT)), value);
    }

    /**
     * 按文本格式归一化文本，写法与对应的文本题一致
     *
     * @param format 文本格式，参见 SurveyFormatUtils 的 TEXT_FORMATS；为空时不限制
     * @param value 原始文本
     * @return 归一化后的文本；未填写时返回 null
     */
    public static String normalizeFormatText(String format, Object value) {
        switch (StrUtil.nullToEmpty(format)) {
            case FORMAT_MOBILE:
                return normalizeText(SurveyQuestionTypeEnum.INPUT_MOBILE.getType(), value);
            case FORMAT_EMAIL:
                return normalizeText(SurveyQuestionTypeEnum.INPUT_EMAIL.getType(), value);
            case FORMAT_ID_CARD:
                return normalizeText(SurveyQuestionTypeEnum.INPUT_ID_CARD.getType(), value);
            case FORMAT_NUMBER:
            case FORMAT_URL:
                String text = normalizeText(null, value);
                return text != null ? SurveyTextUtils.trimBlank(text) : null;
            default:
                return normalizeText(null, value);
        }
    }

    /**
     * 0 星等同未评，组件清空时会回写 0
     */
    private static BigDecimal normalizeRate(Object value) {
        BigDecimal number = toCanonicalDecimal(value);
        return number == null || number.signum() == 0 ? null : number;
    }

    /**
     * 规范化评分、NPS 答案：分值开启追问且填写了补充说明时为 {value, reason}，否则为纯数值
     *
     * @param question 题目
     * @param score 规范化的分值，可为空
     * @param value 原始答案，用于读取补充说明
     * @return 归一化后的答案；没有分值时返回 null
     */
    private static Object normalizeScore(SurveyQuestion question, BigDecimal score, Object value) {
        String reason = isScoreInputShown(question, score) ? getScoreReason(value) : null;
        if (reason == null) {
            return score;
        }
        Map<String, Object> result = newMap("value", score);
        result.put("reason", reason);
        return result;
    }

    /**
     * 规范化选择题答案：按选项顺序排列选中项，单选只保留一项，并整理补充文本
     */
    private static Map<String, Object> normalizeChoice(SurveyQuestion question, boolean multiple, Object value,
                                                       List<String> optionKeys) {
        List<String> selected = asKeys(asMap(value).get("keys"));
        List<String> keys = orderKeys(selected, optionKeys);
        if (!multiple && keys.size() > 1) {
            // 单选保留最先选中的一项
            selected.retainAll(optionKeys);
            keys = new ArrayList<>(selected.subList(0, 1));
        }
        if (keys.isEmpty()) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("keys", keys);
        Map<String, Object> texts = new LinkedHashMap<>();
        Map<String, Object> sourceTexts = asMap(asMap(value).get("texts"));
        for (String key : keys) {
            SurveyOption option = findOption(question.getOptions(), key);
            String text = normalizeOtherText(question, sourceTexts.get(key));
            if (option != null && Boolean.TRUE.equals(option.getOther()) && text != null) {
                texts.put(key, text);
            }
        }
        if (!texts.isEmpty()) {
            result.put("texts", texts);
        }
        Map<String, Object> labels = isDynamicOption(question)
                ? normalizeLabels(asMap(value).get("labels"), keys) : Collections.<String, Object>emptyMap();
        if (!labels.isEmpty()) {
            result.put("labels", labels);
        }
        return result;
    }

    /**
     * 整理动态选项的文案快照，只保留选中项；保存答卷时由服务端重新生成，不信任传入的内容
     */
    private static Map<String, Object> normalizeLabels(Object value, List<String> keys) {
        Map<String, Object> source = asMap(value);
        Map<String, Object> labels = new LinkedHashMap<>();
        for (String key : keys) {
            String label = SurveyTextUtils.trimBlank(toText(source.get(key)));
            if (!label.isEmpty()) {
                labels.put(key, label);
            }
        }
        return labels;
    }

    /**
     * 动态选项可能已停用或删除，保留题目中没有定义的选中项，避免丢失历史答案；新提交的答案由校验环节拒绝无效选项
     */
    private static List<String> appendUndefinedKeys(SurveyQuestion question, Object value, List<String> optionKeys) {
        List<String> undefinedKeys = asKeys(asMap(value).get("keys"));
        undefinedKeys.removeAll(getOptionKeys(question.getOptions()));
        List<String> keys = new ArrayList<>(optionKeys);
        keys.addAll(undefinedKeys);
        return keys;
    }

    /**
     * 按定义顺序取选中项，同时剔除无效 Key
     */
    private static List<String> orderKeys(List<String> selected, List<String> validKeys) {
        List<String> keys = new ArrayList<>();
        for (String key : validKeys) {
            if (selected.contains(key) && !keys.contains(key)) {
                keys.add(key);
            }
        }
        return keys;
    }

    /**
     * 级联：从首个无效层级起截断；动态选项可能已下线，保留完整路径与文案快照，由校验环节拒绝新提交的无效选项
     */
    private static Map<String, Object> normalizeCascader(SurveyQuestion question, Object value) {
        List<String> paths = new ArrayList<>();
        boolean dynamic = isDynamicOption(question);
        List<SurveyOption> options = question.getOptions();
        for (Object item : asList(asMap(value).get("paths"))) {
            String key = toText(item);
            SurveyOption option = findOption(options, key);
            if (option == null && (!dynamic || key.isEmpty())) {
                break;
            }
            paths.add(key);
            options = option != null ? option.getChildren() : null;
        }
        if (paths.isEmpty()) {
            return null;
        }
        Map<String, Object> result = newMap("paths", paths);
        Map<String, Object> labels = dynamic ? normalizeLabels(asMap(value).get("labels"), paths)
                : Collections.<String, Object>emptyMap();
        if (!labels.isEmpty()) {
            result.put("labels", labels);
        }
        return result;
    }

    /**
     * 规范化地址答案，遇到空的行政区编码时，忽略其后的下级
     */
    private static Map<String, Object> normalizeAddress(SurveyQuestion question, Object value) {
        List<String> paths = new ArrayList<>();
        for (Object item : asList(asMap(value).get("paths"))) {
            String code = toText(item);
            if (code.isEmpty()) {
                break;
            }
            paths.add(code);
        }
        if (paths.isEmpty()) {
            return null;
        }
        Map<String, Object> result = newMap("paths", paths);
        String detail = normalizeText(null, asMap(value).get("detail"));
        if (isTrueProp(question, "detail") && detail != null) {
            result.put("detail", detail);
        }
        return result;
    }

    /**
     * 规范化成员、部门选择题答案：编号去重，名称与编号逐一对应，缺少名称时为空串；单选只保留最先选中的一项
     */
    private static Map<String, Object> normalizeOrganizationSelect(SurveyQuestion question, Object value) {
        List<Object> sourceIds = asList(asMap(value).get("ids"));
        List<Object> sourceNames = asList(asMap(value).get("names"));
        boolean multiple = isTrueProp(question, PROP_MULTIPLE);
        Map<Long, String> names = new LinkedHashMap<>();
        for (int i = 0; i < sourceIds.size() && (multiple || names.isEmpty()); i++) {
            Long id = toId(sourceIds.get(i));
            if (id != null) {
                names.putIfAbsent(id, i < sourceNames.size() ? SurveyTextUtils.trimBlank(toText(sourceNames.get(i))) : "");
            }
        }
        if (names.isEmpty()) {
            return null;
        }
        Map<String, Object> result = newMap("ids", new ArrayList<>(names.keySet()));
        result.put("names", new ArrayList<>(names.values()));
        return result;
    }

    /**
     * 按 Key 顺序规范化一组数字，忽略不能识别的值
     */
    private static Map<String, Object> normalizeNumberMap(Object value, List<String> keys) {
        Map<String, Object> source = asMap(value);
        Map<String, Object> result = new LinkedHashMap<>();
        for (String key : keys) {
            BigDecimal number = toCanonicalDecimal(source.get(key));
            if (number != null) {
                result.put(key, number);
            }
        }
        return emptyToNull(result);
    }

    /**
     * 规范化成对的文本，任一为空时返回空
     */
    private static Map<String, Object> normalizeTextPair(Object value, String firstKey, String secondKey) {
        String first = normalizeText(null, asMap(value).get(firstKey));
        String second = normalizeText(null, asMap(value).get(secondKey));
        if (first == null || second == null) {
            return null;
        }
        Map<String, Object> result = newMap(firstKey, first);
        result.put(secondKey, second);
        return result;
    }

    /**
     * 规范化矩阵题答案，只保留可用的行与列
     */
    private static Map<String, Object> normalizeMatrix(SurveyQuestion question, SurveyQuestionTypeEnum type,
                                                       Object value, List<String> rowKeys) {
        Map<String, Object> source = asMap(value);
        List<String> columnKeys = getAxisKeys(question.getCols());
        Map<String, Object> result = new LinkedHashMap<>();
        for (String rowKey : rowKeys) {
            Object row;
            switch (type) {
                case MATRIX_RADIO:
                    String columnKey = toText(source.get(rowKey));
                    row = columnKeys.contains(columnKey) ? columnKey : null;
                    break;
                case MATRIX_CHECKBOX:
                    row = emptyToNull(orderKeys(asKeys(source.get(rowKey)), columnKeys));
                    break;
                case MATRIX_RATE:
                    row = normalizeRate(source.get(rowKey));
                    break;
                case MATRIX_SCALE:
                case MATRIX_SLIDER:
                    row = toCanonicalDecimal(source.get(rowKey));
                    break;
                default:
                    row = normalizeCells(question, question.getCols(), source.get(rowKey));
            }
            if (row != null) {
                result.put(rowKey, row);
            }
        }
        return emptyToNull(result);
    }

    /**
     * 归一化一行单元格或一组填空项，未答的格不出现
     */
    private static Map<String, Object> normalizeCells(SurveyQuestion question, List<SurveyAxis> axes, Object value) {
        Map<String, Object> source = asMap(value);
        Map<String, Object> result = new LinkedHashMap<>();
        for (SurveyAxis axis : CollUtil.emptyIfNull(axes)) {
            Object cell = normalizeCell(question, axis, source.get(axis.getKey()));
            if (cell != null) {
                result.put(axis.getKey(), cell);
            }
        }
        return emptyToNull(result);
    }

    /**
     * 按单元格类型规范化矩阵单元格、填空项的值
     */
    private static Object normalizeCell(SurveyQuestion question, SurveyAxis axis, Object value) {
        switch (getCellType(question, axis)) {
            case NUMBER:
                return toCanonicalDecimal(value);
            case SELECT:
            case RADIO:
                String key = toText(value);
                return findOption(getCellOptions(question, axis), key) != null ? key : null;
            case CHECKBOX:
                return emptyToNull(orderKeys(asKeys(value), getOptionKeys(getCellOptions(question, axis))));
            default:
                return normalizeFormatText(isBlankQuestion(question) ? axis.getFormat() : null, value);
        }
    }

    /**
     * 归一化自增矩阵、子表单，空行剔除
     */
    private static List<Object> normalizeRows(SurveyQuestion question, SurveyQuestionTypeEnum type, Object value) {
        List<Object> rows = new ArrayList<>();
        for (Object item : asList(value)) {
            Map<String, Object> row;
            if (type == SurveyQuestionTypeEnum.MATRIX_AUTO) {
                row = normalizeCells(question, question.getCols(), item);
            } else {
                row = new LinkedHashMap<>();
                for (SurveyQuestion child : CollUtil.emptyIfNull(question.getChildren())) {
                    Object cell = normalize(child, asMap(item).get(child.getKey()));
                    if (cell != null) {
                        row.put(child.getKey(), cell);
                    }
                }
            }
            if (CollUtil.isNotEmpty(row)) {
                rows.add(row);
            }
        }
        return emptyToNull(rows);
    }

    /**
     * 规范化上传的文件列表，忽略没有地址的文件
     */
    private static List<Object> normalizeFiles(Object value) {
        List<Object> files = new ArrayList<>();
        for (Object item : asList(value)) {
            Map<String, Object> source = asMap(item);
            String url = normalizeText(null, source.get("url"));
            if (url == null) {
                continue;
            }
            BigDecimal size = toCanonicalDecimal(source.get("size"));
            Map<String, Object> file = newMap("name", toText(source.get("name")));
            file.put("url", url);
            file.put("size", size != null ? size : BigDecimal.ZERO);
            files.add(file);
        }
        return emptyToNull(files);
    }

    /**
     * 规范化定位答案，经纬度任一无效时返回空
     */
    private static Map<String, Object> normalizeLocation(Object value) {
        BigDecimal lng = toCanonicalDecimal(asMap(value).get("lng"));
        BigDecimal lat = toCanonicalDecimal(asMap(value).get("lat"));
        if (lng == null || lat == null) {
            return null;
        }
        Map<String, Object> result = newMap("lng", lng);
        result.put("lat", lat);
        result.put("addr", SurveyTextUtils.trimBlank(toText(asMap(value).get("addr"))));
        return result;
    }

    /**
     * 创建有序 Map，保证答案 JSON 的字段顺序稳定
     */
    private static Map<String, Object> newMap(String key, Object value) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(key, value);
        return map;
    }

    /**
     * 空列表转为空值，表示未作答
     */
    private static <T> List<T> emptyToNull(List<T> list) {
        return list.isEmpty() ? null : list;
    }

    /**
     * 空 Map 转为空值，表示未作答
     */
    private static Map<String, Object> emptyToNull(Map<String, Object> map) {
        return map.isEmpty() ? null : map;
    }

}
