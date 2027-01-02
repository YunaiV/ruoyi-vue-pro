package cn.iocoder.yudao.module.survey.controller.admin.share;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyOcrRecognizeRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareDraftSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareGateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareOcrRecognizeReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareOptionSearchReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryUpdateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryVerifyReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareReportDataRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareReportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareReportVerifyReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareSmsCodeSendReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareSubmitReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareUploadReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareVerifyRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareWechatJsapiRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareWechatVerifyReqVO;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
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

    /**
     * 访问凭证的请求头；由各场景的 verify 接口签发，只能用于签发时的场景
     */
    private static final String SHARE_TOKEN_HEADER = "Share-Token";

    @Resource
    private SurveyShareService shareService;

    // ========== 公开填报 ==========

    @GetMapping("/get")
    @Operation(summary = "查询公开问卷")
    @Parameters({
            @Parameter(name = "code", description = "问卷短码", required = true, example = "aB3dE6gH"),
            @Parameter(name = "deviceId", description = "设备标识", example = "3f2504e0-4f89-41d3-9a0c-0305e82c3301"),
            @Parameter(name = "channelCode", description = "渠道码", example = "wechat")
    })
    public CommonResult<SurveyShareRespVO> getSurvey(@RequestParam("code") String code,
                                                     @RequestParam(value = "deviceId", required = false) String deviceId,
                                                     @RequestParam(value = "channelCode", required = false) String channelCode,
                                                     HttpServletRequest request, HttpServletResponse response) {
        String effectiveDeviceId = SurveyDeviceUtils.getOrCreateDeviceId(request, response, deviceId);
        return success(shareService.getSurvey(code, channelCode, getClientIP(), effectiveDeviceId));
    }

    @PostMapping("/verify")
    @Operation(summary = "验证公开问卷门禁", description = "返回访问凭证；没有门禁的问卷同样需要先换取凭证。开启微信授权时，需要携带微信授权签发的凭证")
    public CommonResult<SurveyShareVerifyRespVO> verifySurvey(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String wechatToken,
            @Valid @RequestBody SurveyShareGateReqVO reqVO) {
        return success(shareService.verifySurvey(reqVO, wechatToken, getClientIP(), getUserAgent()));
    }

    @GetMapping("/wechat-auth-url")
    @Operation(summary = "查询微信授权的跳转地址")
    @Parameters({
            @Parameter(name = "code", description = "问卷短码", required = true, example = "aB3dE6gH"),
            @Parameter(name = "redirectUri", description = "授权后的回调地址", required = true,
                    example = "https://www.iocoder.cn/survey/share/aB3dE6gH")
    })
    public CommonResult<String> getWechatAuthUrl(@RequestParam("code") String code,
                                                 @RequestParam("redirectUri") String redirectUri) {
        return success(shareService.getWechatAuthUrl(code, redirectUri));
    }

    @PostMapping("/wechat-verify")
    @Operation(summary = "验证微信授权", description = "返回微信授权的访问凭证，只能用于验证公开问卷门禁")
    public CommonResult<SurveyShareVerifyRespVO> verifyWechat(@Valid @RequestBody SurveyShareWechatVerifyReqVO reqVO) {
        return success(shareService.verifyWechat(reqVO, getUserAgent()));
    }

    @GetMapping("/wechat-jsapi-signature")
    @Operation(summary = "查询微信 JS-SDK 签名")
    @Parameters({
            @Parameter(name = "code", description = "问卷短码", required = true, example = "aB3dE6gH"),
            @Parameter(name = "url", description = "当前页面地址，不含 # 及其后面部分", required = true,
                    example = "https://www.iocoder.cn/survey/share/aB3dE6gH")
    })
    public CommonResult<SurveyShareWechatJsapiRespVO> getWechatJsapiSignature(@RequestParam("code") String code,
                                                                              @RequestParam("url") String url) {
        return success(shareService.getWechatJsapiSignature(code, url));
    }

    @GetMapping("/get-form")
    @Operation(summary = "查询填报表单")
    @Parameter(name = "deviceId", description = "设备标识", example = "3f2504e0-4f89-41d3-9a0c-0305e82c3301")
    public CommonResult<SurveyFormRespVO> getForm(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String shareToken,
            @RequestParam(value = "deviceId", required = false) String deviceId, HttpServletRequest request) {
        String effectiveDeviceId = SurveyDeviceUtils.getDeviceId(request, deviceId);
        return success(shareService.getForm(shareToken, getUserAgent(), effectiveDeviceId));
    }

    @GetMapping("/get-quota")
    @Operation(summary = "查询名额余量")
    public CommonResult<SurveyFormQuotaRespVO> getQuota(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String shareToken) {
        return success(shareService.getQuota(shareToken));
    }

    @GetMapping("/option-search")
    @Operation(summary = "搜索选择题的选项")
    public CommonResult<List<SurveyOption>> searchOptionList(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String shareToken,
            @Valid SurveyShareOptionSearchReqVO reqVO) {
        return success(shareService.searchOptionList(shareToken, reqVO));
    }

    @PostMapping("/upload")
    @Operation(summary = "上传填报文件")
    public CommonResult<SurveyUploadRespVO> uploadFile(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String shareToken,
            @Valid SurveyShareUploadReqVO reqVO) {
        return success(shareService.uploadFile(shareToken, reqVO, getClientIP()));
    }

    @PostMapping("/ocr-recognize")
    @Operation(summary = "识别图片并返回可回填的字段", description = "只支持已开启 OCR 识图填表的题目，识别场景以题目配置为准")
    public CommonResult<SurveyOcrRecognizeRespVO> recognizeOcr(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String shareToken,
            @Valid SurveyShareOcrRecognizeReqVO reqVO) {
        return success(shareService.recognizeOcr(shareToken, reqVO, getClientIP(), getUserAgent()));
    }

    @PostMapping("/send-sms-code")
    @Operation(summary = "发送手机号题的短信验证码")
    public CommonResult<Boolean> sendSmsCode(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String shareToken,
            @Valid @RequestBody SurveyShareSmsCodeSendReqVO reqVO) {
        shareService.sendSmsCode(shareToken, reqVO, getClientIP());
        return success(true);
    }

    @PostMapping("/submit")
    @Operation(summary = "提交答卷")
    public CommonResult<SurveySubmitRespVO> submit(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String shareToken,
            @Valid @RequestBody SurveyShareSubmitReqVO reqVO, HttpServletRequest request) {
        String effectiveDeviceId = SurveyDeviceUtils.getDeviceId(request, reqVO.getDeviceId());
        return success(shareService.submit(shareToken, reqVO, getClientIP(), getUserAgent(), effectiveDeviceId));
    }

    @PostMapping("/save-draft")
    @Operation(summary = "云端暂存答卷草稿", description = "外部白名单或微信授权后支持")
    public CommonResult<Boolean> saveDraft(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String shareToken,
            @Valid @RequestBody SurveyShareDraftSaveReqVO reqVO) {
        shareService.saveDraft(shareToken, reqVO);
        return success(true);
    }

    @DeleteMapping("/delete-draft")
    @Operation(summary = "删除云端暂存的答卷草稿")
    public CommonResult<Boolean> deleteDraft(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String shareToken) {
        shareService.deleteDraft(shareToken);
        return success(true);
    }

    // ========== 草稿预览 ==========

    @GetMapping("/preview")
    @Operation(summary = "查询草稿预览表单")
    @Parameter(name = "code", description = "预览码", required = true, example = "0d5f1c7e9a3b4c6d8e2f1a0b9c8d7e6f")
    public CommonResult<SurveyFormRespVO> getPreviewForm(@RequestParam("code") String code) {
        return success(shareService.getPreviewForm(code));
    }

    // ========== 公开查询 ==========

    @GetMapping("/query/get")
    @Operation(summary = "查询公开查询页")
    @Parameter(name = "queryCode", description = "查询码", required = true, example = "aB3dE6gH_a1b2c3d4e5")
    public CommonResult<SurveyShareQueryRespVO> getQuery(@RequestParam("queryCode") String queryCode) {
        return success(shareService.getQuery(queryCode));
    }

    @PostMapping("/query/verify")
    @Operation(summary = "验证公开查询页", description = "返回访问凭证；密码不正确时同样返回，后续查询与没有匹配的答卷结果相同，避免试探密码")
    public CommonResult<SurveyShareVerifyRespVO> verifyQuery(@Valid @RequestBody SurveyShareQueryVerifyReqVO reqVO) {
        return success(shareService.verifyQuery(reqVO, getClientIP()));
    }

    @PostMapping("/query/answer-list")
    @Operation(summary = "按条件查询答卷列表")
    public CommonResult<List<SurveyShareQueryAnswerRespVO>> getQueryAnswerList(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String shareToken,
            @Valid @RequestBody SurveyShareQueryReqVO reqVO) {
        return success(shareService.getQueryAnswerList(shareToken, reqVO, getClientIP()));
    }

    @PostMapping("/query/get-answer")
    @Operation(summary = "查询待修改的答卷详情")
    public CommonResult<SurveyShareQueryAnswerDetailRespVO> getQueryAnswer(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String shareToken,
            @Valid @RequestBody SurveyShareQueryAnswerReqVO reqVO) {
        return success(shareService.getQueryAnswer(shareToken, reqVO, getClientIP()));
    }

    @PutMapping("/query/update-answer")
    @Operation(summary = "修改查询到的答卷")
    public CommonResult<Boolean> updateQueryAnswer(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String shareToken,
            @Valid @RequestBody SurveyShareQueryUpdateReqVO reqVO) {
        shareService.updateQueryAnswer(shareToken, reqVO, getClientIP());
        return success(true);
    }

    // ========== 公开统计报表 ==========

    @GetMapping("/report/get")
    @Operation(summary = "查询公开统计报表")
    @Parameter(name = "code", description = "问卷短码", required = true, example = "aB3dE6gH")
    public CommonResult<SurveyShareReportRespVO> getReport(@RequestParam("code") String code) {
        return success(shareService.getReport(code));
    }

    @PostMapping("/report/verify")
    @Operation(summary = "验证公开统计报表", description = "返回访问凭证；没有设置密码的报表同样需要先换取凭证")
    public CommonResult<SurveyShareVerifyRespVO> verifyReport(@Valid @RequestBody SurveyShareReportVerifyReqVO reqVO) {
        return success(shareService.verifyReport(reqVO, getClientIP()));
    }

    @GetMapping("/report/data")
    @Operation(summary = "查询公开统计报表的聚合数据")
    public CommonResult<SurveyShareReportDataRespVO> getReportData(
            @RequestHeader(value = SHARE_TOKEN_HEADER, required = false) String shareToken) {
        return success(shareService.getReportData(shareToken));
    }

}
