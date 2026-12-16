package cn.iocoder.yudao.module.ai1.service.automation.executor;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessageSendReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionCreateMyReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * AI 定时任务的 Agent 执行器：以任务所属用户的身份新建会话，发送触发输入，等待本轮回复结束
 *
 * 1. 会话与普通会话一致，用户可以在「我的会话」里查看、继续对话；标题固定为「定时任务 · 任务名」，首条消息不会再改写
 * 2. 发送走 {@link AiSessionMessageService#sendSessionMessage(Long, AiSessionMessageSendReqVO)}：与页面发送同一套校验、落库与投递，只是不打开 SSE
 * 3. 本轮回复超时时停止生成，记为失败
 *
 * 三个制品中唯一允许不同的定时任务类：只依赖本制品的会话实现，对外的 {@link #run} 与 {@link Result} 保持一致
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiAutomationAgentRunner {

    /**
     * 等待回复结束时，查询助手消息状态的间隔
     */
    static final long POLL_INTERVAL_MS = 1000L;

    @Resource
    private AiSessionService sessionService;
    @Resource
    private AiSessionMessageService sessionMessageService;

    /**
     * 新建会话，发送触发输入，等待本轮回复结束
     *
     * @param agentId       Agent 编号
     * @param userId        用户编号：以该用户的身份新建会话、发送
     * @param title         会话标题
     * @param content       发送的消息文本
     * @param timeoutMillis 等待回复结束的超时，单位：毫秒
     * @return 执行结果；不抛出业务异常
     */
    public Result run(Long agentId, Long userId, String title, String content, long timeoutMillis) {
        // 1. 新建会话：标题不是默认值，首条消息不会再改写
        Long sessionId;
        try {
            sessionId = sessionService.createSessionMy(userId, new AiSessionCreateMyReqVO().setAgentId(agentId));
            sessionService.updateSessionTitle(sessionId, title);
        } catch (ServiceException e) {
            return Result.fail(null, null, e.getMessage());
        }

        // 2. 发送触发输入：投递生成任务，不打开 SSE
        Long messageId;
        try {
            messageId = sessionMessageService.sendSessionMessage(userId,
                    new AiSessionMessageSendReqVO().setSessionId(sessionId).setContent(content));
        } catch (ServiceException e) {
            return Result.fail(sessionId, null, e.getMessage());
        }

        // 3. 等待本轮回复结束：超时、被中断时停止生成
        long deadline = System.currentTimeMillis() + timeoutMillis;
        AiSessionMessageDO message = sessionMessageService.getSessionMessage(messageId);
        while (message != null && AiSessionMessageStatusEnum.isGenerating(message.getStatus())) {
            if (System.currentTimeMillis() >= deadline) {
                stopQuietly(userId, messageId);
                return Result.fail(sessionId, AiSessionUtils.getText(message.getParts()), StrUtil.format(
                        "Agent 回复超过 {} 分钟没有结束，已停止", Duration.ofMillis(timeoutMillis).toMinutes()));
            }
            try {
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                stopQuietly(userId, messageId);
                return Result.fail(sessionId, AiSessionUtils.getText(message.getParts()), "执行被中断，Agent 回复已停止");
            }
            message = sessionMessageService.getSessionMessage(messageId);
        }

        // 4. 按回复结果返回
        return buildResult(sessionId, message);
    }

    /**
     * 按助手消息的最终状态构建执行结果
     *
     * @param sessionId 会话编号
     * @param message   助手消息；为空表示已被删除
     * @return 执行结果
     */
    static Result buildResult(Long sessionId, AiSessionMessageDO message) {
        if (message == null) {
            return Result.fail(sessionId, null, "Agent 回复不存在，可能会话已被删除");
        }
        String text = AiSessionUtils.getText(message.getParts());
        if (AiSessionMessageStatusEnum.isSuccess(message.getStatus())) {
            return new Result(sessionId, true, text, null);
        }
        if (AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())) {
            return Result.fail(sessionId, text, "Agent 回复已停止");
        }
        return Result.fail(sessionId, text, "Agent 回复失败，请到会话中查看");
    }

    /**
     * 停止助手消息的生成；失败只记日志，不影响本次执行结果
     *
     * @param userId    用户编号
     * @param messageId 助手消息编号
     */
    private void stopQuietly(Long userId, Long messageId) {
        try {
            sessionMessageService.stopSessionMessageMy(userId, messageId);
        } catch (Exception e) {
            log.warn("[stopQuietly][停止助手消息({}) 失败：{}]", messageId, e.getMessage());
        }
    }

    /**
     * Agent 执行结果
     */
    @Data
    @AllArgsConstructor
    public static class Result {

        /**
         * 会话编号；会话没有创建成功时为空
         */
        private Long sessionId;
        /**
         * 是否成功
         */
        private boolean success;
        /**
         * 最终回复文本：助手消息的正文分块
         */
        private String text;
        /**
         * 失败原因，成功时为空
         */
        private String errorMessage;

        public static Result fail(Long sessionId, String text, String errorMessage) {
            return new Result(sessionId, false, text, errorMessage);
        }

    }

}
