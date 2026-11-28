package cn.iocoder.yudao.module.ai.service.session;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.file.FileNameUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessagePageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessageRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessageSendReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.dal.mysql.session.AiSessionMessageMapper;
import cn.iocoder.yudao.module.ai.dal.redis.memory.AiMemoryLockRedisDAO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeChunkService;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionStreamRuntime;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.*;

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
    private AiSessionStreamRuntime sessionStreamRuntime;

    @Resource
    private AiMemoryLockRedisDAO memoryLockRedisDAO;

    // ========== 我的：发送、续传、停止 ==========

    @Override
    public SseEmitter sendSessionMessageStream(Long userId, AiSessionMessageSendReqVO sendReqVO) {
        try {
            // 1.1 校验会话归属、Agent 对当前用户可用
            AiSessionDO session = sessionService.validateSessionMy(userId, sendReqVO.getSessionId());
            AiAgentDO agent = agentService.validateAgentUsable(session.getAgentId(), userId);
            // 1.2 联网搜索需 Agent 开启
            boolean webSearch = Boolean.TRUE.equals(sendReqVO.getWebSearch());
            if (webSearch && !Boolean.TRUE.equals(agent.getWebSearchEnabled())) {
                throw exception(SESSION_WEB_SEARCH_DISABLED);
            }
            // 1.3 同一会话同时只生成一条回复：先快速拒绝，并发的发送在 2. 的快照锁内重新校验
            if (CollUtil.isNotEmpty(getGeneratingAssistantMessageIdList(session.getId()))) {
                throw exception(SESSION_MESSAGE_GENERATING);
            }
            // 1.4 整理附件地址（去空白、去重）
            List<String> attachmentUrls = normalizeAttachmentUrls(sendReqVO.getAttachmentUrls());

            // 2. 同一事务内落库用户消息与助手占位；持有记忆快照锁至事务提交。
            // 生成中校验在锁内重做：并发的发送、重新生成、编辑后重发在同一 Agent + 用户下串行，后到者读到先到者已提交的占位，返回明确错误码
            // TODO @AI：不要加锁吧，memory 这个锁有点怪啊；（保留已有的快照锁，不是新增锁：长期记忆归档按消息编号推进水位线，
            // 需与同一 Agent + 用户下「全部会话（含新建会话）」的消息落库互斥。实测改为会话行锁后，归档等待行锁期间新建会话写入的
            // 低编号消息不在锁定范围内，水位线会越过它，该消息之后不再归档）
            // TODO @AI：忽略这种，没必要噢；
            Long messageId = memoryLockRedisDAO.lockSnapshot(session.getAgentId(), session.getUserId(), () -> {
                if (CollUtil.isNotEmpty(getGeneratingAssistantMessageIdList(session.getId()))) {
                    throw exception(SESSION_MESSAGE_GENERATING);
                }
                return getSelf().createRoundMessages(session, sendReqVO.getContent(), attachmentUrls);
            });

            // 3. 投递生成任务，并打开 SSE 连接
            try {
                sessionStreamRuntime.submit(messageId, session.getAgentId(), session.getId(), sendReqVO.getContent(),
                        webSearch, attachmentUrls, sendReqVO.getReasoningLevel());
            } catch (Exception e) {
                // 仅补偿投递失败；SSE 打开失败不影响已投递的后台任务
                failSubmittedMessage(messageId);
                throw e;
            }
            return sessionStreamRuntime.open(messageId, null);
        } catch (ServiceException e) {
            return sessionStreamRuntime.error(e.getMessage());
        } catch (Exception e) {
            log.warn("[sendSessionMessageStream][用户({}) 会话({}) 提交失败]", userId, sendReqVO.getSessionId(), e);
            return sessionStreamRuntime.error("会话提交失败，请稍后重试");
        }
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
     * 开启一轮会话：首条消息自动生成标题 → 落库用户消息（完成）与助手占位（生成中）→ 刷新会话活跃时间
     *
     * @param session 已校验归属的会话
     * @param content 提问内容
     * @param attachmentUrls 附件地址数组
     * @return 助手消息编号，即结果流标识
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createRoundMessages(AiSessionDO session, String content, List<String> attachmentUrls) {
        // 1. 首条消息时，使用提问内容作为标题（超长截断）
        if (AiSessionDO.TITLE_DEFAULT.equals(session.getTitle())
                && sessionMessageMapper.selectCountBySessionId(session.getId()) == 0) {
            String title = StrUtil.cleanBlank(content);
            sessionService.updateSessionTitle(session.getId(), title.length() > AiSessionDO.TITLE_MAX_LENGTH
                    ? StrUtil.sub(title, 0, AiSessionDO.TITLE_MAX_LENGTH - 3) + "..." : title);
        }

        // 2. 用户消息 + 助手占位；刷新页面后，前端按生成中的助手消息编号续传
        sessionMessageMapper.insert(new AiSessionMessageDO().setSessionId(session.getId())
                .setRole(AiSessionMessageRoleEnum.USER.getRole()).setParts(AiSessionUtils.buildTextParts(content))
                .setAttachmentUrls(attachmentUrls).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));
        AiSessionMessageDO assistantMessage = new AiSessionMessageDO().setSessionId(session.getId())
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setParts(new ArrayList<>())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(assistantMessage);

        // 3. 刷新会话活跃时间
        sessionService.touchSession(session.getId());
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
            sessionService.validateSessionMy(userId, message.getSessionId());

            // 2. 校验通过后，从 lastEventId 之后续传结果流，不重新生成
            return sessionStreamRuntime.open(messageId, lastEventId);
        } catch (ServiceException e) {
            return sessionStreamRuntime.error(e.getMessage());
        } catch (Exception e) {
            log.warn("[resumeSessionMessageStream][用户({}) 消息({}) 续传失败]", userId, messageId, e);
            return sessionStreamRuntime.error("会话续传失败，请稍后重试");
        }
    }

    @Override
    public void stopSessionMessageMy(Long userId, Long sessionId) {
        // 1. 校验会话属于当前用户
        sessionService.validateSessionMy(userId, sessionId);
        // 2. 取消会话中生成中的助手消息
        sessionStreamRuntime.cancel(sessionId);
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
        if (CollUtil.isNotEmpty(sessionIds)) {
            sessionIds.forEach(sessionId -> result.put(sessionId, sessionMessageMapper.selectCountBySessionId(sessionId)));
        }
        return result;
    }

    @Override
    public List<AiSessionMessageRespVO> buildSessionMessageRespList(List<AiSessionMessageDO> messages) {
        // 1. 批量查询引用的知识库分块与文档
        Set<Long> chunkIds = new HashSet<>();
        messages.forEach(message -> CollUtil.addAll(chunkIds, message.getChunkIds()));
        Map<Long, AiKnowledgeChunkDO> chunkMap = chunkIds.isEmpty() ? Collections.emptyMap()
                : convertMap(knowledgeChunkService.getKnowledgeChunkList(chunkIds), AiKnowledgeChunkDO::getId);
        Map<Long, AiKnowledgeDocumentDO> documentMap = chunkMap.isEmpty() ? Collections.emptyMap()
                : knowledgeDocumentService.getKnowledgeDocumentMap(convertSet(chunkMap.values(), AiKnowledgeChunkDO::getDocumentId));
        // 2. 拼接响应
        Map<Long, AiSessionMessageDO> messageMap = convertMap(messages, AiSessionMessageDO::getId);
        return BeanUtils.toBean(messages, AiSessionMessageRespVO.class, respVO -> {
            AiSessionMessageDO message = messageMap.get(respVO.getId());
            respVO.setAttachments(buildAttachments(message.getAttachmentUrls()));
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

    // ========== 内部：生成 worker 使用 ==========

    @Override
    public List<AiSessionMessageDO> getSessionMessageListBySessionIdAndIdLessThan(Long sessionId, Long id, Integer limit) {
        return sessionMessageMapper.selectListBySessionIdAndIdLessThan(sessionId, id, limit);
    }

    @Override
    public List<Long> getGeneratingAssistantMessageIdList(Long sessionId) {
        return sessionMessageMapper.selectIdListBySessionIdAndRoleAndStatus(sessionId,
                AiSessionMessageRoleEnum.ASSISTANT.getRole(), AiSessionMessageStatusEnum.GENERATING.getStatus());
    }

    @Override
    public void updateSessionMessage(AiSessionMessageDO updateObj) {
        sessionMessageMapper.updateById(updateObj);
    }

    @Override
    public boolean failGeneratingAssistantMessage(Long id) {
        return sessionMessageMapper.updateStatusByIdAndRoleAndStatus(id, AiSessionMessageRoleEnum.ASSISTANT.getRole(),
                AiSessionMessageStatusEnum.GENERATING.getStatus(), AiSessionMessageStatusEnum.FAILED.getStatus()) > 0;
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
        for (Long sessionId : sessionIds) {
            try {
                sessionStreamRuntime.cancel(sessionId);
            } catch (Exception e) {
                log.warn("[cancelSessionMessageGeneration][会话({}) 取消生成失败]", sessionId, e);
            }
        }
    }

    @Override
    public void deleteSessionMessageListBySessionIds(Collection<Long> sessionIds) {
        if (CollUtil.isEmpty(sessionIds)) {
            return;
        }
        sessionMessageMapper.deleteBySessionIds(sessionIds);
    }

    /**
     * 获得自身的代理对象，解决 AOP 生效问题
     */
    private AiSessionMessageServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
