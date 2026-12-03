package cn.iocoder.yudao.module.ai1.tool.demo.function;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 工具示例：通过 {@link FunctionToolCallback} 注册 weather_query 工具
 *
 * 特殊：MCP Server 开启时，默认会把所有 ToolCallback Bean 转换成 MCP 工具对外暴露。
 * 所以，仅在 MCP Server 关闭，或者 spring.ai.mcp.server.tool-callback-converter 为 false 时注册，
 * 保证本示例只用于普通的 Tool Calling
 *
 * @author 芋道源码
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnExpression("!${spring.ai.mcp.server.enabled:true} or !${spring.ai.mcp.server.tool-callback-converter:true}")
public class WeatherToolConfiguration {

    @Bean
    public ToolCallback weatherQueryToolCallback() {
        return FunctionToolCallback.builder("weather_query", new WeatherQueryToolFunction())
                .description("查询指定城市的天气信息")
                .inputType(WeatherQueryToolFunction.Request.class)
                .build();
    }

}
