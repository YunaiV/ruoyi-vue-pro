package cn.iocoder.yudao.module.ai.service.sandbox;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.ai.framework.ai.core.sandbox.AiExecHandle;
import cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.instance.AiSandboxInstancePageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxInstanceDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.mysql.sandbox.AiSandboxConfigMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.sandbox.AiSandboxInstanceMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.session.AiSessionMessageMapper;
import cn.iocoder.yudao.module.ai.dal.redis.RedisKeyConstants;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxInstanceStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai.service.sandbox.bo.AiSandboxWorkspaceRespBO;
import cn.iocoder.yudao.module.ai.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai.service.sandbox.docker.AiSandboxDockerException;
import cn.iocoder.yudao.module.ai.util.AiSandboxWorkspaceUtils;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SANDBOX_UNAVAILABLE;

/**
 * AI 沙箱实例 Service 实现类
 *
 * 【实例分配】实例表与 Agent、用户、会话解耦，由会话的 sandbox_instance_id 关联：
 * 1. 已关联实例的会话，始终使用自己的实例（配置的复用开关之后再改，也不迁移）
 * 2. 首次使用、配置开启复用：从同一用户、同一 Agent、同一配置的未删除会话所关联的实例中，找共享形态、目录有效的实例复用
 *    （使用中优先，已回收的也可以恢复）；找不到才创建共享实例。复用是业务查找，不做并发去重，
 *    同一时刻首次使用的多个会话可能各自创建实例，之后的新会话复用最近使用的那个
 * 3. 首次使用、配置关闭复用：创建独立实例，只属于本会话
 * 共享与独立用目录形态区分（见 {@link AiSandboxWorkspaceUtils}），不另存标识；关闭复用时创建的独立实例不会被共享
 *
 * 【并发说明】不引入 version、租约、心跳和额外的锁：
 * 1. 同一会话的执行沿现有执行链路串行；共享实例可能被同一用户的多个会话同时使用
 * 2. 状态流转都按预期状态、容器编号条件更新，更新失败即停止本次操作
 * 3. 回收 Job 只回收能确认空闲的实例：引用该实例的全部会话都没有生成中的回复（已删除的会话以执行锁判断），
 *    并且按候选读出时的容器编号、活跃时间认领；认领之后才删除容器。认领为「已回收」时保留容器编号，确认删除后才清空，
 *    删除失败、进程中断后由 Job 或下一次执行按它重试。判断依据是各会话的消息状态与执行锁，不承诺多节点之间完全没有竞态
 * 4. 初始化结果不明时保留「初始化」，由下一次执行在确认没有其它会话正在执行（可能正在初始化）后，按标签核对残留容器后接管；
 *    长时间停留在「初始化」、且引用它的会话都没有执行时，回收 Job 按标签删除残留容器后置为「已回收」。
 *    进程崩溃导致回复停留在「生成中」时无法证明执行已停止，保守跳过
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiSandboxInstanceServiceImpl implements AiSandboxInstanceService {

    /**
     * 配置已停用、已删除时的回收宽限：执行结束超过该时间即回收，不等待闲置回收时间
     */
    private static final long DISABLED_RECYCLE_GRACE_SECONDS = 60;
    /**
     * 共享实例正由其它会话初始化时，等待的轮询间隔，单位：毫秒
     */
    private static final long INITIALIZING_WAIT_INTERVAL_MILLIS = 1000;
    /**
     * 「初始化」停留超过该时间、且没有会话在执行时，回收 Job 清理残留容器：须大于创建容器的超时（300 秒）
     */
    private static final long STALE_INITIALIZING_SECONDS = 900;

    /**
     * 共享实例正由其它会话初始化时，最长等待时间，单位：毫秒
     */
    long initializingWaitMillis = 60_000;

    @Resource
    private AiSandboxInstanceMapper sandboxInstanceMapper;
    @Resource
    private AiSandboxConfigMapper sandboxConfigMapper;
    @Resource
    private AiSessionMapper sessionMapper;
    @Resource
    private AiSessionMessageMapper sessionMessageMapper;

    @Resource
    private AiSandboxConfigService sandboxConfigService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiAgentService agentService;

    @Resource
    private AiSandboxDockerClient dockerClient;
    @Resource
    private AiSandboxSkillSnapshotManager skillSnapshotManager;

    /**
     * 只读检查会话的执行锁：已删除会话的回复可能停留在「生成中」，只有执行锁能区分 worker 仍在执行还是已经停止，
     * 见 {@link #isSessionExecuting(AiSessionDO)}
     */
    @Resource
    private RedissonClient redissonClient;

    // ========== 执行入口 ==========

    @Override
    public AiSandboxRuntimeBO ensureSandboxInitialized(AiSessionDO session, AiAgentDO agent) {
        // 1.1 Agent 未绑定沙箱：不分配，沿用原路径
        if (agent.getSandboxConfigId() == null) {
            return null;
        }
        // 1.2 校验沙箱配置：Agent 未改配，且会话的实际用户可以使用
        AiSandboxConfigDO config = validateSandboxConfig(session, agent);
        // 1.3 本机、远程 Runner 都没有容器，工作区与技能快照都在本机的持久目录；远程 Runner 执行命令时再经 SFTP 同步，缺少连接配置时不可用
        boolean runner = AiSandboxBackendTypeEnum.isRunner(config.getBackendType());
        boolean remote = AiSandboxBackendTypeEnum.isRunnerRemote(config.getBackendType());
        if (remote && config.getBackendConfig() == null) {
            throw exception(SANDBOX_UNAVAILABLE, "远程 Runner 缺少连接配置");
        }

        // 2. 实例：已关联的沿用；首次使用时按配置的复用开关复用或创建
        AiSandboxInstanceDO instance = session.getSandboxInstanceId() != null
                ? sandboxInstanceMapper.selectById(session.getSandboxInstanceId())
                : allocateInstance(session, config);
        if (instance == null) {
            throw exception(SANDBOX_UNAVAILABLE, "沙箱实例不存在");
        }
        boolean shared = AiSandboxWorkspaceUtils.isShared(instance.getWorkspacePath());
        // 3. 工作区：挂载前校验实例所在的工作目录根仍在部署基准之下；已登记的目录访问不到时明确提示，不悄悄新建空目录；
        //    共享实例补建本会话的子目录；技能目录须在创建容器前存在（Docker 只读挂载）
        Path workspace = validateWorkspace(instance, shared);
        Path sessionWorkspace = prepareSessionWorkspace(workspace, shared, session.getId());
        Path skillsDirectory = prepareSkillsDirectory(workspace, shared);
        // 4. 执行环境：Docker 确保容器就绪；Runner 没有容器，只刷新活跃时间
        String containerId = runner ? ensureRunner(instance)
                : ensureContainer(instance, config, workspace, skillsDirectory, shared, session.getId());
        AiSandboxRuntimeBO runtime = AiSandboxRuntimeBO.builder().tenantId(TenantContextHolder.getTenantId()).userId(session.getUserId())
                .sandboxConfigId(config.getId()).backendType(config.getBackendType())
                .remoteConfig(remote ? config.getBackendConfig() : null).instanceId(instance.getId()).containerId(containerId)
                .shared(shared).sessionId(session.getId())
                .workspacePath(workspace).sessionWorkspacePath(sessionWorkspace)
                .containerWorkingDirectory(runner ? sessionWorkspace.toString() : AiSandboxWorkspaceUtils.getContainerWorkingDirectory(shared, session.getId()))
                // 工具开关：历史配置没有值时按开启处理
                .shellEnabled(ObjUtil.notEqual(config.getShellEnabled(), false))
                .readEnabled(ObjUtil.notEqual(config.getReadEnabled(), false))
                .writeEnabled(ObjUtil.notEqual(config.getWriteEnabled(), false))
                .build();
        // 5.1 技能快照：按会话用户同步本轮使用的技能
        if (runtime.isReadEnabled()) {
            syncSkillList(runtime, skillsDirectory, runner, agent);
            return runtime;
        }
        // 5.2 关闭了文件读取：技能改由 read_skill 从数据库读取，不同步快照；之前同步的快照一并移除，避免继续经 Bash 读到旧技能
        if (!skillSnapshotManager.clear(skillsDirectory, runtime.getSessionId())) {
            throw exception(SANDBOX_UNAVAILABLE, "旧的技能快照无法移除，请稍后重试");
        }
        return runtime;
    }

    @Override
    public AiSandboxWorkspaceRespBO getSessionWorkspace(AiSessionDO session, AiAgentDO agent, boolean create) {
        AiSandboxInstanceDO instance;
        if (session.getSandboxInstanceId() == null) {
            // 1. 会话还没有使用过沙箱：需要创建时按 Agent 的沙箱配置分配实例，否则没有工作目录。
            //    只分配实例、创建目录，不启动容器：此时没有生成中的回复，执行链路无法感知初始化在进行，容器留给下一次执行启动
            if (!create) {
                return null;
            }
            if (agent == null || agent.getSandboxConfigId() == null) {
                throw exception(SANDBOX_UNAVAILABLE, "智能体没有开启代码沙箱");
            }
            instance = allocateInstance(session, validateSandboxConfig(session, agent));
        } else {
            // 2. 已关联实例：校验实例目录，不启动容器
            instance = sandboxInstanceMapper.selectById(session.getSandboxInstanceId());
            if (instance == null) {
                throw exception(SANDBOX_UNAVAILABLE, "沙箱实例不存在");
            }
        }
        boolean shared = AiSandboxWorkspaceUtils.isShared(instance.getWorkspacePath());
        Path workspace = validateWorkspace(instance, shared);
        // 3. 会话目录：共享实例里本会话的子目录还没有创建时，需要创建才补建
        Path sessionWorkspace = AiSandboxWorkspaceUtils.getSessionDirectory(workspace, shared, session.getId());
        if (!Files.isDirectory(sessionWorkspace, LinkOption.NOFOLLOW_LINKS)) {
            if (!create) {
                return null;
            }
            sessionWorkspace = prepareSessionWorkspace(workspace, shared, session.getId());
        }
        // 4. 工具看到的工作目录：Docker 为容器内路径，Runner 为宿主机路径
        AiSandboxConfigDO config = sandboxConfigService.getSandboxConfig(instance.getSandboxConfigId());
        Integer backendType = config != null ? config.getBackendType() : null;
        return new AiSandboxWorkspaceRespBO().setSessionWorkspacePath(sessionWorkspace).setBackendType(backendType)
                .setWorkingDirectory(AiSandboxBackendTypeEnum.isRunner(backendType) ? sessionWorkspace.toString()
                        : AiSandboxWorkspaceUtils.getContainerWorkingDirectory(shared, session.getId()));
    }

    @Override
    public void grantSandboxWorkspacePath(Path path) {
        try {
            dockerClient.prepareContainerUser(path);
        } catch (IOException e) {
            log.warn("[grantSandboxWorkspacePath][路径({}) 授权失败]", path, e);
        }
    }

    /**
     * 校验会话可以使用 Agent 的沙箱配置
     *
     * @param session 会话
     * @param agent   Agent，须已绑定沙箱配置
     * @return 沙箱配置
     */
    @VisibleForTesting
    AiSandboxConfigDO validateSandboxConfig(AiSessionDO session, AiAgentDO agent) {
        // 1. Agent 已改配：会话保留原配置与实例，不悄悄迁移
        if (session.getSandboxConfigId() != null && ObjUtil.notEqual(session.getSandboxConfigId(), agent.getSandboxConfigId())) {
            throw exception(SANDBOX_UNAVAILABLE, "Agent 的沙箱配置已变更，本会话仍属于原沙箱配置，请新建会话后再使用沙箱");
        }
        // 2. 按会话的实际用户校验配置：公开或转用的 Agent 不授予沙箱权限
        AiSandboxConfigDO config = sandboxConfigService.getSandboxConfig(agent.getSandboxConfigId());
        String unusableReason = sandboxConfigService.getSandboxConfigUnusableReason(config, session.getUserId());
        if (unusableReason != null) {
            throw exception(SANDBOX_UNAVAILABLE, unusableReason);
        }
        return config;
    }

    /**
     * 准备实例的技能目录：须是真实目录，不能是符号链接
     */
    private static Path prepareSkillsDirectory(Path workspace, boolean shared) {
        Path skillsDirectory = AiSandboxWorkspaceUtils.getSkillsDirectory(workspace, shared);
        try {
            Files.createDirectories(skillsDirectory.getParent());
            if (!Files.isDirectory(skillsDirectory, LinkOption.NOFOLLOW_LINKS)) {
                Files.createDirectory(skillsDirectory);
            }
        } catch (IOException e) {
            log.error("[prepareSkillsDirectory][技能目录({}) 创建失败]", skillsDirectory, e);
            throw exception(SANDBOX_UNAVAILABLE, "工作区不可用：技能目录创建失败");
        }
        return skillsDirectory;
    }

    /**
     * 同步本轮的技能快照
     *
     * 1. 非共享实例：失败时移除本会话的旧快照，本轮不提供技能；旧快照也无法移除时，本轮整体不可用，不挂执行工具，
     *    避免继续执行撤权、修改前的旧技能
     * 2. 共享实例：整个技能目录挂载在同一容器内，其它会话的快照也看得到，任何失败或无法确认时本轮整体不可用。
     *    不加锁：同步前重读 Agent 的技能绑定，快照先写临时目录再原子改名，写入之后再校验其它会话的快照。
     *    多个会话（含多节点）同时同步、读到的技能不同时，后校验的一方能看到先写入的快照，按「其它会话仍在使用旧的技能快照」
     *    本轮不可用并移除自己的快照；但在它写入与移除之间，撤权前读到的旧内容会短暂出现在共享容器内
     */
    private void syncSkillList(AiSandboxRuntimeBO runtime, Path skillsDirectory, boolean runner, AiAgentDO agent) {
        String containerSkillsDirectory = runner ? null : AiSandboxDockerClient.CONTAINER_SKILLS;
        // 1. 非共享实例
        if (!runtime.isShared()) {
            try {
                runtime.setSkillSnapshot(skillSnapshotManager.sync(skillsDirectory, containerSkillsDirectory,
                        runtime.getSessionId(), agent, runtime.getUserId()));
            } catch (Exception e) {
                log.warn("[syncSkillList][会话({}) 的技能快照同步失败]", runtime.getSessionId(), e);
                if (!skillSnapshotManager.clear(skillsDirectory, runtime.getSessionId())) {
                    throw exception(SANDBOX_UNAVAILABLE, "技能同步失败，且旧的技能快照无法移除，请稍后重试");
                }
                runtime.setSkillError("技能同步失败，本轮暂不提供技能");
            }
            return;
        }

        // 2.1 共享实例：重读 Agent 的技能绑定，调用方传入的 Agent 可能是解绑前的旧数据，不能用它重新发布已解绑的技能
        AiAgentDO latestAgent = agentService.getAgent(agent.getId());
        if (latestAgent == null) {
            throw exception(SANDBOX_UNAVAILABLE, "Agent 不存在");
        }
        // 2.2 本会话的快照：失败时尽量移除旧快照，本轮不可用
        try {
            runtime.setSkillSnapshot(skillSnapshotManager.sync(skillsDirectory, containerSkillsDirectory,
                    runtime.getSessionId(), latestAgent, runtime.getUserId()));
        } catch (Exception e) {
            log.warn("[syncSkillList][共享实例({}) 中会话({}) 的技能快照同步失败]", runtime.getInstanceId(), runtime.getSessionId(), e);
            skillSnapshotManager.clear(skillsDirectory, runtime.getSessionId());
            throw exception(SANDBOX_UNAVAILABLE, "技能同步失败，请稍后重试");
        }
        // 2.3 其它会话的快照：同一用户、同一 Agent 当前可用的技能相同，与本轮快照不同的都已过期（撤权、下架、修改）。
        //     未执行的会话移除过期内容；正在执行的会话仍在使用自己的快照，不移除，有过期内容时本轮不可用，待其完成后重试。
        //     本轮不可用时同时移除本会话刚写入的快照：本轮不挂工具，不留下没有执行在用的新内容
        List<AiSessionDO> sessions = sessionMapper.selectListBySandboxInstanceIdsIgnoreDeleted(
                Collections.singleton(runtime.getInstanceId()));
        Set<Long> executingSessionIds = convertSet(filterList(sessions, this::isSessionExecuting), AiSessionDO::getId);
        String reason = skillSnapshotManager.pruneOtherSessionList(skillsDirectory, runtime.getSessionId(),
                runtime.getSkillSnapshot(), executingSessionIds);
        if (reason != null) {
            log.warn("[syncSkillList][共享实例({}) 中会话({}) 本轮不可用，原因({})]", runtime.getInstanceId(), runtime.getSessionId(), reason);
            if (!skillSnapshotManager.clear(skillsDirectory, runtime.getSessionId())) {
                log.warn("[syncSkillList][共享实例({}) 中会话({}) 的本轮快照移除失败]", runtime.getInstanceId(), runtime.getSessionId());
            }
            throw exception(SANDBOX_UNAVAILABLE, reason);
        }
    }

    /**
     * Runner 的实例：没有容器，状态保持「使用中」、容器编号为空，只刷新活跃时间；不参与容器的回收流程。
     * 「初始化」（首次、或上一次目录创建失败）、「已回收」（会话删除清理）时，目录已就绪后转为「使用中」
     *
     * @return 容器编号，始终为空
     */
    private String ensureRunner(AiSandboxInstanceDO instance) {
        if (AiSandboxInstanceStatusEnum.ACTIVE.getStatus().equals(instance.getStatus()) && instance.getContainerId() == null) {
            if (sandboxInstanceMapper.updateLastActiveTimeByIdAndActiveAndContainerId(instance.getId(), null) > 0) {
                return null;
            }
        } else if (instance.getContainerId() == null
                && sandboxInstanceMapper.updateInitializingByIdAndStatusAndContainerId(instance.getId(), instance.getStatus(), null) > 0
                && sandboxInstanceMapper.updateActiveByIdAndInitializing(instance.getId(), null) > 0) {
            return null;
        }
        throw exception(SANDBOX_UNAVAILABLE, "沙箱实例状态已变化，请重试");
    }

    /**
     * 首次使用沙箱的会话分配实例：开启复用时先找可复用的共享实例，找不到再创建
     */
    private AiSandboxInstanceDO allocateInstance(AiSessionDO session, AiSandboxConfigDO config) {
        // 1. 工作目录根须是部署基准下直属的真实目录
        String rootReason = sandboxConfigService.getWorkspaceRootUnusableReason(config.getWorkspaceRoot());
        if (rootReason != null) {
            throw exception(SANDBOX_UNAVAILABLE, "工作区不可用：" + rootReason);
        }
        Path root = Paths.get(config.getWorkspaceRoot());
        boolean reuse = Boolean.TRUE.equals(config.getReuseEnabled()) && AiSandboxBackendTypeEnum.isDocker(config.getBackendType());
        // 2. 开启复用：关联已有的共享实例，只在会话尚未关联实例时写入
        if (reuse) {
            AiSandboxInstanceDO reusable = findReusableInstance(session, config, root);
            if (reusable != null) {
                if (sessionMapper.updateSandboxByIdAndSandboxInstanceIdIsNull(session.getId(), config.getId(), reusable.getId()) == 0) {
                    throw exception(SANDBOX_UNAVAILABLE, "会话已删除或已关联沙箱实例，请重试");
                }
                session.setSandboxConfigId(config.getId()).setSandboxInstanceId(reusable.getId());
                return reusable;
            }
        }
        // 3. 创建实例：开启复用时为共享形态
        return createInstance(session, config, root, reuse);
    }

    /**
     * 查找可复用的共享实例：同一用户、同一 Agent、同一配置的未删除会话所关联的实例中，共享形态、目录有效、
     * 位于当前工作目录根下的实例；使用中优先，其次初始化中，再次已回收（可在原实例上恢复），同状态按最近活跃
     */
    private AiSandboxInstanceDO findReusableInstance(AiSessionDO session, AiSandboxConfigDO config, Path root) {
        // 1. 同一用户、同一 Agent、同一配置的其它未删除会话所关联的实例编号
        List<AiSessionDO> siblings = sessionMapper.selectListByUserIdAndAgentIdAndSandboxConfigId(
                session.getUserId(), session.getAgentId(), config.getId());
        Set<Long> instanceIds = new LinkedHashSet<>();
        siblings.forEach(sibling -> {
            if (ObjUtil.notEqual(sibling.getId(), session.getId())) {
                instanceIds.add(sibling.getSandboxInstanceId());
            }
        });
        if (instanceIds.isEmpty()) {
            return null;
        }
        // 2. 候选：同一配置、共享形态，且目录位于当前工作目录根下（目录已清理的实例，workspacePath 为空，不是共享形态）
        String rootPrefix = root.toAbsolutePath().normalize() + "/";
        List<AiSandboxInstanceDO> candidates = filterList(sandboxInstanceMapper.selectByIds(instanceIds), instance ->
                config.getId().equals(instance.getSandboxConfigId())
                        && AiSandboxWorkspaceUtils.isShared(instance.getWorkspacePath())
                        && instance.getWorkspacePath().startsWith(rootPrefix));
        // 3. 按状态优先级、最近活跃选出一个
        return candidates.stream().min(Comparator.comparingInt((AiSandboxInstanceDO instance) -> getReusePriority(instance.getStatus()))
                .thenComparing(AiSandboxInstanceDO::getLastActiveTime, Comparator.reverseOrder())).orElse(null);
    }

    /**
     * 获得实例的复用优先级：值越小越优先，依次为使用中、初始化、已回收
     *
     * @param status 实例状态
     * @return 优先级
     */
    private static int getReusePriority(Integer status) {
        if (AiSandboxInstanceStatusEnum.ACTIVE.getStatus().equals(status)) {
            return 0;
        }
        return AiSandboxInstanceStatusEnum.INITIALIZING.getStatus().equals(status) ? 1 : 2;
    }

    /**
     * 创建实例：事务内插入实例、写入目录快照并关联会话（{@link #createInstanceAndBindSession}），事务提交后再创建目录。
     * Docker 创建容器成功、Runner 目录就绪后（{@link #ensureRunner}）才转为「使用中」，目录创建失败时下一次执行补建
     */
    private AiSandboxInstanceDO createInstance(AiSessionDO session, AiSandboxConfigDO config, Path root, boolean shared) {
        // 1. 插入实例、写入目录快照、关联会话：经由代理调用，事务才生效；会话已删除、或已被关联时整体回滚
        AiSandboxInstanceDO instance = getSelf().createInstanceAndBindSession(session.getId(), config.getId(), root, shared);
        session.setSandboxConfigId(config.getId()).setSandboxInstanceId(instance.getId());
        // 2. 创建实例目录：事务已提交；失败时实例保持「初始化」，下一次执行重试创建
        createDirectory(Paths.get(instance.getWorkspacePath()));
        return instance;
    }

    /**
     * 插入实例并关联会话：同一事务插入「初始化」的实例（写入活跃时间）、写入目录快照，再按「会话尚未关联实例」条件写入会话的两个沙箱字段
     *
     * 目录按当前上下文的租户分区：调用方须在会话所属租户的上下文中调用（与 {@link #ensureSandboxInitialized} 同一线程），
     * 这里就地读取，不另行传递
     *
     * @param sessionId       会话编号
     * @param sandboxConfigId 沙箱配置编号
     * @param root            工作目录根
     * @param shared          是否为共享实例
     * @return 实例
     */
    @Transactional(rollbackFor = Exception.class)
    public AiSandboxInstanceDO createInstanceAndBindSession(Long sessionId, Long sandboxConfigId, Path root, boolean shared) {
        // 1. 插入实例：进入「初始化」，并写入活跃时间
        AiSandboxInstanceDO instance = AiSandboxInstanceDO.builder().sandboxConfigId(sandboxConfigId)
                .status(AiSandboxInstanceStatusEnum.INITIALIZING.getStatus()).lastActiveTime(LocalDateTime.now()).build();
        sandboxInstanceMapper.insert(instance);
        // 2. 写入目录快照：「工作目录根/租户编号/[shared/]实例编号」
        String workspacePath = AiSandboxWorkspaceUtils.buildInstanceDirectory(root, TenantContextHolder.getTenantId(),
                instance.getId(), shared).toString();
        sandboxInstanceMapper.updateWorkspacePathById(instance.getId(), workspacePath);
        instance.setWorkspacePath(workspacePath);
        // 3. 关联会话：会话已删除、或已被关联时抛出异常，已插入的实例随事务回滚
        if (sessionMapper.updateSandboxByIdAndSandboxInstanceIdIsNull(sessionId, sandboxConfigId, instance.getId()) == 0) {
            throw exception(SANDBOX_UNAVAILABLE, "会话已删除或已关联沙箱实例，请重试");
        }
        return instance;
    }

    /**
     * 创建目录（含不存在的上级目录）：失败时本轮沙箱不可用
     *
     * @param directory 目录
     */
    private static void createDirectory(Path directory) {
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            log.error("[createDirectory][目录({}) 创建失败]", directory, e);
            throw exception(SANDBOX_UNAVAILABLE, "工作区不可用：会话目录创建失败");
        }
    }

    /**
     * 校验实例目录：目录已清理、当前节点访问不到时不可用；只有尚未成功初始化（「初始化」）的实例才补建目录。
     * 实例所在的工作目录根须仍是部署基准下直属的真实目录，避免挂载到基准之外
     */
    @VisibleForTesting
    Path validateWorkspace(AiSandboxInstanceDO instance, boolean shared) {
        // 1. 目录已清理（会话删除后的目录清理）
        if (instance.getWorkspacePath() == null) {
            throw exception(SANDBOX_UNAVAILABLE, "工作区不可用：会话目录已清理");
        }
        // 2. 工作目录根须仍是部署基准下直属的真实目录
        Path workspace = Paths.get(instance.getWorkspacePath());
        String rootReason = sandboxConfigService.getWorkspaceRootUnusableReason(
                AiSandboxWorkspaceUtils.getRoot(workspace, shared).toString());
        if (rootReason != null) {
            throw exception(SANDBOX_UNAVAILABLE, "工作区不可用：" + rootReason);
        }
        // 3.1 实例目录已存在（不跟随符号链接）：直接使用
        if (Files.isDirectory(workspace, LinkOption.NOFOLLOW_LINKS)) {
            return workspace;
        }
        // 3.2 尚未成功初始化、且当前节点能访问工作目录根：补建目录；其它情况不悄悄新建空目录
        if (AiSandboxInstanceStatusEnum.INITIALIZING.getStatus().equals(instance.getStatus())
                && Files.isDirectory(AiSandboxWorkspaceUtils.getRoot(workspace, shared))) {
            createDirectory(workspace);
            return workspace;
        }
        throw exception(SANDBOX_UNAVAILABLE, "工作区不可用：会话目录不存在，或当前节点无法访问");
    }

    /**
     * 准备会话目录：独立实例即实例目录；共享实例在实例目录已存在的前提下补建本会话的子目录，拒绝符号链接；
     * 子目录的属主与容器用户一致（JVM 以 root 运行时，容器以 nobody 运行），容器内可以写入
     */
    private Path prepareSessionWorkspace(Path workspace, boolean shared, Long sessionId) {
        // 1. 独立实例、或共享实例的会话子目录已存在：直接使用
        Path sessionWorkspace = AiSandboxWorkspaceUtils.getSessionDirectory(workspace, shared, sessionId);
        if (!shared || Files.isDirectory(sessionWorkspace, LinkOption.NOFOLLOW_LINKS)) {
            return sessionWorkspace;
        }
        // 2. 同名位置被文件、符号链接占用：容器内可以创建指向任意位置的链接，拒绝使用
        if (Files.exists(sessionWorkspace, LinkOption.NOFOLLOW_LINKS)) {
            throw exception(SANDBOX_UNAVAILABLE, "工作区不可用：会话目录不是普通目录");
        }
        // 3. 创建会话子目录，并把属主改为容器用户
        createDirectory(sessionWorkspace);
        try {
            dockerClient.prepareContainerUser(sessionWorkspace);
        } catch (IOException e) {
            log.warn("[prepareSessionWorkspace][会话目录({}) 授权失败]", sessionWorkspace, e);
            throw exception(SANDBOX_UNAVAILABLE, "工作区不可用：会话目录授权失败");
        }
        return sessionWorkspace;
    }

    /**
     * 确保容器就绪：使用中且容器运行时直接使用并刷新活跃时间；容器已不存在、已回收、或没有挂载技能目录（旧版本创建）时在原实例上重建；
     * 初始化中时，共享实例若有其它会话正在执行（可能正在初始化）则等待，否则核对残留后接管。
     * 重建、接管时进入「初始化」与启动成功转为「使用中」都会写入活跃时间，即每次发起都已刷新
     *
     * @return 容器编号
     */
    private String ensureContainer(AiSandboxInstanceDO instance, AiSandboxConfigDO config, Path workspace,
                                   Path skillsDirectory, boolean shared, Long sessionId) {
        // 0. 等待其它会话初始化的截止时间：等待不计入重试次数
        long waitDeadline = System.currentTimeMillis() + initializingWaitMillis;
        // 条件更新失败表示状态已被回收 Job 或其它会话改变：重读后按新状态再处理，最多 3 次
        for (int attempt = 0; attempt < 3; ) {
            Integer status = instance.getStatus();
            // 1. 使用中：容器运行中、且已挂载技能目录则直接使用；已停止、已不存在、未挂载技能目录则重建
            if (AiSandboxInstanceStatusEnum.ACTIVE.getStatus().equals(status)) {
                String containerId = instance.getContainerId();
                Boolean running = dockerClient.isContainerRunning(containerId);
                Boolean mounted = Boolean.TRUE.equals(running) ? dockerClient.isSkillsMounted(containerId) : Boolean.FALSE;
                if (running == null || mounted == null) {
                    throw exception(SANDBOX_UNAVAILABLE, "Docker 不可用，无法确认沙箱容器的状态");
                }
                if (running && mounted) {
                    // 开始使用：刷新活跃时间；失败表示容器已被回收 Job 认领
                    if (sandboxInstanceMapper.updateLastActiveTimeByIdAndActiveAndContainerId(instance.getId(), containerId) > 0) {
                        return containerId;
                    }
                } else if (running && shared && isOtherSessionExecuting(instance.getId(), sessionId)) {
                    // 共享容器需要重建以挂载技能目录，但其它会话正在使用：不打断，本轮不可用
                    throw exception(SANDBOX_UNAVAILABLE, "沙箱容器需要重建以挂载技能目录，但同一 Agent 的其它会话正在使用，请稍后重试");
                } else if (sandboxInstanceMapper.updateInitializingByIdAndStatusAndContainerId(instance.getId(), status, containerId) > 0) {
                    // 删除失败时保留「初始化」，下一次执行按标签核对残留后接管
                    if (!dockerClient.removeContainer(containerId)) {
                        throw exception(SANDBOX_UNAVAILABLE, "沙箱容器删除失败，无法重建，请稍后重试");
                    }
                    return createContainer(instance, config, workspace, skillsDirectory);
                }
            // 2. 已回收：容器编号仍在时（上一次删除未确认）先删除；之后在原实例上重建，挂回原目录
            } else if (AiSandboxInstanceStatusEnum.RECYCLED.getStatus().equals(status)) {
                String containerId = instance.getContainerId();
                if (containerId != null && !dockerClient.removeContainer(containerId)) {
                    throw exception(SANDBOX_UNAVAILABLE, "上一次回收的沙箱容器删除失败，请稍后重试");
                }
                if (sandboxInstanceMapper.updateInitializingByIdAndStatusAndContainerId(instance.getId(), status, containerId) > 0) {
                    return createContainer(instance, config, workspace, skillsDirectory);
                }
            // 3. 初始化：首次启动，或上一次初始化结果不明
            } else if (AiSandboxInstanceStatusEnum.INITIALIZING.getStatus().equals(status)) {
                // 3.1 共享实例：其它会话正在执行时，可能正在初始化，等待它完成，不接管
                if (shared && isOtherSessionExecuting(instance.getId(), sessionId)) {
                    if (System.currentTimeMillis() >= waitDeadline) {
                        throw exception(SANDBOX_UNAVAILABLE, "沙箱正在由同一 Agent 的其它会话启动，请稍后重试");
                    }
                    sleepQuietly(INITIALIZING_WAIT_INTERVAL_MILLIS);
                    instance = reloadInstance(instance.getId());
                    continue;
                }
                // 3.2 没有其它执行：上一次初始化已经结束，按标签核对并删除残留容器后接管
                removeLeftoverContainerList(instance.getId(), workspace);
                if (sandboxInstanceMapper.updateInitializingByIdAndStatusAndContainerId(instance.getId(), status, null) > 0) {
                    return createContainer(instance, config, workspace, skillsDirectory);
                }
            }
            // 4. 本次条件更新失败：重读实例，按最新状态重试
            instance = reloadInstance(instance.getId());
            attempt++;
        }
        throw exception(SANDBOX_UNAVAILABLE, "沙箱实例状态已变化，请重试");
    }

    /**
     * 重新读取实例：条件更新失败、等待其它会话初始化后，按最新状态继续处理
     *
     * @param id 实例编号
     * @return 实例
     */
    private AiSandboxInstanceDO reloadInstance(Long id) {
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(id);
        if (instance == null) {
            throw exception(SANDBOX_UNAVAILABLE, "沙箱实例不存在");
        }
        return instance;
    }

    /**
     * 删除上一次初始化的残留容器：按租户、实例、目录标签查出后逐个删除；Docker 不可用、任一删除失败时本轮不可用，实例保持「初始化」
     *
     * @param instanceId 实例编号
     * @param workspace  实例目录
     */
    private void removeLeftoverContainerList(Long instanceId, Path workspace) {
        List<String> containerIds;
        try {
            containerIds = dockerClient.listContainerIds(TenantContextHolder.getTenantId(), instanceId, workspace);
        } catch (AiSandboxDockerException e) {
            throw exception(SANDBOX_UNAVAILABLE, "Docker 不可用：" + e.getMessage());
        }
        for (String containerId : containerIds) {
            if (!dockerClient.removeContainer(containerId)) {
                throw exception(SANDBOX_UNAVAILABLE, "上一次初始化的残留容器删除失败，请稍后重试");
            }
        }
    }

    /**
     * 在「初始化」状态下创建容器：成功时写入容器编号并转为「使用中」；确认失败且没有残留时置为「已回收」；结果不明时保留「初始化」
     */
    private String createContainer(AiSandboxInstanceDO instance, AiSandboxConfigDO config, Path workspace, Path skillsDirectory) {
        // 1. 创建容器：按租户、实例、目录打标签，挂载实例目录与技能目录，以与目录属主一致的用户运行
        AiSandboxConfigDO.BackendConfig backendConfig = ObjUtil.defaultIfNull(config.getBackendConfig(), new AiSandboxConfigDO.BackendConfig());
        String containerId;
        try {
            AiSandboxDockerClient.ContainerSpec spec = AiSandboxDockerClient.ContainerSpec.builder()
                    .tenantId(TenantContextHolder.getTenantId()).instanceId(instance.getId())
                    .image(backendConfig.getImage()).hostDirectory(workspace).skillsDirectory(skillsDirectory)
                    .user(dockerClient.prepareContainerUser(workspace))
                    .cpus(backendConfig.getCpus()).memoryMb(backendConfig.getMemoryMb())
                    .pidsLimit(backendConfig.getPidsLimit()).networkEnabled(backendConfig.getNetworkEnabled()).build();
            containerId = dockerClient.createContainer(spec);
        } catch (AiSandboxDockerException e) {
            // 1.1 启动失败：确认没有残留时置为「已回收」；结果不明时保留「初始化」，由下一次执行或回收 Job 按标签核对
            if (e.isDefinite()) {
                sandboxInstanceMapper.updateRecycledByIdAndStatusAndContainerIdAndLastActiveTime(instance.getId(),
                        AiSandboxInstanceStatusEnum.INITIALIZING.getStatus(), null, null);
            }
            log.warn("[createContainer][沙箱实例({}) 容器启动失败，确认无残留({})]", instance.getId(), e.isDefinite(), e);
            throw exception(SANDBOX_UNAVAILABLE, "沙箱容器启动失败：" + e.getMessage());
        } catch (IOException e) {
            // 1.2 目录授权失败：尚未创建容器，置为「已回收」
            sandboxInstanceMapper.updateRecycledByIdAndStatusAndContainerIdAndLastActiveTime(instance.getId(),
                    AiSandboxInstanceStatusEnum.INITIALIZING.getStatus(), null, null);
            log.warn("[createContainer][沙箱实例({}) 目录授权失败]", instance.getId(), e);
            throw exception(SANDBOX_UNAVAILABLE, "工作区不可用：会话目录授权失败");
        }
        // 2. 转为「使用中」并写入容器编号：期间状态已被改变（如回收 Job 清理）时，删除刚创建的容器
        if (sandboxInstanceMapper.updateActiveByIdAndInitializing(instance.getId(), containerId) == 0) {
            dockerClient.removeContainer(containerId);
            throw exception(SANDBOX_UNAVAILABLE, "沙箱实例状态已变化，请重试");
        }
        return containerId;
    }

    @Override
    public void finishSandboxExecution(AiSandboxRuntimeBO runtime) {
        if (runtime == null) {
            return;
        }
        try {
            if (runtime.isShared() || runtime.getContainerId() == null) {
                // 共享实例：只结束本次执行经工具启动的后台命令（按命令记录的容器内 PID），不影响同一容器内其它会话的进程；
                // 命令自行脱离的孙进程可能残留，由闲置回收删除容器时清理。
                // Runner（宿主机执行）：同样只结束本次执行记录的后台命令，不做宿主机上的全局清理
                for (AiExecHandle handle : runtime.getBackgroundHandles()) {
                    killQuietly(handle);
                }
            } else {
                // 独立实例：结束本次执行在容器里启动的全部进程（含后台命令）；容器保留给本会话的下一次执行
                dockerClient.killContainerProcesses(runtime.getContainerId());
            }
        } finally {
            // 刷新活跃时间，闲置从这里算起；容器已被回收或更换时不更新
            updateSandboxActiveTime(runtime);
        }
    }

    @Override
    public void updateSandboxActiveTime(AiSandboxRuntimeBO runtime) {
        sandboxInstanceMapper.updateLastActiveTimeByIdAndActiveAndContainerId(runtime.getInstanceId(), runtime.getContainerId());
    }

    /**
     * 结束一条后台命令：已结束的跳过；失败只记录日志，不影响其它命令的结束与活跃时间的刷新
     *
     * @param handle 后台命令
     */
    private static void killQuietly(AiExecHandle handle) {
        try {
            // 仍在运行时才结束
            if (handle.isAlive()) {
                handle.kill();
            }
        } catch (Exception e) {
            log.warn("[killQuietly][后台命令({}) 结束失败]", handle.id(), e);
        }
    }

    // ========== 查询 ==========

    @Override
    public PageResult<AiSandboxInstanceDO> getSandboxInstancePage(AiSandboxInstancePageReqVO pageReqVO) {
        return sandboxInstanceMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AiSandboxInstanceDO> getUnrecycledSandboxInstanceList(Collection<Long> sandboxConfigIds) {
        if (CollUtil.isEmpty(sandboxConfigIds)) {
            return Collections.emptyList();
        }
        return sandboxInstanceMapper.selectListBySandboxConfigIdsAndStatusNot(sandboxConfigIds,
                AiSandboxInstanceStatusEnum.RECYCLED.getStatus());
    }

    @Override
    public Map<Long, List<AiSessionDO>> getSessionListMapByInstanceIds(Collection<Long> instanceIds) {
        if (CollUtil.isEmpty(instanceIds)) {
            return Collections.emptyMap();
        }
        return convertMultiMap(sessionMapper.selectListBySandboxInstanceIds(instanceIds), AiSessionDO::getSandboxInstanceId);
    }

    // ========== 回收 Job ==========

    @Override
    public int recycleIdleSandboxInstanceList() {
        // 0. 重试：已认领为「已回收」、容器尚未确认删除的实例
        int count = 0;
        for (AiSandboxInstanceDO instance : sandboxInstanceMapper.selectListByStatusAndContainerIdNotNull(
                AiSandboxInstanceStatusEnum.RECYCLED.getStatus())) {
            if (removeClaimedContainer(instance.getId(), instance.getContainerId())) {
                count++;
            }
        }
        // 1. 候选：使用中、且至少已闲置宽限时间的实例；不按配置筛选，配置已删除的实例也能回收
        LocalDateTime now = LocalDateTime.now();
        List<AiSandboxInstanceDO> candidates = sandboxInstanceMapper.selectListByStatusAndLastActiveTimeLe(
                AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), now.minusSeconds(DISABLED_RECYCLE_GRACE_SECONDS));
        // 1.2 长时间停留在「初始化」的实例：启动被中断、结果不明，且之后没有再执行
        List<AiSandboxInstanceDO> staleCandidates = sandboxInstanceMapper.selectListByStatusAndLastActiveTimeLe(
                AiSandboxInstanceStatusEnum.INITIALIZING.getStatus(), now.minusSeconds(STALE_INITIALIZING_SECONDS));
        if (candidates.isEmpty() && staleCandidates.isEmpty()) {
            return count;
        }
        for (AiSandboxInstanceDO instance : staleCandidates) {
            try {
                if (recycleStaleInitializingInstance(instance)) {
                    count++;
                }
            } catch (Exception e) {
                log.warn("[recycleIdleSandboxInstanceList][沙箱实例({}) 的残留容器清理失败，保留待重试]", instance.getId(), e);
            }
        }
        if (candidates.isEmpty()) {
            return count;
        }
        // 1.3 候选关联的配置：已逻辑删除的查不到，与不存在一样按宽限回收
        Map<Long, AiSandboxConfigDO> configMap = convertMap(sandboxConfigMapper.selectByIds(
                convertSet(candidates, AiSandboxInstanceDO::getSandboxConfigId)), AiSandboxConfigDO::getId);
        for (AiSandboxInstanceDO instance : candidates) {
            // 2. 截止时间：配置开启时按其当前的闲置回收时间；已停用、已删除、不存在时，执行结束超过宽限即回收
            // Runner 的实例没有容器，不参与回收
            AiSandboxConfigDO config = configMap.get(instance.getSandboxConfigId());
            if (instance.getContainerId() == null
                    || (config != null && !AiSandboxBackendTypeEnum.isDocker(config.getBackendType()))) {
                continue;
            }
            long idleSeconds = config != null && CommonStatusEnum.isEnable(config.getStatus())
                    ? ObjUtil.defaultIfNull(config.getIdleTimeoutSeconds(), AiSandboxConfigServiceImpl.DEFAULT_IDLE_TIMEOUT_SECONDS)
                    : DISABLED_RECYCLE_GRACE_SECONDS;
            if (instance.getLastActiveTime().isAfter(now.minusSeconds(idleSeconds))) {
                continue;
            }
            // 3. 回收
            try {
                if (recycleInstance(instance)) {
                    count++;
                }
            } catch (Exception e) {
                log.warn("[recycleIdleSandboxInstanceList][沙箱实例({}) 回收失败，保留待重试]", instance.getId(), e);
            }
        }
        return count;
    }

    /**
     * 回收单个候选：引用该实例的任一会话仍在执行时跳过；按候选读出时的容器编号、活跃时间认领后，再删除容器
     *
     * @return 是否回收成功
     */
    private boolean recycleInstance(AiSandboxInstanceDO instance) {
        // 1. 引用该实例的会话（含已删除）仍在执行（含排队）时跳过：不凭活跃时间或「使用中」推断执行已结束
        List<AiSessionDO> sessions = sessionMapper.selectListBySandboxInstanceIdsIgnoreDeleted(Collections.singleton(instance.getId()));
        if (CollUtil.anyMatch(sessions, this::isSessionExecuting)) {
            return false;
        }
        // 2. 认领：候选读出之后有新的执行开始使用（刷新了活跃时间）、或容器已更换时更新失败，跳过
        if (sandboxInstanceMapper.updateRecycledByIdAndStatusAndContainerIdAndLastActiveTime(instance.getId(), AiSandboxInstanceStatusEnum.ACTIVE.getStatus(),
                instance.getContainerId(), instance.getLastActiveTime()) == 0) {
            return false;
        }
        // 3. 删除容器；失败时保留「已回收」与容器编号，下次重试
        return removeClaimedContainer(instance.getId(), instance.getContainerId());
    }

    /**
     * 删除已认领为「已回收」的容器：确认删除后清空容器编号；失败时保留「已回收」与容器编号，由回收 Job 或下一次执行重试
     */
    private boolean removeClaimedContainer(Long instanceId, String containerId) {
        if (!dockerClient.removeContainer(containerId)) {
            log.warn("[removeClaimedContainer][沙箱实例({}) 的容器({}) 删除失败，保留容器编号待重试]", instanceId, containerId);
            return false;
        }
        sandboxInstanceMapper.updateContainerIdToNullByIdAndRecycledAndContainerId(instanceId, containerId);
        return true;
    }

    /**
     * 回收长时间停留在「初始化」的实例：引用它的会话都没有执行时，按标签（租户、实例、目录）删除残留容器，
     * 再按读出时的活跃时间置为「已回收」；期间有新的执行接管（刷新了活跃时间）时不更新
     *
     * 目录已清理、Runner 的实例不处理
     *
     * @param instance 候选实例：「初始化」且活跃时间早于 {@link #STALE_INITIALIZING_SECONDS} 之前
     * @return 是否回收成功；跳过、残留容器删除失败、被新的执行接管时返回 false
     */
    private boolean recycleStaleInitializingInstance(AiSandboxInstanceDO instance) {
        // 1.1 目录已清理：没有可核对的目录标签
        if (instance.getWorkspacePath() == null) {
            return false;
        }
        // 1.2 Runner 没有容器：停留在「初始化」是目录尚未创建成功，保留给下一次执行补建
        AiSandboxConfigDO config = sandboxConfigMapper.selectById(instance.getSandboxConfigId());
        if (config != null && AiSandboxBackendTypeEnum.isRunner(config.getBackendType())) {
            return false;
        }
        // 1.3 引用该实例的会话（含已删除）仍在执行时跳过：初始化可能仍在进行
        List<AiSessionDO> sessions = sessionMapper.selectListBySandboxInstanceIdsIgnoreDeleted(Collections.singleton(instance.getId()));
        if (CollUtil.anyMatch(sessions, this::isSessionExecuting)) {
            return false;
        }
        // 2. 按标签删除残留容器：任一删除失败时保留「初始化」，下次重试
        for (String containerId : dockerClient.listContainerIds(TenantContextHolder.getTenantId(), instance.getId(),
                Paths.get(instance.getWorkspacePath()))) {
            if (!dockerClient.removeContainer(containerId)) {
                return false;
            }
        }
        // 3. 按读出时的活跃时间置为「已回收」
        return sandboxInstanceMapper.updateRecycledByIdAndStatusAndContainerIdAndLastActiveTime(instance.getId(), AiSandboxInstanceStatusEnum.INITIALIZING.getStatus(),
                null, instance.getLastActiveTime()) > 0;
    }

    /**
     * 除指定会话外，引用该实例的其它会话（含已删除）是否有正在执行的
     */
    private boolean isOtherSessionExecuting(Long instanceId, Long sessionId) {
        return CollUtil.anyMatch(sessionMapper.selectListBySandboxInstanceIdsIgnoreDeleted(Collections.singleton(instanceId)),
                session -> ObjUtil.notEqual(session.getId(), sessionId) && isSessionExecuting(session));
    }

    /**
     * 同一用户、同一 Agent 下尚未关联实例的会话（未删除）是否有正在执行的：执行中才会查找、复用共享实例
     */
    private boolean isUnboundSessionExecuting(AiSessionDO session) {
        return CollUtil.anyMatch(sessionMapper.selectListByUserIdAndAgentIdAndSandboxInstanceIdIsNull(session.getUserId(),
                session.getAgentId()), this::isSessionExecuting);
    }

    /**
     * 会话是否仍在执行
     *
     * 1. 未删除的会话：有生成中的回复即视为未结束
     * 2. 已删除的会话：删除时消息随之逻辑删除，但停止是异步的，需绕过逻辑删除读取生成中的回复；
     *    已删除的会话不会再开始新的执行，只看这些回复是否仍持有执行锁
     */
    private boolean isSessionExecuting(AiSessionDO session) {
        // 1. 未删除的会话
        if (!Boolean.TRUE.equals(session.getDeleted())) {
            return CollUtil.isNotEmpty(sessionMessageMapper.selectIdListBySessionIdAndRoleAndStatus(session.getId(),
                    AiSessionMessageRoleEnum.ASSISTANT.getRole(), AiSessionMessageStatusEnum.GENERATING.getStatus()));
        }
        // 2. 已删除的会话
        List<Long> messageIds = sessionMessageMapper.selectIdListBySessionIdAndStatusIgnoreDeleted(session.getId(),
                AiSessionMessageStatusEnum.GENERATING.getStatus());
        return CollUtil.anyMatch(messageIds, messageId -> redissonClient.getLock(
                String.format(RedisKeyConstants.SESSION_TASK_LOCK, messageId)).isLocked());
    }

    @Override
    public int cleanDeletedSessionSandboxWorkspaceList() {
        int count = 0;
        for (AiSessionDO session : sessionMapper.selectListByDeletedAndSandboxInstanceIdNotNull()) {
            try {
                if (cleanSessionWorkspace(session)) {
                    count++;
                }
            } catch (Exception e) {
                log.warn("[cleanDeletedSessionSandboxWorkspaceList][会话({}) 的沙箱目录清理失败，保留待重试]", session.getId(), e);
            }
        }
        return count;
    }

    /**
     * 清理单个已删除会话：本会话执行已停止后，共享实例在其它会话都没有执行时删除本会话的子目录；实例不再被其它会话引用时，回收容器、删除实例目录；
     * 最后清空会话的实例关联（重试锚点）。仍被其它会话引用的实例，容器与实例目录保留
     *
     * @return 是否清理完成
     */
    private boolean cleanSessionWorkspace(AiSessionDO session) {
        // 1. 执行未停止时跳过
        if (isSessionExecuting(session)) {
            return false;
        }
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(session.getSandboxInstanceId());
        if (instance != null && instance.getWorkspacePath() != null) {
            Path workspace = Paths.get(instance.getWorkspacePath());
            boolean shared = AiSandboxWorkspaceUtils.isShared(instance.getWorkspacePath());
            // 2. 共享实例：其它会话正在执行时跳过，下次重试；否则删除本会话的子目录，当前节点访问不到实例目录时保留，下次重试。
            //    同一用户、同一 Agent 下尚未关联实例的会话正在执行时也跳过：它可能已查到本实例、即将复用关联，
            //    此时回收容器、删除目录会让它关联到已清理的实例（复用的关联只在会话行上条件更新）
            //    须先查未关联、再查已关联，不加锁。不变式：本会话已删除，不再能被新请求选为复用来源（复用只查未删除会话），
            //    经本会话拿到本实例作候选的，只有本会话删除前就已开始执行、尚未关联的分配；分配在执行中进行，关联前后都在执行。
            //    它在第一项查询时未关联，被第一项看到；之后才关联，被第二项看到。经其它未删除会话找到本实例的新分配，
            //    由第 3 步的引用回查看到，实例保留。反过来先查已关联时，两项查询之间完成关联的分配两项都看不到
            if (shared && (isUnboundSessionExecuting(session) || isOtherSessionExecuting(instance.getId(), session.getId()))) {
                return false;
            }
            // 2.1 本会话的子目录：以工作目录根判断能否访问存储，实例目录本身可能已不存在（创建失败、上次清理已删除）
            if (shared && !deleteDirectory(workspace.resolve(String.valueOf(session.getId())),
                    String.valueOf(session.getId()), AiSandboxWorkspaceUtils.getRoot(workspace, shared))) {
                return false;
            }
            // 2.2 本会话的技能快照：技能目录不存在（旧版本创建的实例）时跳过
            Path skillsDirectory = AiSandboxWorkspaceUtils.getSkillsDirectory(workspace, shared);
            if (Files.isDirectory(skillsDirectory, LinkOption.NOFOLLOW_LINKS) && !deleteDirectory(
                    skillsDirectory.resolve(String.valueOf(session.getId())), String.valueOf(session.getId()), skillsDirectory)) {
                return false;
            }
            // 3. 实例不再被其它会话引用：回收容器，删除实例目录与技能目录
            boolean referenced = CollUtil.anyMatch(sessionMapper.selectListBySandboxInstanceIdsIgnoreDeleted(
                    Collections.singleton(instance.getId())), other -> ObjUtil.notEqual(other.getId(), session.getId()));
            if (!referenced) {
                if (!recycleUnreferencedInstance(instance, workspace)) {
                    return false;
                }
                if (!deleteDirectory(workspace, String.valueOf(instance.getId()), AiSandboxWorkspaceUtils.getRoot(workspace, shared))) {
                    return false;
                }
                if (!deleteDirectory(skillsDirectory, String.valueOf(instance.getId()), AiSandboxWorkspaceUtils.getRoot(workspace, shared))) {
                    return false;
                }
                sandboxInstanceMapper.updateWorkspacePathById(instance.getId(), null);
            }
        }
        // 4. 清空会话的实例关联
        sessionMapper.updateSandboxInstanceIdToNullIgnoreDeleted(session.getId(), session.getSandboxInstanceId());
        return true;
    }

    /**
     * 回收已无会话引用的实例的容器：使用中的按容器编号认领后删除；已回收但容器未确认删除的重试删除；
     * 初始化中的（没有会话会再执行它）按标签核对删除
     *
     * @param instance  沙箱实例
     * @param workspace 实例的工作目录，按标签核对初始化中的容器时使用
     * @return 是否已无容器
     */
    private boolean recycleUnreferencedInstance(AiSandboxInstanceDO instance, Path workspace) {
        // 1. 使用中：按容器编号认领为「已回收」后删除容器；Runner 的实例没有容器，只置为「已回收」
        if (AiSandboxInstanceStatusEnum.ACTIVE.getStatus().equals(instance.getStatus())) {
            return sandboxInstanceMapper.updateRecycledByIdAndStatusAndContainerIdAndLastActiveTime(instance.getId(),
                    instance.getStatus(), instance.getContainerId(), null) > 0
                    && (instance.getContainerId() == null || removeClaimedContainer(instance.getId(), instance.getContainerId()));
        }
        // 2. 已回收但容器未确认删除：重试删除
        if (AiSandboxInstanceStatusEnum.RECYCLED.getStatus().equals(instance.getStatus()) && instance.getContainerId() != null) {
            return removeClaimedContainer(instance.getId(), instance.getContainerId());
        }
        // 3. 初始化中：容器编号尚未写入，按实例标签查出容器逐个删除，全部删除后再置为「已回收」；
        //    明确是 Runner 时没有容器，不访问 Docker；配置不存在时无法确认后端，仍按标签核对
        if (AiSandboxInstanceStatusEnum.INITIALIZING.getStatus().equals(instance.getStatus())) {
            AiSandboxConfigDO config = sandboxConfigMapper.selectById(instance.getSandboxConfigId());
            if (config == null || !AiSandboxBackendTypeEnum.isRunner(config.getBackendType())) {
                for (String containerId : dockerClient.listContainerIds(TenantContextHolder.getTenantId(), instance.getId(), workspace)) {
                    if (!dockerClient.removeContainer(containerId)) {
                        return false;
                    }
                }
            }
            sandboxInstanceMapper.updateRecycledByIdAndStatusAndContainerIdAndLastActiveTime(instance.getId(),
                    instance.getStatus(), null, null);
        }
        return true;
    }

    /**
     * 删除目录：路径必须是绝对、已规范化，且末段为预期名称（实例编号或会话编号）；不跟随符号链接（容器内可以创建指向任意位置的链接）
     *
     * @param directory    待删除的目录
     * @param expectedName 末段的预期名称
     * @param anchor       目录不存在时，用它判断当前节点能否访问存储：它仍存在说明目录已删除；它也不存在时保留，可能是未挂载
     * @return 是否已删除（含本来就不存在）；访问不到、或删除失败时返回 false
     */
    static boolean deleteDirectory(Path directory, String expectedName, Path anchor) {
        // 1. 路径校验
        if (!directory.isAbsolute() || !directory.normalize().equals(directory) || directory.getNameCount() < 3
                || !expectedName.equals(directory.getFileName().toString())) {
            log.error("[deleteDirectory][目录({}) 不符合约定，拒绝删除]", directory);
            return false;
        }
        // 2. 目录不存在
        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
            return anchor != null && Files.isDirectory(anchor);
        }
        // 3. 递归删除，不跟随符号链接：链接本身按文件删除
        try {
            Files.walkFileTree(directory, new SimpleFileVisitor<Path>() {

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                    if (exc != null) {
                        throw exc;
                    }
                    Files.delete(dir);
                    return FileVisitResult.CONTINUE;
                }

            });
            return true;
        } catch (IOException e) {
            log.warn("[deleteDirectory][目录({}) 删除失败]", directory, e);
            return false;
        }
    }

    /**
     * 等待指定时长，用于轮询沙箱启动；等待中被中断时按沙箱不可用抛出业务异常
     *
     * @param millis 等待的毫秒数
     */
    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            // 恢复中断标记，交给上层线程感知后结束
            Thread.currentThread().interrupt();
            throw exception(SANDBOX_UNAVAILABLE, "等待沙箱启动时被中断");
        }
    }

    /**
     * 获得自身的代理对象，解决 AOP 生效问题
     *
     * @return 自己
     */
    private AiSandboxInstanceServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
