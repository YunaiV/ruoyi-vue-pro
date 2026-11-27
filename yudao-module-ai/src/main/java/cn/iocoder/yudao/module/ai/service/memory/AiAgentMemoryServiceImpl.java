package cn.iocoder.yudao.module.ai.service.memory;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateMyReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.memory.AiAgentMemoryDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.mysql.memory.AiAgentMemoryMapper;
import cn.iocoder.yudao.module.ai.dal.redis.memory.AiMemoryLockRedisDAO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import jakarta.annotation.Resource;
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
 * @author 芋道源码
 */
@Service
@Validated
public class AiAgentMemoryServiceImpl implements AiAgentMemoryService {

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
    private AiMemoryLockRedisDAO memoryLockRedisDAO;
    @Resource
    private PlatformTransactionManager transactionManager;
    @Resource
    private YudaoAiProperties aiProperties;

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
    public AiAgentMemoryDO getMemoryByAgentIdAndUserId(Long agentId, Long userId) {
        return memoryMapper.selectByAgentIdAndUserId(agentId, userId);
    }

    @Override
    public boolean createMemoryIfAgentExists(AiAgentMemoryDO memory) {
        // 持有与手动纠正、清空相同的快照锁：校验与插入原子，避免与手动写入（或其他节点的归档）重复创建
        // 锁内开启独立的新事务，并在释放快照锁之前提交：避免其他节点拿到锁时读不到尚未提交的记忆
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return memoryLockRedisDAO.lockSnapshot(memory.getAgentId(), memory.getUserId(),
                () -> Boolean.TRUE.equals(transactionTemplate.execute(status -> {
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

    @Override
    public boolean updateMemoryIfUnchanged(AiAgentMemoryDO old, String content, Long lastMessageId) {
        // 持有与用户编辑、清空、管理员修改相同的快照锁：校验与写入之间不会有正文修改，
        // 正文以锁内的 Java 精确比较为准，不受数据库排序规则（忽略大小写、重音、末尾空格）影响
        return memoryLockRedisDAO.lockSnapshot(old.getAgentId(), old.getUserId(), () -> {
            // 1. 精确校验记忆未删除，且水位线与正文都未变化
            AiAgentMemoryDO memory = memoryMapper.selectById(old.getId());
            if (memory == null || ObjUtil.notEqual(memory.getLastMessageId(), old.getLastMessageId())
                    || ObjUtil.notEqual(memory.getContent(), old.getContent())) {
                return false;
            }

            // TODO @AI：这个要下沉下吧。。。就是我们不要在 service 看到 mapper 具体的操作；
            // 2. 水位线与正文仍作为更新条件：校验之后被删除（逻辑删除）、其他节点的归档推进都会使影响行数为 0，放弃本次结果
            LambdaQueryWrapperX<AiAgentMemoryDO> wrapper = new LambdaQueryWrapperX<AiAgentMemoryDO>()
                    .eq(AiAgentMemoryDO::getId, old.getId())
                    .eq(AiAgentMemoryDO::getLastMessageId, old.getLastMessageId());
            if (old.getContent() == null) {
                wrapper.isNull(AiAgentMemoryDO::getContent);
            } else {
                wrapper.eq(AiAgentMemoryDO::getContent, old.getContent());
            }
            return memoryMapper.update(new AiAgentMemoryDO().setContent(content).setLastMessageId(lastMessageId), wrapper) > 0;
        });
    }

    @Override
    public PageResult<AiAgentMemoryDO> getMemoryPage(AiAgentMemoryPageReqVO pageReqVO) {
        return memoryMapper.selectPage(pageReqVO);
    }

}
