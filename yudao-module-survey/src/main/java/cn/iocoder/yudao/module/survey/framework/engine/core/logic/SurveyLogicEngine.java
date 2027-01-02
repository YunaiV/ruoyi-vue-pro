package cn.iocoder.yudao.module.survey.framework.engine.core.logic;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLogicCondition;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLogicRule;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.*;

/**
 * 逻辑引擎：按题序一次遍历，求出可见题、有效选项、公式值与提前结束
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyLogicEngine {

    /**
     * 规则动作：显示题目
     */
    public static final String ACTION_SHOW = "show";
    /**
     * 规则动作：跳转到题目
     */
    public static final String ACTION_JUMP = "jump";
    /**
     * 规则动作：提前结束，计为有效答卷
     */
    public static final String ACTION_FINISH_VALID = "finish_valid";
    /**
     * 规则动作：提前结束，甄别淘汰
     */
    public static final String ACTION_FINISH_SCREEN = "finish_screen";
    /**
     * 规则动作：选项关联，按来源题的答案显示选项
     */
    public static final String ACTION_SHOW_OPTIONS = "show_options";
    /**
     * 规则动作：条件成立时为目标题赋值；只在填写时由前端联动，服务端求值时忽略，以提交的答案为准
     */
    public static final String ACTION_SET_VALUE = "set_value";

    /**
     * 提前结束的结果：有效答卷
     */
    public static final String FINISH_VALID = "valid";
    /**
     * 提前结束的结果：甄别淘汰
     */
    public static final String FINISH_SCREEN = "screen";

    /**
     * 逻辑求值
     *
     * @param schema 问卷内容
     * @param answers 原始答案，不会被修改
     * @return 求值结果
     */
    public static SurveyEvaluateResult evaluate(SurveySchema schema, Map<String, Object> answers) {
        SurveyEvaluateResult result = new SurveyEvaluateResult().setVisibleKeys(new ArrayList<>())
                .setOptions(new LinkedHashMap<>()).setRows(new LinkedHashMap<>()).setFormulas(new LinkedHashMap<>());
        List<SurveyQuestion> questions = CollUtil.emptyIfNull(schema.getQuestions());
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        Map<String, Integer> orderMap = getOrderMap(questions);
        // 1. 规则按目标题、触发题建索引
        Map<String, List<SurveyLogicRule>> showMap = new HashMap<>();
        Map<String, List<SurveyLogicRule>> carryMap = new HashMap<>();
        Map<Integer, List<SurveyLogicRule>> flowMap = new HashMap<>();
        for (SurveyLogicRule rule : CollUtil.emptyIfNull(schema.getLogicRules())) {
            if (ACTION_SHOW.equals(rule.getAction())) {
                for (String target : CollUtil.emptyIfNull(rule.getTargets())) {
                    showMap.computeIfAbsent(target, key -> new ArrayList<>()).add(rule);
                }
            } else if (ACTION_SHOW_OPTIONS.equals(rule.getAction())) {
                carryMap.computeIfAbsent(rule.getTargetQuestionKey(), key -> new ArrayList<>()).add(rule);
            } else if (isFlowAction(rule.getAction())) {
                Integer anchorIndex = getAnchorIndex(rule, orderMap);
                if (anchorIndex != null) {
                    flowMap.computeIfAbsent(anchorIndex, key -> new ArrayList<>()).add(rule);
                }
            }
        }
        // 2. 按题序遍历；visibleAnswers 只含已遍历的可见题，条件引用后置题或隐藏题时即视为未答
        Map<String, Object> visibleAnswers = new HashMap<>();
        int skipUntil = 0;
        for (int i = 0; i < questions.size(); i++) {
            SurveyQuestion question = questions.get(i);
            // 2.1 已被 jump 跳过：不可见，也不触发其锚点规则
            if (i < skipUntil) {
                continue;
            }
            // 2.2 显示规则：命中任一条即显示
            List<SurveyLogicRule> shows = showMap.get(question.getKey());
            if (shows != null && shows.stream()
                    .noneMatch(rule -> SurveyConditionMatcher.matches(rule, questionMap, visibleAnswers))) {
                continue;
            }
            // 2.3 选项关联：没有有效选项或行时不可见
            if (!applyCarryRules(question, carryMap.get(question.getKey()), questionMap, visibleAnswers, result)) {
                continue;
            }
            result.getVisibleKeys().add(question.getKey());
            Object value = SurveyQuestionTypeEnum.FORMULA.getType().equals(question.getType())
                    ? evaluateFormula(question, questionMap, visibleAnswers, result)
                    : SurveyAnswerEngine.normalize(question, result, answers);
            if (value != null) {
                visibleAnswers.put(question.getKey(), value);
            }
            // 2.4 触发规则：只执行首个命中
            SurveyLogicRule hit = CollUtil.findOne(CollUtil.emptyIfNull(flowMap.get(i)),
                    rule -> SurveyConditionMatcher.matches(rule, questionMap, visibleAnswers));
            if (hit == null) {
                continue;
            }
            if (ACTION_JUMP.equals(hit.getAction())) {
                Integer targetIndex = orderMap.get(CollUtil.getFirst(hit.getTargets()));
                if (targetIndex != null && targetIndex > i) {
                    skipUntil = targetIndex;
                }
                continue;
            }
            result.setFinish(ACTION_FINISH_SCREEN.equals(hit.getAction()) ? FINISH_SCREEN : FINISH_VALID)
                    .setFinishKey(question.getKey());
            break;
        }
        return result;
    }

    /**
     * 获得规则引用的全部题目 Key，包含条件题、触发题、源题与目标题
     */
    public static Set<String> getQuestionKeys(SurveyLogicRule rule) {
        Set<String> keys = new LinkedHashSet<>();
        CollUtil.emptyIfNull(rule.getConditions()).forEach(condition -> keys.add(condition.getQuestionKey()));
        Collections.addAll(keys, rule.getAnchor(), rule.getSourceQuestionKey(), rule.getTargetQuestionKey());
        keys.addAll(CollUtil.emptyIfNull(rule.getTargets()));
        keys.removeIf(StrUtil::isEmpty);
        return keys;
    }

    /**
     * 是否为由触发题执行的动作
     */
    public static boolean isFlowAction(String action) {
        return ACTION_JUMP.equals(action) || ACTION_FINISH_VALID.equals(action) || ACTION_FINISH_SCREEN.equals(action);
    }

    /**
     * 获得题目 Key 到题序的 Map；重复 Key 取第一个
     */
    public static Map<String, Integer> getOrderMap(List<SurveyQuestion> questions) {
        Map<String, Integer> orderMap = new HashMap<>();
        for (int i = 0; i < CollUtil.size(questions); i++) {
            orderMap.putIfAbsent(questions.get(i).getKey(), i);
        }
        return orderMap;
    }

    /**
     * 获得触发题的题序；没有指定触发题时，取最靠后的条件题
     *
     * @return 题序；触发题不存在，或既无触发题也无条件时返回 null
     */
    public static Integer getAnchorIndex(SurveyLogicRule rule, Map<String, Integer> orderMap) {
        if (StrUtil.isNotEmpty(rule.getAnchor())) {
            return orderMap.get(rule.getAnchor());
        }
        Integer anchorIndex = null;
        for (SurveyLogicCondition condition : CollUtil.emptyIfNull(rule.getConditions())) {
            Integer index = orderMap.get(condition.getQuestionKey());
            if (index != null && (anchorIndex == null || index > anchorIndex)) {
                anchorIndex = index;
            }
        }
        return anchorIndex;
    }

    /**
     * 计算公式题的值，并写入计算结果
     */
    private static BigDecimal evaluateFormula(SurveyQuestion question, Map<String, SurveyQuestion> questionMap,
                                              Map<String, Object> visibleAnswers, SurveyEvaluateResult result) {
        BigDecimal value = SurveyFormulaEngine.evaluate(toText(getProp(question, "expression")),
                getIntProp(question, "precision", SurveyFormulaEngine.DEFAULT_PRECISION), questionMap, visibleAnswers);
        result.getFormulas().put(question.getKey(), value);
        return value;
    }

    /**
     * 应用选项关联规则，把有效选项、有效行写入求值结果
     *
     * @return 目标题是否仍有可用的选项或行
     */
    private static boolean applyCarryRules(SurveyQuestion question, List<SurveyLogicRule> rules,
                                           Map<String, SurveyQuestion> questionMap, Map<String, Object> visibleAnswers,
                                           SurveyEvaluateResult result) {
        List<String> options = null;
        List<String> rows = null;
        for (SurveyLogicRule rule : CollUtil.emptyIfNull(rules)) {
            if ("matrix_rows".equals(rule.getApplyTo())) {
                rows = filterCarryKeys(rows != null ? rows : getAxisKeys(question.getRows()),
                        rule, questionMap, visibleAnswers, result);
            } else {
                options = filterCarryKeys(options != null ? options : getOptionKeys(question.getOptions()),
                        rule, questionMap, visibleAnswers, result);
            }
        }
        if ((options != null && options.isEmpty()) || (rows != null && rows.isEmpty())) {
            return false;
        }
        if (options != null) {
            result.getOptions().put(question.getKey(), options);
        }
        if (rows != null) {
            result.getRows().put(question.getKey(), rows);
        }
        return true;
    }

    /**
     * 按源题答案过滤目标 Key；不在源题选项中的是固定项，始终保留
     */
    private static List<String> filterCarryKeys(List<String> keys, SurveyLogicRule rule,
                                                Map<String, SurveyQuestion> questionMap,
                                                Map<String, Object> visibleAnswers, SurveyEvaluateResult result) {
        SurveyQuestion source = questionMap.get(rule.getSourceQuestionKey());
        List<String> sourceKeys = source != null ? getOptionKeys(source.getOptions()) : new ArrayList<>();
        List<String> selected = asKeys(asMap(visibleAnswers.get(rule.getSourceQuestionKey())).get("keys"));
        List<String> matched = new ArrayList<>();
        if (!selected.isEmpty()) {
            if ("unselected".equals(rule.getMode())) {
                // 只取源题实际展示过的未选项，源题自身也可能受选项关联控制
                matched.addAll(result.getOptions().getOrDefault(rule.getSourceQuestionKey(), sourceKeys));
                matched.removeAll(selected);
            } else {
                matched.addAll(selected);
            }
        }
        List<String> filtered = new ArrayList<>();
        for (String key : keys) {
            if (!sourceKeys.contains(key) || matched.contains(key)) {
                filtered.add(key);
            }
        }
        return filtered;
    }

}
