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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.servlet.ServletUtils.getClientIP;
import static cn.iocoder.yudao.framework.common.util.servlet.ServletUtils.getUserAgent;

// TODO @AI：public、和 public query 为什么不融合下呀？
@Tag(name = "管理后台 - 问卷公开填报")
@RestController
@RequestMapping("/survey/public")
@Validated
public class SurveyPublicController {

    @Resource
    private SurveyPublicService publicService;

    @GetMapping("/get")
    @Operation(summary = "查询公开问卷")
    @Parameter(name = "code", description = "问卷短码", required = true, example = "aB3dE6gH")
    @PermitAll // TODO @AI：直接写在 controller 就好了把。
    @TenantIgnore  // TODO @AI：直接写在 controller 就好了把。
    @ApiAccessLog(enable = false) // TODO @AI：都ubuntu开启了，怎么还要弄 sanitizeKeys？如果是，直接写到  controller 就好了把 。。。
    public CommonResult<SurveyPublicRespVO> getSurvey(@RequestParam("code") String code) {
        return success(publicService.getSurvey(code));
    }

    // TODO @AI：
    @PostMapping("/get-form")
    @Operation(summary = "查询填报表单")
    @PermitAll
    @TenantIgnore
    @ApiAccessLog(enable = false, sanitizeKeys = {"extKey", "k"}) // 关闭入库后，控制台仍会打印请求参数
    public CommonResult<SurveyFormRespVO> getForm(@Valid @RequestBody SurveyPublicGateReqVO reqVO) {
        return success(publicService.getForm(reqVO, getClientIP()));
    }

    @PostMapping("/get-quota")
    @Operation(summary = "查询名额余量")
    @PermitAll
    @TenantIgnore
    @ApiAccessLog(enable = false, sanitizeKeys = {"extKey", "k"}) // 关闭入库后，控制台仍会打印请求参数
    public CommonResult<SurveyFormQuotaRespVO> getQuota(@Valid @RequestBody SurveyPublicGateReqVO reqVO) {
        return success(publicService.getQuota(reqVO, getClientIP()));
    }

    @PostMapping("/upload")
    @Operation(summary = "上传填报文件")
    @PermitAll
    @TenantIgnore
    @ApiAccessLog(enable = false, sanitizeKeys = {"extKey", "k"}) // 关闭入库后，控制台仍会打印请求参数
    public CommonResult<SurveyUploadRespVO> uploadFile(@Valid SurveyPublicUploadReqVO reqVO) {
        return success(publicService.uploadFile(reqVO, getClientIP()));
    }

    @PostMapping("/submit")
    @Operation(summary = "提交答卷")
    @PermitAll
    @TenantIgnore
    @ApiAccessLog(enable = false, sanitizeKeys = {"clientAnswerId", "answers", "ext", "channelCode",
            "extKey", "k", "captchaVerification"}) // 关闭入库后，控制台仍会打印请求参数
    public CommonResult<SurveySubmitRespVO> submit(@Valid @RequestBody SurveyPublicSubmitReqVO reqVO) {
        return success(publicService.submit(reqVO, getClientIP(), getUserAgent()));
    }

}
