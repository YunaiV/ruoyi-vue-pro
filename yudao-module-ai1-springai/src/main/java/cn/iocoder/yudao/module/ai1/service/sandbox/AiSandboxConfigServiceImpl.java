package cn.iocoder.yudao.module.ai1.service.sandbox;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config.AiSandboxConfigPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config.AiSandboxConfigSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config.AiSandboxConfigTestRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.sandbox.AiSandboxConfigMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.sandbox.AiSandboxInstanceMapper;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxInstanceStatusEnum;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai1.service.sandbox.docker.AiSandboxDockerException;
import cn.iocoder.yudao.module.ai1.service.sandbox.runner.AiSandboxRunnerShell;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springaicommunity.agent.common.exec.ExecResult;
import org.springaicommunity.agent.common.exec.ExecSpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;

/**
 * AI 沙箱配置 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiSandboxConfigServiceImpl implements AiSandboxConfigService {

    /**
     * 闲置回收时间的默认值，单位：秒
     */
    public static final int DEFAULT_IDLE_TIMEOUT_SECONDS = 1200;

    /**
     * 工作目录基准（部署配置）：沙箱配置的工作目录根只能是它下面直属的目录，避免租户管理员指向任意宿主路径、
     * 或嵌套进其它配置、其它租户的实例目录；未配置时沙箱一律不可用，不影响无沙箱的业务
     */
    @Value("${yudao.ai1.sandbox.workspace-base:}")
    private String workspaceBase;
    /**
     * 是否允许 Runner（部署配置）：在应用所在的宿主机上直接执行命令，不做隔离，只供受信部署；默认关闭
     */
    @Value("${yudao.ai1.sandbox.runner-enabled:false}")
    private boolean runnerEnabled;

    @Resource
    private AiSandboxConfigMapper sandboxConfigMapper;
    @Resource
    private AiSandboxInstanceMapper sandboxInstanceMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiAgentService agentService;
    @Resource
    private AiSandboxDockerClient dockerClient;

    @Resource
    private AdminUserApi adminUserApi;

    @Override
    public Long createSandboxConfig(AiSandboxConfigSaveReqVO createReqVO) {
        // 1. 校验
        AiSandboxConfigDO config = buildSandboxConfig(createReqVO).setId(null);
        validateSandboxConfig(null, config);

        // 2. 插入
        sandboxConfigMapper.insert(config);
        return config.getId();
    }

    @Override
    public void updateSandboxConfig(AiSandboxConfigSaveReqVO updateReqVO) {
        // 1. 校验：执行后端不允许修改，避免已有实例的容器、目录落到另一种后端的处理路径
        AiSandboxConfigDO config = validateSandboxConfigExists(updateReqVO.getId());
        if (ObjUtil.notEqual(config.getBackendType(), updateReqVO.getBackendType())) {
            throw exception(SANDBOX_CONFIG_BACKEND_TYPE_LOCKED);
        }
        AiSandboxConfigDO updateObj = buildSandboxConfig(updateReqVO);
        validateSandboxConfig(updateReqVO.getId(), updateObj);

        // 2. 更新：可选字段显式写入，允许置空
        sandboxConfigMapper.updateForSave(updateObj);
    }

    @Override
    public void updateSandboxConfigStatus(Long id, Integer status) {
        // 1. 校验：开启时须已接入，且至少选择一个可用用户
        AiSandboxConfigDO config = validateSandboxConfigExists(id);
        if (CommonStatusEnum.isEnable(status)) {
            validateSandboxConfigEnable(config);
        }

        // 2. 更新状态
        sandboxConfigMapper.updateById(new AiSandboxConfigDO().setId(id).setStatus(status));
    }

    @Override
    public void deleteSandboxConfig(Long id) {
        // 1.1 校验存在
        validateSandboxConfigExists(id);
        // 1.2 仍被 Agent 绑定时禁止删除
        if (agentService.getAgentCountBySandboxConfigId(id) > 0) {
            throw exception(SANDBOX_CONFIG_USED_BY_AGENT);
        }
        // 1.3 仍有未回收的容器时禁止删除：已回收的实例保留，会话之后再执行时提示配置不存在
        if (CollUtil.isNotEmpty(sandboxInstanceMapper.selectListBySandboxConfigIdsAndStatusNot(
                Collections.singleton(id), AiSandboxInstanceStatusEnum.RECYCLED.getStatus()))) {
            throw exception(SANDBOX_CONFIG_HAS_CONTAINER);
        }

        // 2. 删除
        sandboxConfigMapper.deleteById(id);
    }

    private AiSandboxConfigDO validateSandboxConfigExists(Long id) {
        AiSandboxConfigDO config = sandboxConfigMapper.selectById(id);
        if (config == null) {
            throw exception(SANDBOX_CONFIG_NOT_EXISTS);
        }
        return config;
    }

    @Override
    public AiSandboxConfigDO getSandboxConfig(Long id) {
        return sandboxConfigMapper.selectById(id);
    }

    @Override
    public PageResult<AiSandboxConfigDO> getSandboxConfigPage(AiSandboxConfigPageReqVO pageReqVO) {
        return sandboxConfigMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AiSandboxConfigDO> getSandboxConfigList() {
        return sandboxConfigMapper.selectListByStatus(null);
    }

    @Override
    public List<AiSandboxConfigDO> getUsableSandboxConfigList(Long userId) {
        return filterList(sandboxConfigMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus()),
                config -> getSandboxConfigUnusableReason(config, userId) == null);
    }

    @Override
    public AiSandboxConfigDO validateSandboxConfigUsable(Long id, Long userId) {
        AiSandboxConfigDO config = sandboxConfigMapper.selectById(id);
        if (getSandboxConfigUnusableReason(config, userId) != null) {
            throw exception(SANDBOX_CONFIG_NOT_USABLE, config != null ? config.getName() : id);
        }
        return config;
    }

    @Override
    public String getSandboxConfigUnusableReason(AiSandboxConfigDO config, Long userId) {
        if (config == null) {
            return "沙箱配置不存在";
        }
        if (!CommonStatusEnum.isEnable(config.getStatus())) {
            return "沙箱配置已停用";
        }
        if (!AiSandboxBackendTypeEnum.isSupported(config.getBackendType())) {
            return "沙箱执行后端不支持";
        }
        if (getWorkspaceBase() == null) {
            return "服务未配置沙箱工作目录基准";
        }
        // Runner：部署配置未开启、宿主机缺少 Shell 时不可用，不改走其它后端
        if (AiSandboxBackendTypeEnum.isRunner(config.getBackendType())) {
            if (!runnerEnabled) {
                return "服务未开启 Runner（宿主机执行）";
            }
            String shellReason = AiSandboxRunnerShell.getUnavailableReason();
            if (shellReason != null) {
                return shellReason;
            }
        }
        // 空表示不授权任何用户：沙箱可执行任意命令，漏选不扩大到全租户
        if (userId == null || !CollUtil.contains(config.getUserIds(), userId)) {
            return "无权使用沙箱配置";
        }
        return null;
    }

    @Override
    public String getWorkspaceRootUnusableReason(String workspaceRoot) {
        String reason = getWorkspaceRootPathInvalidReason(workspaceRoot);
        if (reason != null) {
            return reason;
        }
        // 真实目录：不跟随符号链接，避免经链接指向基准之外
        if (!Files.isDirectory(Paths.get(workspaceRoot), LinkOption.NOFOLLOW_LINKS)) {
            return "工作目录根不存在、不是目录，或是符号链接：" + workspaceRoot;
        }
        return null;
    }

    /**
     * 按路径校验工作目录根：基准已配置，且工作目录根是基准下直属的目录（规范化后比较，不访问文件系统）
     */
    private String getWorkspaceRootPathInvalidReason(String workspaceRoot) {
        Path base = getWorkspaceBase();
        if (base == null) {
            return "服务未配置沙箱工作目录基准（yudao.ai1.sandbox.workspace-base）";
        }
        try {
            Path root = StrUtil.isBlank(workspaceRoot) ? null : Paths.get(workspaceRoot);
            if (root != null && root.isAbsolute() && root.normalize().equals(root) && base.equals(root.getParent())) {
                return null;
            }
        } catch (InvalidPathException ignored) {
            // 按不合法处理
        }
        return "工作目录根必须是 " + base + " 下直属的目录";
    }

    private Path getWorkspaceBase() {
        if (StrUtil.isBlank(workspaceBase)) {
            return null;
        }
        try {
            Path base = Paths.get(workspaceBase.trim());
            return base.isAbsolute() && base.getNameCount() > 0 ? base.normalize() : null;
        } catch (InvalidPathException e) {
            return null;
        }
    }

    // TODO @AI：方法内注释的序号噢；
    @Override
    public AiSandboxConfigTestRespVO testSandboxConfig(AiSandboxConfigSaveReqVO reqVO) {
        long startTime = System.currentTimeMillis();
        AiSandboxConfigTestRespVO respVO = new AiSandboxConfigTestRespVO().setSuccess(false);
        // 1. 校验表单：与保存一致，只校验字段，不校验名称唯一、可用用户
        AiSandboxConfigDO config = buildSandboxConfig(reqVO);
        validateSandboxConfigFields(config);

        // 2. 工作目录根：基准下直属的真实目录，且可以创建子目录
        Path probeDirectory;
        try {
            String rootReason = getWorkspaceRootUnusableReason(config.getWorkspaceRoot());
            if (rootReason != null) {
                return respVO.setMessage(rootReason).setElapsedMs(System.currentTimeMillis() - startTime);
            }
            Path root = Paths.get(config.getWorkspaceRoot());
            probeDirectory = Files.createDirectory(root.resolve(".ai1-sandbox-test-" + IdUtil.fastSimpleUUID()));
        } catch (IOException | RuntimeException e) {
            return respVO.setMessage("工作目录根不可写：" + e.getMessage()).setElapsedMs(System.currentTimeMillis() - startTime);
        }
        // 3. Runner：用实际的宿主机 Shell 在探测目录执行一条命令
        if (AiSandboxBackendTypeEnum.isRunner(config.getBackendType())) {
            try {
                return testRunner(respVO, probeDirectory).setElapsedMs(System.currentTimeMillis() - startTime);
            } finally {
                deleteProbeDirectory(probeDirectory);
            }
        }
        try {
            // 3. Docker 可用
            respVO.setDockerVersion(dockerClient.getServerVersion());
            // 4. 临时容器：同样的加固参数，挂载探测目录，写入并读回，宿主侧也能读到
            String probeText = IdUtil.fastSimpleUUID();
            AiSandboxConfigDO.BackendConfig backendConfig = ObjUtil.defaultIfNull(config.getBackendConfig(), new AiSandboxConfigDO.BackendConfig());
            AiSandboxDockerClient.CommandResult result = dockerClient.runProbeContainer(AiSandboxDockerClient.ContainerSpec.builder()
                    .image(config.getImage()).hostDirectory(probeDirectory)
                    .user(dockerClient.prepareContainerUser(probeDirectory))
                    .cpus(backendConfig.getCpus()).memoryMb(backendConfig.getMemoryMb())
                    .pidsLimit(backendConfig.getPidsLimit()).networkEnabled(backendConfig.getNetworkEnabled()).build(),
                    ".probe", probeText);
            if (!result.isSuccess()) {
                return respVO.setMessage("临时容器执行失败：" + result.getError()
                        + "（镜像需要提供 /bin/sh、sleep 与 realpath）").setElapsedMs(System.currentTimeMillis() - startTime);
            }
            Path probeFile = probeDirectory.resolve(".probe");
            if (!Files.exists(probeFile) || !probeText.equals(Files.readString(probeFile, StandardCharsets.UTF_8))) {
                return respVO.setMessage("临时容器写入 /workspace 后，宿主侧没有读到相同内容：请确认工作目录根位于 Docker 可挂载的路径")
                        .setElapsedMs(System.currentTimeMillis() - startTime);
            }
            return respVO.setSuccess(true).setMessage("工作目录根可写；Docker " + respVO.getDockerVersion()
                    + " 可用；临时容器以非 root 启动，/workspace 读写正常").setElapsedMs(System.currentTimeMillis() - startTime);
        } catch (AiSandboxDockerException | IOException e) {
            return respVO.setMessage(e.getMessage()).setElapsedMs(System.currentTimeMillis() - startTime);
        } finally {
            deleteProbeDirectory(probeDirectory);
        }
    }

    // TODO @AI：方法注释；方法内注释；
    private static AiSandboxConfigTestRespVO testRunner(AiSandboxConfigTestRespVO respVO, Path probeDirectory) {
        String shellReason = AiSandboxRunnerShell.getUnavailableReason();
        if (shellReason != null) {
            return respVO.setMessage(shellReason);
        }
        String probeText = IdUtil.fastSimpleUUID();
        ExecResult result = AiSandboxRunnerShell.buildExecBackend(probeDirectory).run(ExecSpec.of("echo " + probeText));
        if (result.status() != ExecResult.Status.COMPLETED || result.exitCode() != 0 || !StrUtil.contains(result.stdout(), probeText)) {
            return respVO.setMessage("宿主机 Shell（" + AiSandboxRunnerShell.getShellName() + "）执行失败：" + StrUtil.blankToDefault(
                    StrUtil.trim(result.stderr()), result.status() + "，exit code " + result.exitCode()));
        }
        return respVO.setSuccess(true).setMessage("工作目录根可写；宿主机 " + AiSandboxRunnerShell.getOsName() + " 的 "
                + AiSandboxRunnerShell.getShellName() + " 可执行命令。Runner 直接在宿主机上执行，不做隔离，只用于受信部署");
    }

    private static void deleteProbeDirectory(Path directory) {
        try (Stream<Path> paths = Files.walk(directory, new FileVisitOption[0])) {
            List<Path> list = new ArrayList<>(paths.toList());
            list.sort(Comparator.reverseOrder());
            for (Path path : list) {
                Files.deleteIfExists(path);
            }
        } catch (IOException e) {
            log.warn("[deleteProbeDirectory][探测目录({}) 删除失败]", directory, e);
        }
    }

    // ========== 校验与构建 ==========

    private void validateSandboxConfig(Long id, AiSandboxConfigDO config) {
        // 1. 字段：只接入 Docker；Docker 必填镜像、工作目录根
        validateSandboxConfigFields(config);
        // 2. 名称同租户唯一
        AiSandboxConfigDO sameName = sandboxConfigMapper.selectByName(config.getName());
        if (sameName != null && ObjUtil.notEqual(sameName.getId(), id)) {
            throw exception(SANDBOX_CONFIG_NAME_DUPLICATE, config.getName());
        }
        // 3. 可用用户：只能选择本租户存在的用户（用户表按租户隔离）
        if (CollUtil.isNotEmpty(config.getUserIds())) {
            adminUserApi.validateUserList(config.getUserIds());
        }
        // 4. 开启时须至少选择一个可用用户
        if (CommonStatusEnum.isEnable(config.getStatus())) {
            validateSandboxConfigEnable(config);
        }
    }

    // TODO @AI：方法注释；方法内注释；
    // TODO @AI：看看这个类里，哪些注释，可以 vo validator 校验的；
    private void validateSandboxConfigFields(AiSandboxConfigDO config) {
        // 1. 执行后端：已接入；Runner 需要部署配置显式开启
        validateBackendType(config);
        boolean docker = AiSandboxBackendTypeEnum.isDocker(config.getBackendType());
        // 2. Docker 必填镜像、工作目录根、闲置回收时间；Runner 必填工作目录根
        if (docker && (StrUtil.isBlank(config.getImage()) || StrUtil.isBlank(config.getWorkspaceRoot())
                || config.getIdleTimeoutSeconds() == null)) {
            throw exception(SANDBOX_CONFIG_DOCKER_FIELD_REQUIRED);
        }
        // 3. 工作目录根：绝对路径，规范化后不变；Docker 不能包含逗号、冒号（--mount 参数的分隔符），Windows 宿主机的盘符允许冒号
        String workspaceRoot = config.getWorkspaceRoot();
        try {
            Path root = Paths.get(StrUtil.nullToEmpty(workspaceRoot));
            if (StrUtil.isBlank(workspaceRoot) || !root.isAbsolute() || root.getNameCount() == 0
                    || !root.normalize().toString().equals(StrUtil.removeSuffix(workspaceRoot, root.getFileSystem().getSeparator()))
                    || (docker && StrUtil.containsAny(workspaceRoot, ",", ":"))) {
                throw exception(SANDBOX_CONFIG_WORKSPACE_ROOT_INVALID);
            }
        } catch (InvalidPathException e) {
            throw exception(SANDBOX_CONFIG_WORKSPACE_ROOT_INVALID);
        }
        // 3.1 须是部署基准下直属的目录；未配置基准时不允许保存沙箱配置
        String rootReason = getWorkspaceRootPathInvalidReason(workspaceRoot);
        if (rootReason != null) {
            throw exception(SANDBOX_CONFIG_WORKSPACE_ROOT_OUT_OF_BASE, rootReason);
        }
        // 4. 镜像不能以 - 开头，避免被 docker 当作参数
        if (docker && (StrUtil.startWith(config.getImage().trim(), "-") || StrUtil.containsBlank(config.getImage().trim()))) {
            throw exception(SANDBOX_CONFIG_BACKEND_CONFIG_INVALID, "镜像格式不正确");
        }
    }

    private void validateBackendType(AiSandboxConfigDO config) {
        if (!AiSandboxBackendTypeEnum.isSupported(config.getBackendType())) {
            throw exception(SANDBOX_CONFIG_BACKEND_UNSUPPORTED, config.getBackendType());
        }
        if (AiSandboxBackendTypeEnum.isRunner(config.getBackendType()) && !runnerEnabled) {
            throw exception(SANDBOX_CONFIG_RUNNER_DISABLED);
        }
    }

    private void validateSandboxConfigEnable(AiSandboxConfigDO config) {
        validateBackendType(config);
        if (CollUtil.isEmpty(config.getUserIds())) {
            throw exception(SANDBOX_CONFIG_USER_REQUIRED);
        }
    }

    // TODO @AI：方法注释。类注释；
    // TODO @AI：一些 emptyToNull 都去掉；最近一些跟 ai 模块相关的提交都检查下。。。。
    // TODO @AI：链式调用！
    private static AiSandboxConfigDO buildSandboxConfig(AiSandboxConfigSaveReqVO reqVO) {
        AiSandboxConfigDO config = BeanUtils.toBean(reqVO, AiSandboxConfigDO.class);
        config.setName(StrUtil.trim(config.getName()));
        config.setImage(StrUtil.emptyToNull(StrUtil.trim(config.getImage())));
        config.setWorkspaceRoot(StrUtil.emptyToNull(StrUtil.trim(config.getWorkspaceRoot())));
        config.setUserIds(CollUtil.isEmpty(reqVO.getUserIds()) ? Collections.emptyList()
                : CollUtil.distinct(CollUtil.removeNull(new ArrayList<>(reqVO.getUserIds()))));
        // Docker 的闲置回收时间默认 1200 秒；其它后端不保存容器字段
        if (AiSandboxBackendTypeEnum.isDocker(config.getBackendType())) {
            config.setIdleTimeoutSeconds(ObjUtil.defaultIfNull(config.getIdleTimeoutSeconds(), DEFAULT_IDLE_TIMEOUT_SECONDS));
            config.setBackendConfig(ObjUtil.defaultIfNull(config.getBackendConfig(), new AiSandboxConfigDO.BackendConfig()));
        } else {
            config.setImage(null).setBackendConfig(null).setIdleTimeoutSeconds(null);
        }
        // 跨会话复用默认关闭：每个会话使用独立实例；Runner 没有容器可复用，始终关闭
        config.setReuseEnabled(AiSandboxBackendTypeEnum.isDocker(config.getBackendType()) && Boolean.TRUE.equals(config.getReuseEnabled()));
        return config;
    }

}
