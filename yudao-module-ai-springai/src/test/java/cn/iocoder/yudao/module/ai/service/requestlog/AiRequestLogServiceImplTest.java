package cn.iocoder.yudao.module.ai.service.requestlog;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.AiRequestLogPageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.requestlog.AiRequestLogDO;
import cn.iocoder.yudao.module.ai.dal.mysql.requestlog.AiRequestLogMapper;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.openai.models.completions.CompletionUsage;
import jakarta.annotation.Resource;
import lombok.SneakyThrows;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiRequestLogServiceImpl} 请求日志的单元测试类
 *
 * @author 芋道源码
 */
@Import(AiRequestLogServiceImpl.class)
public class AiRequestLogServiceImplTest extends BaseDbUnitTest {

    @Resource
    private AiRequestLogServiceImpl requestLogService;

    @Resource
    private AiRequestLogMapper requestLogMapper;

    @Resource
    private PlatformTransactionManager transactionManager;

    @Test
    public void testCreateRequestLogAsync_outerTransactionRollback() {
        // 准备参数
        AiRequestLogCreateReqDTO createReqDTO = buildOpenAiCreateReqDTO("req-async-transaction")
                .setStatus(AiRequestLogStatusEnum.SUCCESS.getStatus());

        // 调用：单测没有开启 @EnableAsync，在调用方线程执行；调用方事务最终回滚
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            requestLogService.createRequestLogAsync(createReqDTO);
            status.setRollbackOnly();
        });
        // 断言：经代理调用 createRequestLog，日志在独立事务中提交，不随调用方回滚
        assertNotNull(requestLogMapper.selectOne(AiRequestLogDO::getRequestId, "req-async-transaction"));
    }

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
        createReqDTO.getResponseMetadata().put("headers", ImmutableMap.of("X-Token", "secret-1"));
        createReqDTO.getResponseMetadata().put("env", ImmutableMap.of("DB_PASSWORD", "secret-2"));
        createReqDTO.getResponseMetadata().put("apiKey", "sk-plain-key-12345");
        createReqDTO.getResponseMetadata().put("usage", ImmutableMap.of("inputTokens", 3));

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
        assertEquals(ImmutableMap.of("inputTokens", 3), requestLog.getResponseMetadata().get("usage"));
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

    @Test
    public void testSetCreateReqDTO_multiRoundCacheReadAccumulated() {
        AiRequestLogCreateReqDTO createReqDTO = buildOpenAiCreateReqDTO("req-cache-multi-round");

        // 第一轮：同一次调用的流式 chunk 按响应编号覆盖；没有 usage 的普通 chunk 不新增一轮
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-1", 10, 2, 4));
        requestLogService.setCreateReqDTO(createReqDTO, noUsageResponse("round-1"));
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-1", 10, 5, 4));
        requestLogService.setCreateReqDTO(createReqDTO, noUsageResponse(null));
        assertEquals(4L, createReqDTO.getCacheReadInputTokens());
        // 第二轮：缓存读取明确为 0，仍然完整，累加
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-2", 30, 8, 0));
        assertEquals(40L, createReqDTO.getInputTokens());
        assertEquals(4L, createReqDTO.getCacheReadInputTokens());

        // 调用：落库
        createReqDTO.setStatus(AiRequestLogStatusEnum.SUCCESS.getStatus());
        requestLogService.createRequestLog(createReqDTO);
        AiRequestLogDO requestLog = requestLogMapper.selectOne(AiRequestLogDO::getRequestId, "req-cache-multi-round");
        // 断言
        assertEquals(40L, requestLog.getInputTokens());
        assertEquals(53L, requestLog.getTotalTokens());
        assertEquals(4L, requestLog.getCacheReadInputTokens());
    }

    @Test
    public void testSetCreateReqDTO_cacheReadExplicitZero() {
        AiRequestLogCreateReqDTO createReqDTO = buildOpenAiCreateReqDTO("req-cache-zero");

        // 调用：缓存读取明确返回 0
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-1", 10, 2, 0));
        createReqDTO.setStatus(AiRequestLogStatusEnum.SUCCESS.getStatus());
        requestLogService.createRequestLog(createReqDTO);
        // 断言：0 落库，不是 null
        AiRequestLogDO requestLog = requestLogMapper.selectOne(AiRequestLogDO::getRequestId, "req-cache-zero");
        assertEquals(0L, requestLog.getCacheReadInputTokens());
    }

    @Test
    public void testSetCreateReqDTO_cacheReadNotProvided() {
        AiRequestLogCreateReqDTO createReqDTO = buildOpenAiCreateReqDTO("req-cache-null");

        // 调用：缓存读取未返回
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-1", 10, 2, null));
        createReqDTO.setStatus(AiRequestLogStatusEnum.SUCCESS.getStatus());
        requestLogService.createRequestLog(createReqDTO);
        // 断言：null 落库，不按 0 处理；输入、输出照常
        AiRequestLogDO requestLog = requestLogMapper.selectOne(AiRequestLogDO::getRequestId, "req-cache-null");
        assertEquals(12L, requestLog.getTotalTokens());
        assertNull(requestLog.getCacheReadInputTokens());
    }

    @Test
    public void testSetCreateReqDTO_cacheReadRoundMissing() {
        AiRequestLogCreateReqDTO createReqDTO = buildOpenAiCreateReqDTO("req-cache-round-missing");

        // 调用：第二轮没有返回缓存读取，整次请求不完整
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-1", 10, 2, 4));
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-2", 30, 8, null));
        // 断言
        assertEquals(40L, createReqDTO.getInputTokens());
        assertNull(createReqDTO.getCacheReadInputTokens());

        // 调用：落库为 null，不把第一轮的值当作整次结果
        createReqDTO.setStatus(AiRequestLogStatusEnum.SUCCESS.getStatus());
        requestLogService.createRequestLog(createReqDTO);
        assertNull(requestLogMapper.selectOne(AiRequestLogDO::getRequestId, "req-cache-round-missing")
                .getCacheReadInputTokens());
    }

    @Test
    public void testSetCreateReqDTO_cacheReadNewRoundWithoutUsage() {
        AiRequestLogCreateReqDTO createReqDTO = buildOpenAiCreateReqDTO("req-cache-new-round");

        // 调用：第一轮完整
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-1", 10, 2, 4));
        // 断言
        assertEquals(4L, createReqDTO.getCacheReadInputTokens());

        // 调用：第二轮已开始、还没有 usage，缓存读取不完整
        requestLogService.setCreateReqDTO(createReqDTO, noUsageResponse("round-2"));
        // 断言
        assertNull(createReqDTO.getCacheReadInputTokens());

        // 调用：第二轮返回 usage 后恢复完整
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-2", 30, 8, 6));
        // 断言
        assertEquals(10L, createReqDTO.getCacheReadInputTokens());

        // 调用：第三轮开始后取消（没有 usage 就结束），落库为 null
        requestLogService.setCreateReqDTO(createReqDTO, noUsageResponse("round-3"));
        createReqDTO.setStatus(AiRequestLogStatusEnum.CANCEL.getStatus());
        requestLogService.createRequestLog(createReqDTO);
        AiRequestLogDO requestLog = requestLogMapper.selectOne(AiRequestLogDO::getRequestId, "req-cache-new-round");
        assertEquals(40L, requestLog.getInputTokens());
        assertNull(requestLog.getCacheReadInputTokens());
    }

    @Test
    public void testSetCreateReqDTO_cacheReadInvalid() {
        // 调用：缓存读取超过完整输入，无效
        AiRequestLogCreateReqDTO createReqDTO = buildOpenAiCreateReqDTO("req-cache-over-input");
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-1", 10, 2, 20));
        // 断言
        assertNull(createReqDTO.getCacheReadInputTokens());

        // 调用：落库前兜底，用量不完整（输出未知）或超过完整输入时不落库
        createReqDTO = buildOpenAiCreateReqDTO("req-cache-incomplete");
        createReqDTO.setInputTokens(10L).setCacheReadInputTokens(4L).setStatus(AiRequestLogStatusEnum.FAIL.getStatus());
        requestLogService.createRequestLog(createReqDTO);
        assertNull(requestLogMapper.selectOne(AiRequestLogDO::getRequestId, "req-cache-incomplete").getCacheReadInputTokens());
        createReqDTO = buildOpenAiCreateReqDTO("req-cache-guard");
        createReqDTO.setInputTokens(10L).setOutputTokens(2L).setCacheReadInputTokens(11L)
                .setStatus(AiRequestLogStatusEnum.SUCCESS.getStatus());
        requestLogService.createRequestLog(createReqDTO);
        assertNull(requestLogMapper.selectOne(AiRequestLogDO::getRequestId, "req-cache-guard").getCacheReadInputTokens());
    }

    @Test
    public void testSetCreateReqDTO_unknownUsageNotOverrideSameRound() {
        AiRequestLogCreateReqDTO createReqDTO = buildOpenAiCreateReqDTO("req-unknown-same-round");
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-1", 10, 2, 4));

        // 调用：同一轮后续 chunk 的原生用量为空 Map、字段全为 null
        requestLogService.setCreateReqDTO(createReqDTO, nativeMapUsageResponse("round-1", new HashMap<>()));
        Map<String, Object> allNull = new HashMap<>();
        allNull.put("prompt_tokens", null);
        allNull.put("completion_tokens", null);
        requestLogService.setCreateReqDTO(createReqDTO, nativeMapUsageResponse("round-1", allNull));
        // 断言：已找到的同轮快照不被未知覆盖
        assertEquals(10L, createReqDTO.getInputTokens());
        assertEquals(2L, createReqDTO.getOutputTokens());
        assertEquals(4L, createReqDTO.getCacheReadInputTokens());

        // 调用：新的一轮只有未知用量，仍登记为一轮，缓存读取不完整
        requestLogService.setCreateReqDTO(createReqDTO, nativeMapUsageResponse("round-2", new HashMap<>()));
        assertEquals(10L, createReqDTO.getInputTokens());
        assertNull(createReqDTO.getCacheReadInputTokens());
    }

    @Test
    public void testSetCreateReqDTO_unknownUsageNotOverrideMetadata() {
        AiRequestLogCreateReqDTO createReqDTO = buildOpenAiCreateReqDTO("req-unknown-metadata");
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-1", 10, 2, 4));

        // 调用：同一轮后续 chunk 为 DefaultUsage(0, 0, 0, 空 Map)
        requestLogService.setCreateReqDTO(createReqDTO, nativeMapUsageResponse("round-1", ImmutableMap.of()));
        // 断言：用量与元数据 usage 都保留上一份有效值；其余元数据照常合并
        assertEquals(10L, createReqDTO.getInputTokens());
        assertEquals(2L, createReqDTO.getOutputTokens());
        assertEquals(4L, createReqDTO.getCacheReadInputTokens());
        assertEquals(10L, metadataUsageLong(createReqDTO.getResponseMetadata(), "promptTokens"));
        assertEquals("round-1", createReqDTO.getResponseMetadata().get("id"));

        // 调用：落库
        createReqDTO.setStatus(AiRequestLogStatusEnum.SUCCESS.getStatus());
        requestLogService.createRequestLog(createReqDTO);
        AiRequestLogDO requestLog = requestLogMapper.selectOne(AiRequestLogDO::getRequestId, "req-unknown-metadata");
        // 断言
        assertEquals(12L, requestLog.getTotalTokens());
        assertEquals(10L, metadataUsageLong(requestLog.getResponseMetadata(), "promptTokens"));
        assertEquals(2L, metadataUsageLong(requestLog.getResponseMetadata(), "completionTokens"));

        // 准备参数
        createReqDTO = buildOpenAiCreateReqDTO("req-zero-metadata");

        // 调用：另一次请求，明确返回 0 的 usage 仍是有效值，替换用量与元数据
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-1", 10, 2, 4));
        requestLogService.setCreateReqDTO(createReqDTO, new ChatResponse(ImmutableList.of(new Generation(new AssistantMessage("x"))),
                ChatResponseMetadata.builder().id("round-1").usage(new DefaultUsage(0, 0, 0)).build()));
        // 断言
        assertEquals(0L, createReqDTO.getInputTokens());
        assertEquals(0L, createReqDTO.getOutputTokens());
        assertEquals(0L, metadataUsageLong(createReqDTO.getResponseMetadata(), "promptTokens"));
    }

    @Test
    public void testSetCreateReqDTO_malformedCacheNotReused() {
        AiRequestLogCreateReqDTO createReqDTO = buildOpenAiCreateReqDTO("req-malformed-cache");
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-1", 10, 2, 4));

        // 调用：同一轮后续 chunk 的缓存字段无法解析，输入、输出有效
        requestLogService.setCreateReqDTO(createReqDTO, malformedCacheUsageResponse("round-1", 10, 5));
        // 断言：输入、输出取最新快照，缓存读取未知，不沿用之前解析到的 4
        assertEquals(10L, createReqDTO.getInputTokens());
        assertEquals(5L, createReqDTO.getOutputTokens());
        assertNull(createReqDTO.getCacheReadInputTokens());

        // 调用：另一次请求，第二轮缓存字段无法解析，第一轮的值不当作整次结果
        createReqDTO = buildOpenAiCreateReqDTO("req-malformed-cache-2");
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("round-1", 10, 2, 4));
        requestLogService.setCreateReqDTO(createReqDTO, malformedCacheUsageResponse("round-2", 30, 8));
        assertEquals(40L, createReqDTO.getInputTokens());
        assertEquals(10L, createReqDTO.getOutputTokens());
        assertNull(createReqDTO.getCacheReadInputTokens());
    }

    @Test
    public void testSetCreateReqDTO_roundKey() {
        AiRequestLogCreateReqDTO createReqDTO = buildOpenAiCreateReqDTO("req-round-key");

        // 调用：只登记第一轮，尚无用量
        requestLogService.setCreateReqDTO(createReqDTO, null, "round:1");
        assertNull(createReqDTO.getInputTokens());
        assertNull(createReqDTO.getCacheReadInputTokens());
        // 调用：两轮响应编号相同，按显式轮次区分，累加而不是覆盖
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("same-id", 10, 3, 0), "round:1");
        requestLogService.setCreateReqDTO(createReqDTO, null, "round:2");
        assertEquals(10L, createReqDTO.getInputTokens());
        assertNull(createReqDTO.getCacheReadInputTokens());
        requestLogService.setCreateReqDTO(createReqDTO, cacheUsageResponse("same-id", 30, 3, 9), "round:2");
        // 断言
        assertEquals(40L, createReqDTO.getInputTokens());
        assertEquals(6L, createReqDTO.getOutputTokens());
        assertEquals(9L, createReqDTO.getCacheReadInputTokens());
    }

    private static long metadataUsageLong(Map<String, Object> metadata, String key) {
        return ((Number) ((Map<?, ?>) metadata.get("usage")).get(key)).longValue();
    }

    private AiRequestLogCreateReqDTO buildOpenAiCreateReqDTO(String requestId) {
        AiModelDO model = new AiModelDO().setId(7L).setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setModel("gpt-4o");
        return requestLogService.buildCreateReqDTO(requestId, 100L, AiRequestLogBizTypeEnum.CHAT, 2004L, model);
    }

    /**
     * 构建 OpenAI 官方 SDK 原生用量的响应
     *
     * @param cachedTokens 缓存读取；null 表示厂商未返回 prompt_tokens_details
     */
    private static ChatResponse cacheUsageResponse(String id, int inputTokens, int outputTokens, Integer cachedTokens) {
        CompletionUsage.Builder usageBuilder = CompletionUsage.builder().promptTokens(inputTokens)
                .completionTokens(outputTokens).totalTokens(inputTokens + outputTokens);
        if (cachedTokens != null) {
            usageBuilder.promptTokensDetails(CompletionUsage.PromptTokensDetails.builder().cachedTokens(cachedTokens).build());
        }
        DefaultUsage usage = new DefaultUsage(inputTokens, outputTokens, inputTokens + outputTokens, usageBuilder.build());
        return new ChatResponse(ImmutableList.of(new Generation(new AssistantMessage("x"))),
                ChatResponseMetadata.builder().id(id).usage(usage).build());
    }

    /**
     * 构建 OpenAI 官方 SDK 原生用量的响应，prompt_tokens_details.cached_tokens 类型不符，SDK 访问器会抛异常
     */
    @SneakyThrows
    private static ChatResponse malformedCacheUsageResponse(String id, int inputTokens, int outputTokens) {
        CompletionUsage nativeUsage = com.openai.core.ObjectMappers.jsonMapper().readValue("{\"prompt_tokens\":" + inputTokens
                + ",\"completion_tokens\":" + outputTokens + ",\"total_tokens\":" + (inputTokens + outputTokens)
                + ",\"prompt_tokens_details\":{\"cached_tokens\":{\"bad\":true}}}", CompletionUsage.class);
        DefaultUsage usage = new DefaultUsage(inputTokens, outputTokens, inputTokens + outputTokens, nativeUsage);
        return new ChatResponse(ImmutableList.of(new Generation(new AssistantMessage("x"))),
                ChatResponseMetadata.builder().id(id).usage(usage).build());
    }

    /**
     * 构建原生用量为 Map 的响应，标准 getter 为 0
     */
    private static ChatResponse nativeMapUsageResponse(String id, Map<String, Object> nativeUsage) {
        return new ChatResponse(ImmutableList.of(new Generation(new AssistantMessage("x"))),
                ChatResponseMetadata.builder().id(id).usage(new DefaultUsage(0, 0, 0, nativeUsage)).build());
    }

    /**
     * 构建没有 usage 的普通流式 chunk
     */
    private static ChatResponse noUsageResponse(String id) {
        ChatResponseMetadata.Builder builder = ChatResponseMetadata.builder();
        if (id != null) {
            builder.id(id);
        }
        return new ChatResponse(ImmutableList.of(new Generation(new AssistantMessage("x"))), builder.build());
    }

    private static ChatResponse usageResponse(String id, int inputTokens, int outputTokens) {
        ChatResponseMetadata.Builder builder = ChatResponseMetadata.builder().usage(new DefaultUsage(inputTokens, outputTokens));
        if (id != null) {
            builder.id(id);
        }
        return new ChatResponse(ImmutableList.of(new Generation(new AssistantMessage("x"))), builder.build());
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
