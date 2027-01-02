package cn.iocoder.yudao.module.survey.controller.admin.template;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplateCreateFromSurveyReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplatePageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplateRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplateSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplateUpdateStatusReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.template.SurveyTemplateDO;
import cn.iocoder.yudao.module.survey.enums.template.SurveyTemplateTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.survey.util.SurveyContentUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - SURVEY 问卷模板")
@RestController
@RequestMapping("/survey/template")
@Validated
public class SurveyTemplateController {

    @Resource
    private SurveyTemplateService templateService;

    @GetMapping("/page")
    @Operation(summary = "查询问卷模板分页")
    @PreAuthorize("@ss.hasPermission('survey:template:query')")
    public CommonResult<PageResult<SurveyTemplateRespVO>> getTemplatePage(@Valid SurveyTemplatePageReqVO pageReqVO) {
        PageResult<SurveyTemplateDO> pageResult = templateService.getTemplatePage(pageReqVO);
        return success(new PageResult<>(convertList(pageResult.getList(), SurveyTemplateController::buildTemplateVO),
                pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询问卷模板", description = "用于预览与设计器插入，登录即可访问")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<SurveyTemplateRespVO> getTemplate(@RequestParam("id") Long id) {
        SurveyTemplateDO template = templateService.getTemplate(id);
        return success(template == null ? null
                : buildTemplateVO(template).setContent(JsonUtils.parseMap(template.getContent())));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询开启的问卷模板精简列表", description = "用于首页与设计器，登录即可访问")
    @Parameters({
            @Parameter(name = "type", description = "类型，不传时不限", example = "1"),
            @Parameter(name = "limit", description = "数量，默认 100", example = "6")
    })
    public CommonResult<List<SurveyTemplateRespVO>> getSimpleTemplateList(
            @RequestParam(value = "type", required = false) @InEnum(SurveyTemplateTypeEnum.class) Integer type,
            @RequestParam(value = "limit", required = false, defaultValue = "100") @Min(1) @Max(100) Integer limit) {
        List<SurveyTemplateDO> templates = templateService.getEnableTemplateList(type, limit);
        return success(convertList(templates, SurveyTemplateController::buildTemplateVO));
    }

    @GetMapping("/simple-page")
    @Operation(summary = "查询开启的问卷模板精简分页", description = "用于创建问卷时选择模板，登录即可访问；固定只查询开启的模板")
    public CommonResult<PageResult<SurveyTemplateRespVO>> getSimpleTemplatePage(@Valid SurveyTemplatePageReqVO pageReqVO) {
        PageResult<SurveyTemplateDO> pageResult = templateService.getEnableTemplatePage(pageReqVO);
        return success(new PageResult<>(convertList(pageResult.getList(), SurveyTemplateController::buildTemplateVO),
                pageResult.getTotal()));
    }

    @GetMapping("/tag-list")
    @Operation(summary = "查询问卷模板标签列表", description = "用于按标签筛选模板，登录即可访问；只统计开启的模板，按使用次数倒序")
    @Parameter(name = "type", description = "类型，不传时不限", example = "1")
    public CommonResult<List<String>> getTemplateTagList(
            @RequestParam(value = "type", required = false) @InEnum(SurveyTemplateTypeEnum.class) Integer type) {
        return success(templateService.getEnableTemplateTagList(type));
    }

    @PostMapping("/create")
    @Operation(summary = "创建问卷模板")
    @PreAuthorize("@ss.hasPermission('survey:template:create')")
    public CommonResult<Long> createTemplate(@Valid @RequestBody SurveyTemplateSaveReqVO createReqVO) {
        return success(templateService.createTemplate(createReqVO));
    }

    @PostMapping("/create-from-survey")
    @Operation(summary = "将问卷另存为模板")
    @PreAuthorize("@ss.hasPermission('survey:template:create')")
    public CommonResult<Long> createTemplateFromSurvey(@Valid @RequestBody SurveyTemplateCreateFromSurveyReqVO createReqVO) {
        return success(templateService.createTemplateFromSurvey(createReqVO, getLoginUserId()));
    }

    @PostMapping("/copy")
    @Operation(summary = "复制问卷模板")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:template:create')")
    public CommonResult<Long> copyTemplate(@RequestParam("id") Long id) {
        return success(templateService.copyTemplate(id));
    }

    @PutMapping("/update")
    @Operation(summary = "更新问卷模板")
    @PreAuthorize("@ss.hasPermission('survey:template:update')")
    public CommonResult<Boolean> updateTemplate(@Valid @RequestBody SurveyTemplateSaveReqVO updateReqVO) {
        templateService.updateTemplate(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新问卷模板状态")
    @PreAuthorize("@ss.hasPermission('survey:template:update')")
    public CommonResult<Boolean> updateTemplateStatus(@Valid @RequestBody SurveyTemplateUpdateStatusReqVO updateReqVO) {
        templateService.updateTemplateStatus(updateReqVO.getId(), updateReqVO.getStatus());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除问卷模板")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:template:delete')")
    public CommonResult<Boolean> deleteTemplate(@RequestParam("id") Long id) {
        templateService.deleteTemplate(id);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private static SurveyTemplateRespVO buildTemplateVO(SurveyTemplateDO template) {
        SurveySchema schema = SurveyContentUtils.parseTemplateSchema(template.getType(), template.getContent());
        return new SurveyTemplateRespVO().setId(template.getId()).setType(template.getType())
                .setCategory(template.getCategory()).setName(template.getName()).setDescription(template.getDescription())
                .setCoverUrl(template.getCoverUrl()).setTags(template.getTags())
                .setStatus(template.getStatus()).setSort(template.getSort())
                .setQuestionCount(SurveySchemaUtils.getAnswerableQuestions(schema).size()).setStyle(schema.getStyle())
                .setCreateTime(template.getCreateTime());
    }

}
