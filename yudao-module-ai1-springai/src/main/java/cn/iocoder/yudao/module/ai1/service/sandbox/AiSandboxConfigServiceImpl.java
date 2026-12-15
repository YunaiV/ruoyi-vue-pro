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
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxSshAuthTypeEnum;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai1.service.sandbox.docker.AiSandboxDockerException;
import cn.iocoder.yudao.module.ai1.service.sandbox.runner.AiSandboxRunnerShell;
import cn.iocoder.yudao.module.ai1.service.sandbox.runner.AiSandboxSshClient;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;

/**
 * AI 沙箱配置 Service 实现类
 *
 * 1. 请求结构（必填、长度、枚举、Docker 镜像格式、远程连接字段）由 {@link AiSandboxConfigSaveReqVO} 校验；
 *    这里校验依赖部署与运行环境的部分：Runner 开关、工作目录根的路径规则与部署基准、名称唯一、可用用户、远程认证凭据
 * 2. 执行后端创建后不能修改；Runner 不保存闲置回收时间，也不开启复用；本机 Runner 不保存后端参数，远程 Runner 只保存 SSH 连接
 * 3. 远程 Runner 的密码、私钥只写不回显：修改、测试时留空，且主机、端口、用户名、认证方式、主机指纹都未变才沿用已保存的
 * 4. 测试只做探测：Docker 用临时容器读写探测目录，本机 Runner 用宿主机 Shell 执行一条命令，远程 Runner 按主机指纹连接远程主机，均不保存配置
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
        validateSandboxConfig(config, null);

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
        validateSandboxConfig(updateObj, config);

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
        AiSandboxConfigDO config = validateSandboxConfigExists(id);
        // 1.2 仍被 Agent 绑定时禁止删除
        if (agentService.getAgentCountBySandboxConfigId(id) > 0) {
            throw exception(SANDBOX_CONFIG_USED_BY_AGENT);
        }
        // 1.3 Docker 仍有未回收的容器时禁止删除：已回收的实例保留，会话之后再执行时提示配置不存在。
        //     Runner（本机、远程）没有容器，实例一直「使用中」、不参与回收，不阻断；实例目录仍随会话删除清理
        if (AiSandboxBackendTypeEnum.isDocker(config.getBackendType())
                && CollUtil.isNotEmpty(sandboxInstanceMapper.selectListBySandboxConfigIdsAndStatusNot(
                Collections.singleton(id), AiSandboxInstanceStatusEnum.RECYCLED.getStatus()))) {
            throw exception(SANDBOX_CONFIG_HAS_CONTAINER);
        }

        // 2. 删除
        sandboxConfigMapper.deleteById(id);
    }

    /**
     * 校验沙箱配置存在
     *
     * @param id 编号
     * @return 沙箱配置
     */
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
        if (AiSandboxBackendTypeEnum.valueOf(config.getBackendType()) == null) {
            return "沙箱执行后端不支持";
        }
        if (getWorkspaceBase() == null) {
            return "服务未配置沙箱工作目录基准";
        }
        // 本机 Runner：部署配置未开启、宿主机缺少 Shell 时不可用，不改走其它后端
        if (AiSandboxBackendTypeEnum.isRunnerLocal(config.getBackendType())) {
            if (!runnerEnabled) {
                return "服务未开启 Runner（宿主机执行）";
            }
            String shellReason = AiSandboxRunnerShell.getUnavailableReason();
            if (shellReason != null) {
                return shellReason;
            }
        }
        // 远程 Runner：共用部署开关；远程主机的连通性在执行时校验，不可用时直接失败，不回退本机
        if (AiSandboxBackendTypeEnum.isRunnerRemote(config.getBackendType()) && !runnerEnabled) {
            return "服务未开启 Runner（远程执行）";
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

    /**
     * 获得部署配置的工作目录基准
     *
     * @return 规范化后的绝对路径；未配置、不是绝对路径或路径不合法时为 null
     */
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

    @Override
    public AiSandboxConfigTestRespVO testSandboxConfig(AiSandboxConfigSaveReqVO reqVO) {
        long startTime = System.currentTimeMillis();
        AiSandboxConfigTestRespVO respVO = new AiSandboxConfigTestRespVO().setSuccess(false);
        // 1. 校验表单：与保存一致，只校验字段，不校验名称唯一、可用用户；带编号时按同样的规则沿用已保存的远程凭据
        AiSandboxConfigDO config = buildSandboxConfig(reqVO);
        validateSandboxConfigFields(config, reqVO.getId() != null ? sandboxConfigMapper.selectById(reqVO.getId()) : null);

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
        // 3. Runner：本机用实际的宿主机 Shell 在探测目录执行一条命令；远程按主机指纹连接远程主机
        if (AiSandboxBackendTypeEnum.isRunner(config.getBackendType())) {
            try {
                return (AiSandboxBackendTypeEnum.isRunnerLocal(config.getBackendType()) ? testRunner(respVO, probeDirectory)
                        : testRunnerRemote(respVO, config.getBackendConfig())).setElapsedMs(System.currentTimeMillis() - startTime);
            } finally {
                deleteProbeDirectory(probeDirectory);
            }
        }
        try {
            // 4.1 Docker 可用
            respVO.setDockerVersion(dockerClient.getServerVersion());
            // 4.2 临时容器：同样的加固参数，挂载探测目录，写入并读回，宿主侧也能读到
            String probeText = IdUtil.fastSimpleUUID();
            AiSandboxConfigDO.BackendConfig backendConfig = ObjUtil.defaultIfNull(config.getBackendConfig(), new AiSandboxConfigDO.BackendConfig());
            AiSandboxDockerClient.CommandResult result = dockerClient.runProbeContainer(AiSandboxDockerClient.ContainerSpec.builder()
                    .image(backendConfig.getImage()).hostDirectory(probeDirectory)
                    .user(dockerClient.prepareContainerUser(probeDirectory))
                    .cpus(backendConfig.getCpus()).memoryMb(backendConfig.getMemoryMb())
                    .pidsLimit(backendConfig.getPidsLimit()).networkEnabled(backendConfig.getNetworkEnabled()).build(),
                    ".probe", probeText);
            if (!result.isSuccess()) {
                return respVO.setMessage("临时容器执行失败：" + result.getError()
                        + "（镜像需要提供 /bin/sh、sleep 与 realpath）").setElapsedMs(System.currentTimeMillis() - startTime);
            }
            // 4.3 宿主侧读回：确认工作目录根确实挂载进了容器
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

    /**
     * 测试 Runner：用实际使用的宿主机 Shell（Linux、macOS 为 bash，Windows 为 cmd.exe）在探测目录执行 echo，确认能执行并读到输出
     *
     * @param respVO         测试结果，在其上写入结论
     * @param probeDirectory 探测目录：作为命令的当前目录，由调用方删除
     * @return 测试结果
     */
    private static AiSandboxConfigTestRespVO testRunner(AiSandboxConfigTestRespVO respVO, Path probeDirectory) {
        // 1. 宿主机缺少 Shell 时直接失败
        String shellReason = AiSandboxRunnerShell.getUnavailableReason();
        if (shellReason != null) {
            return respVO.setMessage(shellReason);
        }
        // 2. 执行 echo 随机文本：须正常结束、退出码为 0，且输出包含该文本
        String probeText = IdUtil.fastSimpleUUID();
        ExecResult result = AiSandboxRunnerShell.buildExecBackend(probeDirectory).run(ExecSpec.of("echo " + probeText));
        if (result.status() != ExecResult.Status.COMPLETED || result.exitCode() != 0 || !StrUtil.contains(result.stdout(), probeText)) {
            return respVO.setMessage("宿主机 Shell（" + AiSandboxRunnerShell.getShellName() + "）执行失败：" + StrUtil.blankToDefault(
                    StrUtil.trim(result.stderr()), result.status() + "，exit code " + result.exitCode()));
        }
        return respVO.setSuccess(true).setMessage("工作目录根可写；宿主机 " + AiSandboxRunnerShell.getOsName() + " 的 "
                + AiSandboxRunnerShell.getShellName() + " 可执行命令。Runner 直接在宿主机上执行，不做隔离，只用于受信部署");
    }

    /**
     * 测试远程 Runner：按主机指纹校验后登录远程主机并探测；失败原因由 SSH 客户端脱敏，不含凭据
     *
     * @param respVO        测试结果，在其上写入结论
     * @param backendConfig 远程连接，凭据已补全
     * @return 测试结果
     */
    private static AiSandboxConfigTestRespVO testRunnerRemote(AiSandboxConfigTestRespVO respVO, AiSandboxConfigDO.BackendConfig backendConfig) {
        try {
            AiSandboxSshClient.test(backendConfig);
        } catch (RuntimeException e) {
            return respVO.setMessage("远程主机连接失败：" + e.getMessage());
        }
        return respVO.setSuccess(true).setMessage("工作目录根可写；远程主机 " + backendConfig.getHost() + ":" + backendConfig.getPort()
                + " 连接成功，主机指纹已校验。远程 Runner 直接在该主机上执行，不做隔离，只用于受信部署");
    }

    /**
     * 删除测试时创建的探测目录：先删子项再删目录，失败只记日志，不影响测试结果
     *
     * @param directory 探测目录
     */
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

    /**
     * 校验保存的沙箱配置：字段、名称唯一、可用用户，以及开启时的前提
     *
     * @param config    由请求构建的配置；编号新增时为 null
     * @param oldConfig 已保存的配置，用于沿用远程凭据；新增时为 null
     */
    private void validateSandboxConfig(AiSandboxConfigDO config, AiSandboxConfigDO oldConfig) {
        // 1. 字段：执行后端、工作目录根、远程认证凭据
        validateSandboxConfigFields(config, oldConfig);
        // 2. 名称同租户唯一
        AiSandboxConfigDO sameName = sandboxConfigMapper.selectByName(config.getName());
        if (sameName != null && ObjUtil.notEqual(sameName.getId(), config.getId())) {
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

    /**
     * 校验依赖部署与运行环境的字段，保存与测试共用；必填、长度、镜像格式等请求结构已由 VO 校验
     *
     * @param config    由请求构建的配置；远程 Runner 补全后的凭据写回其中
     * @param oldConfig 已保存的配置，用于沿用远程凭据；可为 null
     */
    private void validateSandboxConfigFields(AiSandboxConfigDO config, AiSandboxConfigDO oldConfig) {
        // 1. 执行后端：已接入；Runner 需要部署配置显式开启
        validateBackendType(config);
        // 2.1 工作目录根：按当前宿主机的文件系统规则，须是绝对路径、规范化后不变；
        //     Docker 不能包含逗号、冒号（--mount 参数的分隔符），Windows 宿主机的盘符允许冒号
        String workspaceRoot = config.getWorkspaceRoot();
        try {
            Path root = Paths.get(StrUtil.nullToEmpty(workspaceRoot));
            if (!root.isAbsolute() || root.getNameCount() == 0
                    || !root.normalize().toString().equals(StrUtil.removeSuffix(workspaceRoot, root.getFileSystem().getSeparator()))
                    || (AiSandboxBackendTypeEnum.isDocker(config.getBackendType()) && StrUtil.containsAny(workspaceRoot, ",", ":"))) {
                throw exception(SANDBOX_CONFIG_WORKSPACE_ROOT_INVALID);
            }
        } catch (InvalidPathException e) {
            throw exception(SANDBOX_CONFIG_WORKSPACE_ROOT_INVALID);
        }
        // 2.2 须是部署基准下直属的目录；未配置基准时不允许保存沙箱配置
        String rootReason = getWorkspaceRootPathInvalidReason(workspaceRoot);
        if (rootReason != null) {
            throw exception(SANDBOX_CONFIG_WORKSPACE_ROOT_OUT_OF_BASE, rootReason);
        }
        // 3. 远程 Runner：认证凭据
        if (AiSandboxBackendTypeEnum.isRunnerRemote(config.getBackendType())) {
            resolveRemoteCredential(config, oldConfig);
        }
    }

    /**
     * 校验执行后端已定义；Runner（本机、远程）还要求部署配置显式开启
     *
     * @param config 沙箱配置
     */
    private void validateBackendType(AiSandboxConfigDO config) {
        if (AiSandboxBackendTypeEnum.valueOf(config.getBackendType()) == null) {
            throw exception(SANDBOX_CONFIG_BACKEND_UNSUPPORTED, config.getBackendType());
        }
        if (AiSandboxBackendTypeEnum.isRunner(config.getBackendType()) && !runnerEnabled) {
            throw exception(SANDBOX_CONFIG_RUNNER_DISABLED);
        }
    }

    /**
     * 补全并校验远程 Runner 的认证凭据：只保留当前认证方式的凭据；请求留空时，仅在主机、端口、用户名、认证方式、主机指纹
     * 都与已保存的一致时沿用已保存的，任一项变化都须重新填写，避免把已保存的凭据发往新的目的地
     *
     * @param config    由请求构建的远程 Runner 配置，补全后的凭据写回其中
     * @param oldConfig 已保存的配置；新增、或测试未传编号时为 null
     */
    // TODO @AI：是不是默认都返回给前端，不搞这么复杂的逻辑噢？保持和项目的风格。。。。
    private static void resolveRemoteCredential(AiSandboxConfigDO config, AiSandboxConfigDO oldConfig) {
        AiSandboxConfigDO.BackendConfig backendConfig = config.getBackendConfig();
        boolean password = AiSandboxSshAuthTypeEnum.isPassword(backendConfig.getAuthType());
        String credential = password ? backendConfig.getPassword() : backendConfig.getPrivateKey();
        if (StrUtil.isEmpty(credential) && isSameRemoteTarget(backendConfig, oldConfig)) {
            credential = password ? oldConfig.getBackendConfig().getPassword() : oldConfig.getBackendConfig().getPrivateKey();
        }
        if (StrUtil.isEmpty(credential)) {
            throw exception(SANDBOX_CONFIG_REMOTE_CREDENTIAL_REQUIRED, password ? "登录密码" : "私钥");
        }
        backendConfig.setPassword(password ? credential : null).setPrivateKey(password ? null : credential);
    }

    /**
     * 判断是否与已保存的远程 Runner 是同一目的地：主机、端口、用户名、认证方式、主机指纹都一致
     *
     * @param backendConfig 由请求构建的远程连接
     * @param oldConfig     已保存的配置，可为 null
     * @return 是否同一目的地
     */
    // TODO @AI：是不是默认都返回给前端，不搞这么复杂的逻辑噢？保持和项目的风格。。。。
    private static boolean isSameRemoteTarget(AiSandboxConfigDO.BackendConfig backendConfig, AiSandboxConfigDO oldConfig) {
        if (oldConfig == null || !AiSandboxBackendTypeEnum.isRunnerRemote(oldConfig.getBackendType())
                || oldConfig.getBackendConfig() == null) {
            return false;
        }
        AiSandboxConfigDO.BackendConfig old = oldConfig.getBackendConfig();
        return ObjUtil.equal(backendConfig.getHost(), old.getHost()) && ObjUtil.equal(backendConfig.getPort(), old.getPort())
                && ObjUtil.equal(backendConfig.getUsername(), old.getUsername())
                && ObjUtil.equal(backendConfig.getAuthType(), old.getAuthType())
                && ObjUtil.equal(backendConfig.getHostKeyFingerprint(), old.getHostKeyFingerprint());
    }

    /**
     * 校验沙箱配置可以开启：执行后端可用，且至少选择了一个可用用户
     *
     * @param config 沙箱配置
     */
    private void validateSandboxConfigEnable(AiSandboxConfigDO config) {
        validateBackendType(config);
        if (CollUtil.isEmpty(config.getUserIds())) {
            throw exception(SANDBOX_CONFIG_USER_REQUIRED);
        }
    }

    /**
     * 由请求构建配置：去掉名称、镜像、工作目录根两端的空白，可用用户去空去重；工具开关为空时默认开启，允许执行的命令去重；
     * Docker 补默认的闲置回收时间，只保存容器字段；远程 Runner 只保存 SSH 字段，端口默认 22；本机 Runner 不保存后端参数
     *
     * @param reqVO 保存、测试的请求
     * @return 配置；编号沿用请求
     */
    private static AiSandboxConfigDO buildSandboxConfig(AiSandboxConfigSaveReqVO reqVO) {
        // 1. 通用字段；跨会话复用默认关闭，Runner 没有容器可复用，始终关闭
        boolean docker = AiSandboxBackendTypeEnum.isDocker(reqVO.getBackendType());
        AiSandboxConfigDO config = BeanUtils.toBean(reqVO, AiSandboxConfigDO.class)
                .setName(StrUtil.trim(reqVO.getName()))
                .setWorkspaceRoot(StrUtil.trim(reqVO.getWorkspaceRoot()))
                .setUserIds(CollUtil.isEmpty(reqVO.getUserIds()) ? Collections.emptyList()
                        : CollUtil.distinct(CollUtil.removeNull(new ArrayList<>(reqVO.getUserIds()))))
                .setReuseEnabled(docker && Boolean.TRUE.equals(reqVO.getReuseEnabled()))
                .setShellEnabled(ObjUtil.defaultIfNull(reqVO.getShellEnabled(), true))
                .setReadEnabled(ObjUtil.defaultIfNull(reqVO.getReadEnabled(), true))
                .setWriteEnabled(ObjUtil.defaultIfNull(reqVO.getWriteEnabled(), true))
                .setAllowedShellCommands(CollUtil.isEmpty(reqVO.getAllowedShellCommands()) ? Collections.emptyList()
                        : CollUtil.distinct(convertList(reqVO.getAllowedShellCommands(), StrUtil::trim)));
        // 2.1 Docker：闲置回收时间默认 1200 秒，后端参数为空时各项取默认值；只保存容器字段
        AiSandboxConfigDO.BackendConfig backendConfig = ObjUtil.defaultIfNull(config.getBackendConfig(), new AiSandboxConfigDO.BackendConfig());
        if (docker) {
            return config.setIdleTimeoutSeconds(ObjUtil.defaultIfNull(config.getIdleTimeoutSeconds(), DEFAULT_IDLE_TIMEOUT_SECONDS))
                    .setBackendConfig(AiSandboxConfigDO.BackendConfig.builder().image(StrUtil.trim(backendConfig.getImage()))
                            .cpus(backendConfig.getCpus()).memoryMb(backendConfig.getMemoryMb()).pidsLimit(backendConfig.getPidsLimit())
                            .networkEnabled(backendConfig.getNetworkEnabled()).build());
        }
        // 2.2 远程 Runner：只保存 SSH 字段，端口默认 22
        if (AiSandboxBackendTypeEnum.isRunnerRemote(reqVO.getBackendType())) {
            return config.setIdleTimeoutSeconds(null).setBackendConfig(AiSandboxConfigDO.BackendConfig.builder().host(StrUtil.trim(backendConfig.getHost()))
                    .port(ObjUtil.defaultIfNull(backendConfig.getPort(), AiSandboxSshClient.DEFAULT_PORT)).username(StrUtil.trim(backendConfig.getUsername()))
                    .authType(backendConfig.getAuthType()).password(backendConfig.getPassword()).privateKey(backendConfig.getPrivateKey())
                    .hostKeyFingerprint(StrUtil.trim(backendConfig.getHostKeyFingerprint())).build());
        }
        // 2.3 本机 Runner：不保存后端参数
        return config.setBackendConfig(null).setIdleTimeoutSeconds(null);
    }

}
