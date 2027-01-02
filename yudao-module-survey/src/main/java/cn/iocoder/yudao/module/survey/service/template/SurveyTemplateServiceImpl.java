package cn.iocoder.yudao.module.survey.service.template;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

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

    /**
     * 复制模板时追加的名称后缀
     */
    private static final String COPY_NAME_SUFFIX = " - 副本";

    @Resource
    private SurveyTemplateMapper templateMapper;

    @Resource
    private SurveyPermissionService permissionService;

    @Override
    public Long createTemplate(SurveyTemplateSaveReqVO createReqVO) {
        SurveyTemplateDO template = buildTemplate(createReqVO).setId(null);
        templateMapper.insert(template);
        return template.getId();
    }

    /**
     * 构建要保存的模板，并清洗模板内容
     */
    private SurveyTemplateDO buildTemplate(SurveyTemplateSaveReqVO reqVO) {
        // 1. 校验封面地址
        Assert.isTrue(SurveyContentUtils.isValidUrl(reqVO.getCoverUrl()),
                () -> exception(TEMPLATE_CONTENT_INVALID, "封面地址不正确"));

        // 2. 转换，并处理默认值与模板内容
        String content = SurveyContentUtils.cleanTemplate(reqVO.getType(), JsonUtils.toJsonString(reqVO.getContent()));
        return BeanUtils.toBean(reqVO, SurveyTemplateDO.class)
                .setCategory(StrUtil.blankToDefault(reqVO.getCategory(), SurveyTemplateDO.CATEGORY_DEFAULT))
                .setDescription(StrUtil.nullToEmpty(reqVO.getDescription()))
                .setCoverUrl(StrUtil.nullToEmpty(reqVO.getCoverUrl()))
                .setTags(CollUtil.distinct(CollUtil.emptyIfNull(reqVO.getTags()))).setContent(content);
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
        SurveyTemplateDO template = BeanUtils.toBean(createReqVO, SurveyTemplateDO.class)
                .setCategory(StrUtil.blankToDefault(createReqVO.getCategory(), SurveyTemplateDO.CATEGORY_DEFAULT))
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
        String name = StrUtil.sub(template.getName(), 0, SurveyTemplateDO.NAME_MAX_LENGTH - COPY_NAME_SUFFIX.length())
                + COPY_NAME_SUFFIX;
        SurveyTemplateDO newTemplate = BeanUtils.toBean(template, SurveyTemplateDO.class).setId(null)
                .setName(name).setStatus(CommonStatusEnum.ENABLE.getStatus());
        newTemplate.clean();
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

    @Override
    public List<String> getEnableTemplateTagList(Integer type) {
        // 1. 统计各标签的使用次数；没有标签的模板返回空列表或 null
        Map<String, Integer> countMap = new TreeMap<>();
        for (SurveyTemplateDO template : templateMapper.selectTagsListByTypeAndStatus(
                type, CommonStatusEnum.ENABLE.getStatus())) {
            if (template != null) {
                CollUtil.emptyIfNull(template.getTags()).forEach(tag -> countMap.merge(tag, 1, Integer::sum));
            }
        }
        // 2. 按次数倒序；排序是稳定的，次数相同时保持标签的顺序
        List<String> tags = new ArrayList<>(countMap.keySet());
        tags.sort(Comparator.comparing((String tag) -> countMap.get(tag)).reversed());
        return tags;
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
