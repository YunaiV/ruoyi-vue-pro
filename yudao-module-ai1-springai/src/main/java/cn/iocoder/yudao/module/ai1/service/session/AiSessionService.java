package cn.iocoder.yudao.module.ai1.service.session;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionCreateMyReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionUpdateModelReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionUpdateMyReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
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
     * 创建【我的】会话：Agent 需启用，且已公开或属于当前用户
     *
     * @param userId      用户编号
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createSessionMy(Long userId, @Valid AiSessionCreateMyReqVO createReqVO);

    /**
     * 修改【我的】会话：标题、置顶
     *
     * @param userId      用户编号
     * @param updateReqVO 修改信息
     */
    void updateSessionMy(Long userId, @Valid AiSessionUpdateMyReqVO updateReqVO);

    /**
     * 切换【我的】会话的模型；为空时恢复 Agent 的默认模型
     *
     * @param userId      用户编号
     * @param updateReqVO 修改信息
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
     * 获得用户的会话列表：置顶在前，其余按最近活跃时间倒序
     *
     * @param userId  用户编号
     * @param agentId Agent 编号，允许空
     * @return 会话列表
     */
    List<AiSessionDO> getSessionListByUserId(Long userId, Long agentId);

    // ========== 查询 ==========

    /**
     * 获得会话
     *
     * @param id 编号
     * @return 会话
     */
    AiSessionDO getSession(Long id);

    /**
     * 获得会话列表
     *
     * @param ids 编号集合
     * @return 会话列表
     */
    List<AiSessionDO> getSessionList(Collection<Long> ids);

    /**
     * 获得会话分页（管理后台）
     *
     * @param pageReqVO 分页查询
     * @return 会话分页
     */
    PageResult<AiSessionDO> getSessionPage(AiSessionPageReqVO pageReqVO);

    /**
     * 获得用户在 Agent 下的会话列表
     *
     * @param agentId Agent 编号
     * @param userId  用户编号
     * @return 会话列表
     */
    List<AiSessionDO> getSessionListByAgentIdAndUserId(Long agentId, Long userId);

    /**
     * 获得使用过 Agent 的用户编号列表
     *
     * @param agentId Agent 编号
     * @return 用户编号列表
     */
    List<Long> getUserIdListByAgentId(Long agentId);

    // ========== 内部：消息落库、长期记忆归档使用 ==========

    /**
     * 修改会话标题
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

}
