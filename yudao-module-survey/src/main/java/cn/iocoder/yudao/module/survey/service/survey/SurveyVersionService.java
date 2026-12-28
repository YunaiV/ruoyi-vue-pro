package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionBO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 问卷发布版本 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyVersionService {

    /**
     * 获得版本
     *
     * @param surveyId 问卷编号
     * @param version 版本号
     * @return 版本；版本号为空或不存在时返回 null
     */
    SurveyVersionDO getVersion(Long surveyId, Integer version);

    /**
     * 从缓存获得版本；版本发布后不再变化，因此缓存无需失效
     *
     * @param surveyId 问卷编号
     * @param version 版本号，不能为空
     * @return 版本
     */
    SurveyVersionDO getVersionFromCache(Long surveyId, Integer version);

    /**
     * 校验版本存在
     *
     * @param surveyId 问卷编号
     * @param version 版本号
     * @return 版本
     */
    SurveyVersionDO validateVersionExists(Long surveyId, Integer version);

    /**
     * 获得问卷当前发布版本的标题，用于对填写人展示，不带出未发布的草稿标题
     *
     * @param survey 问卷
     * @return 发布版本的标题；尚未发布时返回主档标题
     */
    default String getPublishedTitle(SurveyDO survey) {
        SurveyVersionDO version = getVersion(survey.getId(), survey.getVersion());
        return version != null ? version.getTitle() : survey.getTitle();
    }

    /**
     * 获得版本的问卷内容；每次返回新对象，可安全修改
     *
     * @param surveyId 问卷编号
     * @param version 版本号
     * @return 问卷内容
     */
    SurveySchema getSchema(Long surveyId, Integer version);

    /**
     * 获得各版本的问卷内容
     *
     * @param surveyId 问卷编号
     * @return 问卷内容列表，按版本号倒序
     */
    List<SurveySchema> getSchemaList(Long surveyId);

    /**
     * 获得各版本合并后的可作答题目
     *
     * @param surveyId 问卷编号
     * @return 题目 Map，Key 为题目 Key；最新版本的题目按题序在前，已删除的在后
     */
    Map<String, SurveyMergedQuestionBO> getMergedQuestionMap(Long surveyId);

    /**
     * 获得问卷的版本列表，按版本号倒序，不含 content
     *
     * @param surveyId 问卷编号
     * @return 版本列表
     */
    List<SurveyVersionDO> getVersionListBySurveyId(Long surveyId);

    /**
     * 获得指定的版本列表，包含 content
     *
     * @param surveyId 问卷编号
     * @param versions 版本号列表
     * @return 版本列表
     */
    List<SurveyVersionDO> getVersionList(Long surveyId, Collection<Integer> versions);

    /**
     * 创建版本，版本号在该问卷的最大版本号上加 1
     *
     * @param version 版本
     */
    void createVersion(SurveyVersionDO version);

    /**
     * 删除问卷的全部版本
     *
     * @param surveyId 问卷编号
     */
    void deleteVersionListBySurveyId(Long surveyId);

}
