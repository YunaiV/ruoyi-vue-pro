package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import lombok.experimental.UtilityClass;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

/**
 * 卷内随机抽题工具类
 *
 * 固定题必出，其余可作答的题目组成随机池，每份答卷从中抽取指定数量；说明、分页等展示题不参与抽取
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyRandomDrawUtils {

    /**
     * 判断是否开启卷内随机抽题
     */
    public static boolean isEnabled(SurveySchema schema) {
        SurveyStyleConfig style = schema != null ? schema.getStyle() : null;
        return style != null && Boolean.TRUE.equals(style.getRandomDrawEnabled());
    }

    /**
     * 获得随机池的题目 Key，按题序
     */
    public static List<String> getPoolKeys(SurveySchema schema) {
        Collection<String> fixedKeys = CollUtil.emptyIfNull(schema.getStyle().getFixedQuestionKeys());
        return convertList(SurveySchemaUtils.getAnswerableQuestions(schema), SurveyQuestion::getKey,
                question -> !fixedKeys.contains(question.getKey()));
    }

    /**
     * 抽题：保留全部固定题，再从随机池中无放回抽取
     *
     * @param schema 问卷内容
     * @return 抽中的题目 Key，按题序
     */
    public static List<String> draw(SurveySchema schema) {
        List<String> poolKeys = getPoolKeys(schema);
        Collections.shuffle(poolKeys);
        List<String> undrawnKeys = CollUtil.sub(poolKeys, getDrawCount(schema), poolKeys.size());
        return getDrawnKeys(schema, new HashSet<>(undrawnKeys));
    }

    /**
     * 判断抽题结果是否合法：包含全部固定题，以及恰好指定数量的随机池题目
     *
     * @param schema 问卷内容
     * @param drawnKeys 抽中的题目 Key
     * @return 是否合法
     */
    public static boolean isValid(SurveySchema schema, Collection<String> drawnKeys) {
        if (CollUtil.isEmpty(drawnKeys)) {
            return false;
        }
        Set<String> keys = new HashSet<>(drawnKeys);
        List<String> poolKeys = getPoolKeys(schema);
        long poolCount = poolKeys.stream().filter(keys::contains).count();
        List<String> fixedKeys = getDrawnKeys(schema, new HashSet<>(poolKeys));
        return keys.size() == drawnKeys.size() && keys.containsAll(fixedKeys)
                && poolCount == Math.min(getDrawCount(schema), poolKeys.size())
                && keys.size() == fixedKeys.size() + poolCount;
    }

    /**
     * 根据答案推断抽中的题目：固定题，以及已作答的随机池题目；用于补录、导入，以及没有保存抽题结果的历史答卷
     *
     * @param schema 问卷内容
     * @param answersList 修改前、修改后的答案
     * @return 抽中的题目 Key，按题序
     */
    public static List<String> inferDrawnKeys(SurveySchema schema, Collection<Map<String, Object>> answersList) {
        Set<String> undrawnKeys = new HashSet<>(getPoolKeys(schema));
        for (Map<String, Object> answers : answersList) {
            if (answers != null) {
                undrawnKeys.removeIf(key -> !SurveyValueUtils.isEmptyValue(answers.get(key)));
            }
        }
        return getDrawnKeys(schema, undrawnKeys);
    }

    /**
     * 构建只包含抽中题目的问卷内容；展示题全部保留，它们可能是跳转的目标
     *
     * @param schema 问卷内容，不会被修改
     * @param drawnKeys 抽中的题目 Key
     * @return 新的问卷内容，题目对象与原内容共用
     */
    public static SurveySchema buildDrawnSchema(SurveySchema schema, Collection<String> drawnKeys) {
        Set<String> keys = new HashSet<>(drawnKeys);
        return new SurveySchema().setWelcome(schema.getWelcome())
                .setQuestions(filterList(schema.getQuestions(), question -> keys.contains(question.getKey())
                        || !SurveySchemaUtils.isAnswerable(question.getType())))
                .setLogicRules(schema.getLogicRules()).setStyle(schema.getStyle()).setEvaluation(schema.getEvaluation())
                .setI18n(schema.getI18n());
    }

    /**
     * 构建一份已有答卷对应的问卷内容，优先使用答卷保存的抽题结果；没有开启抽题时返回原内容
     *
     * @param schema 问卷内容，不会被修改
     * @param drawnKeys 答卷保存的抽题结果；为空时按答案推断
     * @param answersList 修改前、修改后的答案，参见 {@link #inferDrawnKeys(SurveySchema, Collection)}
     * @return 问卷内容
     */
    public static SurveySchema buildAnswerSchema(SurveySchema schema, Collection<String> drawnKeys,
                                                 Collection<Map<String, Object>> answersList) {
        if (!isEnabled(schema) || CollUtil.isEmpty(drawnKeys)) {
            return buildAnswerSchema(schema, answersList);
        }
        return buildDrawnSchema(schema, drawnKeys);
    }

    /**
     * 构建一份没有保存抽题结果的答卷对应的问卷内容；没有开启抽题时返回原内容
     *
     * @param schema 问卷内容，不会被修改
     * @param answersList 修改前、修改后的答案，参见 {@link #inferDrawnKeys(SurveySchema, Collection)}
     * @return 问卷内容
     */
    public static SurveySchema buildAnswerSchema(SurveySchema schema, Collection<Map<String, Object>> answersList) {
        return isEnabled(schema) ? buildDrawnSchema(schema, inferDrawnKeys(schema, answersList)) : schema;
    }

    private static int getDrawCount(SurveySchema schema) {
        return Math.max(0, ObjUtil.defaultIfNull(schema.getStyle().getRandomDrawCount(), 0));
    }

    /**
     * 获得去掉未抽中题目后的可作答题目 Key，按题序
     */
    private static List<String> getDrawnKeys(SurveySchema schema, Set<String> undrawnKeys) {
        return convertList(SurveySchemaUtils.getAnswerableQuestions(schema), SurveyQuestion::getKey,
                question -> !undrawnKeys.contains(question.getKey()));
    }

}
