package cn.iocoder.yudao.module.ai1.tool.sandbox;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxConfigService;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxInstanceService;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai1.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai1.util.AiSandboxCommandUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 沙箱工具回调：包装沙箱的 Shell 与文件工具
 *
 * 1. 每次调用前按最新的配置状态与可用用户复核；不可用时返回错误，不执行。工具开关、允许执行的命令同样按最新配置复核，
 *    管理员关闭工具或收紧命令后，下一次调用即生效
 * 2. 每次实际执行完成后（含失败）刷新实例的活跃时间，闲置从最近一次工具调用算起；刷新失败只记录日志，不影响工具结果
 * 3. Docker：结果中如出现宿主的实例目录，换回 /workspace，不向模型暴露宿主路径
 *
 * @author 芋道源码
 */
@Slf4j
public class AiSandboxToolCallback implements ToolCallback {

    private final ToolCallback delegate;
    private final AiSandboxRuntimeBO sandbox;
    private final AiSandboxConfigService sandboxConfigService;
    private final AiSandboxInstanceService sandboxInstanceService;
    /**
     * 宿主目录，规范化后的字符串形式
     */
    private final String hostRoot;
    /**
     * 宿主目录的真实路径（解析符号链接后，例如说 macOS 的 /tmp → /private/tmp）；与 hostRoot 相同或无法解析时为空
     */
    private final String realHostRoot;

    public AiSandboxToolCallback(ToolCallback delegate, AiSandboxRuntimeBO sandbox, AiSandboxConfigService sandboxConfigService,
                                 AiSandboxInstanceService sandboxInstanceService) {
        this.delegate = delegate;
        this.sandbox = sandbox;
        this.sandboxConfigService = sandboxConfigService;
        this.sandboxInstanceService = sandboxInstanceService;
        this.hostRoot = sandbox.getWorkspacePath().toAbsolutePath().normalize().toString();
        String realRoot = null;
        try {
            realRoot = sandbox.getWorkspacePath().toRealPath().toString();
        } catch (IOException | RuntimeException ignored) {
            // 目录不存在时只按配置路径替换
        }
        this.realHostRoot = hostRoot.equals(realRoot) ? null : realRoot;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        // 1.1 复核权限：工具线程没有租户上下文，按会话的租户查询最新配置
        AiSandboxConfigDO config = TenantUtils.execute(sandbox.getTenantId(),
                () -> sandboxConfigService.getSandboxConfig(sandbox.getSandboxConfigId()));
        String unusableReason = TenantUtils.execute(sandbox.getTenantId(),
                () -> sandboxConfigService.getSandboxConfigUnusableReason(config, sandbox.getUserId()));
        if (unusableReason != null) {
            return "Error: 沙箱当前不可用（" + unusableReason + "），请不要再调用沙箱工具，并告知用户";
        }
        // 1.2 复核工具开关
        String name = delegate.getToolDefinition().name();
        if (config != null && !AiSandboxToolProvider.isToolEnabled(name, config.getShellEnabled(), config.getReadEnabled(),
                config.getWriteEnabled())) {
            return "Error: 沙箱配置已关闭工具 " + name + "，请不要再调用该工具，并告知用户";
        }
        // 1.3 复核允许执行的命令
        if (config != null && AiSandboxToolProvider.BASH.equals(name)) {
            String invalidReason = AiSandboxCommandUtils.validateCommand(parseCommand(toolInput), config.getAllowedShellCommands());
            if (invalidReason != null) {
                return "Error: " + invalidReason;
            }
        }
        // 2. 调用库工具；完成后（含抛出异常）刷新实例的活跃时间
        String result;
        try {
            result = toolContext != null ? delegate.call(toolInput, toolContext) : delegate.call(toolInput);
        } finally {
            updateActiveTime();
        }
        // 3. 结果中的宿主目录换回 /workspace
        return toContainerPaths(result);
    }

    /**
     * 取 Bash 入参里的命令行；入参不是合法 JSON、没有命令时返回 null，由库工具自己报错
     */
    private static String parseCommand(String toolInput) {
        try {
            return MapUtil.getStr(JsonUtils.parseMap(toolInput), "command");
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 刷新实例的活跃时间：工具线程没有租户上下文，按会话的租户更新；失败只记录日志，不覆盖工具的结果或异常
     */
    private void updateActiveTime() {
        try {
            TenantUtils.execute(sandbox.getTenantId(), () -> sandboxInstanceService.updateSandboxActiveTime(sandbox));
        } catch (Exception e) {
            log.warn("[updateActiveTime][沙箱实例({}) 工具({}) 调用后刷新活跃时间失败]", sandbox.getInstanceId(),
                    delegate.getToolDefinition().name(), e);
        }
    }

    /**
     * 把结果中的宿主目录换回 /workspace；Runner 直接使用宿主目录，不替换
     */
    String toContainerPaths(String result) {
        if (result == null || !AiSandboxBackendTypeEnum.isDocker(sandbox.getBackendType())) {
            return result;
        }
        if (realHostRoot != null) {
            result = replacePathPrefix(result, realHostRoot);
        }
        return replacePathPrefix(result, hostRoot);
    }

    /**
     * 按路径边界替换：只替换后面是 /、结尾或非路径字符的位置，避免把 /root/12 误替换进 /root/123
     */
    private static String replacePathPrefix(String text, String prefix) {
        return text.replaceAll(Pattern.quote(prefix) + "(?![\\w.\\-])",
                Matcher.quoteReplacement(AiSandboxDockerClient.CONTAINER_WORKSPACE));
    }

}
