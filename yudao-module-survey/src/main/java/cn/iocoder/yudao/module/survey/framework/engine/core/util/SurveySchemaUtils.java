package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
     * 去掉计分规则，避免答题端看到分值
     *
     * @param schema 问卷内容，不会被修改
     * @return 新的问卷内容
     */
    public static SurveySchema stripForPublic(SurveySchema schema) {
        return copy(schema).setEvaluation(null);
    }

}
