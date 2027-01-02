package cn.iocoder.yudao.module.survey.service.template;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplateCreateFromSurveyReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplatePageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplateSaveReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.template.SurveyTemplateDO;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import jakarta.validation.Valid;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 问卷模板 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyTemplateService {

    /**
     * 创建模板
     *
     * @param createReqVO 创建信息
     * @return 模板编号
     */
    Long createTemplate(@Valid SurveyTemplateSaveReqVO createReqVO);

    /**
     * 将问卷草稿另存为模板；不含投放设置、名额等信息
     *
     * @param createReqVO 创建信息
     * @param userId 用户编号，要求有问卷的编辑权限
     * @return 模板编号
     */
    Long createTemplateFromSurvey(@Valid SurveyTemplateCreateFromSurveyReqVO createReqVO, Long userId);

    /**
     * 复制模板
     *
     * @param id 模板编号
     * @return 新模板编号
     */
    Long copyTemplate(Long id);

    /**
     * 更新模板
     *
     * @param updateReqVO 更新信息
     */
    void updateTemplate(@Valid SurveyTemplateSaveReqVO updateReqVO);

    /**
     * 更新模板状态
     *
     * @param id 模板编号
     * @param status 状态
     */
    void updateTemplateStatus(Long id, Integer status);

    /**
     * 删除模板
     *
     * @param id 模板编号
     */
    void deleteTemplate(Long id);

    /**
     * 获得问卷模板的内容；模板不存在、已停用或类型不是问卷时抛出异常
     *
     * @param id 模板编号
     * @return 问卷内容
     */
    SurveySchema getEnableTemplateSchema(Long id);

    /**
     * 获得模板
     *
     * @param id 模板编号
     * @return 模板，不存在时返回 null
     */
    SurveyTemplateDO getTemplate(Long id);

    /**
     * 获得模板分页
     *
     * @param pageReqVO 分页查询
     * @return 模板分页
     */
    PageResult<SurveyTemplateDO> getTemplatePage(SurveyTemplatePageReqVO pageReqVO);

    /**
     * 获得开启的模板分页
     *
     * @param pageReqVO 分页查询，其中的状态条件不生效
     * @return 模板分页
     */
    PageResult<SurveyTemplateDO> getEnableTemplatePage(SurveyTemplatePageReqVO pageReqVO);

    /**
     * 获得开启的模板列表
     *
     * @param type 类型，为空时不限
     * @param limit 数量
     * @return 模板列表
     */
    List<SurveyTemplateDO> getEnableTemplateList(Integer type, Integer limit);

    /**
     * 获得开启的模板使用的标签，已去重
     *
     * @param type 类型，为空时不限
     * @return 标签列表，按使用次数倒序；次数相同时按标签排序
     */
    List<String> getEnableTemplateTagList(Integer type);

}
