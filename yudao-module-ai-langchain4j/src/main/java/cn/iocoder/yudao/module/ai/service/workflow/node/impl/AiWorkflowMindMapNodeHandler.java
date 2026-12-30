package cn.iocoder.yudao.module.ai.service.workflow.node.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.ai.controller.admin.creation.mindmap.vo.AiMindMapGenerateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.mindmap.vo.AiMindMapGenerateRespVO;
import cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai.service.creation.mindmap.AiMindMapService;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.WORKFLOW_CREATION_FAIL;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser.*;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraphValidator.MIND_MAP_DEFAULT_TIMEOUT_SECONDS;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraphValidator.MIND_MAP_MAX_TIMEOUT_SECONDS;

/**
 * AI 工作流「思维导图」节点处理器：直接调用 AI 思维导图（{@link AiMindMapService#generateMindMap}），不另做提示词与记录
 *
 * 与大模型节点的区别：系统提示词由思维导图服务持有（最多四级标题的 Markdown），生成结果记录在 ai_mind_map
 * （user_id 为运行的触发用户，没有时为 0），「我的思维导图」可以看到，并按思维导图业务记录请求日志
 *
 * 1. 生成：在节点线程中等待流式结果全部返回后拼接；服务以错误帧返回的失败（模型不可用、调用异常）、正文为空白时，节点失败
 * 2. 超时、停止：节点线程被中断时取消订阅，思维导图服务按已取消记录请求日志；失败不重试（每次调用都会计费）
 *
 * 配置：modelId（对话模型）、prompt（可以包含引用）、timeoutSeconds；
 * 输出 {"mindMapId": 思维导图记录编号, "text": Markdown, "usage": {promptTokens, completionTokens, totalTokens}}
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiWorkflowMindMapNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 节点名称，用于错误信息
     */
    private static final String NAME = "思维导图生成";

    @Resource
    private AiMindMapService mindMapService;

    @Resource
    private Validator validator;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.MIND_MAP;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        JSONObject config = context.getNode().getConfig();
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_MODEL_ID, config.getLong(CONFIG_MODEL_ID));
        inputs.put(CONFIG_PROMPT, AiWorkflowGraphParser.render(config.getString(CONFIG_PROMPT), context.getState()));
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 1. 校验请求：与思维导图页同一个 VO；模型（对话模型）由思维导图服务校验
        AiMindMapGenerateReqVO reqVO = new AiMindMapGenerateReqVO()
                .setModelId(AiWorkflowCreationNodeUtils.getLong(inputs, CONFIG_MODEL_ID))
                .setPrompt((String) inputs.get(CONFIG_PROMPT));
        AiWorkflowCreationNodeUtils.validateRequest(validator, reqVO, NAME);

        // 2. 生成：等待流式结果全部返回；被中断时 block 取消订阅
        List<CommonResult<AiMindMapGenerateRespVO>> results = mindMapService
                .generateMindMap(reqVO, AiWorkflowCreationNodeUtils.getUserId(context)).collectList().block();
        if (CollUtil.isEmpty(results)) {
            throw exception(WORKFLOW_CREATION_FAIL, NAME, "没有返回内容");
        }
        // 每帧都带记录编号与用量快照（用量可能在前几帧为空）：各取最后一个非空值，空的帧不覆盖已有的
        StringBuilder text = new StringBuilder();
        Long mindMapId = null;
        Long inputTokens = null;
        Long outputTokens = null;
        Long totalTokens = null;
        for (CommonResult<AiMindMapGenerateRespVO> result : results) {
            if (result.isError()) {
                throw exception(WORKFLOW_CREATION_FAIL, NAME, StrUtil.blankToDefault(result.getMsg(), "未知原因"));
            }
            AiMindMapGenerateRespVO data = result.getData();
            if (data == null) {
                continue;
            }
            text.append(StrUtil.nullToEmpty(data.getContent()));
            mindMapId = ObjUtil.defaultIfNull(data.getId(), mindMapId);
            inputTokens = ObjUtil.defaultIfNull(data.getInputTokens(), inputTokens);
            outputTokens = ObjUtil.defaultIfNull(data.getOutputTokens(), outputTokens);
            totalTokens = ObjUtil.defaultIfNull(data.getTotalTokens(), totalTokens);
        }
        // 正文为空、空白：下游无法使用，节点失败（记录已由思维导图服务按成功落库，带上编号便于追查）
        if (StrUtil.isBlank(text)) {
            throw exception(WORKFLOW_CREATION_FAIL, NAME, "没有返回内容"
                    + (mindMapId != null ? "（思维导图记录 " + mindMapId + "）" : ""));
        }
        log.info("[execute][运行({}) 节点({}) 已生成思维导图，思维导图记录({})]", context.getRunId(), context.getNode().getId(), mindMapId);

        // 3. 输出：用量为最后的非空快照
        Map<String, Object> usage = new LinkedHashMap<>();
        usage.put("promptTokens", inputTokens);
        usage.put("completionTokens", outputTokens);
        usage.put("totalTokens", totalTokens);
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(OUTPUT_MIND_MAP_ID, mindMapId);
        outputs.put(OUTPUT_TEXT, text.toString());
        outputs.put(OUTPUT_USAGE, usage);
        return AiWorkflowNodeResult.of(outputs);
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        return AiWorkflowCreationNodeUtils.getTimeoutSeconds(node, MIND_MAP_DEFAULT_TIMEOUT_SECONDS, MIND_MAP_MAX_TIMEOUT_SECONDS);
    }

    /**
     * 不重试：每次调用都会计费
     */
    @Override
    public int getMaxRetries(AiWorkflowRunGraph.Node node) {
        return 0;
    }

}
