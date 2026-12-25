package cn.iocoder.yudao.module.ai.service.creation.mindmap;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai.controller.admin.creation.mindmap.vo.AiMindMapGenerateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.mindmap.vo.AiMindMapGenerateRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.mindmap.vo.AiMindMapPageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.mindmap.AiMindMapDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.mysql.creation.mindmap.AiMindMapMapper;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai.service.requestlog.advisor.AiRequestLogAdvisor;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.error;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 思维导图 Service 实现类
 *
 * @author xiaoxin
 */
@Service
@Validated
@Slf4j
public class AiMindMapServiceImpl implements AiMindMapService {

    /**
     * 思维导图的系统提示词：把用户的提问总结成最多四级标题的 Markdown
     */
    static final String SYSTEM_MESSAGE = " 你是一位非常优秀的思维导图助手，你会把用户的所有提问都总结成思维导图，然后以 Markdown 格式输出。markdown 只需要输出一级标题，二级标题，三级标题，四级标题，最多输出四级，除此之外不要输出任何其他 markdown 标记。下面是一个合格的例子：\n"
            + " # Geek-AI 助手\n"
            + " ## 完整的开源系统\n"
            + " ### 前端开源\n"
            + " ### 后端开源\n"
            + " ## 支持各种大模型\n"
            + " ### OpenAI\n"
            + " ### Azure\n"
            + " ### 文心一言\n"
            + " ### 通义千问\n"
            + " ## 集成多种收费方式\n"
            + " ### 支付宝\n"
            + " ### 微信\n"
            + "除此之外不要任何解释性语句。\n";

    @Resource
    private AiMindMapMapper mindMapMapper;

    @Resource
    private AiModelService modalService;
    @Resource
    private AiRequestLogService requestLogService;

    @Override
    public Flux<CommonResult<AiMindMapGenerateRespVO>> generateMindMap(AiMindMapGenerateReqVO generateReqVO,
                                                                       Long userId) {
        // 1. 校验模型：校验失败返回错误帧，由前端提示原因
        AiModelDO model;
        try {
            model = validateChatModel(generateReqVO.getModelId());
        } catch (ServiceException ex) {
            return Flux.just(error(ex.getCode(), ex.getMessage()));
        }
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(model.getPlatform());
        ChatModel chatModel = modalService.getChatModel(model.getId());

        // 2.1 插入思维导图信息
        String requestId = IdUtil.fastUUID();
        AiMindMapDO mindMapDO = BeanUtils.toBean(generateReqVO, AiMindMapDO.class, mindMap -> mindMap.setUserId(userId)
                .setPlatform(platform.getPlatform()).setModelId(model.getId()).setModel(model.getModel())
                .setRequestId(requestId));
        mindMapMapper.insert(mindMapDO);
        // 2.2 构建请求日志
        AiRequestLogCreateReqDTO requestLog = requestLogService.buildCreateReqDTO(requestId, userId,
                AiRequestLogBizTypeEnum.MIND_MAP, mindMapDO.getId(), model);
        AiRequestLogAdvisor requestLogAdvisor = new AiRequestLogAdvisor(requestLogService, requestLog);
        AtomicBoolean finished = new AtomicBoolean(false);

        // 3.1 构建 Prompt，并进行调用：系统提示词由思维导图自身持有，使用内置文本；用量由采集 Advisor 在 chunk 交给下游前记录
        Flux<ChatResponse> streamResponse;
        try {
            Prompt prompt = buildPrompt(generateReqVO, model, SYSTEM_MESSAGE);
            streamResponse = requestLogAdvisor.stream(chatModel, prompt);
        } catch (RuntimeException ex) {
            finishMindMap(requestLog, requestLogAdvisor, finished, mindMapDO.getId(), null, AiRequestLogStatusEnum.FAIL, ex);
            throw ex;
        }

        // 3.2 流式返回
        StringBuffer contentBuffer = new StringBuffer();
        return streamResponse.map(chunk -> {
            String newContent = chunk.getResult() != null ? chunk.getResult().getOutput().getText() : null;
            newContent = StrUtil.nullToDefault(newContent, ""); // 避免 null 的 情况
            contentBuffer.append(newContent);
            // 响应结果：用量为请求日志的最新快照，与取消并发时保持一致
            synchronized (requestLog) {
                return success(new AiMindMapGenerateRespVO().setId(mindMapDO.getId()).setContent(newContent)
                        .setInputTokens(requestLog.getInputTokens()).setOutputTokens(requestLog.getOutputTokens()).setTotalTokens(requestLog.getTotalTokens()));
            }
        }).doOnComplete(() -> finishMindMap(requestLog, requestLogAdvisor, finished, mindMapDO.getId(), contentBuffer.toString(),
                AiRequestLogStatusEnum.SUCCESS, null)
        ).doOnError(throwable -> {
            // 不打印请求对象：需求可能是很长的原文
            log.error("[generateMindMap][mindMapId({}) requestId({}) 发生异常]",
                    mindMapDO.getId(), requestId, throwable);
            finishMindMap(requestLog, requestLogAdvisor, finished, mindMapDO.getId(), null, AiRequestLogStatusEnum.FAIL, throwable);
        }).doOnCancel(() -> {
            log.info("[generateMindMap][requestId({}) 取消请求]", requestId);
            finishMindMap(requestLog, requestLogAdvisor, finished, mindMapDO.getId(), null, AiRequestLogStatusEnum.CANCEL, null);
        }).onErrorResume(error -> Flux.just(error(MIND_MAP_GENERATE_FAIL,
                StrUtil.blankToDefault(error.getMessage(), error.getClass().getName()))));
    }

    /**
     * 校验模型：存在、启用，并且是对话模型
     *
     * @param modelId 模型编号
     * @return 模型
     */
    @VisibleForTesting
    AiModelDO validateChatModel(Long modelId) {
        AiModelDO model = modalService.validateModel(modelId);
        if (ObjUtil.notEqual(model.getType(), AiModelTypeEnum.CHAT.getType())) {
            throw exception(MODEL_USE_TYPE_ERROR);
        }
        return model;
    }

    /**
     * 结束思维导图生成：记录请求日志，并更新生成结果与用量
     *
     * 同一请求仅第一次调用生效；两次写入相互独立，失败只记录日志，不影响已返回的生成内容
     */
    private void finishMindMap(AiRequestLogCreateReqDTO requestLog, AiRequestLogAdvisor requestLogAdvisor, AtomicBoolean finished,
                               Long mindMapId, String generatedContent, AiRequestLogStatusEnum status, Throwable error) {
        // 1. 记录请求日志：与 chunk 的用量更新互斥，保证思维导图与日志的用量一致
        AiMindMapDO updateObj;
        synchronized (requestLog) {
            if (!finished.compareAndSet(false, true)) {
                return;
            }
            // 先关闭采集：取消后上游迟到的 chunk 不再写入
            requestLogAdvisor.close();
            requestLog.setStatus(status.getStatus()).setErrorMessage(error != null
                    ? StrUtil.blankToDefault(error.getMessage(), error.getClass().getName()) : null);
            try {
                requestLogService.createRequestLog(requestLog);
            } catch (Exception ex) {
                log.error("[finishMindMap][requestId({}) 记录请求日志失败]", requestLog.getRequestId(), ex);
            }
            updateObj = new AiMindMapDO().setId(mindMapId).setGeneratedContent(generatedContent)
                    .setErrorMessage(requestLog.getErrorMessage())
                    .setInputTokens(requestLog.getInputTokens()).setOutputTokens(requestLog.getOutputTokens()).setTotalTokens(requestLog.getTotalTokens());
            updateObj.setUpdater(StrUtil.toStringOrNull(requestLog.getUserId()));
        }

        // 2. 更新思维导图结果与用量：Flux 异步回调中没有租户上下文，按请求开始时的租户执行
        TenantUtils.execute(requestLog.getTenantId(), () -> {
            try {
                mindMapMapper.updateById(updateObj);
            } catch (Exception ex) {
                log.error("[finishMindMap][mindMapId({}) requestId({}) 更新思维导图结果失败]",
                        mindMapId, requestLog.getRequestId(), ex);
            }
        });
    }

    /**
     * 构建 Prompt：消息列表 + 模型参数
     */
    private Prompt buildPrompt(AiMindMapGenerateReqVO generateReqVO, AiModelDO model, String systemMessage) {
        // 1. 构建 message 列表
        List<Message> chatMessages = buildMessages(generateReqVO, systemMessage);
        // 2. 构建 options 对象
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(model.getPlatform());
        ChatOptions options = AiChatUtils.buildChatOptions(platform, model.getModel(), model.getTemperature(), model.getMaxOutputTokens());
        return new Prompt(chatMessages, options);
    }

    /**
     * 构建消息列表：系统提示词 + 用户输入的原文
     */
    private static List<Message> buildMessages(AiMindMapGenerateReqVO generateReqVO, String systemMessage) {
        List<Message> chatMessages = new ArrayList<>();
        // 1. 角色设定
        if (StrUtil.isNotBlank(systemMessage)) {
            chatMessages.add(new SystemMessage(systemMessage));
        }
        // 2. 用户输入：原文作为 user 消息，不套模板
        chatMessages.add(new UserMessage(generateReqVO.getPrompt()));
        return chatMessages;
    }

    @Override
    public void deleteMindMap(Long id) {
        // 校验存在
        validateMindMapExists(id);
        // 删除
        mindMapMapper.deleteById(id);
    }

    /**
     * 校验思维导图存在
     */
    @VisibleForTesting
    void validateMindMapExists(Long id) {
        if (mindMapMapper.selectById(id) == null) {
            throw exception(MIND_MAP_NOT_EXISTS);
        }
    }

    @Override
    public AiMindMapDO getMindMap(Long id) {
        return mindMapMapper.selectById(id);
    }

    @Override
    public PageResult<AiMindMapDO> getMindMapPage(AiMindMapPageReqVO pageReqVO) {
        return mindMapMapper.selectPage(pageReqVO);
    }

}
