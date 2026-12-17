package cn.iocoder.yudao.module.ai1.util;

import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.enums.agent.AiA2aTypeEnum;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_A2A_CONFIG_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiA2aUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class AiA2aUtilsTest {

    @Test
    public void testValidateConfig_common() {
        assertServiceException(() -> AiA2aUtils.validateConfig(null), AGENT_A2A_CONFIG_INVALID, "请填写连接配置");
        assertServiceException(() -> AiA2aUtils.validateConfig(wellKnown().setType(3)),
                AGENT_A2A_CONFIG_INVALID, "连接方式不正确");
        assertServiceException(() -> AiA2aUtils.validateConfig(wellKnown().setAgentName(" ")),
                AGENT_A2A_CONFIG_INVALID, "Agent 名称不能为空，且不超过 64 个字符");
    }

    @Test
    public void testValidateConfig_wellKnown() {
        // 合法：内网地址、带路径前缀、带鉴权请求头
        AiA2aUtils.validateConfig(wellKnown());
        AiA2aUtils.validateConfig(wellKnown().setBaseUrl("https://agent.example.com/team-a")
                .setRelativeCardPath("/card.json").setAuthHeaders(ImmutableMap.of("Authorization", "Bearer token")));
        // 服务地址
        assertServiceException(() -> AiA2aUtils.validateConfig(wellKnown().setBaseUrl(null)),
                AGENT_A2A_CONFIG_INVALID, "服务地址不能为空，且不超过 500 个字符");
        assertServiceException(() -> AiA2aUtils.validateConfig(wellKnown().setBaseUrl("ftp://agent.example.com")),
                AGENT_A2A_CONFIG_INVALID, "服务地址只支持 http / https");
        assertServiceException(() -> AiA2aUtils.validateConfig(wellKnown().setBaseUrl("http://user:pwd@agent.example.com")),
                AGENT_A2A_CONFIG_INVALID, "服务地址不允许携带用户名、密码，请改用鉴权请求头");
        assertServiceException(() -> AiA2aUtils.validateConfig(wellKnown().setBaseUrl("http://agent.example.com?token=1")),
                AGENT_A2A_CONFIG_INVALID, "服务地址不允许携带查询参数");
        assertServiceException(() -> AiA2aUtils.validateConfig(wellKnown().setBaseUrl("http://agent example.com")),
                AGENT_A2A_CONFIG_INVALID, "服务地址格式不正确");
        // Agent Card 路径
        assertServiceException(() -> AiA2aUtils.validateConfig(wellKnown().setRelativeCardPath("card.json")),
                AGENT_A2A_CONFIG_INVALID, "Agent Card 路径必须以 / 开头，且不超过 200 个字符");
        // 鉴权请求头
        assertServiceException(() -> AiA2aUtils.validateConfig(wellKnown().setAuthHeaders(ImmutableMap.of("X Token", "1"))),
                AGENT_A2A_CONFIG_INVALID, "鉴权请求头的名称不能为空，不能包含空白字符、冒号，且不超过 100 个字符");
        assertServiceException(() -> AiA2aUtils.validateConfig(wellKnown().setAuthHeaders(ImmutableMap.of("X-Token\t", "1"))),
                AGENT_A2A_CONFIG_INVALID, "鉴权请求头的名称不能为空，不能包含空白字符、冒号，且不超过 100 个字符");
        assertServiceException(() -> AiA2aUtils.validateConfig(wellKnown().setAuthHeaders(ImmutableMap.of("X-Token", "a\nb"))),
                AGENT_A2A_CONFIG_INVALID, "鉴权请求头(X-Token)的值不能为空，不能包含换行，且不超过 2000 个字符");
        Map<String, String> headers = new HashMap<>();
        for (int i = 0; i < 21; i++) {
            headers.put("X-Header-" + i, "1");
        }
        assertServiceException(() -> AiA2aUtils.validateConfig(wellKnown().setAuthHeaders(headers)),
                AGENT_A2A_CONFIG_INVALID, "鉴权请求头最多 20 项");
    }

    @Test
    public void testValidateConfig_nacos() {
        AiA2aUtils.validateConfig(nacos(ImmutableMap.of("serverAddr", "127.0.0.1:8848", "namespace", "public")));
        assertServiceException(() -> AiA2aUtils.validateConfig(nacos(null)),
                AGENT_A2A_CONFIG_INVALID, "Nacos 连接参数缺少 serverAddr");
        assertServiceException(() -> AiA2aUtils.validateConfig(nacos(ImmutableMap.of("namespace", "public"))),
                AGENT_A2A_CONFIG_INVALID, "Nacos 连接参数缺少 serverAddr");
        // 只接受连接与鉴权相关的参数
        assertServiceException(() -> AiA2aUtils.validateConfig(nacos(ImmutableMap.of("serverAddr", "127.0.0.1:8848", "logPath", "/tmp"))),
                AGENT_A2A_CONFIG_INVALID, "不支持的 Nacos 连接参数 logPath，可填写：accessKey、clusterName、contextPath、endpoint、"
                        + "endpointPort、namespace、password、secretKey、serverAddr、username");
    }

    @Test
    public void testNormalizeConfig() {
        assertNull(AiA2aUtils.normalizeConfig(null));
        // Well-Known 地址：去掉首尾空白与结尾的 /，补默认路径，鉴权请求头的值原样保留，丢弃 Nacos 的项
        AiAgentDO.A2aConfig wellKnown = AiA2aUtils.normalizeConfig(wellKnown().setAgentName(" 远端助手 ")
                .setBaseUrl(" http://127.0.0.1:8080/ ").setRelativeCardPath(" ")
                .setAuthHeaders(ImmutableMap.of("Authorization", " Bearer token ")).setNacosProperties(ImmutableMap.of("serverAddr", "x")));
        assertEquals("远端助手", wellKnown.getAgentName());
        assertEquals("http://127.0.0.1:8080", wellKnown.getBaseUrl());
        assertEquals("/.well-known/agent-card.json", wellKnown.getRelativeCardPath());
        assertEquals(ImmutableMap.of("Authorization", " Bearer token "), wellKnown.getAuthHeaders());
        assertNull(wellKnown.getNacosProperties());
        // Nacos 注册中心：密码、secretKey 原样保留，丢弃 Well-Known 地址的项
        Map<String, String> properties = ImmutableMap.of("serverAddr", "127.0.0.1:8848", "password", " p@ss ", "secretKey", "sk ");
        AiAgentDO.A2aConfig nacos = AiA2aUtils.normalizeConfig(nacos(properties)
                .setBaseUrl("http://127.0.0.1:8080").setAuthHeaders(ImmutableMap.of("A", "b")));
        assertEquals(properties, nacos.getNacosProperties());
        assertNull(nacos.getBaseUrl());
        assertNull(nacos.getRelativeCardPath());
        assertNull(nacos.getAuthHeaders());
    }

    @Test
    public void testNormalizeConfig_keyWithBlank() {
        // 键名不去空白：「X-Token」与「 X-Token」不会合并成一项，校验时直接拒绝
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Token", "a");
        headers.put(" X-Token", "b");
        AiAgentDO.A2aConfig config = AiA2aUtils.normalizeConfig(wellKnown().setAuthHeaders(headers));
        assertEquals(headers, config.getAuthHeaders());
        assertServiceException(() -> AiA2aUtils.validateConfig(config),
                AGENT_A2A_CONFIG_INVALID, "鉴权请求头的名称不能为空，不能包含空白字符、冒号，且不超过 100 个字符");
        // Nacos 连接参数同样拒绝
        AiAgentDO.A2aConfig nacos = AiA2aUtils.normalizeConfig(nacos(ImmutableMap.of("serverAddr", "127.0.0.1:8848", " password", "x")));
        assertServiceException(() -> AiA2aUtils.validateConfig(nacos),
                AGENT_A2A_CONFIG_INVALID, "Nacos 连接参数的名称不能为空，不能包含空白字符、冒号，且不超过 100 个字符");
    }

    @Test
    public void testGetCardUri() {
        assertEquals("http://127.0.0.1:8080/.well-known/agent-card.json", AiA2aUtils.getCardUri(wellKnown()).toString());
        // 服务地址里的路径前缀保留
        assertEquals("https://agent.example.com/team-a/card.json", AiA2aUtils.getCardUri(wellKnown()
                .setBaseUrl("https://agent.example.com/team-a/").setRelativeCardPath("/card.json")).toString());
    }

    @Test
    public void testGetModelNameAndContextId() {
        assertEquals("a2a:远端助手", AiA2aUtils.getModelName(new AiAgentDO().setName("本地名称").setA2aConfig(wellKnown())));
        assertEquals("a2a:本地名称", AiA2aUtils.getModelName(new AiAgentDO().setName("本地名称")));
        // contextId：同一个会话固定，带上创建时间
        LocalDateTime createTime = LocalDateTime.of(2026, 12, 13, 10, 0, 0);
        AiSessionDO session = new AiSessionDO().setId(8L);
        assertEquals("ai1-session-8", AiA2aUtils.getContextId(session));
        session.setCreateTime(createTime);
        assertEquals("ai1-session-8-" + createTime.atZone(ZoneId.systemDefault()).toEpochSecond(), AiA2aUtils.getContextId(session));
    }

    private static AiAgentDO.A2aConfig wellKnown() {
        return new AiAgentDO.A2aConfig().setType(AiA2aTypeEnum.WELLKNOWN.getType()).setAgentName("远端助手")
                .setBaseUrl("http://127.0.0.1:8080");
    }

    private static AiAgentDO.A2aConfig nacos(Map<String, String> properties) {
        return new AiAgentDO.A2aConfig().setType(AiA2aTypeEnum.NACOS.getType()).setAgentName("远端助手")
                .setNacosProperties(properties);
    }

}
