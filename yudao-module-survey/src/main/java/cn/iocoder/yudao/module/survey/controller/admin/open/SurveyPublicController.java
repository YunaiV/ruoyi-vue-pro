package cn.iocoder.yudao.module.survey.controller.admin.open;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.*;
import cn.iocoder.yudao.module.survey.service.open.SurveyPublicService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.servlet.ServletUtils.getClientIP;
import static cn.iocoder.yudao.framework.common.util.servlet.ServletUtils.getUserAgent;

@Tag(name = "管理后台 - 问卷公开填报与查询")
@RestController
@RequestMapping("/survey/public")
@Validated
@PermitAll
@TenantIgnore
@ApiAccessLog(enable = false)
public class SurveyPublicController {

    @Resource
    private SurveyPublicService publicService;

    @GetMapping("/get")
    @Operation(summary = "查询公开问卷")
    @Parameter(name = "code", description = "问卷短码", required = true, example = "aB3dE6gH")
    public CommonResult<SurveyPublicRespVO> getSurvey(@RequestParam("code") String code) {
        return success(publicService.getSurvey(code));
    }

    @PostMapping("/get-form")
    @Operation(summary = "查询填报表单")
    public CommonResult<SurveyFormRespVO> getForm(@Valid @RequestBody SurveyPublicGateReqVO reqVO) {
        return success(publicService.getForm(reqVO, getClientIP()));
    }

    @PostMapping("/get-quota")
    @Operation(summary = "查询名额余量")
    public CommonResult<SurveyFormQuotaRespVO> getQuota(@Valid @RequestBody SurveyPublicGateReqVO reqVO) {
        return success(publicService.getQuota(reqVO, getClientIP()));
    }

    @PostMapping("/upload")
    @Operation(summary = "上传填报文件")
    public CommonResult<SurveyUploadRespVO> uploadFile(@Valid SurveyPublicUploadReqVO reqVO) {
        return success(publicService.uploadFile(reqVO, getClientIP()));
    }

    @PostMapping("/submit")
    @Operation(summary = "提交答卷")
    public CommonResult<SurveySubmitRespVO> submit(@Valid @RequestBody SurveyPublicSubmitReqVO reqVO) {
        return success(publicService.submit(reqVO, getClientIP(), getUserAgent()));
    }

    @GetMapping("/get-query")
    @Operation(summary = "查询公开查询页")
    @Parameter(name = "queryCode", description = "查询码", required = true, example = "aB3dE6gH_a1b2c3d4e5")
    public CommonResult<SurveyPublicQueryRespVO> getPublicQuery(@RequestParam("queryCode") String queryCode) {
        return success(publicService.getPublicQuery(queryCode));
    }

    // TODO @AI：这个应该是 list？不用 get 前缀哇？
    @PostMapping("/get-query-answer-list")
    @Operation(summary = "按条件查询答卷列表")
    public CommonResult<List<SurveyPublicQueryAnswerRespVO>> getPublicQueryAnswerList(
            @Valid @RequestBody SurveyPublicQueryReqVO reqVO) {
        return success(publicService.getPublicQueryAnswerList(reqVO, getClientIP()));
    }

    @PostMapping("/get-query-answer")
    @Operation(summary = "查询待修改的答卷详情")
    public CommonResult<SurveyPublicQueryAnswerDetailRespVO> getPublicQueryAnswer(
            @Valid @RequestBody SurveyPublicQueryAnswerReqVO reqVO) {
        return success(publicService.getPublicQueryAnswer(reqVO, getClientIP()));
    }

    @PutMapping("/update-query-answer")
    @Operation(summary = "修改查询到的答卷")
    public CommonResult<Boolean> updatePublicQueryAnswer(@Valid @RequestBody SurveyPublicQueryUpdateReqVO reqVO) {
        publicService.updatePublicQueryAnswer(reqVO, getClientIP());
        return success(true);
    }

}
