package cn.iocoder.yudao.module.ai.util;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiMcpUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class AiMcpUtilsTest {

    private static final List<String> PREFIXES = ImmutableList.of("MCP_");

    @Test
    public void testResolvePlaceholders_success() {
        Map<String, String> env = ImmutableMap.of("MCP_TOKEN", "tk-123456");

        assertEquals("Bearer tk-123456", AiMcpUtils.resolvePlaceholders("Bearer ${MCP_TOKEN}", PREFIXES, env::get));
        assertEquals("plain", AiMcpUtils.resolvePlaceholders("plain", PREFIXES, env::get));
        // 默认值
        assertEquals("fallback", AiMcpUtils.resolvePlaceholders("${MCP_NONE:fallback}", PREFIXES, env::get));
    }

    @Test
    public void testResolvePlaceholders_notResolved() {
        // 未定义：明确错误，只含变量名
        ServiceException e = assertThrows(ServiceException.class,
                () -> AiMcpUtils.resolvePlaceholders("${MCP_MISSING}", PREFIXES, name -> null));
        assertEquals(MCP_PLACEHOLDER_NOT_RESOLVED.getCode(), e.getCode());
        assertTrue(e.getMessage().contains("MCP_MISSING"));
    }

    @Test
    public void testResolvePlaceholders_prefixNotAllowed() {
        // 不在白名单前缀：不能读取数据库密码等服务端其他配置，且不会调用 resolver
        assertServiceException(() -> AiMcpUtils.resolvePlaceholders("http://x/?k=${spring.datasource.password}",
                PREFIXES, name -> {
                    throw new AssertionError("不应解析");
                }), MCP_PLACEHOLDER_NOT_ALLOWED, "spring.datasource.password", "MCP_");
        // 默认值里嵌套占位符
        assertServiceException(() -> AiMcpUtils.validatePlaceholders("${MCP_A:${spring.datasource.password}}", PREFIXES),
                MCP_PLACEHOLDER_NOT_ALLOWED, "MCP_A:${spring.datasource.password", "MCP_");
        // 未闭合
        assertServiceException(() -> AiMcpUtils.validatePlaceholders("${MCP_A", PREFIXES), MCP_PLACEHOLDER_NOT_ALLOWED, "${", "MCP_");
        // 没有开放前缀
        assertServiceException(() -> AiMcpUtils.validatePlaceholders("${MCP_A}", ImmutableList.of()),
                MCP_PLACEHOLDER_NOT_ALLOWED, "MCP_A", "（未开放）");
    }

    @Test
    public void testSanitize() {
        String text = "HTTP 401 https://user:p4ssw0rd@host.com/mcp?api_key=sk-abcdef&x=1 Authorization: Bearer abc.def.ghi "
                + "token=zzzz1234 header Xyz-secret-value failed";
        String result = AiMcpUtils.sanitize(text, ImmutableList.of("Xyz-secret-value", "ab"));

        assertFalse(result.contains("p4ssw0rd"), result);
        assertFalse(result.contains("sk-abcdef"), result);
        assertFalse(result.contains("abc.def.ghi"), result);
        assertFalse(result.contains("zzzz1234"), result);
        assertFalse(result.contains("Xyz-secret-value"), result);
        assertTrue(result.contains("host.com/mcp"), result);
        assertEquals("", AiMcpUtils.sanitize(null, ImmutableList.of()));
    }

    @Test
    public void testValidateRemoteUrl() {
        // 本机、内网、公网地址都允许（MCP 由有权限的用户登记）
        for (String url : ImmutableList.of("http://127.0.0.1:8080/mcp", "http://192.168.1.10/mcp", "http://[fd00::1]/mcp",
                "https://8.8.8.8/mcp")) {
            assertDoesNotThrow(() -> AiMcpUtils.validateRemoteUrl(url), url);
        }

        // 调用，并断言异常：只支持 http / https
        assertServiceException(() -> AiMcpUtils.validateRemoteUrl("ftp://example.com/x"),
                MCP_URL_NOT_ALLOWED, "只支持 http / https");
    }

    @Test
    public void testValidateRemoteUrl_userInfo() {
        // 调用，并断言异常：URL 里的用户名、密码会出现在日志、错误信息里，保存与连接时都拒绝，请改用请求头
        assertServiceException(() -> AiMcpUtils.validateRemoteUrl("https://user:pass@example.com/mcp"),
                MCP_URL_NOT_ALLOWED, "地址不允许携带用户名、密码，请改用请求头");
    }

    @Test
    public void testRedactSecrets_onlyKnownValues() {
        List<String> secrets = ImmutableList.of("tok-secret-1", "ab");
        // 已知秘密值被替换；过短的值（避免误伤正常文本）与其他内容保持不变
        assertEquals("echo: *** and ab and https://x.com/a?b=1",
                AiMcpUtils.redactSecrets("echo: tok-secret-1 and ab and https://x.com/a?b=1", secrets));
        assertNull(AiMcpUtils.redactSecrets(null, secrets));
        assertEquals("plain", AiMcpUtils.redactSecrets("plain", null));
    }

    @Test
    public void testRedactSecrets_variants() {
        // 授权头只回显令牌；查询参数值解码后回显
        assertEquals("token *** and ***", AiMcpUtils.redactSecrets("token tk-abcdef123 and a+b/c123",
                ImmutableList.of("Bearer tk-abcdef123", "a%2Bb%2Fc123")));
        // 请求头值 URL 编码后回显
        assertEquals("echo ***", AiMcpUtils.redactSecrets("echo custom+secret", ImmutableList.of("custom secret")));
        // 非法的 URL 编码不影响原值替换
        assertEquals("echo ***", AiMcpUtils.redactSecrets("echo 100%-secret", ImmutableList.of("100%-secret")));
        // 脱敏错误信息同样覆盖只回显令牌的情况
        assertFalse(AiMcpUtils.sanitize("invalid credential tk-abcdef123", ImmutableList.of("Bearer tk-abcdef123"))
                .contains("tk-abcdef123"));
    }

    @Test
    public void testIsPublicHeader() {
        // 协商类公开请求头，忽略大小写
        assertTrue(AiMcpUtils.isPublicHeader("Accept"));
        assertTrue(AiMcpUtils.isPublicHeader("content-type"));
        // 鉴权、自定义请求头仍按秘密处理
        assertFalse(AiMcpUtils.isPublicHeader("Authorization"));
        assertFalse(AiMcpUtils.isPublicHeader("X-Api-Key"));
        assertFalse(AiMcpUtils.isPublicHeader(null));
    }

    @Test
    public void testMaskUrl() {
        // 去掉用户信息、查询参数、锚点，只保留协议、主机、端口、路径
        assertEquals("https://host.com:8443/mcp", AiMcpUtils.maskUrl("https://user:pass@host.com:8443/mcp?api_key=sk-1#frag"));
        assertEquals("http://127.0.0.1/mcp", AiMcpUtils.maskUrl("http://127.0.0.1/mcp"));
        // 无法解析出主机：只去掉查询参数
        assertEquals("relative/mcp", AiMcpUtils.maskUrl("relative/mcp?token=x"));
        assertNull(AiMcpUtils.maskUrl(null));
        assertEquals("", AiMcpUtils.maskUrl(""));
    }

}
