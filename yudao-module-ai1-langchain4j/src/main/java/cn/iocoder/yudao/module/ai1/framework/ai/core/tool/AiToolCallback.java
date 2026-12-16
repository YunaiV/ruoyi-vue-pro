package cn.iocoder.yudao.module.ai1.framework.ai.core.tool;

/**
 * AI 工具回调：承载工具定义与执行，由会话运行时的工具循环调用
 *
 * LangChain4j 的低层接口只有工具规格（ToolSpecification）与工具调用请求（ToolExecutionRequest），执行由调用方负责；
 * 这里用一个很薄的类型把两者放在一起，各工具提供方只需实现它
 *
 * @author 芋道源码
 */
public interface AiToolCallback {

    /**
     * 获得工具定义
     *
     * @return 工具定义
     */
    AiToolDefinition getToolDefinition();

    /**
     * 执行工具
     *
     * @param toolInput 模型给出的入参，JSON 字符串
     * @return 返回给模型的结果
     */
    String call(String toolInput);

}
