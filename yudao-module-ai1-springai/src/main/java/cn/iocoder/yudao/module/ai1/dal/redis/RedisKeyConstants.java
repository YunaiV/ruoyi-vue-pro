package cn.iocoder.yudao.module.ai1.dal.redis;

/**
 * AI Redis Key 枚举类
 *
 * @author 芋道源码
 */
public interface RedisKeyConstants {

    /**
     * 会话生成任务队列
     * <p>
     * KEY 格式：ai1:session:tasks
     * VALUE 数据类型：Stream 生成任务，字段为 tenantId、messageId、agentId、sessionId、content
     * <p>
     * 所有租户共用一个队列，KEY 不带 tenantId；worker 从任务的 tenantId 字段还原租户上下文
     */
    String SESSION_TASK_STREAM = "ai1:session:tasks";

    /**
     * 会话生成任务队列的消费组
     */
    String SESSION_TASK_GROUP = "ai1-session-workers";

    /**
     * 会话生成任务执行锁，按助手消息编号隔离；使用 Redisson 看门狗续期
     * <p>
     * KEY 格式：ai1:session:task-lock:{messageId}
     */
    String SESSION_TASK_LOCK = "ai1:session:task-lock:%d";

    /**
     * 会话结果流，按助手消息编号隔离
     * <p>
     * KEY 格式：ai1:session:result:{messageId}
     * VALUE 数据类型：Stream 生成事件，字段为 type、data
     * <p>
     * messageId 全局唯一，KEY 不带 tenantId；续传前已按租户、用户校验消息归属
     */
    String SESSION_RESULT_STREAM = "ai1:session:result:%d";

    /**
     * 会话停止意图，按助手消息编号隔离；覆盖排队中、其他节点执行中的任务
     * <p>
     * KEY 格式：ai1:session:stop:{messageId}
     * VALUE 数据类型：String，过期时间与结果流一致
     */
    String SESSION_STOP = "ai1:session:stop:%d";

    /**
     * 会话停止通知，消息内容为助手消息编号，用于即时唤醒执行节点
     */
    String SESSION_STOP_TOPIC = "ai1:session:stop";

    /**
     * 会话工作空间的初始化锁：会话还没有使用过沙箱时，上传文件会分配沙箱实例，同一会话的多个上传串行；
     * 使用 Redisson 看门狗续期
     * <p>
     * KEY 格式：ai1:session:workspace-initialize-lock:{sessionId}
     */
    String SESSION_WORKSPACE_INITIALIZE_LOCK = "ai1:session:workspace-initialize-lock:%d";

    /**
     * 会话事件通知：根会话 SSE 连接的跨节点触发通道。子 Agent 终态、根会话的新回复（自动续轮）就绪后广播，
     * 各节点送达本节点跟随该根会话的连接
     * <p>
     * 消息内容为 JSON：根会话编号，子 Agent 终态时另带 subagent_done 事件的 data
     */
    String SESSION_EVENT_TOPIC = "ai1:session:event";

    /**
     * 知识库文档导入锁：同一知识库的导入判重与写入串行；使用 Redisson 看门狗续期
     * <p>
     * KEY 格式：ai1:knowledge:document-import-lock:{tenantId}:{knowledgeId}
     */
    String KNOWLEDGE_DOCUMENT_IMPORT_LOCK = "ai1:knowledge:document-import-lock:%s:%d";

    /**
     * 共享沙箱实例的技能快照同步锁：同一实例的「重读 Agent 技能绑定与授权、写入快照、校验与移除其它会话的快照」串行；
     * 使用 Redisson 看门狗续期，短等待，等不到时本轮不可用
     * <p>
     * 只有共享实例加锁：独立实例的技能目录只挂给本会话的容器，同一会话的执行本来就串行，不加锁。
     * 共享实例的技能目录整体挂在同一容器内，各会话的快照互相可见；不串行时，会话 A 读到撤权（或解绑）前的技能后，
     * 会话 B 读到新授权、校验并移除了过期快照，A 之后才写入，已撤权的内容就重新出现在 B 正在使用的容器中。
     * 写入后再复核也只能事后移除，期间仍可见，因此用实例级的锁把「读取 → 写入 → 校验」放在一起
     * <p>
     * KEY 格式：ai1:sandbox:skill-sync-lock:{instanceId}
     */
    String SANDBOX_SKILL_SYNC_LOCK = "ai1:sandbox:skill-sync-lock:%d";

}
