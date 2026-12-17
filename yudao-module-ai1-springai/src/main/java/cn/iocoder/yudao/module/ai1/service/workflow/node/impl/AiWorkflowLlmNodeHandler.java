package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.advisor.AiRequestLogAdvisor;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowStructuredOutputParser;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import cn.iocoder.yudao.module.ai1.util.AiChatUtils;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.MODEL_USE_TYPE_ERROR;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.*;

/**
 * AI 工作流「大模型」节点处理器：用 ai1 模型管理中的对话模型，非流式调用一次
 *
 * 配置：modelId、systemPrompt、userPrompt、temperature、maxTokens、structuredOutput、timeoutSeconds、maxRetries；
 * 输入快照：渲染后的提示词与模型参数，开启结构化输出时带上 JSON Schema；
 * 输出 {"text": 回复, "usage": {promptTokens, completionTokens, totalTokens}}，
 * 开启结构化输出时多一个 "structured": 按 JSON Schema 解析出的对象，见 {@link AiWorkflowStructuredOutputParser}；
 * 每次调用（含重试的每次尝试）写一条请求日志，业务类型为工作流、业务编号为运行编号
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiWorkflowLlmNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 默认超时秒数：未配置 timeoutSeconds 时使用
     */
    private static final int DEFAULT_TIMEOUT_SECONDS = 120;

    @Resource
    private AiModelService modelService;
    @Resource
    private AiRequestLogService requestLogService;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.LLM;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        JSONObject config = context.getNode().getConfig();
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_MODEL_ID, config.getLong(CONFIG_MODEL_ID));
        inputs.put(CONFIG_SYSTEM_PROMPT, StrUtil.emptyToNull(AiWorkflowGraphParser.render(config.getString(CONFIG_SYSTEM_PROMPT), context.getState())));
        inputs.put(CONFIG_USER_PROMPT, AiWorkflowGraphParser.render(config.getString(CONFIG_USER_PROMPT), context.getState()));
        inputs.put(CONFIG_TEMPERATURE, config.getDouble(CONFIG_TEMPERATURE));
        inputs.put(CONFIG_MAX_TOKENS, config.getInteger(CONFIG_MAX_TOKENS));
        inputs.put(CONFIG_STRUCTURED_OUTPUT, AiWorkflowStructuredOutputParser.getSchema(config));
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        String userPrompt = (String) inputs.get(CONFIG_USER_PROMPT);
        if (StrUtil.isBlank(userPrompt)) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "用户提示词渲染后为空");
        }
        // 1. 校验模型：存在、启用，并且是对话模型
        Long modelId = (Long) inputs.get(CONFIG_MODEL_ID);
        AiModelDO model = modelService.validateModel(modelId);
        if (ObjUtil.notEqual(model.getType(), AiModelTypeEnum.CHAT.getType())) {
            throw exception(MODEL_USE_TYPE_ERROR);
        }
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(model.getPlatform());
        ChatModel chatModel = modelService.getChatModel(model.getId());

        // 2. 构建 Prompt：温度为空时使用模型配置；最大 Token 数取节点配置与模型输出上限的较小值
        List<Message> messages = new ArrayList<>();
        // 开启结构化输出时，把 JSON Schema 追加到系统提示词
        String schema = (String) inputs.get(CONFIG_STRUCTURED_OUTPUT);
        String systemPrompt = AiWorkflowStructuredOutputParser.appendInstruction((String) inputs.get(CONFIG_SYSTEM_PROMPT), schema);
        if (StrUtil.isNotBlank(systemPrompt)) {
            messages.add(new SystemMessage(systemPrompt));
        }
        messages.add(new UserMessage(userPrompt));
        ChatOptions options = AiChatUtils.buildChatOptions(platform, model.getModel(),
                ObjUtil.defaultIfNull((Double) inputs.get(CONFIG_TEMPERATURE), model.getTemperature()),
                resolveMaxTokens((Integer) inputs.get(CONFIG_MAX_TOKENS), model),
                null, null, false, null, model.getTopP(), model.getTopK());
        Prompt prompt = new Prompt(messages, options);

        // 3. 调用模型，并记录请求日志
        AiRequestLogCreateReqDTO requestLog = requestLogService.buildCreateReqDTO(IdUtil.fastUUID(), context.getUserId(),
                AiRequestLogBizTypeEnum.WORKFLOW, context.getRunId(), model);
        AiRequestLogAdvisor requestLogAdvisor = new AiRequestLogAdvisor(requestLogService, requestLog);
        ChatResponse response;
        try {
            response = requestLogAdvisor.call(chatModel, prompt);
        } catch (RuntimeException ex) {
            createRequestLog(requestLogAdvisor, requestLog, AiRequestLogStatusEnum.FAIL, ex);
            throw ex;
        }
        createRequestLog(requestLogAdvisor, requestLog, AiRequestLogStatusEnum.SUCCESS, null);

        // 4. 输出
        String text = response != null && response.getResult() != null && response.getResult().getOutput() != null
                ? StrUtil.nullToEmpty(response.getResult().getOutput().getText()) : "";
        Map<String, Object> usage = new LinkedHashMap<>();
        usage.put("promptTokens", requestLog.getInputTokens());
        usage.put("completionTokens", requestLog.getOutputTokens());
        usage.put("totalTokens", requestLog.getInputTokens() != null && requestLog.getOutputTokens() != null
                ? requestLog.getInputTokens() + requestLog.getOutputTokens() : null);
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(OUTPUT_TEXT, text);
        outputs.put(OUTPUT_USAGE, usage);
        if (schema != null) {
            outputs.put(OUTPUT_STRUCTURED, AiWorkflowStructuredOutputParser.parse(text, schema));
        }
        return AiWorkflowNodeResult.of(outputs);
    }

    /**
     * 最大 Token 数：模型的输出 Token 上限是上限，取节点配置与它的较小值；小于等于 0 的取值（历史数据、绕过校验的配置）按没有配置处理
     *
     * @param maxTokens 节点配置的最大 Token 数，可为空
     * @param model     模型
     * @return 最大 Token 数；都没有配置时为空，不下发
     */
    private static Integer resolveMaxTokens(Integer maxTokens, AiModelDO model) {
        Integer configMaxTokens = maxTokens != null && maxTokens > 0 ? maxTokens : null;
        Integer modelMaxOutputTokens = model.getMaxOutputTokens() != null && model.getMaxOutputTokens() > 0
                ? model.getMaxOutputTokens() : null;
        if (configMaxTokens == null || modelMaxOutputTokens == null) {
            return ObjUtil.defaultIfNull(configMaxTokens, modelMaxOutputTokens);
        }
        return Math.min(configMaxTokens, modelMaxOutputTokens);
    }

    /**
     * 记录请求日志：关闭计量，写入状态与错误信息；写日志失败只记录，不影响节点结果
     */
    private void createRequestLog(AiRequestLogAdvisor requestLogAdvisor, AiRequestLogCreateReqDTO requestLog,
                                  AiRequestLogStatusEnum status, Throwable error) {
        requestLogAdvisor.close();
        requestLog.setStatus(status.getStatus()).setErrorMessage(error != null
                ? StrUtil.blankToDefault(error.getMessage(), error.getClass().getName()) : null);
        try {
            requestLogService.createRequestLog(requestLog);
        } catch (Exception ex) {
            // 计量失败不影响节点结果
            log.error("[createRequestLog][requestId({}) bizId({}) 记录请求日志失败]",
                    requestLog.getRequestId(), requestLog.getBizId(), ex);
        }
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        // 运行前已完整校验；这里再按同一上下界归一，避免绕过校验的配置放大超时
        int timeoutSeconds = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_TIMEOUT_SECONDS), DEFAULT_TIMEOUT_SECONDS);
        return Math.min(Math.max(timeoutSeconds, 1), AiWorkflowRunGraphValidator.LLM_MAX_TIMEOUT_SECONDS);
    }

    @Override
    public int getMaxRetries(AiWorkflowRunGraph.Node node) {
        int maxRetries = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_MAX_RETRIES), 0);
        return Math.min(Math.max(maxRetries, 0), AiWorkflowRunGraphValidator.MAX_RETRIES);
    }

}
