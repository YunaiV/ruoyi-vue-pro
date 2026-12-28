package cn.iocoder.yudao.module.survey.controller.admin.survey;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.idempotent.core.annotation.Idempotent;
import cn.iocoder.yudao.framework.idempotent.core.keyresolver.impl.UserIdempotentKeyResolver;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.*;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateChannelsReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateCollectReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateEvaluationReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdatePublicQueriesReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateWebhooksReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateWebhooksRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.*;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.service.survey.*;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyBackupBO;
import cn.iocoder.yudao.module.survey.util.SurveyContentUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 问卷")
@RestController
@RequestMapping("/survey/survey")
@Validated
public class SurveyController {

    @Resource
    private SurveyService surveyService;
    @Resource
    private SurveyDraftService draftService;
    @Resource
    private SurveyVersionService versionService;
    @Resource
    private SurveyPermissionService permissionService;
    @Resource
    private SurveyImportExportService importExportService;
    @Resource
    private SurveyAiService aiService;
    @Resource
    private SurveySettingService settingService;

    @Resource
    private AdminUserApi adminUserApi;

    // ========== 问卷 ==========

    @GetMapping("/page")
    @Operation(summary = "查询问卷分页")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<PageResult<SurveyRespVO>> getSurveyPage(@Valid SurveyPageReqVO pageReqVO) {
        PageResult<SurveyDO> pageResult = surveyService.getSurveyPage(getLoginUserId(), pageReqVO);
        return success(new PageResult<>(buildSurveyVOList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get-status-count")
    @Operation(summary = "查询各状态的问卷数量")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<SurveyStatusCountRespVO> getSurveyStatusCount(@Valid SurveyPageReqVO reqVO) {
        return success(surveyService.getSurveyStatusCount(getLoginUserId(), reqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "查询问卷")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<SurveyRespVO> getSurvey(@RequestParam("id") Long id) {
        SurveyDO survey = surveyService.getSurvey(getLoginUserId(), id);
        return success(buildSurveyVO(survey));
    }

    @PostMapping("/create")
    @Operation(summary = "创建问卷")
    @PreAuthorize("@ss.hasPermission('survey:survey:create')")
    public CommonResult<Long> createSurvey(@Valid @RequestBody SurveyCreateReqVO createReqVO) {
        return success(surveyService.createSurvey(getLoginUserId(), createReqVO));
    }

    @PostMapping("/create-from-template")
    @Operation(summary = "使用模板创建问卷")
    @PreAuthorize("@ss.hasPermission('survey:survey:create')")
    public CommonResult<Long> createSurveyFromTemplate(@Valid @RequestBody SurveyCreateFromTemplateReqVO createReqVO) {
        return success(surveyService.createSurveyFromTemplate(getLoginUserId(), createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新问卷基础信息")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> updateSurvey(@Valid @RequestBody SurveyUpdateReqVO updateReqVO) {
        surveyService.updateSurvey(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @PutMapping("/update-group")
    @Operation(summary = "移动问卷到分组")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    @Idempotent(timeout = 3, keyResolver = UserIdempotentKeyResolver.class, message = "正在移动，请勿重复提交")
    public CommonResult<Boolean> updateSurveyGroup(@Valid @RequestBody SurveyUpdateGroupReqVO updateReqVO) {
        surveyService.updateSurveyListGroupId(getLoginUserId(), updateReqVO.getIds(), updateReqVO.getGroupId());
        return success(true);
    }

    @PostMapping("/copy")
    @Operation(summary = "复制问卷")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:create')")
    public CommonResult<Long> copySurvey(@RequestParam("id") Long id) {
        return success(surveyService.copySurvey(getLoginUserId(), id));
    }

    @PutMapping("/pause")
    @Operation(summary = "暂停收集")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:publish')")
    public CommonResult<Boolean> pauseSurvey(@RequestParam("id") Long id) {
        surveyService.pauseSurvey(getLoginUserId(), id);
        return success(true);
    }

    @PutMapping("/resume")
    @Operation(summary = "继续收集")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:publish')")
    public CommonResult<Boolean> resumeSurvey(@RequestParam("id") Long id) {
        surveyService.resumeSurvey(getLoginUserId(), id);
        return success(true);
    }

    @PostMapping("/transfer-owner")
    @Operation(summary = "转交问卷")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> transferSurveyOwner(@Valid @RequestBody SurveyTransferOwnerReqVO reqVO) {
        surveyService.transferSurveyOwner(getLoginUserId(), reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除问卷，移入回收站")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:delete')")
    public CommonResult<Boolean> deleteSurvey(@RequestParam("id") Long id) {
        surveyService.deleteSurvey(getLoginUserId(), id);
        return success(true);
    }

    @PutMapping("/restore")
    @Operation(summary = "从回收站恢复问卷")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:delete')")
    public CommonResult<Boolean> restoreSurvey(@RequestParam("id") Long id) {
        surveyService.restoreSurvey(getLoginUserId(), id);
        return success(true);
    }

    @DeleteMapping("/purge")
    @Operation(summary = "彻底删除问卷")
    @Parameters({
            @Parameter(name = "id", description = "编号", required = true, example = "1024"),
            @Parameter(name = "title", description = "问卷标题，用于二次确认", required = true, example = "满意度调查")
    })
    @PreAuthorize("@ss.hasPermission('survey:survey:delete')")
    public CommonResult<Boolean> deleteSurveyPermanently(@RequestParam("id") Long id,
                                                         @RequestParam("title") String title) {
        surveyService.deleteSurveyPermanently(getLoginUserId(), id, title);
        return success(true);
    }

    // ========== 草稿与发布 ==========

    @GetMapping("/get-draft")
    @Operation(summary = "查询问卷草稿")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<SurveyDraftRespVO> getDraft(@RequestParam("id") Long id) {
        SurveyDO survey = surveyService.getSurvey(getLoginUserId(), id);
        return success(buildDraftVO(survey));
    }

    @PutMapping("/save-draft")
    @Operation(summary = "保存问卷草稿")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> saveDraft(@Valid @RequestBody SurveyDraftSaveReqVO saveReqVO) {
        draftService.saveDraft(getLoginUserId(), saveReqVO);
        return success(true);
    }

    @PostMapping("/publish-check")
    @Operation(summary = "发布前检查", description = "返回阻断发布的错误，为空表示可以发布")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<List<SurveyPublishCheckRespVO>> checkPublish(@RequestParam("id") Long id) {
        return success(draftService.checkPublish(getLoginUserId(), id));
    }

    @PostMapping("/publish")
    @Operation(summary = "发布问卷", description = "返回新的线上版本号")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:publish')")
    public CommonResult<Integer> publish(@RequestParam("id") Long id) {
        return success(draftService.publish(getLoginUserId(), id));
    }

    // ========== 投放设置 ==========

    @GetMapping("/get-setting")
    @Operation(summary = "查询投放设置")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<SurveySettingRespVO> getSurveySetting(@RequestParam("id") Long id) {
        return success(settingService.getSurveySetting(getLoginUserId(), id));
    }

    @PutMapping("/update-collect")
    @Operation(summary = "更新收集设置")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> updateCollect(@Valid @RequestBody SurveySettingUpdateCollectReqVO updateReqVO) {
        settingService.updateCollect(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @PutMapping("/update-evaluation")
    @Operation(summary = "更新测评设置", description = "写入草稿，发布后生效")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> updateEvaluation(@Valid @RequestBody SurveySettingUpdateEvaluationReqVO updateReqVO) {
        settingService.updateEvaluation(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @PutMapping("/update-channels")
    @Operation(summary = "更新投放渠道")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> updateChannels(@Valid @RequestBody SurveySettingUpdateChannelsReqVO updateReqVO) {
        settingService.updateChannels(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @PutMapping("/update-webhooks")
    @Operation(summary = "更新 Webhook 列表")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    @ApiAccessLog(sanitizeKeys = {"url", "secret"}) // 群机器人的地址自带访问令牌
    public CommonResult<SurveySettingUpdateWebhooksRespVO> updateWebhooks(
            @Valid @RequestBody SurveySettingUpdateWebhooksReqVO updateReqVO) {
        return success(settingService.updateWebhooks(getLoginUserId(), updateReqVO));
    }

    @PutMapping("/update-public-queries")
    @Operation(summary = "更新公开查询列表")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> updatePublicQueries(
            @Valid @RequestBody SurveySettingUpdatePublicQueriesReqVO updateReqVO) {
        settingService.updatePublicQueries(getLoginUserId(), updateReqVO);
        return success(true);
    }

    // ========== 导入导出与 AI ==========

    @GetMapping("/export-json")
    @Operation(summary = "导出问卷的 JSON 备份")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportSurveyJson(@RequestParam("id") Long id, HttpServletResponse response) throws IOException {
        SurveyBackupBO backup = importExportService.getBackup(getLoginUserId(), id);
        ServletUtils.writeAttachment(response, backup.getSurvey().getTitle() + ".json", JsonUtils.toJsonByte(backup));
    }

    @PostMapping("/import-json")
    @Operation(summary = "导入问卷的 JSON 备份")
    @Parameters({
            @Parameter(name = "file", description = "JSON 文件", required = true),
            @Parameter(name = "groupId", description = "分组编号，为空表示未分组", example = "1024")
    })
    @PreAuthorize("@ss.hasPermission('survey:survey:create')")
    public CommonResult<Long> importSurveyJson(@RequestParam("file") MultipartFile file,
                                               @RequestParam(value = "groupId", required = false) Long groupId) {
        return success(importExportService.importBackup(getLoginUserId(), file, groupId));
    }

    @GetMapping("/get-import-template")
    @Operation(summary = "下载题目导入模板")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public void importTemplate(HttpServletResponse response) throws IOException {
        ExcelUtils.write(response, "题目导入模板.xlsx", "题目", SurveyQuestionImportExcelVO.class,
                importExportService.getQuestionImportTemplateList());
    }

    @PostMapping("/import-excel-questions")
    @Operation(summary = "解析 Excel 题目", description = "只返回解析结果，不保存")
    @Parameters({
            @Parameter(name = "id", description = "编号", required = true, example = "1024"),
            @Parameter(name = "file", description = "Excel 文件", required = true)
    })
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<SurveyQuestionImportRespVO> importExcelQuestions(@RequestParam("id") Long id,
                                                                         @RequestParam("file") MultipartFile file) {
        return success(importExportService.importQuestionList(getLoginUserId(), id, file));
    }

    @PostMapping("/ai-generate")
    @Operation(summary = "AI 生成大纲或题目", description = "只返回生成结果，不保存")
    @PreAuthorize("@ss.hasAnyPermissions('survey:survey:create', 'survey:survey:update')")
    public CommonResult<SurveyAiGenerateRespVO> generateByAi(@Valid @RequestBody SurveyAiGenerateReqVO reqVO) {
        return success(aiService.generate(getLoginUserId(), reqVO));
    }

    // ========== VO 拼装 ==========

    private SurveyRespVO buildSurveyVO(SurveyDO survey) {
        if (survey == null) {
            return null;
        }
        return buildSurveyVOList(Collections.singletonList(survey)).get(0);
    }

    private List<SurveyRespVO> buildSurveyVOList(List<SurveyDO> surveys) {
        if (CollUtil.isEmpty(surveys)) {
            return Collections.emptyList();
        }
        // 1. 查询关联数据
        Set<Long> ids = convertSet(surveys, SurveyDO::getId);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(surveys, SurveyDO::getOwnerId));
        Map<Long, Integer> levelMap = permissionService.getPermissionLevelMap(surveys, getLoginUserId());
        Set<Long> changedIds = draftService.getUnpublishedChangeSurveyIds(ids);
        Set<Long> lockedIds = surveyService.getAnonymousLockedSurveyIds(ids);
        // 2. 拼装
        return BeanUtils.toBean(surveys, SurveyRespVO.class, vo -> {
            MapUtils.findAndThen(userMap, vo.getOwnerId(), owner -> vo.setOwnerName(owner.getNickname()));
            vo.setPermissionLevel(levelMap.get(vo.getId()))
                    .setHasUnpublishedChange(changedIds.contains(vo.getId()))
                    .setAnonymousLocked(lockedIds.contains(vo.getId()));
        });
    }

    private SurveyDraftRespVO buildDraftVO(SurveyDO survey) {
        SurveyVersionDO version = versionService.getVersion(survey.getId(), survey.getVersion());
        return BeanUtils.toBean(survey, SurveyDraftRespVO.class)
                .setHasUnpublishedChange(SurveyContentUtils.hasUnpublishedChange(survey, version))
                .setPermissionLevel(permissionService.getPermissionLevel(survey, getLoginUserId()));
    }

}
