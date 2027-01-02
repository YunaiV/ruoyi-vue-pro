package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCellTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyDateGranularityEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 问卷取值工具类：数字、Map、数组与题目属性的宽松读取
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyValueUtils {

    /**
     * 评分、NPS 题的属性名：各分值的释义与追问设置，Key 为分值
     */
    public static final String PROP_SCORE_CONFIGS = "scoreConfigs";
    /**
     * 单值输入题的属性名：答案是否不可与其它有效答卷重复
     */
    public static final String PROP_NOT_REPEAT = "notRepeat";
    /**
     * 成员、部门选择题与图片热点的属性名：是否可以多选
     */
    public static final String PROP_MULTIPLE = "multiple";
    /**
     * 手机号题的属性名：是否需要短信验证码校验
     */
    public static final String PROP_VERIFY_SMS = "verifySms";
    /**
     * 选择题的属性名：作答页是否展示实时票数
     */
    public static final String PROP_SHOW_VOTE_COUNT = "showVoteCount";
    /**
     * 选择题的属性名：作答页是否展示占比进度条
     */
    public static final String PROP_SHOW_VOTE_PERCENT = "showVotePercent";
    /**
     * 单行、多行文本题的属性名：自定义正则
     */
    public static final String PROP_PATTERN = "pattern";
    /**
     * 单行、多行文本题的属性名：自定义正则不匹配时的提示
     */
    public static final String PROP_PATTERN_MESSAGE = "patternMessage";
    /**
     * 新答卷的默认值；选择题为选项 Key，多选为选项 Key 数组
     */
    public static final String PROP_DEFAULT_VALUE = "defaultValue";
    /**
     * 选择题的属性名：选中「填写」选项时，补充内容是否必填
     */
    public static final String PROP_OTHER_REQUIRED = "otherRequired";
    /**
     * 选择题的属性名：补充内容的格式，参见 {@link SurveyFormatUtils#TEXT_FORMATS}
     */
    public static final String PROP_OTHER_FORMAT = "otherFormat";
    /**
     * 选择题的属性名：补充内容的最少字数
     */
    public static final String PROP_OTHER_MIN_LENGTH = "otherMinLength";
    /**
     * 选择题的属性名：补充内容的最多字数
     */
    public static final String PROP_OTHER_MAX_LENGTH = "otherMaxLength";
    /**
     * 选择题的属性名：补充内容的占位提示
     */
    public static final String PROP_OTHER_PLACEHOLDER = "otherPlaceholder";
    /**
     * 可设名额题型的属性名：选项或时段满额时展示的文案，纯文本；为空时展示「已满」
     */
    public static final String PROP_QUOTA_FULL_TEXT = "quotaFullText";
    /**
     * 日期题的属性名：填写粒度，参见 {@link SurveyDateGranularityEnum}
     */
    public static final String PROP_GRANULARITY = "granularity";
    /**
     * 日期题的属性名：新答卷是否默认为当前时间，优先于默认值
     */
    public static final String PROP_DEFAULT_NOW = "defaultNow";
    /**
     * 日期区间题的属性名：结束日期与开始日期最多相差的天数，不大于 0 时不限制
     */
    public static final String PROP_MAX_SPAN_DAYS = "maxSpanDays";
    /**
     * 单行文本题的属性名：填写页是否支持扫码或识图填写
     */
    public static final String PROP_SCAN_ENABLED = "scanEnabled";
    /**
     * 颜色选择题的属性名：预设色板，元素为 #RRGGBB
     */
    public static final String PROP_PRESETS = "presets";
    /**
     * 图片热点的属性名：底图地址
     */
    public static final String PROP_IMAGE = "image";
    /**
     * 图片轮播的属性名：图片列表，元素为 {url, caption, link}
     */
    public static final String PROP_IMAGES = "images";
    /**
     * 文件上传，单行、多行文本题的属性名：OCR 识图填表配置，格式为 {enabled, scene, mappings: [{field, targetKey}]}
     */
    public static final String PROP_OCR = "ocr";

    /**
     * 普通十进制数字文本，整数、小数部分均不超过 40 位，不支持科学计数法
     */
    private static final Pattern NUMBER_PATTERN = Pattern.compile("-?\\d{1,40}(\\.\\d{1,40})?");
    /**
     * 绝对值须小于它，对应 decimal(18,4)
     */
    private static final BigDecimal STORABLE_LIMIT = new BigDecimal("100000000000000");
    /**
     * 编号的最大值
     */
    private static final BigDecimal ID_LIMIT = BigDecimal.valueOf(Long.MAX_VALUE);

    /**
     * 转十进制数；仅接受有限数值与普通十进制文本，其余返回 null
     */
    public static BigDecimal toDecimal(Object value) {
        if (value instanceof BigDecimal) {
            return (BigDecimal) value;
        }
        if (value instanceof Number) {
            double number = ((Number) value).doubleValue();
            return Double.isNaN(number) || Double.isInfinite(number) ? null : new BigDecimal(value.toString());
        }
        if (value instanceof String && NUMBER_PATTERN.matcher((String) value).matches()) {
            return new BigDecimal((String) value);
        }
        return null;
    }

    /**
     * 去尾零后的普通十进制文本
     */
    public static String formatNumber(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    /**
     * 转规范数值：去尾零，且不出现科学计数法
     */
    public static BigDecimal toCanonicalDecimal(Object value) {
        BigDecimal number = toDecimal(value);
        return number != null ? new BigDecimal(formatNumber(number)) : null;
    }

    /**
     * 绝对值是否在 decimal(18,4) 可存范围内
     */
    public static boolean isStorable(BigDecimal value) {
        return value.abs().compareTo(STORABLE_LIMIT) < 0;
    }

    /**
     * 标量转文本；数字去尾零，对象与数组返回空串
     */
    public static String toText(Object value) {
        if (value instanceof String) {
            return (String) value;
        }
        if (value instanceof Boolean) {
            return value.toString();
        }
        BigDecimal number = toDecimal(value);
        return number != null ? formatNumber(number) : "";
    }

    /**
     * 按 Map 读取，形态不符时返回空 Map
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> asMap(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : Collections.<String, Object>emptyMap();
    }

    /**
     * 按数组读取，形态不符时返回空列表
     */
    public static List<Object> asList(Object value) {
        return value instanceof Collection ? new ArrayList<>((Collection<?>) value) : Collections.emptyList();
    }

    /**
     * 按 Key 数组读取，去空去重并保持顺序
     */
    public static List<String> asKeys(Object value) {
        List<String> keys = new ArrayList<>();
        for (Object item : asList(value)) {
            String key = toText(item);
            if (!key.isEmpty() && !keys.contains(key)) {
                keys.add(key);
            }
        }
        return keys;
    }

    /**
     * 转编号；不是正整数时返回 null
     */
    public static Long toId(Object value) {
        BigDecimal number = toCanonicalDecimal(value);
        return number != null && number.signum() > 0 && number.scale() <= 0 && number.compareTo(ID_LIMIT) <= 0
                ? number.longValue() : null;
    }

    /**
     * 是否为空值：null、空白串，以及元素全部为空的数组或对象
     */
    public static boolean isEmptyValue(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof String) {
            return SurveyTextUtils.isBlank((String) value);
        }
        if (value instanceof Collection) {
            return ((Collection<?>) value).stream().allMatch(SurveyValueUtils::isEmptyValue);
        }
        if (value instanceof Map) {
            return ((Map<?, ?>) value).values().stream().allMatch(SurveyValueUtils::isEmptyValue);
        }
        return false;
    }

    /**
     * 获得题目属性
     */
    public static Object getProp(SurveyQuestion question, String name) {
        return question.getProps() != null ? question.getProps().get(name) : null;
    }

    /**
     * 获得数字属性，未设置或不是数字时返回空
     */
    public static BigDecimal getDecimalProp(SurveyQuestion question, String name) {
        return toDecimal(getProp(question, name));
    }

    /**
     * 读取整数属性，缺省或非数字时返回默认值
     */
    public static int getIntProp(SurveyQuestion question, String name, int defaultValue) {
        BigDecimal value = getDecimalProp(question, name);
        return value != null ? value.intValue() : defaultValue;
    }

    /**
     * 判断开关属性是否开启
     */
    public static boolean isTrueProp(SurveyQuestion question, String name) {
        return Boolean.TRUE.equals(getProp(question, name));
    }

    /**
     * 判断题目是否只能选择 1 个选项；图片热点由是否多选的属性决定
     */
    public static boolean isSingleChoice(SurveyQuestion question) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        return type != null && type.isChoice() && !isMultiChoice(question);
    }

    /**
     * 判断题目是否可以选择多个选项；图片热点由是否多选的属性决定
     */
    public static boolean isMultiChoice(SurveyQuestion question) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        return type != null && (type.isMultiChoice()
                || (type == SurveyQuestionTypeEnum.IMAGE_HOTSPOT && isTrueProp(question, PROP_MULTIPLE)));
    }

    /**
     * 获得日期题的填写粒度；未设置或不支持时按年月日处理
     */
    public static SurveyDateGranularityEnum getDateGranularity(SurveyQuestion question) {
        return ObjUtil.defaultIfNull(SurveyDateGranularityEnum.of(toText(getProp(question, PROP_GRANULARITY))),
                SurveyDateGranularityEnum.DATE);
    }

    /**
     * 判断选择题是否在作答页展示实时票数或占比
     */
    public static boolean isVoteStatShown(SurveyQuestion question) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        return type != null && type.isVoteStatSupported()
                && (isTrueProp(question, PROP_SHOW_VOTE_COUNT) || isTrueProp(question, PROP_SHOW_VOTE_PERCENT));
    }

    /**
     * 判断题目是否在公开报表、公开投票结果中展示统计；未设置时展示，兼容历史问卷
     */
    public static boolean isStatEnabled(SurveyQuestion question) {
        return !Boolean.FALSE.equals(question.getStatEnabled());
    }

    /**
     * 判断手机号题是否需要短信验证码校验
     */
    public static boolean isVerifySms(SurveyQuestion question) {
        return SurveyQuestionTypeEnum.INPUT_MOBILE.getType().equals(question.getType())
                && isTrueProp(question, PROP_VERIFY_SMS);
    }

    /**
     * 判断题目是否开启了 OCR 识图填表
     */
    public static boolean isOcrEnabled(SurveyQuestion question) {
        return Boolean.TRUE.equals(asMap(getProp(question, PROP_OCR)).get("enabled"));
    }

    /**
     * 获得题目的 OCR 识别场景，未设置或不支持时返回空
     */
    public static SurveyOcrSceneEnum getOcrScene(SurveyQuestion question) {
        return SurveyOcrSceneEnum.of(toText(asMap(getProp(question, PROP_OCR)).get("scene")));
    }

    /**
     * 获得评分、NPS 答案的分值；兼容纯数值与 {value, reason} 两种形态
     *
     * @param raw 答案
     * @return 规范化的分值；不是数值时返回 null
     */
    public static BigDecimal getScoreValue(Object raw) {
        return toCanonicalDecimal(raw instanceof Map ? ((Map<?, ?>) raw).get("value") : raw);
    }

    /**
     * 获得评分、NPS 答案的补充说明，已去除首尾空白
     *
     * @param raw 答案
     * @return 补充说明；纯数值答案或内容为空时返回 null
     */
    public static String getScoreReason(Object raw) {
        String reason = SurveyTextUtils.trimBlank(toText(asMap(raw).get("reason")));
        return reason.isEmpty() ? null : reason;
    }

    /**
     * 获得评分、NPS 题指定分值的释义与追问设置
     *
     * @param question 题目
     * @param value 分值，可为空
     * @return 分值设置；未设置时返回空 Map
     */
    public static Map<String, Object> getScoreConfig(SurveyQuestion question, BigDecimal value) {
        return value != null ? asMap(asMap(getProp(question, PROP_SCORE_CONFIGS)).get(formatNumber(value)))
                : Collections.<String, Object>emptyMap();
    }

    /**
     * 判断评分、NPS 题的指定分值是否开启追问
     */
    public static boolean isScoreInputShown(SurveyQuestion question, BigDecimal value) {
        return Boolean.TRUE.equals(getScoreConfig(question, value).get("showInput"));
    }

    /**
     * 判断评分、NPS 题是否有任一分值开启追问
     */
    public static boolean hasScoreInput(SurveyQuestion question) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        return (type == SurveyQuestionTypeEnum.RATE || type == SurveyQuestionTypeEnum.NPS)
                && asMap(getProp(question, PROP_SCORE_CONFIGS)).values().stream()
                .anyMatch(config -> Boolean.TRUE.equals(asMap(config).get("showInput")));
    }

    /**
     * 判断选项是否为动态选项，即来自系统字典或外部接口；级联只支持外部接口
     */
    public static boolean isDynamicOption(SurveyQuestion question) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        SurveyOptionSourceEnum source = SurveyOptionSourceEnum.of(question.getOptionSource());
        if (type == SurveyQuestionTypeEnum.CASCADER) {
            return source == SurveyOptionSourceEnum.HTTP;
        }
        return type != null && type.isDynamicOptionSupported()
                && ObjectUtils.equalsAny(source, SurveyOptionSourceEnum.DICT, SurveyOptionSourceEnum.HTTP);
    }

    /**
     * 获得选项的 Key 列表，不包含下级选项
     */
    public static List<String> getOptionKeys(List<SurveyOption> options) {
        List<String> keys = new ArrayList<>();
        for (SurveyOption option : CollUtil.emptyIfNull(options)) {
            keys.add(option.getKey());
        }
        return keys;
    }

    /**
     * 获得行列的 Key 列表
     */
    public static List<String> getAxisKeys(List<SurveyAxis> axes) {
        List<String> keys = new ArrayList<>();
        for (SurveyAxis axis : CollUtil.emptyIfNull(axes)) {
            keys.add(axis.getKey());
        }
        return keys;
    }

    /**
     * 按 Key 查找选项，不查找下级选项
     */
    public static SurveyOption findOption(List<SurveyOption> options, String key) {
        return CollUtil.findOne(CollUtil.emptyIfNull(options), option -> key != null && key.equals(option.getKey()));
    }

    /**
     * 按 Key 查找行列
     */
    public static SurveyAxis findAxis(List<SurveyAxis> axes, String key) {
        return CollUtil.findOne(CollUtil.emptyIfNull(axes), axis -> key != null && key.equals(axis.getKey()));
    }

    /**
     * 按 Key 查找题目
     */
    public static SurveyQuestion findQuestion(List<SurveyQuestion> questions, String key) {
        return CollUtil.findOne(CollUtil.emptyIfNull(questions),
                question -> key != null && key.equals(question.getKey()));
    }

    /**
     * 获得单元格选项；矩阵下拉的列没有自己的选项时，用题目的公共选项
     *
     * @param question 题目
     * @param col 列，可为空
     * @return 选项；文本、数字、日期列返回空列表
     */
    public static List<SurveyOption> getCellOptions(SurveyQuestion question, SurveyAxis col) {
        if (col != null && CollUtil.isNotEmpty(col.getOptions())) {
            return col.getOptions();
        }
        return SurveyQuestionTypeEnum.MATRIX_SELECT.getType().equals(question.getType())
                ? CollUtil.emptyIfNull(question.getOptions()) : Collections.<SurveyOption>emptyList();
    }

    /**
     * 获得单元格类型
     *
     * @param question 题目
     * @param axis 矩阵列或填空项
     * @return 单元格类型；未知时按文本处理
     */
    public static SurveyCellTypeEnum getCellType(SurveyQuestion question, SurveyAxis axis) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null) {
            return SurveyCellTypeEnum.TEXT;
        }
        SurveyCellTypeEnum axisType = ObjUtil.defaultIfNull(SurveyCellTypeEnum.of(axis.getType()), SurveyCellTypeEnum.TEXT);
        switch (type) {
            case MATRIX_NUMBER:
                return SurveyCellTypeEnum.NUMBER;
            case MATRIX_SELECT:
                return SurveyCellTypeEnum.SELECT;
            case MULTI_BLANK:
            case HORZ_BLANK:
                return axisType == SurveyCellTypeEnum.NUMBER ? SurveyCellTypeEnum.NUMBER : SurveyCellTypeEnum.TEXT;
            case MATRIX_MIXED:
            case MATRIX_AUTO:
                return axisType;
            default:
                return SurveyCellTypeEnum.TEXT;
        }
    }

    /**
     * 判断是否为多项填空、横向填空
     */
    public static boolean isBlankQuestion(SurveyQuestion question) {
        return SurveyQuestionTypeEnum.MULTI_BLANK.getType().equals(question.getType())
                || SurveyQuestionTypeEnum.HORZ_BLANK.getType().equals(question.getType());
    }

    /**
     * 获得填空项的纯文本名称，名称为空时按序号返回，例如「第 2 空」
     *
     * @param blank 填空项
     * @param index 填空项的下标，从 0 开始
     * @return 名称
     */
    public static String getBlankLabel(SurveyAxis blank, int index) {
        return StrUtil.emptyToDefault(SurveyTextUtils.toPlainText(blank.getLabel()), "第 " + (index + 1) + " 空");
    }

}
