package cn.iocoder.yudao.module.survey.controller.admin.webhook;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookLogPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookLogRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookTestReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookTestRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.webhook.SurveyWebhookLogDO;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - SURVEY 问卷 Webhook 投递日志")
@RestController
@RequestMapping("/survey/webhook-log")
@Validated
public class SurveyWebhookLogController {

    @Resource
    private SurveyWebhookLogService webhookLogService;

    @GetMapping("/page")
    @Operation(summary = "查询 Webhook 投递日志分页")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<PageResult<SurveyWebhookLogRespVO>> getWebhookLogPage(@Valid SurveyWebhookLogPageReqVO pageReqVO) {
        PageResult<SurveyWebhookLogDO> pageResult = webhookLogService.getWebhookLogPage(pageReqVO, getLoginUserId());
        return success(BeanUtils.toBean(pageResult, SurveyWebhookLogRespVO.class));
    }

    @GetMapping("/get")
    @Operation(summary = "查询 Webhook 投递日志")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<SurveyWebhookLogRespVO> getWebhookLog(@RequestParam("id") Long id) {
        SurveyWebhookLogDO webhookLog = webhookLogService.getWebhookLog(id, getLoginUserId());
        return success(BeanUtils.toBean(webhookLog, SurveyWebhookLogRespVO.class));
    }

    @PutMapping("/resend")
    @Operation(summary = "重新推送 Webhook 投递日志")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> resendWebhookLog(@RequestParam("id") Long id) {
        webhookLogService.resendWebhookLog(id, getLoginUserId());
        return success(true);
    }

    @PostMapping("/test")
    @Operation(summary = "发送 Webhook 测试消息")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    @ApiAccessLog(sanitizeKeys = {"url", "secret"}) // 群机器人的地址自带访问令牌
    public CommonResult<SurveyWebhookTestRespVO> testWebhook(@Valid @RequestBody SurveyWebhookTestReqVO reqVO) {
        return success(webhookLogService.testWebhook(reqVO, getLoginUserId()));
    }

}
