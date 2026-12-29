package cn.iocoder.yudao.module.ai.service.workflow.node.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.controller.admin.creation.speech.vo.AiSpeechGenerateReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.speech.AiSpeechDO;
import cn.iocoder.yudao.module.ai.enums.creation.speech.AiSpeechStatusEnum;
import cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.creation.speech.AiSpeechService;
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

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.WORKFLOW_CREATION_FAIL;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser.*;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraphValidator.SPEECH_DEFAULT_TIMEOUT_SECONDS;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraphValidator.SPEECH_MAX_TIMEOUT_SECONDS;

/**
 * AI 工作流「语音合成」节点处理器：复用 AI 语音（{@link AiSpeechService}）的模型校验、合成、转存与记录
 *
 * 1. 提交：与语音页同一个 VO、同一条链路，音色、格式、语速由模型在提交前校验；插入生成中的记录后异步合成
 * 2. 等待：在节点线程中先查询一次，之后每隔 yudao.ai.workflow.speech.poll-interval 调用一次 {@link AiSpeechService#getSpeechMy}，
 *    与语音页的轮询一致：生成中的记录先判断超时，腾讯云长文本按任务编号查询一次，不重新提交
 * 3. 产物：音频由语音服务转存到文件服务，记录在 ai_speech（user_id 为运行的触发用户，没有时为 0），「我的语音」可以看到
 * 4. 停止、超时：只中断本节点的等待，已提交的合成撤不回，可能仍会完成并计费，结果只留在 ai_speech；失败不重试
 *
 * 配置：modelId、inputText（可以包含引用）、voice、format、speed、timeoutSeconds；
 * 输出 {"speechId": 语音记录编号, "url": 音频地址, "format": 音频格式}
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiWorkflowSpeechNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 节点名称，用于错误信息
     */
    private static final String NAME = "语音合成";

    @Resource
    private AiSpeechService speechService;

    @Resource
    private YudaoAiProperties aiProperties;

    @Resource
    private Validator validator;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.SPEECH;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        JSONObject config = context.getNode().getConfig();
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_MODEL_ID, config.getLong(CONFIG_MODEL_ID));
        inputs.put(CONFIG_INPUT_TEXT, AiWorkflowGraphParser.render(config.getString(CONFIG_INPUT_TEXT), context.getState()));
        inputs.put(CONFIG_VOICE, config.getString(CONFIG_VOICE));
        inputs.put(CONFIG_FORMAT, config.getString(CONFIG_FORMAT));
        inputs.put(CONFIG_SPEED, config.getDouble(CONFIG_SPEED));
        inputs.values().removeIf(ObjUtil::isNull);
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 1. 提交：与语音页同一个 VO；模型、音色、格式、语速由语音服务校验
        AiSpeechGenerateReqVO reqVO = new AiSpeechGenerateReqVO()
                .setModelId(AiWorkflowCreationNodeUtils.getLong(inputs, CONFIG_MODEL_ID))
                .setInputText((String) inputs.get(CONFIG_INPUT_TEXT))
                .setVoice(StrUtil.trim((String) inputs.get(CONFIG_VOICE)))
                .setFormat((String) inputs.get(CONFIG_FORMAT))
                .setSpeed(inputs.get(CONFIG_SPEED) instanceof Number ? ((Number) inputs.get(CONFIG_SPEED)).doubleValue() : null);
        AiWorkflowCreationNodeUtils.validateRequest(validator, reqVO, NAME);
        Long userId = AiWorkflowCreationNodeUtils.getUserId(context);
        Long speechId = speechService.generateSpeech(userId, reqVO);
        // 已提交即可能计费：记录运行、节点与语音记录的对应，超时、停止后节点没有输出时据此追查
        log.info("[execute][运行({}) 节点({}) 已提交语音合成，语音记录({})]", context.getRunId(), context.getNode().getId(), speechId);

        // 2. 等待结果：成功、失败时返回；超时、停止时节点线程被中断
        AiSpeechDO speech = waitSpeech(speechId, userId);
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(OUTPUT_SPEECH_ID, speech.getId());
        outputs.put(OUTPUT_URL, speech.getAudioUrl());
        outputs.put(OUTPUT_FORMAT, speech.getFormat());
        return AiWorkflowNodeResult.of(outputs);
    }

    /**
     * 等待合成结果：先查询一次（同步合成、快速完成时不用等一个间隔），之后每隔一个查询间隔调用一次
     * {@link AiSpeechService#getSpeechMy}（生成中的会同步一次）
     *
     * @param speechId 语音记录编号
     * @param userId   用户编号，与提交时一致
     * @return 已完成的语音记录
     */
    private AiSpeechDO waitSpeech(Long speechId, Long userId) {
        Duration pollInterval = aiProperties.getWorkflow().getSpeech().getPollInterval();
        while (true) {
            // 同步后读回为空：记录在此期间被删除（管理端删除生成中的记录）
            AiSpeechDO speech = speechService.getSpeechMy(speechId, userId);
            if (speech == null) {
                throw exception(WORKFLOW_CREATION_FAIL, NAME, "语音记录(" + speechId + ")已不存在");
            }
            if (AiSpeechStatusEnum.SUCCESS.getStatus().equals(speech.getStatus())) {
                return speech;
            }
            if (AiSpeechStatusEnum.FAIL.getStatus().equals(speech.getStatus())) {
                throw exception(WORKFLOW_CREATION_FAIL, NAME, StrUtil.blankToDefault(speech.getErrorMessage(), "未知原因")
                        + "（语音记录 " + speechId + "）");
            }
            AiWorkflowCreationNodeUtils.sleep(pollInterval, "等待语音合成结果时被中断，语音记录(" + speechId + ")可能稍后完成");
        }
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        return AiWorkflowCreationNodeUtils.getTimeoutSeconds(node, SPEECH_DEFAULT_TIMEOUT_SECONDS, SPEECH_MAX_TIMEOUT_SECONDS);
    }

    /**
     * 不重试：每次提交都会计费
     */
    @Override
    public int getMaxRetries(AiWorkflowRunGraph.Node node) {
        return 0;
    }

}
