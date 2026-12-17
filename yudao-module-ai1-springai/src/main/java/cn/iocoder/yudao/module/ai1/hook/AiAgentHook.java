package cn.iocoder.yudao.module.ai1.hook;

/**
 * AI Agent Hook：在一条回复的模型执行前后、每次工具调用前后插入自定义逻辑
 *
 * 1. 不依赖具体的 AI 框架：内置 Hook 是实现本接口的 Spring Bean，自定义 Hook 是实现本接口的 Groovy 脚本
 * 2. Agent 选用的 Hook 按选择顺序依次执行；单个 Hook 抛出异常或超时时记录日志并跳过，不影响回复
 * 3. 四个方法都有空实现，按需覆盖
 *
 * @author 芋道源码
 */
public interface AiAgentHook {

    /**
     * 获得说明：内置 Hook 同步到 Hook 管理页时使用
     *
     * @return 说明
     */
    default String getDescription() {
        return null;
    }

    /**
     * 模型执行前：一条回复开始请求模型之前调用一次
     *
     * 可以读取用户输入 {@link AiHookContext#getUserText()}，通过 {@link AiHookContext#setSystemPrompt(String)} 改写系统指令
     *
     * @param context Hook 上下文
     */
    default void beforeModel(AiHookContext context) {
    }

    /**
     * 模型执行后：一条回复正常结束之后调用一次；被停止、失败的回复不调用
     *
     * 可以读取回复正文 {@link AiHookContext#getResponseText()}。正文已经流式下发给用户，这里不能改写
     *
     * @param context Hook 上下文
     */
    default void afterModel(AiHookContext context) {
    }

    /**
     * 工具调用前：每次工具执行之前调用
     *
     * 可以通过 {@link AiHookContext#setToolInput(String)} 改写入参，或者通过 {@link AiHookContext#reject(String)} 拒绝执行；
     * 拒绝后不执行工具，之后的 Hook 也不再调用，拒绝原因作为工具结果返回给模型
     *
     * @param context Hook 上下文
     */
    default void beforeTool(AiHookContext context) {
    }

    /**
     * 工具调用后：每次工具执行成功之后调用；工具执行失败时不调用
     *
     * 可以通过 {@link AiHookContext#setToolResult(String)} 改写返回给模型的结果
     *
     * @param context Hook 上下文
     */
    default void afterTool(AiHookContext context) {
    }

}
