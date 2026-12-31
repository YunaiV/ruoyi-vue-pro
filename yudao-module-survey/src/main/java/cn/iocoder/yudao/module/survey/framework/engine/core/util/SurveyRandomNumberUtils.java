package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRandomNumberRuleEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.*;

/**
 * 随机编号题工具类：检查编号规则、生成编号
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyRandomNumberUtils {

    /**
     * 属性名：编号前缀
     */
    private static final String PROP_PREFIX = "prefix";
    /**
     * 属性名：编号规则，参见 {@link SurveyRandomNumberRuleEnum}
     */
    private static final String PROP_RULE_TYPE = "ruleType";
    /**
     * 属性名：随机部分的长度
     */
    private static final String PROP_LENGTH = "length";
    /**
     * 属性名：提交成功后是否在结果页展示
     */
    private static final String PROP_SHOW_ON_RESULT = "showOnResult";

    /**
     * 前缀格式：最多 16 个字符，只能包含字母、数字、短横线与下划线
     */
    private static final Pattern PREFIX_PATTERN = Pattern.compile("[0-9a-zA-Z_-]{0,16}");
    /**
     * 随机部分的最小长度
     */
    private static final int MIN_LENGTH = 4;
    /**
     * 随机部分的最大长度
     */
    private static final int MAX_LENGTH = 12;
    /**
     * 随机部分的默认长度
     */
    private static final int DEFAULT_LENGTH = 6;

    /**
     * 随机数字的取值范围
     */
    private static final String DIGITS = "0123456789";
    /**
     * 随机大写字母与数字的取值范围
     */
    private static final String UPPER_ALNUM = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    /**
     * 检查编号规则
     *
     * @param question 随机编号题
     * @return 错误说明；没有错误时返回 null
     */
    public static String getRuleError(SurveyQuestion question) {
        if (!PREFIX_PATTERN.matcher(toText(getProp(question, PROP_PREFIX))).matches()) {
            return "的前缀最多 16 个字符，且只能包含字母、数字、- 与 _";
        }
        String ruleType = toText(getProp(question, PROP_RULE_TYPE));
        if (!ruleType.isEmpty() && SurveyRandomNumberRuleEnum.of(ruleType) == null) {
            return "的编号规则不正确";
        }
        BigDecimal length = getDecimalProp(question, PROP_LENGTH);
        boolean valid = getProp(question, PROP_LENGTH) == null || (length != null
                && length.stripTrailingZeros().scale() <= 0
                && length.compareTo(BigDecimal.valueOf(MIN_LENGTH)) >= 0
                && length.compareTo(BigDecimal.valueOf(MAX_LENGTH)) <= 0);
        return valid ? null : "的随机部分长度须为 " + MIN_LENGTH + " 到 " + MAX_LENGTH + " 的整数";
    }

    /**
     * 生成编号，格式为：前缀 + 日期与短横线（仅日期规则）+ 随机部分
     *
     * @param question 随机编号题
     * @param date 编号中的日期
     * @return 编号
     */
    public static String generate(SurveyQuestion question, LocalDate date) {
        String prefix = toText(getProp(question, PROP_PREFIX));
        int length = getIntProp(question, PROP_LENGTH, DEFAULT_LENGTH);
        String ruleType = StrUtil.blankToDefault(toText(getProp(question, PROP_RULE_TYPE)),
                SurveyRandomNumberRuleEnum.DATE_RANDOM.getType());
        if (SurveyRandomNumberRuleEnum.RANDOM_ALNUM.getType().equals(ruleType)) {
            return prefix + randomText(UPPER_ALNUM, length);
        }
        if (SurveyRandomNumberRuleEnum.RANDOM_DIGITS.getType().equals(ruleType)) {
            return prefix + randomText(DIGITS, length);
        }
        return prefix + LocalDateTimeUtil.format(date, DatePattern.PURE_DATE_PATTERN) + "-" + randomText(DIGITS, length);
    }

    /**
     * 判断编号是否在结果页展示，默认展示
     */
    public static boolean isShowOnResult(SurveyQuestion question) {
        return !Boolean.FALSE.equals(getProp(question, PROP_SHOW_ON_RESULT));
    }

    /**
     * 生成随机文本；编号可能用作核销凭证，使用不可预测的随机数
     */
    private static String randomText(String characters, int length) {
        SecureRandom random = RandomUtil.getSecureRandom();
        StringBuilder text = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            text.append(characters.charAt(random.nextInt(characters.length())));
        }
        return text.toString();
    }

}
