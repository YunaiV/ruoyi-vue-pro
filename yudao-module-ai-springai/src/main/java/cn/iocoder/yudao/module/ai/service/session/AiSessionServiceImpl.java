package cn.iocoder.yudao.module.ai.service.session;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionCreateMyReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionUpdateModelReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionUpdateMyReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.sandbox.bo.AiSandboxWorkspaceRespBO;
import cn.iocoder.yudao.module.ai.service.session.bo.AiSessionSubAgentChainRespBO;
import javax.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SESSION_NOT_EXISTS;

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
    @Lazy // 延迟加载，避免循环依赖
    private AiSessionMessageService sessionMessageService;

    // ========== 我的 ==========

    @Override
    public Long createSessionMy(Long userId, AiSessionCreateMyReqVO createReqVO) {
        // 1. 校验 Agent 可用
        agentService.validateAgentUsable(createReqVO.getAgentId(), userId);

        // 2. 插入：首条消息发送后，标题自动替换为提问内容
        AiSessionDO session = new AiSessionDO().setAgentId(createReqVO.getAgentId())
                .setUserId(userId).setTitle(AiSessionDO.TITLE_DEFAULT).setPinned(false);
        sessionMapper.insert(session);
        return session.getId();
    }

    @Override
    public void updateSessionMy(Long userId, AiSessionUpdateMyReqVO updateReqVO) {
        // 1. 校验归属
        validateSessionMy(userId, updateReqVO.getId());

        // 2. 更新标题、置顶：标题为空时不修改，取消置顶时清空置顶时间
        String title = StrUtil.trimToNull(updateReqVO.getTitle());
        if (title == null && updateReqVO.getPinned() == null) {
            return;
        }
        sessionMapper.updateTitleAndPinned(updateReqVO.getId(), title, updateReqVO.getPinned());
    }

    @Override
    public void updateSessionModelMy(Long userId, AiSessionUpdateModelReqVO updateReqVO) {
        // 1.1 校验归属
        validateSessionMy(userId, updateReqVO.getId());
        // 1.2 校验模型：需为启用的对话模型
        if (updateReqVO.getModelId() != null) {
            modelService.validateChatModel(null, updateReqVO.getModelId());
        }

        // 2. 显式写入，支持置空
        sessionMapper.updateModelId(updateReqVO.getId(), updateReqVO.getModelId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSessionMy(Long userId, Long id) {
        // 1. 校验归属
        validateSessionMy(userId, id);

        // TODO DONE @AI：2.1 2.2 2.3？
        // 2.1 取消仍在生成的回复
        sessionMessageService.cancelSessionMessageGeneration(Collections.singletonList(id));
        // 2.2 删除会话
        sessionMapper.deleteById(id);
        // 2.3 删除会话下的消息
        sessionMessageService.deleteSessionMessageListBySessionIds(Collections.singletonList(id));
    }

    @Override
    public AiSessionDO validateSessionMy(Long userId, Long id) {
        AiSessionDO session = sessionMapper.selectById(id);
        if (session == null || ObjUtil.notEqual(session.getUserId(), userId)) {
            throw exception(SESSION_NOT_EXISTS);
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

}
