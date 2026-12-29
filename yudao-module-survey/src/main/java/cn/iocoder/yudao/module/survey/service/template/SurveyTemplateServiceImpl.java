package cn.iocoder.yudao.module.survey.service.template;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplateCreateFromSurveyReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplatePageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplateSaveReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.template.SurveyTemplateDO;
import cn.iocoder.yudao.module.survey.dal.mysql.template.SurveyTemplateMapper;
import cn.iocoder.yudao.module.survey.enums.template.SurveyTemplateTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.util.SurveyContentUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷模板 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class SurveyTemplateServiceImpl implements SurveyTemplateService {

    // TODO @AI：默认分类，要不为空？然后再 DO 里枚举下？
    /**
     * 未填写分类时的默认分类
     */
    private static final String DEFAULT_CATEGORY = "general";
    /**
     * 模板名称的最大长度
     */
    // TODO @AI：应该拿到 DO 里；
    private static final int NAME_MAX_LENGTH = 100;
    /**
     * 复制模板时追加的名称后缀
     */
    private static final String COPY_NAME_SUFFIX = " - 副本";

    @Resource
    private SurveyTemplateMapper templateMapper;

    @Resource
    private SurveyPermissionService permissionService;

    // TODO @AI：beanutils tobean？记录到 agents md 里？我们项目的风格，是默认是计量这么搞；
    @Override
    public Long createTemplate(SurveyTemplateSaveReqVO createReqVO) {
        SurveyTemplateDO template = buildTemplate(createReqVO).setId(null)
                // TODO @AI：前端如果有 status，就是必传噢，风格一致性；
                .setStatus(ObjUtil.defaultIfNull(createReqVO.getStatus(), CommonStatusEnum.ENABLE.getStatus()))
                // TODO @AI：是不是前端必传噢？
                .setSort(ObjUtil.defaultIfNull(createReqVO.getSort(), 0));
        templateMapper.insert(template);
        return template.getId();
    }

    /**
     * 构建要保存的模板，并清洗模板内容
     */
    private SurveyTemplateDO buildTemplate(SurveyTemplateSaveReqVO reqVO) {
        // TODO @AI：asserttrue？
        if (!SurveyContentUtils.isValidUrl(reqVO.getCoverUrl())) {
            throw exception(TEMPLATE_CONTENT_INVALID, "封面地址不正确");
        }
        // TODO @AI：beanutils tobean？记录到 agents md 里？我们项目的风格，是默认是计量这么搞；
        return new SurveyTemplateDO().setId(reqVO.getId()).setType(reqVO.getType()).setName(reqVO.getName())
                .setCategory(StrUtil.blankToDefault(reqVO.getCategory(), DEFAULT_CATEGORY))
                .setDescription(StrUtil.nullToEmpty(reqVO.getDescription()))
                .setCoverUrl(StrUtil.nullToEmpty(reqVO.getCoverUrl()))
                .setTags(CollUtil.distinct(CollUtil.emptyIfNull(reqVO.getTags())))
                .setContent(SurveyContentUtils.cleanTemplate(reqVO.getType(), JsonUtils.toJsonString(reqVO.getContent())))
                .setStatus(reqVO.getStatus()).setSort(reqVO.getSort());
    }

    @Override
    public Long createTemplateFromSurvey(SurveyTemplateCreateFromSurveyReqVO createReqVO, Long userId) {
        // 1. 校验权限
        SurveyDO survey = permissionService.validateSurveyWritable(createReqVO.getSurveyId(), userId);

        // 2. 提取内容
        SurveySchema schema = survey.getContent();
        String content;
        if (SurveyTemplateTypeEnum.SURVEY.getType().equals(createReqVO.getType())) {
            content = SurveyContentUtils.buildSurveyTemplate(schema);
        } else if (SurveyTemplateTypeEnum.THEME.getType().equals(createReqVO.getType())) {
            content = SurveyContentUtils.buildThemeTemplate(schema.getStyle());
        } else {
            Set<String> keys = new HashSet<>(CollUtil.emptyIfNull(createReqVO.getQuestionKeys()));
            content = SurveyContentUtils.buildQuestionTemplate(
                    filterList(schema.getQuestions(), question -> keys.contains(question.getKey())), schema.getLogicRules());
        }

        // 3. 插入
        // TODO @AI：beanutils tobean？记录到 agents md 里？我们项目的风格，是默认是计量这么搞；
        SurveyTemplateDO template = new SurveyTemplateDO().setType(createReqVO.getType()).setName(createReqVO.getName())
                .setCategory(StrUtil.blankToDefault(createReqVO.getCategory(), DEFAULT_CATEGORY))
                .setDescription("").setCoverUrl("").setTags(Collections.emptyList()).setContent(content)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setSort(0);
        templateMapper.insert(template);
        return template.getId();
    }

    @Override
    public Long copyTemplate(Long id) {
        // 1. 校验存在
        SurveyTemplateDO template = validateTemplateExists(id);

        // 2. 插入
        SurveyTemplateDO newTemplate = new SurveyTemplateDO().setType(template.getType()).setCategory(template.getCategory())
                .setName(StrUtil.sub(template.getName(), 0, NAME_MAX_LENGTH - COPY_NAME_SUFFIX.length()) + COPY_NAME_SUFFIX)
                .setDescription(template.getDescription()).setCoverUrl(template.getCoverUrl()).setTags(template.getTags())
                .setContent(template.getContent()).setStatus(CommonStatusEnum.ENABLE.getStatus()).setSort(template.getSort());
        templateMapper.insert(newTemplate);
        return newTemplate.getId();
    }

    @Override
    public void updateTemplate(SurveyTemplateSaveReqVO updateReqVO) {
        // 1. 校验
        SurveyTemplateDO template = validateTemplateExists(updateReqVO.getId());
        if (ObjUtil.notEqual(template.getType(), updateReqVO.getType())) {
            throw exception(TEMPLATE_CONTENT_INVALID, "类型不能修改");
        }

        // 2. 更新
        templateMapper.updateById(buildTemplate(updateReqVO));
    }

    @Override
    public void updateTemplateStatus(Long id, Integer status) {
        // 1. 校验存在
        validateTemplateExists(id);

        // 2. 更新
        templateMapper.updateById(new SurveyTemplateDO().setId(id).setStatus(status));
    }

    @Override
    public void deleteTemplate(Long id) {
        // 1. 校验存在
        validateTemplateExists(id);

        // 2. 删除
        templateMapper.deleteById(id);
    }

    @Override
    public SurveySchema getEnableTemplateSchema(Long id) {
        SurveyTemplateDO template = validateTemplateExists(id);
        if (ObjUtil.notEqual(template.getType(), SurveyTemplateTypeEnum.SURVEY.getType())) {
            throw exception(TEMPLATE_NOT_EXISTS);
        }
        if (CommonStatusEnum.isDisable(template.getStatus())) {
            throw exception(TEMPLATE_DISABLED);
        }
        return SurveyContentUtils.parseTemplateSchema(template.getType(), template.getContent());
    }

    @Override
    public SurveyTemplateDO getTemplate(Long id) {
        return templateMapper.selectById(id);
    }

    @Override
    public PageResult<SurveyTemplateDO> getTemplatePage(SurveyTemplatePageReqVO pageReqVO) {
        return templateMapper.selectPage(pageReqVO);
    }

    @Override
    public PageResult<SurveyTemplateDO> getEnableTemplatePage(SurveyTemplatePageReqVO pageReqVO) {
        // 登录即可访问，固定状态避免查到停用的模板
        return templateMapper.selectPage(pageReqVO.setStatus(CommonStatusEnum.ENABLE.getStatus()));
    }

    @Override
    public List<SurveyTemplateDO> getEnableTemplateList(Integer type, Integer limit) {
        return templateMapper.selectListByTypeAndStatus(type, CommonStatusEnum.ENABLE.getStatus(), limit);
    }

    /**
     * 校验模板存在
     */
    @VisibleForTesting
    SurveyTemplateDO validateTemplateExists(Long id) {
        SurveyTemplateDO template = id == null ? null : templateMapper.selectById(id);
        if (template == null) {
            throw exception(TEMPLATE_NOT_EXISTS);
        }
        return template;
    }

}
