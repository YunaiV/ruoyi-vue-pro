package cn.iocoder.yudao.module.ai.service.memory;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateMyReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.memory.AiAgentMemoryDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.dal.mysql.memory.AiAgentMemoryMapper;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionStreamRuntime;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MEMORY_CONTENT_TOO_LONG;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MEMORY_DISABLED;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MEMORY_NOT_EXISTS;

/**
 * AI 长期记忆 Service 实现类
 *
 * 【归档流程】由 AiMemoryArchiveJob 按租户调用 {@link #archiveMemory}
 * 1. 检测：遍历开启且开启记忆的 Agent，对其下每个用户，读取水位线 lastMessageId 之后的已完成消息
 * 2. 生成：「历史记忆 + 新消息」经模型生成最新记忆，写入并推进水位线
 *
 * 【归档的关键约定】
 * 1. 新消息只取「安全前缀」：截止到水位线之后第一条生成中的消息，避免水位线越过尚未完成的回复
 * 2. 超时且无 worker 执行的孤儿生成先按中断收尾，避免永久阻塞安全前缀
 * 3. 单次最多归档 {@link #ARCHIVE_BATCH_SIZE} 条，剩余的由下次执行继续
 * 4. 写入前校验：记忆被人工修改、删除，或 Agent 已删除时放弃本次结果
 * 5. 同一租户的归档不并发：由 Quartz 保证同一个 Job 不并发执行，这里不再加归档锁
 * 6. 记忆的写入不加锁：归档按「编号 + 原水位线 + 原正文」条件更新，人工修改、清空、删除后放弃本次结果；清空的水位线只增不减
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiAgentMemoryServiceImpl implements AiAgentMemoryService {

    /**
     * 单个用户单次归档的最大消息数
     */
    static final int ARCHIVE_BATCH_SIZE = 100;

    @Resource
    private AiAgentMemoryMapper memoryMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiAgentService agentService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiSessionService sessionService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiSessionMessageService sessionMessageService;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiMemoryTool memoryTool;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiSessionStreamRuntime sessionStreamRuntime;

    @Resource
    private YudaoAiProperties aiProperties;

    // ========== 管理后台 ==========

    @Override
    public void updateMemory(AiAgentMemoryUpdateReqVO updateReqVO) {
        // 1. 校验存在、正文长度（与用户编辑同一上限，超长拒绝）
        validateMemoryExists(updateReqVO.getId());
        String content = validateContentLength(updateReqVO.getContent());

        // 2. 更新正文；水位线不变，之后的归档写入前校验到正文变化时放弃
        memoryMapper.updateById(BeanUtils.toBean(updateReqVO, AiAgentMemoryDO.class).setContent(content));
    }

    @Override
    public void deleteMemory(Long id) {
        deleteMemoryList(Collections.singletonList(id));
    }

    @Override
    public void deleteMemoryList(List<Long> ids) {
        // 1. 校验存在
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        ids.forEach(this::validateMemoryExists);

        // 2. 逻辑删除，保留历史记录；进行中的归档写入会因记录已删除而放弃
        memoryMapper.deleteByIds(ids);
    }

    /**
     * 校验长期记忆存在
     */
    @VisibleForTesting
    AiAgentMemoryDO validateMemoryExists(Long id) {
        AiAgentMemoryDO memory = memoryMapper.selectById(id);
        if (memory == null) {
            throw exception(MEMORY_NOT_EXISTS);
        }
        return memory;
    }

    @Override
    public AiAgentMemoryDO getMemory(Long id) {
        return memoryMapper.selectById(id);
    }

    @Override
    public PageResult<AiAgentMemoryDO> getMemoryPage(AiAgentMemoryPageReqVO pageReqVO) {
        return memoryMapper.selectPage(pageReqVO);
    }

    // ========== 我的 ==========

    @Override
    public AiAgentMemoryDO getMemoryMy(Long userId, Long agentId) {
        agentService.validateAgentUsable(agentId, userId);
        return memoryMapper.selectByAgentIdAndUserId(agentId, userId);
    }

    @Override
    public void updateMemoryMy(Long userId, AiAgentMemoryUpdateMyReqVO updateReqVO) {
        // 1. 校验 Agent 可用，且开启了长期记忆
        validateMemoryAgent(userId, updateReqVO.getAgentId());

        // 2. 规范化并校验长度：超长直接拒绝，不静默截断
        String content = validateContentLength(updateReqVO.getContent());

        // 3. 不存在则插入，存在则只更新正文；水位线不变，之后的归档写入前校验到正文变化时放弃
        AiAgentMemoryDO memory = memoryMapper.selectByAgentIdAndUserId(updateReqVO.getAgentId(), userId);
        if (memory == null) {
            memoryMapper.insert(AiAgentMemoryDO.builder().agentId(updateReqVO.getAgentId()).userId(userId)
                    .content(content).lastMessageId(0L).build());
        } else {
            memoryMapper.updateById(new AiAgentMemoryDO().setId(memory.getId()).setContent(content));
        }
    }

    @Override
    public void clearMemoryMy(Long userId, Long agentId) {
        // 1. 校验 Agent 可用
        agentService.validateAgentUsable(agentId, userId);

        // 2. 水位线推进到该用户在 Agent 下当时最新的已完成（SUCCESS）消息，它之前的消息不会再被归档；
        // 编号更早、仍在生成中的消息完成后也落在水位线之前，同样不再归档
        Long lastMessageId = ObjUtil.defaultIfNull(sessionMessageService.getMaxSessionMessageId(convertList(
                sessionService.getSessionListByAgentIdAndUserId(agentId, userId), AiSessionDO::getId),
                AiSessionMessageStatusEnum.SUCCESS.getStatus()), 0L);

        // 3. 不存在则插入，存在则清空正文；水位线只增不减，归档已推进到更后时保留归档的水位线
        AiAgentMemoryDO memory = memoryMapper.selectByAgentIdAndUserId(agentId, userId);
        if (memory == null) {
            memoryMapper.insert(AiAgentMemoryDO.builder().agentId(agentId).userId(userId)
                    .content("").lastMessageId(lastMessageId).build());
        } else {
            memoryMapper.updateContentAndLastMessageIdMaxById(memory.getId(), "", lastMessageId);
        }
    }

    /**
     * 校验 Agent 对该用户可用，且开启了长期记忆
     */
    @VisibleForTesting
    void validateMemoryAgent(Long userId, Long agentId) {
        AiAgentDO agent = agentService.validateAgentUsable(agentId, userId);
        if (!agent.getMemoryEnabled()) {
            throw exception(MEMORY_DISABLED);
        }
    }

    /**
     * 校验记忆正文长度：去除首尾空白后不得超过上限（yudao.ai.memory.max-length，默认 2000 字符），超过时拒绝而不是截断
     *
     * @return 去除首尾空白的正文
     */
    @VisibleForTesting
    String validateContentLength(String content) {
        String trimmed = StrUtil.trim(content);
        int maxLength = aiProperties.getMemory().getMaxLength();
        if (trimmed != null && trimmed.length() > maxLength) {
            throw exception(MEMORY_CONTENT_TOO_LONG, maxLength, trimmed.length());
        }
        return trimmed;
    }

    @Override
    public AiAgentMemoryDO getMemoryByAgentIdAndUserId(Long agentId, Long userId) {
        return memoryMapper.selectByAgentIdAndUserId(agentId, userId);
    }

    // ========== 归档 ==========

    @Override
    public int archiveMemory() {
        // 1. 获得开启记忆的 Agent
        int count = 0;
        int maxLength = aiProperties.getMemory().getMaxLength();
        List<AiAgentDO> agents = agentService.getAgentListByMemoryEnabled();

        // 2. 逐个 Agent、逐个用户归档；单个用户失败不影响其他用户
        for (AiAgentDO agent : agents) {
            for (Long userId : sessionService.getUserIdListByAgentId(agent.getId())) {
                if (Thread.currentThread().isInterrupted()) {
                    return count;
                }
                try {
                    if (archiveMemory(agent, userId, maxLength)) {
                        count++;
                    }
                } catch (Exception e) {
                    log.warn("[archiveMemory][Agent({}) 用户({}) 归档失败]", agent.getId(), userId, e);
                }
            }
        }
        return count;
    }

    /**
     * 归档单个用户：读取新消息 → 生成记忆 → 校验后写入并推进水位线
     *
     * @return 是否写入成功
     */
    boolean archiveMemory(AiAgentDO agent, Long userId, int maxLength) {
        // 1.1 读取水位线，并收尾水位线之后超时的孤儿生成
        AiAgentMemoryDO memory = getMemoryByAgentIdAndUserId(agent.getId(), userId);
        Long lastMessageId = memory != null ? ObjUtil.defaultIfNull(memory.getLastMessageId(), 0L) : 0L;
        failStaleSessionMessageList(agent.getId(), userId, lastMessageId);
        // 1.2 读取水位线之后的新消息，无则跳过
        List<AiSessionMessageDO> messages = getArchiveSessionMessageList(agent.getId(), userId, lastMessageId);
        if (CollUtil.isEmpty(messages)) {
            return false;
        }

        // 2. 生成最新记忆
        String content = memoryTool.generate(agent, userId, memory != null ? memory.getContent() : null, messages, maxLength);
        if (StrUtil.isBlank(content)) {
            return false;
        }

        // 3.1 首次归档（含删除后重新生成）：Agent 已删除，或记忆已存在时放弃，由下次执行基于新记忆继续
        Long newLastMessageId = CollUtil.getLast(messages).getId();
        if (memory == null) {
            if (!createMemoryIfAgentExists(AiAgentMemoryDO.builder().agentId(agent.getId()).userId(userId)
                    .content(content).lastMessageId(newLastMessageId).build())) {
                log.info("[archiveMemory][Agent({}) 用户({}) Agent 已删除或记忆已存在，放弃本次结果]", agent.getId(), userId);
                return false;
            }
            return true;
        }
        // 3.2 再次归档：记忆被人工修改或删除时放弃
        if (!updateMemoryIfUnchanged(memory, content, newLastMessageId)) {
            log.info("[archiveMemory][Agent({}) 用户({}) 记忆已变更，放弃本次结果]", agent.getId(), userId);
            return false;
        }
        return true;
    }

    /**
     * 收尾水位线之后超时的孤儿生成，直到遇到仍在执行或未超时的生成
     */
    private void failStaleSessionMessageList(Long agentId, Long userId, Long lastMessageId) {
        // 1. 获得用户在 Agent 下的全部会话，无会话时不处理
        List<AiSessionDO> sessions = sessionService.getSessionListByAgentIdAndUserId(agentId, userId);
        if (CollUtil.isEmpty(sessions)) {
            return;
        }
        List<Long> sessionIds = convertList(sessions, AiSessionDO::getId);

        // 2. 从水位线之后的第一条生成中消息开始，逐条收尾；仍在执行或未超时的不收尾，并停止（它之后的消息本次不归档）
        for (int i = 0; i < ARCHIVE_BATCH_SIZE; i++) {
            AiSessionMessageDO generatingMessage = sessionMessageService.getFirstSessionMessageBySessionIdsAndStatusAndIdGt(
                    sessionIds, AiSessionMessageStatusEnum.GENERATING.getStatus(), lastMessageId);
            if (generatingMessage == null || !sessionStreamRuntime.failStaleMessage(generatingMessage)) {
                return;
            }
        }
    }

    /**
     * 获得水位线之后待归档的消息：截止到第一条生成中的消息，按编号升序，最多 {@link #ARCHIVE_BATCH_SIZE} 条
     */
    private List<AiSessionMessageDO> getArchiveSessionMessageList(Long agentId, Long userId, Long lastMessageId) {
        // 1. 获得用户在 Agent 下的全部会话，无会话时没有消息
        List<AiSessionDO> sessions = sessionService.getSessionListByAgentIdAndUserId(agentId, userId);
        if (CollUtil.isEmpty(sessions)) {
            return Collections.emptyList();
        }
        List<Long> sessionIds = convertList(sessions, AiSessionDO::getId);

        // 2. 先读第一条生成中的消息，作为本次归档的上界：它之后的消息等它结束后再归档，避免水位线越过未完成的回复
        AiSessionMessageDO generatingMessage = sessionMessageService.getFirstSessionMessageBySessionIdsAndStatusAndIdGt(
                sessionIds, AiSessionMessageStatusEnum.GENERATING.getStatus(), lastMessageId);

        // 3. 再读水位线与上界之间已完成的消息
        return sessionMessageService.getSessionMessageListBySessionIdsAndStatusAndIdBetween(sessionIds,
                AiSessionMessageStatusEnum.SUCCESS.getStatus(), lastMessageId,
                generatingMessage != null ? generatingMessage.getId() : null, ARCHIVE_BATCH_SIZE);
    }

    /**
     * 创建归档的长期记忆；写入前校验，Agent 已删除，或同一用户已有未删除的记忆时不创建
     *
     * 校验与插入之间不加锁：极少数情况下与人工首次写入同时插入，会产生重复记录，读取时取其中一条
     *
     * @param memory 长期记忆
     * @return 是否创建成功
     */
    boolean createMemoryIfAgentExists(AiAgentMemoryDO memory) {
        // 1.1 校验 Agent 存在：已删除时放弃
        if (agentService.getAgent(memory.getAgentId()) == null) {
            return false;
        }
        // 1.2 校验该用户没有未删除的记忆
        if (memoryMapper.selectByAgentIdAndUserId(memory.getAgentId(), memory.getUserId()) != null) {
            return false;
        }

        // 2. 插入
        memoryMapper.insert(memory);
        return true;
    }

    /**
     * 更新归档的长期记忆；写入前校验，读取后被人工修改或删除时不更新
     *
     * @param old           归档读取时的记忆
     * @param content       新的记忆正文
     * @param lastMessageId 新的水位线
     * @return 是否更新成功
     */
    boolean updateMemoryIfUnchanged(AiAgentMemoryDO old, String content, Long lastMessageId) {
        // 1. 精确校验记忆未删除，且水位线与正文都未变化；正文按 Java 精确比较，不受数据库排序规则（忽略大小写、重音、末尾空格）影响
        AiAgentMemoryDO memory = memoryMapper.selectById(old.getId());
        if (memory == null || ObjUtil.notEqual(memory.getLastMessageId(), old.getLastMessageId())
                || ObjUtil.notEqual(memory.getContent(), old.getContent())) {
            return false;
        }

        // 2. 水位线与正文仍作为更新条件：校验之后被人工修改、清空、删除（逻辑删除），或被其他节点的归档推进，都会使影响行数为 0，放弃本次结果
        return memoryMapper.updateContentAndLastMessageIdIfUnchanged(old, content, lastMessageId) > 0;
    }

}
