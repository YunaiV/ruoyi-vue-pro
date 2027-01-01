package cn.iocoder.yudao.module.ai.service.memory;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.memory.AiAgentMemoryDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai.service.requestlog.advisor.AiRequestLogAdvisor;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import com.google.common.collect.ImmutableList;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;

import java.util.List;

// TODO @AI：是不是应该放到 tool 包 噢？
/**
 * AI 长期记忆工具
 *
 * 1. {@link #loadMemory}：读取用户在 Agent 下的记忆
 * 2. {@link #mergePrompt}：把记忆追加到系统指令，供对话注入
 * 3. {@link #generate}：以「历史记忆 + 最新对话」为输入，经模型按固定维度生成最新记忆
 *
 * 记忆的持久化由归档 {@link AiAgentMemoryService#archiveMemory()} 完成
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiMemoryTool {

    /**
     * 记忆维度小节标题
     */
    private static final List<String> MEMORY_SECTIONS = ImmutableList.of("用户画像", "偏好习惯", "关键事实", "目标与意图", "近期进展");

    /**
     * 记忆维度与生成约束（系统指令，{maxLength} 为长度上限占位符）
     */
    private static final String MEMORY_SYSTEM_PROMPT = "你是长期记忆归档助手。请基于【历史记忆】与【最新对话】，按下列维度抽取并更新用户长期记忆。\n"
            + "\n"
            + "输出格式（务必严格遵守）：\n"
            + "1. 只输出 Markdown 记忆正文，不要任何解释、前言或代码块围栏；\n"
            + "2. 每个维度标题独占一行，形如“## 维度名”（井号后有且仅有一个空格）；\n"
            + "3. 每个要点独占一行，以“- ”开头；\n"
            + "4. 标题与要点之间、要点与要点之间都必须换行，禁止把标题与内容写在同一行；\n"
            + "5. 不同维度之间空一行。\n"
            + "\n"
            + "维度（无内容的维度整节省略）：\n"
            + "## 用户画像\n"
            + "- 用户的身份、称呼、职业、所在地等基本画像\n"
            + "## 偏好习惯\n"
            + "- 用户的沟通偏好、回答风格、常用语言与工具等\n"
            + "## 关键事实\n"
            + "- 用户明确告知、需要长期记住的事实性信息\n"
            + "## 目标与意图\n"
            + "- 用户的核心诉求、长期目标与待办事项\n"
            + "## 近期进展\n"
            + "- 最近对话中已推进的事项、结论与下一步\n"
            + "\n"
            + "要求：合并历史记忆与新对话信息，删除重复与已过时内容，保持精炼；总长度不超过 {maxLength} 字。";

    /**
     * 系统指令中长度上限的占位符
     */
    private static final String PLACEHOLDER_MAX_LENGTH = "{maxLength}";

    /**
     * 合并进系统指令时，记忆正文前的引导语
     */
    private static final String MEMORY_PROMPT_PREFIX = "\n\n以下是该用户的历史长期记忆（Markdown），请在回答时结合这些信息；"
            + "若与用户当前表述冲突，以当前表述为准：\n";

    @Resource
    private AiAgentMemoryService memoryService;
    @Resource
    private AiModelService modelService;
    @Resource
    private AiRequestLogService requestLogService;

    /**
     * 读取用户在 Agent 下的长期记忆
     *
     * @param agentId Agent 编号
     * @param userId  用户编号
     * @return 记忆正文；不存在时返回 null
     */
    public String loadMemory(Long agentId, Long userId) {
        if (agentId == null || userId == null) {
            return null;
        }
        AiAgentMemoryDO memory = memoryService.getMemoryByAgentIdAndUserId(agentId, userId);
        return memory != null ? memory.getContent() : null;
    }

    /**
     * 把长期记忆合并进系统指令；记忆为空时原样返回
     *
     * @param basePrompt 系统指令
     * @param memory     记忆正文
     * @return 合并后的系统指令
     */
    public String mergePrompt(String basePrompt, String memory) {
        String prompt = StrUtil.nullToEmpty(basePrompt);
        if (StrUtil.isBlank(memory)) {
            return prompt;
        }
        return prompt + MEMORY_PROMPT_PREFIX + memory.trim();
    }

    /**
     * 经模型生成最新记忆：不装配历史、工具、RAG，也不注入已有记忆
     *
     * @param agent       记忆所属 Agent，使用其对话模型
     * @param userId      记忆所属用户，用于请求日志
     * @param oldMemory   历史记忆，可为空
     * @param newMessages 自上次归档以来的新消息，按编号升序
     * @param maxLength   记忆长度上限（字符）
     * @return 最新记忆；模型无输出时返回空
     */
    public String generate(AiAgentDO agent, Long userId, String oldMemory, List<AiSessionMessageDO> newMessages, int maxLength) {
        // 1. 校验对话模型：模型须属于 Agent 的默认供应商
        AiModelDO model = modelService.validateChatModel(agent.getProviderId(), agent.getModelId());
        ChatModel chatModel = modelService.getChatModel(model.getId());

        // 2. 单轮会话，聚合为完整文本；不装配历史、工具，也不开启思考
        int limit = maxLength > 0 ? maxLength : YudaoAiProperties.Memory.DEFAULT_MAX_LENGTH;
        String systemPrompt = MEMORY_SYSTEM_PROMPT.replace(PLACEHOLDER_MAX_LENGTH, String.valueOf(limit));
        List<Message> messages = ImmutableList.of(new SystemMessage(systemPrompt),
                new UserMessage(buildUserPrompt(oldMemory, newMessages)));
        Prompt prompt = new Prompt(messages, AiChatUtils.buildChatOptions(AiPlatformEnum.validatePlatform(model.getPlatform()),
                model.getModel(), model.getTemperature(), model.getMaxOutputTokens()));
        // 一次生成写一行请求日志：业务类型为长期记忆，记录 Agent 维度，不关联会话
        AiRequestLogCreateReqDTO requestLog = requestLogService.buildCreateReqDTO(IdUtil.fastSimpleUUID(), userId,
                AiRequestLogBizTypeEnum.MEMORY, agent.getId(), model).setAgentId(agent.getId());
        String content;
        // 用量由同一请求的采集 Advisor 按每一轮模型调用记录；离开 try 时先关闭采集，再由 finally 异步记录请求日志
        try (AiRequestLogAdvisor requestLogAdvisor = new AiRequestLogAdvisor(requestLogService, requestLog)) {
            ChatResponse response = ChatClient.create(chatModel).prompt(prompt).advisors(requestLogAdvisor).call().chatResponse();
            content = AiChatUtils.getChatResponseContent(response);
            requestLog.setStatus(AiRequestLogStatusEnum.SUCCESS.getStatus());
        } catch (RuntimeException e) {
            requestLog.setStatus(AiRequestLogStatusEnum.FAIL.getStatus())
                    .setErrorMessage(StrUtil.maxLength(StrUtil.blankToDefault(e.getMessage(), e.getClass().getName()), 2000));
            throw e;
        } finally {
            createRequestLogAsync(requestLog);
        }

        // 3. 规范化格式并截断：自动归档生成的记忆按上限截断（只用于模型输出，不影响用户编辑口径，用户编辑超长会被拒绝）
        return AiCommonUtils.limitLength(AiCommonUtils.normalizeMemoryMarkdown(content, MEMORY_SECTIONS), limit);
    }

    /**
     * 异步记录请求日志：写入失败由请求日志服务在后台记录
     *
     * 租户、用户取自请求日志的创建快照，独立于归档线程的上下文
     */
    private void createRequestLogAsync(AiRequestLogCreateReqDTO requestLog) {
        try {
            requestLogService.createRequestLogAsync(requestLog);
        } catch (TaskRejectedException e) {
            log.error("[createRequestLogAsync][requestId({}) 请求日志任务被拒绝]", requestLog.getRequestId(), e);
        }
    }

    /**
     * 组装归档的用户提示：历史记忆 + 最新对话
     */
    private static String buildUserPrompt(String oldMemory, List<AiSessionMessageDO> newMessages) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("【历史记忆】\n");
        prompt.append(StrUtil.isBlank(oldMemory) ? "（暂无）" : oldMemory.trim()).append("\n\n");
        prompt.append("【最新对话】\n");
        if (CollUtil.isNotEmpty(newMessages)) {
            for (AiSessionMessageDO message : newMessages) {
                String role = AiSessionMessageRoleEnum.isAssistant(message.getRole()) ? "助手" : "用户";
                prompt.append(role).append("：").append(AiSessionUtils.getText(message.getParts())).append("\n");
            }
        }
        return prompt.toString();
    }

}
