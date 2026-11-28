package cn.iocoder.yudao.module.ai.service.memory;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateMyReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.memory.AiAgentMemoryDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.dal.mysql.memory.AiAgentMemoryMapper;
import cn.iocoder.yudao.module.ai.dal.redis.memory.AiMemoryLockRedisDAO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionStreamRuntime;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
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
 * 1. 竞争：按租户 tryLock 归档锁，抢不到直接跳过
 * 2. 检测：遍历开启且开启记忆的 Agent，对其下每个用户，读取水位线 lastMessageId 之后的已完成消息
 * 3. 生成：「历史记忆 + 新消息」经模型生成最新记忆，写入并推进水位线
 *
 * 【归档的关键约定】
 * 1. 新消息只取「安全前缀」：截止到水位线之后第一条生成中的消息，避免水位线越过尚未完成的回复
 * 2. 超时且无 worker 执行的孤儿生成先按中断收尾，避免永久阻塞安全前缀
 * 3. 单次最多归档 {@link #ARCHIVE_BATCH_SIZE} 条，剩余的由下次执行继续
 * 4. 写入前校验：记忆被人工修改、删除，或 Agent 已删除时放弃本次结果
 * 5. 锁顺序固定为「归档锁 → 消息执行锁（tryLock）」，快照锁只用于读取新消息，持有期间不收尾、不调用模型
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
    private AiMemoryLockRedisDAO memoryLockRedisDAO;

    @Resource
    private PlatformTransactionManager transactionManager;

    @Resource
    private YudaoAiProperties aiProperties;

    // ========== 管理后台 ==========

    @Override
    public void updateMemory(AiAgentMemoryUpdateReqVO updateReqVO) {
        // 1. 校验存在、正文长度（与用户编辑同一上限，超长拒绝）
        AiAgentMemoryDO memory = validateMemoryExists(updateReqVO.getId());
        String content = validateContentLength(updateReqVO.getContent());

        // 2. 更新正文；水位线不变，之后的归档写入前校验到正文变化时放弃
        // 与用户编辑、归档写入持有同一把快照锁：归档的正文校验与写入期间不会被管理员修改交错
        AiAgentMemoryDO updateObj = BeanUtils.toBean(updateReqVO, AiAgentMemoryDO.class).setContent(content);
        memoryLockRedisDAO.lockSnapshot(memory.getAgentId(), memory.getUserId(), () -> memoryMapper.updateById(updateObj));
    }

    @Override
    public void deleteMemory(Long id) {
        deleteMemoryListByIds(Collections.singletonList(id));
    }

    @Override
    public void deleteMemoryListByIds(List<Long> ids) {
        // 1. 校验存在
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        ids.forEach(this::validateMemoryExists);

        // 2. 逻辑删除，保留历史记录；进行中的归档写入会因记录已删除而放弃
        memoryMapper.deleteByIds(ids);
    }

    private AiAgentMemoryDO validateMemoryExists(Long id) {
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

        // 2. 规范化并校验长度：超长直接拒绝，不静默截断；与归档持有同一把快照锁，避免与归档写入交错
        String content = validateContentLength(updateReqVO.getContent());
        memoryLockRedisDAO.lockSnapshot(updateReqVO.getAgentId(), userId, () -> {
            AiAgentMemoryDO memory = memoryMapper.selectByAgentIdAndUserId(updateReqVO.getAgentId(), userId);
            if (memory == null) {
                memoryMapper.insert(AiAgentMemoryDO.builder().agentId(updateReqVO.getAgentId()).userId(userId)
                        .content(content).lastMessageId(0L).build());
            } else {
                memoryMapper.updateById(new AiAgentMemoryDO().setId(memory.getId()).setContent(content));
            }
            return null;
        });
    }

    @Override
    public void clearMemoryMy(Long userId, Long agentId) {
        // 1. 校验 Agent 可用
        agentService.validateAgentUsable(agentId, userId);

        // 2. 水位线只推进到该用户在 Agent 下「当时最新的已完成（SUCCESS）消息」，不推进到生成中、失败的消息，
        // 避免生成中的回复完成后被水位线跳过；持有快照锁，期间不会产生编号更小、尚未提交的消息
        memoryLockRedisDAO.lockSnapshot(agentId, userId, () -> {
            Long lastMessageId = ObjUtil.defaultIfNull(sessionMessageService.getMaxSessionMessageId(convertList(
                    sessionService.getSessionListByAgentIdAndUserId(agentId, userId), AiSessionDO::getId),
                    AiSessionMessageStatusEnum.SUCCESS.getStatus()), 0L);
            AiAgentMemoryDO memory = memoryMapper.selectByAgentIdAndUserId(agentId, userId);
            if (memory == null) {
                memoryMapper.insert(AiAgentMemoryDO.builder().agentId(agentId).userId(userId)
                        .content("").lastMessageId(lastMessageId).build());
            } else {
                memoryMapper.updateById(new AiAgentMemoryDO().setId(memory.getId()).setContent("")
                        .setLastMessageId(Math.max(lastMessageId, ObjUtil.defaultIfNull(memory.getLastMessageId(), 0L))));
            }
            return null;
        });
    }

    private void validateMemoryAgent(Long userId, Long agentId) {
        AiAgentDO agent = agentService.validateAgentUsable(agentId, userId);
        if (!Boolean.TRUE.equals(agent.getMemoryEnabled())) {
            throw exception(MEMORY_DISABLED);
        }
    }

    /**
     * 校验记忆正文长度：去除首尾空白后不得超过上限（yudao.ai.memory.max-length，默认 2000 字符），超过时拒绝而不是截断
     *
     * @return 去除首尾空白的正文
     */
    private String validateContentLength(String content) {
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
        // 1. 按租户竞争归档锁，其他节点归档中时直接跳过
        // TODO @AI：是不是别的地方去掉后，这里的加锁可以去掉了？因为感觉对话那，没必要加，简化下；然后 job 本身已经加锁了；
        Integer count = memoryLockRedisDAO.tryLockArchive(TenantContextHolder.getTenantId(), this::archiveAll);
        if (count == null) {
            log.info("[archive][租户({}) 归档进行中，跳过本次]", TenantContextHolder.getTenantId());
            return 0;
        }
        return count;
    }

    // TODO @AI：其它模块，改成其它方法命名，对齐下；
    private int archiveAll() {
        // TODO @AI：编号应该重新开始
        // 2. 逐个 Agent、逐个用户归档；单个用户失败不影响其他用户
        int count = 0;
        int maxLength = aiProperties.getMemory().getMaxLength();
        for (AiAgentDO agent : agentService.getAgentListByMemoryEnabled()) {
            for (Long userId : sessionService.getUserIdListByAgentId(agent.getId())) {
                if (Thread.currentThread().isInterrupted()) {
                    return count;
                }
                try {
                    if (archiveOne(agent, userId, maxLength)) {
                        count++;
                    }
                } catch (Exception e) {
                    log.warn("[archive][Agent({}) 用户({}) 归档失败]", agent.getId(), userId, e);
                }
            }
        }
        return count;
    }

    // TODO @AI：其它模块，改成其它方法命名，对齐下；
    /**
     * 归档单个用户：读取新消息 → 生成记忆 → 校验后写入并推进水位线
     *
     * @return 是否写入成功
     */
    boolean archiveOne(AiAgentDO agent, Long userId, int maxLength) {
        // 1.1 读取水位线，并收尾水位线之后超时的孤儿生成
        AiAgentMemoryDO memory = getMemoryByAgentIdAndUserId(agent.getId(), userId);
        Long lastMessageId = memory != null ? ObjUtil.defaultIfNull(memory.getLastMessageId(), 0L) : 0L;
        failStaleMessages(agent.getId(), userId, lastMessageId);
        // 1.2 读取水位线之后的新消息，无则跳过
        List<AiSessionMessageDO> messages = getNewMessageList(agent.getId(), userId, lastMessageId);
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
                log.info("[archiveOne][Agent({}) 用户({}) Agent 已删除或记忆已存在，放弃本次结果]", agent.getId(), userId);
                return false;
            }
            return true;
        }
        // 3.2 再次归档：记忆被人工修改或删除时放弃
        if (!updateMemoryIfUnchanged(memory, content, newLastMessageId)) {
            log.info("[archiveOne][Agent({}) 用户({}) 记忆已变更，放弃本次结果]", agent.getId(), userId);
            return false;
        }
        return true;
    }

    /**
     * 收尾水位线之后超时的孤儿生成，直到遇到仍在执行或未超时的生成
     *
     * 在快照锁外执行：收尾需抢消息执行锁并读写结果流，避免持有快照锁期间阻塞发送消息
     */
    // TODO @AI：方法内注释；
    // TODO @AI：方法命名，保持风格的一致性；
    private void failStaleMessages(Long agentId, Long userId, Long lastMessageId) {
        List<AiSessionDO> sessions = sessionService.getSessionListByAgentIdAndUserId(agentId, userId);
        if (CollUtil.isEmpty(sessions)) {
            return;
        }
        List<Long> sessionIds = convertList(sessions, AiSessionDO::getId);
        for (int i = 0; i < ARCHIVE_BATCH_SIZE; i++) {
            AiSessionMessageDO generatingMessage = sessionMessageService.getFirstSessionMessageBySessionIdsAndStatusAndIdGt(
                    sessionIds, AiSessionMessageStatusEnum.GENERATING.getStatus(), lastMessageId);
            if (generatingMessage == null || !sessionStreamRuntime.failStaleMessage(generatingMessage)) {
                return;
            }
        }
    }

    /**
     * 获得水位线之后的新消息：截止到第一条生成中的消息，按编号升序，最多 {@link #ARCHIVE_BATCH_SIZE} 条
     *
     * 持有与消息创建相同的快照锁读取：创建在锁内提交，读取时不存在编号更小、尚未提交的消息
     */
    // TODO @AI：方法内注释；
    // TODO @AI：方法命名，保持风格的一致性；
    private List<AiSessionMessageDO> getNewMessageList(Long agentId, Long userId, Long lastMessageId) {
        // TODO @AI：看看怎么去掉这个锁哈；
        return memoryLockRedisDAO.lockSnapshot(agentId, userId, () -> {
            List<AiSessionDO> sessions = sessionService.getSessionListByAgentIdAndUserId(agentId, userId);
            if (CollUtil.isEmpty(sessions)) {
                return Collections.emptyList();
            }
            List<Long> sessionIds = convertList(sessions, AiSessionDO::getId);
            AiSessionMessageDO generatingMessage = sessionMessageService.getFirstSessionMessageBySessionIdsAndStatusAndIdGt(
                    sessionIds, AiSessionMessageStatusEnum.GENERATING.getStatus(), lastMessageId);
            return sessionMessageService.getSessionMessageListBySessionIdsAndStatusAndIdBetween(sessionIds,
                    AiSessionMessageStatusEnum.SUCCESS.getStatus(), lastMessageId,
                    generatingMessage != null ? generatingMessage.getId() : null, ARCHIVE_BATCH_SIZE);
        });
    }

    /**
     * 创建归档的长期记忆；写入前校验，Agent 已删除，或同一用户已有未删除的记忆时不创建
     *
     * @param memory 长期记忆
     * @return 是否创建成功
     */
    boolean createMemoryIfAgentExists(AiAgentMemoryDO memory) {
        // 持有与手动纠正、清空相同的快照锁：校验与插入原子，避免与手动写入（或其他节点的归档）重复创建
        // 锁内开启独立的新事务，并在释放快照锁之前提交：避免其他节点拿到锁时读不到尚未提交的记忆
        return memoryLockRedisDAO.lockSnapshot(memory.getAgentId(), memory.getUserId(),
                () -> Boolean.TRUE.equals(newTransactionTemplate().execute(status -> {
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
        })));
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
        // 持有与用户编辑、清空、管理员修改相同的快照锁：校验与写入之间不会有正文修改，
        // 正文以锁内的 Java 精确比较为准，不受数据库排序规则（忽略大小写、重音、末尾空格）影响
        return memoryLockRedisDAO.lockSnapshot(old.getAgentId(), old.getUserId(), () -> {
            // 1. 精确校验记忆未删除，且水位线与正文都未变化
            AiAgentMemoryDO memory = memoryMapper.selectById(old.getId());
            if (memory == null || ObjUtil.notEqual(memory.getLastMessageId(), old.getLastMessageId())
                    || ObjUtil.notEqual(memory.getContent(), old.getContent())) {
                return false;
            }

            // 2. 水位线与正文仍作为更新条件：校验之后被删除（逻辑删除）、其他节点的归档推进都会使影响行数为 0，放弃本次结果
            return memoryMapper.updateContentAndLastMessageIdIfUnchanged(old, content, lastMessageId) > 0;
        });
    }

    /**
     * 创建独立新事务的模板：在快照锁内开启，并在释放快照锁之前提交
     */
    // TODO @AI：看看怎么不要手动创建；
    private TransactionTemplate newTransactionTemplate() {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return transactionTemplate;
    }

}
