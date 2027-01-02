package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ReUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyShareQueryFieldPermissionEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerError;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerNormalizer;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyEvaluateResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷公开查询工具类：条件匹配、字段权限与自助修改的校验
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyShareQueryUtils {

    /**
     * 不支持自助修改的题型：公式、随机编号由服务端生成，上传与签名没有免门禁的上传入口，成员与部门不对外公开名单
     */
    private static final Set<String> READONLY_TYPES = new HashSet<>(Arrays.asList(
            SurveyQuestionTypeEnum.FORMULA.getType(), SurveyQuestionTypeEnum.RANDOM_NUMBER.getType(),
            SurveyQuestionTypeEnum.UPLOAD.getType(), SurveyQuestionTypeEnum.SIGNATURE.getType(),
            SurveyQuestionTypeEnum.USER_SELECT.getType(), SurveyQuestionTypeEnum.DEPT_SELECT.getType()));

    /**
     * 可以互相匹配的普通文本题型
     */
    private static final Set<String> TEXT_TYPES = new HashSet<>(Arrays.asList(
            SurveyQuestionTypeEnum.INPUT_TEXT.getType(), SurveyQuestionTypeEnum.INPUT_TEXTAREA.getType()));

    /**
     * 公式中引用的题目 Key
     */
    private static final String FORMULA_KEY_REGEX = "\\{\\s*([a-zA-Z][a-zA-Z0-9_]*)";
    /**
     * 公式题的属性名：计算公式
     */
    private static final String PROP_EXPRESSION = "expression";

    // ========== 查询条件 ==========

    /**
     * 获得条件题；任一条件题已从线上版本移除时，查询页不可用
     *
     * @param schema 线上版本的问卷内容
     * @param shareQuery 公开查询
     * @return 条件题列表
     */
    public static List<SurveyQuestion> getConditionQuestions(SurveySchema schema, SurveyDO.ShareQuery shareQuery) {
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        List<SurveyQuestion> questions = convertList(shareQuery.getConditionKeys(), questionMap::get);
        if (questions.isEmpty() || questions.size() != shareQuery.getConditionKeys().size()) {
            throw exception(SHARE_QUERY_INVALID);
        }
        return questions;
    }

    /**
     * 获得各条件题的答案，任一条件未填时抛出异常
     *
     * @param questions 条件题列表
     * @param values 填写的条件，Key 为题目 Key
     * @return 条件题 Key 与答案的映射
     */
    public static Map<String, Object> getConditionAnswers(List<SurveyQuestion> questions, Map<String, Object> values) {
        Map<String, Object> conditionAnswers = new HashMap<>();
        for (SurveyQuestion question : questions) {
            Object value = values.get(question.getKey());
            // 单选题允许直接传选项 Key
            boolean optionKey = value instanceof String && SurveyQuestionTypeEnum.of(question.getType()).isChoice();
            Object answer = SurveyAnswerNormalizer.normalize(question,
                    optionKey ? Collections.singletonMap("keys", Collections.singletonList(value)) : value);
            if (SurveyValueUtils.isEmptyValue(answer)) {
                throw exception(SHARE_QUERY_CONDITION_REQUIRED);
            }
            conditionAnswers.put(question.getKey(), answer);
        }
        return conditionAnswers;
    }

    /**
     * 判断答卷是否满足全部条件；匿名答卷、条件题在所属版本中不存在或题型不兼容时不满足
     *
     * @param answer 答卷
     * @param schema 答卷所属版本的问卷内容
     * @param conditionQuestions 条件题列表
     * @param conditionAnswers 条件题的答案，Key 为题目 Key
     * @return 是否满足
     */
    public static boolean isAnswersMatched(SurveyAnswerDO answer, SurveySchema schema,
                                           List<SurveyQuestion> conditionQuestions, Map<String, Object> conditionAnswers) {
        if (Boolean.TRUE.equals(answer.getAnonymous())) {
            return false;
        }
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        for (SurveyQuestion conditionQuestion : conditionQuestions) {
            String key = conditionQuestion.getKey();
            SurveyQuestion question = questionMap.get(key);
            if (question == null || !isCompatibleType(conditionQuestion.getType(), question.getType())
                    || !isAnswerMatched(conditionQuestion, conditionAnswers.get(key), question, answer.getAnswers().get(key))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 判断查询条件的题型与答卷版本的题型是否可比较
     */
    private static boolean isCompatibleType(String conditionType, String type) {
        return conditionType.equals(type)
                || (TEXT_TYPES.contains(conditionType) && TEXT_TYPES.contains(type))
                || (isSingleChoice(conditionType) && isSingleChoice(type));
    }

    /**
     * 判断是否为单选类题型
     */
    private static boolean isSingleChoice(String type) {
        SurveyQuestionTypeEnum typeEnum = SurveyQuestionTypeEnum.of(type);
        return typeEnum != null && typeEnum.isSingleChoice();
    }

    /**
     * 比较单题答案：展开后的明细须完全一致，不接受部分包含；超长文本的明细没有原文，再比较完整答案
     */
    private static boolean isAnswerMatched(SurveyQuestion conditionQuestion, Object conditionAnswer,
                                           SurveyQuestion question, Object answer) {
        List<SurveyItem> conditionItems = projectAnswer(conditionQuestion, conditionAnswer);
        if (conditionItems.isEmpty()
                || !getItemValues(conditionItems).equals(getItemValues(projectAnswer(question, answer)))) {
            return false;
        }
        return !anyMatch(conditionItems, item -> SurveyItemProjector.COLUMN_LONG.equals(item.getColumnKey()))
                || Objects.equals(JsonUtils.toJsonString(conditionAnswer),
                        JsonUtils.toJsonString(SurveyAnswerNormalizer.normalize(question, answer)));
    }

    /**
     * 展开单个题目的答案，用于比较查询条件
     */
    private static List<SurveyItem> projectAnswer(SurveyQuestion question, Object answer) {
        return SurveyItemProjector.project(new SurveySchema().setQuestions(Collections.singletonList(question)),
                Collections.singletonMap(question.getKey(), answer));
    }

    /**
     * 获得答案明细的行、列与值，用于比较答案
     */
    private static Set<List<String>> getItemValues(List<SurveyItem> items) {
        return convertSet(items, item -> Arrays.asList(item.getRowKey(), item.getColumnKey(), item.getValue()));
    }

    // ========== 自助修改 ==========

    /**
     * 校验修改后的答案；提前甄别、未修改的题目出错，说明修改触发了隐藏的逻辑，此时不能提示题目内容
     *
     * 未修改的题目在修改前就有相同的错误时放行，例如限时、切屏自动提交时没有填写的必填题
     *
     * @param schema 答卷所属版本的问卷内容
     * @param result 修改后的逻辑计算结果
     * @param oldAnswers 修改前的答案
     * @param answers 修改后的答案
     * @param updateKeys 本次修改的题目 Key
     * @param visibleKeys 可见的题目 Key
     */
    public static void validateAnswers(SurveySchema schema, SurveyEvaluateResult result, Map<String, Object> oldAnswers,
                                       Map<String, Object> answers, Set<String> updateKeys, Set<String> visibleKeys) {
        if (SurveyLogicEngine.FINISH_SCREEN.equals(result.getFinish())) {
            throw exception(SHARE_QUERY_VERSION_CHANGED);
        }
        List<SurveyAnswerError> errors = SurveyAnswerEngine.validate(schema, result, answers);
        if (CollUtil.isEmpty(errors)) {
            return;
        }
        Set<List<String>> oldErrorKeys = convertSet(SurveyAnswerEngine.validate(schema,
                SurveyLogicEngine.evaluate(schema, oldAnswers), oldAnswers), SurveyShareQueryUtils::getErrorKey);
        if (anyMatch(errors, error -> !updateKeys.contains(error.getQuestionKey())
                && !oldErrorKeys.contains(getErrorKey(error)))) {
            throw exception(SHARE_QUERY_VERSION_CHANGED);
        }
        if (!anyMatch(errors, error -> updateKeys.contains(error.getQuestionKey()))) {
            return;
        }
        // 标题可能引用不可见题目的答案，因此只用可见的内容重新生成提示
        SurveySchema visibleSchema = buildVisibleSchema(schema, visibleKeys);
        Map<String, Object> visibleAnswers = filterAnswers(answers, visibleKeys);
        SurveyAnswerError error = findFirst(SurveyAnswerEngine.validate(visibleSchema,
                        SurveyLogicEngine.evaluate(visibleSchema, visibleAnswers), visibleAnswers),
                item -> updateKeys.contains(item.getQuestionKey()));
        throw exception(ANSWER_INVALID, error != null ? error.getMessage() : "答案不符合要求，请检查后重试");
    }

    /**
     * 获得校验错误的位置与编码，用于判断修改前后是否为同一个错误
     */
    private static List<String> getErrorKey(SurveyAnswerError error) {
        return Arrays.asList(error.getQuestionKey(), error.getRowKey(), error.getColumnKey(), error.getCode());
    }

    /**
     * 校验修改的答案没有被丢弃，且其它题目的答案没有被联动隐藏、清空或改写；公式题随修改重算，不在此列
     *
     * @param schema 答卷所属版本的问卷内容
     * @param oldAnswers 修改前的答案
     * @param newAnswers 修改并清洗后的答案
     * @param updateAnswers 本次提交的修改
     */
    public static void validateAnswersKept(SurveySchema schema, Map<String, Object> oldAnswers,
                                           Map<String, Object> newAnswers, Map<String, Object> updateAnswers) {
        Map<String, Object> oldCleanAnswers = SurveyAnswerEngine.clean(schema,
                SurveyLogicEngine.evaluate(schema, oldAnswers), oldAnswers);
        for (SurveyQuestion question : SurveySchemaUtils.getAnswerableQuestions(schema)) {
            String key = question.getKey();
            if (SurveyQuestionTypeEnum.FORMULA.getType().equals(question.getType())) {
                continue;
            }
            boolean kept = updateAnswers.containsKey(key)
                    ? newAnswers.containsKey(key) || SurveyValueUtils.isEmptyValue(updateAnswers.get(key))
                    : ObjUtil.equal(JsonUtils.toJsonString(oldCleanAnswers.get(key)), JsonUtils.toJsonString(newAnswers.get(key)));
            if (!kept) {
                throw exception(SHARE_QUERY_VERSION_CHANGED);
            }
        }
    }

    // ========== 字段权限 ==========

    /**
     * 判断题目是否支持自助修改；需要短信验证码的手机号不能绕过校验直接修改
     *
     * @param question 题目
     * @return 是否支持
     */
    public static boolean isWritable(SurveyQuestion question) {
        return !READONLY_TYPES.contains(question.getType()) && !SurveyValueUtils.isVerifySms(question);
    }

    /**
     * 获得可见题目的字段权限；条件题、只读题型始终不可修改，配置为可修改时按可见处理
     *
     * @param shareQuery 公开查询
     * @param schema 问卷内容
     * @return 字段权限 Map，Key 为题目 Key
     */
    public static Map<String, Integer> getFields(SurveyDO.ShareQuery shareQuery, SurveySchema schema) {
        Map<String, Integer> fields = new LinkedHashMap<>();
        for (SurveyQuestion question : schema.getQuestions()) {
            Integer permission = shareQuery.getFields().get(question.getKey());
            if (permission == null || SurveyShareQueryFieldPermissionEnum.HIDDEN.getPermission().equals(permission)) {
                continue;
            }
            boolean writable = SurveyShareQueryFieldPermissionEnum.WRITE.getPermission().equals(permission)
                    && Boolean.TRUE.equals(shareQuery.getAllowUpdate())
                    && !shareQuery.getConditionKeys().contains(question.getKey())
                    && SurveySchemaUtils.isAnswerable(question.getType()) && isWritable(question);
            fields.put(question.getKey(), (writable ? SurveyShareQueryFieldPermissionEnum.WRITE
                    : SurveyShareQueryFieldPermissionEnum.READ).getPermission());
        }
        return fields;
    }

    /**
     * 获得可修改的题目 Key
     *
     * @param fields 字段权限 Map，Key 为题目 Key
     * @return 题目 Key 集合
     */
    public static Set<String> getWritableKeys(Map<String, Integer> fields) {
        return convertSet(fields.entrySet(), Map.Entry::getKey,
                field -> SurveyShareQueryFieldPermissionEnum.WRITE.getPermission().equals(field.getValue()));
    }

    /**
     * 只保留指定题目的答案
     *
     * @param answers 答案
     * @param questionKeys 保留的题目 Key
     * @return 新的答案，不影响传入的答案
     */
    public static Map<String, Object> filterAnswers(Map<String, Object> answers, Set<String> questionKeys) {
        Map<String, Object> result = new LinkedHashMap<>(answers);
        result.keySet().retainAll(questionKeys);
        return result;
    }

    /**
     * 构建只含可见题目的问卷内容，不返回逻辑
     *
     * @param schema 问卷内容
     * @param visibleKeys 可见的题目 Key
     * @return 问卷内容
     */
    public static SurveySchema buildVisibleSchema(SurveySchema schema, Set<String> visibleKeys) {
        SurveySchema result = SurveySchemaUtils.stripForPublic(schema);
        List<SurveyQuestion> questions = filterList(result.getQuestions(),
                question -> visibleKeys.contains(question.getKey()));
        questions.forEach(question -> freezeFormula(question, visibleKeys));
        return result.setWelcome(null).setQuestions(questions).setLogicRules(new ArrayList<>());
    }

    /**
     * 公式引用了不可见的题目时，去掉表达式并按数字题展示，否则前端会用缺少的答案重算
     */
    private static void freezeFormula(SurveyQuestion question, Set<String> visibleKeys) {
        if (!SurveyQuestionTypeEnum.FORMULA.getType().equals(question.getType()) || visibleKeys.containsAll(
                ReUtil.findAll(FORMULA_KEY_REGEX, MapUtil.getStr(question.getProps(), PROP_EXPRESSION, ""), 1))) {
            return;
        }
        Map<String, Object> props = new LinkedHashMap<>(question.getProps());
        props.remove(PROP_EXPRESSION);
        question.setType(SurveyQuestionTypeEnum.INPUT_NUMBER.getType()).setRequired(false).setProps(props);
    }

}
