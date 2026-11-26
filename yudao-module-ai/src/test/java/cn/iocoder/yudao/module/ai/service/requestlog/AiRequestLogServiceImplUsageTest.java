package cn.iocoder.yudao.module.ai.service.requestlog;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.AiRequestLogPageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.requestlog.AiRequestLogDO;
import cn.iocoder.yudao.module.ai.dal.mysql.requestlog.AiRequestLogMapper;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiRequestLogServiceImpl} 请求日志的单元测试类
 *
 * @author 芋道源码
 */
@Import(AiRequestLogServiceImpl.class)
public class AiRequestLogServiceImplUsageTest extends BaseDbUnitTest {

    @Resource
    private AiRequestLogServiceImpl requestLogService;

    @Resource
    private AiRequestLogMapper requestLogMapper;

    @Test
    public void testCreateRequestLog_agentAndSession() {
        // 准备参数：与 Session 运行时一致，构建后补充 Agent、会话维度
        AiModelDO model = new AiModelDO().setId(7L).setPlatform("OpenAI").setModel("gpt-4o");
        AiRequestLogCreateReqDTO createReqDTO = requestLogService.buildCreateReqDTO("req-agent-session", 100L,
                AiRequestLogBizTypeEnum.CHAT, 2001L, model).setAgentId(11L).setSessionId(22L);
        createReqDTO.setInputTokens(3L).setOutputTokens(4L).setStatus(AiRequestLogStatusEnum.SUCCESS.getStatus());

        // 调用
        requestLogService.createRequestLog(createReqDTO);
        // 断言：两列落库，biz_id 指向助手消息
        AiRequestLogDO requestLog = requestLogMapper.selectOne(AiRequestLogDO::getRequestId, "req-agent-session");
        assertNotNull(requestLog);
        assertEquals(11L, requestLog.getAgentId());
        assertEquals(22L, requestLog.getSessionId());
        assertEquals(2001L, requestLog.getBizId());
        assertEquals(7L, requestLog.getModelId());
        assertEquals(7L, requestLog.getTotalTokens());
        assertNotNull(requestLog.getDuration());

        // 调用：按会话筛选分页
        AiRequestLogPageReqVO pageReqVO = new AiRequestLogPageReqVO();
        pageReqVO.setSessionId(22L);
        assertEquals(1L, requestLogService.getRequestLogPage(pageReqVO).getTotal());
        pageReqVO.setSessionId(23L);
        assertEquals(0L, requestLogService.getRequestLogPage(pageReqVO).getTotal());
    }

    @Test
    public void testCreateRequestLog_sanitizeSecrets() {
        // 准备参数：错误信息与响应元数据里带有 apiKey、Bearer token、MCP headers / env
        AiModelDO model = new AiModelDO().setId(7L).setPlatform("OpenAI").setModel("gpt-4o");
        AiRequestLogCreateReqDTO createReqDTO = requestLogService.buildCreateReqDTO("req-sanitize", 100L,
                AiRequestLogBizTypeEnum.CHAT, 2002L, model);
        createReqDTO.setStatus(AiRequestLogStatusEnum.FAIL.getStatus())
                .setErrorMessage("401 Unauthorized, Authorization: Bearer sk-abcdef1234567890, apiKey=sk-zzzzzzzzzzzz");
        createReqDTO.getResponseMetadata().put("headers", Map.of("X-Token", "secret-1"));
        createReqDTO.getResponseMetadata().put("env", Map.of("DB_PASSWORD", "secret-2"));
        createReqDTO.getResponseMetadata().put("apiKey", "sk-plain-key-12345");
        createReqDTO.getResponseMetadata().put("usage", Map.of("inputTokens", 3));

        // 调用
        requestLogService.createRequestLog(createReqDTO);
        // 断言：秘密值不落库，用量等非秘密字段保留
        AiRequestLogDO requestLog = requestLogMapper.selectOne(AiRequestLogDO::getRequestId, "req-sanitize");
        assertFalse(requestLog.getErrorMessage().contains("sk-"));
        assertFalse(requestLog.getErrorMessage().contains("abcdef"));
        String metadata = requestLog.getResponseMetadata().toString();
        assertFalse(metadata.contains("secret-1"));
        assertFalse(metadata.contains("secret-2"));
        assertFalse(metadata.contains("sk-plain"));
        assertEquals(Map.of("inputTokens", 3), requestLog.getResponseMetadata().get("usage"));
    }

    @Test
    public void testSetCreateReqDTO_multiRoundUsageAccumulated() {
        AiModelDO model = new AiModelDO().setId(7L).setPlatform("OpenAI").setModel("gpt-4o");
        AiRequestLogCreateReqDTO createReqDTO = requestLogService.buildCreateReqDTO("req-multi-round", 100L,
                AiRequestLogBizTypeEnum.CHAT, 2003L, model);

        // 第一轮（工具调用）：同一次调用的流式 chunk 覆盖同一项，不重复累加
        requestLogService.setCreateReqDTO(createReqDTO, usageResponse("round-1", 10, 2));
        requestLogService.setCreateReqDTO(createReqDTO, usageResponse("round-1", 10, 5));
        // 没有响应编号的后续 chunk 沿用上一个编号，仍属于第一轮
        requestLogService.setCreateReqDTO(createReqDTO, usageResponse(null, 10, 6));
        assertEquals(10L, createReqDTO.getInputTokens());
        assertEquals(6L, createReqDTO.getOutputTokens());
        // 第二轮（携带工具结果继续生成）：累加而不是覆盖
        requestLogService.setCreateReqDTO(createReqDTO, usageResponse("round-2", 30, 8));

        assertEquals(40L, createReqDTO.getInputTokens());
        assertEquals(14L, createReqDTO.getOutputTokens());
        assertEquals(54L, createReqDTO.getTotalTokens());
    }

    private static ChatResponse usageResponse(String id, int inputTokens, int outputTokens) {
        ChatResponseMetadata.Builder builder = ChatResponseMetadata.builder().usage(new DefaultUsage(inputTokens, outputTokens));
        if (id != null) {
            builder.id(id);
        }
        return new ChatResponse(List.of(new Generation(new AssistantMessage("x"))), builder.build());
    }

    private void insertLog(Long userId, Long agentId, Long sessionId, LocalDateTime beginTime,
                           Long inputTokens, Long outputTokens, Long totalTokens, AiRequestLogStatusEnum status) {
        requestLogMapper.insert(AiRequestLogDO.builder().requestId(String.valueOf(System.nanoTime()))
                .userId(userId).agentId(agentId).sessionId(sessionId)
                .bizType(AiRequestLogBizTypeEnum.CHAT.getType()).status(status.getStatus())
                .beginTime(beginTime).endTime(beginTime.plusSeconds(1)).duration(1000L)
                .inputTokens(inputTokens).outputTokens(outputTokens).totalTokens(totalTokens).build());
    }

}
