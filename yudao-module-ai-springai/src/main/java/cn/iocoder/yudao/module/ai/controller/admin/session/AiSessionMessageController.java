package cn.iocoder.yudao.module.ai.controller.admin.session;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessagePageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessageRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessageSendReqVO;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import javax.annotation.Resource;
import javax.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 会话消息")
@RestController
@RequestMapping("/ai/session/message")
@Validated
public class AiSessionMessageController {

    @Resource
    private AiSessionMessageService sessionMessageService;
    @Resource
    private AiSessionService sessionService;

    // ==================== 我的 ====================

    @GetMapping("/my-list")
    @Operation(summary = "查询【我的】会话消息列表")
    @Parameter(name = "sessionId", description = "会话编号", required = true, example = "1024")
    public CommonResult<List<AiSessionMessageRespVO>> getSessionMessageMyList(@RequestParam("sessionId") Long sessionId) {
        sessionService.validateSessionMy(getLoginUserId(), sessionId);
        return success(sessionMessageService.buildSessionMessageRespList(
                sessionMessageService.getSessionMessageListBySessionId(sessionId)));
    }

    @PostMapping(value = "/send-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "发送消息（流式）", description = "SSE 事件：stream（助手消息编号）、delta、part、refs、usage、ping、done、error；"
            + "事件 data 均为 JSON 字符串，事件 id 为结果流条目编号，可用于续传")
    public SseEmitter sendSessionMessageStream(@Valid @RequestBody AiSessionMessageSendReqVO sendReqVO) {
        return sessionMessageService.sendSessionMessageStream(getLoginUserId(), sendReqVO);
    }

    @PostMapping(value = "/resume-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "断线续传（流式）", description = "从结果流 lastEventId 之后继续转发，不重新生成；事件格式同发送消息")
    @Parameter(name = "messageId", description = "助手消息编号", required = true, example = "1024")
    @Parameter(name = "lastEventId", description = "已收到的最后一个事件编号，为空时从头重放", example = "1727541234567-0")
    public SseEmitter resumeSessionMessageStream(@RequestParam("messageId") Long messageId,
                                              @RequestParam(value = "lastEventId", required = false) String lastEventId) {
        return sessionMessageService.resumeSessionMessageStream(getLoginUserId(), messageId, lastEventId);
    }

    @PostMapping("/stop-my")
    @Operation(summary = "停止【我的】会话生成", description = "终止会话中生成中的助手消息，保留已生成的内容")
    @Parameter(name = "sessionId", description = "会话编号", required = true, example = "1024")
    public CommonResult<Boolean> stopSessionMessageMy(@RequestParam("sessionId") Long sessionId) {
        sessionMessageService.stopSessionMessageMy(getLoginUserId(), sessionId);
        return success(true);
    }

    // ==================== 管理 ====================

    @GetMapping("/page")
    @Operation(summary = "查询会话消息分页", description = "管理端展开会话正文，按消息编号倒序取最新页，页内按时间正序")
    @PreAuthorize("@ss.hasPermission('ai:session:query-message')")
    @ApiAccessLog(operateModule = "AI 会话", operateName = "查看会话消息正文", operateType = OperateTypeEnum.GET)
    public CommonResult<PageResult<AiSessionMessageRespVO>> getSessionMessagePage(@Valid AiSessionMessagePageReqVO pageReqVO) {
        PageResult<AiSessionMessageDO> pageResult = sessionMessageService.getSessionMessagePage(pageReqVO);
        return success(new PageResult<>(sessionMessageService.buildSessionMessageRespList(
                pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/list")
    @Operation(summary = "查询会话消息列表", description = "管理端展开任意用户的会话正文")
    @Parameter(name = "sessionId", description = "会话编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:session:query-message')")
    @ApiAccessLog(operateModule = "AI 会话", operateName = "查看会话消息正文", operateType = OperateTypeEnum.GET)
    public CommonResult<List<AiSessionMessageRespVO>> getSessionMessageList(@RequestParam("sessionId") Long sessionId) {
        return success(sessionMessageService.buildSessionMessageRespList(
                sessionMessageService.getSessionMessageListBySessionId(sessionId)));
    }

}
