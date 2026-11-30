package cn.iocoder.yudao.module.ai1.service.session;

import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;

import java.util.List;

// TODO @AI：不用拆分，本身逻辑就不复杂。合并到 aisessionservice 里把。
/**
 * AI 子 Agent 会话 Service 接口
 *
 * call_agent 创建的子会话、后台子 Agent 的结束通知，以及根会话空闲时的自动续轮
 *
 * @author 芋道源码
 */
public interface AiSessionSubAgentService {

    /**
     * 会话在子 Agent 链路中的位置
     *
     * @param depth         嵌套深度：用户会话为 0
     * @param rootSessionId 根会话编号：用户会话为自身
     */
    record Chain(int depth, Long rootSessionId) {
    }

    /**
     * 获得会话在子 Agent 链路中的位置：沿父会话逐层向上
     *
     * @param session 会话
     * @return 链路位置
     */
    Chain getChain(AiSessionDO session);

    /**
     * 创建子会话：锁定父会话与发起调用的 assistant 消息 → 插入只读子会话 → 插入提问与 assistant 占位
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
    List<AiSessionMessageDO.Notice> consumeNotices(Long sessionId, Long messageId);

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
     * 补齐 call_agent 分块中子会话的状态与 Token：子会话仍在生成中、但已超时且无人执行时，按中断收尾
     *
     * @param messages 消息列表
     */
    void fillSubAgentList(List<AiSessionMessageDO> messages);

}
