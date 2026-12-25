package cn.iocoder.yudao.module.ai.service.session;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.file.FileNameUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessageAnswerReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessagePageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessageRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessageSendReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessageToolConfirmReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.dal.mysql.session.AiSessionMessageMapper;
import cn.iocoder.yudao.module.ai.enums.agent.AiAgentModeEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolConfirmStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeChunkService;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.safety.AiSensitiveWordConfigService;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionStreamRuntime;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.util.AiA2aUtils;
import cn.iocoder.yudao.module.ai.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import cn.iocoder.yudao.module.ai.util.AiSubAgentUtils;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 会话消息 Service 实现类
 *
 * 流式生成与下发委托 {@link AiSessionStreamRuntime}；本类只负责会话校验与消息落库
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiSessionMessageServiceImpl implements AiSessionMessageService {

    /**
     * 用户拒绝执行时，工具分块的说明
     */
    // TODO @AI：是不是类似这种，要全局枚举？
    static final String TOOL_CONFIRM_REJECTED_ERROR = "用户拒绝执行，工具没有执行";

    @Resource
    private AiSessionMessageMapper sessionMessageMapper;

    @Resource
    private AiSessionService sessionService;
    @Resource
    private AiAgentService agentService;
    @Resource
    private AiKnowledgeChunkService knowledgeChunkService;
    @Resource
    private AiKnowledgeDocumentService knowledgeDocumentService;
    @Resource
    private AiModelService modelService;
    @Resource
    private AiSensitiveWordConfigService sensitiveWordConfigService;

    @Resource
    private AiSessionStreamRuntime sessionStreamRuntime;

    // ========== 我的：发送、续传、停止 ==========

    @Override
    public SseEmitter sendSessionMessageStream(Long userId, AiSessionMessageSendReqVO sendReqVO) {
        try {
            // 1. 校验、落库并投递生成任务
            Long messageId = sendSessionMessage(userId, sendReqVO);
            // 2. 打开 SSE 连接，跟随会话：回复结束后，仍有后台子 Agent、或可能自动续轮时，同一连接继续接收
            return sessionStreamRuntime.openFollow(sendReqVO.getSessionId(), messageId, null);
        } catch (ServiceException e) {
            return sessionStreamRuntime.error(e.getMessage());
        } catch (Exception e) {
            log.warn("[sendSessionMessageStream][用户({}) 会话({}) 提交失败]", userId, sendReqVO.getSessionId(), e);
            return sessionStreamRuntime.error("会话提交失败，请稍后重试");
        }
    }

    @Override
    public Long sendSessionMessage(Long userId, AiSessionMessageSendReqVO sendReqVO) {
        // 1.1 校验会话归属、Agent 对当前用户可用；子 Agent 会话只读
        AiSessionDO session = sessionService.validateSessionMyWritable(userId, sendReqVO.getSessionId());
        AiAgentDO agent = agentService.validateAgentUsable(session.getAgentId(), userId);
        // 1.2 联网搜索需 Agent 开启
        boolean webSearch = Boolean.TRUE.equals(sendReqVO.getWebSearch());
        if (webSearch && !agent.getWebSearchEnabled()) {
            throw exception(SESSION_WEB_SEARCH_DISABLED);
        }
        // 1.3 同一会话同时只生成一条回复：先快速拒绝，并发的发送在 2. 的事务内重新校验
        if (CollUtil.isNotEmpty(getGeneratingAssistantMessageIdList(session.getId()))) {
            throw exception(SESSION_MESSAGE_GENERATING);
        }
        // 1.4 整理附件地址（去空白、去重）
        List<String> attachmentUrls = normalizeAttachmentUrls(sendReqVO.getAttachmentUrls());
        // 1.5 内容安全：按 Agent 选用的敏感词配置处理提问内容，阻断时不落库、不调用模型；替换后的内容用于落库与生成
        String content = sensitiveWordConfigService.filterSensitiveWord(agent, sendReqVO.getContent());

        // 2. 同一事务内落库用户消息（带本轮设置快照）与助手占位
        Long messageId = getSelf().createRoundMessages(session, agent, content, attachmentUrls,
                webSearch, StrUtil.trimToNull(sendReqVO.getReasoningLevel()));

        // 3. 投递生成任务
        try {
            sessionStreamRuntime.submit(messageId, session.getAgentId(), session.getId(), content, attachmentUrls);
        } catch (Exception e) {
            // 仅补偿投递失败；之后打开 SSE 失败不影响已投递的后台任务
            failSubmittedMessage(messageId);
            throw e;
        }
        return messageId;
    }

    /**
     * 整理附件地址：去除首尾空白、空值与重复项，保持原有顺序
     *
     * @param attachmentUrls 附件地址数组
     * @return 整理后的附件地址数组；没有有效地址时返回 null
     */
    private static List<String> normalizeAttachmentUrls(List<String> attachmentUrls) {
        if (CollUtil.isEmpty(attachmentUrls)) {
            return null;
        }
        List<String> result = new ArrayList<>(attachmentUrls.size());
        for (String url : attachmentUrls) {
            String trimmed = StrUtil.trim(url);
            if (StrUtil.isNotEmpty(trimmed) && !result.contains(trimmed)) {
                result.add(trimmed);
            }
        }
        return result.isEmpty() ? null : result;
    }

    /**
     * 投递失败的补偿：把助手占位标记为失败，避免一直停留在生成中
     *
     * 补偿自身失败时只记录日志，不覆盖原始投递异常，之后由结果流丢失检查兜底
     *
     * @param messageId 助手消息编号
     */
    private void failSubmittedMessage(Long messageId) {
        try {
            // Redis 超时不代表任务一定未写入，只更新仍在生成中的占位，避免覆盖 worker 已回填的终态
            failGeneratingAssistantMessage(messageId);
        } catch (Exception e) {
            log.error("[failSubmittedMessage][助手消息({}) 投递失败状态回填失败]", messageId, e);
        }
    }

    /**
     * 开启一轮会话：锁定会话并校验没有生成中的回复 → 首条消息自动生成标题 → 解析本轮模型 → 落库用户消息（完成）与助手占位（生成中）
     *
     * @param session 已校验归属的会话
     * @param agent 已校验可用的 Agent
     * @param content 提问内容
     * @param attachmentUrls 附件地址数组
     * @param webSearch 本轮是否提供联网搜索
     * @param reasoningLevel 本轮思考档位，为空时使用模型默认档位
     * @return 助手消息编号，即结果流标识
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createRoundMessages(AiSessionDO session, AiAgentDO agent, String content, List<String> attachmentUrls,
                                    boolean webSearch, String reasoningLevel) {
        // 1.1 刷新会话活跃时间：更新语句同时取得会话行锁，持有到事务提交，同一会话并发的发送在此串行
        sessionService.touchSession(session.getId());
        // 1.2 重新校验同一会话没有生成中的回复：后到者读到先到者已提交的占位，返回明确错误码
        if (CollUtil.isNotEmpty(getGeneratingAssistantMessageIdList(session.getId()))) {
            throw exception(SESSION_MESSAGE_GENERATING);
        }

        // 2. 首条消息时，使用提问内容作为标题（超长截断）
        if (AiSessionDO.TITLE_DEFAULT.equals(session.getTitle())
                && sessionMessageMapper.selectCountBySessionId(session.getId()) == 0) {
            String title = StrUtil.cleanBlank(content);
            sessionService.updateSessionTitle(session.getId(), title.length() > AiSessionDO.TITLE_MAX_LENGTH
                    ? StrUtil.sub(title, 0, AiSessionDO.TITLE_MAX_LENGTH - 3) + "..." : title);
        }

        // 3. 本轮模型：锁内读取会话当前改选的模型，没有时使用 Agent 的默认供应商与模型；均需开启且为对话模型。
        // 远端 A2A 的 Agent 没有本地模型，会话改选的模型不生效
        AiSessionDO latestSession = ObjUtil.defaultIfNull(sessionService.getSession(session.getId()), session);
        boolean a2a = AiAgentModeEnum.isA2a(agent.getAgentMode());
        AiModelDO model = a2a ? null
                : latestSession.getModelId() != null ? modelService.validateChatModel(null, latestSession.getModelId())
                : modelService.validateChatModel(agent.getProviderId(), agent.getModelId());
        // 本轮模型的平台不接收图片链接时（如 Ollama），在落库前拒绝，事务回滚，不留下本轮消息
        if (!a2a) {
            AiSessionStreamRuntime.validateImageInputSupported(model, attachmentUrls);
        }

        // 4. 用户消息（本轮模型、设置的快照，生成与续接都按它执行） + 助手占位；刷新页面后，前端按生成中的助手消息编号续传
        sessionMessageMapper.insert(new AiSessionMessageDO().setSessionId(session.getId())
                .setRole(AiSessionMessageRoleEnum.USER.getRole()).setParts(AiSessionUtils.buildTextParts(content))
                .setAttachmentUrls(attachmentUrls).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setModelId(a2a ? null : model.getId()).setModel(a2a ? AiA2aUtils.getModelName(agent) : model.getModel())
                .setWebSearch(webSearch).setReasoningLevel(reasoningLevel));
        AiSessionMessageDO assistantMessage = new AiSessionMessageDO().setSessionId(session.getId())
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setParts(new ArrayList<>())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(assistantMessage);
        return assistantMessage.getId();
    }

    @Override
    public SseEmitter resumeSessionMessageStream(Long userId, Long messageId, String lastEventId) {
        try {
            // 1. 校验消息存在、为助手消息，且所属会话归属当前用户
            AiSessionMessageDO message = sessionMessageMapper.selectById(messageId);
            if (message == null || !AiSessionMessageRoleEnum.isAssistant(message.getRole())) {
                throw exception(SESSION_MESSAGE_NOT_EXISTS);
            }
            AiSessionDO session = sessionService.validateSessionMy(userId, message.getSessionId());

            // 2. 校验通过后，从 lastEventId 之后续传结果流，不重新生成。
            // 子 Agent 会话只读：后台子 Agent 可能仍在排队等待 worker，查看时不把结果流不存在判为任务丢失；
            // 超时仍无人执行的，由读取上层消息列表时的卡片查询按超时收尾
            if (session.getParentSessionId() != null) {
                return sessionStreamRuntime.open(messageId, lastEventId, false);
            }
            // 根会话跟随会话：同发送消息。重新进入会话时以最近一条助手消息为起点，它已结束时不重放，直接接着找之后的回复
            return sessionStreamRuntime.openFollow(session.getId(), messageId, lastEventId);
        } catch (ServiceException e) {
            return sessionStreamRuntime.error(e.getMessage());
        } catch (Exception e) {
            log.warn("[resumeSessionMessageStream][用户({}) 消息({}) 续传失败]", userId, messageId, e);
            return sessionStreamRuntime.error("会话续传失败，请稍后重试");
        }
    }

    @Override
    public Long answerSessionMessage(Long userId, AiSessionMessageAnswerReqVO answerReqVO) {
        // 1.1 校验消息存在、为助手消息，且所属会话归属当前用户、Agent 对当前用户可用
        AiSessionMessageDO message = sessionMessageMapper.selectById(answerReqVO.getMessageId());
        if (message == null || !AiSessionMessageRoleEnum.isAssistant(message.getRole())) {
            throw exception(SESSION_MESSAGE_NOT_EXISTS);
        }
        AiSessionDO session = sessionService.validateSessionMyWritable(userId, message.getSessionId());
        // 续接的模型、联网、思考档位由执行时按本轮原提问的快照还原，这里不读取
        AiAgentDO agent = agentService.validateAgentUsable(session.getAgentId(), userId);
        // 1.2 内容安全：自定义回答按 Agent 选用的敏感词配置处理，阻断时不登记回答
        for (AiSessionMessageAnswerReqVO.Answer answer : CollUtil.emptyIfNull(answerReqVO.getAnswers())) {
            if (answer != null && StrUtil.isNotBlank(answer.getText())) {
                answer.setText(sensitiveWordConfigService.filterSensitiveWord(agent, answer.getText()));
            }
        }

        // 2. 同一事务内：登记回答并创建续接占位；已回答过时返回原来的续接占位，不再改写回答
        Long continuationMessageId = getSelf().answerAsk(session, answerReqVO);

        // 3. 续接占位仍在生成中、且还没开始执行时投递（新登记，或投递失败、提交后中断的恢复）；
        // 同一占位重复投递是安全的：执行锁、消息状态与结果流保证只生成一次。
        // 投递失败时不把占位标记为失败：再次提交回答即重投同一占位，用户也可以停止
        AiSessionMessageDO continuation = sessionMessageMapper.selectById(continuationMessageId);
        if (continuation != null && AiSessionMessageStatusEnum.isGenerating(continuation.getStatus())
                && !sessionStreamRuntime.isResultStreamExists(continuationMessageId)) {
            try {
                sessionStreamRuntime.submitContinuation(continuationMessageId, session.getAgentId(), session.getId());
            } catch (Exception e) {
                log.warn("[answerSessionMessage][用户({}) 消息({}) 续接占位({}) 投递失败]", userId,
                        answerReqVO.getMessageId(), continuationMessageId, e);
                throw exception(SESSION_MESSAGE_ANSWER_SUBMIT_FAIL);
            }
        }
        // 4. 返回续接占位编号：前端按它走续传接口接收流式结果
        return continuationMessageId;
    }

    /**
     * 登记提问的回答：锁定会话 → 校验提问待回答 → 校验回答 → 创建续接占位 → 回写提问
     *
     * 1. 只能回答会话中最后一条、已成功结束的助手消息里待回答的提问；已停止、失败的回复不能回答
     * 2. 同一提问已回答时（重复提交、提交后连接中断），不改写，直接返回原来的续接占位
     *
     * @param session     已校验归属的会话
     * @param answerReqVO 回答信息
     * @return 续接占位的助手消息编号，即结果流标识
     */
    @Transactional(rollbackFor = Exception.class)
    public Long answerAsk(AiSessionDO session, AiSessionMessageAnswerReqVO answerReqVO) {
        // 1.1 刷新会话活跃时间并取得会话行锁：与发送消息、其他回答串行
        sessionService.touchSession(session.getId());
        // 1.2 锁内重新读取提问所在的助手消息：须属于该会话、已成功结束
        AiSessionMessageDO message = sessionMessageMapper.selectById(answerReqVO.getMessageId());
        if (message == null || !session.getId().equals(message.getSessionId())
                || !AiSessionMessageRoleEnum.isAssistant(message.getRole())) {
            throw exception(SESSION_MESSAGE_NOT_EXISTS);
        }
        AiSessionMessageDO.Ask ask = AiAskQuestionUtils.getAsk(message.getParts());
        if (ask == null || AiAskQuestionUtils.isConfirm(ask)
                || !AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())
                || !answerReqVO.getToolCallId().equals(ask.getToolCallId())) {
            throw exception(SESSION_MESSAGE_ASK_NOT_PENDING);
        }
        // 1.3 已回答：不改写，返回原来的续接占位，由调用方按需重新投递
        if (AiAskQuestionUtils.isAnswered(ask)) {
            if (ask.getContinuationMessageId() == null) {
                throw exception(SESSION_MESSAGE_ASK_NOT_PENDING);
            }
            return ask.getContinuationMessageId();
        }
        // 1.4 待回答的提问须在会话的最后一条消息里：之后已发送过新消息时，提问已失效
        if (CollUtil.isNotEmpty(sessionMessageMapper.selectNormalListBySessionIdAndIdBetween(
                        session.getId(), message.getId(), Long.MAX_VALUE))) {
            throw exception(SESSION_MESSAGE_ASK_NOT_PENDING);
        }
        // 1.5 同一会话没有生成中的回复
        if (CollUtil.isNotEmpty(getGeneratingAssistantMessageIdList(session.getId()))) {
            throw exception(SESSION_MESSAGE_GENERATING);
        }
        // 1.6 按保存的题目校验回答：每题有回答或明确跳过
        List<AiSessionMessageDO.AskAnswer> answers = validateAskAnswers(ask, answerReqVO.getAnswers());

        // 2. 续接占位：与发送消息的助手占位一致，刷新页面后前端按生成中的助手消息编号续传
        AiSessionMessageDO continuation = new AiSessionMessageDO().setSessionId(session.getId())
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setParts(new ArrayList<>())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(continuation);

        // 3. 回写提问：回答内容（非空即已回答）与续接占位；按原状态条件更新，与其他写入串行
        ask.setAnswers(answers)
                .setAnswerTime(System.currentTimeMillis()).setContinuationMessageId(continuation.getId());
        if (sessionMessageMapper.updateByIdAndStatus(message.getId(), AiSessionMessageStatusEnum.SUCCESS.getStatus(),
                new AiSessionMessageDO().setParts(message.getParts())) == 0) {
            throw exception(SESSION_MESSAGE_ASK_NOT_PENDING);
        }
        return continuation.getId();
    }

    /**
     * 按保存的题目校验用户提交的回答：数量一致；每题明确跳过，或选项须是该题的选项、不重复，单选最多一个，且至少有选项或自定义回答
     *
     * 1. 只校验用户提交的回答；模型给出的题目在 ask_question 登记时已校验，不合法的错误返回给模型
     * 2. 回答会作为原 tool call 的结果回给模型，选项不在题目里时拒绝，前端保留卡片供用户修改后重试；
     *    自定义回答只做去除首尾空白的安全归一，不改写内容
     *
     * @param ask     待回答的提问
     * @param answers 提交的回答
     * @return 整理后的回答（自定义回答去除首尾空白）
     */
    @VisibleForTesting
    static List<AiSessionMessageDO.AskAnswer> validateAskAnswers(AiSessionMessageDO.Ask ask,
                                                                 List<AiSessionMessageAnswerReqVO.Answer> answers) {
        // 1. 回答与题目一一对应
        List<AiSessionMessageDO.AskQuestion> questions = CollUtil.emptyIfNull(ask.getQuestions());
        if (CollUtil.size(answers) != questions.size()) {
            throw exception(SESSION_MESSAGE_ASK_ANSWER_INVALID, "回答数量与问题数量不一致");
        }
        List<AiSessionMessageDO.AskAnswer> result = new ArrayList<>(questions.size());
        for (int i = 0; i < questions.size(); i++) {
            AiSessionMessageDO.AskQuestion question = questions.get(i);
            AiSessionMessageAnswerReqVO.Answer answer = answers.get(i);
            // 2.1 单题不能缺失
            if (answer == null) {
                throw exception(SESSION_MESSAGE_ASK_ANSWER_INVALID, "请回答第 " + (i + 1) + " 个问题");
            }
            // 2.2 明确跳过本题：只记跳过，不保留选项、自定义回答
            if (Boolean.TRUE.equals(answer.getSkipped())) {
                result.add(new AiSessionMessageDO.AskAnswer(null, null, true));
                continue;
            }
            // 2.3 选项：须是该题的选项，且不重复；单选最多一个
            List<String> options = CollUtil.emptyIfNull(answer.getOptions());
            Set<String> labels = convertSet(CollUtil.emptyIfNull(question.getOptions()), AiSessionMessageDO.AskOption::getLabel);
            if (!labels.containsAll(options) || new HashSet<>(options).size() != options.size()) {
                throw exception(SESSION_MESSAGE_ASK_ANSWER_INVALID, "第 " + (i + 1) + " 个问题的选项无效");
            }
            if (!Boolean.TRUE.equals(question.getMultiSelect()) && options.size() > 1) {
                throw exception(SESSION_MESSAGE_ASK_ANSWER_INVALID, "第 " + (i + 1) + " 个问题只能选择一项");
            }
            // 2.4 自定义回答：去除首尾空白；与选项至少有一个；没有明确跳过时不能为空
            String text = StrUtil.trimToNull(answer.getText());
            if (options.isEmpty() && text == null) {
                throw exception(SESSION_MESSAGE_ASK_ANSWER_INVALID, "请回答第 " + (i + 1) + " 个问题");
            }
            // 2.5 整理后的单题回答
            result.add(new AiSessionMessageDO.AskAnswer(new ArrayList<>(options), text, null));
        }
        return result;
    }

    @Override
    public void stopSessionMessageMy(Long userId, Long messageId) {
        // 1.1 校验助手消息存在
        AiSessionMessageDO message = sessionMessageMapper.selectById(messageId);
        if (message == null || !AiSessionMessageRoleEnum.isAssistant(message.getRole())) {
            throw exception(SESSION_MESSAGE_NOT_EXISTS);
        }
        // 1.2 校验消息所属会话属于当前用户；同步子 Agent 只随上层回复停止，后台子 Agent 可以单独停止
        AiSessionDO session = sessionService.validateSessionMy(userId, message.getSessionId());
        if (session.getParentSessionId() != null && session.getNoticeStatus() == null) {
            throw exception(SESSION_SUB_AGENT_READ_ONLY);
        }
        // 1.3 已结束（迟到的停止）：不处理，也不会停掉之后的新一轮
        if (!AiSessionMessageStatusEnum.isGenerating(message.getStatus())) {
            return;
        }

        // 2. 只停止这一条；正在压缩上下文时记下停止，压缩结束后生效
        sessionStreamRuntime.cancelMessage(messageId, true);
    }

    @Override
    public Long confirmSessionMessageTool(Long userId, AiSessionMessageToolConfirmReqVO confirmReqVO) {
        // 1. 校验消息存在、为助手消息，且所属会话归属当前用户、Agent 对当前用户可用
        AiSessionMessageDO message = sessionMessageMapper.selectById(confirmReqVO.getMessageId());
        if (message == null || !AiSessionMessageRoleEnum.isAssistant(message.getRole())) {
            throw exception(SESSION_MESSAGE_NOT_EXISTS);
        }
        AiSessionDO session = sessionService.validateSessionMyWritable(userId, message.getSessionId());
        agentService.validateAgentUsable(session.getAgentId(), userId);

        // 2. 同一事务内：登记决定并创建续接占位；已决定过时返回原来的续接占位，不再改写
        Long continuationMessageId = getSelf().confirmTool(session, confirmReqVO);

        // 3. 续接占位仍在生成中、且还没开始执行时投递；与回答提问一致，同一占位重复投递是安全的
        AiSessionMessageDO continuation = sessionMessageMapper.selectById(continuationMessageId);
        if (continuation != null && AiSessionMessageStatusEnum.isGenerating(continuation.getStatus())
                && !sessionStreamRuntime.isResultStreamExists(continuationMessageId)) {
            try {
                sessionStreamRuntime.submitContinuation(continuationMessageId, session.getAgentId(), session.getId());
            } catch (Exception e) {
                log.warn("[confirmSessionMessageTool][用户({}) 消息({}) 续接占位({}) 投递失败]", userId,
                        confirmReqVO.getMessageId(), continuationMessageId, e);
                throw exception(SESSION_MESSAGE_ANSWER_SUBMIT_FAIL);
            }
        }
        // 4. 返回续接占位编号：前端按它走续传接口接收流式结果
        return continuationMessageId;
    }

    /**
     * 登记工具调用的确认：锁定会话 → 校验待确认 → 创建续接占位 → 回写确认与分块状态
     *
     * @param session      已校验归属的会话
     * @param confirmReqVO 确认信息
     * @return 续接占位的助手消息编号
     */
    @Transactional(rollbackFor = Exception.class)
    public Long confirmTool(AiSessionDO session, AiSessionMessageToolConfirmReqVO confirmReqVO) {
        // 1.1 刷新会话活跃时间并取得会话行锁：与发送消息、回答提问串行
        sessionService.touchSession(session.getId());
        // 1.2 锁内重新读取确认所在的助手消息：须属于该会话、已成功结束，分块上有确认
        AiSessionMessageDO message = sessionMessageMapper.selectById(confirmReqVO.getMessageId());
        if (message == null || !session.getId().equals(message.getSessionId())
                || !AiSessionMessageRoleEnum.isAssistant(message.getRole())) {
            throw exception(SESSION_MESSAGE_NOT_EXISTS);
        }
        AiSessionMessageDO.Part part = AiAskQuestionUtils.getConfirmPart(message.getParts(), confirmReqVO.getPartId());
        if (part == null || !AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())) {
            throw exception(SESSION_MESSAGE_TOOL_CONFIRM_NOT_WAITING);
        }
        AiSessionMessageDO.ToolCall toolCall = part.getToolCall();
        AiSessionMessageDO.Ask ask = toolCall.getAsk();
        // 1.3 已决定：不改写，返回原来的续接占位，由调用方按需重新投递
        if (AiAskQuestionUtils.isAnswered(ask)) {
            if (ask.getContinuationMessageId() == null) {
                throw exception(SESSION_MESSAGE_TOOL_CONFIRM_NOT_WAITING);
            }
            return ask.getContinuationMessageId();
        }
        // 1.4 待确认的工具须在会话的最后一条消息里：之后已发送过新消息时，确认已失效
        if (CollUtil.isNotEmpty(sessionMessageMapper.selectNormalListBySessionIdAndIdBetween(
                session.getId(), message.getId(), Long.MAX_VALUE))) {
            throw exception(SESSION_MESSAGE_TOOL_CONFIRM_NOT_WAITING);
        }
        // 1.5 同一会话没有生成中的回复
        if (CollUtil.isNotEmpty(getGeneratingAssistantMessageIdList(session.getId()))) {
            throw exception(SESSION_MESSAGE_GENERATING);
        }

        // 2. 续接占位：与回答提问的续接一致
        AiSessionMessageDO continuation = new AiSessionMessageDO().setSessionId(session.getId())
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setParts(new ArrayList<>())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(continuation);

        // 3. 回写确认与分块：允许时分块结束为成功，执行过程登记在续接消息里；拒绝时分块结束为失败
        boolean approved = Boolean.TRUE.equals(confirmReqVO.getApproved());
        long now = System.currentTimeMillis();
        ask.setApproved(approved).setAnswerTime(now).setContinuationMessageId(continuation.getId());
        toolCall.setEndTime(now);
        if (approved) {
            toolCall.setConfirmStatus(AiSessionMessageToolConfirmStatusEnum.APPROVED.getStatus())
                    .setStatus(AiSessionMessageToolStatusEnum.SUCCESS.getStatus());
        } else {
            toolCall.setConfirmStatus(AiSessionMessageToolConfirmStatusEnum.REJECTED.getStatus())
                    .setStatus(AiSessionMessageToolStatusEnum.FAIL.getStatus()).setError(TOOL_CONFIRM_REJECTED_ERROR);
        }
        if (sessionMessageMapper.updateByIdAndStatus(message.getId(), AiSessionMessageStatusEnum.SUCCESS.getStatus(),
                new AiSessionMessageDO().setParts(message.getParts())) == 0) {
            throw exception(SESSION_MESSAGE_TOOL_CONFIRM_NOT_WAITING);
        }
        return continuation.getId();
    }

    // ========== 查询 ==========

    @Override
    public AiSessionMessageDO getSessionMessage(Long id) {
        return sessionMessageMapper.selectById(id);
    }

    @Override
    public List<AiSessionMessageDO> getSessionMessageListBySessionId(Long sessionId) {
        return sessionMessageMapper.selectListBySessionId(sessionId);
    }

    @Override
    public PageResult<AiSessionMessageDO> getSessionMessagePage(AiSessionMessagePageReqVO pageReqVO) {
        PageResult<AiSessionMessageDO> pageResult = sessionMessageMapper.selectPage(pageReqVO);
        // 按编号倒序取最新页，页内反转为时间正序
        if (CollUtil.isNotEmpty(pageResult.getList())) {
            Collections.reverse(pageResult.getList());
        }
        return pageResult;
    }

    @Override
    public Map<Long, Long> getSessionMessageCountMap(Collection<Long> sessionIds) {
        Map<Long, Long> result = new HashMap<>();
        if (CollUtil.isEmpty(sessionIds)) {
            return result;
        }
        // 一次分组统计；没有消息的会话补 0
        Map<Long, Long> countMap = sessionMessageMapper.selectCountMapBySessionIds(sessionIds);
        sessionIds.forEach(sessionId -> result.put(sessionId, countMap.getOrDefault(sessionId, 0L)));
        return result;
    }

    @Override
    public List<AiSessionMessageRespVO> buildSessionMessageRespList(List<AiSessionMessageDO> messages) {
        // 0. 补齐 call_agent 分块中子会话的状态与 Token
        fillSubAgentList(messages);
        // 1. 批量查询引用的知识库分块与文档
        Set<Long> chunkIds = new HashSet<>();
        messages.forEach(message -> CollUtil.addAll(chunkIds, message.getChunkIds()));
        Map<Long, AiKnowledgeChunkDO> chunkMap = chunkIds.isEmpty() ? Collections.emptyMap()
                : knowledgeChunkService.getKnowledgeChunkMap(chunkIds);
        Map<Long, AiKnowledgeDocumentDO> documentMap = chunkMap.isEmpty() ? Collections.emptyMap()
                : knowledgeDocumentService.getKnowledgeDocumentMap(convertSet(chunkMap.values(), AiKnowledgeChunkDO::getDocumentId));
        // 2. 拼接响应
        Map<Long, AiSessionMessageDO> messageMap = convertMap(messages, AiSessionMessageDO::getId);
        return BeanUtils.toBean(messages, AiSessionMessageRespVO.class, respVO -> {
            AiSessionMessageDO message = messageMap.get(respVO.getId());
            respVO.setAttachments(buildAttachments(message.getAttachmentUrls()));
            // 仅供服务端续接回放的 Responses 输出项（含加密 reasoning）不下发
            respVO.setParts(AiAskQuestionUtils.removeResponsesItems(message.getParts()));
            if (CollUtil.isEmpty(message.getChunkIds())) {
                return;
            }
            List<AiToolContext.ChunkRef> chunks = new ArrayList<>();
            for (Long chunkId : message.getChunkIds()) {
                AiKnowledgeChunkDO chunk = chunkMap.get(chunkId);
                if (chunk == null) {
                    continue;
                }
                AiKnowledgeDocumentDO document = documentMap.get(chunk.getDocumentId());
                chunks.add(new AiToolContext.ChunkRef(chunk.getId(), chunk.getKnowledgeId(), chunk.getDocumentId(),
                        document != null ? document.getName() : null, chunk.getContent(), null));
            }
            respVO.setChunks(chunks);
        });
    }

    /**
     * 附件展示：文件名 + 访问地址
     */
    private List<AiSessionMessageRespVO.Attachment> buildAttachments(List<String> attachmentUrls) {
        if (CollUtil.isEmpty(attachmentUrls)) {
            return null;
        }
        return convertList(attachmentUrls, url -> new AiSessionMessageRespVO.Attachment()
                .setName(FileNameUtil.getName(HttpUtils.removeUrlPathQueryAndFragment(url)))
                .setUrl(url));
    }

    /**
     * 补齐 call_agent 分块中子会话的状态与 Token：子会话仍在生成中、但已超时且无人执行时，按中断收尾
     *
     * @param messages 消息列表
     */
    private void fillSubAgentList(List<AiSessionMessageDO> messages) {
        // 1. 收集 call_agent 分块中的子会话
        List<AiSessionMessageDO.SubAgent> subAgents = new ArrayList<>();
        messages.forEach(message -> CollUtil.emptyIfNull(message.getParts()).forEach(part -> {
            if (part.getToolCall() != null && part.getToolCall().getSubAgent() != null
                    && part.getToolCall().getSubAgent().getMessageId() != null) {
                subAgents.add(part.getToolCall().getSubAgent());
            }
        }));
        if (subAgents.isEmpty()) {
            return;
        }
        // 2. 查询子会话的 assistant 消息：仍在生成中、但已超时且无人执行的，按中断收尾后重新读取
        Map<Long, AiSessionMessageDO> childMessageMap = convertMap(sessionMessageMapper.selectByIds(
                convertSet(subAgents, AiSessionMessageDO.SubAgent::getMessageId)), AiSessionMessageDO::getId);
        for (AiSessionMessageDO message : new ArrayList<>(childMessageMap.values())) {
            if (!AiSessionMessageStatusEnum.isGenerating(message.getStatus())) {
                continue;
            }
            try {
                if (sessionStreamRuntime.failStaleMessage(message)) {
                    childMessageMap.put(message.getId(), sessionMessageMapper.selectById(message.getId()));
                }
            } catch (Exception e) {
                log.warn("[fillSubAgentList][子会话消息({}) 超时收尾失败]", message.getId(), e);
            }
        }
        // 3. 补齐状态与 Token
        subAgents.forEach(subAgent -> {
            AiSessionMessageDO childMessage = childMessageMap.get(subAgent.getMessageId());
            if (childMessage != null) {
                subAgent.setStatus(childMessage.getStatus()).setTotalTokens(childMessage.getTotalTokens());
            }
        });
    }

    // ========== 内部：生成 worker 使用 ==========

    @Override
    public List<AiSessionMessageDO> getNormalSessionMessageList(Long sessionId, Long minId, Long maxId) {
        return sessionMessageMapper.selectNormalListBySessionIdAndIdBetween(sessionId, minId, maxId);
    }

    @Override
    public AiSessionMessageDO getLastUserSessionMessage(Long sessionId, Long messageId) {
        return sessionMessageMapper.selectLastUserBySessionIdAndIdLt(sessionId, messageId);
    }

    @Override
    public AiSessionMessageDO getLatestCompactSummaryMessage(Long sessionId) {
        return sessionMessageMapper.selectLatestCompactSummaryBySessionId(sessionId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiSessionMessageDO createCompactSummaryMessage(Long assistantMessageId, AiSessionMessageDO summary, Runnable executionChecker) {
        // 1.1 锁定会话：与发送消息取同一把行锁，同一会话的发送与摘要追加在此串行；会话已删除时放弃
        Long sessionId = summary.getSessionId();
        if (!sessionService.lockSession(sessionId)) {
            return null;
        }
        // 1.2 锁定本轮助手消息，并确认仍在生成中：已被停止、接管或判定丢失时放弃，失去执行权的旧 worker 不再落摘要。
        // 用条件更新而不是普通读取：普通读取可能读到事务快照里的旧状态，也挡不住随后写入的终态；
        // 条件更新取得行锁，终态写入（同样是「仍在生成中」的条件更新）要等本事务提交之后才能执行。
        // 加锁顺序固定为「会话 → 消息」，与删除会话一致
        if (sessionMessageMapper.updateForLockByIdAndSessionIdAndStatus(assistantMessageId, sessionId,
                AiSessionMessageStatusEnum.GENERATING.getStatus()) == 0) {
            return null;
        }
        // 1.3 同一请求编号已落库（例如提交结果未知后的重试）：直接复用
        AiSessionMessageDO existing = sessionMessageMapper.selectCompactSummaryBySessionIdAndRequestId(sessionId, summary.getRequestId());
        if (existing != null) {
            return existing;
        }

        // 2.1 重查最新摘要：与生成本摘要时的基线不一致，说明其他执行方已落下新的摘要
        AiSessionMessageDO.Compaction compaction = AiSessionUtils.getCompaction(summary.getParts());
        AiSessionMessageDO latest = sessionMessageMapper.selectLatestCompactSummaryBySessionId(sessionId);
        AiSessionMessageDO.Compaction latestCompaction = latest != null ? AiSessionUtils.getCompaction(latest.getParts()) : null;
        long latestSummaryId = latest != null ? latest.getId() : 0L;
        long latestCovered = latestCompaction != null && latestCompaction.getCoveredThroughMessageId() != null
                ? latestCompaction.getCoveredThroughMessageId() : 0L;
        if (compaction == null || compaction.getCoveredThroughMessageId() == null) {
            return null;
        }
        if (latestSummaryId != ObjUtil.defaultIfNull(compaction.getBaseSummaryMessageId(), 0L)) {
            // 已有摘要的覆盖范围不小于本次时复用，否则放弃
            return latest != null && latestCovered >= compaction.getCoveredThroughMessageId() ? latest : null;
        }
        // 2.2 覆盖边界必须前进
        if (compaction.getCoveredThroughMessageId() <= latestCovered) {
            return null;
        }

        // 3.1 校验执行权：两把行锁都已取得（等锁期间执行权可能已失效），紧挨着插入；失去执行权时抛出异常、事务回滚
        executionChecker.run();
        // 3.2 追加摘要消息：只落成功的摘要，之后不再修改
        sessionMessageMapper.insert(summary);
        return summary;
    }

    @Override
    public AiSessionMessageDO getCompactSummaryMessageByRequestId(Long sessionId, String requestId) {
        return sessionMessageMapper.selectCompactSummaryBySessionIdAndRequestId(sessionId, requestId);
    }

    @Override
    public List<Long> getGeneratingAssistantMessageIdList(Long sessionId) {
        return sessionMessageMapper.selectIdListBySessionIdAndRoleAndStatus(sessionId,
                AiSessionMessageRoleEnum.ASSISTANT.getRole(), AiSessionMessageStatusEnum.GENERATING.getStatus());
    }

    @Override
    public AiSessionMessageDO getNextAssistantMessage(Long sessionId, Long id) {
        return sessionMessageMapper.selectFirstBySessionIdAndRoleAndIdGt(sessionId,
                AiSessionMessageRoleEnum.ASSISTANT.getRole(), id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateGeneratingAssistantMessage(AiSessionMessageDO updateObj) {
        // 1. 整份写入分块时：先锁定消息，与读取后台子 Agent 通知串行，合入读取时已落库的通知，避免被缓冲或结果流的分块覆盖
        if (updateObj.getParts() != null) {
            AiSessionMessageDO current = CollUtil.getFirst(sessionMessageMapper.selectListForUpdate(
                    AiSessionMessageDO::getId, Collections.singletonList(updateObj.getId())));
            if (current == null || !AiSessionMessageStatusEnum.isGenerating(current.getStatus())) {
                return false;
            }
            updateObj.setParts(AiSubAgentUtils.mergeNoticeParts(current.getParts(), updateObj.getParts()));
        }
        // 2. 仅当仍是生成中时回填，避免覆盖其他执行方已写入的终态
        if (sessionMessageMapper.updateByIdAndStatus(updateObj.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus(),
                updateObj) == 0) {
            return false;
        }
        // 写入终态之后：后台子 Agent 的结果回到根会话时，根会话空闲则自动续轮
        sessionService.handleAssistantMessageFinished(updateObj.getId());
        return true;
    }

    @Override
    public boolean failGeneratingAssistantMessage(Long id) {
        // 调用方只传已定位到的助手消息编号；仅当仍是生成中时更新，避免覆盖其他执行方已回填的终态
        if (sessionMessageMapper.updateByIdAndStatus(id, AiSessionMessageStatusEnum.GENERATING.getStatus(),
                new AiSessionMessageDO().setStatus(AiSessionMessageStatusEnum.FAILED.getStatus())) == 0) {
            return false;
        }
        sessionService.handleAssistantMessageFinished(id);
        return true;
    }

    // ========== 内部：子 Agent 使用 ==========

    @Override
    public Long createSessionMessage(AiSessionMessageDO message) {
        sessionMessageMapper.insert(message);
        return message.getId();
    }

    @Override
    public List<AiSessionMessageDO> getAssistantMessageListBySessionIds(Collection<Long> sessionIds) {
        if (CollUtil.isEmpty(sessionIds)) {
            return Collections.emptyList();
        }
        return sessionMessageMapper.selectListBySessionIdsAndRole(sessionIds, AiSessionMessageRoleEnum.ASSISTANT.getRole());
    }

    @Override
    public AiSessionMessageDO lockGeneratingAssistantMessage(Long id, Long sessionId) {
        AiSessionMessageDO message = CollUtil.getFirst(sessionMessageMapper.selectListForUpdate(
                AiSessionMessageDO::getId, Collections.singletonList(id)));
        if (message == null || ObjUtil.notEqual(message.getSessionId(), sessionId)
                || !AiSessionMessageStatusEnum.isGenerating(message.getStatus())) {
            return null;
        }
        return message;
    }

    @Override
    public void updateGeneratingAssistantMessageParts(Long id, List<AiSessionMessageDO.Part> parts) {
        sessionMessageMapper.updateByIdAndStatus(id, AiSessionMessageStatusEnum.GENERATING.getStatus(),
                new AiSessionMessageDO().setParts(parts));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiSessionMessageDO.Ask claimApprovedToolCall(Long confirmMessageId, Long continuationMessageId, Long sessionId,
                                                        String toolCallId, Runnable executionChecker) {
        // 1.1 锁定续接占位，并确认仍在生成中：已被停止、接管收尾、判定丢失时放弃。加锁顺序固定为「续接占位 → 确认消息」
        if (sessionMessageMapper.updateForLockByIdAndSessionIdAndStatus(continuationMessageId, sessionId,
                AiSessionMessageStatusEnum.GENERATING.getStatus()) == 0) {
            return null;
        }
        // 1.2 锁定确认所在的消息并重读：须属于该会话、已成功结束；确认已允许、续接占位是本条、原 tool call 一致、还没被认领
        AiSessionMessageDO message = lockSuccessAssistantMessage(confirmMessageId, sessionId);
        AiSessionMessageDO.Ask ask = message != null ? AiAskQuestionUtils.getAsk(message.getParts()) : null;
        if (!AiAskQuestionUtils.isConfirm(ask) || !Boolean.TRUE.equals(ask.getApproved())
                || ObjUtil.notEqual(ask.getContinuationMessageId(), continuationMessageId)
                || ObjUtil.notEqual(ask.getToolCallId(), toolCallId) || ask.getExecuteTime() != null) {
            return null;
        }

        // 2. 校验执行权：两把行锁都已取得（等锁期间执行权可能已失效），紧挨着登记；失去执行权时抛出异常、事务回滚
        executionChecker.run();
        // 3. 登记开始执行：提交之后才执行工具，之后的重复投递、接管都认领不到，没有结果的按「结果未知」回放
        ask.setExecuteTime(System.currentTimeMillis());
        if (sessionMessageMapper.updateByIdAndStatus(message.getId(), AiSessionMessageStatusEnum.SUCCESS.getStatus(),
                new AiSessionMessageDO().setParts(message.getParts())) == 0) {
            return null;
        }
        return ask;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateApprovedToolCallResult(Long confirmMessageId, String toolCallId, Long executeTime, String result,
                                                Runnable executionChecker) {
        // 1. 锁定确认所在的消息并重读：只写回这次认领登记的、还没有结果的确认
        AiSessionMessageDO message = lockSuccessAssistantMessage(confirmMessageId, null);
        AiSessionMessageDO.Ask ask = message != null ? AiAskQuestionUtils.getAsk(message.getParts()) : null;
        if (!AiAskQuestionUtils.isConfirm(ask) || ObjUtil.notEqual(ask.getToolCallId(), toolCallId)
                || executeTime == null || ObjUtil.notEqual(ask.getExecuteTime(), executeTime) || ask.getResult() != null) {
            return false;
        }

        // 2. 校验执行权：失去执行权的旧执行方不写入，按「结果未知」回放
        executionChecker.run();

        // 3. 写入结果：续接与之后的历史回放都按它还原，不重复执行
        ask.setResult(result);
        return sessionMessageMapper.updateByIdAndStatus(message.getId(), AiSessionMessageStatusEnum.SUCCESS.getStatus(),
                new AiSessionMessageDO().setParts(message.getParts())) > 0;
    }

    /**
     * 锁定已成功结束的助手消息，持有到事务提交：锁定读取，读到最新提交的数据
     *
     * @param id        助手消息编号
     * @param sessionId 会话编号；为空时不校验
     * @return 助手消息；不存在、不属于该会话、不是助手消息、不是成功状态时返回 null
     */
    private AiSessionMessageDO lockSuccessAssistantMessage(Long id, Long sessionId) {
        AiSessionMessageDO message = CollUtil.getFirst(sessionMessageMapper.selectListForUpdate(
                AiSessionMessageDO::getId, Collections.singletonList(id)));
        if (message == null || (sessionId != null && ObjUtil.notEqual(message.getSessionId(), sessionId))
                || !AiSessionMessageRoleEnum.isAssistant(message.getRole())
                || !AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())) {
            return null;
        }
        return message;
    }

    // ========== 内部：长期记忆归档使用 ==========

    @Override
    public AiSessionMessageDO getFirstSessionMessageBySessionIdsAndStatusAndIdGt(Collection<Long> sessionIds, Integer status, Long id) {
        if (CollUtil.isEmpty(sessionIds)) {
            return null;
        }
        return sessionMessageMapper.selectFirstBySessionIdsAndStatusAndIdGt(sessionIds, status, id);
    }

    @Override
    public List<AiSessionMessageDO> getSessionMessageListBySessionIdsAndStatusAndIdBetween(Collection<Long> sessionIds, Integer status,
                                                                                           Long minId, Long maxId, Integer limit) {
        if (CollUtil.isEmpty(sessionIds)) {
            return Collections.emptyList();
        }
        return sessionMessageMapper.selectListBySessionIdsAndStatusAndIdBetween(sessionIds, status, minId, maxId, limit);
    }

    @Override
    public Long getMaxSessionMessageId(Collection<Long> sessionIds, Integer status) {
        if (CollUtil.isEmpty(sessionIds)) {
            return null;
        }
        return sessionMessageMapper.selectMaxIdBySessionIdsAndStatus(sessionIds, status);
    }

    // ========== 内部：会话删除使用 ==========

    @Override
    public void cancelSessionMessageGeneration(Collection<Long> sessionIds) {
        if (CollUtil.isEmpty(sessionIds)) {
            return;
        }
        // 取消失败不吞掉：停止没有立即落地时不能继续删除，否则会话已删、后台还在继续执行。
        // 正在整理上下文时不接受延后生效的停止，直接拒绝，等这一轮结束后再删。
        // 生成中的助手消息按会话顺序锁定读取：调用方已锁定会话树，锁定读取读到最新提交的数据，
        // 不会漏掉锁定会话树之前、子会话刚创建的回复；再按编号逐条停止
        for (Long sessionId : sessionIds) {
            sessionMessageMapper.selectIdListBySessionIdAndRoleAndStatusForUpdate(sessionId,
                    AiSessionMessageRoleEnum.ASSISTANT.getRole(), AiSessionMessageStatusEnum.GENERATING.getStatus())
                    .forEach(messageId -> sessionStreamRuntime.cancelMessage(messageId, false));
        }
    }

    @Override
    public void deleteSessionMessageListBySessionIds(Collection<Long> sessionIds) {
        if (CollUtil.isEmpty(sessionIds)) {
            return;
        }
        sessionMessageMapper.deleteListBySessionIds(sessionIds);
    }

    /**
     * 获得自身的代理对象，解决 AOP 生效问题
     */
    private AiSessionMessageServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
