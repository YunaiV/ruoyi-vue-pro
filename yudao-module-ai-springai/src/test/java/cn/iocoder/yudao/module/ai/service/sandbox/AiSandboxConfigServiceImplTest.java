package cn.iocoder.yudao.module.ai.service.sandbox;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.config.AiSandboxConfigRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.config.AiSandboxConfigSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.config.AiSandboxConfigTestRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxInstanceDO;
import cn.iocoder.yudao.module.ai.dal.mysql.sandbox.AiSandboxConfigMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.sandbox.AiSandboxInstanceMapper;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxInstanceStatusEnum;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxSshAuthTypeEnum;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai.service.sandbox.runner.AiSandboxRunnerShell;
import cn.iocoder.yudao.module.ai.service.sandbox.runner.AiSandboxSshClient;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.google.common.collect.ImmutableList;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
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
    private static final String FINGERPRINT = "SHA256:nThbg6kXUpJWGl7E1IGOCspRomTxdCARLviKw6E5SY8";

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
        // 断言：只能填命令名，不能带路径、参数
        assertValidateFail(buildReqVO().setAllowedShellCommands(ImmutableList.of("/bin/ls")),
                "允许执行的命令只能是命令名，由字母、数字、点、下划线、加号、减号组成");
        assertValidateFail(buildReqVO().setAllowedShellCommands(ImmutableList.of("ls -l")),
                "允许执行的命令只能是命令名，由字母、数字、点、下划线、加号、减号组成");
    }

    @Test
    public void testUpdate_reuseEnabled() {
        Long id = sandboxConfigService.createSandboxConfig(buildReqVO());

        // 调用：开启复用；只影响之后首次使用的会话
        sandboxConfigService.updateSandboxConfig(buildReqVO().setId(id).setReuseEnabled(true));
        assertTrue(sandboxConfigMapper.selectById(id).getReuseEnabled());
        sandboxConfigService.updateSandboxConfig(buildReqVO().setId(id).setReuseEnabled(false));
        // 断言
        assertFalse(sandboxConfigMapper.selectById(id).getReuseEnabled());
    }

    @Test
    public void testCreate_backendUnsupported() {
        // 未知的执行后端
        assertServiceException(() -> sandboxConfigService.createSandboxConfig(buildReqVO().setBackendType(99)),
                SANDBOX_CONFIG_BACKEND_UNSUPPORTED, 99);
        // Runner（本机、远程）：服务未开启时不能保存、不能测试，默认关闭
        assertServiceException(() -> sandboxConfigService.createSandboxConfig(
                buildReqVO().setBackendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType())), SANDBOX_CONFIG_RUNNER_DISABLED);
        assertServiceException(() -> sandboxConfigService.testSandboxConfig(
                buildReqVO().setBackendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType())), SANDBOX_CONFIG_RUNNER_DISABLED);
        assertServiceException(() -> sandboxConfigService.createSandboxConfig(buildRemoteReqVO("pwd")), SANDBOX_CONFIG_RUNNER_DISABLED);
        try (MockedStatic<AiSandboxSshClient> sshClient = mockStatic(AiSandboxSshClient.class)) {
            assertServiceException(() -> sandboxConfigService.testSandboxConfig(buildRemoteReqVO("pwd")), SANDBOX_CONFIG_RUNNER_DISABLED);
            sshClient.verifyNoInteractions();
        }
        // 已开启的远程 Runner：关闭服务开关后不可用，不改走本机
        assertEquals("服务未开启 Runner（远程执行）", sandboxConfigService.getSandboxConfigUnusableReason(new AiSandboxConfigDO()
                .setBackendType(AiSandboxBackendTypeEnum.RUNNER_REMOTE.getType()).setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setUserIds(ImmutableList.of(USER_ID)), USER_ID));
    }

    @Test
    public void testCreate_runnerRemote() {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);
        // 准备参数：混入 Docker 字段与另一种认证方式的私钥，均不保存
        AiSandboxConfigSaveReqVO reqVO = buildRemoteReqVO("secret-pwd").setIdleTimeoutSeconds(600).setReuseEnabled(true);
        reqVO.getBackendConfig().setHost(" 192.168.1.10 ").setHostKeyFingerprint(" " + FINGERPRINT + " ")
                .setPrivateKey("secret-key").setImage("alpine:3.20").setCpus(2D);

        // 调用
        Long id = sandboxConfigService.createSandboxConfig(reqVO);
        // 断言：只保存 SSH 字段，端口默认 22；不保存闲置回收、不开启复用
        AiSandboxConfigDO config = sandboxConfigMapper.selectById(id);
        AiSandboxConfigDO.BackendConfig backendConfig = config.getBackendConfig();
        assertEquals("192.168.1.10", backendConfig.getHost());
        assertEquals(22, backendConfig.getPort());
        assertEquals("ai", backendConfig.getUsername());
        assertEquals(FINGERPRINT, backendConfig.getHostKeyFingerprint());
        assertEquals("secret-pwd", backendConfig.getPassword());
        assertNull(backendConfig.getPrivateKey());
        assertNull(backendConfig.getImage());
        assertNull(backendConfig.getCpus());
        assertNull(config.getIdleTimeoutSeconds());
        assertFalse(config.getReuseEnabled());
        assertNull(sandboxConfigService.getSandboxConfigUnusableReason(config, USER_ID));
        // 断言：密码不进入 toString；转成响应后可供编辑时回显
        assertFalse(config.toString().contains("secret-pwd"), config.toString());
        assertFalse(reqVO.toString().contains("secret-pwd") || reqVO.toString().contains("secret-key"), reqVO.toString());
        AiSandboxConfigRespVO respVO = BeanUtils.toBean(config, AiSandboxConfigRespVO.class);
        assertEquals(FINGERPRINT, respVO.getBackendConfig().getHostKeyFingerprint());
        assertEquals("secret-pwd", respVO.getBackendConfig().getPassword());
        assertFalse(respVO.toString().contains("secret-pwd"), respVO.toString());
    }

    @Test
    public void testCreate_runnerRemoteCredentialRequired() {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);

        // 调用，并断言异常：新建时须填写当前认证方式的凭据
        assertServiceException(() -> sandboxConfigService.createSandboxConfig(buildRemoteReqVO(null)),
                SANDBOX_CONFIG_REMOTE_CREDENTIAL_REQUIRED, "登录密码");
        AiSandboxConfigSaveReqVO reqVO = buildRemoteReqVO("pwd");
        reqVO.getBackendConfig().setAuthType(AiSandboxSshAuthTypeEnum.PRIVATE_KEY.getType());
        assertServiceException(() -> sandboxConfigService.createSandboxConfig(reqVO),
                SANDBOX_CONFIG_REMOTE_CREDENTIAL_REQUIRED, "私钥");
        // 断言：未落库
        assertEquals(0L, sandboxConfigMapper.selectCount());
    }

    @Test
    public void testUpdate_runnerRemoteCredential() {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);
        Long id = sandboxConfigService.createSandboxConfig(buildRemoteReqVO("old-pwd"));

        // 调用，并断言异常：目的地未变也不沿用已保存的密码，须随表单提交
        assertServiceException(() -> sandboxConfigService.updateSandboxConfig(buildRemoteReqVO(null).setId(id).setName("renamed")),
                SANDBOX_CONFIG_REMOTE_CREDENTIAL_REQUIRED, "登录密码");
        // 断言：拒绝后保持原值
        AiSandboxConfigDO config = sandboxConfigMapper.selectById(id);
        assertEquals("old-pwd", config.getBackendConfig().getPassword());

        // 调用：换主机时按提交的密码保存
        AiSandboxConfigSaveReqVO changed = buildRemoteReqVO("new-pwd").setId(id);
        changed.getBackendConfig().setHost("10.0.0.2");
        sandboxConfigService.updateSandboxConfig(changed);
        // 断言
        config = sandboxConfigMapper.selectById(id);
        assertEquals("10.0.0.2", config.getBackendConfig().getHost());
        assertEquals("new-pwd", config.getBackendConfig().getPassword());

        // 调用：改为私钥认证，表单里残留的密码不保存
        AiSandboxConfigSaveReqVO reqVO = buildRemoteReqVO("new-pwd").setId(id);
        reqVO.getBackendConfig().setAuthType(AiSandboxSshAuthTypeEnum.PRIVATE_KEY.getType()).setPrivateKey("new-key");
        sandboxConfigService.updateSandboxConfig(reqVO);
        // 断言
        config = sandboxConfigMapper.selectById(id);
        assertEquals("new-key", config.getBackendConfig().getPrivateKey());
        assertNull(config.getBackendConfig().getPassword());
    }

    @Test
    public void testTestSandboxConfig_runnerRemote() {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);
        Long id = sandboxConfigService.createSandboxConfig(buildRemoteReqVO("old-pwd"));

        try (MockedStatic<AiSandboxSshClient> sshClient = mockStatic(AiSandboxSshClient.class)) {
            // 调用，并断言异常：带编号、密码留空时不按编号沿用已保存的密码，也不连接
            assertServiceException(() -> sandboxConfigService.testSandboxConfig(buildRemoteReqVO(null).setId(id)),
                    SANDBOX_CONFIG_REMOTE_CREDENTIAL_REQUIRED, "登录密码");
            sshClient.verifyNoInteractions();

            // 调用：用表单里的密码连接；不访问 Docker，探测目录随后删除
            sshClient.when(() -> AiSandboxSshClient.test(any())).thenReturn("Windows（PowerShell）");
            AiSandboxConfigTestRespVO respVO = sandboxConfigService.testSandboxConfig(buildRemoteReqVO("form-pwd").setId(id));
            // 断言：提示中带自动判断出的远端系统
            assertTrue(respVO.getSuccess(), respVO.getMessage());
            assertTrue(respVO.getMessage().contains("192.168.1.10:22（Windows（PowerShell））连接成功"), respVO.getMessage());
            sshClient.verify(() -> AiSandboxSshClient.test(argThat(backendConfig -> "form-pwd".equals(backendConfig.getPassword())
                    && "192.168.1.10".equals(backendConfig.getHost()) && backendConfig.getPort() == 22)));
            verifyNoInteractions(dockerClient);
            assertEquals(0, root.toFile().list().length);

            // 调用：连接失败时返回脱敏后的原因，不抛出
            sshClient.when(() -> AiSandboxSshClient.test(any())).thenThrow(new RuntimeException("认证失败"));
            respVO = sandboxConfigService.testSandboxConfig(buildRemoteReqVO("new-pwd"));
            // 断言
            assertFalse(respVO.getSuccess());
            assertEquals("远程主机连接失败：认证失败", respVO.getMessage());
            assertEquals(0, root.toFile().list().length);
        }
    }

    @Test
    public void testCreate_runner() {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);

        // 准备参数
        AiSandboxConfigSaveReqVO.BackendConfig backendConfig = buildBackendConfig("alpine:3.20");
        backendConfig.setNetworkEnabled(true);

        // 调用
        Long id = sandboxConfigService.createSandboxConfig(buildReqVO().setBackendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType())
                .setIdleTimeoutSeconds(null).setReuseEnabled(true).setBackendConfig(backendConfig));
        // 断言：Runner 只需要工作目录根；镜像、资源限制、闲置回收、复用这些 Docker 字段不保存
        AiSandboxConfigDO config = sandboxConfigMapper.selectById(id);
        assertEquals(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType(), config.getBackendType());
        assertNull(config.getIdleTimeoutSeconds());
        assertFalse(config.getReuseEnabled());
        assertNull(config.getBackendConfig());
        assertNull(sandboxConfigService.getSandboxConfigUnusableReason(config, USER_ID));

        // 调用，并断言异常：执行后端创建后不能修改
        assertServiceException(() -> sandboxConfigService.updateSandboxConfig(buildReqVO().setId(id)),
                SANDBOX_CONFIG_BACKEND_TYPE_LOCKED);

        // 准备参数：关闭 Runner
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", false);

        // 调用，并断言：已开启的配置下一次使用即不可用
        assertEquals("服务未开启 Runner（宿主机执行）", sandboxConfigService.getSandboxConfigUnusableReason(config, USER_ID));
    }

    @Test
    public void testTestSandboxConfig_runner() {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);

        // 调用：用实际的宿主机 Shell 在探测目录执行命令，不访问 Docker；探测目录随后删除
        AiSandboxConfigTestRespVO respVO = sandboxConfigService.testSandboxConfig(buildReqVO()
                .setBackendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType()).setBackendConfig(null));
        // 断言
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
        // 远程 Runner：主机、用户名、认证方式、主机指纹必填，密码由 Service 按认证方式校验；主机指纹须是 OpenSSH SHA256 格式
        assertDoesNotThrow(() -> ValidationUtils.validate(buildRemoteReqVO(null)));
        String remoteMessage = "远程 Runner 必须填写主机、用户名、认证方式与主机指纹";
        assertValidateFail(buildRemoteReqVO("pwd").setBackendConfig(null), remoteMessage);
        for (Consumer<AiSandboxConfigSaveReqVO.BackendConfig> change : ImmutableList.<Consumer<AiSandboxConfigSaveReqVO.BackendConfig>>of(
                backendConfig -> backendConfig.setHost(" "), backendConfig -> backendConfig.setUsername(null),
                backendConfig -> backendConfig.setAuthType(null), backendConfig -> backendConfig.setHostKeyFingerprint(null))) {
            AiSandboxConfigSaveReqVO reqVO = buildRemoteReqVO("pwd");
            change.accept(reqVO.getBackendConfig());
            assertValidateFail(reqVO, remoteMessage);
        }
        AiSandboxConfigSaveReqVO reqVO = buildRemoteReqVO("pwd");
        reqVO.getBackendConfig().setHostKeyFingerprint("MD5:16:27:ac:a5:76:28:2d:36:63:1b:56:4d:eb:df:a6:48");
        assertValidateFail(reqVO, "主机指纹必须是 OpenSSH 的 SHA256 指纹，如 SHA256:xxx");
        reqVO.getBackendConfig().setHostKeyFingerprint(FINGERPRINT).setAuthType("keyboard-interactive");
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(reqVO));
        reqVO.getBackendConfig().setAuthType(AiSandboxSshAuthTypeEnum.PASSWORD.getType()).setHost("evil host;rm");
        assertValidateFail(reqVO, "远程主机只能是主机名或 IP");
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
        // 断言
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

        // 调用，并断言异常：仍有未回收的容器时禁止删除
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
        // 断言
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
        for (Path workspaceRoot : ImmutableList.of(tempDir.getParent(), tempDir, root.resolve("1").resolve("99"), root.resolve("nested"))) {
            assertServiceException(() -> sandboxConfigService.createSandboxConfig(buildReqVO().setWorkspaceRoot(workspaceRoot.toString())),
                    SANDBOX_CONFIG_WORKSPACE_ROOT_OUT_OF_BASE, "工作目录根必须是 " + tempDir + " 下直属的目录");
        }
        // 未配置基准：fail closed，不允许保存
        ReflectionTestUtils.setField(sandboxConfigService, "workspaceBase", "");
        assertServiceException(() -> sandboxConfigService.createSandboxConfig(buildReqVO()),
                SANDBOX_CONFIG_WORKSPACE_ROOT_OUT_OF_BASE, "服务未配置沙箱工作目录基准（yudao.ai.sandbox.workspace-base）");
    }

    @Test
    public void testGetWorkspaceRootUnusableReason() throws Exception {
        assertNull(sandboxConfigService.getWorkspaceRootUnusableReason(root.toString()));
        // 不存在、指向基准外的符号链接：拒绝
        assertNotNull(sandboxConfigService.getWorkspaceRootUnusableReason(tempDir.resolve("none").toString()));
        Path outside = Files.createDirectories(tempDir.getParent().resolve("ai-outside-" + System.nanoTime()));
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

        // 调用，并断言：工作目录根是符号链接时不访问 Docker
        assertFalse(sandboxConfigService.testSandboxConfig(buildReqVO().setWorkspaceRoot(link.toString())).getSuccess());
        // 断言
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testTestSandboxConfig_rootMissing() {
        // 调用，并断言：工作目录根不存在时不访问 Docker
        assertFalse(sandboxConfigService.testSandboxConfig(buildReqVO().setWorkspaceRoot(tempDir.resolve("none").toString())).getSuccess());
        // 断言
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

    private AiSandboxConfigSaveReqVO buildRemoteReqVO(String password) {
        AiSandboxConfigSaveReqVO.BackendConfig backendConfig = new AiSandboxConfigSaveReqVO.BackendConfig();
        backendConfig.setHost("192.168.1.10").setUsername("ai").setAuthType(AiSandboxSshAuthTypeEnum.PASSWORD.getType())
                .setPassword(password).setHostKeyFingerprint(FINGERPRINT);
        return buildReqVO().setName("remote-" + System.nanoTime()).setBackendType(AiSandboxBackendTypeEnum.RUNNER_REMOTE.getType())
                .setBackendConfig(backendConfig);
    }

    private AiSandboxInstanceDO insertInstance(Long sandboxConfigId, Integer status) {
        AiSandboxInstanceDO instance = new AiSandboxInstanceDO().setSandboxConfigId(sandboxConfigId).setStatus(status)
                .setContainerId("cid").setWorkspacePath(tempDir.resolve("1").toString()).setLastActiveTime(LocalDateTime.now());
        sandboxInstanceMapper.insert(instance);
        return instance;
    }

}
