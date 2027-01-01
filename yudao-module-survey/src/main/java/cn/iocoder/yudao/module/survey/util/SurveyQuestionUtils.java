package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import lombok.experimental.UtilityClass;

import java.util.*;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

// TODO DONE @AI：QuestionUtils，是不是可以去掉 Merged 这个关键字噢？；已重命名为 SurveyQuestionUtils
/**
 * 跨版本题目工具类
 *
 * 答卷引用提交时的版本，列表、导出、统计要同时覆盖历史版本里已删除的题目和选项
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyQuestionUtils {

    /**
     * 合并各版本的可作答题目
     *
     * @param versions 版本列表，按版本号倒序
     * @param schemaLoader 按版本号加载问卷内容；返回的对象会被修改
     * @return 题目 Map，Key 为题目 Key；最新版本的题目按题序在前，已删除的在后
     */
    public static Map<String, SurveyMergedQuestionRespBO> mergeQuestionMap(List<SurveyVersionDO> versions,
                                                                       Function<Integer, SurveySchema> schemaLoader) {
        Map<String, SurveyMergedQuestionRespBO> result = new LinkedHashMap<>();
        for (int i = 0; i < versions.size(); i++) {
            SurveyVersionDO version = versions.get(i);
            SurveySchema schema = schemaLoader.apply(version.getVersion());
            if (schema == null || CollUtil.isEmpty(schema.getQuestions())) {
                continue;
            }
            for (SurveyQuestion question : SurveySchemaUtils.getAnswerableQuestions(schema)) {
                SurveyMergedQuestionRespBO merged = result.get(question.getKey());
                if (merged == null) {
                    merged = new SurveyMergedQuestionRespBO().setQuestion(question).setRemoved(i > 0)
                            .setVersion(version.getVersion()).setDynamicOption(SurveyValueUtils.isDynamicOption(question));
                    merged.getRemovedOptionKeys().addAll(convertSet(question.getOptions(), SurveyOption::getKey,
                            option -> Boolean.TRUE.equals(option.getRemoved())));
                    result.put(question.getKey(), merged);
                    continue;
                }
                mergeQuestion(merged, question);
            }
        }
        return result;
    }

    /**
     * 把历史版本的题目并入：只补最新版本没有的选项、行、列等，并登记为已删除
     */
    private static void mergeQuestion(SurveyMergedQuestionRespBO merged, SurveyQuestion history) {
        SurveyQuestion question = merged.getQuestion();
        // 题型变化时，只有答案形态同属一类（如单选改多选）才能合并，否则历史结构和当前题型对不上
        if (ObjUtil.notEqual(question.getType(), history.getType())
                && !SurveyAnswerUtils.isSameShape(question, history)) {
            return;
        }
        // 只登记标记，不改最新版本选项的「其他」属性
        if (CollUtil.contains(history.getOptions(), option -> Boolean.TRUE.equals(option.getOther()))) {
            merged.setHistoryOther(true);
        }
        if (SurveyValueUtils.isDynamicOption(history)) {
            merged.setDynamicOption(true);
        }
        if (SurveyValueUtils.hasScoreInput(history)) {
            merged.setHistoryScoreInput(true);
        }
        question.setOptions(mergeOptions(question.getOptions(), history.getOptions(), merged.getRemovedOptionKeys()))
                .setRows(mergeAxes(question.getRows(), history.getRows(), merged.getRemovedRowKeys(),
                        merged.getRemovedOptionKeys()))
                .setCols(mergeAxes(question.getCols(), history.getCols(), merged.getRemovedColumnKeys(),
                        merged.getRemovedOptionKeys()))
                .setBlanks(mergeAxes(question.getBlanks(), history.getBlanks(), merged.getRemovedColumnKeys(),
                        merged.getRemovedOptionKeys()))
                .setChildren(mergeChildren(question.getChildren(), history.getChildren(), merged));
    }

    /**
     * 合并选项，级联按层递归
     */
    private static List<SurveyOption> mergeOptions(List<SurveyOption> options, List<SurveyOption> histories,
                                                   Set<String> removedKeys) {
        if (CollUtil.isEmpty(histories)) {
            return options;
        }
        Map<String, SurveyOption> result = new LinkedHashMap<>();
        CollUtil.emptyIfNull(options).forEach(option -> result.put(option.getKey(), option));
        for (SurveyOption history : histories) {
            SurveyOption option = result.get(history.getKey());
            if (option == null) {
                result.put(history.getKey(), history);
                collectOptionKeys(history, removedKeys);
                continue;
            }
            option.setChildren(mergeOptions(option.getChildren(), history.getChildren(), removedKeys));
        }
        return new ArrayList<>(result.values());
    }

    /**
     * 收集选项及其全部下级的 Key
     */
    private static void collectOptionKeys(SurveyOption option, Set<String> keys) {
        keys.add(option.getKey());
        CollUtil.emptyIfNull(option.getChildren()).forEach(child -> collectOptionKeys(child, keys));
    }

    /**
     * 合并矩阵行、列或填空项
     */
    private static List<SurveyAxis> mergeAxes(List<SurveyAxis> axes, List<SurveyAxis> histories,
                                              Set<String> removedKeys, Set<String> removedOptionKeys) {
        if (CollUtil.isEmpty(histories)) {
            return axes;
        }
        Map<String, SurveyAxis> result = new LinkedHashMap<>();
        CollUtil.emptyIfNull(axes).forEach(axis -> result.put(axis.getKey(), axis));
        for (SurveyAxis history : histories) {
            SurveyAxis axis = result.get(history.getKey());
            if (axis == null) {
                result.put(history.getKey(), history);
                removedKeys.add(history.getKey());
                continue;
            }
            axis.setOptions(mergeOptions(axis.getOptions(), history.getOptions(), removedOptionKeys));
        }
        return new ArrayList<>(result.values());
    }

    /**
     * 合并子表单子题
     */
    private static List<SurveyQuestion> mergeChildren(List<SurveyQuestion> children, List<SurveyQuestion> histories,
                                                      SurveyMergedQuestionRespBO merged) {
        if (CollUtil.isEmpty(histories)) {
            return children;
        }
        Map<String, SurveyQuestion> result = new LinkedHashMap<>();
        CollUtil.emptyIfNull(children).forEach(child -> result.put(child.getKey(), child));
        for (SurveyQuestion history : histories) {
            SurveyQuestion child = result.get(history.getKey());
            if (child == null) {
                result.put(history.getKey(), history);
                merged.getRemovedColumnKeys().add(history.getKey());
                continue;
            }
            if (!SurveyValueUtils.isDynamicOption(child)) {
                child.setOptions(mergeOptions(child.getOptions(), history.getOptions(), merged.getRemovedOptionKeys()));
                continue;
            }
            // 不同子题的动态选项 Key 可能相同，因此标记在选项上，不放入整题共用的集合
            Set<String> removedKeys = new HashSet<>();
            child.setOptions(mergeOptions(child.getOptions(), history.getOptions(), removedKeys));
            child.getOptions().stream().filter(option -> removedKeys.contains(option.getKey()))
                    .forEach(option -> option.setRemoved(true));
        }
        return new ArrayList<>(result.values());
    }

    /**
     * 给已从最新版本删除的选项、行、列、填空项与子题的文案加上「（已删除）」，直接修改传入的题目
     *
     * @param merged 合并后的题目
     */
    public static void markRemoved(SurveyMergedQuestionRespBO merged) {
        SurveyQuestion question = merged.getQuestion();
        Set<String> removedOptionKeys = merged.getRemovedOptionKeys();
        markRemovedOptions(question.getOptions(), removedOptionKeys);
        markRemovedAxes(question.getRows(), merged.getRemovedRowKeys(), removedOptionKeys);
        markRemovedAxes(question.getCols(), merged.getRemovedColumnKeys(), removedOptionKeys);
        markRemovedAxes(question.getBlanks(), merged.getRemovedColumnKeys(), removedOptionKeys);
        for (SurveyQuestion child : CollUtil.emptyIfNull(question.getChildren())) {
            if (merged.getRemovedColumnKeys().contains(child.getKey())) {
                child.setTitle(getRemovedLabel(child.getKey(), child.getTitle()));
            } else {
                markRemovedOptions(child.getOptions(), removedOptionKeys);
            }
        }
    }

    /**
     * 标注已删除的选项；整个分支被删除时，只标注最上层
     */
    private static void markRemovedOptions(List<SurveyOption> options, Set<String> removedKeys) {
        for (SurveyOption option : CollUtil.emptyIfNull(options)) {
            if (removedKeys.contains(option.getKey()) || Boolean.TRUE.equals(option.getRemoved())) {
                option.setLabel(getRemovedLabel(option.getKey(), option.getLabel()));
            } else {
                markRemovedOptions(option.getChildren(), removedKeys);
            }
        }
    }

    /**
     * 标注已删除的矩阵行、列或填空项
     */
    private static void markRemovedAxes(List<SurveyAxis> axes, Set<String> removedKeys, Set<String> removedOptionKeys) {
        for (SurveyAxis axis : CollUtil.emptyIfNull(axes)) {
            if (removedKeys.contains(axis.getKey())) {
                axis.setLabel(getRemovedLabel(axis.getKey(), axis.getLabel()));
            } else {
                markRemovedOptions(axis.getOptions(), removedOptionKeys);
            }
        }
    }

    /**
     * 获得已删除项的文案，没有文案时使用 Key
     */
    private static String getRemovedLabel(String key, String label) {
        return StrUtil.emptyToDefault(label, key) + "（已删除）";
    }

}
