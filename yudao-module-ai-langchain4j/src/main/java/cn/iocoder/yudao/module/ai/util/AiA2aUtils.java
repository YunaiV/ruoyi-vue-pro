package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.enums.agent.AiA2aTypeEnum;
import com.google.common.collect.ImmutableSet;

import java.net.URI;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.AGENT_A2A_CONFIG_INVALID;

/**
 * AI Agent 远端 A2A 的工具类：连接配置的校验与整理、会话对应的 contextId
 *
 * @author 芋道源码
 */
public class AiA2aUtils {

    /**
     * 消息里「模型」一栏的前缀：远端 A2A 的回复没有本地模型，记为 a2a:{Agent 名称}
     */
    public static final String MODEL_PREFIX = "a2a:";

    /**
     * 各项的长度、数量上限
     */
    private static final int AGENT_NAME_MAX_LENGTH = 64;
    /**
     * 服务地址的最大长度
     */
    private static final int BASE_URL_MAX_LENGTH = 500;
    /**
     * AgentCard 路径的最大长度
     */
    private static final int CARD_PATH_MAX_LENGTH = 200;
    /**
     * 键值配置的最多条数
     */
    private static final int ENTRY_MAX_COUNT = 20;
    /**
     * 键值配置中键的最大长度
     */
    private static final int ENTRY_KEY_MAX_LENGTH = 100;
    /**
     * 键值配置中值的最大长度
     */
    private static final int ENTRY_VALUE_MAX_LENGTH = 2000;

    /**
     * Nacos 连接参数：服务端地址，必填
     */
    private static final String NACOS_SERVER_ADDR = "serverAddr";
    /**
     * 允许填写的 Nacos 连接参数：只放开连接与鉴权相关的，不接受其它客户端参数
     */
    private static final Set<String> NACOS_PROPERTY_NAMES = ImmutableSet.of(NACOS_SERVER_ADDR, "namespace", "username", "password",
            "accessKey", "secretKey", "endpoint", "endpointPort", "contextPath", "clusterName");

    /**
     * 获得写入消息的模型名：a2a:{Agent 名称}
     *
     * @param agent 远端 A2A 的 Agent
     * @return 模型名
     */
    public static String getModelName(AiAgentDO agent) {
        AiAgentDO.A2aConfig config = agent.getA2aConfig();
        return MODEL_PREFIX + (config != null && StrUtil.isNotBlank(config.getAgentName()) ? config.getAgentName() : agent.getName());
    }

    /**
     * 获得会话对应的 A2A contextId：同一个会话的多轮提问使用同一个，远端按它串联上下文
     *
     * 带上会话的创建时间，避免多套部署连接同一个远端时，相同的会话编号串到一起
     *
     * @param session 会话
     * @return contextId
     */
    public static String getContextId(AiSessionDO session) {
        String contextId = "ai-session-" + session.getId();
        if (session.getCreateTime() == null) {
            return contextId;
        }
        return contextId + "-" + session.getCreateTime().atZone(ZoneId.systemDefault()).toEpochSecond();
    }

    /**
     * 获得 Agent Card 的完整地址：服务地址 + Agent Card 路径
     *
     * @param config 连接配置，连接方式为 Well-Known 地址
     * @return Agent Card 地址
     */
    public static URI getCardUri(AiAgentDO.A2aConfig config) {
        return URI.create(StrUtil.removeSuffix(config.getBaseUrl(), "/")
                + StrUtil.blankToDefault(config.getRelativeCardPath(), AiAgentDO.A2aConfig.RELATIVE_CARD_PATH_DEFAULT));
    }

    /**
     * 校验连接配置
     *
     * 服务地址只允许 http / https，不允许携带用户名、密码；与 MCP 的远程地址一致，允许内网地址
     *
     * @param config 连接配置
     */
    public static void validateConfig(AiAgentDO.A2aConfig config) {
        if (config == null) {
            throw exception(AGENT_A2A_CONFIG_INVALID, "请填写连接配置");
        }
        if (!ArrayUtil.contains(AiA2aTypeEnum.ARRAYS, config.getType())) {
            throw exception(AGENT_A2A_CONFIG_INVALID, "连接方式不正确");
        }
        if (StrUtil.isBlank(config.getAgentName()) || config.getAgentName().length() > AGENT_NAME_MAX_LENGTH) {
            throw exception(AGENT_A2A_CONFIG_INVALID, "Agent 名称不能为空，且不超过 " + AGENT_NAME_MAX_LENGTH + " 个字符");
        }
        // 情况一：Nacos 注册中心
        if (AiA2aTypeEnum.isNacos(config.getType())) {
            Map<String, String> properties = config.getNacosProperties();
            if (properties == null || StrUtil.isBlank(properties.get(NACOS_SERVER_ADDR))) {
                throw exception(AGENT_A2A_CONFIG_INVALID, "Nacos 连接参数缺少 " + NACOS_SERVER_ADDR);
            }
            validateEntries("Nacos 连接参数", properties);
            properties.keySet().stream().filter(name -> !NACOS_PROPERTY_NAMES.contains(name)).findFirst().ifPresent(name -> {
                throw exception(AGENT_A2A_CONFIG_INVALID, "不支持的 Nacos 连接参数 " + name
                        + "，可填写：" + CollUtil.join(CollUtil.sort(NACOS_PROPERTY_NAMES, String::compareTo), "、"));
            });
            return;
        }
        // 情况二：Well-Known 地址
        validateBaseUrl(config.getBaseUrl());
        String cardPath = config.getRelativeCardPath();
        if (StrUtil.isNotBlank(cardPath) && (!cardPath.startsWith("/") || cardPath.length() > CARD_PATH_MAX_LENGTH)) {
            throw exception(AGENT_A2A_CONFIG_INVALID, "Agent Card 路径必须以 / 开头，且不超过 " + CARD_PATH_MAX_LENGTH + " 个字符");
        }
        try {
            getCardUri(config);
        } catch (IllegalArgumentException e) {
            throw exception(AGENT_A2A_CONFIG_INVALID, "Agent Card 路径格式不正确");
        }
        validateEntries("鉴权请求头", config.getAuthHeaders());
    }

    /**
     * 校验服务地址：http / https，带主机名，不带用户名、密码、查询参数和锚点
     *
     * @param baseUrl 服务地址
     */
    private static void validateBaseUrl(String baseUrl) {
        if (StrUtil.isBlank(baseUrl) || baseUrl.length() > BASE_URL_MAX_LENGTH) {
            throw exception(AGENT_A2A_CONFIG_INVALID, "服务地址不能为空，且不超过 " + BASE_URL_MAX_LENGTH + " 个字符");
        }
        URI uri;
        try {
            uri = URI.create(baseUrl);
        } catch (IllegalArgumentException e) {
            throw exception(AGENT_A2A_CONFIG_INVALID, "服务地址格式不正确");
        }
        if (!StrUtil.equalsAnyIgnoreCase(uri.getScheme(), "http", "https")) {
            throw exception(AGENT_A2A_CONFIG_INVALID, "服务地址只支持 http / https");
        }
        if (StrUtil.isBlank(uri.getHost())) {
            throw exception(AGENT_A2A_CONFIG_INVALID, "服务地址缺少主机名");
        }
        if (uri.getRawUserInfo() != null) {
            throw exception(AGENT_A2A_CONFIG_INVALID, "服务地址不允许携带用户名、密码，请改用鉴权请求头");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw exception(AGENT_A2A_CONFIG_INVALID, "服务地址不允许携带查询参数");
        }
    }

    /**
     * 校验键值项（鉴权请求头、Nacos 连接属性）：数量、名称与值的长度，不能包含换行等会破坏请求头的字符
     *
     * @param name    配置项名称，用于提示
     * @param entries 键值项，可为空
     */
    private static void validateEntries(String name, Map<String, String> entries) {
        if (MapUtil.isEmpty(entries)) {
            return;
        }
        if (entries.size() > ENTRY_MAX_COUNT) {
            throw exception(AGENT_A2A_CONFIG_INVALID, name + "最多 " + ENTRY_MAX_COUNT + " 项");
        }
        entries.forEach((key, value) -> {
            if (StrUtil.isBlank(key) || key.length() > ENTRY_KEY_MAX_LENGTH || StrUtil.containsBlank(key) || StrUtil.contains(key, ':')) {
                throw exception(AGENT_A2A_CONFIG_INVALID, name + "的名称不能为空，不能包含空白字符、冒号，且不超过 "
                        + ENTRY_KEY_MAX_LENGTH + " 个字符");
            }
            if (StrUtil.isBlank(value) || value.length() > ENTRY_VALUE_MAX_LENGTH || StrUtil.containsAny(value, '\r', '\n')) {
                throw exception(AGENT_A2A_CONFIG_INVALID, name + "(" + key + ")的值不能为空，不能包含换行，且不超过 "
                        + ENTRY_VALUE_MAX_LENGTH + " 个字符");
            }
        });
    }

    /**
     * 整理连接配置：Agent 名称、服务地址、Agent Card 路径去掉首尾空白，只保留当前连接方式使用的项，Agent Card 路径为空时补默认值
     *
     * 鉴权请求头、Nacos 连接参数的键值原样保留：值可能是密码、密钥等凭证，不能裁剪；键名带空白时由 {@link #validateConfig} 拒绝
     *
     * @param config 连接配置，可为空
     * @return 整理后的连接配置；入参为空时返回空
     */
    public static AiAgentDO.A2aConfig normalizeConfig(AiAgentDO.A2aConfig config) {
        if (config == null) {
            return null;
        }
        AiAgentDO.A2aConfig result = new AiAgentDO.A2aConfig().setType(config.getType()).setAgentName(StrUtil.trim(config.getAgentName()));
        if (AiA2aTypeEnum.isNacos(config.getType())) {
            return result.setNacosProperties(copyEntries(config.getNacosProperties()));
        }
        return result.setBaseUrl(StrUtil.removeSuffix(StrUtil.trim(config.getBaseUrl()), "/"))
                .setRelativeCardPath(StrUtil.blankToDefault(StrUtil.trim(config.getRelativeCardPath()),
                        AiAgentDO.A2aConfig.RELATIVE_CARD_PATH_DEFAULT))
                .setAuthHeaders(copyEntries(config.getAuthHeaders()));
    }

    /**
     * 复制键值项，键值原样保留，保持原顺序
     *
     * @param entries 键值项，可为空
     * @return 复制后的键值项；入参为空时返回 null
     */
    private static Map<String, String> copyEntries(Map<String, String> entries) {
        if (MapUtil.isEmpty(entries)) {
            return null;
        }
        return new LinkedHashMap<>(entries);
    }

}
