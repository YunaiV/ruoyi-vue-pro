package cn.iocoder.yudao.module.ai1.tool;

import java.util.Map;

/**
 * 启用的 Harness 原生工具：登记进权限白名单，每次调用经 {@link AiHarnessToolInterceptor} 进入平台闸门，
 * 由实现类映射成平台现有的工具名与标题，并在执行前做平台自己的复核
 *
 * @author 芋道源码
 */
public interface AiHarnessNativeTool {

    /**
     * @return 原生工具名：Harness 注册到 Toolkit 的名称
     */
    String getName();

    /**
     * @return 平台现有的工具名：分块、Hook、确认闸门使用
     */
    String getDisplayName();

    /**
     * @return 平台现有的工具标题
     */
    String getTitle();

    /**
     * 执行原生工具之前的平台复核：按会话用户复核授权、检查业务预算，需要随分块保存的结构化数据写入 {@link AiToolContext#getToolCallData()}
     *
     * @param input   Hook 改写后的入参
     * @param context 本次执行的工具上下文
     * @throws AiToolExecutionException 不允许执行：原因作为工具结果返回给模型，分块记为失败
     */
    void beforeCall(Map<String, Object> input, AiToolContext context);

}
