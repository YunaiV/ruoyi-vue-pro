package cn.iocoder.yudao.module.survey.framework.engine.core.answer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyDateGranularityEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyNumberRule;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyPatternUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import lombok.AllArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyFormatUtils.*;
import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.*;

/**
 * 单题答案校验器
 *
 * 题目必填时，填空、固定矩阵的每一项都必填；题目非必填时，按行、列、填空项自己的必填标记
 *
 * @author 芋道源码
 */
public class SurveyAnswerValidator {

    /**
     * 自增矩阵、子表单的行数上限
     */
    public static final int MAX_DYNAMIC_ROWS = 50;
    /**
     * 单题最大文件数
     */
    public static final int MAX_UPLOAD_COUNT = 9;
    /**
     * 评分、NPS 补充说明的最大码点数
     */
    public static final int MAX_SCORE_REASON_LENGTH = 500;
    /**
     * 选项补充内容的最大码点数，与填写页输入框的限制一致
     */
    public static final int MAX_OTHER_TEXT_LENGTH = 500;
    /**
     * 填空项字数限制的上限，与设计器中文本题的字数上限一致
     */
    public static final int MAX_TEXT_LENGTH = 10000;
    /**
     * 错误编码：必填项未填
     */
    public static final String CODE_REQUIRED = "REQUIRED";

    /**
     * 比重题各项之和的要求值
     */
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    /**
     * 1 MB 对应的字节数
     */
    private static final BigDecimal BYTES_PER_MB = new BigDecimal("1048576");

    /**
     * 错误提示：答案格式不正确
     */
    private static final String INVALID_FORMAT = "格式不正确";
    /**
     * 错误提示：不匹配自定义正则，且题目没有设置提示
     */
    private static final String INVALID_PATTERN = "内容不符合要求的格式";
    /**
     * 错误提示：包含无效的选项
     */
    private static final String INVALID_OPTION = "包含无效的选项";

    /**
     * 被校验的题目
     */
    private final SurveyQuestion rootQuestion;
    /**
     * 提示前缀，含题号与标题
     */
    private final String prefix;
    /**
     * 已收集的错误
     */
    private final List<SurveyAnswerError> errors = new ArrayList<>();

    SurveyAnswerValidator(SurveyQuestion question, String prefix) {
        this.rootQuestion = question;
        this.prefix = prefix;
    }

    /**
     * 错误所在位置
     *
     * @author 芋道源码
     */
    @AllArgsConstructor
    private static class Location {

        /**
         * 行 Key；不涉及行时为空串
         */
        private final String rowKey;
        /**
         * 列 Key；不涉及列时为空串
         */
        private final String columnKey;
        /**
         * 位置文案，拼在题目标题之后
         */
        private final String label;

    }

    /**
     * 校验答案
     *
     * @param raw 原始答案
     * @param optionKeys 有效选项 Key，为空时取题目的全部选项
     * @param rowKeys 有效矩阵行 Key，为空时取题目的全部行
     * @return 错误列表
     */
    List<SurveyAnswerError> validate(Object raw, List<String> optionKeys, List<String> rowKeys) {
        validateValue(rootQuestion, raw, optionKeys, rowKeys, new Location("", "", ""));
        return errors;
    }

    /**
     * 按题型校验答案的格式与限制
     */
    private void validateValue(SurveyQuestion question, Object raw, List<String> optionKeys, List<String> rowKeys,
                               Location location) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null) {
            return;
        }
        // 1. 整题未答：必填时只报一条；填空与固定矩阵继续检查各项自己的必填标记
        boolean unanswered = isUnanswered(type, raw);
        if (unanswered && Boolean.TRUE.equals(question.getRequired())) {
            addError(CODE_REQUIRED, "不能为空", location);
            return;
        }
        if (type.isFixedMatrix()) {
            validateMatrix(question, type, raw, rowKeys != null ? rowKeys : getAxisKeys(question.getRows()), unanswered);
            return;
        }
        if (type == SurveyQuestionTypeEnum.MULTI_BLANK || type == SurveyQuestionTypeEnum.HORZ_BLANK) {
            validateCells(question, question.getBlanks(), raw, Boolean.TRUE.equals(question.getRequired()), "", "");
            return;
        }
        if (unanswered) {
            return;
        }
        // 2. 已答：按题型校验
        List<String> options = optionKeys != null ? optionKeys : getOptionKeys(question.getOptions());
        if (type.isChoice()) {
            validateChoice(question, raw, options, location);
            return;
        }
        if (type == SurveyQuestionTypeEnum.RATE || type == SurveyQuestionTypeEnum.NPS) {
            validateScore(question, raw, location);
            return;
        }
        if (type.isNumber()) {
            validateNumber(SurveyNumberRule.of(question), raw, location);
            return;
        }
        if (type.isText()) {
            validateText(question, type, raw, location);
            return;
        }
        switch (type) {
            case CASCADER:
                validateCascader(question, raw, location);
                break;
            case ADDRESS:
                validateAddress(question, raw, location);
                break;
            case USER_SELECT:
            case DEPT_SELECT:
                validateOrganizationSelect(question, raw, location);
                break;
            case SORT:
                validateSort(raw, options, location);
                break;
            case PROPORTION:
                validateProportion(raw, options, location);
                break;
            case DATE:
            case TIME:
                validateDateOrTime(question, type, raw, location);
                break;
            case DATE_RANGE:
                validateDateRange(question, raw, location);
                break;
            case MATRIX_AUTO:
            case SUBFORM:
                validateRows(question, type, raw);
                break;
            case BOOKING:
                String date = toText(asMap(raw).get("date"));
                String slot = toText(asMap(raw).get("slot"));
                if (!isBookingDate(date) || !isBookingSlot(slot)) {
                    addError("FORMAT", "预约时段" + INVALID_FORMAT, location);
                }
                break;
            case UPLOAD:
                validateFiles(question, raw, location);
                break;
            case SIGNATURE:
                if (!(raw instanceof String) || !isUrl((String) raw)
                        || !isAcceptedFile((String) raw, true, Collections.emptyList())) {
                    addError("FILE", "签名图片地址不正确", location);
                }
                break;
            case LOCATION:
                validateLocation(raw, location);
                break;
            default:
                break;
        }
    }

    /**
     * 是否未答；选择类只看选中项，级联只看路径，成员、部门只看编号，评分、NPS 只看分值，星级 0 分等同未评
     */
    private static boolean isUnanswered(SurveyQuestionTypeEnum type, Object raw) {
        if (raw instanceof Map && (type == SurveyQuestionTypeEnum.RATE || type == SurveyQuestionTypeEnum.NPS)) {
            return isUnanswered(type, ((Map<?, ?>) raw).get("value"));
        }
        if (raw instanceof Map && type.isChoice()) {
            return isEmptyValue(((Map<?, ?>) raw).get("keys"));
        }
        if (raw instanceof Map && (type == SurveyQuestionTypeEnum.CASCADER || type == SurveyQuestionTypeEnum.ADDRESS)) {
            return isEmptyValue(((Map<?, ?>) raw).get("paths"));
        }
        if (raw instanceof Map && type.isOrganizationSelect()) {
            return isEmptyValue(((Map<?, ?>) raw).get("ids"));
        }
        return isEmptyValue(raw) || (type == SurveyQuestionTypeEnum.RATE && isZero(raw));
    }

    /**
     * 判断值是否为数字 0
     */
    private static boolean isZero(Object raw) {
        BigDecimal number = toDecimal(raw);
        return number != null && number.signum() == 0;
    }

    /**
     * 校验文本题的格式与字数
     */
    private void validateText(SurveyQuestion question, SurveyQuestionTypeEnum type, Object raw, Location location) {
        String text = SurveyAnswerNormalizer.normalizeText(question.getType(), raw);
        if (text == null) {
            addError("FORMAT", INVALID_FORMAT, location);
            return;
        }
        boolean valid = true;
        switch (type) {
            case INPUT_MOBILE:
                valid = isMobile(text);
                break;
            case INPUT_EMAIL:
                valid = isEmail(text);
                break;
            case INPUT_ID_CARD:
                valid = isIdCard(text);
                break;
            case COLOR:
                valid = isColor(text);
                break;
            default:
                if (FORMAT_URL.equals(getProp(question, "format"))) {
                    valid = isUrl(text);
                }
        }
        if (!valid) {
            addError("FORMAT", INVALID_FORMAT, location);
            return;
        }
        if (type == SurveyQuestionTypeEnum.COLOR) {
            return;
        }
        // 自定义正则只用于单行、多行文本
        String pattern = type.isPii() ? "" : toText(getProp(question, PROP_PATTERN));
        if (!pattern.isEmpty() && !SurveyPatternUtils.isMatched(pattern, text)) {
            String message = SurveyTextUtils.trimBlank(toText(getProp(question, PROP_PATTERN_MESSAGE)));
            addError("FORMAT", message.isEmpty() ? INVALID_PATTERN : message, location);
            return;
        }
        int length = SurveyTextUtils.getCodePointLength(text);
        int minLength = getIntProp(question, "minLength", 0);
        int maxLength = getIntProp(question, "maxLength", 0);
        if (length < minLength) {
            addError("LENGTH", "至少输入 " + minLength + " 个字", location);
        } else if (maxLength > 0 && length > maxLength) {
            addError("LENGTH", "最多输入 " + maxLength + " 个字", location);
        }
    }

    /**
     * 校验评分、NPS 的分值，以及该分值开启追问时的补充说明
     */
    private void validateScore(SurveyQuestion question, Object raw, Location location) {
        // 1. 校验分值
        validateNumber(SurveyNumberRule.of(question), raw instanceof Map ? asMap(raw).get("value") : raw, location);
        // 2. 校验补充说明；分值未开启追问时，多余的内容由归一化丢弃
        BigDecimal value = getScoreValue(raw);
        if (!isScoreInputShown(question, value)) {
            return;
        }
        String reason = getScoreReason(raw);
        if (reason == null) {
            if (Boolean.TRUE.equals(getScoreConfig(question, value).get("required"))) {
                addError(CODE_REQUIRED, "请填写补充说明", location);
            }
        } else if (SurveyTextUtils.getCodePointLength(reason) > MAX_SCORE_REASON_LENGTH) {
            addError("LENGTH", "补充说明最多输入 " + MAX_SCORE_REASON_LENGTH + " 个字", location);
        }
    }

    /**
     * 校验数字的格式、范围与精度
     */
    private void validateNumber(SurveyNumberRule rule, Object raw, Location location) {
        BigDecimal number = toCanonicalDecimal(raw);
        if (number == null) {
            addError("FORMAT", INVALID_FORMAT, location);
        } else if (!isStorable(number)) {
            addError("RANGE", "数值超出范围", location);
        } else if (rule.getMin() != null && number.compareTo(rule.getMin()) < 0) {
            addError("RANGE", "不能小于 " + formatNumber(rule.getMin()), location);
        } else if (rule.getMax() != null && number.compareTo(rule.getMax()) > 0) {
            addError("RANGE", "不能大于 " + formatNumber(rule.getMax()), location);
        } else if (rule.getStep() != null) {
            if (number.subtract(rule.getStepBase()).remainder(rule.getStep()).signum() != 0) {
                addError("FORMAT", "取值不符合步长 " + formatNumber(rule.getStep()), location);
            }
        } else if (number.scale() > rule.getScale()) {
            addError("FORMAT", rule.getScale() == 0 ? "只能填写整数" : "最多保留 " + rule.getScale() + " 位小数", location);
        }
    }

    /**
     * 取值范围内是否有可填写的数值；取最接近 0 的合法值判断，它超出可存范围时其余值也会超出
     *
     * @param rule 数值规则
     * @return 是否有可填写的数值
     */
    public static boolean hasValidNumber(SurveyNumberRule rule) {
        BigDecimal min = rule.getMin();
        BigDecimal max = rule.getMax();
        boolean stepped = rule.getStep() != null;
        BigDecimal unit = stepped ? rule.getStep() : BigDecimal.ONE.movePointLeft(rule.getScale());
        BigDecimal base = stepped ? rule.getStepBase() : BigDecimal.ZERO;
        if (min != null && min.signum() > 0) {
            BigDecimal value = roundToUnit(min, unit, base, RoundingMode.CEILING);
            return isStorable(value) && (max == null || value.compareTo(max) <= 0);
        }
        if (max != null && max.signum() < 0) {
            BigDecimal value = roundToUnit(max, unit, base, RoundingMode.FLOOR);
            return isStorable(value) && (min == null || value.compareTo(min) >= 0);
        }
        return true;
    }

    /**
     * 从 base 起按 unit 递增，把数值取整到相邻的合法值
     */
    private static BigDecimal roundToUnit(BigDecimal value, BigDecimal unit, BigDecimal base, RoundingMode mode) {
        return value.subtract(base).divide(unit, 0, mode).multiply(unit).add(base);
    }

    /**
     * 校验选择题的选项、选择数量与补充文本
     */
    private void validateChoice(SurveyQuestion question, Object raw, List<String> options, Location location) {
        List<String> keys = asKeys(asMap(raw).get("keys"));
        int errorCount = errors.size();
        validateSelection(question, keys, options, location);
        // 选项与数量正确后，才检查补充内容，避免同时出现多条提示
        if (errors.size() == errorCount) {
            validateOtherTexts(question, keys, asMap(asMap(raw).get("texts")), location);
        }
    }

    /**
     * 校验选中的选项与数量
     */
    private void validateSelection(SurveyQuestion question, List<String> keys, List<String> options, Location location) {
        if (keys.isEmpty()) {
            addError("FORMAT", INVALID_FORMAT, location);
            return;
        }
        if (!options.containsAll(keys)) {
            addError("OPTION", INVALID_OPTION, location);
            return;
        }
        if (isSingleChoice(question)) {
            if (keys.size() > 1) {
                addError("COUNT", "只能选择 1 项", location);
            }
            return;
        }
        // 互斥项只能单独选择，且不受最少选择数限制
        boolean exclusive = CollUtil.emptyIfNull(question.getOptions()).stream()
                .anyMatch(option -> Boolean.TRUE.equals(option.getExclusive()) && keys.contains(option.getKey()));
        if (exclusive) {
            if (keys.size() > 1) {
                addError("OPTION", "互斥选项不能与其他选项同时选择", location);
            }
            return;
        }
        // 选项关联可能让有效选项少于最少选择数，此时全选即可
        int minSelect = Math.min(getIntProp(question, "minSelect", 0), options.size());
        int maxSelect = getIntProp(question, "maxSelect", 0);
        if (keys.size() < minSelect) {
            addError("COUNT", "至少选择 " + minSelect + " 项", location);
        } else if (maxSelect > 0 && keys.size() > maxSelect) {
            addError("COUNT", "最多选择 " + maxSelect + " 项", location);
        }
    }

    /**
     * 校验选中选项的补充内容；没有设置 otherRequired 时可以不填
     */
    private void validateOtherTexts(SurveyQuestion question, List<String> keys, Map<String, Object> texts,
                                    Location location) {
        int minLength = getIntProp(question, PROP_OTHER_MIN_LENGTH, 0);
        int maxLength = getIntProp(question, PROP_OTHER_MAX_LENGTH, 0);
        for (String key : keys) {
            SurveyOption option = findOption(question.getOptions(), key);
            if (option == null || !Boolean.TRUE.equals(option.getOther())) {
                continue;
            }
            String text = SurveyAnswerNormalizer.normalizeOtherText(question, texts.get(key));
            int length = text != null ? SurveyTextUtils.getCodePointLength(text) : 0;
            if (text == null) {
                if (!isTrueProp(question, PROP_OTHER_REQUIRED)) {
                    continue;
                }
                addError(CODE_REQUIRED, "请填写补充说明", location);
            } else if (!isFormatMatched(toText(getProp(question, PROP_OTHER_FORMAT)), text)) {
                addError("FORMAT", "补充说明" + INVALID_FORMAT, location);
            } else if (length < minLength) {
                addError("LENGTH", "补充说明至少输入 " + minLength + " 个字", location);
            } else if (maxLength > 0 && length > maxLength) {
                addError("LENGTH", "补充说明最多输入 " + maxLength + " 个字", location);
            } else {
                continue;
            }
            return;
        }
    }

    /**
     * 校验级联题的选择路径
     */
    private void validateCascader(SurveyQuestion question, Object raw, Location location) {
        List<Object> paths = asList(asMap(raw).get("paths"));
        if (paths.isEmpty()) {
            addError("FORMAT", INVALID_FORMAT, location);
            return;
        }
        List<SurveyOption> options = question.getOptions();
        for (Object item : paths) {
            SurveyOption option = findOption(options, toText(item));
            if (option == null) {
                addError("OPTION", INVALID_OPTION, location);
                return;
            }
            options = option.getChildren();
        }
        if (CollUtil.isNotEmpty(options)) {
            addError("FORMAT", "请选择到最后一级", location);
        }
    }

    /**
     * 校验地址题的层级与编码
     */
    private void validateAddress(SurveyQuestion question, Object raw, Location location) {
        List<Object> paths = asList(asMap(raw).get("paths"));
        int level = getIntProp(question, "level", 3);
        // 部分地级市没有下级区县，三级地址允许只选到市
        boolean valid = paths.size() <= level && paths.size() >= Math.min(level, 2)
                && paths.stream().allMatch(item -> toText(item).matches("\\d{1,12}"));
        if (!valid) {
            addError("FORMAT", INVALID_FORMAT, location);
        }
    }

    /**
     * 校验成员、部门选择题的编号格式与选择数量；是否存在、是否启用由提交逻辑校验
     */
    private void validateOrganizationSelect(SurveyQuestion question, Object raw, Location location) {
        List<Object> ids = asList(asMap(raw).get("ids"));
        if (ids.isEmpty() || ids.stream().anyMatch(id -> toId(id) == null)) {
            addError("FORMAT", INVALID_FORMAT, location);
        } else if (!isTrueProp(question, PROP_MULTIPLE) && asKeys(ids).size() > 1) {
            addError("COUNT", "只能选择 1 项", location);
        }
    }

    /**
     * 校验排序题的选项与排序数量
     */
    private void validateSort(Object raw, List<String> options, Location location) {
        List<Object> items = asList(raw);
        List<String> keys = asKeys(raw);
        if (items.isEmpty()) {
            addError("FORMAT", INVALID_FORMAT, location);
        } else if (!options.containsAll(keys)) {
            addError("OPTION", INVALID_OPTION, location);
        } else if (items.size() != options.size() || keys.size() != options.size()) {
            addError("COUNT", "需要对全部选项排序", location);
        }
    }

    /**
     * 校验比重题的选项与合计
     */
    private void validateProportion(Object raw, List<String> options, Location location) {
        if (!(raw instanceof Map)) {
            addError("FORMAT", INVALID_FORMAT, location);
            return;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<String, Object> entry : asMap(raw).entrySet()) {
            if (isEmptyValue(entry.getValue())) {
                continue;
            }
            if (!options.contains(entry.getKey())) {
                addError("OPTION", INVALID_OPTION, location);
                return;
            }
            BigDecimal number = toCanonicalDecimal(entry.getValue());
            if (number == null || number.signum() < 0 || number.scale() > 2) {
                addError("FORMAT", "各项须为不小于 0 且最多 2 位小数的数字", location);
                return;
            }
            total = total.add(number);
        }
        if (total.compareTo(HUNDRED) != 0) {
            addError("TOTAL", "各项合计必须等于 100", location);
        }
    }

    /**
     * 校验日期或时间的格式与范围
     */
    private void validateDateOrTime(SurveyQuestion question, SurveyQuestionTypeEnum type, Object raw, Location location) {
        boolean time = type == SurveyQuestionTypeEnum.TIME;
        String text = toText(raw);
        if (time ? !isTime(text) : !isDate(text, getDateGranularity(question))) {
            addError("FORMAT", INVALID_FORMAT, location);
            return;
        }
        validateDateRangeProps(question, text, text, time, location);
    }

    /**
     * 校验日期区间的格式、先后与范围
     */
    private void validateDateRange(SurveyQuestion question, Object raw, Location location) {
        String start = toText(asMap(raw).get("start"));
        String end = toText(asMap(raw).get("end"));
        if (!isDate(start) || !isDate(end)) {
            addError("FORMAT", INVALID_FORMAT, location);
        } else if (start.compareTo(end) > 0) {
            addError("RANGE", "开始日期不能晚于结束日期", location);
        } else {
            int errorCount = errors.size();
            validateDateRangeProps(question, start, end, false, location);
            int maxSpanDays = getIntProp(question, PROP_MAX_SPAN_DAYS, 0);
            if (errors.size() == errorCount && maxSpanDays > 0
                    && ChronoUnit.DAYS.between(LocalDate.parse(start), LocalDate.parse(end)) > maxSpanDays) {
                addError("RANGE", "日期跨度不能超过 " + maxSpanDays + " 天", location);
            }
        }
    }

    /**
     * 校验 min、max 属性；时间补齐秒后再比较，日期按两者共有的部分比较
     */
    private void validateDateRangeProps(SurveyQuestion question, String start, String end, boolean time, Location location) {
        String min = toText(getProp(question, "min"));
        String max = toText(getProp(question, "max"));
        if (!min.isEmpty() && (time ? padTime(start).compareTo(padTime(min)) : compareDate(start, min)) < 0) {
            addError("RANGE", "不能早于 " + min, location);
        } else if (!max.isEmpty() && (time ? padTime(end).compareTo(padTime(max)) : compareDate(end, max)) > 0) {
            addError("RANGE", "不能晚于 " + max, location);
        }
    }

    /**
     * 校验矩阵题，逐行检查必填与单元格
     */
    private void validateMatrix(SurveyQuestion question, SurveyQuestionTypeEnum type, Object raw, List<String> rowKeys,
                                boolean unanswered) {
        Location root = new Location("", "", "");
        if (!unanswered && !(raw instanceof Map)) {
            addError("FORMAT", INVALID_FORMAT, root);
            return;
        }
        Map<String, Object> source = asMap(raw);
        if (hasUnknownKey(source, rowKeys)) {
            addError("ROW", "包含无效的行", root);
        }
        for (SurveyAxis row : CollUtil.emptyIfNull(question.getRows())) {
            if (!rowKeys.contains(row.getKey())) {
                continue;
            }
            Object value = source.get(row.getKey());
            boolean required = Boolean.TRUE.equals(question.getRequired()) || Boolean.TRUE.equals(row.getRequired());
            String label = getAxisLabel(row);
            Location location = new Location(row.getKey(), "", "的「" + label + "」");
            switch (type) {
                case MATRIX_RADIO:
                case MATRIX_CHECKBOX:
                    validateMatrixChoice(question, type, value, required, location);
                    break;
                case MATRIX_SCALE:
                case MATRIX_RATE:
                case MATRIX_SLIDER:
                    if (isEmptyValue(value) || (type == SurveyQuestionTypeEnum.MATRIX_RATE && isZero(value))) {
                        addRequiredError(required, location);
                    } else {
                        validateNumber(SurveyNumberRule.of(question), value, location);
                    }
                    break;
                default:
                    validateCells(question, question.getCols(), value, required, row.getKey(), label);
            }
        }
    }

    /**
     * 校验矩阵选择题的一行
     */
    private void validateMatrixChoice(SurveyQuestion question, SurveyQuestionTypeEnum type, Object value,
                                      boolean required, Location location) {
        if (isEmptyValue(value)) {
            addRequiredError(required, location);
            return;
        }
        boolean multiple = type == SurveyQuestionTypeEnum.MATRIX_CHECKBOX;
        if (multiple != (value instanceof Collection)) {
            addError("FORMAT", INVALID_FORMAT, location);
            return;
        }
        List<String> keys = multiple ? asKeys(value) : Collections.singletonList(toText(value));
        if (!getAxisKeys(question.getCols()).containsAll(keys)) {
            addError("OPTION", INVALID_OPTION, location);
        }
    }

    /**
     * 校验一行单元格或一组填空项
     *
     * @param required 是否每格必填；为 false 时按列自己的必填标记
     * @param rowLabel 行文案，填空题为空串
     */
    private void validateCells(SurveyQuestion question, List<SurveyAxis> axes, Object raw, boolean required,
                               String rowKey, String rowLabel) {
        Location rowLocation = new Location(rowKey, "", rowLabel.isEmpty() ? "" : "的「" + rowLabel + "」");
        if (!isEmptyValue(raw) && !(raw instanceof Map)) {
            addError("FORMAT", INVALID_FORMAT, rowLocation);
            return;
        }
        Map<String, Object> source = asMap(raw);
        if (hasUnknownKey(source, getAxisKeys(axes))) {
            addError("OPTION", "包含无效的列", rowLocation);
        }
        boolean blankQuestion = isBlankQuestion(question);
        for (int i = 0; i < CollUtil.size(axes); i++) {
            SurveyAxis axis = axes.get(i);
            String axisLabel = blankQuestion ? getBlankLabel(axis, i) : getAxisLabel(axis);
            Location location = new Location(rowKey, axis.getKey(),
                    "的「" + (rowLabel.isEmpty() ? "" : rowLabel + " / ") + axisLabel + "」");
            validateCell(question, axis, source.get(axis.getKey()), required, location);
        }
    }

    /**
     * 校验矩阵单元格、填空项的必填、格式与限制
     */
    private void validateCell(SurveyQuestion question, SurveyAxis axis, Object value, boolean required, Location location) {
        if (isEmptyValue(value)) {
            addRequiredError(required || Boolean.TRUE.equals(axis.getRequired()), location);
            return;
        }
        switch (getCellType(question, axis)) {
            case NUMBER:
                validateNumber(SurveyNumberRule.of(question), value, location);
                break;
            case SELECT:
            case RADIO:
                if (findOption(getCellOptions(question, axis), toText(value)) == null) {
                    addError("OPTION", INVALID_OPTION, location);
                }
                break;
            case CHECKBOX:
                if (!(value instanceof Collection)) {
                    addError("FORMAT", INVALID_FORMAT, location);
                } else if (!getOptionKeys(getCellOptions(question, axis)).containsAll(asKeys(value))) {
                    addError("OPTION", INVALID_OPTION, location);
                }
                break;
            case DATE:
                if (!isDate(toText(value), SurveyDateGranularityEnum.DATE)) {
                    addError("FORMAT", INVALID_FORMAT, location);
                }
                break;
            default:
                if (!(value instanceof String)) {
                    addError("FORMAT", INVALID_FORMAT, location);
                } else if (isBlankQuestion(question)) {
                    validateBlankText(axis, value, location);
                }
        }
    }

    /**
     * 校验文本类型填空项的格式与字数，只提示首个不符合的限制
     */
    private void validateBlankText(SurveyAxis blank, Object value, Location location) {
        String text = SurveyAnswerNormalizer.normalizeFormatText(blank.getFormat(), value);
        if (text == null || !isFormatMatched(blank.getFormat(), text)) {
            addError("FORMAT", INVALID_FORMAT, location);
            return;
        }
        int length = SurveyTextUtils.getCodePointLength(text);
        int minLength = ObjUtil.defaultIfNull(blank.getMinLength(), 0);
        int maxLength = ObjUtil.defaultIfNull(blank.getMaxLength(), 0);
        if (length < minLength) {
            addError("LENGTH", "至少输入 " + minLength + " 个字", location);
        } else if (maxLength > 0 && length > maxLength) {
            addError("LENGTH", "最多输入 " + maxLength + " 个字", location);
        }
    }

    /**
     * 校验自增矩阵、子表单；空行不计数，也不校验
     */
    private void validateRows(SurveyQuestion question, SurveyQuestionTypeEnum type, Object raw) {
        Location root = new Location("", "", "");
        if (!(raw instanceof Collection)) {
            addError("FORMAT", INVALID_FORMAT, root);
            return;
        }
        // 1. 校验行数
        List<Object> rows = asList(raw);
        int count = (int) rows.stream().filter(row -> !isEmptyValue(row)).count();
        int minRows = getIntProp(question, "minRows", 0);
        int maxRows = Math.min(getIntProp(question, "maxRows", MAX_DYNAMIC_ROWS), MAX_DYNAMIC_ROWS);
        if (count > maxRows) {
            addError("COUNT", "最多填写 " + maxRows + " 行", root);
            return;
        }
        if (count < minRows) {
            addError("COUNT", "至少填写 " + minRows + " 行", root);
        }
        // 2. 逐行校验
        for (int i = 0; i < rows.size(); i++) {
            if (isEmptyValue(rows.get(i))) {
                continue;
            }
            String rowKey = "#" + (i + 1);
            String rowLabel = "第 " + (i + 1) + " 行";
            if (type == SurveyQuestionTypeEnum.MATRIX_AUTO) {
                validateCells(question, question.getCols(), rows.get(i), false, rowKey, rowLabel);
            } else {
                validateSubformRow(question, rows.get(i), rowKey, rowLabel);
            }
        }
    }

    /**
     * 校验子表单的一行，逐个子题检查
     */
    private void validateSubformRow(SurveyQuestion question, Object raw, String rowKey, String rowLabel) {
        Location location = new Location(rowKey, "", "的「" + rowLabel + "」");
        if (!(raw instanceof Map)) {
            addError("FORMAT", INVALID_FORMAT, location);
            return;
        }
        List<String> childKeys = new ArrayList<>();
        for (SurveyQuestion child : CollUtil.emptyIfNull(question.getChildren())) {
            childKeys.add(child.getKey());
            String title = SurveyTextUtils.toPlainText(child.getTitle());
            validateValue(child, asMap(raw).get(child.getKey()), null, null, new Location(rowKey, child.getKey(),
                    "的「" + rowLabel + " / " + (title.isEmpty() ? child.getKey() : title) + "」"));
        }
        if (hasUnknownKey(asMap(raw), childKeys)) {
            addError("OPTION", "包含无效的列", location);
        }
    }

    /**
     * 校验上传文件的数量、类型与大小
     */
    private void validateFiles(SurveyQuestion question, Object raw, Location location) {
        if (!(raw instanceof Collection)) {
            addError("FORMAT", INVALID_FORMAT, location);
            return;
        }
        List<Object> files = asList(raw);
        int maxCount = Math.min(getIntProp(question, "maxCount", 1), MAX_UPLOAD_COUNT);
        if (files.size() > maxCount) {
            addError("COUNT", "最多上传 " + maxCount + " 个文件", location);
            return;
        }
        boolean image = "image".equals(getProp(question, "uploadKind"));
        List<String> accept = asKeys(getProp(question, "accept"));
        BigDecimal maxSizeMb = getDecimalProp(question, "maxSizeMb");
        for (Object file : files) {
            String url = toText(asMap(file).get("url"));
            BigDecimal size = toDecimal(asMap(file).get("size"));
            if (!isUrl(url)) {
                addError("FILE", "文件地址不正确", location);
            } else if (!isAcceptedFile(url, image, accept)) {
                addError("FILE", "文件类型不支持", location);
            } else if (size != null && maxSizeMb != null && maxSizeMb.signum() > 0
                    && size.compareTo(maxSizeMb.multiply(BYTES_PER_MB)) > 0) {
                addError("FILE", "单个文件不能超过 " + formatNumber(maxSizeMb) + " MB", location);
            } else {
                continue;
            }
            return;
        }
    }

    /**
     * 校验经纬度的格式与范围
     */
    private void validateLocation(Object raw, Location location) {
        BigDecimal lng = toDecimal(asMap(raw).get("lng"));
        BigDecimal lat = toDecimal(asMap(raw).get("lat"));
        if (lng == null || lat == null || lng.abs().compareTo(new BigDecimal("180")) > 0
                || lat.abs().compareTo(new BigDecimal("90")) > 0) {
            addError("FORMAT", INVALID_FORMAT, location);
        }
    }

    /**
     * 是否含有已填写但不在有效范围内的 Key
     */
    private static boolean hasUnknownKey(Map<String, Object> source, List<String> validKeys) {
        return source.entrySet().stream()
                .anyMatch(entry -> !isEmptyValue(entry.getValue()) && !validKeys.contains(entry.getKey()));
    }

    /**
     * 获得行列的纯文本名称，名称为空时返回 Key
     */
    private static String getAxisLabel(SurveyAxis axis) {
        String label = SurveyTextUtils.toPlainText(axis.getLabel());
        return label.isEmpty() ? axis.getKey() : label;
    }

    /**
     * 必填时添加「不能为空」的错误
     */
    private void addRequiredError(boolean required, Location location) {
        if (required) {
            addError(CODE_REQUIRED, "不能为空", location);
        }
    }

    /**
     * 添加一条答案错误，并带上题目与行列位置
     */
    private void addError(String code, String text, Location location) {
        errors.add(new SurveyAnswerError().setQuestionKey(rootQuestion.getKey())
                .setRowKey(location.rowKey).setColumnKey(location.columnKey)
                .setCode(code).setMessage(prefix + location.label + text));
    }

}
