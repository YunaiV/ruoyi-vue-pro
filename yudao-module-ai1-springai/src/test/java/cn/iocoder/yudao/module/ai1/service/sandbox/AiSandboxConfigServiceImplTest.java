package cn.iocoder.yudao.module.ai1.service.sandbox;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config.AiSandboxConfigSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config.AiSandboxConfigTestRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxInstanceDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.sandbox.AiSandboxConfigMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.sandbox.AiSandboxInstanceMapper;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxInstanceStatusEnum;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai1.service.sandbox.runner.AiSandboxRunnerShell;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiSandboxConfigServiceImpl} 的单元测试：覆盖字段校验、默认值、开启条件、删除约束与可用判定
 *
 * @author 芋道源码
 */
@Import(AiSandboxConfigServiceImpl.class)
public class AiSandboxConfigServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 100L;
    private static final Long OTHER_USER_ID = 200L;

    @Resource
    private AiSandboxConfigServiceImpl sandboxConfigService;

    @Resource
    private AiSandboxConfigMapper sandboxConfigMapper;
    @Resource
    private AiSandboxInstanceMapper sandboxInstanceMapper;

    @MockitoBean
    private AiAgentService agentService;
    @MockitoBean
    private AiSandboxDockerClient dockerClient;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @TempDir
    Path tempDir;

    private Path root;

    @BeforeEach
    public void setUp() throws Exception {
        when(agentService.getAgentCountBySandboxConfigId(any())).thenReturn(0L);
        // 部署基准：tempDir；工作目录根为其下直属的 root
        ReflectionTestUtils.setField(sandboxConfigService, "workspaceBase", tempDir.toString());
        // Runner：默认关闭（Spring 上下文在测试间复用，需要重置）
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", false);
        root = Files.createDirectory(tempDir.resolve("root"));
    }

    @Test
    public void testCreate_defaults() {
        AiSandboxConfigSaveReqVO reqVO = buildReqVO().setIdleTimeoutSeconds(null)
                .setUserIds(Arrays.asList(USER_ID, USER_ID, null, OTHER_USER_ID));

        // 调用
        Long id = sandboxConfigService.createSandboxConfig(reqVO);
        // 断言：闲置回收时间默认 1200 秒，复用默认关闭，可用用户去重去空；三类工具默认开启，不限制命令
        AiSandboxConfigDO config = sandboxConfigMapper.selectById(id);
        assertEquals(1200, config.getIdleTimeoutSeconds());
        assertFalse(config.getReuseEnabled());
        assertTrue(config.getShellEnabled() && config.getReadEnabled() && config.getWriteEnabled());
        assertTrue(config.getAllowedShellCommands().isEmpty());
        assertEquals("alpine:3.20", config.getBackendConfig().getImage());
        assertNull(config.getBackendConfig().getCpus());
        assertEquals(Arrays.asList(USER_ID, OTHER_USER_ID), config.getUserIds());
        verify(adminUserApi).validateUserList(Arrays.asList(USER_ID, OTHER_USER_ID));
    }

    @Test
    public void testSave_toolSwitch() {
        // 调用：关闭文件写入，限制命令（去重、保持顺序）
        Long id = sandboxConfigService.createSandboxConfig(buildReqVO().setWriteEnabled(false)
                .setAllowedShellCommands(Arrays.asList("python3", "ls", "python3")));
        AiSandboxConfigDO config = sandboxConfigMapper.selectById(id);
        assertTrue(config.getShellEnabled() && config.getReadEnabled());
        assertFalse(config.getWriteEnabled());
        assertEquals(Arrays.asList("python3", "ls"), config.getAllowedShellCommands());

        // 调用：修改为关闭命令执行、取消命令限制
        sandboxConfigService.updateSandboxConfig(buildReqVO().setId(id).setShellEnabled(false).setReadEnabled(false));
        config = sandboxConfigMapper.selectById(id);
        assertFalse(config.getShellEnabled() || config.getReadEnabled());
        assertTrue(config.getWriteEnabled());
        assertTrue(config.getAllowedShellCommands().isEmpty());

        // 校验：只能填命令名，不能带路径、参数
        assertValidateFail(buildReqVO().setAllowedShellCommands(List.of("/bin/ls")),
                "允许执行的命令只能是命令名，由字母、数字、点、下划线、加号、减号组成");
        assertValidateFail(buildReqVO().setAllowedShellCommands(List.of("ls -l")),
                "允许执行的命令只能是命令名，由字母、数字、点、下划线、加号、减号组成");
    }

    @Test
    public void testUpdate_reuseEnabled() {
        Long id = sandboxConfigService.createSandboxConfig(buildReqVO());

        // 调用：开启复用；只影响之后首次使用的会话
        sandboxConfigService.updateSandboxConfig(buildReqVO().setId(id).setReuseEnabled(true));
        assertTrue(sandboxConfigMapper.selectById(id).getReuseEnabled());
        sandboxConfigService.updateSandboxConfig(buildReqVO().setId(id).setReuseEnabled(false));
        assertFalse(sandboxConfigMapper.selectById(id).getReuseEnabled());
    }

    @Test
    public void testCreate_backendUnsupported() {
        // 未知的执行后端
        assertServiceException(() -> sandboxConfigService.createSandboxConfig(buildReqVO().setBackendType(99)),
                SANDBOX_CONFIG_BACKEND_UNSUPPORTED, 99);
        // 远程 Runner：首版未接入，不能保存、不能测试
        Integer remote = AiSandboxBackendTypeEnum.RUNNER_REMOTE.getType();
        assertServiceException(() -> sandboxConfigService.createSandboxConfig(buildReqVO().setBackendType(remote)),
                SANDBOX_CONFIG_BACKEND_UNSUPPORTED, remote);
        assertServiceException(() -> sandboxConfigService.testSandboxConfig(buildReqVO().setBackendType(remote)),
                SANDBOX_CONFIG_BACKEND_UNSUPPORTED, remote);
        assertEquals("沙箱执行后端不支持", sandboxConfigService.getSandboxConfigUnusableReason(new AiSandboxConfigDO()
                .setBackendType(remote).setStatus(CommonStatusEnum.ENABLE.getStatus()).setUserIds(List.of(USER_ID)), USER_ID));
        // Runner：服务未开启时不能保存、不能测试，默认关闭
        assertServiceException(() -> sandboxConfigService.createSandboxConfig(
                buildReqVO().setBackendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType())), SANDBOX_CONFIG_RUNNER_DISABLED);
        assertServiceException(() -> sandboxConfigService.testSandboxConfig(
                buildReqVO().setBackendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType())), SANDBOX_CONFIG_RUNNER_DISABLED);
    }

    @Test
    public void testCreate_runner() {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);

        // 调用：Runner 只需要工作目录根；镜像、资源限制、闲置回收、复用这些 Docker 字段不保存
        AiSandboxConfigSaveReqVO.BackendConfig backendConfig = buildBackendConfig("alpine:3.20");
        backendConfig.setNetworkEnabled(true);
        Long id = sandboxConfigService.createSandboxConfig(buildReqVO().setBackendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType())
                .setIdleTimeoutSeconds(null).setReuseEnabled(true).setBackendConfig(backendConfig));
        AiSandboxConfigDO config = sandboxConfigMapper.selectById(id);
        assertEquals(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType(), config.getBackendType());
        assertNull(config.getIdleTimeoutSeconds());
        assertFalse(config.getReuseEnabled());
        assertNull(config.getBackendConfig());
        assertNull(sandboxConfigService.getSandboxConfigUnusableReason(config, USER_ID));
        // 调用：执行后端创建后不能修改
        assertServiceException(() -> sandboxConfigService.updateSandboxConfig(buildReqVO().setId(id)),
                SANDBOX_CONFIG_BACKEND_TYPE_LOCKED);
        // 关闭 Runner 后，已开启的配置下一次使用即不可用
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", false);
        assertEquals("服务未开启 Runner（宿主机执行）", sandboxConfigService.getSandboxConfigUnusableReason(config, USER_ID));
    }

    @Test
    public void testTestSandboxConfig_runner() {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);

        // 调用：用实际的宿主机 Shell 在探测目录执行命令，不访问 Docker；探测目录随后删除
        AiSandboxConfigTestRespVO respVO = sandboxConfigService.testSandboxConfig(buildReqVO()
                .setBackendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType()).setBackendConfig(null));
        assertTrue(respVO.getSuccess(), respVO.getMessage());
        assertTrue(respVO.getMessage().contains(AiSandboxRunnerShell.getShellName()), respVO.getMessage());
        verifyNoInteractions(dockerClient);
        assertEquals(0, root.toFile().list().length);
    }

    @Test
    public void testSaveReqVO_validate() {
        assertDoesNotThrow(() -> ValidationUtils.validate(buildReqVO()));
        // Docker 必填镜像；工作目录根都必填
        String imageMessage = "Docker 沙箱必须填写容器镜像，且不能以 - 开头、不能包含空白";
        assertValidateFail(buildReqVO().setBackendConfig(null), imageMessage);
        assertValidateFail(buildReqVO().setBackendConfig(buildBackendConfig(null)), imageMessage);
        assertValidateFail(buildReqVO().setWorkspaceRoot(" "), "工作目录根不能为空");
        // 镜像按去掉两端空白后的值：不能以 - 开头、不能包含空白，避免被 docker 当作参数
        assertValidateFail(buildReqVO().setBackendConfig(buildBackendConfig(" --privileged")), imageMessage);
        assertValidateFail(buildReqVO().setBackendConfig(buildBackendConfig("alpine --rm")), imageMessage);
        assertDoesNotThrow(() -> ValidationUtils.validate(buildReqVO().setBackendConfig(buildBackendConfig(" alpine:3.20 "))));
        // Runner 不使用镜像：不校验，保存时丢弃
        assertDoesNotThrow(() -> ValidationUtils.validate(buildReqVO()
                .setBackendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType()).setBackendConfig(null)));
        assertDoesNotThrow(() -> ValidationUtils.validate(buildReqVO()
                .setBackendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType()).setBackendConfig(buildBackendConfig("--any value"))));
    }

    @Test
    public void testCreate_imageTrimmed() {
        Long id = sandboxConfigService.createSandboxConfig(buildReqVO().setBackendConfig(buildBackendConfig(" alpine:3.20 ")));
        assertEquals("alpine:3.20", sandboxConfigMapper.selectById(id).getBackendConfig().getImage());
    }

    @Test
    public void testDelete_runnerWithoutContainer() {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);
        Long id = sandboxConfigService.createSandboxConfig(buildReqVO().setBackendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType())
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        // Runner 的实例没有容器，一直「使用中」
        sandboxInstanceMapper.insert(new AiSandboxInstanceDO().setSandboxConfigId(id).setStatus(AiSandboxInstanceStatusEnum.ACTIVE.getStatus())
                .setWorkspacePath(tempDir.resolve("1").toString()).setLastActiveTime(LocalDateTime.now()));

        // 调用：不按未回收容器阻断删除
        sandboxConfigService.deleteSandboxConfig(id);
        assertNull(sandboxConfigMapper.selectById(id));
    }

    @ParameterizedTest
    @ValueSource(strings = {"relative/root", "/", "/data/../etc", "/data/a,b", "/data/a:b"})
    public void testCreate_workspaceRootInvalid(String workspaceRoot) {
        assertServiceException(() -> sandboxConfigService.createSandboxConfig(buildReqVO().setWorkspaceRoot(workspaceRoot)),
                SANDBOX_CONFIG_WORKSPACE_ROOT_INVALID);
    }

    @Test
    public void testCreate_enableRequiresUsers() {
        // 开启时须至少选择一个可用用户
        assertServiceException(() -> sandboxConfigService.createSandboxConfig(buildReqVO().setUserIds(Collections.emptyList())),
                SANDBOX_CONFIG_USER_REQUIRED);
        // 关闭时允许暂不选择
        Long id = sandboxConfigService.createSandboxConfig(buildReqVO().setUserIds(null)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        assertServiceException(() -> sandboxConfigService.updateSandboxConfigStatus(id, CommonStatusEnum.ENABLE.getStatus()),
                SANDBOX_CONFIG_USER_REQUIRED);
    }

    @Test
    public void testCreate_nameDuplicate() {
        sandboxConfigService.createSandboxConfig(buildReqVO().setName("dev"));
        assertServiceException(() -> sandboxConfigService.createSandboxConfig(buildReqVO().setName("dev")),
                SANDBOX_CONFIG_NAME_DUPLICATE, "dev");
    }

    @Test
    public void testUpdate_clearOptionalFields() {
        Long id = sandboxConfigService.createSandboxConfig(buildReqVO());

        // 调用：关闭并清空可用用户
        sandboxConfigService.updateSandboxConfig(buildReqVO().setId(id).setUserIds(null)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        // 断言
        AiSandboxConfigDO config = sandboxConfigMapper.selectById(id);
        assertTrue(config.getUserIds().isEmpty());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), config.getStatus());
    }

    @Test
    public void testDelete_usedByAgent() {
        Long id = sandboxConfigService.createSandboxConfig(buildReqVO());
        when(agentService.getAgentCountBySandboxConfigId(id)).thenReturn(1L);

        assertServiceException(() -> sandboxConfigService.deleteSandboxConfig(id), SANDBOX_CONFIG_USED_BY_AGENT);
    }

    @Test
    public void testDelete_hasContainer() {
        Long id = sandboxConfigService.createSandboxConfig(buildReqVO());
        AiSandboxInstanceDO instance = insertInstance(id, AiSandboxInstanceStatusEnum.ACTIVE.getStatus());

        // 调用：仍有未回收的容器时禁止删除
        assertServiceException(() -> sandboxConfigService.deleteSandboxConfig(id), SANDBOX_CONFIG_HAS_CONTAINER);
        // 调用：已回收后允许删除，实例行保留
        sandboxInstanceMapper.updateRecycledByIdAndStatusAndContainerIdAndLastActiveTime(instance.getId(), AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), null, null);
        sandboxConfigService.deleteSandboxConfig(id);
        assertNull(sandboxConfigMapper.selectById(id));
        assertNotNull(sandboxInstanceMapper.selectById(instance.getId()));
    }

    @Test
    public void testGetUsableSandboxConfigList() {
        Long usable = sandboxConfigService.createSandboxConfig(buildReqVO().setName("a"));
        sandboxConfigService.createSandboxConfig(buildReqVO().setName("b").setUserIds(Collections.singletonList(OTHER_USER_ID)));
        sandboxConfigService.createSandboxConfig(buildReqVO().setName("c").setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用：只返回已开启、已接入、且包含当前用户的配置
        List<AiSandboxConfigDO> list = sandboxConfigService.getUsableSandboxConfigList(USER_ID);
        assertEquals(Collections.singletonList(usable), convertList(list, AiSandboxConfigDO::getId));
        assertTrue(sandboxConfigService.getUsableSandboxConfigList(null).isEmpty());
    }

    @Test
    public void testGetSandboxConfigUnusableReason() {
        AiSandboxConfigDO config = new AiSandboxConfigDO().setBackendType(AiSandboxBackendTypeEnum.DOCKER.getType())
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setUserIds(Collections.singletonList(USER_ID));
        assertNull(sandboxConfigService.getSandboxConfigUnusableReason(config, USER_ID));
        assertEquals("无权使用沙箱配置", sandboxConfigService.getSandboxConfigUnusableReason(config, OTHER_USER_ID));
        assertEquals("无权使用沙箱配置", sandboxConfigService.getSandboxConfigUnusableReason(
                config.setUserIds(Collections.emptyList()), USER_ID));
        assertEquals("沙箱配置已停用", sandboxConfigService.getSandboxConfigUnusableReason(
                config.setStatus(CommonStatusEnum.DISABLE.getStatus()), USER_ID));
        assertEquals("沙箱配置不存在", sandboxConfigService.getSandboxConfigUnusableReason(null, USER_ID));
        // 已开启的历史数据，后端未接入时同样不可用
        assertEquals("沙箱执行后端不支持", sandboxConfigService.getSandboxConfigUnusableReason(new AiSandboxConfigDO()
                .setBackendType(99).setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setUserIds(Collections.singletonList(USER_ID)), USER_ID));
        // Runner：服务未开启时不可用，不改走其它后端
        assertEquals("服务未开启 Runner（宿主机执行）", sandboxConfigService.getSandboxConfigUnusableReason(new AiSandboxConfigDO()
                .setBackendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType()).setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setUserIds(Collections.singletonList(USER_ID)), USER_ID));
    }

    @Test
    public void testCreate_workspaceRootOutOfBase() {
        // 不是基准下直属的目录：基准之外、基准本身、嵌套在其它根（或实例目录）之下
        for (Path workspaceRoot : List.of(tempDir.getParent(), tempDir, root.resolve("1").resolve("99"), root.resolve("nested"))) {
            assertServiceException(() -> sandboxConfigService.createSandboxConfig(buildReqVO().setWorkspaceRoot(workspaceRoot.toString())),
                    SANDBOX_CONFIG_WORKSPACE_ROOT_OUT_OF_BASE, "工作目录根必须是 " + tempDir + " 下直属的目录");
        }
        // 未配置基准：fail closed，不允许保存
        ReflectionTestUtils.setField(sandboxConfigService, "workspaceBase", "");
        assertServiceException(() -> sandboxConfigService.createSandboxConfig(buildReqVO()),
                SANDBOX_CONFIG_WORKSPACE_ROOT_OUT_OF_BASE, "服务未配置沙箱工作目录基准（yudao.ai1.sandbox.workspace-base）");
    }

    @Test
    public void testGetWorkspaceRootUnusableReason() throws Exception {
        assertNull(sandboxConfigService.getWorkspaceRootUnusableReason(root.toString()));
        // 不存在、指向基准外的符号链接：拒绝
        assertNotNull(sandboxConfigService.getWorkspaceRootUnusableReason(tempDir.resolve("none").toString()));
        Path outside = Files.createDirectories(tempDir.getParent().resolve("ai1-outside-" + System.nanoTime()));
        try {
            Path link = Files.createSymbolicLink(tempDir.resolve("link"), outside);
            assertTrue(sandboxConfigService.getWorkspaceRootUnusableReason(link.toString()).contains("符号链接"));
        } finally {
            Files.deleteIfExists(outside);
        }
        // 未配置基准：一律不可用；沙箱配置对用户也不可用
        ReflectionTestUtils.setField(sandboxConfigService, "workspaceBase", " ");
        assertNotNull(sandboxConfigService.getWorkspaceRootUnusableReason(root.toString()));
        assertEquals("服务未配置沙箱工作目录基准", sandboxConfigService.getSandboxConfigUnusableReason(new AiSandboxConfigDO()
                .setBackendType(AiSandboxBackendTypeEnum.DOCKER.getType()).setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setUserIds(Collections.singletonList(USER_ID)), USER_ID));
    }

    @Test
    public void testTestSandboxConfig_rootSymlink() throws Exception {
        Path link = Files.createSymbolicLink(tempDir.resolve("link"), root);

        // 调用：工作目录根是符号链接时不访问 Docker
        assertFalse(sandboxConfigService.testSandboxConfig(buildReqVO().setWorkspaceRoot(link.toString())).getSuccess());
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testTestSandboxConfig_rootMissing() {
        // 调用：工作目录根不存在时不访问 Docker
        assertFalse(sandboxConfigService.testSandboxConfig(buildReqVO().setWorkspaceRoot(tempDir.resolve("none").toString())).getSuccess());
        verifyNoInteractions(dockerClient);
    }

    private static void assertValidateFail(AiSandboxConfigSaveReqVO reqVO, String message) {
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(reqVO));
        assertTrue(ex.getConstraintViolations().stream().anyMatch(violation -> message.equals(violation.getMessage())), ex.getMessage());
    }

    private static AiSandboxConfigSaveReqVO.BackendConfig buildBackendConfig(String image) {
        AiSandboxConfigSaveReqVO.BackendConfig backendConfig = new AiSandboxConfigSaveReqVO.BackendConfig();
        backendConfig.setImage(image);
        return backendConfig;
    }

    private AiSandboxConfigSaveReqVO buildReqVO() {
        AiSandboxConfigSaveReqVO reqVO = new AiSandboxConfigSaveReqVO();
        reqVO.setName("docker-" + System.nanoTime());
        reqVO.setBackendType(AiSandboxBackendTypeEnum.DOCKER.getType());
        reqVO.setBackendConfig(buildBackendConfig("alpine:3.20"));
        reqVO.setWorkspaceRoot(root.toString());
        reqVO.setIdleTimeoutSeconds(600);
        reqVO.setUserIds(Collections.singletonList(USER_ID));
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    private AiSandboxInstanceDO insertInstance(Long sandboxConfigId, Integer status) {
        AiSandboxInstanceDO instance = new AiSandboxInstanceDO().setSandboxConfigId(sandboxConfigId).setStatus(status)
                .setContainerId("cid").setWorkspacePath(tempDir.resolve("1").toString()).setLastActiveTime(LocalDateTime.now());
        sandboxInstanceMapper.insert(instance);
        return instance;
    }

}
