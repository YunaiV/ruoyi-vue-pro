package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 问卷多语言配置；只影响展示文案，题目、选项等 Key 与答案结构不变
 *
 * @author 芋道源码
 */
@Data
public class SurveyI18nConfig {

    /**
     * 默认的语言代码
     */
    public static final String DEFAULT_LOCALE = "zh-CN";
    /**
     * 启用的语言数量上限，包含默认语言
     */
    public static final int LOCALE_MAX_COUNT = 10;
    /**
     * 语言代码的格式，例如 zh-CN、en、es-419
     */
    public static final String LOCALE_REGEX = "^[a-zA-Z]{2,3}(-[a-zA-Z0-9]{2,4})?$";

    /**
     * 默认语言，即问卷原文的语言；为空时使用 {@link #DEFAULT_LOCALE}
     */
    private String defaultLocale;
    /**
     * 启用的语言列表，默认语言排在首位
     */
    private List<String> locales;
    /**
     * 各语言的译文，Key 为非默认语言的代码；没有翻译的文案展示原文
     */
    private Map<String, SurveyLocaleTranslation> translations;

}
