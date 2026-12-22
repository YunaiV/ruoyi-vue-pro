package cn.iocoder.yudao.module.ai.service.mcp;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.thread.ThreadUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.ai.controller.admin.mcp.vo.AiMcpConnectRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.mcp.vo.AiMcpPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.mcp.vo.AiMcpSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.mcp.vo.AiMcpTestReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.mcp.AiMcpDO;
import cn.iocoder.yudao.module.ai.dal.mysql.mcp.AiMcpMapper;
import cn.iocoder.yudao.module.ai.enums.AiPermissionConstants;
import cn.iocoder.yudao.module.ai.enums.mcp.AiMcpTransportEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import cn.iocoder.yudao.module.ai.util.AiMcpUtils;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.RemovalListener;
import com.google.common.cache.RemovalListeners;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.client.transport.customizer.McpSyncHttpClientRequestCustomizer;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpClientTransport;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.time.Duration;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Predicate;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.addIfNotBlank;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI MCP 服务 Service 实现类
 *
 * 1. 管理：我的、市场、控制台的增删改查与公开
 * 2. 运行时（官方 Java MCP SDK）：连接、列举工具、调用工具、连通测试。传输层为 http（Streamable HTTP）/ stdio（本地进程），
 *    传输方式以 {@link AiMcpDO#getTransport()} 列为准，其余参数取自 config JSON（缺失时回退平铺列）；
 *    客户端与工具列表按 MCP 编号 + 配置指纹缓存，配置变化时重建并关闭旧连接，闲置超时自动关闭
 *
 * 注意：stdio 会在服务器上启动本地进程，多租户不可信部署需自行评估
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiMcpServiceImpl implements AiMcpService {

    /**
     * 默认的单次请求超时时间，单位：毫秒
     */
    private static final long DEFAULT_REQUEST_TIMEOUT_MS = 60_000L;
    /**
     * 远程服务默认的消息端点
     */
    private static final String DEFAULT_HTTP_ENDPOINT = "/mcp";
    /**
     * 缓存 key 分隔符
     */
    private static final String KEY_SEPARATOR = ":";
    /**
     * 缓存的闲置过期时间：超过该时间未使用的客户端自动关闭，释放连接与子进程
     *
     * 多节点下，其他节点删除 MCP 后，本节点的残留客户端也依赖该过期释放
     */
    private static final Duration CACHE_EXPIRE_AFTER_ACCESS = Duration.ofMinutes(30);
    /**
     * 工具结果的默认最大字符数（未注入配置时）
     */
    private static final int DEFAULT_MAX_RESULT_LENGTH = 100_000;
    /**
     * 默认允许的占位符前缀（未注入配置时）
     */
    private static final List<String> DEFAULT_PLACEHOLDER_PREFIXES = Collections.singletonList("MCP_");
    /**
     * 连通测试的单次请求超时上限：取 MCP 配置与该值的较小者，避免新增、编辑弹窗里的测试长时间阻塞
     */
    private static final long TEST_MAX_REQUEST_TIMEOUT_MS = 30_000L;
    /**
     * 客户端初始化（initialize 握手）超时：连通测试、运行时建连共用
     */
    private static final Duration INITIALIZATION_TIMEOUT = Duration.ofSeconds(15);

    @Resource
    private AiMcpMapper mcpMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiAgentService agentService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @Resource
    private YudaoAiProperties aiProperties;

    /**
     * 列举工具失败的 MCP：MCP 编号 → 跳过截止时刻（毫秒）；期间会话直接跳过该服务，避免每轮都等待超时
     */
    private final Map<Long, Long> failureSkipUntil = new ConcurrentHashMap<>();

    /**
     * 关闭被淘汰客户端的线程：等在途请求结束后再关闭，不阻塞淘汰方，也避免与建连锁形成锁顺序死锁
     */
    private final ExecutorService closeExecutor = Executors.newCachedThreadPool(
            ThreadUtil.newNamedThreadFactory("ai-mcp-close-", true));
    /**
     * 客户端缓存：MCP 编号:配置指纹 → 客户端
     *
     * key 带上配置指纹，配置变化后自然命中不到旧客户端，不需要额外的缓存项对象
     */
    private final Cache<String, McpSyncClient> clientCache = CacheBuilder.newBuilder()
            .expireAfterAccess(CACHE_EXPIRE_AFTER_ACCESS)
            .removalListener(RemovalListeners.asynchronous((RemovalListener<String, McpSyncClient>)
                    notification -> closeWhenIdle(notification.getValue()), closeExecutor))
            .build();
    /**
     * 工具列表缓存：MCP 编号:配置指纹 → 工具列表
     */
    private final Cache<String, List<McpSchema.Tool>> toolsCache = CacheBuilder.newBuilder()
            .expireAfterAccess(CACHE_EXPIRE_AFTER_ACCESS)
            .build();
    /**
     * 按 MCP 串行建连的锁，避免不同服务的初始化互相阻塞
     *
     * 弱引用值：没有线程持有时可被回收，不随登记过的 MCP 数量无限增长；持有期间引用仍在，同一 MCP 拿到的是同一把锁
     */
    private final ConcurrentMap<Long, Object> clientLocks = CacheBuilder.newBuilder().weakValues().<Long, Object>build().asMap();

    @Override
    public AiMcpDO getMcp(Long id) {
        return mcpMapper.selectById(id);
    }

    @Override
    public PageResult<AiMcpDO> getMcpPage(AiMcpPageReqVO pageReqVO) {
        return mcpMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AiMcpDO> getMcpList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return mcpMapper.selectByIds(ids);
    }

    @Override
    public AiMcpConnectRespVO testMcpConnect(AiMcpTestReqVO reqVO) {
        // 1. 校验并归一化连接配置：与保存相同的校验
        AiMcpDO mcp = BeanUtils.toBean(reqVO, AiMcpDO.class);
        buildMcp(mcp);

        // 2. 按连接配置实时测试
        return testConnect(mcp);
    }

    // ========== 我的、市场 ==========

    @Override
    public Long createMcpMy(AiMcpSaveReqVO createReqVO, Long userId) {
        // 1. 按当前连接配置实时测试，允许的工具须都在服务端返回的工具中；不信任客户端提交的工具清单
        validateMcpName(createReqVO.getName());
        AiMcpDO mcp = buildMcp(BeanUtils.toBean(createReqVO, AiMcpDO.class)).setId(null).setUserId(userId).setPublicStatus(false);
        List<AiMcpDO.Tool> toolSchemas = validateAllowedToolsByConnect(mcp, createReqVO.getAllowedTools());
        validateConfirmTools(createReqVO.getConfirmTools(), createReqVO.getAllowedTools());
        mcp.setToolSchemas(toolSchemas).setAllowedTools(createReqVO.getAllowedTools())
                .setConfirmTools(createReqVO.getConfirmTools());

        // 2. 一次保存 MCP、工具快照与允许的工具
        mcpMapper.insert(mcp);
        return mcp.getId();
    }

    @Override
    public void updateMcpMy(AiMcpSaveReqVO updateReqVO, Long userId) {
        // 1. 校验所有者；公开后仍可编辑，不做公开期锁定
        AiMcpDO oldMcp = validateMcpEditable(updateReqVO.getId(), userId);

        // 2. 只更新允许的工具：不要求、也不覆盖连接配置
        if (updateReqVO.isAllowedToolsOnly()) {
            if (updateReqVO.getAllowedTools() != null) {
                validateAllowedTools(updateReqVO.getAllowedTools(), oldMcp.getToolSchemas());
            }
            // 需确认的工具跟随允许的工具：提交了则校验，未提交则去掉不再允许的
            List<String> confirmTools = buildConfirmTools(updateReqVO.getConfirmTools(), oldMcp.getConfirmTools(),
                    ObjUtil.defaultIfNull(updateReqVO.getAllowedTools(), oldMcp.getAllowedTools()));
            if (updateReqVO.getAllowedTools() != null || confirmTools != null) {
                mcpMapper.updateById(new AiMcpDO().setId(oldMcp.getId()).setAllowedTools(updateReqVO.getAllowedTools())
                        .setConfirmTools(confirmTools));
            }
            return;
        }

        // 3. 完整编辑：归属、公开状态不允许通过更新修改；切换为本地时服务地址为空，由 updateForSave 主动置空
        validateMcpName(updateReqVO.getName());
        AiMcpDO updateObj = buildMcp(BeanUtils.toBean(updateReqVO, AiMcpDO.class)).setUserId(null).setPublicStatus(null);
        boolean connectionChanged = isConnectionChanged(oldMcp, updateObj);
        List<String> allowedTools = updateReqVO.getAllowedTools();
        if (connectionChanged && CollUtil.isEmpty(allowedTools)) {
            // 3.1 连接配置变化、未勾选工具（未重新测试直接保存）：清空工具快照与允许清单，所有者重新测试、勾选后才可使用工具
            updateObj.setAllowedTools(new ArrayList<>());
        } else if (connectionChanged || (allowedTools != null && !convertSet(
                oldMcp.getToolSchemas(), AiMcpDO.Tool::getName).containsAll(allowedTools))) {
            // 3.2 用新配置测试后勾选，或勾选了已保存快照外的工具：按当前连接配置实时校验，同时刷新工具快照
            updateObj.setToolSchemas(validateAllowedToolsByConnect(updateObj, allowedTools)).setAllowedTools(allowedTools);
        } else {
            // 3.3 在已保存的工具快照内勾选（上一分支已按快照做过集合校验）；为 null 时不更新该列，保持原值
            updateObj.setAllowedTools(allowedTools);
        }
        // 3.4 需确认的工具跟随保存后的允许工具
        updateObj.setConfirmTools(buildConfirmTools(updateReqVO.getConfirmTools(), oldMcp.getConfirmTools(),
                ObjUtil.defaultIfNull(updateObj.getAllowedTools(), oldMcp.getAllowedTools())));
        mcpMapper.updateForSave(updateObj, connectionChanged && updateObj.getToolSchemas() == null);

        // 4. 释放本节点的旧连接，下次使用时按新配置重建
        evict(updateReqVO.getId());
    }

    @Override
    public void deleteMcpMy(Long id, Long userId) {
        // 1.1 校验所有者
        validateMcpEditable(id, userId);
        // 1.2 校验没有被 Agent 使用
        if (agentService.getAgentCountByMcpIds(Collections.singleton(id)) > 0) {
            throw exception(MCP_USED_BY_AGENT);
        }

        // 2. 删除
        mcpMapper.deleteById(id);

        // 3. 释放本节点的连接与子进程；其他节点的闲置连接按访问过期自动释放
        evict(id);
    }

    /**
     * 校验 MCP 存在，且由该用户创建
     */
    @VisibleForTesting
    AiMcpDO validateMcpEditable(Long id, Long userId) {
        AiMcpDO mcp = validateMcpExists(id);
        if (userId == null || ObjUtil.notEqual(mcp.getUserId(), userId)) {
            throw exception(MCP_NOT_OWNER);
        }
        return mcp;
    }

    @Override
    public void updateMcpPublicStatus(Long id, Boolean publicStatus) {
        // 1.1 校验存在
        AiMcpDO mcp = validateMcpExists(id);
        // 1.2 校验上架条件：启用，且所有者已勾选允许的工具（工具快照只在测试连接成功时写入）；下架不校验
        if (Boolean.TRUE.equals(publicStatus) && (!CommonStatusEnum.isEnable(mcp.getStatus())
                || CollUtil.isEmpty(mcp.getAllowedTools()))) {
            throw exception(MCP_PUBLIC_CONDITION_NOT_MET);
        }

        // 2. 更新公开状态
        mcpMapper.updateById(new AiMcpDO().setId(id).setPublicStatus(publicStatus));
    }

    @Override
    public List<AiMcpDO> getUsableMcpList(Long userId) {
        return mcpMapper.selectListByStatusAndOwnerOrPublic(CommonStatusEnum.ENABLE.getStatus(), userId);
    }

    @Override
    public void validateMcpListUsable(Collection<Long> ids, Long userId) {
        validateMcpList(ids, mcp -> isMcpUsable(mcp, userId));
    }

    @Override
    public void validateMcpListPublic(Collection<Long> ids) {
        validateMcpList(ids, mcp -> AiCommonUtils.isResourcePublic(mcp.getStatus(), mcp.getPublicStatus()));
    }

    /**
     * 逐个校验 MCP 存在且满足条件；不满足时抛出资源不可用
     */
    @VisibleForTesting
    void validateMcpList(Collection<Long> ids, Predicate<AiMcpDO> predicate) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        List<AiMcpDO> list = mcpMapper.selectByIds(ids);
        for (Long id : ids) {
            AiMcpDO mcp = CollUtil.findOne(list, item -> ObjUtil.equals(item.getId(), id));
            if (mcp == null || !predicate.test(mcp)) {
                throw exception(AGENT_RESOURCE_NOT_ACCESSIBLE, "MCP", mcp != null ? mcp.getName() : id);
            }
        }
    }

    @Override
    public List<AiMcpDO> getUsableMcpList(AiAgentDO agent, Long userId) {
        // 1. 获取 Agent 绑定的 MCP
        if (agent == null || CollUtil.isEmpty(agent.getMcpIds())) {
            return Collections.emptyList();
        }
        List<AiMcpDO> list = getMcpList(agent.getMcpIds());
        // 2. 按会话用户过滤：启用，且本人所有或已公开（内存过滤，不复用「为空表示管理后台」的列表查询语义）
        return filterList(list, mcp -> isMcpUsable(mcp, userId));
    }

    @Override
    public AiMcpDO validateToolCallable(AiAgentDO agent, Long userId, Long mcpId, String toolName) {
        // 1. 校验 Agent 仍绑定该 MCP：每次调用都以库中最新状态复查，会话期间解绑、关闭 MCP 能力立即生效
        AiAgentDO latestAgent = agent != null && agent.getId() != null ? agentService.getAgent(agent.getId()) : agent;
        if (latestAgent == null || !latestAgent.getMcpEnabled()
                || !CollUtil.contains(latestAgent.getMcpIds(), mcpId)) {
            throw exception(MCP_TOOL_NOT_CALLABLE, toolName, "Agent 已不再绑定该 MCP");
        }
        // 2. 校验 MCP 仍存在、启用，且对会话用户可见：禁用、下架立即生效
        AiMcpDO mcp = mcpMapper.selectById(mcpId);
        if (mcp == null || !isMcpUsable(mcp, userId)) {
            throw exception(MCP_TOOL_NOT_CALLABLE, toolName, "MCP 已删除、禁用或不再对你可见");
        }
        // 3. 校验工具仍在允许清单内：收回工具立即生效
        if (!CollUtil.contains(mcp.getAllowedTools(), toolName)) {
            throw exception(MCP_TOOL_NOT_CALLABLE, toolName, "工具不在允许清单内");
        }
        return mcp;
    }

    /**
     * MCP 是否可被该用户使用：启用，且已公开或属于该用户
     */
    private static boolean isMcpUsable(AiMcpDO mcp, Long userId) {
        return AiCommonUtils.isResourceUsable(mcp.getStatus(), mcp.getPublicStatus(), mcp.getUserId(), userId);
    }

    /**
     * 校验名称不为空白：VO 只校验非空，全是空格的名称在列表、Agent 绑定里无法辨认
     */
    @VisibleForTesting
    static void validateMcpName(String name) {
        if (StrUtil.isBlank(name)) {
            throw invalidParamException("名称不能为空");
        }
    }

    /**
     * 校验 MCP 存在
     */
    @VisibleForTesting
    AiMcpDO validateMcpExists(Long id) {
        AiMcpDO mcp = mcpMapper.selectById(id);
        if (mcp == null) {
            throw exception(MCP_NOT_EXISTS);
        }
        return mcp;
    }

    /**
     * 校验并归一化 MCP 配置，保证传输方式、config、平铺列一致：
     * 1. 传输方式以 transport 列为准，写回 config 的 transport 字段
     * 2. 远程：服务地址优先取平铺列，为空时取 config.url；请求头以平铺列为准，统一写回 config
     * 3. 本地：需平台开启 stdio，config 必须包含 command，服务地址置空，请求头置为空集合
     *
     * 保存、测试连接各自将请求 VO 转为 DO 后调用，直接在传入的 DO 上归一化并返回
     */
    private AiMcpDO buildMcp(AiMcpDO mcp) {
        // 1.1 解析 config
        Map<String, Object> config = new LinkedHashMap<>();
        if (StrUtil.isNotBlank(mcp.getConfig())) {
            Map<String, Object> configMap = JsonUtils.parseMap(mcp.getConfig());
            if (configMap == null) {
                throw exception(MCP_CONFIG_INVALID);
            }
            config.putAll(configMap);
        }
        // 1.2 传输方式以列为准
        config.put("transport", mcp.getTransport());

        // 2. 按传输方式校验必填项
        String url = StrUtil.blankToDefault(mcp.getUrl(), MapUtil.getStr(config, "url"));
        Map<String, String> headers = mcp.getHeaders();
        if (AiMcpTransportEnum.isStdio(mcp.getTransport())) {
            // 本地进程会在服务器上启动命令：平台开关默认关闭，开启后还需要单列的 ai:mcp:stdio 权限（服务端校验）
            if (!aiProperties.getMcp().getStdioEnabled()) {
                throw exception(MCP_STDIO_DISABLED);
            }
            if (!securityFrameworkService.hasPermission(AiPermissionConstants.MCP_STDIO)) {
                throw exception(MCP_STDIO_FORBIDDEN);
            }
            if (StrUtil.isBlank(MapUtil.getStr(config, "command"))) {
                throw exception(MCP_COMMAND_REQUIRED);
            }
            // 本地进程不使用地址、请求头：请求头保存为空集合，避免从远程切换时残留旧鉴权
            url = null;
            headers = Collections.emptyMap();
            config.remove("headers");
        } else {
            if (StrUtil.isBlank(url)) {
                throw exception(MCP_URL_REQUIRED);
            }
            config.put("url", url);
            // 空请求头统一保存为空集合，避免更新时跳过 null 后残留旧鉴权
            headers = MapUtil.emptyIfNull(headers);
            if (MapUtil.isNotEmpty(headers)) {
                config.put("headers", headers);
            } else {
                config.remove("headers");
            }
        }

        // 2.2 校验 ${NAME} 占位符：只允许引用白名单前缀的环境变量，保存时即拒绝，不等到连接时
        AiMcpUtils.validatePlaceholders(url, aiProperties.getMcp().getPlaceholderPrefixes());
        AiMcpUtils.validatePlaceholders(JsonUtils.toJsonString(config), aiProperties.getMcp().getPlaceholderPrefixes());
        AiMcpUtils.validatePlaceholders(JsonUtils.toJsonString(headers), aiProperties.getMcp().getPlaceholderPrefixes());

        // 2.3 校验远程地址：仅 http(s)、不带用户信息；含占位符的地址在连接时解析后再校验
        if (!AiMcpTransportEnum.isStdio(mcp.getTransport()) && !StrUtil.contains(url, "${")) {
            AiMcpUtils.validateRemoteUrl(url);
        }

        // 3. 构建：允许的工具由调用方按场景设置
        return mcp.setUrl(url).setHeaders(headers)
                .setRequestTimeoutMs(ObjUtil.defaultIfNull(mcp.getRequestTimeoutMs(), DEFAULT_REQUEST_TIMEOUT_MS))
                .setAllowedTools(null).setConfirmTools(null).setToolSchemas(null)
                .setConfig(JsonUtils.toJsonString(config));
    }

    /**
     * 连接配置是否变化：传输方式、地址、请求头、STDIO 配置（command、args、env 等）任一变化
     */
    private static boolean isConnectionChanged(AiMcpDO oldMcp, AiMcpDO newMcp) {
        return ObjUtil.notEqual(oldMcp.getTransport(), newMcp.getTransport())
                || ObjUtil.notEqual(oldMcp.getUrl(), newMcp.getUrl())
                || ObjUtil.notEqual(MapUtil.emptyIfNull(oldMcp.getHeaders()), MapUtil.emptyIfNull(newMcp.getHeaders()))
                || ObjUtil.notEqual(MapUtil.emptyIfNull(JsonUtils.parseMap(oldMcp.getConfig())),
                MapUtil.emptyIfNull(JsonUtils.parseMap(newMcp.getConfig())));
    }

    /**
     * 按当前连接配置实时测试（initialize + tools/list），校验允许的工具都在服务端返回的工具中
     *
     * @param mcp          MCP（尚未保存的连接配置）
     * @param allowedTools 允许的工具
     * @return 服务端返回的工具快照
     */
    @VisibleForTesting
    List<AiMcpDO.Tool> validateAllowedToolsByConnect(AiMcpDO mcp, List<String> allowedTools) {
        // 1. 按当前连接配置实时测试：连不通时拒绝保存
        AiMcpConnectRespVO result = testConnect(mcp);
        if (!Boolean.TRUE.equals(result.getConnectable())) {
            throw exception(MCP_CONNECT_FAILED, result.getMessage());
        }
        // 2. 允许的工具须都在服务端返回的工具中
        List<AiMcpDO.Tool> snapshot = buildToolSchemas(result);
        validateAllowedTools(allowedTools, snapshot);
        return snapshot;
    }

    /**
     * 将连通测试发现的工具转为工具快照：保存名称、描述、入参 Schema
     */
    private static List<AiMcpDO.Tool> buildToolSchemas(AiMcpConnectRespVO result) {
        return convertList(result.getTools(), tool -> new AiMcpDO.Tool().setName(tool.getName())
                .setDescription(tool.getDescription()).setInputSchema(tool.getInputSchema()));
    }

    /**
     * 校验需确认的工具都在允许的工具内
     *
     * @param confirmTools 需确认的工具
     * @param allowedTools 允许的工具
     */
    @VisibleForTesting
    static void validateConfirmTools(List<String> confirmTools, List<String> allowedTools) {
        for (String tool : CollUtil.emptyIfNull(confirmTools)) {
            if (!CollUtil.contains(allowedTools, tool)) {
                throw exception(MCP_CONFIRM_TOOL_INVALID, tool);
            }
        }
    }

    /**
     * 计算保存的需确认工具：提交了则校验后使用；未提交则沿用已保存的，并去掉不再允许的工具
     *
     * @param confirmTools    提交的需确认工具，null 表示保持不变
     * @param oldConfirmTools 已保存的需确认工具
     * @param allowedTools    保存后的允许工具
     * @return 需确认工具；null 表示不更新
     */
    private static List<String> buildConfirmTools(List<String> confirmTools, List<String> oldConfirmTools,
                                                  List<String> allowedTools) {
        if (confirmTools != null) {
            validateConfirmTools(confirmTools, allowedTools);
            return confirmTools;
        }
        if (CollUtil.isEmpty(oldConfirmTools)) {
            return null;
        }
        List<String> retained = filterList(oldConfirmTools, tool -> CollUtil.contains(allowedTools, tool));
        return retained.size() == oldConfirmTools.size() ? null : retained;
    }

    /**
     * 校验允许的工具都来自最近一次测试连接发现的工具快照
     */
    @VisibleForTesting
    static void validateAllowedTools(List<String> allowedTools, List<AiMcpDO.Tool> snapshot) {
        Set<String> names = convertSet(CollUtil.emptyIfNull(snapshot), AiMcpDO.Tool::getName);
        for (String tool : allowedTools) {
            if (!names.contains(tool)) {
                throw exception(MCP_ALLOWED_TOOL_INVALID, tool);
            }
        }
    }

    // ========== 运行时：工具列举、调用 ==========

    @Override
    public List<McpSchema.Tool> getMcpToolList(AiMcpDO mcp) {
        // 1.1 命中缓存：配置指纹一致时，直接返回
        String cacheKey = buildCacheKey(mcp);
        List<McpSchema.Tool> cached = toolsCache.getIfPresent(cacheKey);
        if (cached != null) {
            return cached;
        }
        // 1.2 最近失败过的服务，在跳过窗口内直接返回空列表
        Long skipUntil = failureSkipUntil.get(mcp.getId());
        if (skipUntil != null && skipUntil > System.currentTimeMillis()) {
            return Collections.emptyList();
        }

        // 2. 调用 tools/list 拉取工具列表；失败时记录日志，按空列表处理
        try {
            McpSchema.ListToolsResult result = executeWithClient(mcp, McpSyncClient::listTools);
            List<McpSchema.Tool> tools = result != null && result.tools() != null
                    ? result.tools() : Collections.emptyList();
            // 3. 仅缓存成功的结果（包含服务确实没有工具的空列表），失败后允许下次会话重试
            toolsCache.put(cacheKey, tools);
            clearFailure(mcp.getId());
            return tools;
        } catch (Exception e) {
            // 异常信息可能带请求头、地址参数里的凭证：脱敏后再写日志，不直接输出异常对象
            log.warn("[getMcpToolList][MCP({}) 名称({}) tools/list 失败，原因({})]", mcp.getId(), mcp.getName(), describeMcpFailure(mcp, e));
            failureSkipUntil.put(mcp.getId(), System.currentTimeMillis()
                    + aiProperties.getMcp().getFailureSkipSeconds() * 1000L);
            return Collections.emptyList();
        }
    }

    @Override
    public String callMcpTool(AiMcpDO mcp, String toolName, Map<String, Object> arguments) {
        return callMcpToolResult(mcp, toolName, arguments).getValue();
    }

    @Override
    public String callMcpToolOrThrow(AiMcpDO mcp, String toolName, Map<String, Object> arguments) {
        Map.Entry<Boolean, String> result = callMcpToolResult(mcp, toolName, arguments);
        if (result.getKey()) {
            throw exception(MCP_TOOL_CALL_ERROR, toolName, StrUtil.maxLength(result.getValue(), 500));
        }
        return result.getValue();
    }

    /**
     * 调用 MCP 工具
     *
     * @return key 为工具是否返回错误结果（isError），value 为文本结果：去掉回显的凭证，并按上限截断
     */
    private Map.Entry<Boolean, String> callMcpToolResult(AiMcpDO mcp, String toolName, Map<String, Object> arguments) {
        // 1. 调用工具：不自动重跑有副作用的工具，连接类失败时下次调用重新建连
        McpSchema.CallToolRequest request = McpSchema.CallToolRequest.builder(toolName)
                .arguments(MapUtil.emptyIfNull(arguments)).build();
        McpSchema.CallToolResult result = executeWithClient(mcp, client -> client.callTool(request));
        // 2. 先去掉回显的凭证，再截断：避免秘密值被截断边界切开后漏出片段
        return new AbstractMap.SimpleImmutableEntry<>(result != null && Boolean.TRUE.equals(result.isError()),
                truncateResult(AiMcpUtils.redactSecrets(readText(result), collectSecrets(mcp, false))));
    }

    /**
     * 在缓存的客户端上执行请求（列举工具、调用工具）
     *
     * 1. 同一客户端的请求串行执行，避免 stdio 管道并发读写错乱；关闭被淘汰的客户端时也持有该锁，不打断在途请求
     * 2. 连接类失败时移除该客户端，下次请求重新建连；服务端 JSON-RPC 业务错误不表示连接失效，保留客户端
     */
    private <T> T executeWithClient(AiMcpDO mcp, Function<McpSyncClient, T> action) {
        String cacheKey = buildCacheKey(mcp);
        McpSyncClient client = getOrCreateClient(mcp);
        synchronized (client) {
            try {
                return action.apply(client);
            } catch (McpError e) {
                throw e;
            } catch (RuntimeException e) {
                // 只移除本次失败的客户端，避免旧请求误删已经重建的连接；不再加建连锁，关闭由 RemovalListener 异步完成
                if (clientCache.asMap().remove(cacheKey, client)) {
                    toolsCache.invalidate(cacheKey);
                }
                throw e;
            }
        }
    }

    /**
     * 工具结果截断：避免超大结果占满模型上下文与内存
     */
    private String truncateResult(String text) {
        int max = aiProperties != null ? aiProperties.getMcp().getMaxResultLength() : DEFAULT_MAX_RESULT_LENGTH;
        if (text == null || text.length() <= max) {
            return text;
        }
        return text.substring(0, max) + "\n...（结果过长，已截断）";
    }

    @Override
    public String describeMcpFailure(AiMcpDO mcp, Throwable e) {
        String message = AiMcpUtils.sanitize(StrUtil.nullToEmpty(e.getMessage()), collectSecrets(mcp, true));
        return StrUtil.isEmpty(message) ? e.getClass().getSimpleName() : message;
    }

    /**
     * 收集 MCP 配置解析后的秘密值：请求头值、地址里的用户信息与查询参数值；includeProcessConfig 为 true 时还包含环境变量值、参数
     */
    private List<String> collectSecrets(AiMcpDO mcp, boolean includeProcessConfig) {
        List<String> secrets = new ArrayList<>();
        try {
            // 1. 解析占位符后的配置：以连接时实际使用的明文为准
            McpConfig config = resolveConfig(parseConfig(mcp));
            // 2.1 请求头值：Accept、Content-Type 等公开头的值（例如 application/json）不是秘密，避免误替换正常结果；其余头一律当作秘密
            MapUtil.emptyIfNull(config.getHeaders()).forEach((name, value) -> {
                if (!AiMcpUtils.isPublicHeader(name)) {
                    addIfNotBlank(secrets, value);
                }
            });
            // 2.2 环境变量、参数是本地进程自己的输入，工具结果里合理回显（例如 echo），所以只在错误信息脱敏时才当作秘密
            if (includeProcessConfig) {
                MapUtil.emptyIfNull(config.getEnv()).values().forEach(value -> addIfNotBlank(secrets, value));
                CollUtil.emptyIfNull(config.getArgs()).forEach(value -> addIfNotBlank(secrets, value));
            }
            // 2.3 地址里的用户信息、查询参数值
            if (StrUtil.isNotBlank(config.getUrl())) {
                URI uri = URI.create(config.getUrl());
                if (uri.getRawUserInfo() != null) {
                    StrUtil.split(uri.getRawUserInfo(), ':').forEach(value -> addIfNotBlank(secrets, value));
                }
                if (uri.getRawQuery() != null) {
                    StrUtil.split(uri.getRawQuery(), '&').forEach(pair -> addIfNotBlank(secrets, StrUtil.subAfter(pair, "=", false)));
                }
            }
        } catch (Exception ignore) {
            // 配置无法解析（占位符未定义等）时，没有可替换的明文
        }
        return secrets;
    }

    /**
     * 连通测试：initialize + tools/list，使用临时客户端，不影响缓存
     *
     * @param mcp MCP 服务
     * @return 测试结果
     */
    AiMcpConnectRespVO testConnect(AiMcpDO mcp) {
        long startTime = System.currentTimeMillis();
        McpSyncClient client = null;
        try {
            // 1. 建立连接
            McpClientTransport transport = buildTransport(mcp);
            if (transport == null) {
                return buildConnectFailResult("配置不完整（缺少必要参数）", startTime);
            }
            client = McpClient.sync(transport)
                    .requestTimeout(Duration.ofMillis(Math.min(getRequestTimeoutMillis(mcp), TEST_MAX_REQUEST_TIMEOUT_MS)))
                    .initializationTimeout(INITIALIZATION_TIMEOUT)
                    .build();
            client.initialize();

            // 2. 读取服务信息与工具列表
            AiMcpConnectRespVO result = new AiMcpConnectRespVO().setConnectable(true)
                    .setInstructions(client.getServerInstructions());
            McpSchema.Implementation serverInfo = client.getServerInfo();
            if (serverInfo != null) {
                result.setServerName(serverInfo.name()).setServerVersion(serverInfo.version());
            }
            McpSchema.ListToolsResult listResult = client.listTools();
            result.setTools(convertList(listResult != null ? listResult.tools() : null, tool -> new AiMcpConnectRespVO.Tool()
                    .setName(tool.name()).setTitle(tool.title()).setDescription(tool.description())
                    .setInputSchema(tool.inputSchema())));
            return result.setToolCount(result.getTools().size())
                    .setMessage("连接成功，发现 " + result.getTools().size() + " 个工具")
                    .setElapsedMs(System.currentTimeMillis() - startTime);
        } catch (Exception e) {
            String message = describeMcpFailure(mcp, e);
            log.warn("[testConnect][MCP({}) 名称({}) 连通测试失败，原因({})]", mcp.getId(), mcp.getName(), message);
            return buildConnectFailResult(message, startTime);
        } finally {
            closeQuietly(client);
        }
    }

    /**
     * 移除并关闭指定 MCP 的客户端（删除、配置变更时调用，释放子进程与连接线程）
     */
    void evict(Long mcpId) {
        String prefix = mcpId + KEY_SEPARATOR;
        toolsCache.asMap().keySet().removeIf(key -> key.startsWith(prefix));
        clientCache.asMap().keySet().removeIf(key -> key.startsWith(prefix));
        clearFailure(mcpId);
    }

    /**
     * 清除指定 MCP 的失败跳过状态（列举工具成功、配置变更时调用）
     */
    void clearFailure(Long mcpId) {
        failureSkipUntil.remove(mcpId);
    }

    /**
     * 移除并关闭指定 MCP 除当前指纹外的客户端与工具缓存
     */
    private void evictExcept(Long mcpId, String currentKey) {
        String prefix = mcpId + KEY_SEPARATOR;
        toolsCache.asMap().keySet().removeIf(key -> key.startsWith(prefix) && ObjUtil.notEqual(key, currentKey));
        clientCache.asMap().keySet().removeIf(key -> key.startsWith(prefix) && ObjUtil.notEqual(key, currentKey));
    }

    @PreDestroy
    void destroy() {
        toolsCache.invalidateAll();
        clientCache.invalidateAll();
        // 等已提交的关闭任务完成，释放连接与 stdio 子进程
        closeExecutor.shutdown();
        try {
            closeExecutor.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ========== 连接、传输 ==========

    /**
     * 获取（或构建）MCP 客户端：配置指纹变化时重建，旧连接由缓存的 RemovalListener 异步关闭
     *
     * 持有建连锁期间只会异步提交关闭任务，不等待客户端锁，避免与 {@link #executeWithClient} 的锁顺序相反而死锁
     */
    private McpSyncClient getOrCreateClient(AiMcpDO mcp) {
        // 1. 命中缓存：配置指纹一致时，直接复用
        String cacheKey = buildCacheKey(mcp);
        McpSyncClient cached = clientCache.getIfPresent(cacheKey);
        if (cached != null) {
            return cached;
        }
        synchronized (clientLocks.computeIfAbsent(mcp.getId(), key -> new Object())) {
            // 2.1 加锁后再查一次：并发请求只建一次连接
            cached = clientCache.getIfPresent(cacheKey);
            if (cached != null) {
                return cached;
            }
            // 2.2 配置变化：构建并初始化新客户端
            McpClientTransport transport = buildTransport(mcp);
            if (transport == null) {
                throw new IllegalStateException("MCP(" + mcp.getName() + ") 配置不完整（缺少必要参数）");
            }
            McpSyncClient client = McpClient.sync(transport)
                    .requestTimeout(Duration.ofMillis(getRequestTimeoutMillis(mcp)))
                    .initializationTimeout(INITIALIZATION_TIMEOUT)
                    .build();
            try {
                client.initialize();
            } catch (Exception e) {
                // 初始化失败的客户端没有进入缓存，必须主动释放连接或 stdio 子进程
                closeQuietly(client);
                throw e;
            }
            // 3. 初始化成功后放入缓存，再释放旧指纹的客户端，避免打断在途调用
            clientCache.put(cacheKey, client);
            evictExcept(mcp.getId(), cacheKey);
            return client;
        }
    }

    /**
     * 构建传输层：stdio 走本地进程，其余走 Streamable HTTP；参数缺失时返回 null
     */
    private McpClientTransport buildTransport(AiMcpDO mcp) {
        // 1. 解析配置：连接时才解析 ${NAME} 占位符
        McpConfig config = resolveConfig(parseConfig(mcp));
        // 2. 校验 stdio 开关：stdio 会在服务器上启动本地进程，默认关闭，需平台显式开启
        if (AiMcpTransportEnum.isStdio(config.getTransport()) && !aiProperties.getMcp().getStdioEnabled()) {
            throw exception(MCP_STDIO_DISABLED);
        }
        // 3. 按传输方式构建：业务异常直接抛出；其它异常写脱敏日志后返回 null，由调用方按「配置不完整」处理
        try {
            return AiMcpTransportEnum.isStdio(config.getTransport()) ? buildStdioTransport(config) : buildHttpTransport(config);
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception e) {
            log.warn("[buildTransport][MCP({}) 传输层构建失败，原因({})]", mcp.getId(), describeMcpFailure(mcp, e));
            return null;
        }
    }

    /**
     * Streamable HTTP 传输：按「base = scheme://host:port、endpoint = raw path + query」构建，
     * 保证配置的服务地址精确作为 MCP 消息端点（避免 resolve("/mcp") 覆盖路径导致 404）
     */
    private McpClientTransport buildHttpTransport(McpConfig config) {
        // 1. 校验服务地址：占位符解析后再校验，仅 http(s)、不带用户信息
        if (StrUtil.isBlank(config.getUrl())) {
            return null;
        }
        AiMcpUtils.validateRemoteUrl(config.getUrl());
        // 2. 拆分 base 与 endpoint：无法解析时按原值作为 base，endpoint 取默认值
        String baseUri = config.getUrl();
        String endpoint = DEFAULT_HTTP_ENDPOINT;
        try {
            URI uri = URI.create(config.getUrl());
            if (uri.getScheme() != null && uri.getAuthority() != null) {
                baseUri = uri.getScheme() + "://" + uri.getAuthority();
                endpoint = StrUtil.isEmpty(uri.getRawPath()) ? DEFAULT_HTTP_ENDPOINT : uri.getRawPath();
                if (uri.getRawQuery() != null) {
                    endpoint += "?" + uri.getRawQuery();
                }
            }
        } catch (IllegalArgumentException e) {
            log.warn("[buildHttpTransport][服务地址({}) 解析失败，按原值使用]", StrUtil.subBefore(config.getUrl(), "?", false));
        }
        // 3. 构建传输：连接超时 10 秒，统一追加请求头
        HttpClientStreamableHttpTransport.Builder builder = HttpClientStreamableHttpTransport.builder(baseUri)
                .endpoint(endpoint)
                .customizeClient(clientBuilder -> clientBuilder.connectTimeout(Duration.ofSeconds(10)));
        if (MapUtil.isNotEmpty(config.getHeaders())) {
            builder.httpRequestCustomizer(buildHeaderCustomizer(config.getHeaders()));
        }
        return builder.build();
    }

    /**
     * 本地进程传输：command + args + env
     */
    private McpClientTransport buildStdioTransport(McpConfig config) {
        if (StrUtil.isBlank(config.getCommand())) {
            return null;
        }
        ServerParameters.Builder params = ServerParameters.builder(config.getCommand());
        if (CollUtil.isNotEmpty(config.getArgs())) {
            params.args(config.getArgs());
        }
        if (MapUtil.isNotEmpty(config.getEnv())) {
            params.env(config.getEnv());
        }
        return new StdioClientTransport(params.build(), McpJsonDefaults.getMapper());
    }

    /**
     * 请求头自定义器：为 MCP HTTP 请求统一追加 headers
     */
    private static McpSyncHttpClientRequestCustomizer buildHeaderCustomizer(Map<String, String> headers) {
        return (builder, method, uri, protocolVersion, context) -> headers.forEach((key, value) -> {
            if (StrUtil.isNotEmpty(key) && value != null) {
                builder.header(key, value);
            }
        });
    }

    /**
     * 单次请求超时：缺省 60 秒，且不超过 yudao.ai.mcp.max-request-timeout-ms
     */
    private long getRequestTimeoutMillis(AiMcpDO mcp) {
        Long timeout = mcp.getRequestTimeoutMs();
        long millis = timeout != null && timeout > 0 ? timeout : DEFAULT_REQUEST_TIMEOUT_MS;
        return aiProperties != null ? Math.min(millis, aiProperties.getMcp().getMaxRequestTimeoutMs()) : millis;
    }

    /**
     * 等客户端的在途请求结束后再关闭：请求与关闭持有同一把客户端锁，缓存淘汰不会打断执行中的调用
     */
    private static void closeWhenIdle(McpSyncClient client) {
        if (client == null) {
            return;
        }
        synchronized (client) {
            closeQuietly(client);
        }
    }

    /**
     * 关闭 MCP 客户端；关闭失败只记录日志
     */
    private static void closeQuietly(McpSyncClient client) {
        if (client == null) {
            return;
        }
        // 优雅关闭会话，释放连接或 stdio 子进程；关闭失败只记录日志，不影响调用方
        try {
            client.closeGracefully();
        } catch (Exception e) {
            log.warn("[closeQuietly][MCP 客户端关闭失败]", e);
        }
    }

    // ========== 配置、结果解析 ==========

    /**
     * 解析 MCP 配置：transport 以列为准；url、headers 优先取 config，缺失时回退平铺列
     */
    private static McpConfig parseConfig(AiMcpDO mcp) {
        Map<String, Object> configMap = MapUtil.emptyIfNull(JsonUtils.parseMap(mcp.getConfig()));
        McpConfig config = new McpConfig();
        // 1. 传输方式：列优先，其次 config，默认 http
        config.setTransport(StrUtil.blankToDefault(mcp.getTransport(),
                StrUtil.blankToDefault(MapUtil.getStr(configMap, "transport"), AiMcpTransportEnum.HTTP.getTransport())));
        // 2. 远程：url、headers 优先取 config，缺失时回退平铺列
        config.setUrl(StrUtil.blankToDefault(MapUtil.getStr(configMap, "url"), mcp.getUrl()));
        Map<String, String> headers = parseStringMap(configMap.get("headers"));
        config.setHeaders(headers != null ? headers : mcp.getHeaders());
        // 3. 本地：command、args、env 只来自 config
        config.setCommand(MapUtil.getStr(configMap, "command"));
        Object args = configMap.get("args");
        config.setArgs(args instanceof List<?> ? Convert.toList(String.class, args) : null);
        config.setEnv(parseStringMap(configMap.get("env")));
        return config;
    }

    /**
     * 连接时解析地址、请求头、命令、参数和环境变量里的 ${NAME}，库中的原文不改，解析结果只用于本次连接
     *
     * 只允许引用配置前缀（yudao.ai.mcp.placeholder-prefixes）的变量，变量未定义时抛出明确错误
     */
    private McpConfig resolveConfig(McpConfig config) {
        // 1. 构建解析函数：只允许白名单前缀，变量值从 Spring Environment 读取
        List<String> prefixes = aiProperties != null ? aiProperties.getMcp().getPlaceholderPrefixes() : DEFAULT_PLACEHOLDER_PREFIXES;
        Function<String, String> resolver = name -> SpringUtil.getBean(Environment.class).getProperty(name);
        Function<String, String> resolve = value -> AiMcpUtils.resolvePlaceholders(value, prefixes, resolver);
        // 2. 逐项解析：地址、命令、请求头值、环境变量值、参数；只写回本次解析出的配置，库中原文不变
        config.setUrl(resolve.apply(config.getUrl()));
        config.setCommand(resolve.apply(config.getCommand()));
        if (config.getHeaders() != null) {
            Map<String, String> headers = new LinkedHashMap<>();
            config.getHeaders().forEach((key, value) -> headers.put(key, resolve.apply(value)));
            config.setHeaders(headers);
        }
        if (config.getEnv() != null) {
            Map<String, String> env = new LinkedHashMap<>();
            config.getEnv().forEach((key, value) -> env.put(key, resolve.apply(value)));
            config.setEnv(env);
        }
        config.setArgs(convertList(config.getArgs(), resolve));
        return config;
    }

    /**
     * 字符串 Map 解析（config 中的 headers、env）：支持 JSON 对象，或 JSON 对象形式的字符串
     */
    private static Map<String, String> parseStringMap(Object value) {
        if (value instanceof String) {
            value = JsonUtils.parseMap((String) value);
        }
        return value instanceof Map ? MapUtil.removeNullValue(Convert.toMap(String.class, String.class, value)) : null;
    }

    /**
     * 工具调用结果文本提取：
     * 1. 文本内容、内嵌的文本资源按段换行拼接；没有文本时取结构化内容
     * 2. 图片、音频、二进制资源、资源链接只给出类型说明，不把 base64 数据或协议对象发给模型
     *
     * @return 结果文本；工具没有返回任何内容时为空字符串
     */
    private static String readText(McpSchema.CallToolResult result) {
        if (result == null) {
            return "";
        }
        // 1. 文本内容；没有文本时取结构化内容
        List<String> parts = new ArrayList<>(filterList(convertList(result.content(), AiMcpServiceImpl::readContentText),
                StrUtil::isNotEmpty));
        if (parts.isEmpty() && result.structuredContent() != null) {
            parts.add(JsonUtils.toJsonString(result.structuredContent()));
        }
        // 2. 非文本内容的说明
        parts.addAll(convertList(result.content(), AiMcpServiceImpl::describeContent));
        return String.join("\n", parts);
    }

    /**
     * 读取单段内容的文本：文本内容、内嵌的文本资源；其它类型返回 null
     */
    private static String readContentText(McpSchema.Content content) {
        if (content instanceof McpSchema.TextContent) {
            McpSchema.TextContent text = (McpSchema.TextContent) content;
            return text.text();
        }
        if (content instanceof McpSchema.EmbeddedResource) {
            McpSchema.ResourceContents resource = ((McpSchema.EmbeddedResource) content).resource();
            if (resource instanceof McpSchema.TextResourceContents) {
                return ((McpSchema.TextResourceContents) resource).text();
            }
        }
        return null;
    }

    /**
     * 描述单段非文本内容：图片、音频、二进制资源只说明类型，资源链接给出名称与地址；文本类返回 null
     */
    private static String describeContent(McpSchema.Content content) {
        if (content instanceof McpSchema.ImageContent) {
            McpSchema.ImageContent image = (McpSchema.ImageContent) content;
            return "[图片：" + StrUtil.nullToDefault(image.mimeType(), "未知类型") + "]";
        }
        if (content instanceof McpSchema.AudioContent) {
            McpSchema.AudioContent audio = (McpSchema.AudioContent) content;
            return "[音频：" + StrUtil.nullToDefault(audio.mimeType(), "未知类型") + "]";
        }
        if (content instanceof McpSchema.EmbeddedResource) {
            McpSchema.ResourceContents resource = ((McpSchema.EmbeddedResource) content).resource();
            if (resource instanceof McpSchema.BlobResourceContents) {
                McpSchema.BlobResourceContents blob = (McpSchema.BlobResourceContents) resource;
                return "[二进制资源：" + blob.uri() + "，" + StrUtil.nullToDefault(blob.mimeType(), "未知类型") + "]";
            }
        }
        if (content instanceof McpSchema.ResourceLink) {
            McpSchema.ResourceLink link = (McpSchema.ResourceLink) content;
            return "[资源链接：" + link.name() + " " + link.uri() + "]";
        }
        return null;
    }

    /**
     * 缓存 key：MCP 编号 + 配置指纹，传输方式、config、平铺列任一变化即得到新的 key
     *
     * 指纹是有序 JSON 的 SHA-256：请求头按名称排序，与 Map 的实现、插入顺序无关；不用 hashCode，避免不同配置碰撞后复用旧连接
     * 多节点下，各节点加载到的 MCP 配置变化后指纹不同，自然重建客户端
     */
    private static String buildCacheKey(AiMcpDO mcp) {
        Map<String, String> headers = mcp.getHeaders() != null ? new TreeMap<>(mcp.getHeaders()) : null;
        return mcp.getId() + KEY_SEPARATOR + DigestUtil.sha256Hex(JsonUtils.toJsonString(Arrays.asList(
                mcp.getTransport(), mcp.getConfig(), mcp.getUrl(), headers, mcp.getRequestTimeoutMs())));
    }

    /**
     * 构建连通测试失败结果：connectable 明确为 false；toolCount 为 0、tools 为空列表，前端无需判空
     */
    private static AiMcpConnectRespVO buildConnectFailResult(String message, long startTime) {
        return new AiMcpConnectRespVO().setConnectable(false).setToolCount(0).setTools(new ArrayList<>())
                .setMessage(message).setElapsedMs(System.currentTimeMillis() - startTime);
    }

    /**
     * 解析后的 MCP 服务配置
     */
    @Data
    private static class McpConfig {

        /**
         * 传输方式
         */
        private String transport;
        /**
         * 服务地址
         */
        private String url;
        /**
         * 请求头
         */
        private Map<String, String> headers;
        /**
         * stdio 命令
         */
        private String command;
        /**
         * stdio 参数
         */
        private List<String> args;
        /**
         * stdio 环境变量
         */
        private Map<String, String> env;

    }

}
