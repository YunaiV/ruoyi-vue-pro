package cn.iocoder.yudao.module.ai.service.sandbox;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.instance.AiSandboxInstancePageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxInstanceDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillFileDO;
import cn.iocoder.yudao.module.ai.dal.mysql.sandbox.AiSandboxConfigMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.sandbox.AiSandboxInstanceMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.session.AiSessionMessageMapper;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxInstanceStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.enums.skill.AiSkillFileTypeEnum;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai.service.sandbox.bo.AiSandboxWorkspaceRespBO;
import cn.iocoder.yudao.module.ai.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai.service.sandbox.docker.AiSandboxDockerException;
import cn.iocoder.yudao.module.ai.service.skill.AiSkillFileService;
import cn.iocoder.yudao.module.ai.service.skill.AiSkillService;
import cn.iocoder.yudao.module.ai.util.AiSandboxWorkspaceUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.google.common.collect.ImmutableList;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.AdditionalAnswers;
import org.mockito.stubbing.Answer;
import org.redisson.api.RLock;
import org.springaicommunity.agent.common.exec.ExecHandle;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.springframework.transaction.TransactionStatus;
import org.springframework.util.FileSystemUtils;

import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SANDBOX_UNAVAILABLE;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiSandboxInstanceServiceImpl} 的单元测试：覆盖执行入口的首次分配、复用开关（共享 / 独立）、重建与权限隔离，
 * 回收 Job 的空闲判定、认领与失败恢复，以及已删除会话的目录清理
 *
 * @author 芋道源码
 */
@Import({AiSandboxInstanceServiceImpl.class, AiSandboxConfigServiceImpl.class, AiSandboxSkillSnapshotManager.class})
public class AiSandboxInstanceServiceImplTest extends BaseDbUnitTest {

    private static final Long TENANT_ID = 1L;
    private static final Long USER_ID = 100L;
    private static final Long OTHER_USER_ID = 200L;

    @Resource
    private AiSandboxInstanceServiceImpl sandboxInstanceService;
    @Resource
    private AiSandboxConfigServiceImpl sandboxConfigService;

    @Resource
    private AiSandboxConfigMapper sandboxConfigMapper;
    @Resource
    private AiSandboxInstanceMapper sandboxInstanceMapper;
    @Resource
    private AiSessionMapper sessionMapper;
    @Resource
    private AiSessionMessageMapper sessionMessageMapper;

    @MockitoBean
    private AiSandboxDockerClient dockerClient;
    @MockitoBean
    private AiAgentService agentService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private RedissonClient redissonClient;
    @MockitoBean
    private TransactionTemplate transactionTemplate;
    @MockitoBean
    private AiSkillService skillService;
    @MockitoBean
    private AiSkillFileService skillFileService;

    @TempDir
    Path tempDir;

    private Path root;
    private RLock lock;

    @BeforeEach
    @SuppressWarnings("unchecked")
    public void setUp() throws Exception {
        TenantContextHolder.setTenantId(TENANT_ID);
        root = Files.createDirectory(tempDir.resolve("root"));
        // 部署基准：tempDir；工作目录根为其下直属的 root
        ReflectionTestUtils.setField(sandboxConfigService, "workspaceBase", tempDir.toString());
        // Runner：默认关闭（Spring 上下文在测试间复用，需要重置）
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", false);
        // 事务：单元测试中直接执行
        when(transactionTemplate.execute(any())).thenAnswer(invocation ->
                ((TransactionCallback<Object>) invocation.getArgument(0)).doInTransaction(mock(TransactionStatus.class)));
        // Docker：容器编号按调用次数生成
        when(dockerClient.prepareContainerUser(any())).thenReturn("501:20");
        when(dockerClient.listContainerIds(anyLong(), anyLong(), any())).thenReturn(Collections.emptyList());
        when(dockerClient.removeContainer(anyString())).thenReturn(true);
        when(dockerClient.createContainer(any())).thenReturn("cid-1", "cid-2", "cid-3");
        when(dockerClient.isContainerRunning(anyString())).thenReturn(true);
        when(dockerClient.isSkillsMounted(anyString())).thenReturn(true);
        // 执行锁：默认未持有
        lock = mock(RLock.class);
        when(redissonClient.getLock(anyString())).thenReturn(lock);
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    public void testEnsure_agentWithoutSandbox() {
        AiSessionDO session = insertSession(null);

        // 调用：Agent 未绑定沙箱，沿用原路径
        assertNull(sandboxInstanceService.ensureSandboxInitialized(session, new AiAgentDO().setId(1L).setSkillEnabled(false)));
        // 断言：不分配实例
        assertTrue(sandboxInstanceMapper.selectList().isEmpty());
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testEnsure_firstTime() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);

        // 调用
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        // 断言：实例为使用中，容器、目录按「根/租户/实例」
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(runtime.getInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), instance.getStatus());
        assertEquals("cid-1", instance.getContainerId());
        assertNotNull(instance.getLastActiveTime());
        Path workspace = root.resolve(String.valueOf(TENANT_ID)).resolve(String.valueOf(instance.getId()));
        assertEquals(workspace.toString(), instance.getWorkspacePath());
        assertTrue(Files.isDirectory(workspace));
        assertEquals("cid-1", runtime.getContainerId());
        assertEquals(workspace, runtime.getWorkspacePath());
        assertEquals(USER_ID, runtime.getUserId());
        // 断言：会话写入配置与实例
        AiSessionDO dbSession = sessionMapper.selectById(session.getId());
        assertEquals(config.getId(), dbSession.getSandboxConfigId());
        assertEquals(instance.getId(), dbSession.getSandboxInstanceId());
        // 断言：首次启动前核对残留容器，挂载本实例的目录
        verify(dockerClient).listContainerIds(TENANT_ID, instance.getId(), workspace);
        // 断言：独立实例，Shell 直接使用 /workspace
        assertFalse(runtime.isShared());
        assertEquals(workspace, runtime.getSessionWorkspacePath());
        assertEquals("/workspace", runtime.getContainerWorkingDirectory());
        verify(dockerClient).createContainer(argThatSpec(instance.getId(), workspace));
    }

    @Test
    public void testEnsure_reuseRefreshesLastActiveTime() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        AiSandboxRuntimeBO first = sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        LocalDateTime oldTime = LocalDateTime.now().minusHours(1).withNano(0);
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(first.getInstanceId()).setLastActiveTime(oldTime));

        // 调用：同一会话再次执行
        AiSandboxRuntimeBO second = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), buildAgent(config));
        // 断言：沿用同一实例与容器，刷新活跃时间，不再创建容器
        assertEquals(first.getInstanceId(), second.getInstanceId());
        assertEquals("cid-1", second.getContainerId());
        assertTrue(sandboxInstanceMapper.selectById(first.getInstanceId()).getLastActiveTime().isAfter(oldTime));
        verify(dockerClient, times(1)).createContainer(any());
        assertEquals(1, sandboxInstanceMapper.selectList().size());
    }

    @Test
    public void testEnsure_rebuildAfterRecycle() throws Exception {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        AiSandboxRuntimeBO first = sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        Files.write(first.getWorkspacePath().resolve("a.txt"), "hello".getBytes(StandardCharsets.UTF_8));
        // 回收：清空容器编号，行保留
        assertEquals(1, sandboxInstanceMapper.updateRecycledByIdAndStatusAndContainerIdAndLastActiveTime(first.getInstanceId(),
                AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), "cid-1", null));

        // 调用：下一次执行
        AiSandboxRuntimeBO second = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), buildAgent(config));
        // 断言：同一实例编号、同一目录，新容器；目录中的文件保留
        assertEquals(first.getInstanceId(), second.getInstanceId());
        assertEquals(first.getWorkspacePath(), second.getWorkspacePath());
        assertEquals("cid-2", second.getContainerId());
        assertEquals("hello", new String(Files.readAllBytes(second.getWorkspacePath().resolve("a.txt")), StandardCharsets.UTF_8));
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(first.getInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), instance.getStatus());
        assertEquals("cid-2", instance.getContainerId());
        assertEquals(1, sandboxInstanceMapper.selectList().size());
    }

    @Test
    public void testEnsure_containerGoneRebuild() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        AiSandboxRuntimeBO first = sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        // mock 方法：容器已停止或被手工删除
        when(dockerClient.isContainerRunning("cid-1")).thenReturn(false);

        // 调用
        AiSandboxRuntimeBO second = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), buildAgent(config));
        // 断言：删除旧容器后在原实例上重建
        verify(dockerClient).removeContainer("cid-1");
        assertEquals(first.getInstanceId(), second.getInstanceId());
        assertEquals("cid-2", second.getContainerId());
    }

    @Test
    public void testEnsure_dockerUnknownState() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        when(dockerClient.isContainerRunning("cid-1")).thenReturn(null);

        // 调用，并断言异常：无法确认容器状态时不重建，避免误删正在使用的容器
        assertSandboxUnavailable(
                () -> sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), buildAgent(config)));
        verify(dockerClient, never()).removeContainer(anyString());
    }

    @Test
    public void testEnsure_userNotAuthorized() {
        // 可用用户为空：不授权任何人
        AiSandboxConfigDO emptyConfig = insertConfig(Collections.emptyList());
        AiSessionDO session = insertSession(null);

        // 调用
        ServiceException ex = assertSandboxUnavailable(
                () -> sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(emptyConfig)));
        // 断言
        assertEquals("沙箱不可用：无权使用沙箱配置", ex.getMessage());

        // 公开或转用的 Agent：按会话的实际用户校验
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(OTHER_USER_ID));
        assertSandboxUnavailable(
                () -> sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config)));
        // 断言：不分配实例，不启动容器
        assertTrue(sandboxInstanceMapper.selectList().isEmpty());
        assertNull(sessionMapper.selectById(session.getId()).getSandboxInstanceId());
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testEnsure_configDisabled() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        sandboxConfigMapper.updateById(new AiSandboxConfigDO().setId(config.getId()).setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用：停用后的下一次执行不可用
        ServiceException ex = assertSandboxUnavailable(
                () -> sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), buildAgent(config)));
        // 断言
        assertEquals("沙箱不可用：沙箱配置已停用", ex.getMessage());
    }

    @Test
    public void testEnsure_agentConfigChanged() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSandboxConfigDO other = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));

        // 调用：Agent 改配后，会话仍属于原配置，不悄悄迁移
        ServiceException ex = assertSandboxUnavailable(
                () -> sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), buildAgent(other)));
        // 断言
        assertTrue(ex.getMessage().contains("请新建会话"));
        assertEquals(1, sandboxInstanceMapper.selectList().size());
    }

    @Test
    public void testEnsure_reuseDisabledSessionsIsolated() {
        AiSandboxConfigDO config = insertConfig(ImmutableList.of(USER_ID, OTHER_USER_ID));
        AiSessionDO session1 = insertSession(null);
        AiSessionDO session2 = insertSession(null).setUserId(OTHER_USER_ID);

        // 调用：两个会话各自执行
        AiSandboxRuntimeBO runtime1 = sandboxInstanceService.ensureSandboxInitialized(session1, buildAgent(config));
        AiSandboxRuntimeBO runtime2 = sandboxInstanceService.ensureSandboxInitialized(session2, buildAgent(config));
        // 断言：关闭复用时一会话一实例，容器、目录互不共享
        assertNotEquals(runtime1.getInstanceId(), runtime2.getInstanceId());
        assertNotEquals(runtime1.getContainerId(), runtime2.getContainerId());
        assertNotEquals(runtime1.getWorkspacePath(), runtime2.getWorkspacePath());
        assertEquals(runtime1.getWorkspacePath().getParent(), runtime2.getWorkspacePath().getParent());
    }

    @Test
    public void testEnsure_createFailed() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        // mock 方法：确认失败且无残留
        when(dockerClient.createContainer(any())).thenThrow(new AiSandboxDockerException("镜像不存在", true));

        // 调用
        assertSandboxUnavailable(
                () -> sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config)));
        // 断言：已回收，容器编号为空；实例与目录保留，下一次执行重建
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectList().get(0);
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), instance.getStatus());
        assertNull(instance.getContainerId());
        assertTrue(Files.isDirectory(Paths.get(instance.getWorkspacePath())));
    }

    @Test
    public void testEnsure_createUnknownThenTakeOver() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        // mock 方法：结果不明（例如超时）
        when(dockerClient.createContainer(any())).thenThrow(new AiSandboxDockerException("超时", false)).thenReturn("cid-9");

        // 调用：第一次失败，保留「初始化」
        assertSandboxUnavailable(
                () -> sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config)));
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectList().get(0);
        assertEquals(AiSandboxInstanceStatusEnum.INITIALIZING.getStatus(), instance.getStatus());
        // 调用：下一次执行按标签核对残留容器后接管
        when(dockerClient.listContainerIds(TENANT_ID, instance.getId(), Paths.get(instance.getWorkspacePath())))
                .thenReturn(Collections.singletonList("leftover"));
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), buildAgent(config));
        // 断言
        verify(dockerClient).removeContainer("leftover");
        assertEquals("cid-9", runtime.getContainerId());
        assertEquals(instance.getId(), runtime.getInstanceId());
    }

    @Test
    public void testEnsure_recycledPendingRemoval() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        AiSandboxRuntimeBO first = sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        // 已认领为「已回收」、容器尚未确认删除
        assertEquals(1, sandboxInstanceMapper.updateRecycledByIdAndStatusAndContainerIdAndLastActiveTime(first.getInstanceId(),
                AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), "cid-1", null));
        when(dockerClient.removeContainer("cid-1")).thenReturn(false);

        // 调用：旧容器删除失败时不重建，避免遗留
        assertSandboxUnavailable(
                () -> sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), buildAgent(config)));
        verify(dockerClient, times(1)).createContainer(any());
        assertEquals("cid-1", sandboxInstanceMapper.selectById(first.getInstanceId()).getContainerId());
        // 调用：删除成功后重建
        when(dockerClient.removeContainer("cid-1")).thenReturn(true);
        // 断言
        assertEquals("cid-2", sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), buildAgent(config)).getContainerId());
    }

    @Test
    public void testEnsure_stoppedContainerRemoveFailed() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        when(dockerClient.isContainerRunning("cid-1")).thenReturn(false);
        when(dockerClient.removeContainer("cid-1")).thenReturn(false);

        // 调用，并断言异常：已停止的容器删除失败时不创建新容器，实例保留「初始化」待下一次按标签核对
        assertSandboxUnavailable(
                () -> sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), buildAgent(config)));
        // 断言
        verify(dockerClient, times(1)).createContainer(any());
        assertEquals(AiSandboxInstanceStatusEnum.INITIALIZING.getStatus(), sandboxInstanceMapper.selectById(runtime.getInstanceId()).getStatus());
    }

    @Test
    public void testEnsure_workspaceRootOutOfBase() throws Exception {
        AiSessionDO session = insertSession(null);
        // 历史数据：工作目录根不是基准下直属的目录（嵌套）、或是符号链接
        AiSandboxConfigDO nested = insertConfig(Collections.singletonList(USER_ID));
        Files.createDirectories(root.resolve("nested"));
        sandboxConfigMapper.updateById(new AiSandboxConfigDO().setId(nested.getId()).setWorkspaceRoot(root.resolve("nested").toString()));
        ServiceException ex = assertSandboxUnavailable(
                () -> sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(nested)));
        assertTrue(ex.getMessage().contains("直属"), ex.getMessage());
        AiSandboxConfigDO linked = insertConfig(Collections.singletonList(USER_ID));
        Path link = Files.createSymbolicLink(tempDir.resolve("link"), root);
        sandboxConfigMapper.updateById(new AiSandboxConfigDO().setId(linked.getId()).setWorkspaceRoot(link.toString()));

        // 调用
        ex = assertSandboxUnavailable(() -> sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(linked)));
        // 断言
        assertTrue(ex.getMessage().contains("符号链接"), ex.getMessage());
        // 断言：不分配实例，不启动容器
        assertTrue(sandboxInstanceMapper.selectList().isEmpty());
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testEnsure_workspaceBaseMissing() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        // 部署未配置基准：沙箱 fail closed，已有实例也不再挂载
        ReflectionTestUtils.setField(sandboxConfigService, "workspaceBase", "");

        ServiceException ex = assertSandboxUnavailable(
                () -> sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), buildAgent(config)));
        assertEquals("沙箱不可用：服务未配置沙箱工作目录基准", ex.getMessage());
    }

    @Test
    public void testFinishSandboxExecution() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        LocalDateTime oldTime = LocalDateTime.now().minusHours(1).withNano(0);
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(runtime.getInstanceId()).setLastActiveTime(oldTime));

        // 调用
        sandboxInstanceService.finishSandboxExecution(runtime);
        // 断言：结束容器内进程，刷新活跃时间，状态与容器保留
        verify(dockerClient).killContainerProcesses("cid-1");
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(runtime.getInstanceId());
        assertTrue(instance.getLastActiveTime().isAfter(oldTime));
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), instance.getStatus());
        assertEquals("cid-1", instance.getContainerId());
    }

    @Test
    public void testEnsure_skillSnapshot() throws Exception {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        AiAgentDO agent = buildSkillAgent(config);
        mockSkill("echo v1");

        // 调用：首次执行，技能目录挂载到容器的 /skills，快照按会话、内容指纹存放，文件字节与相对路径保持原样
        AiSandboxRuntimeBO first = sandboxInstanceService.ensureSandboxInitialized(session, agent);
        Path skillsDirectory = AiSandboxWorkspaceUtils.getSkillsDirectory(first.getWorkspacePath(), false);
        verify(dockerClient).createContainer(argThat(spec -> skillsDirectory.equals(spec.getSkillsDirectory())));
        Path snapshot1 = first.getSkillSnapshot().getHostPath();
        assertEquals(skillsDirectory.resolve(String.valueOf(session.getId())), snapshot1.getParent());
        assertEquals("/skills/" + session.getId() + "/" + snapshot1.getFileName(), first.getSkillSnapshot().getPath());
        assertEquals("---\nname: demo\ndescription: 演示技能\n---\n说明", new String(Files.readAllBytes(snapshot1.resolve("demo/SKILL.md")), StandardCharsets.UTF_8));
        assertEquals("echo v1", new String(Files.readAllBytes(snapshot1.resolve("demo/scripts/run.sh")), StandardCharsets.UTF_8));
        assertEquals("演示技能", first.getSkillSnapshot().getDescriptions().get(1L));
        assertNull(first.getSkillError());
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            assertTrue(Files.isExecutable(snapshot1.resolve("demo/scripts/run.sh")));
            assertFalse(Files.isWritable(snapshot1.resolve("demo/SKILL.md")));
        }

        // 调用：内容不变，复用同一快照
        AiSandboxRuntimeBO second = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), agent);
        assertEquals(snapshot1, second.getSkillSnapshot().getHostPath());
        // 调用：内容变化，换新快照，旧版本移除
        mockSkill("echo v2");
        AiSandboxRuntimeBO third = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), agent);
        assertNotEquals(snapshot1, third.getSkillSnapshot().getHostPath());
        assertFalse(Files.exists(snapshot1));
        assertEquals("echo v2", new String(Files.readAllBytes(third.getSkillSnapshot().getHostPath().resolve("demo/scripts/run.sh")), StandardCharsets.UTF_8));
        // 调用：撤权后没有可用技能，本会话的快照全部移除
        when(skillService.getUsableSkillList(any(), eq(USER_ID))).thenReturn(Collections.emptyList());
        AiSandboxRuntimeBO fourth = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), agent);
        assertNull(fourth.getSkillSnapshot());
        assertFalse(Files.exists(skillsDirectory.resolve(String.valueOf(session.getId()))));
        // 断言：容器只创建一次，快照在稳定的挂载目录中原地切换
        verify(dockerClient, times(1)).createContainer(any());
    }

    @Test
    public void testEnsure_toolSwitch() throws Exception {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        AiAgentDO agent = buildSkillAgent(config);
        mockSkill("echo v1");

        // 调用：历史配置没有开关（按开启处理），同步技能快照
        AiSandboxRuntimeBO first = sandboxInstanceService.ensureSandboxInitialized(session, agent);
        assertTrue(first.isShellEnabled() && first.isReadEnabled() && first.isWriteEnabled());
        Path snapshot = first.getSkillSnapshot().getHostPath();
        assertTrue(Files.exists(snapshot));

        // 调用：关闭文件读取、文件写入；不再同步快照，已有的快照移除，技能改由 read_skill 提供
        sandboxConfigMapper.updateById(new AiSandboxConfigDO().setId(config.getId()).setReadEnabled(false).setWriteEnabled(false));
        AiSandboxRuntimeBO second = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), agent);
        assertTrue(second.isShellEnabled());
        assertFalse(second.isReadEnabled() || second.isWriteEnabled());
        assertNull(second.getSkillSnapshot());
        assertNull(second.getSkillError());
        assertFalse(Files.exists(snapshot));
        // 断言：容器只创建一次
        verify(dockerClient, times(1)).createContainer(any());
    }

    @Test
    public void testEnsure_skillSnapshotInvalidFileSkipped() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        when(skillService.getUsableSkillList(any(), eq(USER_ID))).thenReturn(ImmutableList.of(new AiSkillDO().setId(1L).setName("demo")));
        // mock 方法：文件名带路径分隔符（不信任数据库中的文件名）
        when(skillFileService.getSkillFileListBySkillId(1L)).thenReturn(ImmutableList.of(
                buildSkillFile(10L, 0L, "SKILL.md", AiSkillFileTypeEnum.FILE, "x"),
                buildSkillFile(11L, 0L, "../evil.sh", AiSkillFileTypeEnum.FILE, "rm -rf /")));

        // 调用：该技能整个跳过，不写出任何文件
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, buildSkillAgent(config));
        // 断言
        assertNull(runtime.getSkillSnapshot());
        assertFalse(Files.exists(runtime.getWorkspacePath().getParent().resolve("evil.sh")));
    }

    @Test
    public void testEnsure_skillSyncFailed() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        AiAgentDO agent = buildSkillAgent(config);
        mockSkill("echo v1");
        AiSandboxRuntimeBO first = sandboxInstanceService.ensureSandboxInitialized(session, agent);
        Path oldSnapshot = first.getSkillSnapshot().getHostPath();
        // mock 方法：读取技能失败
        when(skillFileService.getSkillFileListBySkillId(1L)).thenThrow(new IllegalStateException("db error"));

        // 调用：本轮不提供技能，旧快照移除，不继续执行旧技能
        AiSandboxRuntimeBO second = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), agent);
        // 断言
        assertNull(second.getSkillSnapshot());
        assertEquals("技能同步失败，本轮暂不提供技能", second.getSkillError());
        assertFalse(Files.exists(oldSnapshot));
    }

    @Test
    public void testEnsure_rebuildWhenSkillsNotMounted() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        // mock 方法：旧版本创建的容器没有挂载技能目录
        when(dockerClient.isSkillsMounted("cid-1")).thenReturn(false);

        // 调用：删除后在原实例上重建
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), buildAgent(config));
        // 断言
        verify(dockerClient).removeContainer("cid-1");
        assertEquals("cid-2", runtime.getContainerId());
    }

    @Test
    public void testEnsure_sharedNotMountedWhileOtherExecuting() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSessionDO session2 = insertSession(null);
        sandboxInstanceService.ensureSandboxInitialized(session1, buildAgent(config));
        sandboxInstanceService.ensureSandboxInitialized(session2, buildAgent(config));
        insertMessage(session1.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());
        when(dockerClient.isSkillsMounted("cid-1")).thenReturn(false);

        // 调用：共享容器需要重建，但其它会话正在使用：本轮不可用，不删除容器
        ServiceException ex = assertSandboxUnavailable(() -> sandboxInstanceService.ensureSandboxInitialized(
                sessionMapper.selectById(session2.getId()), buildAgent(config)));
        // 断言
        assertTrue(ex.getMessage().contains("其它会话正在使用"), ex.getMessage());
        verify(dockerClient, never()).removeContainer(anyString());
    }

    @Test
    public void testClean_sharedSkipWhenUnboundSessionExecuting() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session1, buildAgent(config));
        // mock 数据：同一用户、同一 Agent 的新会话正在执行，尚未关联实例（可能已查到本实例、即将复用）
        AiSessionDO session2 = insertSession(null);
        AiSessionMessageDO message = insertMessage(session2.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMapper.deleteById(session1.getId());
        clearInvocations(dockerClient);

        // 调用：跳过，容器与实例目录保留，下次重试
        assertEquals(0, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        verify(dockerClient, never()).removeContainer(anyString());
        assertTrue(Files.isDirectory(runtime.getWorkspacePath()));
        // 调用：新会话执行结束后，清理
        sessionMessageMapper.deleteById(message.getId());
        // 断言
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        verify(dockerClient).removeContainer("cid-1");
        assertFalse(Files.exists(runtime.getWorkspacePath()));
    }

    @Test
    public void testClean_sharedBindBetweenActivityChecks() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session1, buildAgent(config));
        // mock 数据：会话 2 在会话 1 删除前已开始执行、尚未关联实例（已查到本实例作候选）
        AiSessionDO session2 = insertSession(null);
        AiSessionMessageDO message = insertMessage(session2.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMapper.deleteById(session1.getId());
        clearInvocations(dockerClient);

        // 调用：清理的第一项活动查询返回后，会话 2 才完成复用关联：仍跳过，会话 1 的子目录、容器、实例目录保留
        //（先查已关联时，第一项看不到它，第二项查未关联时它已关联，也看不到，会删除会话 1 的子目录并返回清理完成）
        assertEquals(0, cleanWithBindingHook(1, () -> sessionMapper.updateSandboxByIdAndSandboxInstanceIdIsNull(
                session2.getId(), config.getId(), runtime.getInstanceId())));
        assertTrue(Files.isDirectory(runtime.getSessionWorkspacePath()));
        verify(dockerClient, never()).removeContainer(anyString());
        assertEquals(runtime.getInstanceId(), sessionMapper.selectById(session2.getId()).getSandboxInstanceId());
        // 调用：会话 2 执行结束后，只清会话 1 的子目录；实例仍被会话 2 引用，容器与实例目录保留
        sessionMessageMapper.deleteById(message.getId());
        // 断言
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        assertFalse(Files.exists(runtime.getSessionWorkspacePath()));
        assertTrue(Files.isDirectory(runtime.getWorkspacePath()));
        verify(dockerClient, never()).removeContainer(anyString());
    }

    @Test
    public void testClean_sharedBindAfterActivityChecks() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session1, buildAgent(config));
        AiSessionDO session2 = insertSession(null);
        sessionMapper.deleteById(session1.getId());
        clearInvocations(dockerClient);

        // 调用，并断言：两项活动查询都返回后，会话 2 才开始执行并完成复用关联：最后的引用回查看到它，容器与实例目录保留
        assertEquals(1, cleanWithBindingHook(2, () -> {
            insertMessage(session2.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());
            sessionMapper.updateSandboxByIdAndSandboxInstanceIdIsNull(session2.getId(), config.getId(), runtime.getInstanceId());
        }));
        verify(dockerClient, never()).removeContainer(anyString());
        assertTrue(Files.isDirectory(runtime.getWorkspacePath()));
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(runtime.getInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), instance.getStatus());
        assertEquals(runtime.getWorkspacePath().toString(), instance.getWorkspacePath());
    }

    @Test
    public void testEnsure_sharedActiveSiblingRevokedSnapshot() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSessionDO session2 = insertSession(null);
        AiAgentDO agent = buildSkillAgent(config);
        mockSkill("echo v1");
        AiSandboxRuntimeBO runtime1 = sandboxInstanceService.ensureSandboxInitialized(session1, agent);

        // 调用：会话 1 正在执行、快照与本轮相同：会话 2 正常使用，兄弟会话的快照保留
        AiSessionMessageDO message1 = insertMessage(session1.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());
        AiSandboxRuntimeBO runtime2 = sandboxInstanceService.ensureSandboxInitialized(session2, agent);
        Path snapshot1 = runtime1.getSkillSnapshot().getHostPath();
        Path snapshot2 = runtime2.getSkillSnapshot().getHostPath();
        assertEquals(runtime1.getInstanceId(), runtime2.getInstanceId());
        assertTrue(Files.exists(snapshot1));
        sessionMessageMapper.deleteById(message1.getId());

        // 调用：撤权后会话 1 执行；会话 2 正在执行、仍持有撤权前的快照：本轮不可用（不挂沙箱工具），不移除会话 2 的快照
        when(skillService.getUsableSkillList(any(), eq(USER_ID))).thenReturn(Collections.emptyList());
        AiSessionMessageDO message2 = insertMessage(session2.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());
        ServiceException ex = assertSandboxUnavailable(() -> sandboxInstanceService.ensureSandboxInitialized(
                sessionMapper.selectById(session1.getId()), agent));
        // 断言
        assertTrue(ex.getMessage().contains("仍在使用旧的技能快照"), ex.getMessage());
        assertTrue(Files.exists(snapshot2));
        assertFalse(Files.exists(snapshot1));

        // 调用：会话 2 执行结束后，会话 1 再次执行：会话 2 的旧快照移除，本轮可用
        sessionMessageMapper.deleteById(message2.getId());
        // 断言
        assertNull(sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session1.getId()), agent).getSkillSnapshot());
        assertFalse(Files.exists(snapshot2));
    }

    @Test
    public void testEnsure_sharedSiblingTempSnapshot() throws Exception {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSessionDO session2 = insertSession(null);
        AiAgentDO agent = buildSkillAgent(config);
        mockSkill("echo v1");
        sandboxInstanceService.ensureSandboxInitialized(session1, agent);
        AiSandboxRuntimeBO runtime2 = sandboxInstanceService.ensureSandboxInitialized(session2, agent);
        // mock 数据：会话 2 残留未完成的临时快照（同步中断），以及技能目录下的非目录项
        Path skillsDirectory = AiSandboxWorkspaceUtils.getSkillsDirectory(runtime2.getWorkspacePath(), true);
        Path temp = Files.createDirectories(skillsDirectory.resolve(session2.getId() + "/.tmp-1/demo")).getParent();
        Files.write(temp.resolve("demo/SKILL.md"), "旧内容".getBytes(StandardCharsets.UTF_8));
        Path strayFile = Files.write(skillsDirectory.resolve("stray.txt"), "旧内容".getBytes(StandardCharsets.UTF_8));

        // 调用：会话 2 正在执行：本轮不可用，临时快照保留
        AiSessionMessageDO message = insertMessage(session2.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());
        ServiceException ex = assertSandboxUnavailable(() -> sandboxInstanceService.ensureSandboxInitialized(
                sessionMapper.selectById(session1.getId()), agent));
        // 断言
        assertTrue(ex.getMessage().contains("仍在使用旧的技能快照"), ex.getMessage());
        assertTrue(Files.exists(temp));

        // 调用：会话 2 执行结束后：残留移除，本轮可用；会话 2 与本轮指纹相同的快照保留
        sessionMessageMapper.deleteById(message.getId());
        // 断言
        assertNotNull(sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session1.getId()), agent).getSkillSnapshot());
        assertFalse(Files.exists(temp));
        assertFalse(Files.exists(strayFile));
        assertTrue(Files.exists(runtime2.getSkillSnapshot().getHostPath()));
    }

    @Test
    public void testEnsure_sharedSiblingSnapshotNotRemovable() throws Exception {
        assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSessionDO session2 = insertSession(null);
        AiAgentDO agent = buildSkillAgent(config);
        mockSkill("echo v1");
        sandboxInstanceService.ensureSandboxInitialized(session1, agent);
        Path snapshot2 = sandboxInstanceService.ensureSandboxInitialized(session2, agent).getSkillSnapshot().getHostPath();
        // mock 方法：技能修改，会话 2 的快照过期；会话 2 的目录不可写，旧快照无法移除
        mockSkill("echo v2");
        Path sessionDirectory2 = snapshot2.getParent();
        Files.setPosixFilePermissions(sessionDirectory2, PosixFilePermissions.fromString("r-xr-xr-x"));
        try {
            // 调用：本轮不可用，不以日志代替
            ServiceException ex = assertSandboxUnavailable(() -> sandboxInstanceService.ensureSandboxInitialized(
                    sessionMapper.selectById(session1.getId()), agent));
            assertTrue(ex.getMessage().contains("无法移除"), ex.getMessage());
            assertTrue(Files.exists(snapshot2));
            // 断言：本会话本轮刚写入的新快照不保留
            assertFalse(Files.exists(sessionDirectory2.resolveSibling(String.valueOf(session1.getId()))));
        } finally {
            Files.setPosixFilePermissions(sessionDirectory2, PosixFilePermissions.fromString("rwx------"));
        }

        // 调用：恢复后再次执行，旧快照移除，本轮可用
        assertNotNull(sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session1.getId()), agent).getSkillSnapshot());
        assertFalse(Files.exists(snapshot2));
    }

    @Test
    public void testEnsure_sharedSkillSyncFailed() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session = insertSession(null);
        AiAgentDO agent = buildSkillAgent(config);
        mockSkill("echo v1");
        Path oldSnapshot = sandboxInstanceService.ensureSandboxInitialized(session, agent).getSkillSnapshot().getHostPath();
        // mock 方法：读取技能失败
        when(skillFileService.getSkillFileListBySkillId(1L)).thenThrow(new IllegalStateException("db error"));

        // 调用：共享实例不降级为「本轮不提供技能」，本轮整体不可用；旧快照移除
        ServiceException ex = assertSandboxUnavailable(() -> sandboxInstanceService.ensureSandboxInitialized(
                sessionMapper.selectById(session.getId()), agent));
        // 断言
        assertTrue(ex.getMessage().contains("技能同步失败"), ex.getMessage());
        assertFalse(Files.exists(oldSnapshot));
    }

    @Test
    public void testEnsure_sharedSkillSyncWithoutLock() throws Exception {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session = insertSession(null);
        mockSkill("echo v1");

        // 调用：共享实例直接同步技能，不加同步锁；快照写入成功
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, buildSkillAgent(config));
        // 断言
        verify(redissonClient, never()).getLock(startsWith("ai:sandbox:skill-sync-lock:"));
        Path snapshot = runtime.getSkillSnapshot().getHostPath();
        assertEquals("/skills/" + session.getId() + "/" + snapshot.getFileName(), runtime.getSkillSnapshot().getPath());
        assertEquals("echo v1", new String(Files.readAllBytes(snapshot.resolve("demo/scripts/run.sh")), StandardCharsets.UTF_8));
    }

    @Test
    public void testEnsure_independentSkillSyncWithoutLock() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        mockSkill("echo v1");

        // 调用：非共享实例不加同步锁
        sandboxInstanceService.ensureSandboxInitialized(session, buildSkillAgent(config));
        // 断言
        verify(redissonClient, never()).getLock(startsWith("ai:sandbox:skill-sync-lock:"));
    }

    @Test
    public void testEnsure_sharedSkillSyncRereadsAgent() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session = insertSession(null);
        AiAgentDO staleAgent = buildSkillAgent(config);
        mockSkill("echo v1");
        Path oldSnapshot = sandboxInstanceService.ensureSandboxInitialized(session, staleAgent).getSkillSnapshot().getHostPath();

        // 调用：调用方仍持有解绑前的 Agent，库中已解绑技能：锁内按最新绑定同步，不重新发布，旧快照移除
        when(agentService.getAgent(1L)).thenReturn(new AiAgentDO().setId(1L).setSkillEnabled(false).setSandboxConfigId(config.getId()));
        // 断言
        assertNull(sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), staleAgent).getSkillSnapshot());
        assertFalse(Files.exists(oldSnapshot));

        // 调用：Agent 已删除：本轮不可用
        when(agentService.getAgent(1L)).thenReturn(null);
        ServiceException ex = assertSandboxUnavailable(() -> sandboxInstanceService.ensureSandboxInitialized(
                sessionMapper.selectById(session.getId()), staleAgent));
        // 断言
        assertTrue(ex.getMessage().contains("Agent 不存在"), ex.getMessage());
    }

    @Test
    public void testUpdateSandboxActiveTime() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(insertSession(null), buildAgent(config));
        LocalDateTime old = LocalDateTime.now().minusHours(1).withNano(0);
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(runtime.getInstanceId()).setLastActiveTime(old));

        // 调用：按实例与容器编号刷新
        sandboxInstanceService.updateSandboxActiveTime(runtime);
        // 断言
        assertTrue(sandboxInstanceMapper.selectById(runtime.getInstanceId()).getLastActiveTime().isAfter(old));

        // 调用：容器已更换时不刷新
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(runtime.getInstanceId()).setContainerId("cid-x").setLastActiveTime(old));
        sandboxInstanceService.updateSandboxActiveTime(runtime);
        // 断言
        assertEquals(old, sandboxInstanceMapper.selectById(runtime.getInstanceId()).getLastActiveTime());
    }

    @Test
    public void testClean_deletedSessionSkills() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        mockSkill("echo v1");
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, buildSkillAgent(config));
        Path skillsDirectory = AiSandboxWorkspaceUtils.getSkillsDirectory(runtime.getWorkspacePath(), false);
        assertTrue(Files.exists(runtime.getSkillSnapshot().getHostPath()));
        sessionMapper.deleteById(session.getId());

        // 调用，并断言：实例不再被引用，技能目录随实例目录删除
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        assertFalse(Files.exists(skillsDirectory));
        assertFalse(Files.exists(runtime.getWorkspacePath()));
    }

    @Test
    public void testEnsure_runner() throws Exception {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);
        AiSandboxConfigDO config = insertRunnerConfig();
        AiSessionDO session = insertSession(null);
        mockSkill("echo v1");

        // 调用：没有容器，实例直接「使用中」；工作目录与技能快照都是宿主路径；配置的复用开关不生效
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, buildSkillAgent(config));
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(runtime.getInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), instance.getStatus());
        assertNull(instance.getContainerId());
        assertNull(runtime.getContainerId());
        assertFalse(runtime.isShared());
        assertEquals(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType(), runtime.getBackendType());
        assertEquals(runtime.getSessionWorkspacePath().toString(), runtime.getContainerWorkingDirectory());
        assertEquals(runtime.getSkillSnapshot().getHostPath().toString(), runtime.getSkillSnapshot().getPath());
        assertTrue(Files.exists(runtime.getSkillSnapshot().getHostPath().resolve("demo/scripts/run.sh")));
        // 调用：再次执行，沿用实例，只刷新活跃时间
        AiSandboxRuntimeBO second = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), buildSkillAgent(config));
        assertEquals(runtime.getInstanceId(), second.getInstanceId());
        // 调用：收尾只结束本次登记的后台命令，不做宿主机上的全局清理
        ExecHandle handle = mock(ExecHandle.class);
        when(handle.isAlive()).thenReturn(true);
        second.getBackgroundHandles().add(handle);
        sandboxInstanceService.finishSandboxExecution(second);
        verify(handle).kill();
        // 调用：闲置很久也不参与容器回收
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(runtime.getInstanceId())
                .setLastActiveTime(LocalDateTime.now().minusDays(1)));
        assertEquals(0, sandboxInstanceService.recycleIdleSandboxInstanceList());
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), sandboxInstanceMapper.selectById(runtime.getInstanceId()).getStatus());
        // 断言：全程不访问 Docker
        verifyNoInteractions(dockerClient);

        // 调用：会话删除后清理目录，实例置为已回收
        sessionMapper.deleteById(session.getId());
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        assertFalse(Files.exists(runtime.getWorkspacePath()));
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), sandboxInstanceMapper.selectById(runtime.getInstanceId()).getStatus());
    }

    @Test
    public void testEnsure_runnerDirectoryRetry() throws Exception {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);
        AiSandboxConfigDO config = insertRunnerConfig();
        AiSessionDO session = insertSession(null);
        // mock 数据：租户目录位置被普通文件占用，实例目录创建失败
        Path tenantDirectory = root.resolve(String.valueOf(TENANT_ID));
        Files.write(tenantDirectory, "blocked".getBytes(StandardCharsets.UTF_8));

        // 调用：首次执行时会话已关联实例，但目录创建失败；实例保持「初始化」
        assertSandboxUnavailable(() -> sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config)));
        AiSessionDO bound = sessionMapper.selectById(session.getId());
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(bound.getSandboxInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.INITIALIZING.getStatus(), instance.getStatus());
        assertFalse(Files.isDirectory(Paths.get(instance.getWorkspacePath())));
        // 调用：长时间停留在「初始化」也不被回收 Job 置为已回收，保留给下一次执行补建
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(instance.getId())
                .setLastActiveTime(LocalDateTime.now().minusDays(1)));
        // 断言
        assertEquals(0, sandboxInstanceService.recycleIdleSandboxInstanceList());
        assertEquals(AiSandboxInstanceStatusEnum.INITIALIZING.getStatus(), sandboxInstanceMapper.selectById(instance.getId()).getStatus());

        // 调用：恢复后再次执行，已关联的实例补建目录，转为「使用中」
        Files.delete(tenantDirectory);
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(bound, buildAgent(config));
        // 断言
        assertEquals(instance.getId(), runtime.getInstanceId());
        assertTrue(Files.isDirectory(runtime.getWorkspacePath()));
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), sandboxInstanceMapper.selectById(instance.getId()).getStatus());
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testEnsure_runnerDisabled() {
        AiSandboxConfigDO config = insertRunnerConfig();
        AiSessionDO session = insertSession(null);

        // 调用：服务未开启 Runner，不可用，也不改走 Docker
        ServiceException ex = assertSandboxUnavailable(() -> sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config)));
        // 断言
        assertEquals("沙箱不可用：服务未开启 Runner（宿主机执行）", ex.getMessage());
        assertTrue(sandboxInstanceMapper.selectList().isEmpty());
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testEnsure_runnerRemote() throws Exception {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);
        AiSandboxConfigDO config = insertRunnerConfig(AiSandboxBackendTypeEnum.RUNNER_REMOTE.getType(), buildRemoteConfig());
        AiSessionDO session = insertSession(null);
        mockSkill("echo v1");

        // 调用：与本机 Runner 相同，没有容器，实例直接「使用中」；工作目录与技能快照都在本机的持久目录；配置的复用开关不生效
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, buildSkillAgent(config));
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(runtime.getInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), instance.getStatus());
        assertNull(runtime.getContainerId());
        assertFalse(runtime.isShared());
        assertEquals(AiSandboxBackendTypeEnum.RUNNER_REMOTE.getType(), runtime.getBackendType());
        assertEquals(runtime.getSessionWorkspacePath().toString(), runtime.getContainerWorkingDirectory());
        assertEquals(runtime.getSkillSnapshot().getHostPath().toString(), runtime.getSkillSnapshot().getPath());
        assertTrue(Files.exists(runtime.getSkillSnapshot().getHostPath().resolve("demo/scripts/run.sh")));
        // 断言：连接配置只放在运行信息中供装配执行器，不进入 toString
        assertEquals("10.0.0.2", runtime.getRemoteConfig().getHost());
        assertFalse(runtime.toString().contains("secret-pwd"), runtime.toString());
        // 断言：文件面板与上传使用同一个本机会话目录
        AiSandboxWorkspaceRespBO workspaceBO = sandboxInstanceService.getSessionWorkspace(sessionMapper.selectById(session.getId()),
                buildSkillAgent(config), false);
        assertEquals(runtime.getSessionWorkspacePath(), workspaceBO.getSessionWorkspacePath());
        assertEquals(runtime.getSessionWorkspacePath().toString(), workspaceBO.getWorkingDirectory());

        // 调用：收尾只结束本次登记的后台命令
        ExecHandle handle = mock(ExecHandle.class);
        when(handle.isAlive()).thenReturn(true);
        runtime.getBackgroundHandles().add(handle);
        sandboxInstanceService.finishSandboxExecution(runtime);
        verify(handle).kill();
        // 调用：闲置很久也不参与容器回收
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(runtime.getInstanceId())
                .setLastActiveTime(LocalDateTime.now().minusDays(1)));
        assertEquals(0, sandboxInstanceService.recycleIdleSandboxInstanceList());
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), sandboxInstanceMapper.selectById(runtime.getInstanceId()).getStatus());
        // 断言：全程不访问 Docker
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testEnsure_runnerRemoteWithoutBackendConfig() {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);
        AiSandboxConfigDO config = insertRunnerConfig(AiSandboxBackendTypeEnum.RUNNER_REMOTE.getType(), null);
        AiSessionDO session = insertSession(null);

        // 调用，并断言异常：缺少连接配置时不可用，不分配实例，也不改走本机或 Docker
        assertSandboxUnavailable(() -> sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config)));
        // 断言
        assertTrue(sandboxInstanceMapper.selectList().isEmpty());
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testClean_runnerInitializing() {
        AiSandboxInstanceDO local = insertInitializingInstance(insertRunnerConfig());
        AiSandboxInstanceDO remote = insertInitializingInstance(
                insertRunnerConfig(AiSandboxBackendTypeEnum.RUNNER_REMOTE.getType(), buildRemoteConfig()));
        sessionMapper.deleteById(insertSession(local.getId()).getId());
        sessionMapper.deleteById(insertSession(remote.getId()).getId());

        // 调用：本机、远程 Runner 初始化未完成的实例不再被引用，直接置为「已回收」并删除目录
        assertEquals(2, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        for (AiSandboxInstanceDO instance : ImmutableList.of(local, remote)) {
            AiSandboxInstanceDO dbInstance = sandboxInstanceMapper.selectById(instance.getId());
            assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), dbInstance.getStatus());
            assertNull(dbInstance.getWorkspacePath());
            assertFalse(Files.exists(Paths.get(instance.getWorkspacePath())));
        }
        // 断言：Runner 没有容器，不访问 Docker
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testClean_initializingConfigMissing() {
        AiSandboxConfigDO config = insertRunnerConfig();
        AiSandboxInstanceDO instance = insertInitializingInstance(config);
        sandboxConfigMapper.deleteById(config.getId());
        sessionMapper.deleteById(insertSession(instance.getId()).getId());

        // 调用，并断言：配置已删除，无法确认是 Runner，仍按标签核对残留容器后置为「已回收」
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        verify(dockerClient).listContainerIds(TENANT_ID, instance.getId(), Paths.get(instance.getWorkspacePath()));
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), sandboxInstanceMapper.selectById(instance.getId()).getStatus());
    }

    @Test
    public void testEnsure_reuseEnabledShared() throws Exception {
        AiSandboxConfigDO config = insertConfig(ImmutableList.of(USER_ID, OTHER_USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSessionDO session2 = insertSession(null);

        // 调用：同一用户、同一 Agent 的两个会话
        AiSandboxRuntimeBO runtime1 = sandboxInstanceService.ensureSandboxInitialized(session1, buildAgent(config));
        AiSandboxRuntimeBO runtime2 = sandboxInstanceService.ensureSandboxInitialized(session2, buildAgent(config));
        // 断言：共用一个实例与容器，实例目录为「根/租户/shared/实例」
        assertEquals(runtime1.getInstanceId(), runtime2.getInstanceId());
        assertEquals("cid-1", runtime2.getContainerId());
        verify(dockerClient, times(1)).createContainer(any());
        assertEquals(1, sandboxInstanceMapper.selectList().size());
        Path workspace = root.resolve(String.valueOf(TENANT_ID)).resolve("shared").resolve(String.valueOf(runtime1.getInstanceId()));
        assertEquals(workspace.toString(), sandboxInstanceMapper.selectById(runtime1.getInstanceId()).getWorkspacePath());
        assertTrue(runtime1.isShared() && runtime2.isShared());
        assertEquals(workspace, runtime2.getWorkspacePath());
        // 断言：各用自己的会话子目录
        assertEquals(workspace.resolve(String.valueOf(session1.getId())), runtime1.getSessionWorkspacePath());
        assertEquals(workspace.resolve(String.valueOf(session2.getId())), runtime2.getSessionWorkspacePath());
        assertTrue(Files.isDirectory(runtime1.getSessionWorkspacePath()));
        assertTrue(Files.isDirectory(runtime2.getSessionWorkspacePath()));
        assertEquals("/workspace/" + session1.getId(), runtime1.getContainerWorkingDirectory());
        // 断言：会话子目录按容器用户授权（JVM 以 root 运行时改为 nobody）
        verify(dockerClient).prepareContainerUser(runtime1.getSessionWorkspacePath());
        verify(dockerClient).prepareContainerUser(runtime2.getSessionWorkspacePath());
        assertEquals("/workspace/" + session2.getId(), runtime2.getContainerWorkingDirectory());
        assertEquals(runtime1.getInstanceId(), sessionMapper.selectById(session2.getId()).getSandboxInstanceId());

        // 调用：其它用户、其它 Agent 的会话不复用
        AiSandboxRuntimeBO otherUser = sandboxInstanceService.ensureSandboxInitialized(
                insertSession(null).setUserId(OTHER_USER_ID), buildAgent(config));
        AiAgentDO otherAgentDO = new AiAgentDO().setId(2L).setSkillEnabled(false).setSandboxConfigId(config.getId());
        when(agentService.getAgent(otherAgentDO.getId())).thenReturn(otherAgentDO);
        AiSessionDO otherAgentSession = insertSession(null, 2L);
        AiSandboxRuntimeBO otherAgent = sandboxInstanceService.ensureSandboxInitialized(
                otherAgentSession, otherAgentDO);
        assertNotEquals(runtime1.getInstanceId(), otherUser.getInstanceId());
        assertNotEquals(runtime1.getInstanceId(), otherAgent.getInstanceId());
        assertNotEquals(otherUser.getInstanceId(), otherAgent.getInstanceId());
    }

    @Test
    public void testEnsure_reuseEnabledLaterKeepsIndependent() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), false);
        AiSessionDO session1 = insertSession(null);
        AiSandboxRuntimeBO independent = sandboxInstanceService.ensureSandboxInitialized(session1, buildAgent(config));
        // 开启复用
        sandboxConfigMapper.updateById(new AiSandboxConfigDO().setId(config.getId()).setReuseEnabled(true));

        // 调用：已绑定的会话继续使用原独立实例
        AiSandboxRuntimeBO again = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session1.getId()), buildAgent(config));
        assertEquals(independent.getInstanceId(), again.getInstanceId());
        assertFalse(again.isShared());
        assertEquals("/workspace", again.getContainerWorkingDirectory());
        // 调用：新会话不复用独立实例，新建共享实例；再之后的新会话复用该共享实例
        AiSandboxRuntimeBO shared2 = sandboxInstanceService.ensureSandboxInitialized(insertSession(null), buildAgent(config));
        AiSandboxRuntimeBO shared3 = sandboxInstanceService.ensureSandboxInitialized(insertSession(null), buildAgent(config));
        assertNotEquals(independent.getInstanceId(), shared2.getInstanceId());
        assertTrue(shared2.isShared());
        assertEquals(shared2.getInstanceId(), shared3.getInstanceId());
        assertNotEquals(independent.getContainerId(), shared2.getContainerId());
        // 断言：独立实例目录下没有出现其它会话的子目录
        assertFalse(Files.exists(independent.getWorkspacePath().resolve(String.valueOf(shared2.getSessionId()))));
    }

    @Test
    public void testEnsure_reuseDisabledLaterNewSessionIndependent() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSandboxRuntimeBO shared = sandboxInstanceService.ensureSandboxInitialized(session1, buildAgent(config));
        // 关闭复用
        sandboxConfigMapper.updateById(new AiSandboxConfigDO().setId(config.getId()).setReuseEnabled(false));

        // 调用：已绑定的会话继续使用原共享实例与自己的子目录；新会话使用独立实例
        AiSandboxRuntimeBO again = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session1.getId()), buildAgent(config));
        AiSandboxRuntimeBO independent = sandboxInstanceService.ensureSandboxInitialized(insertSession(null), buildAgent(config));
        // 断言
        assertEquals(shared.getInstanceId(), again.getInstanceId());
        assertEquals(shared.getSessionWorkspacePath(), again.getSessionWorkspacePath());
        assertNotEquals(shared.getInstanceId(), independent.getInstanceId());
        assertFalse(independent.isShared());
    }

    @Test
    public void testEnsure_reuseRecycledShared() throws Exception {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSandboxRuntimeBO first = sandboxInstanceService.ensureSandboxInitialized(session1, buildAgent(config));
        Files.write(first.getSessionWorkspacePath().resolve("a.txt"), "hello".getBytes(StandardCharsets.UTF_8));
        assertEquals(1, sandboxInstanceMapper.updateRecycledByIdAndStatusAndContainerIdAndLastActiveTime(first.getInstanceId(),
                AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), "cid-1", null));

        // 调用：新会话复用已回收的共享实例，在原实例上重建容器
        AiSandboxRuntimeBO second = sandboxInstanceService.ensureSandboxInitialized(insertSession(null), buildAgent(config));
        // 断言
        assertEquals(first.getInstanceId(), second.getInstanceId());
        assertEquals("cid-2", second.getContainerId());
        assertEquals("hello", new String(Files.readAllBytes(first.getSessionWorkspacePath().resolve("a.txt")), StandardCharsets.UTF_8));
        assertEquals(1, sandboxInstanceMapper.selectList().size());
    }

    @Test
    public void testEnsure_reusePrefersActive() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        // 实例 A：已回收，但最近活跃
        AiSandboxRuntimeBO recycled = sandboxInstanceService.ensureSandboxInitialized(insertSession(null), buildAgent(config));
        assertEquals(1, sandboxInstanceMapper.updateRecycledByIdAndStatusAndContainerIdAndLastActiveTime(recycled.getInstanceId(),
                AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), "cid-1", null));
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(recycled.getInstanceId())
                .setLastActiveTime(LocalDateTime.now().plusHours(1).withNano(0)));
        // 实例 B：使用中（例如并发首次使用时另一个会话创建的，不做去重）
        AiSandboxInstanceDO active = insertSharedInstance(config, "cid-x");
        sessionMapper.insert(new AiSessionDO().setAgentId(1L).setUserId(USER_ID).setTitle("会话")
                .setSandboxConfigId(config.getId()).setSandboxInstanceId(active.getId()));

        // 调用：已回收与使用中的共享实例都可复用时，使用中优先
        AiSandboxRuntimeBO reused = sandboxInstanceService.ensureSandboxInitialized(insertSession(null), buildAgent(config));
        // 断言
        assertEquals(active.getId(), reused.getInstanceId());
        assertEquals("cid-x", reused.getContainerId());
    }

    @Test
    public void testEnsure_reuseIgnoresDeletedSession() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSandboxRuntimeBO first = sandboxInstanceService.ensureSandboxInitialized(session1, buildAgent(config));
        sessionMapper.deleteById(session1.getId());

        // 调用：只从未删除的会话查找可复用实例
        AiSandboxRuntimeBO second = sandboxInstanceService.ensureSandboxInitialized(insertSession(null), buildAgent(config));
        // 断言
        assertNotEquals(first.getInstanceId(), second.getInstanceId());
    }

    @Test
    public void testEnsure_sharedInitializingWaitsForOtherSession() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        // mock 方法：会话 1 初始化结果不明，实例保留「初始化」，且会话 1 仍在执行
        when(dockerClient.createContainer(any())).thenThrow(new AiSandboxDockerException("超时", false)).thenReturn("cid-9");
        assertSandboxUnavailable(() -> sandboxInstanceService.ensureSandboxInitialized(session1, buildAgent(config)));
        AiSessionMessageDO message = insertMessage(session1.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());
        clearInvocations(dockerClient);

        // 调用：会话 2 复用该实例，不接管其它会话可能正在进行的初始化；等待时间设在代理背后的目标上，用后恢复
        AiSessionDO session2 = insertSession(null);
        ReflectionTestUtils.setField(sandboxInstanceService, "initializingWaitMillis", 0L);
        ServiceException ex;
        try {
            ex = assertSandboxUnavailable(
                    () -> sandboxInstanceService.ensureSandboxInitialized(session2, buildAgent(config)));
        } finally {
            ReflectionTestUtils.setField(sandboxInstanceService, "initializingWaitMillis", 60_000L);
        }
        assertTrue(ex.getMessage().contains("其它会话启动"));
        verify(dockerClient, never()).listContainerIds(anyLong(), anyLong(), any());
        verify(dockerClient, never()).createContainer(any());

        // 调用：会话 1 执行结束后，会话 2 核对残留后接管
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(message.getId()).setStatus(AiSessionMessageStatusEnum.FAILED.getStatus()));
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session2.getId()), buildAgent(config));
        // 断言
        assertEquals("cid-9", runtime.getContainerId());
        verify(dockerClient).listContainerIds(TENANT_ID, runtime.getInstanceId(), runtime.getWorkspacePath());
    }

    @Test
    public void testFinishSandboxExecution_sharedKillsOnlyOwnCommands() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(insertSession(null), buildAgent(config));
        ExecHandle alive = mock(ExecHandle.class);
        when(alive.isAlive()).thenReturn(true);
        ExecHandle finished = mock(ExecHandle.class);
        runtime.getBackgroundHandles().add(alive);
        runtime.getBackgroundHandles().add(finished);

        // 调用
        sandboxInstanceService.finishSandboxExecution(runtime);
        // 断言：只结束本次执行登记的后台命令，不结束容器内全部进程
        verify(alive).kill();
        verify(finished, never()).kill();
        verify(dockerClient, never()).killContainerProcesses(anyString());
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), sandboxInstanceMapper.selectById(runtime.getInstanceId()).getStatus());
    }

    @Test
    public void testRecycle_idle() {
        AiSandboxInstanceDO instance = prepareActiveInstance(LocalDateTime.now().minusSeconds(1300).withNano(0), false);

        // 调用
        assertEquals(1, sandboxInstanceService.recycleIdleSandboxInstanceList());
        // 断言：删除容器；行保留，转为已回收、清空容器编号，目录保留
        verify(dockerClient).removeContainer("cid-1");
        AiSandboxInstanceDO dbInstance = sandboxInstanceMapper.selectById(instance.getId());
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), dbInstance.getStatus());
        assertNull(dbInstance.getContainerId());
        assertTrue(Files.isDirectory(Paths.get(dbInstance.getWorkspacePath())));
    }

    @Test
    public void testRecycle_notIdle() {
        prepareActiveInstance(LocalDateTime.now().minusSeconds(600).withNano(0), false);

        // 调用，并断言：未超过闲置回收时间（默认 1200 秒）
        assertEquals(0, sandboxInstanceService.recycleIdleSandboxInstanceList());
        verify(dockerClient, never()).removeContainer(anyString());
    }

    @Test
    public void testRecycle_skipWhenExecuting() {
        AiSandboxInstanceDO instance = prepareActiveInstance(LocalDateTime.now().minusSeconds(1300).withNano(0), false);
        // mock 数据：会话有生成中的回复（长任务期间活跃时间未刷新）
        AiSessionDO session = sessionMapper.selectList().get(0);
        insertMessage(session.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());

        // 调用
        assertEquals(0, sandboxInstanceService.recycleIdleSandboxInstanceList());
        // 断言：不凭活跃时间推断执行已结束
        verify(dockerClient, never()).removeContainer(anyString());
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), sandboxInstanceMapper.selectById(instance.getId()).getStatus());
    }

    @Test
    public void testRecycle_removeFailedRetry() {
        AiSandboxInstanceDO instance = prepareActiveInstance(LocalDateTime.now().minusSeconds(1300).withNano(0), false);
        when(dockerClient.removeContainer("cid-1")).thenReturn(false);

        // 调用：删除失败
        assertEquals(0, sandboxInstanceService.recycleIdleSandboxInstanceList());
        // 断言：保持「已回收」并保留容器编号，不丢失容器标识
        AiSandboxInstanceDO dbInstance = sandboxInstanceMapper.selectById(instance.getId());
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), dbInstance.getStatus());
        assertEquals("cid-1", dbInstance.getContainerId());

        // 调用：下次 Job 按保留的容器编号重试，删除成功后清空
        when(dockerClient.removeContainer("cid-1")).thenReturn(true);
        assertEquals(1, sandboxInstanceService.recycleIdleSandboxInstanceList());
        assertNull(sandboxInstanceMapper.selectById(instance.getId()).getContainerId());
        verify(dockerClient, times(2)).removeContainer("cid-1");
    }

    @Test
    public void testRecycle_staleInitializing() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        // mock 方法：启动结果不明，实例停留在「初始化」，之后没有再执行
        when(dockerClient.createContainer(any())).thenThrow(new AiSandboxDockerException("超时", false));
        assertSandboxUnavailable(() -> sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config)));
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectList().get(0);
        Path workspace = Paths.get(instance.getWorkspacePath());
        when(dockerClient.listContainerIds(TENANT_ID, instance.getId(), workspace)).thenReturn(Collections.singletonList("leftover"));

        // 调用：停留时间未超过阈值时不处理
        assertEquals(0, sandboxInstanceService.recycleIdleSandboxInstanceList());
        // 调用：会话仍在执行时跳过
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(instance.getId())
                .setLastActiveTime(LocalDateTime.now().minusSeconds(1000).withNano(0)));
        // 断言
        AiSessionMessageDO message = insertMessage(session.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());
        assertEquals(0, sandboxInstanceService.recycleIdleSandboxInstanceList());
        verify(dockerClient, never()).removeContainer("leftover");

        // 调用：执行结束后，按标签（租户、实例、目录）删除残留容器，置为「已回收」
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(message.getId()).setStatus(AiSessionMessageStatusEnum.FAILED.getStatus()));
        // 断言
        assertEquals(1, sandboxInstanceService.recycleIdleSandboxInstanceList());
        verify(dockerClient).removeContainer("leftover");
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), sandboxInstanceMapper.selectById(instance.getId()).getStatus());
        assertTrue(Files.isDirectory(workspace));
    }

    @Test
    public void testRecycle_claimFailsAfterNewUse() {
        AiSandboxInstanceDO instance = prepareActiveInstance(LocalDateTime.now().minusSeconds(1300).withNano(0), false);
        AiSandboxInstanceDO candidate = sandboxInstanceMapper.selectById(instance.getId());
        // 候选读出之后，新的执行开始使用：刷新活跃时间
        assertEquals(1, sandboxInstanceMapper.updateLastActiveTimeByIdAndActiveAndContainerId(instance.getId(), "cid-1"));

        // 调用：按候选读出时的活跃时间认领
        assertEquals(0, sandboxInstanceMapper.updateRecycledByIdAndStatusAndContainerIdAndLastActiveTime(candidate.getId(), AiSandboxInstanceStatusEnum.ACTIVE.getStatus(),
                candidate.getContainerId(), candidate.getLastActiveTime()));
        // 断言：认领失败，保持使用中
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), sandboxInstanceMapper.selectById(instance.getId()).getStatus());
    }

    @Test
    public void testRecycle_disabledConfigGrace() {
        AiSandboxInstanceDO instance = prepareActiveInstance(LocalDateTime.now().minusSeconds(120).withNano(0), false);
        sandboxConfigMapper.updateById(new AiSandboxConfigDO().setId(instance.getSandboxConfigId())
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言：已停用的配置，执行结束超过宽限即回收
        assertEquals(1, sandboxInstanceService.recycleIdleSandboxInstanceList());
        verify(dockerClient).removeContainer("cid-1");
    }

    @Test
    public void testRecycle_deletedConfigGrace() {
        AiSandboxInstanceDO instance = prepareActiveInstance(LocalDateTime.now().minusSeconds(120).withNano(0), false);
        sandboxConfigMapper.deleteById(instance.getSandboxConfigId());
        assertNull(sandboxConfigMapper.selectById(instance.getSandboxConfigId()));

        // 调用，并断言：配置已逻辑删除、按正常过滤查不到时，执行结束超过宽限即回收，不跳过容器
        assertEquals(1, sandboxInstanceService.recycleIdleSandboxInstanceList());
        verify(dockerClient).removeContainer("cid-1");
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), sandboxInstanceMapper.selectById(instance.getId()).getStatus());
    }

    @Test
    public void testRecycle_deletedConfigNotIdle() {
        AiSandboxInstanceDO instance = prepareActiveInstance(LocalDateTime.now().minusSeconds(30).withNano(0), false);
        sandboxConfigMapper.deleteById(instance.getSandboxConfigId());

        // 调用，并断言：配置已逻辑删除，但执行结束还没超过宽限
        assertEquals(0, sandboxInstanceService.recycleIdleSandboxInstanceList());
        verify(dockerClient, never()).removeContainer(anyString());
    }

    @Test
    public void testRecycle_sharedSkipWhenAnySessionExecuting() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSandboxRuntimeBO runtime1 = sandboxInstanceService.ensureSandboxInitialized(insertSession(null), buildAgent(config));
        AiSessionDO session2 = insertSession(null);
        sandboxInstanceService.ensureSandboxInitialized(session2, buildAgent(config));
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(runtime1.getInstanceId())
                .setLastActiveTime(LocalDateTime.now().minusSeconds(1300).withNano(0)));
        // mock 数据：会话 2 仍在执行
        insertMessage(session2.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());

        // 调用，并断言：引用该实例的任一会话在执行时跳过
        assertEquals(0, sandboxInstanceService.recycleIdleSandboxInstanceList());
        verify(dockerClient, never()).removeContainer(anyString());
    }

    @Test
    public void testGetSessionWorkspace_createWithoutContainer() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);

        // 调用：会话还没有使用过沙箱，上传前创建工作目录
        AiSandboxWorkspaceRespBO workspaceBO = sandboxInstanceService.getSessionWorkspace(session, buildAgent(config), true);
        // 断言：只分配实例、创建目录，实例保持「初始化」，不启动容器
        AiSessionDO dbSession = sessionMapper.selectById(session.getId());
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(dbSession.getSandboxInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.INITIALIZING.getStatus(), instance.getStatus());
        assertNull(instance.getContainerId());
        Path workspace = Paths.get(instance.getWorkspacePath());
        assertTrue(Files.isDirectory(workspace));
        assertEquals(workspace, workspaceBO.getSessionWorkspacePath());
        assertEquals("/workspace", workspaceBO.getWorkingDirectory());
        assertEquals(AiSandboxBackendTypeEnum.DOCKER.getType(), workspaceBO.getBackendType());
        verifyNoInteractions(dockerClient);

        // 调用：下一次执行接管「初始化」的实例，启动容器
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(dbSession, buildAgent(config));
        // 断言
        assertEquals("cid-1", runtime.getContainerId());
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), sandboxInstanceMapper.selectById(instance.getId()).getStatus());
        verify(dockerClient).createContainer(argThatSpec(instance.getId(), workspace));
    }

    @Test
    public void testGetSessionWorkspace_createSharedWhileOtherInitializing() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSessionDO session2 = insertSession(null);
        // mock 数据：会话 1 上传后实例保持「初始化」，随后会话 1 开始执行（可能正在启动容器）
        sandboxInstanceService.getSessionWorkspace(session1, buildAgent(config), true);
        insertMessage(session1.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());

        // 调用：会话 2 上传，复用同一共享实例
        AiSandboxWorkspaceRespBO workspaceBO = sandboxInstanceService.getSessionWorkspace(session2, buildAgent(config), true);
        // 断言：只补建会话 2 的子目录，不接管、不删除、不创建容器
        Long instanceId = sessionMapper.selectById(session2.getId()).getSandboxInstanceId();
        assertEquals(session1.getSandboxInstanceId(), instanceId);
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(instanceId);
        assertEquals(AiSandboxInstanceStatusEnum.INITIALIZING.getStatus(), instance.getStatus());
        assertEquals(Paths.get(instance.getWorkspacePath()).resolve(String.valueOf(session2.getId())), workspaceBO.getSessionWorkspacePath());
        assertTrue(Files.isDirectory(workspaceBO.getSessionWorkspacePath()));
        assertEquals("/workspace/" + session2.getId(), workspaceBO.getWorkingDirectory());
        verify(dockerClient, never()).listContainerIds(anyLong(), anyLong(), any());
        verify(dockerClient, never()).removeContainer(anyString());
        verify(dockerClient, never()).createContainer(any());
    }

    @Test
    public void testGetSessionWorkspace_createConfigUnusable() {
        AiSessionDO session = insertSession(null);
        AiSandboxConfigDO otherUserConfig = insertConfig(Collections.singletonList(OTHER_USER_ID));
        AiSandboxConfigDO disabledConfig = insertConfig(Collections.singletonList(USER_ID));
        sandboxConfigMapper.updateById(new AiSandboxConfigDO().setId(disabledConfig.getId()).setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常：按会话的实际用户校验配置
        assertSandboxUnavailable(() -> sandboxInstanceService.getSessionWorkspace(session, buildAgent(otherUserConfig), true));

        // 调用，并断言异常：配置已停用
        ServiceException ex = assertSandboxUnavailable(
                () -> sandboxInstanceService.getSessionWorkspace(session, buildAgent(disabledConfig), true));
        // 断言
        assertEquals("沙箱不可用：沙箱配置已停用", ex.getMessage());
        // 断言：不分配实例
        assertTrue(sandboxInstanceMapper.selectList().isEmpty());
        assertNull(sessionMapper.selectById(session.getId()).getSandboxInstanceId());
    }

    @Test
    public void testClean_deletedSession() throws Exception {
        AiSandboxInstanceDO instance = prepareActiveInstance(LocalDateTime.now().withNano(0), true);
        Path workspace = Paths.get(instance.getWorkspacePath());
        // 容器内可以创建指向任意位置的链接：清理时不跟随
        Path outside = Files.write(tempDir.resolve("outside.txt"), "keep".getBytes(StandardCharsets.UTF_8));
        Files.createSymbolicLink(workspace.resolve("link"), outside);
        Files.createDirectories(workspace.resolve("sub"));
        Files.write(workspace.resolve("sub/b.txt"), "b".getBytes(StandardCharsets.UTF_8));
        AiSessionDO session = sessionMapper.selectListByDeletedAndSandboxInstanceIdNotNull().get(0);

        // 调用
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        // 断言：容器回收、目录删除，链接目标保留
        verify(dockerClient).removeContainer("cid-1");
        assertFalse(Files.exists(workspace));
        assertEquals("keep", new String(Files.readAllBytes(outside), StandardCharsets.UTF_8));
        // 断言：实例行保留并清空目录、会话清空实例关联（不再重试）
        AiSandboxInstanceDO dbInstance = sandboxInstanceMapper.selectById(instance.getId());
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), dbInstance.getStatus());
        assertNull(dbInstance.getWorkspacePath());
        assertTrue(sessionMapper.selectListByDeletedAndSandboxInstanceIdNotNull().isEmpty());
        assertEquals(0, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        assertNotNull(session);
    }

    @Test
    public void testClean_sharedDeletedSession() throws Exception {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSessionDO session2 = insertSession(null);
        AiSandboxRuntimeBO runtime1 = sandboxInstanceService.ensureSandboxInitialized(session1, buildAgent(config));
        AiSandboxRuntimeBO runtime2 = sandboxInstanceService.ensureSandboxInitialized(session2, buildAgent(config));
        Files.write(runtime1.getSessionWorkspacePath().resolve("a.txt"), "a".getBytes(StandardCharsets.UTF_8));
        Files.write(runtime2.getSessionWorkspacePath().resolve("b.txt"), "b".getBytes(StandardCharsets.UTF_8));
        clearInvocations(dockerClient);

        // 调用：删除会话 1，只清它的子目录；实例仍被会话 2 引用，容器与实例目录保留
        sessionMapper.deleteById(session1.getId());
        // 断言
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        assertFalse(Files.exists(runtime1.getSessionWorkspacePath()));
        assertEquals("b", new String(Files.readAllBytes(runtime2.getSessionWorkspacePath().resolve("b.txt")), StandardCharsets.UTF_8));
        verify(dockerClient, never()).removeContainer(anyString());
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(runtime1.getInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), instance.getStatus());
        assertEquals(runtime1.getWorkspacePath().toString(), instance.getWorkspacePath());

        // 调用：删除会话 2 后不再有引用，回收容器并删除实例目录
        sessionMapper.deleteById(session2.getId());
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        verify(dockerClient).removeContainer("cid-1");
        assertFalse(Files.exists(runtime1.getWorkspacePath()));
        assertTrue(Files.isDirectory(runtime1.getWorkspacePath().getParent()));
        instance = sandboxInstanceMapper.selectById(runtime1.getInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), instance.getStatus());
        assertNull(instance.getWorkspacePath());
        assertTrue(sessionMapper.selectListByDeletedAndSandboxInstanceIdNotNull().isEmpty());
    }

    @Test
    public void testClean_sharedSkipWhenOtherSessionExecuting() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession(null);
        AiSessionDO session2 = insertSession(null);
        AiSandboxRuntimeBO runtime1 = sandboxInstanceService.ensureSandboxInitialized(session1, buildAgent(config));
        sandboxInstanceService.ensureSandboxInitialized(session2, buildAgent(config));
        sessionMapper.deleteById(session1.getId());
        // mock 数据：会话 2 正在执行
        insertMessage(session2.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());

        // 调用，并断言：跳过，会话 1 的子目录与关联保留，下次重试
        assertEquals(0, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        assertTrue(Files.isDirectory(runtime1.getSessionWorkspacePath()));
        assertEquals(1, sessionMapper.selectListByDeletedAndSandboxInstanceIdNotNull().size());
    }

    @Test
    public void testClean_liveSessionUntouched() {
        AiSandboxInstanceDO instance = prepareActiveInstance(LocalDateTime.now().withNano(0), false);

        // 调用，并断言：未删除的会话不清理
        assertEquals(0, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        assertTrue(Files.isDirectory(Paths.get(instance.getWorkspacePath())));
        verify(dockerClient, never()).removeContainer(anyString());
    }

    @Test
    public void testClean_deletedSessionStillExecuting() {
        AiSandboxInstanceDO instance = prepareActiveInstance(LocalDateTime.now().withNano(0), true);
        AiSessionDO session = sessionMapper.selectListByDeletedAndSandboxInstanceIdNotNull().get(0);
        AiSessionMessageDO message = insertMessage(session.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());
        // mock 方法：执行锁仍被持有（删除会话后执行尚未停止）
        RLock lock = mock(RLock.class);
        when(lock.isLocked()).thenReturn(true);
        when(redissonClient.getLock(eq("ai:session:task-lock:" + message.getId()))).thenReturn(lock);

        // 调用
        assertEquals(0, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        // 断言：跳过，容器与目录保留
        verify(dockerClient, never()).removeContainer(anyString());
        assertTrue(Files.isDirectory(Paths.get(instance.getWorkspacePath())));
    }

    @Test
    public void testClean_rootUnavailable() throws Exception {
        AiSandboxInstanceDO instance = prepareActiveInstance(LocalDateTime.now().withNano(0), true);
        // mock 数据：当前节点访问不到工作目录根（例如未挂载）
        Path workspace = Paths.get(instance.getWorkspacePath());
        Files.delete(workspace);
        FileSystemUtils.deleteRecursively(workspace.getParent().resolve(AiSandboxWorkspaceUtils.SKILLS_DIRECTORY));
        Files.delete(workspace.getParent());
        Files.delete(root);

        // 调用
        assertEquals(0, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        // 断言：保留会话的实例关联，下次重试
        assertEquals(1, sessionMapper.selectListByDeletedAndSandboxInstanceIdNotNull().size());
        assertEquals(instance.getWorkspacePath(), sandboxInstanceMapper.selectById(instance.getId()).getWorkspacePath());
    }

    @Test
    public void testClean_sharedWorkspaceMissing() throws Exception {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session = insertSession(null);
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        Path skillsDirectory = AiSandboxWorkspaceUtils.getSkillsDirectory(runtime.getWorkspacePath(), true);
        // mock 数据：实例目录已不存在（上次清理删除实例目录后中断），技能目录仍在
        FileSystemUtils.deleteRecursively(runtime.getWorkspacePath());
        sessionMapper.deleteById(session.getId());

        // 调用
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        // 断言：以工作目录根判断存储可访问，清理继续完成：技能目录删除、实例清空目录、会话清空实例关联
        assertFalse(Files.exists(skillsDirectory));
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(runtime.getInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), instance.getStatus());
        assertNull(instance.getWorkspacePath());
        assertTrue(sessionMapper.selectListByDeletedAndSandboxInstanceIdNotNull().isEmpty());
    }

    @Test
    public void testDeleteDirectory_rejectUnexpectedPath() throws Exception {
        Path dir = Files.createDirectories(root.resolve("1").resolve("99"));

        // 调用，并断言：末段与预期名称不一致、非绝对路径、未规范化时拒绝删除
        assertFalse(AiSandboxInstanceServiceImpl.deleteDirectory(dir, "98", root));
        assertFalse(AiSandboxInstanceServiceImpl.deleteDirectory(Paths.get("1/99"), "99", root));
        assertFalse(AiSandboxInstanceServiceImpl.deleteDirectory(Paths.get(root + "/1/../1/99"), "99", root));
        assertTrue(Files.isDirectory(dir));

        // 调用，并断言：符合约定时删除
        assertTrue(AiSandboxInstanceServiceImpl.deleteDirectory(dir, "99", root));
        assertFalse(Files.exists(dir));
    }

    @Test
    public void testGetSandboxInstancePage() {
        AiSandboxConfigDO config1 = insertConfig(Collections.singletonList(USER_ID));
        AiSandboxConfigDO config2 = insertConfig(Collections.singletonList(USER_ID));
        AiSandboxInstanceDO instance1 = insertSharedInstance(config1, "cid-1");
        AiSandboxInstanceDO instance2 = insertSharedInstance(config2, "cid-2");
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(instance2.getId())
                .setStatus(AiSandboxInstanceStatusEnum.RECYCLED.getStatus()));
        AiSandboxInstanceDO deleted = insertSharedInstance(config1, "cid-3");
        sandboxInstanceMapper.deleteById(deleted.getId());

        // 调用，并断言：不传沙箱配置时查询全部配置下的实例（已删除的不返回），最近的在前
        assertEquals(ImmutableList.of(instance2.getId(), instance1.getId()), sandboxInstanceService.getSandboxInstancePage(
                new AiSandboxInstancePageReqVO()).getList().stream().map(AiSandboxInstanceDO::getId).collect(Collectors.toList()));

        // 调用，并断言：按沙箱配置、状态筛选
        assertEquals(ImmutableList.of(instance1.getId()), sandboxInstanceService.getSandboxInstancePage(new AiSandboxInstancePageReqVO()
                .setSandboxConfigId(config1.getId())).getList().stream().map(AiSandboxInstanceDO::getId).collect(Collectors.toList()));
        assertEquals(ImmutableList.of(instance2.getId()), sandboxInstanceService.getSandboxInstancePage(new AiSandboxInstancePageReqVO()
                .setStatus(AiSandboxInstanceStatusEnum.RECYCLED.getStatus())).getList().stream().map(AiSandboxInstanceDO::getId).collect(Collectors.toList()));
    }

    /**
     * 准备一个使用中的实例：经执行入口创建，再把活跃时间改为指定值
     */
    private AiSandboxInstanceDO prepareActiveInstance(LocalDateTime lastActiveTime, boolean deleteSession) {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID));
        AiSessionDO session = insertSession(null);
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(runtime.getInstanceId()).setLastActiveTime(lastActiveTime));
        if (deleteSession) {
            sessionMapper.deleteById(session.getId());
        }
        clearInvocations(dockerClient);
        return sandboxInstanceMapper.selectById(runtime.getInstanceId());
    }

    private AiSandboxConfigDO insertConfig(List<Long> userIds) {
        return insertConfig(userIds, false);
    }

    private AiSandboxConfigDO insertConfig(List<Long> userIds, boolean reuseEnabled) {
        AiSandboxConfigDO config = new AiSandboxConfigDO().setName("docker-" + System.nanoTime()).setReuseEnabled(reuseEnabled)
                .setBackendType(AiSandboxBackendTypeEnum.DOCKER.getType())
                .setBackendConfig(AiSandboxConfigDO.BackendConfig.builder().image("alpine:3.20").build()).setWorkspaceRoot(root.toString())
                .setIdleTimeoutSeconds(AiSandboxConfigServiceImpl.DEFAULT_IDLE_TIMEOUT_SECONDS)
                .setUserIds(userIds).setStatus(CommonStatusEnum.ENABLE.getStatus());
        sandboxConfigMapper.insert(config);
        return config;
    }

    private AiSessionDO insertSession(Long sandboxInstanceId) {
        return insertSession(sandboxInstanceId, 1L);
    }

    private AiSessionDO insertSession(Long sandboxInstanceId, Long agentId) {
        AiSessionDO session = new AiSessionDO().setAgentId(agentId).setUserId(USER_ID).setTitle("会话")
                .setSandboxInstanceId(sandboxInstanceId);
        sessionMapper.insert(session);
        return session;
    }

    /**
     * 直接插入一个「初始化」的独立实例（目录已创建，容器编号为空）
     */
    private AiSandboxInstanceDO insertInitializingInstance(AiSandboxConfigDO config) {
        AiSandboxInstanceDO instance = AiSandboxInstanceDO.builder().sandboxConfigId(config.getId())
                .status(AiSandboxInstanceStatusEnum.INITIALIZING.getStatus()).lastActiveTime(LocalDateTime.now().withNano(0)).build();
        sandboxInstanceMapper.insert(instance);
        Path workspace = AiSandboxWorkspaceUtils.buildInstanceDirectory(root, TENANT_ID, instance.getId(), false);
        sandboxInstanceMapper.updateWorkspacePathById(instance.getId(), workspace.toString());
        try {
            Files.createDirectories(workspace);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return sandboxInstanceMapper.selectById(instance.getId());
    }

    /**
     * 直接插入一个使用中的共享实例（目录已创建）
     */
    private AiSandboxInstanceDO insertSharedInstance(AiSandboxConfigDO config, String containerId) {
        AiSandboxInstanceDO instance = AiSandboxInstanceDO.builder().sandboxConfigId(config.getId())
                .status(AiSandboxInstanceStatusEnum.ACTIVE.getStatus()).containerId(containerId)
                .lastActiveTime(LocalDateTime.now().withNano(0)).build();
        sandboxInstanceMapper.insert(instance);
        Path workspace = AiSandboxWorkspaceUtils.buildInstanceDirectory(root, TENANT_ID, instance.getId(), true);
        sandboxInstanceMapper.updateWorkspacePathById(instance.getId(), workspace.toString());
        try {
            Files.createDirectories(workspace);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return sandboxInstanceMapper.selectById(instance.getId());
    }

    private AiSessionMessageDO insertMessage(Long sessionId, Integer status) {
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(sessionId).setRole("assistant").setStatus(status);
        sessionMessageMapper.insert(message);
        return message;
    }

    /**
     * 构建 Agent，并作为库中的当前 Agent：共享实例在同步锁内按编号重读
     */
    private AiAgentDO buildAgent(AiSandboxConfigDO config) {
        AiAgentDO agent = new AiAgentDO().setId(1L).setSkillEnabled(false).setSandboxConfigId(config.getId());
        when(agentService.getAgent(1L)).thenReturn(agent);
        return agent;
    }

    private AiAgentDO buildSkillAgent(AiSandboxConfigDO config) {
        return buildAgent(config).setSkillEnabled(true).setSkillIds(ImmutableList.of(1L));
    }

    private AiSandboxConfigDO insertRunnerConfig() {
        return insertRunnerConfig(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType(), null);
    }

    private AiSandboxConfigDO insertRunnerConfig(Integer backendType, AiSandboxConfigDO.BackendConfig backendConfig) {
        AiSandboxConfigDO config = new AiSandboxConfigDO().setName("runner-" + System.nanoTime()).setReuseEnabled(true)
                .setBackendType(backendType).setBackendConfig(backendConfig).setWorkspaceRoot(root.toString())
                .setUserIds(Collections.singletonList(USER_ID)).setStatus(CommonStatusEnum.ENABLE.getStatus());
        sandboxConfigMapper.insert(config);
        return config;
    }

    private static AiSandboxConfigDO.BackendConfig buildRemoteConfig() {
        return AiSandboxConfigDO.BackendConfig.builder().host("10.0.0.2").port(22).username("runner")
                .authType("password").password("secret-pwd").hostKeyFingerprint("SHA256:abc").build();
    }

    /**
     * mock 一个可用技能 demo：SKILL.md 与 scripts/run.sh
     */
    private void mockSkill(String script) {
        when(skillService.getUsableSkillList(any(), eq(USER_ID))).thenReturn(ImmutableList.of(new AiSkillDO().setId(1L).setName("demo")));
        when(skillFileService.getSkillFileListBySkillId(1L)).thenReturn(ImmutableList.of(
                buildSkillFile(10L, 0L, "SKILL.md", AiSkillFileTypeEnum.FILE, "---\nname: demo\ndescription: 演示技能\n---\n说明"),
                buildSkillFile(11L, 0L, "scripts", AiSkillFileTypeEnum.DIRECTORY, null),
                buildSkillFile(12L, 11L, "run.sh", AiSkillFileTypeEnum.FILE, script)));
    }

    private static AiSkillFileDO buildSkillFile(Long id, Long parentId, String name, AiSkillFileTypeEnum type, String content) {
        return new AiSkillFileDO().setId(id).setSkillId(1L).setParentId(parentId).setName(name).setType(type.getType()).setContent(content);
    }

    /**
     * 清理已删除会话：会话关联的查询（未关联的活动查询、已关联的活动查询、引用回查，按调用依次计数）第 triggerAt 次返回后执行 action，
     * 模拟两次查询之间并发完成的复用关联
     */
    private int cleanWithBindingHook(int triggerAt, Runnable action) {
        AtomicInteger count = new AtomicInteger();
        Answer<Object> answer = invocation -> {
            Object result = invocation.getMethod().invoke(sessionMapper, invocation.getArguments());
            if (count.incrementAndGet() == triggerAt) {
                action.run();
            }
            return result;
        };
        AiSessionMapper hookMapper = mock(AiSessionMapper.class, AdditionalAnswers.delegatesTo(sessionMapper));
        doAnswer(answer).when(hookMapper).selectListByUserIdAndAgentIdAndSandboxInstanceIdIsNull(any(), any());
        doAnswer(answer).when(hookMapper).selectListBySandboxInstanceIdsIgnoreDeleted(any());
        ReflectionTestUtils.setField(sandboxInstanceService, "sessionMapper", hookMapper);
        try {
            return sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList();
        } finally {
            ReflectionTestUtils.setField(sandboxInstanceService, "sessionMapper", sessionMapper);
        }
    }

    /**
     * 断言抛出「沙箱不可用」的业务异常
     */
    private static ServiceException assertSandboxUnavailable(Executable executable) {
        ServiceException ex = assertThrows(ServiceException.class, executable);
        assertEquals(SANDBOX_UNAVAILABLE.getCode(), ex.getCode());
        return ex;
    }

    private static AiSandboxDockerClient.ContainerSpec argThatSpec(Long instanceId, Path workspace) {
        return org.mockito.ArgumentMatchers.argThat(spec -> instanceId.equals(spec.getInstanceId())
                && workspace.equals(spec.getHostDirectory()) && "501:20".equals(spec.getUser())
                && TENANT_ID.equals(spec.getTenantId()) && "alpine:3.20".equals(spec.getImage()));
    }

}
