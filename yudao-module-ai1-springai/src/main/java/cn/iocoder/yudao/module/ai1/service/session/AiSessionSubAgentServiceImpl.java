package cn.iocoder.yudao.module.ai1.service.session;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.session.AiSessionMessageMapper;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionNoticeStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionStreamRuntime;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import cn.iocoder.yudao.module.ai1.util.AiSubAgentUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

/**
 * AI 子 Agent 会话 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Slf4j
public class AiSessionSubAgentServiceImpl implements AiSessionSubAgentService {

    @Resource
    private AiSessionMapper sessionMapper;
    @Resource
    private AiSessionMessageMapper sessionMessageMapper;

    @Resource
    private AiSessionService sessionService;
    @Resource
    private AiAgentService agentService;
    @Resource
    private AiModelService modelService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiSessionStreamRuntime sessionStreamRuntime;

    @Resource
    private YudaoAiProperties aiProperties;

    @Override
    public Chain getChain(AiSessionDO session) {
        // 沿父会话逐层向上；超出最大深度仍未到根，说明链路异常，按已达上限处理（不再提供 call_agent）
        int maxDepth = aiProperties.getSession().getSubAgent().getMaxDepth();
        int depth = 0;
        AiSessionDO current = session;
        while (current.getParentSessionId() != null && depth <= maxDepth) {
            AiSessionDO parent = sessionMapper.selectById(current.getParentSessionId());
            if (parent == null) {
                break;
            }
            current = parent;
            depth++;
        }
        return new Chain(current.getParentSessionId() == null ? depth : maxDepth, current.getId());
    }

    // ========== 创建 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiSessionMessageDO createSubAgentSession(AiToolContext parent, String toolCallId, AiAgentDO agent,
                                                    String description, String prompt, boolean background) {
        // 1.1 锁定父会话：与删除会话取同一把行锁，已删除时放弃
        if (!sessionService.lockSession(parent.getSessionId())) {
            throw new IllegalStateException("上层会话已删除");
        }
        // 1.2 锁定发起调用的 assistant 消息，并确认仍在生成中：已停止、结束的回复不再创建子会话。加锁顺序为「会话 → 消息」，与删除会话一致
        if (sessionMessageMapper.updateForLockByIdAndSessionIdAndStatus(parent.getMessageId(), parent.getSessionId(),
                AiSessionMessageStatusEnum.GENERATING.getStatus()) == 0) {
            throw new IllegalStateException("上层回复已结束");
        }
        // 1.3 子 Agent 的默认模型：需开启且为对话模型
        AiModelDO model = modelService.validateChatModel(agent.getProviderId(), agent.getModelId());

        // 2. 子会话：只读，属于同一用户；后台执行时等待通知，同步执行的结果就是原工具结果
        AiSessionDO session = new AiSessionDO().setAgentId(agent.getId()).setUserId(parent.getUserId())
                .setTitle(StrUtil.maxLength(StrUtil.cleanBlank(description), AiSessionDO.TITLE_MAX_LENGTH - 3))
                .setPinned(false).setWebSearch(parent.isWebSearch() && Boolean.TRUE.equals(agent.getWebSearchEnabled()))
                .setParentSessionId(parent.getSessionId()).setParentMessageId(parent.getMessageId())
                .setParentToolCallId(toolCallId)
                .setNoticeStatus(background ? AiSessionNoticeStatusEnum.PENDING.getStatus() : null);
        sessionMapper.insert(session);

        // 3. 提问（本轮设置的快照）+ assistant 占位：与普通会话一致，生成、续传、停止都按 assistant 消息编号
        sessionMessageMapper.insert(new AiSessionMessageDO().setSessionId(session.getId())
                .setRole(AiSessionMessageRoleEnum.USER.getRole()).setParts(AiSessionUtils.buildTextParts(prompt))
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setModelId(model.getId()).setModel(model.getModel()).setWebSearch(session.getWebSearch()));
        AiSessionMessageDO assistantMessage = new AiSessionMessageDO().setSessionId(session.getId())
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setParts(new ArrayList<>())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(assistantMessage);
        return assistantMessage;
    }

    // ========== 通知 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<AiSessionMessageDO.Notice> consumeNotices(Long sessionId, Long messageId) {
        // 1.1 快速判断：没有待通知的后台子会话时不加锁
        if (CollUtil.isEmpty(sessionMapper.selectListByParentSessionIdAndNoticeStatus(sessionId,
                AiSessionNoticeStatusEnum.PENDING.getStatus()))) {
            return Collections.emptyList();
        }
        // 1.2 锁定会话、再锁定读取通知的 assistant 消息，加锁顺序与创建子会话、删除会话一致：
        // 与回填终态串行，回复已结束时不再读取，结果保留到之后的轮次
        if (!sessionService.lockSession(sessionId)) {
            return Collections.emptyList();
        }
        AiSessionMessageDO message = CollUtil.getFirst(sessionMessageMapper.selectListForUpdate(
                AiSessionMessageDO::getId, Collections.singletonList(messageId)));
        if (message == null || ObjUtil.notEqual(message.getSessionId(), sessionId)
                || !AiSessionMessageStatusEnum.isGenerating(message.getStatus())) {
            return Collections.emptyList();
        }
        // 1.3 锁内重新查询待通知的后台子会话，及其 assistant 消息
        List<AiSessionDO> children = sessionMapper.selectListByParentSessionIdAndNoticeStatus(sessionId,
                AiSessionNoticeStatusEnum.PENDING.getStatus());
        if (CollUtil.isEmpty(children)) {
            return Collections.emptyList();
        }
        Map<Long, AiSessionMessageDO> messageMap = convertMap(sessionMessageMapper.selectListBySessionIdsAndRole(
                convertSet(children, AiSessionDO::getId), AiSessionMessageRoleEnum.ASSISTANT.getRole()),
                AiSessionMessageDO::getSessionId);
        Map<Long, AiAgentDO> agentMap = convertMap(agentService.getAgentList(convertSet(children, AiSessionDO::getAgentId)),
                AiAgentDO::getId);

        // 2. 只读取已结束的：按条件更新为已通知，并发读取时只有一方更新成功
        int maxLength = aiProperties.getSession().getSubAgent().getResultMaxLength();
        List<AiSessionMessageDO.Notice> notices = new ArrayList<>();
        for (AiSessionDO child : children) {
            AiSessionMessageDO childMessage = messageMap.get(child.getId());
            if (childMessage == null || AiSessionMessageStatusEnum.isGenerating(childMessage.getStatus())) {
                continue;
            }
            if (sessionMapper.updateNoticeStatusByIdAndNoticeStatus(child.getId(), AiSessionNoticeStatusEnum.PENDING.getStatus(),
                    AiSessionNoticeStatusEnum.NOTIFIED.getStatus()) == 0) {
                continue;
            }
            AiAgentDO agent = agentMap.get(child.getAgentId());
            notices.add(new AiSessionMessageDO.Notice().setSessionId(child.getId()).setMessageId(childMessage.getId())
                    .setToolCallId(child.getParentToolCallId()).setAgentId(child.getAgentId())
                    .setAgentName(agent != null ? agent.getName() : null).setDescription(child.getTitle())
                    .setStatus(childMessage.getStatus()).setText(AiSubAgentUtils.buildResultText(childMessage, maxLength)));
        }
        if (notices.isEmpty()) {
            return notices;
        }

        // 3. 通知与「已通知」同一事务落到 assistant 消息的分块，作为已读取的凭据：之后结果流写入失败、执行权失效时，
        // 回填与中断收尾按分块编号合入，不会丢失；原工具结果不改动
        List<AiSessionMessageDO.Part> parts = new ArrayList<>(CollUtil.emptyIfNull(message.getParts()));
        notices.forEach(notice -> parts.add(AiSubAgentUtils.buildNoticePart(notice)));
        sessionMessageMapper.updateByIdAndStatus(messageId, AiSessionMessageStatusEnum.GENERATING.getStatus(),
                new AiSessionMessageDO().setParts(parts));
        return notices;
    }

    // ========== 自动续轮 ==========

    @Override
    public void handleAssistantMessageFinished(Long messageId) {
        Runnable task = () -> {
            try {
                wakeAfterMessageFinished(messageId);
            } catch (Exception e) {
                log.warn("[handleAssistantMessageFinished][助手消息({}) 结束后的子 Agent 处理失败]", messageId, e);
            }
        };
        // 在事务内（例如删除会话时停止）：提交之后再处理，删除已生效时不会再续轮
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void afterCommit() {
                    task.run();
                }

            });
            return;
        }
        task.run();
    }

    @Override
    public void wakeAfterMessageFinished(Long messageId) {
        // 1. 查询消息与会话
        AiSessionMessageDO message = sessionMessageMapper.selectById(messageId);
        if (message == null || !AiSessionMessageRoleEnum.isAssistant(message.getRole())) {
            return;
        }
        AiSessionDO session = sessionMapper.selectById(message.getSessionId());
        if (session == null) {
            return;
        }
        // 2.1 根会话的回复结束：检查自身是否有已结束的后台结果
        if (session.getParentSessionId() == null) {
            tryWake(session);
            return;
        }
        // 2.2 后台子 Agent 结束：只有父会话是根会话时才可能续轮；中间层已结束时不重开，结果留在它的子树里
        if (!AiSessionNoticeStatusEnum.isPending(session.getNoticeStatus())) {
            return;
        }
        AiSessionDO parent = sessionMapper.selectById(session.getParentSessionId());
        if (parent != null && parent.getParentSessionId() == null) {
            tryWake(parent);
        }
    }

    /**
     * 根会话空闲时自动续轮：创建只有模型输入的一轮，由它读取已结束的后台结果；不伪造用户消息
     *
     * 占位在独立事务中创建并提交后才投递：本方法可能在其他事务的提交回调中执行，此时仍绑定着已提交的连接，
     * 加入它的写入不会再提交，worker 会读不到占位。
     *
     * 投递失败（含超时等结果不确定）时不改占位，直接抛出：同一编号此前可能已入队、正在执行，按失败收尾会丢掉它的回复。
     * 占位保持生成中，由调用方保留任务记录，之后接管时按同一编号重新投递；执行锁与结果流保证只生成一次
     */
    private void tryWake(AiSessionDO session) {
        // 1. 快速判断：没有已结束、待通知的后台结果时不加锁
        if (!hasFinishedPendingChild(session.getId())) {
            return;
        }
        // 2. 独立事务内校验并创建续轮占位（或取得已提交、尚未投递的续轮）
        Long messageId = getSelf().createWakeRound(session.getId());
        if (messageId == null) {
            return;
        }
        // 3. 提交之后投递；失败时原样抛出，占位保持生成中
        sessionStreamRuntime.submitModelOnly(messageId, session.getAgentId(), session.getId());
    }

    /**
     * 创建续轮占位：锁定会话后校验
     *
     * 1. 没有生成中的回复：忙碌时由当前回复在工具调用之间读取。
     *    例外是已提交、但投递前进程退出的自动续轮（仍在生成中、结果流不存在）：返回它，由调用方按同一编号重新投递，
     *    执行锁与结果流保证只生成一次；本轮回复、回答提问后的续接不在此列
     * 2. 最后一条回复不是仍可回答的提问（成功结束、尚未回答）：等待回答时只保存结果，回答后的续接先接上原工具结果，再读取；
     *    已失败、已停止的回复不能再回答，不阻塞续轮
     * 3. 自上一条用户消息起的自动续轮次数不超过上限：只是调度保护，防止续轮反复触发，结果保留到下一轮；
     *    只计自动续轮，本轮回复、回答提问后的续接不计
     * 4. 锁内仍有已结束、待通知的后台结果
     *
     * 使用独立事务：提交后同库的新连接即可读到占位，再由调用方投递
     *
     * @return 续轮占位的 assistant 消息编号；不满足时返回 null
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public Long createWakeRound(Long sessionId) {
        // 1.1 锁定会话：与发送、回答、删除串行；已删除时放弃
        if (!sessionService.lockSession(sessionId)) {
            return null;
        }
        // 1.2 自上一条用户消息起的回复
        AiSessionMessageDO lastUser = sessionMessageMapper.selectLastUserBySessionIdAndIdLt(sessionId, Long.MAX_VALUE);
        if (lastUser == null) {
            return null;
        }
        List<AiSessionMessageDO> replies = sessionMessageMapper.selectNormalListBySessionIdAndIdBetween(sessionId,
                lastUser.getId(), Long.MAX_VALUE);
        AiSessionMessageDO last = CollUtil.getLast(replies);
        if (last == null) {
            return null;
        }
        // 1.3 有生成中的回复：只有它是尚未投递的自动续轮时，返回它重新投递
        List<Long> generatingIds = sessionMessageMapper.selectIdListBySessionIdAndRoleAndStatus(sessionId,
                AiSessionMessageRoleEnum.ASSISTANT.getRole(), AiSessionMessageStatusEnum.GENERATING.getStatus());
        if (CollUtil.isNotEmpty(generatingIds)) {
            boolean unsubmitted = generatingIds.size() == 1 && last.getId().equals(generatingIds.get(0))
                    && isWakeRound(replies, replies.size() - 1)
                    && !sessionStreamRuntime.isResultStreamExists(last.getId());
            return unsubmitted ? last.getId() : null;
        }
        // 1.4 最后一条回复是仍可回答的提问
        AiSessionMessageDO.Ask ask = AiAskQuestionUtils.getAsk(last.getParts());
        if (ask != null && !AiAskQuestionUtils.isAnswered(ask)
                && AiSessionMessageStatusEnum.isSuccess(last.getStatus())) {
            return null;
        }
        // 1.5 自动续轮次数已达上限
        if (countWakeRounds(replies) >= aiProperties.getSession().getSubAgent().getMaxConsecutiveWakes()) {
            return null;
        }
        // 1.6 锁内重新确认有已结束、待通知的后台结果
        if (!hasFinishedPendingChild(sessionId)) {
            return null;
        }

        // 2. 续轮占位：与普通回复一致，前端按生成中的 assistant 消息发现并续传
        sessionService.touchSession(sessionId);
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(sessionId)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setParts(new ArrayList<>())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(message);
        return message.getId();
    }

    /**
     * 统计自动续轮的次数
     *
     * @param replies 上一条用户消息之后的回复，按编号升序
     * @return 自动续轮的次数
     */
    private static int countWakeRounds(List<AiSessionMessageDO> replies) {
        int count = 0;
        for (int i = 0; i < replies.size(); i++) {
            if (isWakeRound(replies, i)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 判断回复是否为自动续轮：上一条用户消息之后的第一条是本轮回复，前一条回复的提问记录的续接占位是回答后的续接，其余都是自动续轮
     *
     * @param replies 上一条用户消息之后的回复，按编号升序
     * @param index   回复的下标
     * @return 是否为自动续轮
     */
    private static boolean isWakeRound(List<AiSessionMessageDO> replies, int index) {
        if (index <= 0) {
            return false;
        }
        AiSessionMessageDO.Ask previousAsk = AiAskQuestionUtils.getAsk(replies.get(index - 1).getParts());
        return previousAsk == null || ObjUtil.notEqual(previousAsk.getContinuationMessageId(), replies.get(index).getId());
    }

    private boolean hasFinishedPendingChild(Long sessionId) {
        List<AiSessionDO> children = sessionMapper.selectListByParentSessionIdAndNoticeStatus(sessionId,
                AiSessionNoticeStatusEnum.PENDING.getStatus());
        if (CollUtil.isEmpty(children)) {
            return false;
        }
        return CollUtil.anyMatch(sessionMessageMapper.selectListBySessionIdsAndRole(convertSet(children, AiSessionDO::getId),
                AiSessionMessageRoleEnum.ASSISTANT.getRole()), message -> !AiSessionMessageStatusEnum.isGenerating(message.getStatus()));
    }

    // ========== 展示 ==========

    @Override
    public void fillSubAgentList(List<AiSessionMessageDO> messages) {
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

    /**
     * 获得自身的代理对象，解决 AOP 生效问题
     */
    private AiSessionSubAgentServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
