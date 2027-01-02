package cn.iocoder.yudao.module.survey.controller.admin.survey;

import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.enums.ContentTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.idempotent.core.annotation.Idempotent;
import cn.iocoder.yudao.framework.idempotent.core.keyresolver.impl.UserIdempotentKeyResolver;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.ratelimiter.core.keyresolver.impl.UserRateLimiterKeyResolver;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.*;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateChannelsReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateCollectReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateEvaluationReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateReportShareReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateShareQueriesReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateSyncApiReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateWebhooksReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveyWordTemplateRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.*;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyHttpOptionConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.service.ocr.SurveyOcrService;
import cn.iocoder.yudao.module.survey.service.share.SurveyShareService;
import cn.iocoder.yudao.module.survey.service.survey.*;
import cn.iocoder.yudao.module.survey.util.SurveyContentUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - SURVEY 问卷")
@RestController
@RequestMapping("/survey/survey")
@Validated
public class SurveyController {

    @Resource
    private SurveyService surveyService;
    @Resource
    private SurveyVersionService versionService;
    @Resource
    private SurveyPermissionService permissionService;
    @Resource
    private SurveyOptionSourceService optionSourceService;
    @Resource
    private SurveyShareService shareService;
    @Resource
    private SurveyOcrService ocrService;

    // ========== 问卷 ==========

    @GetMapping("/page")
    @Operation(summary = "查询问卷分页")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<PageResult<SurveyRespVO>> getSurveyPage(@Valid SurveyPageReqVO pageReqVO) {
        PageResult<SurveyDO> pageResult = surveyService.getSurveyPage(pageReqVO, getLoginUserId());
        return success(new PageResult<>(surveyService.buildSurveyVOList(pageResult.getList(), getLoginUserId()),
                pageResult.getTotal()));
    }

    @GetMapping("/get-status-count")
    @Operation(summary = "查询各状态的问卷数量")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<SurveyStatusCountRespVO> getSurveyStatusCount(@Valid SurveyPageReqVO reqVO) {
        return success(surveyService.getSurveyStatusCount(reqVO, getLoginUserId()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询问卷")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<SurveyRespVO> getSurvey(@RequestParam("id") Long id) {
        SurveyDO survey = surveyService.getSurvey(id, getLoginUserId());
        return success(buildSurveyVO(survey));
    }

    @PostMapping("/create")
    @Operation(summary = "创建问卷")
    @PreAuthorize("@ss.hasPermission('survey:survey:create')")
    public CommonResult<Long> createSurvey(@Valid @RequestBody SurveyCreateReqVO createReqVO) {
        return success(surveyService.createSurvey(createReqVO, getLoginUserId()));
    }

    @PostMapping("/create-from-template")
    @Operation(summary = "使用模板创建问卷")
    @PreAuthorize("@ss.hasPermission('survey:survey:create')")
    public CommonResult<Long> createSurveyFromTemplate(@Valid @RequestBody SurveyCreateFromTemplateReqVO createReqVO) {
        return success(surveyService.createSurveyFromTemplate(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "更新问卷基础信息")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> updateSurvey(@Valid @RequestBody SurveyUpdateReqVO updateReqVO) {
        surveyService.updateSurvey(updateReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/update-group")
    @Operation(summary = "移动问卷到分组")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    @Idempotent(timeout = 3, keyResolver = UserIdempotentKeyResolver.class, message = "正在移动，请勿重复提交")
    public CommonResult<Boolean> updateSurveyGroup(@Valid @RequestBody SurveyUpdateGroupReqVO updateReqVO) {
        surveyService.updateSurveyListGroupId(updateReqVO.getIds(), updateReqVO.getGroupId(), getLoginUserId());
        return success(true);
    }

    @PostMapping("/copy")
    @Operation(summary = "复制问卷")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:create')")
    public CommonResult<Long> copySurvey(@RequestParam("id") Long id) {
        return success(surveyService.copySurvey(id, getLoginUserId()));
    }

    @PutMapping("/pause")
    @Operation(summary = "暂停收集")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:publish')")
    public CommonResult<Boolean> pauseSurvey(@RequestParam("id") Long id) {
        surveyService.pauseSurvey(id, getLoginUserId());
        return success(true);
    }

    @PutMapping("/resume")
    @Operation(summary = "继续收集")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:publish')")
    public CommonResult<Boolean> resumeSurvey(@RequestParam("id") Long id) {
        surveyService.resumeSurvey(id, getLoginUserId());
        return success(true);
    }

    @PostMapping("/transfer-owner")
    @Operation(summary = "转交问卷")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> transferSurveyOwner(@Valid @RequestBody SurveyTransferOwnerReqVO reqVO) {
        surveyService.transferSurveyOwner(reqVO, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除问卷，移入回收站")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:delete')")
    public CommonResult<Boolean> deleteSurvey(@RequestParam("id") Long id) {
        surveyService.deleteSurvey(id, getLoginUserId());
        return success(true);
    }

    @PutMapping("/restore")
    @Operation(summary = "从回收站恢复问卷")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:delete')")
    public CommonResult<Boolean> restoreSurvey(@RequestParam("id") Long id) {
        surveyService.restoreSurvey(id, getLoginUserId());
        return success(true);
    }

    @PutMapping("/restore-list")
    @Operation(summary = "从回收站批量恢复问卷")
    @Parameter(name = "ids", description = "编号列表", required = true, example = "1024,2048")
    @PreAuthorize("@ss.hasPermission('survey:survey:delete')")
    public CommonResult<Boolean> restoreSurveyList(@RequestParam("ids") List<Long> ids) {
        surveyService.restoreSurveyList(ids, getLoginUserId());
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
        surveyService.deleteSurveyPermanently(id, title, getLoginUserId());
        return success(true);
    }

    // ========== 草稿与发布 ==========

    @GetMapping("/get-draft")
    @Operation(summary = "查询问卷草稿")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<SurveyDraftRespVO> getDraft(@RequestParam("id") Long id) {
        SurveyDO survey = surveyService.getSurvey(id, getLoginUserId());
        return success(buildDraftVO(survey));
    }

    @PutMapping("/save-draft")
    @Operation(summary = "保存问卷草稿", description = "返回最新的草稿修订号")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Integer> saveDraft(@Valid @RequestBody SurveyDraftSaveReqVO saveReqVO) {
        return success(surveyService.saveDraft(saveReqVO, getLoginUserId()));
    }

    @GetMapping("/dict-options")
    @Operation(summary = "查询系统字典的可用选项", description = "用于设计问卷时预览，只返回启用的字典数据")
    @Parameter(name = "dictType", description = "字典类型", required = true, example = "system_user_sex")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<List<SurveyOption>> getDictOptionList(@RequestParam("dictType") String dictType) {
        return success(optionSourceService.getDictOptionList(dictType));
    }

    @PostMapping("/fetch-http-options")
    @Operation(summary = "拉取外部接口的选项", description = "用于设计问卷时测试，实时请求，不读取缓存")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    @ApiAccessLog(sanitizeKeys = {"url", "headers"})
    public CommonResult<List<SurveyOption>> fetchHttpOptionList(@Valid @RequestBody SurveyHttpOptionFetchReqVO fetchReqVO) {
        return success(optionSourceService.fetchHttpOptionList(
                BeanUtils.toBean(fetchReqVO, SurveyHttpOptionConfig.class)));
    }

    @GetMapping("/ocr-status")
    @Operation(summary = "查询 OCR 服务商的配置状态", description = "用于设计问卷时提示，以及后台填写答卷时判断是否展示识图按钮")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<SurveyOcrStatusRespVO> getOcrStatus() {
        return success(ocrService.getConfigStatus());
    }

    @PostMapping("/create-preview-code")
    @Operation(summary = "生成草稿预览码", description = "30 分钟内有效，用于拼接免登录的草稿预览链接")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<String> createPreviewCode(@RequestParam("id") Long id) {
        return success(shareService.createPreviewCode(id, getLoginUserId()));
    }

    @PostMapping("/publish-check")
    @Operation(summary = "发布前检查", description = "返回阻断发布的错误，为空表示可以发布")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('survey:survey:update', 'survey:survey:publish')")
    public CommonResult<List<SurveyPublishCheckRespVO>> checkPublish(@RequestParam("id") Long id) {
        return success(surveyService.checkPublish(id, getLoginUserId()));
    }

    @PostMapping("/publish")
    @Operation(summary = "发布问卷", description = "返回新的线上版本号")
    @Parameters({
            @Parameter(name = "id", description = "编号", required = true, example = "1024"),
            @Parameter(name = "draftRevision", description = "待发布的草稿修订号，为空表示不校验", example = "3")
    })
    @PreAuthorize("@ss.hasPermission('survey:survey:publish')")
    public CommonResult<Integer> publish(@RequestParam("id") Long id,
                                         @RequestParam(value = "draftRevision", required = false) Integer draftRevision) {
        return success(surveyService.publish(id, draftRevision, getLoginUserId()));
    }

    // ========== 投放设置 ==========

    @GetMapping("/get-setting")
    @Operation(summary = "查询投放设置")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<SurveySettingRespVO> getSurveySetting(@RequestParam("id") Long id) {
        return success(surveyService.getSurveySetting(id, getLoginUserId()));
    }

    @PutMapping("/update-collect")
    @Operation(summary = "更新收集设置")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> updateCollect(@Valid @RequestBody SurveySettingUpdateCollectReqVO updateReqVO) {
        surveyService.updateCollect(updateReqVO, getLoginUserId());
        return success(true);
    }

    @PostMapping("/upload-word-template")
    @Operation(summary = "上传 Word 套打模板", description = "只支持 .docx 格式，最大 5 MB；已有模板时替换")
    @Parameters({
            @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024"),
            @Parameter(name = "file", description = "模板文件", required = true)
    })
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<SurveyWordTemplateRespVO> uploadWordTemplate(@RequestParam("surveyId") Long surveyId,
                                                                     @RequestParam("file") MultipartFile file) {
        return success(surveyService.uploadWordTemplate(surveyId, file, getLoginUserId()));
    }

    @GetMapping("/word-print-sample")
    @Operation(summary = "下载 Word 套打的示例模板", description = "按线上版本的题目生成，尚未发布时使用草稿")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public void getWordPrintSample(@RequestParam("surveyId") Long surveyId, HttpServletResponse response) throws IOException {
        ServletUtils.writeAttachment(response, "Word套打示例模板.docx", ContentTypeEnum.DOCX.getType(),
                surveyService.getWordPrintSample(surveyId, getLoginUserId()));
    }

    @PutMapping("/update-evaluation")
    @Operation(summary = "更新测评设置", description = "写入草稿，发布后生效")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> updateEvaluation(@Valid @RequestBody SurveySettingUpdateEvaluationReqVO updateReqVO) {
        surveyService.updateEvaluation(updateReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/update-channels")
    @Operation(summary = "更新投放渠道")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> updateChannels(@Valid @RequestBody SurveySettingUpdateChannelsReqVO updateReqVO) {
        surveyService.updateChannels(updateReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/update-webhooks")
    @Operation(summary = "更新 Webhook 列表")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    @ApiAccessLog(sanitizeKeys = {"url", "secret"}) // 群机器人的地址自带访问令牌
    public CommonResult<Boolean> updateWebhooks(@Valid @RequestBody SurveySettingUpdateWebhooksReqVO updateReqVO) {
        surveyService.updateWebhooks(updateReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/update-share-queries")
    @Operation(summary = "更新公开查询列表")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> updateShareQueries(
            @Valid @RequestBody SurveySettingUpdateShareQueriesReqVO updateReqVO) {
        surveyService.updateShareQueries(updateReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/update-sync-api")
    @Operation(summary = "更新开放数据同步 API")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> updateSyncApi(@Valid @RequestBody SurveySettingUpdateSyncApiReqVO updateReqVO) {
        surveyService.updateSyncApi(updateReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/update-report-share")
    @Operation(summary = "更新公开统计报表")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    @ApiAccessLog(sanitizeKeys = {"password"})
    public CommonResult<Boolean> updateReportShare(
            @Valid @RequestBody SurveySettingUpdateReportShareReqVO updateReqVO) {
        surveyService.updateReportShare(updateReqVO, getLoginUserId());
        return success(true);
    }

    // ========== 导入导出与 AI ==========

    @GetMapping("/export-json")
    @Operation(summary = "导出问卷 JSON")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportSurveyJson(@RequestParam("id") Long id, HttpServletResponse response) throws IOException {
        SurveyExportRespVO exportVO = surveyService.exportSurvey(id, getLoginUserId());
        ServletUtils.writeAttachment(response, exportVO.getTitle() + ".json", JsonUtils.toJsonByte(exportVO));
    }

    @PostMapping("/import-json")
    @Operation(summary = "导入问卷 JSON")
    @Parameters({
            @Parameter(name = "file", description = "JSON 文件", required = true),
            @Parameter(name = "groupId", description = "分组编号，为空表示未分组", example = "1024")
    })
    @PreAuthorize("@ss.hasPermission('survey:survey:create')")
    public CommonResult<Long> importSurveyJson(@RequestParam("file") MultipartFile file,
                                               @RequestParam(value = "groupId", required = false) Long groupId) throws IOException {
        String json = IoUtil.readUtf8(file.getInputStream());
        return success(surveyService.importSurvey(json, groupId, getLoginUserId()));
    }

    @GetMapping("/get-import-template")
    @Operation(summary = "下载题目导入模板")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public void importTemplate(HttpServletResponse response) throws IOException {
        ExcelUtils.write(response, "题目导入模板.xlsx", "题目", SurveyQuestionImportExcelVO.class,
                surveyService.getQuestionImportTemplateList());
    }

    @PostMapping("/import-excel-questions")
    @Operation(summary = "解析 Excel 题目", description = "只返回解析结果，不保存")
    @Parameters({
            @Parameter(name = "id", description = "编号", required = true, example = "1024"),
            @Parameter(name = "file", description = "Excel 文件", required = true)
    })
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<SurveyQuestionImportRespVO> importExcelQuestions(@RequestParam("id") Long id,
                                                                         @RequestParam("file") MultipartFile file) throws IOException {
        // 1. 先校验编辑权限，避免无权限的用户触发文件解析
        permissionService.validateSurveyWritable(id, getLoginUserId());

        // 2. 读取并解析
        List<SurveyQuestionImportExcelVO> list = ExcelUtils.read(file, SurveyQuestionImportExcelVO.class);
        return success(surveyService.parseQuestionExcel(id, list, getLoginUserId()));
    }

    @PostMapping("/ai-generate")
    @Operation(summary = "AI 生成题目", description = "只返回生成结果，不保存")
    @PreAuthorize("@ss.hasAnyPermissions('survey:survey:create', 'survey:survey:update')")
    @RateLimiter(time = 60, count = 10, keyResolver = UserRateLimiterKeyResolver.class)
    public CommonResult<SurveyAiGenerateRespVO> generateByAi(@Valid @RequestBody SurveyAiGenerateReqVO reqVO) {
        return success(surveyService.generateByAi(reqVO, getLoginUserId()));
    }

    @PostMapping(value = "/ai-generate-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "AI 流式生成题目", description = "只返回生成结果，不保存；传入现有题目时，在其基础上调整")
    @PreAuthorize("@ss.hasAnyPermissions('survey:survey:create', 'survey:survey:update')")
    @RateLimiter(time = 60, count = 10, keyResolver = UserRateLimiterKeyResolver.class)
    public Flux<CommonResult<SurveyAiGenerateStreamRespVO>> generateByAiStream(@Valid @RequestBody SurveyAiGenerateReqVO reqVO) {
        return surveyService.generateByAiStream(reqVO, getLoginUserId());
    }

    @PostMapping("/ai-generate-formula")
    @Operation(summary = "AI 生成公式", description = "只返回生成结果，不保存")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    @RateLimiter(time = 60, count = 10, keyResolver = UserRateLimiterKeyResolver.class)
    public CommonResult<SurveyAiFormulaRespVO> generateFormulaByAi(@Valid @RequestBody SurveyAiFormulaReqVO reqVO) {
        return success(surveyService.generateFormulaByAi(reqVO, getLoginUserId()));
    }

    // ========== VO 拼装 ==========

    private SurveyRespVO buildSurveyVO(SurveyDO survey) {
        if (survey == null) {
            return null;
        }
        return surveyService.buildSurveyVOList(Collections.singletonList(survey), getLoginUserId()).get(0);
    }

    private SurveyDraftRespVO buildDraftVO(SurveyDO survey) {
        SurveyVersionDO version = versionService.getVersion(survey.getId(), survey.getVersion());
        // 草稿不保存系统字典的选项，这里填充当前启用的选项，供设计器预览与配置逻辑
        return BeanUtils.toBean(survey, SurveyDraftRespVO.class)
                .setContent(optionSourceService.resolveSchemaOptions(survey.getContent()))
                .setHasUnpublishedChange(SurveyContentUtils.hasUnpublishedChange(survey, version))
                .setPermissionLevel(permissionService.getPermissionLevel(survey, getLoginUserId()));
    }

}
