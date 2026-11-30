package cn.iocoder.yudao.module.ai1.service.session;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionCreateMyReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionUpdateModelReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionUpdateMyReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_SUB_AGENT_READ_ONLY;

/**
 * AI 会话 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AiSessionServiceImpl implements AiSessionService {

    @Resource
    private AiSessionMapper sessionMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiAgentService agentService;
    @Resource
    private AiModelService modelService;
    @Resource
    private YudaoAiProperties aiProperties;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiSessionMessageService sessionMessageService;

    // ========== 我的 ==========

    @Override
    public Long createSessionMy(Long userId, AiSessionCreateMyReqVO createReqVO) {
        // 1.1 校验 Agent 可用
        agentService.validateAgentUsable(createReqVO.getAgentId(), userId);
        // 1.2 校验模型：需为启用的对话模型
        if (createReqVO.getModelId() != null) {
            modelService.validateChatModel(null, createReqVO.getModelId());
        }

        // 2. 插入：一并保存新会话选择的模型、联网、思考档位；首条消息发送后，标题自动替换为提问内容
        AiSessionDO session = new AiSessionDO().setAgentId(createReqVO.getAgentId())
                .setUserId(userId).setTitle(AiSessionDO.TITLE_DEFAULT).setPinned(false)
                .setModelId(createReqVO.getModelId()).setWebSearch(Boolean.TRUE.equals(createReqVO.getWebSearch()))
                .setReasoningLevel(StrUtil.trimToNull(createReqVO.getReasoningLevel()));
        sessionMapper.insert(session);
        return session.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSessionMy(Long userId, AiSessionUpdateMyReqVO updateReqVO) {
        // 1. 校验归属：子 Agent 会话只读
        validateSessionMyWritable(userId, updateReqVO.getId());

        // 2.1 更新标题、置顶：标题为空时不修改，取消置顶时清空置顶时间
        String title = StrUtil.trimToNull(updateReqVO.getTitle());
        if (title != null || updateReqVO.getPinned() != null) {
            sessionMapper.updateTitleAndPinned(updateReqVO.getId(), title, updateReqVO.getPinned());
        }
        // 2.2 更新联网搜索、思考档位：字段为空时不修改，思考档位为空串时清空；不改变会话的活跃时间
        String reasoningLevel = StrUtil.trim(updateReqVO.getReasoningLevel());
        if (updateReqVO.getWebSearch() != null || reasoningLevel != null) {
            sessionMapper.updateSettings(updateReqVO.getId(), updateReqVO.getWebSearch(), reasoningLevel);
        }
    }

    @Override
    public void updateSessionModelMy(Long userId, AiSessionUpdateModelReqVO updateReqVO) {
        // 1.1 校验归属：子 Agent 会话只读
        validateSessionMyWritable(userId, updateReqVO.getId());
        // 1.2 校验模型：需为启用的对话模型
        if (updateReqVO.getModelId() != null) {
            modelService.validateChatModel(null, updateReqVO.getModelId());
        }

        // 2. 显式写入，支持置空；思考档位恢复为模型默认
        sessionMapper.updateModelId(updateReqVO.getId(), updateReqVO.getModelId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSessionMy(Long userId, Long id) {
        // 1. 校验归属：子 Agent 会话随上层会话删除，不能单独删除
        validateSessionMyWritable(userId, id);

        // 2.1 收集会话及其全部子 Agent 会话：逐层锁定，之后不会再在已锁定的会话下创建子会话
        List<Long> ids = getSessionTreeIdList(id);
        // 2.2 取消仍在生成的回复：先上层后下层，停止上层时同步子 Agent 随之停止
        sessionMessageService.cancelSessionMessageGeneration(ids);
        // 2.3 删除会话；请求日志保留，用于审计
        sessionMapper.deleteByIds(ids);
        // 2.4 删除会话下的消息
        sessionMessageService.deleteSessionMessageListBySessionIds(ids);
    }

    /**
     * 获得会话及其全部子 Agent 会话的编号：按层广度遍历，每个会话先取得行锁，与 call_agent 创建子会话串行
     *
     * 子会话使用当前读（FOR UPDATE）逐层查询并锁定：MySQL 可重复读下，快照读读不到等锁期间其他事务已提交的子会话
     */
    private List<Long> getSessionTreeIdList(Long id) {
        // 1. 锁定会话：与发送、call_agent 创建子会话取同一把行锁
        sessionMapper.updateForLockById(id);
        List<Long> ids = new ArrayList<>();
        List<Long> level = Collections.singletonList(id);
        // 2. 逐层锁定子会话
        // TODO @AI：最好 for int 一定次数，避免万一死循环；
        while (CollUtil.isNotEmpty(level)) {
            ids.addAll(level);
            // TODO @AI：查询和 convertList 不要在一起；
            level = convertList(sessionMapper.selectListForUpdate(AiSessionDO::getParentSessionId, level), AiSessionDO::getId,
                    child -> !ids.contains(child.getId()));
        }
        return ids;
    }

    // TODO @AI：方法内注释；
    @Override
    public AiSessionDO validateSessionMy(Long userId, Long id) {
        AiSessionDO session = sessionMapper.selectById(id);
        if (session == null || ObjUtil.notEqual(session.getUserId(), userId)) {
            throw exception(SESSION_NOT_EXISTS);
        }
        // 子 Agent 会话：上层会话须仍然存在且属于同一用户，上层删除后子会话随之不可见
        AiSessionDO current = session;
        for (int i = 0; current.getParentSessionId() != null; i++) {
            AiSessionDO parent = i <= aiProperties.getSession().getSubAgent().getMaxDepth()
                    ? sessionMapper.selectById(current.getParentSessionId()) : null;
            if (parent == null || ObjUtil.notEqual(parent.getUserId(), userId)) {
                throw exception(SESSION_NOT_EXISTS);
            }
            current = parent;
        }
        return session;
    }

    @Override
    public AiSessionDO validateSessionMyWritable(Long userId, Long id) {
        AiSessionDO session = validateSessionMy(userId, id);
        if (session.getParentSessionId() != null) {
            throw exception(SESSION_SUB_AGENT_READ_ONLY);
        }
        return session;
    }

    @Override
    public List<AiSessionDO> getSessionListByUserId(Long userId, Long agentId) {
        return sessionMapper.selectListByUserId(userId, agentId);
    }

    // ========== 查询 ==========

    @Override
    public AiSessionDO getSession(Long id) {
        return sessionMapper.selectById(id);
    }

    @Override
    public List<AiSessionDO> getSessionList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return sessionMapper.selectByIds(ids);
    }

    @Override
    public PageResult<AiSessionDO> getSessionPage(AiSessionPageReqVO pageReqVO) {
        return sessionMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AiSessionDO> getSessionListByAgentIdAndUserId(Long agentId, Long userId) {
        return sessionMapper.selectListByAgentIdAndUserId(agentId, userId);
    }

    @Override
    public List<Long> getUserIdListByAgentId(Long agentId) {
        return sessionMapper.selectUserIdListByAgentId(agentId);
    }

    // ========== 内部：消息落库、长期记忆归档使用 ==========

    @Override
    public void updateSessionTitle(Long id, String title) {
        sessionMapper.updateById(new AiSessionDO().setId(id).setTitle(title));
    }

    @Override
    public void touchSession(Long id) {
        AiSessionDO updateObj = new AiSessionDO().setId(id);
        updateObj.setUpdateTime(LocalDateTime.now());
        sessionMapper.updateById(updateObj);
    }

    @Override
    public boolean lockSession(Long id) {
        return sessionMapper.updateForLockById(id) > 0;
    }

}
