package cn.iocoder.yudao.module.ai1.service.session;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionCreateMyReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionUpdateModelReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionUpdateMyReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.service.session.bo.AiSessionSubAgentChainBO;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * AI 会话 Service 接口
 *
 * @author 芋道源码
 */
public interface AiSessionService {

    // ========== 我的 ==========

    /**
     * 新增【我的】会话：Agent 需启用，且已公开或属于当前用户
     *
     * @param userId      用户编号
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createSessionMy(Long userId, @Valid AiSessionCreateMyReqVO createReqVO);

    /**
     * 更新【我的】会话：标题、置顶、联网搜索、思考档位；字段为空时不修改
     *
     * @param userId      用户编号
     * @param updateReqVO 更新信息
     */
    void updateSessionMy(Long userId, @Valid AiSessionUpdateMyReqVO updateReqVO);

    /**
     * 切换【我的】会话的模型；为空时恢复 Agent 的默认模型
     *
     * @param userId      用户编号
     * @param updateReqVO 更新信息
     */
    void updateSessionModelMy(Long userId, @Valid AiSessionUpdateModelReqVO updateReqVO);

    /**
     * 删除【我的】会话，连带删除消息
     *
     * @param userId 用户编号
     * @param id     编号
     */
    void deleteSessionMy(Long userId, Long id);

    /**
     * 校验会话属于用户
     *
     * @param userId 用户编号
     * @param id     编号
     * @return 会话
     */
    AiSessionDO validateSessionMy(Long userId, Long id);

    /**
     * 校验会话属于用户，且可写：子 Agent 会话只读，不能发送、回答、修改或单独删除
     *
     * @param userId 用户编号
     * @param id     编号
     * @return 会话
     */
    AiSessionDO validateSessionMyWritable(Long userId, Long id);

    /**
     * 查询用户的会话列表：置顶在前，其余按最近活跃时间倒序
     *
     * @param userId  用户编号
     * @param agentId Agent 编号，允许空
     * @return 会话列表
     */
    List<AiSessionDO> getSessionListByUserId(Long userId, Long agentId);

    // ========== 查询 ==========

    /**
     * 查询会话
     *
     * @param id 编号
     * @return 会话
     */
    AiSessionDO getSession(Long id);

    /**
     * 按编号查询会话列表
     *
     * @param ids 编号集合
     * @return 会话列表
     */
    List<AiSessionDO> getSessionList(Collection<Long> ids);

    /**
     * 查询会话分页（管理后台）
     *
     * @param pageReqVO 分页查询
     * @return 会话分页
     */
    PageResult<AiSessionDO> getSessionPage(AiSessionPageReqVO pageReqVO);

    /**
     * 查询用户在 Agent 下的会话列表
     *
     * @param agentId Agent 编号
     * @param userId  用户编号
     * @return 会话列表
     */
    List<AiSessionDO> getSessionListByAgentIdAndUserId(Long agentId, Long userId);

    /**
     * 查询使用过 Agent 的用户编号列表
     *
     * @param agentId Agent 编号
     * @return 用户编号列表
     */
    List<Long> getUserIdListByAgentId(Long agentId);

    // ========== 内部：消息落库、长期记忆归档使用 ==========

    /**
     * 更新会话标题
     *
     * @param id    编号
     * @param title 标题
     */
    void updateSessionTitle(Long id, String title);

    /**
     * 刷新会话的活跃时间
     *
     * @param id 编号
     */
    void touchSession(Long id);

    /**
     * 锁定会话，持有到事务提交；不刷新会话的活跃时间
     *
     * 与发送消息时刷新活跃时间取的是同一把行锁，同一会话的发送与摘要追加在此串行
     *
     * @param id 编号
     * @return 会话是否存在；已删除时返回 false
     */
    boolean lockSession(Long id);

    // ========== 子 Agent：call_agent 创建的子会话、后台子 Agent 的结束通知，以及根会话空闲时的自动续轮 ==========

    /**
     * 查询会话在子 Agent 链路中的位置：沿父会话逐层向上
     *
     * @param session 会话
     * @return 链路位置
     */
    AiSessionSubAgentChainBO getSubAgentChain(AiSessionDO session);

    /**
     * 新增子会话：锁定父会话与发起调用的 assistant 消息 → 插入只读子会话 → 插入提问与 assistant 占位
     *
     * @param parent      发起调用的工具上下文
     * @param toolCallId  发起调用的 tool call id
     * @param agent       子 Agent，已校验对会话用户可用
     * @param description 任务描述，作为子会话标题
     * @param prompt      交给子 Agent 的完整任务
     * @param background  是否后台执行
     * @return 子会话的 assistant 占位
     */
    AiSessionMessageDO createSubAgentSession(AiToolContext parent, String toolCallId, AiAgentDO agent,
                                             String description, String prompt, boolean background);

    /**
     * 读取会话下已结束、尚未通知的后台子 Agent 结果：按条件更新为已通知，并发读取时只有一方拿到
     *
     * 通知与「已通知」同一事务落到读取它的 assistant 消息的分块，作为已读取的凭据；该消息已不在生成中时不读取
     *
     * @param sessionId 父会话编号
     * @param messageId 读取通知的 assistant 消息编号，即父会话生成中的回复
     * @return 通知列表，按子会话编号升序
     */
    List<AiSessionMessageDO.Notice> consumeSubAgentNoticeList(Long sessionId, Long messageId);

    /**
     * assistant 消息写入终态之后的处理：根会话空闲时，有已结束的后台子 Agent 结果则自动续轮
     *
     * 1. 根会话的回复结束：检查自身
     * 2. 根会话的后台子 Agent 结束：检查父会话（根会话）
     * 3. 其他层级：中间层已结束时不重开，结果只留在它的子树里
     * 在事务内调用时，提交之后再处理；处理失败只记录日志，不影响终态写入
     *
     * @param messageId assistant 消息编号
     */
    void handleAssistantMessageFinished(Long messageId);

    /**
     * assistant 消息结束后的自动续轮检查，同 {@link #handleAssistantMessageFinished(Long)}，但失败时抛出
     *
     * 任务确认之前调用：失败时保留任务记录，接管时再次检查；检查是幂等的，已续轮、不满足条件时不处理
     *
     * @param messageId assistant 消息编号
     */
    void wakeAfterMessageFinished(Long messageId);

    /**
     * 根会话的回复都已结束时，是否仍要等待子 Agent：跟随会话的连接据此决定是否关闭
     *
     * 1. 子树里（不超过最大嵌套深度）仍有生成中的子 Agent
     * 2. 有已结束、待通知的后台结果，且根会话仍可自动续轮：续轮占位在子 Agent 的终态提交之后才创建，期间不能关闭
     *
     * @param sessionId 根会话编号
     * @return 是否仍要等待
     */
    boolean hasPendingSubAgent(Long sessionId);

}
