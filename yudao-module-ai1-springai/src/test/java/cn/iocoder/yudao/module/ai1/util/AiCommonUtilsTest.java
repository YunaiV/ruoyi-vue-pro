package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mock.env.MockEnvironment;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.API_CONFIG_PLACEHOLDER_NOT_RESOLVED;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.MODEL_PROVIDER_URL_NOT_ALLOWED;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.MODEL_PROVIDER_HEADERS_INVALID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

/**
 * {@link AiCommonUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiCommonUtilsTest {

    private static final Integer ENABLE = CommonStatusEnum.ENABLE.getStatus();
    private static final Integer DISABLE = CommonStatusEnum.DISABLE.getStatus();

    @Test
    public void testMaskApiKey() {
        assertNull(AiCommonUtils.maskApiKey(null));
        assertEquals("", AiCommonUtils.maskApiKey(""));
        // 普通密钥：保留前 3 位、后 4 位
        assertEquals("sk-******wxyz", AiCommonUtils.maskApiKey("sk-abcdefghijklmnopqrstuvwxyz"));
        // 短密钥：全部隐藏，不泄露任何字符
        assertEquals("******", AiCommonUtils.maskApiKey("12345678"));
        // 完整的环境变量占位符原样返回；带默认值的占位符可能含密钥，需要脱敏
        assertEquals("${OPENAI_API_KEY}", AiCommonUtils.maskApiKey("${OPENAI_API_KEY}"));
        assertEquals("${O******123}", AiCommonUtils.maskApiKey("${OPENAI_API_KEY:sk-secret-123}"));
    }

    @Test
    public void testIsApiKeyUnchanged() {
        String original = "sk-abcdefghijklmnopqrstuvwxyz";
        assertTrue(AiCommonUtils.isApiKeyUnchanged(null, original));
        assertTrue(AiCommonUtils.isApiKeyUnchanged("", original));
        assertTrue(AiCommonUtils.isApiKeyUnchanged(AiCommonUtils.maskApiKey(original), original));
        assertFalse(AiCommonUtils.isApiKeyUnchanged("sk-new-key-0000", original));
        // 原密钥为空时，提交的新密钥生效
        assertFalse(AiCommonUtils.isApiKeyUnchanged("sk-new-key-0000", null));
    }

    @Test
    public void testIsResourceUsable() {
        // 公开：所有 Agent 可用
        assertTrue(AiCommonUtils.isResourceUsable(ENABLE, true, 1L, 2L));
        // 未公开：只有真实所有者可用；空用户不拥有任何资源，null == null 不算所有者
        assertTrue(AiCommonUtils.isResourceUsable(ENABLE, false, 1L, 1L));
        assertFalse(AiCommonUtils.isResourceUsable(ENABLE, false, 1L, 2L));
        assertFalse(AiCommonUtils.isResourceUsable(ENABLE, false, null, null));
        assertFalse(AiCommonUtils.isResourceUsable(ENABLE, false, null, 2L));
        assertFalse(AiCommonUtils.isResourceUsable(ENABLE, false, 1L, null));
        // 空用户仍可使用公开资源
        assertTrue(AiCommonUtils.isResourceUsable(ENABLE, true, 1L, null));
        // 停用：都不可用
        assertFalse(AiCommonUtils.isResourceUsable(DISABLE, true, 1L, 1L));
        assertFalse(AiCommonUtils.isResourceUsable(DISABLE, false, 1L, 1L));
    }

    @Test
    public void testIsResourcePublic() {
        // 启用且公开：通过
        assertTrue(AiCommonUtils.isResourcePublic(ENABLE, true));
        // 停用、私有（含本人私有，本方法不看所有者）、公开状态为空：拒绝
        assertFalse(AiCommonUtils.isResourcePublic(DISABLE, true));
        assertFalse(AiCommonUtils.isResourcePublic(ENABLE, false));
        assertFalse(AiCommonUtils.isResourcePublic(ENABLE, null));
        assertFalse(AiCommonUtils.isResourcePublic(null, true));
    }

    @Test
    public void testNormalizeHeaders() {
        // 正常：去掉名称首尾空格，保留顺序
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put(" X-Trace ", "1");
        headers.put("Authorization", "${TOKEN}");
        assertEquals(Arrays.asList("X-Trace", "Authorization"), AiCommonUtils.normalizeHeaders(headers).keySet().stream().collect(Collectors.toList()));
        assertNull(AiCommonUtils.normalizeHeaders(null));
        // 异常：忽略大小写重复
        Map<String, String> duplicate = new LinkedHashMap<>();
        duplicate.put("X-Trace", "1");
        duplicate.put("x-trace", "2");
        assertServiceException(() -> AiCommonUtils.normalizeHeaders(duplicate), MODEL_PROVIDER_HEADERS_INVALID);
        // 异常：空名称
        Map<String, String> blank = new LinkedHashMap<>();
        blank.put(" ", "1");
        assertServiceException(() -> AiCommonUtils.normalizeHeaders(blank), MODEL_PROVIDER_HEADERS_INVALID);
    }

    @Test
    public void testBuildRequestHeaders() {
        // 准备参数
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put(" X-Provider ", "provider");
        headers.put("X-Session", "s-{session}");
        headers.put("X-Empty", null);
        headers.put(" ", "ignored");

        // 调用，并断言：有会话编号时替换占位符，名称去掉首尾空格，空值转为空串，空名称跳过
        Map<String, String> withSession = AiCommonUtils.buildRequestHeaders(headers, 42L);
        assertEquals(Arrays.asList("X-Provider", "X-Session", "X-Empty"), withSession.keySet().stream().collect(Collectors.toList()));
        assertEquals("provider", withSession.get("X-Provider"));
        assertEquals("s-42", withSession.get("X-Session"));
        assertEquals("", withSession.get("X-Empty"));
        // 调用，并断言：没有会话编号时跳过带占位符的 Header
        Map<String, String> withoutSession = AiCommonUtils.buildRequestHeaders(headers, null);
        assertEquals(Arrays.asList("X-Provider", "X-Empty"), withoutSession.keySet().stream().collect(Collectors.toList()));
        // 调用，并断言：入参为空时返回空 Map
        assertTrue(AiCommonUtils.buildRequestHeaders(null, 42L).isEmpty());
        assertTrue(AiCommonUtils.buildRequestHeaders(ImmutableMap.of(), 42L).isEmpty());
    }

    @Test
    public void testUsesSessionHeader() {
        assertTrue(AiCommonUtils.usesSessionHeader(ImmutableMap.of("X-Session", "{session}")));
        assertFalse(AiCommonUtils.usesSessionHeader(ImmutableMap.of("X-Provider", "provider")));
        assertFalse(AiCommonUtils.usesSessionHeader(null));
    }

    @Test
    public void testResolveSpringPlaceholders_noPlaceholder() {
        assertEquals("sk-123", AiCommonUtils.resolveSpringPlaceholders("sk-123"));
        assertNull(AiCommonUtils.resolveSpringPlaceholders((String) null));
    }

    // ========== 请求 Header、占位符、供应商地址、长期记忆文本 ==========

    private static final List<String> MEMORY_SECTIONS = ImmutableList.of("用户画像", "偏好习惯", "关键事实", "目标与意图", "近期进展");

    @Test
    public void testNormalizeHeaders_orderAndValues() {
        Map<String, String> input = new LinkedHashMap<>();
        input.put(" X-Z ", "${TEST}");
        input.put("X-A", "{session}");

        Map<String, String> normalized = AiCommonUtils.normalizeHeaders(input);

        // 保留顺序与原值（不解析占位符），不修改入参
        assertInstanceOf(LinkedHashMap.class, normalized);
        assertEquals(ImmutableList.of("X-Z", "X-A"), ImmutableList.copyOf(normalized.keySet()));
        assertEquals("${TEST}", normalized.get("X-Z"));
        assertEquals("{session}", normalized.get("X-A"));
        assertTrue(input.containsKey(" X-Z "));
        assertNotSame(input, normalized);
    }

    @Test
    public void testNormalizeHeaders_invalid() {
        Map<String, String> duplicate = new LinkedHashMap<>();
        duplicate.put("X-Test", "static");
        duplicate.put(" x-test ", "{session}");
        Map<String, String> nullValue = new LinkedHashMap<>();
        nullValue.put("X-Test", null);
        Map<String, String> nullKey = new LinkedHashMap<>();
        nullKey.put(null, "value");

        // 异常信息不回显 Header 值
        for (Map<String, String> input : ImmutableList.of(duplicate, nullValue, nullKey, ImmutableMap.of(" ", "value"))) {
            ServiceException ex = assertThrows(ServiceException.class, () -> AiCommonUtils.normalizeHeaders(input));
            assertEquals(MODEL_PROVIDER_HEADERS_INVALID.getCode(), ex.getCode());
            assertFalse(ex.getMessage().contains("static"));
        }
    }

    @Test
    public void testNormalizeHeaders_nullAndEmpty() {
        assertNull(AiCommonUtils.normalizeHeaders(null));
        assertEquals(ImmutableMap.of(), AiCommonUtils.normalizeHeaders(ImmutableMap.of()));
        assertEquals(ImmutableMap.of("X-Test", ""), AiCommonUtils.normalizeHeaders(ImmutableMap.of("X-Test", "")));
        assertNull(AiCommonUtils.resolveSpringPlaceholders((Map<String, String>) null));
    }

    @Test
    public void testNormalizeHeaders_jsonLength() {
        // 序列化后的 JSON 合计不超过 2000 字符，引号转义也计入长度
        assertEquals(1, AiCommonUtils.normalizeHeaders(ImmutableMap.of("X", StrUtil.repeat("a", 1992))).size());
        assertServiceException(() -> AiCommonUtils.normalizeHeaders(ImmutableMap.of("X", StrUtil.repeat("a", 1993))), MODEL_PROVIDER_HEADERS_INVALID);
        assertServiceException(() -> AiCommonUtils.normalizeHeaders(ImmutableMap.of("X", StrUtil.repeat("\"", 1000))), MODEL_PROVIDER_HEADERS_INVALID);
    }

    @Test
    public void testResolveSpringPlaceholders_unresolved() {
        try (MockedStatic<SpringUtil> spring = mockStatic(SpringUtil.class)) {
            spring.when(() -> SpringUtil.getBean(ConfigurableEnvironment.class)).thenReturn(environment(ImmutableMap.of()));
            // 无法解析时报错，且不回显密钥与原值
            for (String value : ImmutableList.of("literal-private-api-key-${AI_MISSING}", "https://private-token@host/${AI_MISSING}")) {
                ServiceException ex = assertThrows(ServiceException.class, () -> AiCommonUtils.resolveSpringPlaceholders(value));
                assertEquals(API_CONFIG_PLACEHOLDER_NOT_RESOLVED.getCode(), ex.getCode());
                assertFalse(ex.getMessage().contains("private"));
                assertFalse(ex.getMessage().contains(value));
            }
            ServiceException env = assertThrows(ServiceException.class, () ->
                    AiCommonUtils.resolveSpringPlaceholders(ImmutableMap.of("MCP_TOKEN", "private-env-${AI_MISSING}")));
            assertFalse(env.getMessage().contains("private-env"));
        }
    }

    @Test
    public void testResolveSpringPlaceholders_map() {
        try (MockedStatic<SpringUtil> spring = mockStatic(SpringUtil.class)) {
            spring.when(() -> SpringUtil.getBean(ConfigurableEnvironment.class))
                    .thenReturn(environment(ImmutableMap.of("AI_HEADER_TEST", "a\"b\\c")));
            Map<String, String> input = new LinkedHashMap<>();
            input.put("X-Z", "${AI_HEADER_TEST}-{session}");
            input.put("X-A", "unchanged");

            Map<String, String> resolved = AiCommonUtils.resolveSpringPlaceholders(input);

            // 解析环境变量，保留 {session} 占位符与顺序，不修改入参
            assertEquals("a\"b\\c-{session}", resolved.get("X-Z"));
            assertEquals(ImmutableList.of("X-Z", "X-A"), ImmutableList.copyOf(resolved.keySet()));
            assertEquals("${AI_HEADER_TEST}-{session}", input.get("X-Z"));
            ServiceException ex = assertThrows(ServiceException.class, () ->
                    AiCommonUtils.resolveSpringPlaceholders(ImmutableMap.of("X-Test", "literal-secret-${AI_MISSING_HEADER_TEST}")));
            assertEquals(API_CONFIG_PLACEHOLDER_NOT_RESOLVED.getCode(), ex.getCode());
            assertFalse(ex.getMessage().contains("literal-secret"));
        }
    }

    @Test
    public void testResolveSpringPlaceholders_onlySystemEnvironment() {
        try (MockedStatic<SpringUtil> spring = mockStatic(SpringUtil.class)) {
            // 准备参数：配置文件里的服务端配置，与操作系统环境变量
            MockEnvironment environment = environment(ImmutableMap.of("OPENAI_API_KEY", "sk-from-env", "CORP_KEY", "corp-secret"));
            environment.setProperty("spring.datasource.password", "db-secret-pass");
            environment.setProperty("DB_PASSWORD_IN_YAML", "yaml-secret");
            spring.when(() -> SpringUtil.getBean(ConfigurableEnvironment.class)).thenReturn(environment);

            // 调用，并断言：任意环境变量名都可解析，支持默认值
            assertEquals("sk-from-env", AiCommonUtils.resolveSpringPlaceholders("${OPENAI_API_KEY}"));
            assertEquals("Bearer corp-secret", AiCommonUtils.resolveSpringPlaceholders("Bearer ${CORP_KEY}"));
            assertEquals("dft", AiCommonUtils.resolveSpringPlaceholders("${AI_NOT_DEFINED:dft}"));
            // 调用，并断言：配置文件里的配置不读取，且错误信息不含配置值
            for (String value : ImmutableList.of("${spring.datasource.password}", "${DB_PASSWORD_IN_YAML}",
                    "${AI_X:${spring.datasource.password}}", "${")) {
                ServiceException ex = assertThrows(ServiceException.class, () -> AiCommonUtils.resolveSpringPlaceholders(value), value);
                assertEquals(API_CONFIG_PLACEHOLDER_NOT_RESOLVED.getCode(), ex.getCode(), value);
                assertFalse(ex.getMessage().contains("db-secret-pass"));
                assertFalse(ex.getMessage().contains("yaml-secret"));
            }
        }
    }

    @Test
    public void testValidateProviderUrl() {
        // 管理员配置的供应商：允许本机、内网（Ollama、vLLM 等本地部署）
        for (String url : ImmutableList.of("http://127.0.0.1:11434", "http://192.168.1.10:8000/v1", "https://api.openai.com/v1",
                "http://[fd00::1]/")) {
            assertDoesNotThrow(() -> AiCommonUtils.validateProviderUrl(url), url);
        }
        // 只支持 http(s)
        for (String url : ImmutableList.of("file:///etc/passwd", "gopher://127.0.0.1", "127.0.0.1:11434", "")) {
            assertErrorCode(() -> AiCommonUtils.validateProviderUrl(url), MODEL_PROVIDER_URL_NOT_ALLOWED);
        }
    }

    @Test
    public void testNormalizeOpenAiModelListBaseUrl() {
        // 只有域名时补 /v1；去掉末尾的 /；有路径时保留
        assertEquals("http://127.0.0.1:11434/v1", AiCommonUtils.normalizeOpenAiModelListBaseUrl("http://127.0.0.1:11434"));
        assertEquals("http://127.0.0.1:11434/v1", AiCommonUtils.normalizeOpenAiModelListBaseUrl("http://127.0.0.1:11434/"));
        assertEquals("https://api.example.com/proxy/v1", AiCommonUtils.normalizeOpenAiModelListBaseUrl("https://api.example.com/proxy/v1/"));
    }

    private static MockEnvironment environment(Map<String, Object> systemEnvironment) {
        MockEnvironment environment = new MockEnvironment();
        environment.getPropertySources().addLast(new MapPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, systemEnvironment));
        return environment;
    }

    @Test
    public void testNormalizeMemoryMarkdown_sections() {
        // 标题与内容压成一行时拆开，不同维度之间空一行
        assertEquals("## 用户画像\n- 后端工程师\n\n## 偏好习惯\n- 简洁回答",
                AiCommonUtils.normalizeMemoryMarkdown("##用户画像-后端工程师##偏好习惯-简洁回答", MEMORY_SECTIONS));
        // 统一换行，合并多余空行
        assertEquals("## 用户画像\n- 程序员\n\n## 关键事实\n- 住在北京",
                AiCommonUtils.normalizeMemoryMarkdown(" ## 用户画像\r\n-程序员\r\n\r\n\r\n## 关键事实\r- 住在北京 ", MEMORY_SECTIONS));
    }

    @Test
    public void testNormalizeMemoryMarkdown_keepsFacts() {
        // C#、#123、URL 锚点、中文破折号都是用户事实，不能被拆开
        String content = "## 关键事实\n- 主力语言 C#，工单#123，文档 https://a.cn/doc#part\n- 常驻北京—上海，周期 3–5 天";
        assertEquals(content, AiCommonUtils.normalizeMemoryMarkdown(content, MEMORY_SECTIONS));
        // 非固定维度的行内标题不拆行
        assertEquals("## 关键事实\n- 标签##其他", AiCommonUtils.normalizeMemoryMarkdown("## 关键事实\n- 标签##其他", MEMORY_SECTIONS));
    }

    @Test
    public void testNormalizeMemoryMarkdown_inlineList() {
        // 非 ASCII 字符后紧跟 ASCII「-」，拆成列表项；ASCII 字符之间的「-」不拆
        assertEquals("## 偏好习惯\n- 口吻正式\n- 开场先问候",
                AiCommonUtils.normalizeMemoryMarkdown("## 偏好习惯\n- 口吻正式-开场先问候", MEMORY_SECTIONS));
        assertEquals("## 关键事实\n- 使用 spring-boot", AiCommonUtils.normalizeMemoryMarkdown("## 关键事实\n- 使用 spring-boot", MEMORY_SECTIONS));
    }

    @Test
    public void testNormalizeMemoryMarkdown_blank() {
        assertNull(AiCommonUtils.normalizeMemoryMarkdown(null, MEMORY_SECTIONS));
        assertEquals(" ", AiCommonUtils.normalizeMemoryMarkdown(" ", MEMORY_SECTIONS));
    }

    @Test
    public void testLimitLength() {
        // 先去除首尾空白，未超长时不截断
        assertEquals("用户喜欢", AiCommonUtils.limitLength("  用户喜欢 \n", 4));
        // 下标 4、5 的 char 是同一个 emoji，截断不拆开代理对
        assertEquals("用户喜欢", AiCommonUtils.limitLength("用户喜欢😀表情", 5));
        assertEquals("用户喜欢😀", AiCommonUtils.limitLength("用户喜欢😀表情", 6));
        assertEquals("用户喜欢😀表", AiCommonUtils.limitLength("用户喜欢😀表情", 7));
        // 为空时原样返回
        assertNull(AiCommonUtils.limitLength(null, 5));
        assertEquals(" ", AiCommonUtils.limitLength(" ", 5));
    }

    private static void assertErrorCode(org.junit.jupiter.api.function.Executable executable, cn.iocoder.yudao.framework.common.exception.ErrorCode errorCode) {
        ServiceException ex = assertThrows(ServiceException.class, executable);
        assertEquals(errorCode.getCode(), ex.getCode());
    }

}
