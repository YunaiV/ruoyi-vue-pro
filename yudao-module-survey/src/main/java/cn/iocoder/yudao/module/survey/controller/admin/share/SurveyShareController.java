package cn.iocoder.yudao.module.survey.controller.admin.share;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareDraftSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareGateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryUpdateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareReportDataReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareReportDataRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareReportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareSubmitReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareSyncAnswerPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareSyncAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareSyncFieldsRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareUploadReqVO;
import cn.iocoder.yudao.module.survey.service.share.SurveyShareService;
import cn.iocoder.yudao.module.survey.util.SurveyDeviceUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.servlet.ServletUtils.getClientIP;
import static cn.iocoder.yudao.framework.common.util.servlet.ServletUtils.getUserAgent;

@Tag(name = "匿名访问 - SURVEY 问卷分享")
@RestController
@RequestMapping("/survey/share")
@Validated
@PermitAll
@TenantIgnore
@ApiAccessLog(enable = false)
public class SurveyShareController {

    @Resource
    private SurveyShareService shareService;

    // ========== 公开填报 ==========

    @GetMapping("/get")
    @Operation(summary = "查询公开问卷")
    @Parameters({
            @Parameter(name = "code", description = "问卷短码", required = true, example = "aB3dE6gH"),
            @Parameter(name = "deviceId", description = "设备标识", example = "3f2504e0-4f89-41d3-9a0c-0305e82c3301")
    })
    public CommonResult<SurveyShareRespVO> getSurvey(@RequestParam("code") String code,
                                                     @RequestParam(value = "deviceId", required = false) String deviceId,
                                                     HttpServletRequest request, HttpServletResponse response) {
        String effectiveDeviceId = SurveyDeviceUtils.getOrCreateDeviceId(request, response, deviceId);
        return success(shareService.getSurvey(code, getClientIP(), effectiveDeviceId));
    }

    @PostMapping("/get-form")
    @Operation(summary = "查询填报表单")
    public CommonResult<SurveyFormRespVO> getForm(@Valid @RequestBody SurveyShareGateReqVO reqVO) {
        return success(shareService.getForm(reqVO, getClientIP()));
    }

    @PostMapping("/get-quota")
    @Operation(summary = "查询名额余量")
    public CommonResult<SurveyFormQuotaRespVO> getQuota(@Valid @RequestBody SurveyShareGateReqVO reqVO) {
        return success(shareService.getQuota(reqVO, getClientIP()));
    }

    @PostMapping("/upload")
    @Operation(summary = "上传填报文件")
    public CommonResult<SurveyUploadRespVO> uploadFile(@Valid SurveyShareUploadReqVO reqVO) {
        return success(shareService.uploadFile(reqVO, getClientIP()));
    }

    @PostMapping("/submit")
    @Operation(summary = "提交答卷")
    public CommonResult<SurveySubmitRespVO> submit(@Valid @RequestBody SurveyShareSubmitReqVO reqVO,
                                                   HttpServletRequest request) {
        String effectiveDeviceId = SurveyDeviceUtils.getDeviceId(request, reqVO.getDeviceId());
        return success(shareService.submit(reqVO, getClientIP(), getUserAgent(), effectiveDeviceId));
    }

    @PostMapping("/save-draft")
    @Operation(summary = "云端暂存答卷草稿", description = "仅外部白名单支持")
    public CommonResult<Boolean> saveDraft(@Valid @RequestBody SurveyShareDraftSaveReqVO reqVO) {
        shareService.saveDraft(reqVO, getClientIP());
        return success(true);
    }

    @PostMapping("/delete-draft")
    @Operation(summary = "删除云端暂存的答卷草稿")
    public CommonResult<Boolean> deleteDraft(@Valid @RequestBody SurveyShareGateReqVO reqVO) {
        shareService.deleteDraft(reqVO, getClientIP());
        return success(true);
    }

    // ========== 草稿预览 ==========

    @GetMapping("/preview")
    @Operation(summary = "查询草稿预览表单")
    @Parameter(name = "token", description = "预览令牌", required = true, example = "0d5f1c7e9a3b4c6d8e2f1a0b9c8d7e6f")
    public CommonResult<SurveyFormRespVO> getPreviewForm(@RequestParam("token") String token) {
        return success(shareService.getPreviewForm(token));
    }

    // ========== 公开查询 ==========

    @GetMapping("/query/get")
    @Operation(summary = "查询公开查询页")
    @Parameter(name = "queryCode", description = "查询码", required = true, example = "aB3dE6gH_a1b2c3d4e5")
    public CommonResult<SurveyShareQueryRespVO> getQuery(@RequestParam("queryCode") String queryCode) {
        return success(shareService.getQuery(queryCode));
    }

    @PostMapping("/query/answer-list")
    @Operation(summary = "按条件查询答卷列表")
    public CommonResult<List<SurveyShareQueryAnswerRespVO>> getQueryAnswerList(
            @Valid @RequestBody SurveyShareQueryReqVO reqVO) {
        return success(shareService.getQueryAnswerList(reqVO, getClientIP()));
    }

    @PostMapping("/query/get-answer")
    @Operation(summary = "查询待修改的答卷详情")
    public CommonResult<SurveyShareQueryAnswerDetailRespVO> getQueryAnswer(
            @Valid @RequestBody SurveyShareQueryAnswerReqVO reqVO) {
        return success(shareService.getQueryAnswer(reqVO, getClientIP()));
    }

    @PutMapping("/query/update-answer")
    @Operation(summary = "修改查询到的答卷")
    public CommonResult<Boolean> updateQueryAnswer(@Valid @RequestBody SurveyShareQueryUpdateReqVO reqVO) {
        shareService.updateQueryAnswer(reqVO, getClientIP());
        return success(true);
    }

    // ========== 公开统计报表 ==========

    @GetMapping("/report/get")
    @Operation(summary = "查询公开统计报表")
    @Parameter(name = "code", description = "问卷短码", required = true, example = "aB3dE6gH")
    public CommonResult<SurveyShareReportRespVO> getReport(@RequestParam("code") String code) {
        return success(shareService.getReport(code));
    }

    @PostMapping("/report/data")
    @Operation(summary = "查询公开统计报表的聚合数据")
    public CommonResult<SurveyShareReportDataRespVO> getReportData(
            @Valid @RequestBody SurveyShareReportDataReqVO reqVO) {
        return success(shareService.getReportData(reqVO, getClientIP()));
    }

    // ========== 开放数据同步 ==========

    @GetMapping("/sync/fields")
    @Operation(summary = "拉取题目字段", description = "供外部系统调用")
    @Parameters({
            @Parameter(name = "code", description = "问卷短码", required = true, example = "aB3dE6gH"),
            @Parameter(name = "apiKey", description = "密钥", required = true, example = "9f8e7d6c5b4a39281706f5e4d3c28a6f")
    })
    public CommonResult<SurveyShareSyncFieldsRespVO> getSyncFields(@RequestParam("code") String code,
                                                                   @RequestParam("apiKey") String apiKey) {
        return success(shareService.getSyncFields(code, apiKey, getClientIP()));
    }

    @GetMapping("/sync/answers")
    @Operation(summary = "拉取有效答卷分页", description = "供外部系统调用")
    @Parameter(name = "apiKey", description = "密钥", required = true, example = "9f8e7d6c5b4a39281706f5e4d3c28a6f")
    public CommonResult<PageResult<SurveyShareSyncAnswerRespVO>> getSyncAnswerPage(
            @Valid SurveyShareSyncAnswerPageReqVO reqVO, @RequestParam("apiKey") String apiKey) {
        return success(shareService.getSyncAnswerPage(reqVO, apiKey, getClientIP()));
    }

}
