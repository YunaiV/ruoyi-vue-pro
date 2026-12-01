package cn.iocoder.yudao.module.ai1.service.sandbox;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config.AiSandboxConfigSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config.AiSandboxConfigTestRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxInstanceDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.sandbox.AiSandboxConfigMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.sandbox.AiSandboxInstanceMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxInstanceStatusEnum;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai1.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.sandbox.AiSandboxToolProvider;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 沙箱的真实 Docker 集成测试：默认跳过，需要本机 Docker 与镜像，按需开启
 *
 * <pre>
 * mvn test -Dtest=AiSandboxDockerIntegrationTest -Dai1.sandbox.docker-it=true \
 *     [-Dai1.sandbox.docker-it.image=alpine:3.22] [-Dai1.sandbox.docker-it.root=/绝对路径（Docker 可挂载）]
 * </pre>
 *
 * 覆盖：首次初始化与容器加固参数、只提供容器内 Shell（宿主侧 canary 不可达）、Shell 在 /workspace 读写并与宿主目录一致、
 * 外网默认禁止、释放时结束后台进程、
 * 闲置回收只删容器、在原实例上重建并挂回原目录、已删除会话的目录清理、配置测试；
 * 复用开启时两个会话共用容器、各用子目录，释放只结束本会话的后台命令；复用关闭时两个会话使用不同容器
 *
 * @author 芋道源码
 */
@EnabledIfSystemProperty(named = "ai1.sandbox.docker-it", matches = "true")
@Import({AiSandboxInstanceServiceImpl.class, AiSandboxConfigServiceImpl.class, AiSandboxDockerClient.class,
        AiSandboxToolProvider.class})
public class AiSandboxDockerIntegrationTest extends BaseDbUnitTest {

    private static final Long TENANT_ID = 1L;
    private static final Long USER_ID = 100L;

    @Resource
    private AiSandboxInstanceServiceImpl sandboxInstanceService;
    @Resource
    private AiSandboxConfigServiceImpl sandboxConfigService;
    @Resource
    private AiSandboxDockerClient dockerClient;
    @Resource
    private AiSandboxToolProvider sandboxToolProvider;

    @Resource
    private AiSandboxConfigMapper sandboxConfigMapper;
    @Resource
    private AiSandboxInstanceMapper sandboxInstanceMapper;
    @Resource
    private AiSessionMapper sessionMapper;

    @MockitoBean
    private AiAgentService agentService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private RedissonClient redissonClient;
    @MockitoBean
    private TransactionTemplate transactionTemplate;

    private String image;
    private Path root;
    /**
     * 本用例创建的实例：实例编号 → 实例目录，兜底按标签删除容器
     */
    private final Map<Long, Path> instances = new java.util.LinkedHashMap<>();

    @BeforeEach
    @SuppressWarnings("unchecked")
    public void setUp() throws IOException {
        TenantContextHolder.setTenantId(TENANT_ID);
        image = System.getProperty("ai1.sandbox.docker-it.image", "alpine:3.22");
        // 工作目录根须位于 Docker 可挂载的路径（Docker Desktop 默认共享 /Users），默认放在模块 target 下
        root = Paths.get(System.getProperty("ai1.sandbox.docker-it.root", "target/ai1-sandbox-docker-it"))
                .toAbsolutePath().normalize().resolve(String.valueOf(System.currentTimeMillis()));
        Files.createDirectories(root);
        // 部署基准：工作目录根是它下面直属的目录
        ReflectionTestUtils.setField(sandboxConfigService, "workspaceBase", root.getParent().toString());
        when(transactionTemplate.execute(any())).thenAnswer(invocation ->
                ((TransactionCallback<Object>) invocation.getArgument(0)).doInTransaction(
                        mock(org.springframework.transaction.TransactionStatus.class)));
        RLock lock = mock(RLock.class);
        when(redissonClient.getLock(anyString())).thenReturn(lock);
    }

    @AfterEach
    public void tearDown() throws IOException {
        // 兜底：按标签删除本用例创建的容器
        for (Map.Entry<Long, Path> entry : instances.entrySet()) {
            for (String containerId : dockerClient.listContainerIds(TENANT_ID, entry.getKey(), entry.getValue())) {
                dockerClient.removeContainer(containerId);
            }
        }
        TenantContextHolder.clear();
        deleteRecursively(root);
    }

    @Test
    public void testLifecycle() throws Exception {
        AiSandboxConfigDO config = insertConfig();
        AiSessionDO session = new AiSessionDO().setAgentId(1L).setUserId(USER_ID).setTitle("docker-it");
        sessionMapper.insert(session);
        AiAgentDO agent = new AiAgentDO().setId(1L).setSandboxConfigId(config.getId());

        // 1. 首次执行：初始化实例与容器
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, agent);
        instances.put(runtime.getInstanceId(), runtime.getWorkspacePath());
        assertEquals(Boolean.TRUE, dockerClient.isContainerRunning(runtime.getContainerId()));
        assertEquals(root.resolve("1").resolve(String.valueOf(runtime.getInstanceId())), runtime.getWorkspacePath());
        assertEquals(Collections.singletonList(runtime.getContainerId()),
                dockerClient.listContainerIds(TENANT_ID, runtime.getInstanceId(), runtime.getWorkspacePath()));
        // 1.0 同一 Docker daemon 上其它库（实例编号相同、目录不同）的容器不会被当作本实例的残留
        assertTrue(dockerClient.listContainerIds(TENANT_ID, runtime.getInstanceId(), root.resolve("other-db")).isEmpty());
        // 1.1 加固参数
        String inspect = docker("inspect", "-f", "{{.Config.User}}|{{.HostConfig.CapDrop}}|{{.HostConfig.NetworkMode}}|"
                + "{{.HostConfig.SecurityOpt}}|{{.HostConfig.PidsLimit}}|{{.HostConfig.Memory}}|{{.HostConfig.NanoCpus}}|"
                + "{{range .Mounts}}{{.Source}}->{{.Destination}}{{end}}", runtime.getContainerId());
        System.out.println("[docker-it] inspect: " + inspect);
        assertFalse(inspect.startsWith("0:") || inspect.startsWith("root"), inspect);
        assertTrue(inspect.contains("[ALL]"), inspect);
        assertTrue(inspect.contains("|none|"), inspect);
        assertTrue(inspect.contains("no-new-privileges"), inspect);
        assertTrue(inspect.contains("|256|" + 1024L * 1024 * 1024 + "|1000000000|"), inspect);
        assertTrue(inspect.endsWith("->/workspace"), inspect);

        // 2. 工具：只有容器内执行的 Shell，文件读写也经 Shell 完成，写入落到宿主的实例目录
        Map<String, ToolCallback> tools = getTools(runtime);
        assertEquals(java.util.Set.of("Bash", "BashOutput", "KillShell"), tools.keySet());
        String shell = call(tools.get("Bash"), Map.of("command",
                "id -u; pwd; echo from-shell > /workspace/a.txt; grep CapEff /proc/self/status"));
        System.out.println("[docker-it] shell: " + shell);
        assertTrue(shell.contains("/workspace"), shell);
        assertFalse(Pattern.compile("(?m)^0$").matcher(shell).find(), shell);
        assertTrue(shell.contains("0000000000000000"), shell);
        assertEquals("from-shell", Files.readString(runtime.getWorkspacePath().resolve("a.txt")).trim());
        String read = call(tools.get("Bash"), Map.of("command", "cat a.txt"));
        assertTrue(read.contains("from-shell"), read);
        assertFalse(read.contains(root.toString()), read);
        call(tools.get("Bash"), Map.of("command", "mkdir -p sub && printf 'from-bash' > sub/b.txt && cp sub/b.txt b.txt && ls -l b.txt"));
        assertEquals("from-bash", Files.readString(runtime.getWorkspacePath().resolve("b.txt")));
        String cat = call(tools.get("Bash"), Map.of("command", "cat /workspace/b.txt; grep -rl from-bash /workspace"));
        assertTrue(cat.contains("from-bash") && cat.contains("/workspace/sub/b.txt"), cat);
        // 2.0 canary：宿主上实例目录之外的临时文件，经容器内的符号链接也读不到（宿主 JVM 侧不再有会跟随链接的文件工具）
        Path canary = Files.writeString(root.getParent().resolve("ai1-canary-" + System.nanoTime() + ".txt"), "ai1-canary-secret");
        try {
            String leak = call(tools.get("Bash"), Map.of("command", "ln -s " + canary + " /workspace/leak.txt; cat /workspace/leak.txt; echo EXIT=$?"));
            System.out.println("[docker-it] canary: " + leak.replace('\n', ';'));
            assertFalse(leak.contains("ai1-canary-secret"), leak);
            assertTrue(Files.isSymbolicLink(runtime.getWorkspacePath().resolve("leak.txt")));
            assertEquals("ai1-canary-secret", Files.readString(canary));
        } finally {
            Files.deleteIfExists(canary);
        }
        // 2.1 外网默认禁止
        String network = tools.get("Bash").call(JsonUtils.toJsonString(Map.of("command",
                "wget -q -T 3 -O- http://1.1.1.1 >/dev/null 2>&1 && echo NET_OK || echo NET_BLOCKED")));
        assertTrue(network.contains("NET_BLOCKED"), network);
        // 2.2 只挂载本会话目录：宿主上相邻目录的文件在容器内不可见
        Files.writeString(root.resolve("1").resolve("ai1-secret-marker.txt"), "secret");
        String find = call(tools.get("Bash"), Map.of("command",
                "find / -name ai1-secret-marker.txt 2>/dev/null | wc -l"));
        assertTrue(Pattern.compile("(?m)^\\s*0\\s*$").matcher(find).find(), find);

        // 3. 释放：结束本次执行启动的后台进程，容器保留
        tools.get("Bash").call(JsonUtils.toJsonString(Map.of("command", "sleep 600", "runInBackground", true)));
        assertTrue(waitUntil(() -> docker("exec", runtime.getContainerId(), "ps", "-o", "args").contains("sleep 600")));
        sandboxInstanceService.finishSandboxExecution(runtime);
        assertFalse(docker("exec", runtime.getContainerId(), "ps", "-o", "args").contains("sleep 600"));
        assertEquals(Boolean.TRUE, dockerClient.isContainerRunning(runtime.getContainerId()));

        // 4. 闲置回收：只删容器，实例行与目录保留
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(runtime.getInstanceId())
                .setLastActiveTime(LocalDateTime.now().minusSeconds(1300).withNano(0)));
        assertEquals(1, sandboxInstanceService.recycleIdleSandboxInstances());
        assertEquals(Boolean.FALSE, dockerClient.isContainerRunning(runtime.getContainerId()));
        AiSandboxInstanceDO recycled = sandboxInstanceMapper.selectById(runtime.getInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), recycled.getStatus());
        assertNull(recycled.getContainerId());
        assertTrue(Files.exists(runtime.getWorkspacePath().resolve("a.txt")));

        // 5. 下一次执行：在原实例上重建，挂回原目录
        AiSandboxRuntimeBO rebuilt = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), agent);
        assertEquals(runtime.getInstanceId(), rebuilt.getInstanceId());
        assertNotEquals(runtime.getContainerId(), rebuilt.getContainerId());
        String again = getTools(rebuilt).get("Bash").call(JsonUtils.toJsonString(Map.of("command", "cat /workspace/a.txt /workspace/b.txt")));
        assertTrue(again.contains("from-shell") && again.contains("from-bash"), again);
        sandboxInstanceService.finishSandboxExecution(rebuilt);

        // 5.1 容器被手工删除：下一次执行确认不存在后，在原实例上重建
        docker("rm", "-f", rebuilt.getContainerId());
        assertEquals(Boolean.FALSE, dockerClient.isContainerRunning(rebuilt.getContainerId()));
        AiSandboxRuntimeBO restored = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), agent);
        assertEquals(runtime.getInstanceId(), restored.getInstanceId());
        assertEquals(Boolean.TRUE, dockerClient.isContainerRunning(restored.getContainerId()));
        sandboxInstanceService.finishSandboxExecution(restored);

        // 6. 会话删除后：回收容器并删除目录
        sessionMapper.deleteById(session.getId());
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaces());
        assertEquals(Boolean.FALSE, dockerClient.isContainerRunning(restored.getContainerId()));
        assertFalse(Files.exists(restored.getWorkspacePath()));
        assertNull(sandboxInstanceMapper.selectById(restored.getInstanceId()).getWorkspacePath());
    }

    @Test
    public void testReuseEnabled() throws Exception {
        AiSandboxConfigDO config = insertConfig(true);
        AiAgentDO agent = new AiAgentDO().setId(1L).setSandboxConfigId(config.getId());
        AiSessionDO session1 = insertSession();
        AiSessionDO session2 = insertSession();

        // 1. 两个会话共用一个实例与容器，各用自己的子目录
        AiSandboxRuntimeBO runtime1 = sandboxInstanceService.ensureSandboxInitialized(session1, agent);
        instances.put(runtime1.getInstanceId(), runtime1.getWorkspacePath());
        AiSandboxRuntimeBO runtime2 = sandboxInstanceService.ensureSandboxInitialized(session2, agent);
        System.out.println("[docker-it] reuse: instance=" + runtime1.getInstanceId() + "/" + runtime2.getInstanceId()
                + " container=" + runtime1.getContainerId() + "/" + runtime2.getContainerId()
                + " cwd=" + runtime1.getContainerWorkingDirectory() + "/" + runtime2.getContainerWorkingDirectory());
        assertEquals(runtime1.getInstanceId(), runtime2.getInstanceId());
        assertEquals(runtime1.getContainerId(), runtime2.getContainerId());
        assertEquals(root.resolve("1").resolve("shared").resolve(String.valueOf(runtime1.getInstanceId())), runtime1.getWorkspacePath());
        Map<String, ToolCallback> tools1 = getTools(runtime1);
        Map<String, ToolCallback> tools2 = getTools(runtime2);
        String pwd1 = call(tools1.get("Bash"), Map.of("command", "pwd; echo from-s1 > mine.txt"));
        String pwd2 = call(tools2.get("Bash"), Map.of("command", "pwd; echo from-s2 > mine.txt"));
        assertTrue(pwd1.contains("/workspace/" + session1.getId()), pwd1);
        assertTrue(pwd2.contains("/workspace/" + session2.getId()), pwd2);
        assertEquals("from-s1", Files.readString(runtime1.getSessionWorkspacePath().resolve("mine.txt")).trim());
        assertEquals("from-s2", Files.readString(runtime2.getSessionWorkspacePath().resolve("mine.txt")).trim());
        // 1.1 只有 Shell；共用容器，能看到兄弟会话的目录（不宣称会话间隔离）
        assertEquals(java.util.Set.of("Bash", "BashOutput", "KillShell"), tools2.keySet());
        String shellCat = call(tools2.get("Bash"), Map.of("command", "cat /workspace/" + session1.getId() + "/mine.txt"));
        System.out.println("[docker-it] shared shell cat sibling: " + shellCat);
        assertTrue(shellCat.contains("from-s1"), shellCat);

        // 2. 释放会话 1：只结束会话 1 的后台命令，会话 2 的后台命令与容器保留
        tools1.get("Bash").call(JsonUtils.toJsonString(Map.of("command", "sleep 601", "runInBackground", true)));
        tools2.get("Bash").call(JsonUtils.toJsonString(Map.of("command", "sleep 602", "runInBackground", true)));
        String containerId = runtime1.getContainerId();
        assertTrue(waitUntil(() -> {
            String ps = docker("exec", containerId, "ps", "-o", "args");
            return ps.contains("sleep 601") && ps.contains("sleep 602");
        }));
        sandboxInstanceService.finishSandboxExecution(runtime1);
        assertTrue(waitUntil(() -> !docker("exec", containerId, "ps", "-o", "args").contains("sleep 601")));
        String ps = docker("exec", containerId, "ps", "-o", "args");
        System.out.println("[docker-it] after release session1: " + ps.replace('\n', ';'));
        assertTrue(ps.contains("sleep 602"), ps);
        sandboxInstanceService.finishSandboxExecution(runtime2);
        assertTrue(waitUntil(() -> !docker("exec", containerId, "ps", "-o", "args").contains("sleep 602")));
        assertEquals(Boolean.TRUE, dockerClient.isContainerRunning(containerId));

        // 3. 删除会话 1：只删它的子目录，容器保留；删除会话 2 后无引用，回收容器、删除实例目录
        sessionMapper.deleteById(session1.getId());
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaces());
        assertFalse(Files.exists(runtime1.getSessionWorkspacePath()));
        assertTrue(Files.exists(runtime2.getSessionWorkspacePath().resolve("mine.txt")));
        assertEquals(Boolean.TRUE, dockerClient.isContainerRunning(containerId));
        sessionMapper.deleteById(session2.getId());
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaces());
        assertEquals(Boolean.FALSE, dockerClient.isContainerRunning(containerId));
        assertFalse(Files.exists(runtime1.getWorkspacePath()));
    }

    @Test
    public void testReuseDisabled() throws Exception {
        AiSandboxConfigDO config = insertConfig(false);
        AiAgentDO agent = new AiAgentDO().setId(1L).setSandboxConfigId(config.getId());

        // 调用：同一用户、同一 Agent 的两个会话
        AiSandboxRuntimeBO runtime1 = sandboxInstanceService.ensureSandboxInitialized(insertSession(), agent);
        instances.put(runtime1.getInstanceId(), runtime1.getWorkspacePath());
        AiSandboxRuntimeBO runtime2 = sandboxInstanceService.ensureSandboxInitialized(insertSession(), agent);
        instances.put(runtime2.getInstanceId(), runtime2.getWorkspacePath());
        System.out.println("[docker-it] no-reuse: instance=" + runtime1.getInstanceId() + "/" + runtime2.getInstanceId()
                + " container=" + runtime1.getContainerId() + "/" + runtime2.getContainerId());
        // 断言：不同实例、不同容器，各自挂载自己的 /workspace
        assertNotEquals(runtime1.getInstanceId(), runtime2.getInstanceId());
        assertNotEquals(runtime1.getContainerId(), runtime2.getContainerId());
        assertEquals(Boolean.TRUE, dockerClient.isContainerRunning(runtime1.getContainerId()));
        assertEquals(Boolean.TRUE, dockerClient.isContainerRunning(runtime2.getContainerId()));
        call(getTools(runtime1).get("Bash"), Map.of("command", "echo from-1 > /workspace/a.txt"));
        String other = call(getTools(runtime2).get("Bash"), Map.of("command", "pwd; ls /workspace"));
        assertTrue(other.contains("/workspace"), other);
        assertFalse(other.contains("a.txt"), other);
        sandboxInstanceService.finishSandboxExecution(runtime1);
        sandboxInstanceService.finishSandboxExecution(runtime2);
    }

    @Test
    public void testTestSandboxConfig() {
        AiSandboxConfigSaveReqVO reqVO = new AiSandboxConfigSaveReqVO();
        reqVO.setName("docker-it");
        reqVO.setBackendType(AiSandboxBackendTypeEnum.DOCKER.getType());
        reqVO.setImage(image);
        reqVO.setWorkspaceRoot(root.toString());
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用：临时容器写入并读回，探测目录随后删除
        AiSandboxConfigTestRespVO result = sandboxConfigService.testSandboxConfig(reqVO);
        System.out.println("[docker-it] test: " + JsonUtils.toJsonString(result));
        assertTrue(result.getSuccess(), result.getMessage());
        assertNotNull(result.getDockerVersion());
        try (Stream<Path> paths = Files.list(root)) {
            assertEquals(0, paths.count());
        } catch (IOException e) {
            fail(e);
        }

        // 调用：镜像不存在时如实失败
        reqVO.setImage("ai1-sandbox-not-exists:latest");
        assertFalse(sandboxConfigService.testSandboxConfig(reqVO).getSuccess());
    }

    private AiSandboxConfigDO insertConfig() {
        return insertConfig(false);
    }

    private AiSandboxConfigDO insertConfig(boolean reuseEnabled) {
        AiSandboxConfigDO config = new AiSandboxConfigDO().setName("docker-it-" + System.nanoTime()).setReuseEnabled(reuseEnabled)
                .setBackendType(AiSandboxBackendTypeEnum.DOCKER.getType()).setImage(image)
                .setBackendConfig(new AiSandboxConfigDO.BackendConfig()).setWorkspaceRoot(root.toString())
                .setIdleTimeoutSeconds(AiSandboxConfigServiceImpl.DEFAULT_IDLE_TIMEOUT_SECONDS)
                .setUserIds(Collections.singletonList(USER_ID)).setStatus(CommonStatusEnum.ENABLE.getStatus());
        sandboxConfigMapper.insert(config);
        return config;
    }

    private AiSessionDO insertSession() {
        AiSessionDO session = new AiSessionDO().setAgentId(1L).setUserId(USER_ID).setTitle("docker-it");
        sessionMapper.insert(session);
        return session;
    }

    private Map<String, ToolCallback> getTools(AiSandboxRuntimeBO runtime) {
        AiToolContext context = AiToolContext.builder().tenantId(TENANT_ID).userId(USER_ID).sandbox(runtime).build();
        return convertMap(sandboxToolProvider.getToolCallbacks(context), callback -> callback.getToolDefinition().name());
    }

    /**
     * 调用工具：结果是 JSON 字符串时解出文本
     */
    private static String call(ToolCallback tool, Map<String, Object> input) {
        String result = tool.call(JsonUtils.toJsonString(input));
        return result.startsWith("\"") ? JsonUtils.parseObject(result, String.class) : result;
    }

    /**
     * 轮询等待条件成立：后台命令异步启动
     */
    private static boolean waitUntil(java.util.concurrent.Callable<Boolean> condition) throws Exception {
        for (int i = 0; i < 50; i++) {
            if (Boolean.TRUE.equals(condition.call())) {
                return true;
            }
            Thread.sleep(100);
        }
        return false;
    }

    private static String docker(String... args) throws Exception {
        List<String> argv = new ArrayList<>();
        argv.add(AiSandboxDockerClient.DOCKER_COMMAND);
        Collections.addAll(argv, args);
        Process process = new ProcessBuilder(argv).redirectErrorStream(true).start();
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        return new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (path == null || !Files.exists(path)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(path)) {
            for (Path item : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(item);
            }
        }
    }

}
