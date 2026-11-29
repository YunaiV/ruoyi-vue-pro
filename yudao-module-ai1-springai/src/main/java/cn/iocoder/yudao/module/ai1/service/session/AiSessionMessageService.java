package cn.iocoder.yudao.module.ai1.service.session;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessagePageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessageRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessageSendReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import jakarta.validation.Valid;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Collection;
import java.util.List;
import java.util.Map;

// TODO DONE @AI：要不要像别的 service 有分块？（已按「我的 / 查询 / 内部」分块）
/**
 * AI 会话消息 Service 接口
 *
 * @author 芋道源码
 */
public interface AiSessionMessageService {

    // ========== 我的：发送、续传、停止 ==========

    /**
     * 发送消息（SSE 流式）：校验会话归属 → 落库用户消息与助手占位 → 投递生成任务 → 打开 SSE 连接
     *
     * 校验、落库失败时不抛出异常，而是返回只包含 error 事件的 SSE 连接
     *
     * @param userId  用户编号
     * @param sendReqVO 发送信息
     * @return SSE 连接
     */
    SseEmitter sendSessionMessageStream(Long userId, @Valid AiSessionMessageSendReqVO sendReqVO);

    /**
     * 断线续传（SSE 流式）：校验消息 → 会话 → 用户归属后，从结果流 lastEventId 之后继续转发，不重新生成
     *
     * @param userId      用户编号
     * @param messageId   助手消息编号，即结果流标识
     * @param lastEventId 已收到的最后一个事件编号，可为空
     * @return SSE 连接
     */
    SseEmitter resumeSessionMessageStream(Long userId, Long messageId, String lastEventId);

    /**
     * 停止【我的】会话生成：校验会话归属后，终止会话中生成中的助手消息，跨节点生效
     *
     * @param userId    用户编号
     * @param sessionId 会话编号
     */
    void stopSessionMessageMy(Long userId, Long sessionId);

    // ========== 查询 ==========

    /**
     * 获得消息
     *
     * @param id 编号
     * @return 消息
     */
    AiSessionMessageDO getSessionMessage(Long id);

    /**
     * 获得会话的消息列表，按编号升序
     *
     * @param sessionId 会话编号
     * @return 消息列表
     */
    List<AiSessionMessageDO> getSessionMessageListBySessionId(Long sessionId);

    /**
     * 获得会话消息分页，按编号倒序取最新页，页内按时间正序
     *
     * @param pageReqVO 分页查询
     * @return 消息分页
     */
    PageResult<AiSessionMessageDO> getSessionMessagePage(AiSessionMessagePageReqVO pageReqVO);

    /**
     * 获得会话的消息数
     *
     * @param sessionIds 会话编号集合
     * @return 会话编号 => 消息数
     */
    Map<Long, Long> getSessionMessageCountMap(Collection<Long> sessionIds);

    /**
     * 构建消息响应：补全引用的知识库段落与文档名
     *
     * @param messages 消息列表
     * @return 响应列表
     */
    List<AiSessionMessageRespVO> buildSessionMessageRespList(List<AiSessionMessageDO> messages);

    // ========== 内部：生成 worker 使用 ==========

    /**
     * 获得会话中指定消息之前最近的若干条消息，按编号倒序
     *
     * @param sessionId 会话编号
     * @param id             消息编号（不含）
     * @param limit          数量上限
     * @return 消息列表
     */
    List<AiSessionMessageDO> getSessionMessageListBySessionIdAndIdLessThan(Long sessionId, Long id, Integer limit);

    /**
     * 获得会话中生成中的助手消息编号列表
     *
     * @param sessionId 会话编号
     * @return 消息编号列表
     */
    List<Long> getGeneratingAssistantMessageIdList(Long sessionId);

    /**
     * 更新消息（worker 回填助手消息）
     *
     * @param updateObj 更新对象
     */
    void updateSessionMessage(AiSessionMessageDO updateObj);

    /**
     * 把仍在生成中的助手消息标记为失败；已有终态（成功、失败、已停止）时不改动，避免覆盖 worker 已回填的结果
     *
     * @param id 助手消息编号
     * @return 是否标记成功
     */
    boolean failGeneratingAssistantMessage(Long id);

    // ========== 内部：长期记忆归档使用 ==========

    /**
     * 获得多个会话中，编号大于 id 的第一条指定状态的消息
     *
     * @param sessionIds 会话编号集合
     * @param status     状态
     * @param id         消息编号（不含）
     * @return 消息
     */
    AiSessionMessageDO getFirstSessionMessageBySessionIdsAndStatusAndIdGt(Collection<Long> sessionIds, Integer status, Long id);

    /**
     * 获得多个会话中，编号在 (minId, maxId) 之间的指定状态消息，按编号升序
     *
     * @param sessionIds 会话编号集合
     * @param status     状态
     * @param minId      最小编号（不含）
     * @param maxId      最大编号（不含），为空时不限
     * @param limit      数量上限
     * @return 消息列表
     */
    List<AiSessionMessageDO> getSessionMessageListBySessionIdsAndStatusAndIdBetween(Collection<Long> sessionIds, Integer status,
                                                                                    Long minId, Long maxId, Integer limit);

    /**
     * 获得多个会话中指定状态的最大消息编号
     *
     * @param sessionIds 会话编号集合
     * @param status     消息状态
     * @return 消息编号；没有时返回空
     */
    Long getMaxSessionMessageId(Collection<Long> sessionIds, Integer status);

    // ========== 内部：会话删除使用 ==========

    /**
     * 取消会话下仍在生成的助手消息，用于删除会话前终止后台生成；单个会话取消失败只记录日志，不阻断删除
     *
     * @param sessionIds 会话编号集合
     */
    void cancelSessionMessageGeneration(Collection<Long> sessionIds);

    /**
     * 删除会话下的全部消息
     *
     * @param sessionIds 会话编号集合
     */
    void deleteSessionMessageListBySessionIds(Collection<Long> sessionIds);

}
