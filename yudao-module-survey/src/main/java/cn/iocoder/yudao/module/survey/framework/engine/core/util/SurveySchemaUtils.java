package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

/**
 * 问卷内容工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveySchemaUtils {

    /**
     * 解析问卷内容，补齐缺失的列表与外观
     *
     * @param content JSON 字符串，空白时返回空问卷
     * @return 问卷内容
     */
    public static SurveySchema parse(String content) {
        SurveySchema schema = StrUtil.isBlank(content) ? null : JsonUtils.parseObject(content, SurveySchema.class);
        if (schema == null) {
            schema = new SurveySchema();
        }
        if (schema.getQuestions() == null) {
            schema.setQuestions(new ArrayList<>());
        }
        if (schema.getLogicRules() == null) {
            schema.setLogicRules(new ArrayList<>());
        }
        if (schema.getStyle() == null) {
            schema.setStyle(createDefaultStyle());
        }
        return schema;
    }

    /**
     * 复制问卷内容，补齐缺失的列表与外观
     *
     * @param schema 问卷内容，不会被修改；为空时返回空问卷
     * @return 新的问卷内容
     */
    public static SurveySchema copy(SurveySchema schema) {
        return parse(toJson(schema));
    }

    /**
     * 转换问卷结构为 JSON 字符串
     */
    public static String toJson(SurveySchema schema) {
        return JsonUtils.toJsonString(schema);
    }

    /**
     * 创建默认外观，取值为内置主题 blue
     */
    public static SurveyStyleConfig createDefaultStyle() {
        return new SurveyStyleConfig().setTheme("blue")
                .setPrimaryColor("#1677FF").setProgressColor("#1677FF").setBackgroundColor("#EFF5FF")
                .setShowNumber(true).setShowProgress(true).setShowTypeLabel(false).setShowDescription(true)
                .setPaginationMode("page").setShuffleQuestions(false);
    }

    /**
     * 获得题目 Map，按题序；重复 Key 取第一个
     */
    public static Map<String, SurveyQuestion> getQuestionMap(SurveySchema schema) {
        Map<String, SurveyQuestion> map = new LinkedHashMap<>();
        for (SurveyQuestion question : schema != null ? CollUtil.emptyIfNull(schema.getQuestions())
                : Collections.<SurveyQuestion>emptyList()) {
            map.putIfAbsent(question.getKey(), question);
        }
        return map;
    }

    /**
     * 是否为可答题型
     */
    public static boolean isAnswerable(String type) {
        SurveyQuestionTypeEnum typeEnum = SurveyQuestionTypeEnum.of(type);
        return typeEnum != null && !typeEnum.isStatic();
    }

    /**
     * 获得可作答的题目，不包含说明、分页等展示题
     */
    public static List<SurveyQuestion> getAnswerableQuestions(SurveySchema schema) {
        return filterList(schema.getQuestions(), question -> isAnswerable(question.getType()));
    }

    /**
     * 判断是否包含成员、部门选择题
     */
    public static boolean hasOrganizationSelect(SurveySchema schema) {
        return CollUtil.contains(getAnswerableQuestions(schema),
                question -> SurveyQuestionTypeEnum.of(question.getType()).isOrganizationSelect());
    }

    /**
     * 获得选项来自系统字典或外部接口的题目，包含子表单的子题
     */
    public static List<SurveyQuestion> getDynamicOptionQuestions(SurveySchema schema) {
        List<SurveyQuestion> questions = new ArrayList<>();
        for (SurveyQuestion question : CollUtil.emptyIfNull(schema.getQuestions())) {
            questions.add(question);
            questions.addAll(CollUtil.emptyIfNull(question.getChildren()));
        }
        return filterList(questions, SurveyValueUtils::isDynamicOption);
    }

    /**
     * 判断是否有题目的选项来自系统字典或外部接口
     */
    public static boolean hasDynamicOption(SurveySchema schema) {
        return schema != null && CollUtil.isNotEmpty(getDynamicOptionQuestions(schema));
    }

    /**
     * 动态选项只保留当前可选的，以及答案已选的；已删除的选项使用答案中的文案快照，没有快照时以 Key 作为文案
     *
     * @param schema 已填充全部动态选项的问卷内容，会被修改
     * @param answers 已有的答案，可为空
     */
    public static void retainAnswerOptions(SurveySchema schema, Map<String, Object> answers) {
        for (SurveyQuestion question : CollUtil.emptyIfNull(schema.getQuestions())) {
            Object answer = answers != null ? answers.get(question.getKey()) : null;
            retainAnswerOptions(question, Collections.singletonList(answer));
            for (SurveyQuestion child : CollUtil.emptyIfNull(question.getChildren())) {
                retainAnswerOptions(child, convertList(SurveyValueUtils.asList(answer),
                        row -> SurveyValueUtils.asMap(row).get(child.getKey())));
            }
        }
    }

    /**
     * 处理一道题的动态选项；子题在每行各有一个答案
     */
    private static void retainAnswerOptions(SurveyQuestion question, List<Object> answers) {
        if (!SurveyValueUtils.isDynamicOption(question)) {
            return;
        }
        if (SurveyQuestionTypeEnum.CASCADER.getType().equals(question.getType())) {
            Map<String, Object> answer = SurveyValueUtils.asMap(CollUtil.getFirst(answers));
            question.setOptions(retainPathOptions(question.getOptions(), SurveyValueUtils.asKeys(answer.get("paths")),
                    SurveyValueUtils.asMap(answer.get("labels"))));
            return;
        }
        Set<String> selectedKeys = new LinkedHashSet<>();
        Map<String, Object> labels = new LinkedHashMap<>();
        for (Object answer : answers) {
            selectedKeys.addAll(SurveyValueUtils.asKeys(SurveyValueUtils.asMap(answer).get("keys")));
            labels.putAll(SurveyValueUtils.asMap(SurveyValueUtils.asMap(answer).get("labels")));
        }
        List<SurveyOption> options = new ArrayList<>(CollUtil.emptyIfNull(question.getOptions()));
        options.removeIf(option -> Boolean.TRUE.equals(option.getRemoved()) && !selectedKeys.contains(option.getKey()));
        selectedKeys.removeAll(SurveyValueUtils.getOptionKeys(options));
        for (String key : selectedKeys) {
            String label = StrUtil.emptyToDefault(SurveyValueUtils.toText(labels.get(key)), key);
            options.add(new SurveyOption().setKey(key).setLabel(SurveyTextUtils.escapeHtml(label)).setRemoved(true));
        }
        question.setOptions(options);
    }

    /**
     * 处理级联的一级选项：移除没有选中的历史选项，并补齐路径中已不存在的选项
     *
     * @param options 当前层级的选项，会被修改
     * @param paths 从当前层级开始的选中路径
     * @param labels 答案中的文案快照，Key 为选项 Key
     * @return 处理后的选项
     */
    private static List<SurveyOption> retainPathOptions(List<SurveyOption> options, List<String> paths,
                                                        Map<String, Object> labels) {
        String selectedKey = CollUtil.getFirst(paths);
        List<String> childPaths = CollUtil.sub(paths, 1, paths.size());
        List<SurveyOption> result = filterList(options,
                option -> !Boolean.TRUE.equals(option.getRemoved()) || option.getKey().equals(selectedKey));
        if (selectedKey != null && SurveyValueUtils.findOption(result, selectedKey) == null) {
            String label = StrUtil.emptyToDefault(SurveyValueUtils.toText(labels.get(selectedKey)), selectedKey);
            result.add(new SurveyOption().setKey(selectedKey).setLabel(SurveyTextUtils.escapeHtml(label)).setRemoved(true));
        }
        for (SurveyOption option : result) {
            List<SurveyOption> children = retainPathOptions(option.getChildren(),
                    option.getKey().equals(selectedKey) ? childPaths : Collections.emptyList(), labels);
            // 没有下级时须为空，否则会被当作还能继续选择
            option.setChildren(CollUtil.isEmpty(children) ? null : children);
        }
        return result;
    }

    /**
     * 去掉计分规则与外部接口配置，避免答题端看到分值，以及接口地址、请求头中的令牌
     *
     * @param schema 问卷内容，不会被修改
     * @return 新的问卷内容
     */
    public static SurveySchema stripForPublic(SurveySchema schema) {
        SurveySchema result = copy(schema).setEvaluation(null);
        getDynamicOptionQuestions(result).forEach(question -> question.setOptionHttp(null).setOptionDictType(null));
        return result;
    }

}
