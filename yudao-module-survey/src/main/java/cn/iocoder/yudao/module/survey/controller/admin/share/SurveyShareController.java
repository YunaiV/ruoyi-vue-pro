package cn.iocoder.yudao.module.survey.controller.admin.share;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveyFormQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareGateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareSubmitReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareUploadReqVO;
import cn.iocoder.yudao.module.survey.service.share.SurveyShareService;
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

// TODO @AI：融合掉，会不会更合理噢？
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

    @GetMapping("/get")
    @Operation(summary = "查询公开问卷")
    @Parameter(name = "code", description = "问卷短码", required = true, example = "aB3dE6gH")
    public CommonResult<SurveyShareRespVO> getSurvey(@RequestParam("code") String code) {
        return success(shareService.getSurvey(code));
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

    // TODO @AI：为什么单独上传接口噢？使用项目自带的可以哇？
    @PostMapping("/upload")
    @Operation(summary = "上传填报文件")
    public CommonResult<SurveyUploadRespVO> uploadFile(@Valid SurveyShareUploadReqVO reqVO) {
        return success(shareService.uploadFile(reqVO, getClientIP()));
    }

    @PostMapping("/submit")
    @Operation(summary = "提交答卷")
    public CommonResult<SurveySubmitRespVO> submit(@Valid @RequestBody SurveyShareSubmitReqVO reqVO) {
        return success(shareService.submit(reqVO, getClientIP(), getUserAgent()));
    }

}
