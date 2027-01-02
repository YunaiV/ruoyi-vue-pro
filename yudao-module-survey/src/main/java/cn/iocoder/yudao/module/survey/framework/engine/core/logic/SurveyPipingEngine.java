package cn.iocoder.yudao.module.survey.framework.engine.core.logic;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.*;

/**
 * Piping 引擎：把文案中的 {{q_key}} 替换为前置题的答案文本
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyPipingEngine {

    /**
     * 未答、不可见或题目不存在时的占位
     */
    public static final String PLACEHOLDER = "____";
    /**
     * 单个引用最多展示的码点数
     */
    private static final int MAX_LENGTH = 100;
    /**
     * 引用语法：{{题目 Key}}
     */
    private static final Pattern TOKEN_PATTERN = Pattern.compile("\\{\\{([a-zA-Z][a-zA-Z0-9_]{0,31})}}");

    /**
     * 将文案中的引用替换为答案；escape 为 true 时转义答案中的 HTML
     */
    public static String render(String text, SurveySchema schema, Map<String, Object> answers,
                                SurveyEvaluateResult result, boolean escape) {
        return render(text, schema, answers, result, escape, UnaryOperator.identity());
    }

    /**
     * 替换文案中的引用；单遍替换，答案里的 {{ }} 不会再次解析
     *
     * @param text 文案，可为富文本
     * @param schema 问卷内容
     * @param answers 原始答案
     * @param result 逻辑求值结果，为空时现算
     * @param escape 是否转义 HTML 特殊字符；结果用于 HTML 时必须为 true
     * @param areaResolver 行政码转地区名
     * @return 替换后的文案
     */
    public static String render(String text, SurveySchema schema, Map<String, Object> answers,
                                SurveyEvaluateResult result, boolean escape, UnaryOperator<String> areaResolver) {
        if (StrUtil.isEmpty(text) || !text.contains("{{")) {
            return StrUtil.nullToEmpty(text);
        }
        SurveyEvaluateResult evaluateResult = result != null ? result : SurveyLogicEngine.evaluate(schema, answers);
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        return replaceTokens(text, key -> {
            SurveyQuestion question = questionMap.get(key);
            Object answer = SurveyAnswerEngine.getVisibleAnswer(question, evaluateResult, answers);
            String value = answer != null ? SurveyTextUtils.truncate(
                    getAnswerText(question, answer, areaResolver), MAX_LENGTH) : "";
            if (value.isEmpty()) {
                return PLACEHOLDER;
            }
            return escape ? SurveyTextUtils.escapeHtml(value) : value;
        });
    }

    /**
     * 提取文案引用的题目 Key，按出现顺序去重
     */
    public static List<String> parseReferences(String text) {
        List<String> keys = new ArrayList<>();
        Matcher matcher = TOKEN_PATTERN.matcher(StrUtil.nullToEmpty(text));
        while (matcher.find()) {
            if (!keys.contains(matcher.group(1))) {
                keys.add(matcher.group(1));
            }
        }
        return keys;
    }

    /**
     * 将文案中的引用统一替换为占位，用于只检查固定文案的场景
     */
    public static String removeReferences(String text) {
        return replaceTokens(StrUtil.nullToEmpty(text), key -> PLACEHOLDER);
    }

    /**
     * 是否有引用出现在 HTML 标签内部；属性中的答案文本无法只靠转义保证安全，保存时须拒绝
     */
    public static boolean hasAttributeToken(String html) {
        if (StrUtil.isEmpty(html)) {
            return false;
        }
        Matcher matcher = TOKEN_PATTERN.matcher(html);
        boolean inTag = false;
        char quote = 0;
        int index = 0;
        while (matcher.find()) {
            // 从上一个引用之后扫描到当前引用，判断引用处是否仍在标签内
            for (; index < matcher.start(); index++) {
                char current = html.charAt(index);
                if (!inTag) {
                    inTag = current == '<' && index + 1 < html.length() && isTagStart(html.charAt(index + 1));
                } else if (quote != 0) {
                    quote = current == quote ? 0 : quote;
                } else if (current == '"' || current == '\'') {
                    quote = current;
                } else if (current == '>') {
                    inTag = false;
                }
            }
            if (inTag) {
                return true;
            }
            index = matcher.end();
        }
        return false;
    }

    /**
     * 判断字符是否可作为 HTML 标签的开头
     */
    private static boolean isTagStart(char value) {
        return (value >= 'a' && value <= 'z') || (value >= 'A' && value <= 'Z')
                || value == '/' || value == '!' || value == '{';
    }

    /**
     * 逐个替换文案中的引用
     */
    private static String replaceTokens(String text, UnaryOperator<String> replacer) {
        Matcher matcher = TOKEN_PATTERN.matcher(text);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacer.apply(matcher.group(1))));
        }
        return matcher.appendTail(result).toString();
    }

    /**
     * 获得答案的文本：选项文案是富文本，须转纯文本；用户输入按字面保留
     *
     * @param question 题目
     * @param answer 归一化后的答案
     * @param areaResolver 行政码转地区名
     * @return 纯文本；题型不支持时返回空串
     */
    static String getAnswerText(SurveyQuestion question, Object answer, UnaryOperator<String> areaResolver) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type.isChoice()) {
            return getChoiceText(question.getOptions(), asMap(answer));
        }
        switch (type) {
            case CASCADER:
                List<String> labels = new ArrayList<>();
                List<SurveyOption> options = question.getOptions();
                Map<String, Object> pathLabels = asMap(asMap(answer).get("labels"));
                for (String key : asKeys(asMap(answer).get("paths"))) {
                    SurveyOption option = findOption(options, key);
                    labels.add(getOptionLabel(option, StrUtil.emptyToDefault(toText(pathLabels.get(key)), key)));
                    options = option != null ? option.getChildren() : null;
                }
                return String.join("/", labels);
            case ADDRESS:
                List<String> names = new ArrayList<>();
                for (Object code : asList(asMap(answer).get("paths"))) {
                    names.add(StrUtil.blankToDefault(areaResolver.apply(toText(code)), toText(code)));
                }
                return SurveyTextUtils.trimBlank(String.join("/", names) + toText(asMap(answer).get("detail")));
            case USER_SELECT:
            case DEPT_SELECT:
                List<String> snapshotNames = new ArrayList<>();
                asList(asMap(answer).get("names")).forEach(name -> snapshotNames.add(toText(name)));
                snapshotNames.removeIf(String::isEmpty);
                return String.join("、", snapshotNames);
            case DATE_RANGE:
                return asMap(answer).get("start") + " 至 " + asMap(answer).get("end");
            case BOOKING:
                return SurveySlotKeyUtils.formatBooking(toText(asMap(answer).get("date")), toText(asMap(answer).get("slot")));
            case RATE:
            case NPS:
                return toText(getScoreValue(answer)); // 只引用分值，不带补充说明
            default:
                return type.isPipeable() ? SurveyTextUtils.trimBlank(toText(answer)) : "";
        }
    }

    /**
     * 获得选择题答案的展示文本，包含选项的补充文本
     */
    private static String getChoiceText(List<SurveyOption> options, Map<String, Object> answer) {
        Map<String, Object> texts = asMap(answer.get("texts"));
        Map<String, Object> snapshotLabels = asMap(answer.get("labels"));
        List<String> labels = new ArrayList<>();
        for (String key : asKeys(answer.get("keys"))) {
            String text = SurveyTextUtils.trimBlank(toText(texts.get(key)));
            // 动态选项已删除时，使用答案中的文案快照
            String label = getOptionLabel(findOption(options, key),
                    StrUtil.emptyToDefault(toText(snapshotLabels.get(key)), key));
            labels.add(label + (text.isEmpty() ? "" : "：" + text));
        }
        return String.join("、", labels);
    }

    /**
     * 获得选项的纯文本名称，名称为空时返回默认值
     */
    private static String getOptionLabel(SurveyOption option, String defaultLabel) {
        String label = option != null ? SurveyTextUtils.toPlainText(option.getLabel()) : "";
        return label.isEmpty() ? defaultLabel : label;
    }

}
