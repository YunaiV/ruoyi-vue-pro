package cn.iocoder.yudao.module.survey.framework.engine.core.answer;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyEvaluateResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyPipingEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.*;

/**
 * 答案引擎：清洗、校验
 *
 * 提交时先对原始答案 validate 拦截非法 Key，再用 clean 的结果入库、计分与投影
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyAnswerEngine {

    /**
     * 标题在提示中保留的最大码点数
     */
    private static final int TITLE_MAX_LENGTH = 50;
    /**
     * 校验默认值时忽略的属性：默认值可以是待补充的初始内容，不要求已达到下限或匹配正则
     */
    private static final List<String> DEFAULT_VALUE_IGNORED_PROPS = Collections.unmodifiableList(Arrays.asList(
            "minLength", "minSelect", "format", PROP_PATTERN, PROP_OTHER_REQUIRED));

    /**
     * 清洗答案：去掉隐藏题与未答题，剔除无效选项和行，写入公式值
     *
     * @param schema 问卷内容
     * @param result 逻辑求值结果
     * @param answers 原始答案，不会被修改
     * @return 按题序排列的新答案，再次清洗保持不变
     */
    public static Map<String, Object> clean(SurveySchema schema, SurveyEvaluateResult result, Map<String, Object> answers) {
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        Map<String, Object> cleaned = new LinkedHashMap<>();
        for (String key : result.getVisibleKeys()) {
            SurveyQuestion question = questionMap.get(key);
            Object value = isFormula(question) ? toCanonicalDecimal(result.getFormulas().get(key))
                    : normalize(question, result, answers);
            if (value != null) {
                cleaned.put(key, value);
            }
        }
        return cleaned;
    }

    /**
     * 为动态选项题的答案填充文案快照 labels，选项停用或删除后仍能展示当时的文案
     *
     * @param schema 问卷内容，已填充动态选项
     * @param answers 清洗后的答案，会被修改；其中的 labels 会被覆盖，不信任前端传入的文案
     * @param oldAnswers 修改前的答案，仍然选中的选项沿用原快照；新提交时为空
     */
    public static void fillOptionLabels(SurveySchema schema, Map<String, Object> answers, Map<String, Object> oldAnswers) {
        for (SurveyQuestion question : schema.getQuestions()) {
            Object answer = answers.get(question.getKey());
            Object oldAnswer = oldAnswers.get(question.getKey());
            fillOptionLabels(question, Collections.singletonList(answer), Collections.singletonList(oldAnswer));
            // 子表单的子题在每行各有一个答案
            for (SurveyQuestion child : CollUtil.emptyIfNull(question.getChildren())) {
                fillOptionLabels(child, convertList(asList(answer), row -> asMap(row).get(child.getKey())),
                        convertList(asList(oldAnswer), row -> asMap(row).get(child.getKey())));
            }
        }
    }

    /**
     * 填充一道题的文案快照
     */
    private static void fillOptionLabels(SurveyQuestion question, List<Object> answers, List<Object> oldAnswers) {
        if (!isDynamicOption(question)) {
            return;
        }
        Map<String, Object> oldLabels = new LinkedHashMap<>();
        oldAnswers.forEach(oldAnswer -> oldLabels.putAll(asMap(asMap(oldAnswer).get("labels"))));
        for (Object item : answers) {
            Map<String, Object> answer = asMap(item);
            if (answer.isEmpty()) {
                continue;
            }
            Map<String, Object> labels = new LinkedHashMap<>();
            boolean cascader = SurveyQuestionTypeEnum.CASCADER.getType().equals(question.getType());
            List<SurveyOption> options = question.getOptions();
            for (String key : asKeys(answer.get(cascader ? "paths" : "keys"))) {
                SurveyOption option = findOption(options, key);
                String label = toText(oldLabels.get(key));
                if (label.isEmpty()) {
                    label = getSnapshotLabel(option, key);
                }
                if (!label.isEmpty()) {
                    labels.put(key, label);
                }
                // 级联的每个 Key 依次对应下一级选项
                if (cascader) {
                    options = option != null ? option.getChildren() : null;
                }
            }
            answer.remove("labels");
            if (!labels.isEmpty()) {
                answer.put("labels", labels);
            }
        }
    }

    /**
     * 获得选项保存到快照的文案；已删除的选项以 Key 作为文案，不是真实文案，返回空串
     */
    private static String getSnapshotLabel(SurveyOption option, String key) {
        String label = option != null ? SurveyTextUtils.toPlainText(option.getLabel()) : "";
        return option != null && Boolean.TRUE.equals(option.getRemoved()) && label.equals(key) ? "" : label;
    }

    /**
     * 校验可见题的答案；公式、随机编号由服务端生成，不校验
     *
     * @param schema 问卷内容
     * @param result 逻辑求值结果
     * @param answers 原始答案
     * @return 错误列表，全部合法时为空
     */
    public static List<SurveyAnswerError> validate(SurveySchema schema, SurveyEvaluateResult result,
                                                   Map<String, Object> answers) {
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        List<SurveyAnswerError> errors = new ArrayList<>();
        int number = 0;
        for (String key : result.getVisibleKeys()) {
            SurveyQuestion question = questionMap.get(key);
            if (!SurveySchemaUtils.isAnswerable(question.getType())) {
                continue;
            }
            number++;
            if (SurveyQuestionTypeEnum.of(question.getType()).isServerGenerated()) {
                continue;
            }
            // 先替换 Piping 再取纯文本，提示里不出现 {{q_key}}
            String title = SurveyTextUtils.truncate(SurveyTextUtils.toPlainText(
                    SurveyPipingEngine.render(question.getTitle(), schema, answers, result, true)), TITLE_MAX_LENGTH);
            String prefix = "第 " + number + " 题" + (title.isEmpty() ? "" : "「" + title + "」");
            errors.addAll(new SurveyAnswerValidator(question, prefix).validate(answers.get(key),
                    result.getOptions().get(key), result.getRows().get(key)));
        }
        return errors;
    }

    /**
     * 校验题目的默认值：选项存在、数值与日期在范围内、字数与选择数不超过上限
     *
     * @param question 题目，须支持默认值，且选项已确定
     * @return 错误列表，合法或未设置时为空
     */
    public static List<SurveyAnswerError> validateDefaultValue(SurveyQuestion question) {
        // 选择题的默认值只有选项 Key，需要转为答案的形态
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        Object value = getProp(question, PROP_DEFAULT_VALUE);
        if (isEmptyValue(value)) {
            return Collections.emptyList();
        }
        if (type.isChoice()) {
            value = Collections.singletonMap("keys", value instanceof Collection ? value : Collections.singletonList(value));
        }
        return validateInitialValue(question, value, "的默认值");
    }

    /**
     * 校验系统为题目填入的初始值，填写人之后仍可补充，因此不校验下限、正则与其它补充内容
     *
     * @param question 题目，选项已确定
     * @param value 初始值，形态与该题答案一致
     * @param prefix 错误提示的前缀
     * @return 错误列表，合法时为空
     */
    public static List<SurveyAnswerError> validateInitialValue(SurveyQuestion question, Object value, String prefix) {
        Map<String, Object> props = new LinkedHashMap<>();
        if (question.getProps() != null) {
            props.putAll(question.getProps());
        }
        props.keySet().removeAll(DEFAULT_VALUE_IGNORED_PROPS);
        SurveyQuestion initialQuestion = new SurveyQuestion().setKey(question.getKey()).setType(question.getType())
                .setOptions(question.getOptions()).setProps(props);
        return new SurveyAnswerValidator(initialQuestion, prefix).validate(value, null, null);
    }

    /**
     * 剔除校验不通过的题目，用于答题限时结束后的自动提交；仅有必填项未填的题目，保留已填部分
     *
     * @param schema 问卷内容
     * @param answers 原始答案，不会被修改
     * @return 剔除后的答案，除必填项未填外不再有校验错误
     */
    public static Map<String, Object> removeInvalidAnswers(SurveySchema schema, Map<String, Object> answers) {
        Map<String, Object> validAnswers = new LinkedHashMap<>(answers);
        Set<String> invalidKeys;
        do {
            // 剔除答案会改变后续题目的显隐与有效选项，需要重新求值并校验，直到没有可剔除的题目
            SurveyEvaluateResult result = SurveyLogicEngine.evaluate(schema, validAnswers);
            invalidKeys = convertSet(validate(schema, result, validAnswers), SurveyAnswerError::getQuestionKey,
                    error -> !SurveyAnswerValidator.CODE_REQUIRED.equals(error.getCode()));
        } while (validAnswers.keySet().removeAll(invalidKeys));
        return validAnswers;
    }

    /**
     * 按求值结果中的有效选项与行，归一化单题答案
     */
    public static Object normalize(SurveyQuestion question, SurveyEvaluateResult result, Map<String, Object> answers) {
        return SurveyAnswerNormalizer.normalize(question, answers.get(question.getKey()),
                result.getOptions().get(question.getKey()), result.getRows().get(question.getKey()));
    }

    /**
     * 获得可见题归一化后的答案；不可见或未答返回 null
     */
    public static Object getVisibleAnswer(SurveyQuestion question, SurveyEvaluateResult result, Map<String, Object> answers) {
        if (question == null || !result.getVisibleKeys().contains(question.getKey())) {
            return null;
        }
        return isFormula(question) ? toCanonicalDecimal(result.getFormulas().get(question.getKey()))
                : normalize(question, result, answers);
    }

    /**
     * 获得答案集合，用于与期望答案、正确答案比较：选择类为 Key 集合，级联取末级，数字为规范数字串
     *
     * @param question 题目
     * @param value 归一化后的答案
     * @return 答案集合，未答为空；题型不支持按集合比较时返回 null
     */
    public static List<String> getAnswerKeys(SurveyQuestion question, Object value) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null) {
            return null;
        }
        if (type.isChoice()) {
            return asKeys(asMap(value).get("keys"));
        }
        if (type == SurveyQuestionTypeEnum.CASCADER || type == SurveyQuestionTypeEnum.ADDRESS) {
            List<String> paths = asKeys(asMap(value).get("paths"));
            return paths.isEmpty() ? paths : Collections.singletonList(paths.get(paths.size() - 1));
        }
        if (type.isNumber() || type.isText() || type == SurveyQuestionTypeEnum.FORMULA
                || type == SurveyQuestionTypeEnum.DATE || type == SurveyQuestionTypeEnum.TIME) {
            String text = toText(type.isNumber() ? getScoreValue(value) : value);
            return text.isEmpty() ? Collections.emptyList() : Collections.singletonList(text);
        }
        return null;
    }

    /**
     * 统一期望答案的写法：数值题转规范数字串，文本题按题型归一化
     */
    public static List<String> normalizeExpectedKeys(SurveyQuestion question, List<String> expectedKeys) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        List<String> keys = new ArrayList<>();
        for (String item : asKeys(expectedKeys)) {
            String key = item;
            if (type != null && (type.isNumber() || type == SurveyQuestionTypeEnum.FORMULA)) {
                BigDecimal number = toDecimal(item);
                key = number != null ? formatNumber(number) : item;
            } else if (type != null && (type.isPii() || type == SurveyQuestionTypeEnum.COLOR)) {
                key = SurveyAnswerNormalizer.normalizeText(question.getType(), item);
            }
            if (key != null && !keys.contains(key)) {
                keys.add(key);
            }
        }
        return keys;
    }

    /**
     * 判断是否为公式题
     */
    private static boolean isFormula(SurveyQuestion question) {
        return SurveyQuestionTypeEnum.FORMULA.getType().equals(question.getType());
    }

}
