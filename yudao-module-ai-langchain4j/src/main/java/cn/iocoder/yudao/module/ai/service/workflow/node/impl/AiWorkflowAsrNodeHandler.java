package cn.iocoder.yudao.module.ai.service.workflow.node.impl;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.controller.admin.creation.asr.vo.AiAsrRecognizeReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.asr.AiAsrDO;
import cn.iocoder.yudao.module.ai.enums.creation.asr.AiAsrStatusEnum;
import cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai.service.creation.asr.AiAsrService;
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
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.WORKFLOW_CREATION_FAIL;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser.*;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraphValidator.RECOGNIZE_DEFAULT_TIMEOUT_SECONDS;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraphValidator.RECOGNIZE_MAX_TIMEOUT_SECONDS;

/**
 * AI 工作流「语音识别」节点处理器：复用 AI 语音识别（{@link AiAsrService#recognizeAsr}）的模型校验、下载、识别与记录
 *
 * 1. 识别：同步调用，成功、失败都记录在 ai_asr（user_id 为运行的触发用户，没有时为 0），「我的语音识别」可以看到；
 *    音频格式、大小、采样率由各平台的模型在调用前校验
 * 2. 失败：识别失败时节点失败，原因取识别记录；每次识别都会计费，不重试
 * 3. 超时、停止：只中断节点的等待，识别仍可能完成并写入记录，不写入节点输出
 *
 * 配置：modelId、fileUrl（可以包含引用）、timeoutSeconds；
 * 输出 {"asrId": 识别记录编号, "text": 识别结果}
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiWorkflowAsrNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 节点名称，用于错误信息
     */
    private static final String NAME = "语音识别";

    @Resource
    private AiAsrService asrService;

    @Resource
    private Validator validator;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.ASR;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        JSONObject config = context.getNode().getConfig();
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_MODEL_ID, config.getLong(CONFIG_MODEL_ID));
        inputs.put(CONFIG_FILE_URL, StrUtil.trim(AiWorkflowGraphParser.render(config.getString(CONFIG_FILE_URL), context.getState())));
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 1. 校验请求：与语音识别页同一个 VO；地址只接受 http(s)。模型由识别服务在下载前校验
        AiAsrRecognizeReqVO reqVO = new AiAsrRecognizeReqVO()
                .setModelId(AiWorkflowCreationNodeUtils.getLong(inputs, CONFIG_MODEL_ID))
                .setFileUrl((String) inputs.get(CONFIG_FILE_URL));
        AiWorkflowCreationNodeUtils.validateRequest(validator, reqVO, NAME);
        AiWorkflowCreationNodeUtils.validateHttpUrl(reqVO.getFileUrl(), "音频地址", NAME);

        // 2. 识别：同步调用，成功、失败都已记录
        AiAsrDO asr = asrService.recognizeAsr(AiWorkflowCreationNodeUtils.getUserId(context), reqVO);
        log.info("[execute][运行({}) 节点({}) 已完成语音识别，识别记录({})]", context.getRunId(), context.getNode().getId(), asr.getId());
        if (!AiAsrStatusEnum.SUCCESS.getStatus().equals(asr.getStatus())) {
            throw exception(WORKFLOW_CREATION_FAIL, NAME, StrUtil.blankToDefault(asr.getErrorMessage(), "未知原因")
                    + "（识别记录 " + asr.getId() + "）");
        }
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(OUTPUT_ASR_ID, asr.getId());
        outputs.put(OUTPUT_TEXT, StrUtil.nullToEmpty(asr.getOriginalText()));
        return AiWorkflowNodeResult.of(outputs);
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        return AiWorkflowCreationNodeUtils.getTimeoutSeconds(node, RECOGNIZE_DEFAULT_TIMEOUT_SECONDS, RECOGNIZE_MAX_TIMEOUT_SECONDS);
    }

    /**
     * 不重试：每次识别都会计费
     */
    @Override
    public int getMaxRetries(AiWorkflowRunGraph.Node node) {
        return 0;
    }

}
