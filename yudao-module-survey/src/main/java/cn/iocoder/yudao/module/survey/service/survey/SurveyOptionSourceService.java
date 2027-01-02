package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyHttpOptionConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 问卷动态选项 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyOptionSourceService {

    /**
     * 获得系统字典当前启用的选项
     *
     * @param dictType 字典类型
     * @return 选项列表，字典类型不存在时为空列表
     */
    List<SurveyOption> getDictOptionList(String dictType);

    /**
     * 实时拉取外部接口的选项，用于设计时测试；不读取缓存，失败时抛出具体原因
     *
     * @param config 外部接口配置
     * @return 选项列表
     */
    List<SurveyOption> fetchHttpOptionList(SurveyHttpOptionConfig config);

    /**
     * 填充当前可选的动态选项，用于填写与校验新提交的答案
     *
     * @param schema 问卷内容，不会被修改
     * @return 填充后的副本；没有动态选项时原样返回
     */
    SurveySchema resolveSchemaOptions(SurveySchema schema);

    /**
     * 填充当前可选的动态选项，并保留该答卷已选、但现在已停用或删除的选项，用于查看与修改已有答卷
     *
     * @param schema 答卷所属版本的问卷内容，不会被修改
     * @param answers 已有的答案
     * @return 填充后的副本；没有动态选项时原样返回
     */
    SurveySchema resolveSchemaOptions(SurveySchema schema, Map<String, Object> answers);

    /**
     * 填充全部动态选项，包含已停用的字典项与快照中的历史选项，用于统计、列表与导出
     *
     * @param schemas 同一问卷各版本的内容，会被直接修改，不能传入缓存中的对象
     */
    void fillHistoryOptions(Collection<SurveySchema> schemas);

    /**
     * 按关键词搜索选择题当前可选的选项；外部接口优先读取缓存，不可用时使用兜底快照
     *
     * @param schema 已发布版本的问卷内容，不会被修改
     * @param questionKey 题目 Key，须为选择题
     * @param keyword 关键词，匹配文案且不区分大小写；为空时不过滤
     * @param limit 最多返回的数量
     * @return 选项列表
     */
    List<SurveyOption> searchOptionList(SurveySchema schema, String questionKey, String keyword, Integer limit);

    /**
     * 获得动态选项无法用于发布的原因
     *
     * @param question 已填充当前可选选项的题目
     * @return 错误原因，不是动态选项或可以发布时返回 null
     */
    String getOptionSourceError(SurveyQuestion question);

}
