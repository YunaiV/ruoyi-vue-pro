package cn.iocoder.yudao.module.ai1.service.session;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessageAnswerReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessagePageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessageRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessageSendReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessageToolConfirmReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import jakarta.validation.Valid;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Collection;
import java.util.List;
import java.util.Map;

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
     * 发送消息（不打开 SSE）：与 {@link #sendSessionMessageStream} 相同的校验、落库与投递，用于定时任务等后台调用
     *
     * @param userId    用户编号
     * @param sendReqVO 发送信息
     * @return 助手消息编号，即结果流标识；可按它查询本轮回复的状态与内容
     */
    Long sendSessionMessage(Long userId, @Valid AiSessionMessageSendReqVO sendReqVO);

    /**
     * 断线续传（SSE 流式）：校验消息 → 会话 → 用户归属后，从结果流 lastEventId 之后继续转发，不重新生成
     *
     * 根会话的消息：同发送消息，结束后仍有后台子 Agent、或可能自动续轮时不关闭，同一连接继续接收之后的新回复，
     * 见 {@link cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionStreamRuntime#openFollow}；
     * 重新进入有后台子 Agent 的会话时，前端传最近一条助手消息。子 Agent 会话不跟随
     *
     * @param userId      用户编号
     * @param messageId   助手消息编号，即结果流标识
     * @param lastEventId 已收到的最后一个事件编号，可为空
     * @return SSE 连接
     */
    SseEmitter resumeSessionMessageStream(Long userId, Long messageId, String lastEventId);

    /**
     * 回答 ask_question 的提问：校验会话归属与待回答的提问 → 登记回答并创建续接占位 → 投递续接任务
     *
     * 1. 不打开 SSE 连接：调用方拿返回的续接占位编号，走 {@link #resumeSessionMessageStream} 接收流式结果
     * 2. 同一提问只登记一次回答：已回答时不再改写，返回原来的续接占位；它仍在生成中、但还没开始执行（投递失败、提交后中断）时重新投递
     * 3. 可以逐题跳过（单题 skipped 为 true）：续接时原 tool call 的结果按题序标明跳过的题，不编造回答
     *
     * @param userId      用户编号
     * @param answerReqVO 回答信息
     * @return 续接占位的助手消息编号，即结果流标识
     */
    Long answerSessionMessage(Long userId, @Valid AiSessionMessageAnswerReqVO answerReqVO);

    /**
     * 停止【我的】助手消息生成：校验消息所属会话归属当前用户后，只停止这一条，跨节点生效
     *
     * 消息已结束时不处理：迟到的请求不会停掉之后的新一轮
     *
     * @param userId    用户编号
     * @param messageId 助手消息编号
     */
    void stopSessionMessageMy(Long userId, Long messageId);

    /**
     * 确认【我的】助手消息里待确认的工具调用：与回答提问一致，登记允许或拒绝并创建续接占位，投递续接任务；
     * 允许时续接任务先执行工具，拒绝时把原因作为工具结果，模型据此继续
     *
     * 1. 只能确认会话中最后一条、已成功结束的助手消息里待确认的工具调用；之后已发送过新消息时确认已失效
     * 2. 同一确认已决定时（重复提交、提交后连接中断），不改写，返回原来的续接占位
     *
     * @param userId       用户编号
     * @param confirmReqVO 确认信息
     * @return 续接占位的助手消息编号，即结果流标识
     */
    Long confirmSessionMessageTool(Long userId, @Valid AiSessionMessageToolConfirmReqVO confirmReqVO);

    // ========== 查询 ==========

    /**
     * 查询会话消息
     *
     * @param id 编号
     * @return 消息
     */
    AiSessionMessageDO getSessionMessage(Long id);

    /**
     * 查询会话的消息列表，按编号升序
     *
     * @param sessionId 会话编号
     * @return 消息列表
     */
    List<AiSessionMessageDO> getSessionMessageListBySessionId(Long sessionId);

    /**
     * 查询会话消息分页，按编号倒序取最新页，页内按时间正序
     *
     * @param pageReqVO 分页查询
     * @return 消息分页
     */
    PageResult<AiSessionMessageDO> getSessionMessagePage(AiSessionMessagePageReqVO pageReqVO);

    /**
     * 查询会话的消息数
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
     * 查询会话中编号在 (minId, maxId) 之间的全部普通消息，不含上下文摘要
     *
     * @param sessionId 会话编号
     * @param minId     最小编号（不含），即摘要的覆盖边界；没有摘要时传 0
     * @param maxId     最大编号（不含）
     * @return 消息列表，按编号升序
     */
    List<AiSessionMessageDO> getNormalSessionMessageList(Long sessionId, Long minId, Long maxId);

    /**
     * 查询助手消息所在轮次的原提问：会话中编号小于该助手消息的最后一条 user 消息；续接时多次提问也是同一条
     *
     * @param sessionId 会话编号
     * @param messageId 助手消息编号（不含）
     * @return 用户消息；没有时返回 null
     */
    AiSessionMessageDO getLastUserSessionMessage(Long sessionId, Long messageId);

    /**
     * 查询会话最新的一条上下文摘要
     *
     * @param sessionId 会话编号
     * @return 摘要消息；没有时返回 null
     */
    AiSessionMessageDO getLatestCompactSummaryMessage(Long sessionId);

    /**
     * 追加上下文摘要消息：短事务内先锁定会话、再锁定本轮助手消息，校验通过后才插入
     *
     * 1. 会话仍存在、本轮助手消息仍在生成中；助手消息的终态写入与这里在同一行上串行
     * 2. 同一请求编号的摘要已存在时直接复用，不重复插入
     * 3. 最新摘要与生成本摘要时的基线一致，且覆盖边界前进；其他执行方已落下覆盖不小于本次的摘要时复用它
     * 4. 两把行锁都取得之后、插入之前，调用 executionChecker 校验执行权；它抛出异常时事务回滚，不落摘要
     *
     * @param assistantMessageId 本轮助手消息编号
     * @param summary            摘要消息：已设置会话、分块、请求编号等
     * @param executionChecker   执行权校验：调用方已失去执行权（生成已停止、执行锁已不属于它）时抛出异常
     * @return 生效的摘要消息；校验不通过、没有摘要可用时返回 null
     */
    AiSessionMessageDO createCompactSummaryMessage(Long assistantMessageId, AiSessionMessageDO summary, Runnable executionChecker);

    /**
     * 按请求编号查询会话的上下文摘要，用于摘要落库结果未知时的确认
     *
     * @param sessionId 会话编号
     * @param requestId 请求编号
     * @return 摘要消息；没有时返回 null
     */
    AiSessionMessageDO getCompactSummaryMessageByRequestId(Long sessionId, String requestId);

    /**
     * 查询会话中生成中的助手消息编号列表
     *
     * @param sessionId 会话编号
     * @return 消息编号列表
     */
    List<Long> getGeneratingAssistantMessageIdList(Long sessionId);

    /**
     * 查询会话中编号在 id 之后的第一条助手消息，不限状态：跟随会话的连接按它逐条转发新的回复，
     * 已结束的也不漏（例如在两次复查之间就结束的自动续轮）
     *
     * @param sessionId 会话编号
     * @param id        上一条已转发的助手消息编号
     * @return 助手消息；没有时返回 null
     */
    AiSessionMessageDO getNextAssistantMessage(Long sessionId, Long id);

    /**
     * 回填仍在生成中的助手消息；已有终态（成功、失败、已停止）时不改动，避免覆盖其他执行方已写入的结果
     *
     * @param updateObj 更新对象
     * @return 是否回填成功
     */
    boolean updateGeneratingAssistantMessage(AiSessionMessageDO updateObj);

    /**
     * 把仍在生成中的助手消息标记为失败；已有终态（成功、失败、已停止）时不改动，避免覆盖 worker 已回填的结果
     *
     * @param id 助手消息编号
     * @return 是否标记成功
     */
    boolean failGeneratingAssistantMessage(Long id);

    // ========== 内部：子 Agent 使用 ==========

    /**
     * 新增会话消息：子会话的提问与 assistant 占位、自动续轮的 assistant 占位
     *
     * @param message 消息
     * @return 编号
     */
    Long createSessionMessage(AiSessionMessageDO message);

    /**
     * 查询多个会话的助手消息列表
     *
     * @param sessionIds 会话编号集合
     * @return 助手消息列表
     */
    List<AiSessionMessageDO> getAssistantMessageListBySessionIds(Collection<Long> sessionIds);

    /**
     * 锁定会话中仍在生成中的助手消息，持有到事务提交：锁定读取，读到最新提交的数据
     *
     * @param id        助手消息编号
     * @param sessionId 会话编号
     * @return 助手消息；不存在、不属于该会话、已不在生成中时返回 null
     */
    AiSessionMessageDO lockGeneratingAssistantMessage(Long id, Long sessionId);

    /**
     * 更新仍在生成中的助手消息的分块，不做其他处理：已有终态时不改动
     *
     * @param id    助手消息编号
     * @param parts 分块
     */
    void updateGeneratingAssistantMessageParts(Long id, List<AiSessionMessageDO.Part> parts);

    /**
     * 认领续接时用户已允许的工具调用：短事务内锁定续接占位与确认所在的消息，重读后登记开始执行的时间。
     * 事务提交后调用方才执行工具；同一次确认只能被认领一次，重复投递、接管、并发的执行方都认领不到
     *
     * @param confirmMessageId      确认所在的助手消息编号
     * @param continuationMessageId 续接占位的助手消息编号
     * @param sessionId             会话编号
     * @param toolCallId            原 tool call 编号
     * @param executionChecker      执行权校验：取得两把行锁之后、登记之前调用，失去执行权时抛出异常，事务回滚
     * @return 认领到的确认，执行时按它的工具名与原始入参调用；续接占位已不在生成中、确认不是这次续接的、
     *         用户没有允许、已被认领时返回 null
     */
    AiSessionMessageDO.Ask claimApprovedToolCall(Long confirmMessageId, Long continuationMessageId, Long sessionId,
                                                 String toolCallId, Runnable executionChecker);

    /**
     * 保存已认领工具的执行结果：只写回由这次认领（开始执行的时间一致）登记、还没有结果的确认
     *
     * @param confirmMessageId 确认所在的助手消息编号
     * @param toolCallId       原 tool call 编号
     * @param executeTime      认领时登记的开始执行时间
     * @param result           返回给模型的结果
     * @param executionChecker 执行权校验：取得行锁之后、写入之前调用，失去执行权时抛出异常，不写入
     * @return 是否写入
     */
    boolean updateApprovedToolCallResult(Long confirmMessageId, String toolCallId, Long executeTime, String result,
                                         Runnable executionChecker);

    // ========== 内部：长期记忆归档使用 ==========

    /**
     * 查询多个会话中，编号大于 id 的第一条指定状态的消息
     *
     * @param sessionIds 会话编号集合
     * @param status     状态
     * @param id         消息编号（不含）
     * @return 消息
     */
    AiSessionMessageDO getFirstSessionMessageBySessionIdsAndStatusAndIdGt(Collection<Long> sessionIds, Integer status, Long id);

    /**
     * 查询多个会话中，编号在 (minId, maxId) 之间的指定状态消息，按编号升序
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
     * 查询多个会话中指定状态的最大消息编号
     *
     * @param sessionIds 会话编号集合
     * @param status     消息状态
     * @return 消息编号；没有时返回空
     */
    Long getMaxSessionMessageId(Collection<Long> sessionIds, Integer status);

    // ========== 内部：会话删除使用 ==========

    /**
     * 取消会话下仍在生成的助手消息，用于删除会话前终止后台生成
     *
     * 取消失败时原样抛出、阻断删除：正在整理上下文时不打断摘要，停止不能立即落地，此时拒绝删除，等这一轮结束后再删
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
