package cn.iocoder.yudao.module.ai1.tool.demo.mcp;

import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.HttpServletStreamableServerTransportProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// TODO @AI：看看后续要不要分开关？？？
/**
 * MCP 示例：人员查询 MCP Server 配置
 *
 * 1. 与 Spring AI 版共用开关 spring.ai.mcp.server.enabled，默认关闭，关闭时不创建任何 Bean
 * 2. 基于 MCP Java SDK 的 Streamable HTTP Servlet，在 {@link #MCP_ENDPOINT} 暴露 {@link PersonServiceImpl} 的工具
 * 3. 端点不单独放行，沿用全局安全配置：请求需携带访问令牌（Authorization: Bearer xxx），租户取登录用户的租户
 *
 * @author 芋道源码
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "spring.ai.mcp.server", name = "enabled", havingValue = "true")
public class PersonMcpServerConfiguration {

    /**
     * MCP 端点，与 Spring AI Streamable HTTP 的默认端点一致
     */
    public static final String MCP_ENDPOINT = "/mcp";

    @Bean
    public PersonServiceImpl personService() {
        return new PersonServiceImpl();
    }

    @Bean
    public HttpServletStreamableServerTransportProvider personMcpTransportProvider() {
        return HttpServletStreamableServerTransportProvider.builder().mcpEndpoint(MCP_ENDPOINT).build();
    }

    @Bean(destroyMethod = "close")
    public McpSyncServer personMcpServer(HttpServletStreamableServerTransportProvider personMcpTransportProvider,
                                         PersonServiceImpl personService) {
        return McpServer.sync(personMcpTransportProvider)
                .serverInfo("yudao-mcp-server", "1.0.0")
                .tools(personService.buildToolSpecifications())
                .build();
    }

    @Bean
    public ServletRegistrationBean<HttpServletStreamableServerTransportProvider> personMcpServletRegistration(
            HttpServletStreamableServerTransportProvider personMcpTransportProvider) {
        return new ServletRegistrationBean<>(personMcpTransportProvider, MCP_ENDPOINT);
    }

}
