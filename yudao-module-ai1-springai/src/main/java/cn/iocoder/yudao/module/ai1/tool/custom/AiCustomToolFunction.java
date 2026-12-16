package cn.iocoder.yudao.module.ai1.tool.custom;

import java.util.Map;

// TODO @AI：hook、tool 的自定义，包的风格，怎么更加对齐，得琢磨下？？？
/**
 * AI 自定义工具函数：内置工具的 Spring Bean 实现它；Groovy 脚本工具的类可以实现它，也可以只提供 execute(Map) 方法
 *
 * 不依赖具体的 AI 框架，Spring AI、AgentScope、LangChain4j 各自适配为框架的工具
 *
 * @author 芋道源码
 */
public interface AiCustomToolFunction {

    /**
     * 执行工具
     *
     * @param arguments 模型给出的入参，按工具的入参 JSON Schema 组织
     * @return 结果：字符串原样返回给模型，其它对象序列化为 JSON
     */
    Object execute(Map<String, Object> arguments);

}
