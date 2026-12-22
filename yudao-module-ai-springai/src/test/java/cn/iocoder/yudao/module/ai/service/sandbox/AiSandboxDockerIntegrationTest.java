package cn.iocoder.yudao.module.ai.service.sandbox;

import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.config.AiSandboxConfigSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.config.AiSandboxConfigTestRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxInstanceDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillFileDO;
import cn.iocoder.yudao.module.ai.dal.mysql.sandbox.AiSandboxConfigMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.sandbox.AiSandboxInstanceMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxInstanceStatusEnum;
import cn.iocoder.yudao.module.ai.enums.skill.AiSkillFileTypeEnum;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai.service.skill.AiSkillFileService;
import cn.iocoder.yudao.module.ai.service.skill.AiSkillService;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.tool.sandbox.AiSandboxToolProvider;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.transaction.TransactionStatus;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 沙箱的真实 Docker 集成测试：默认跳过，需要本机 Docker 与镜像，按需开启
 *
 * <pre>
 * mvn test -Dtest=AiSandboxDockerIntegrationTest -Dai.sandbox.docker-it=true \
 *     [-Dai.sandbox.docker-it.image=alpine:3.22] [-Dai.sandbox.docker-it.root=/绝对路径（Docker 可挂载）]
 * </pre>
 *
 * 覆盖：首次初始化与容器加固参数、Shell 与容器内执行的 Read、Write、Edit（宿主侧 canary 不可达）、在 /workspace 读写并与宿主目录一致、
 * 技能快照只读挂载到 /skills、Bash 运行授权技能的脚本并用 Read 取回产物、技能变化与撤权后旧快照不可见、
 * 外网默认禁止、释放时结束后台进程、
 * 闲置回收只删容器、在原实例上重建并挂回原目录、已删除会话的目录清理、配置测试；
 * 复用开启时两个会话共用容器、各用子目录，释放只结束本会话的后台命令；复用关闭时两个会话使用不同容器
 *
 * @author 芋道源码
 */
@EnabledIfSystemProperty(named = "ai.sandbox.docker-it", matches = "true")
@Import({AiSandboxInstanceServiceImpl.class, AiSandboxConfigServiceImpl.class, AiSandboxDockerClient.class,
        AiSandboxToolProvider.class, AiSandboxSkillSnapshotManager.class})
public class AiSandboxDockerIntegrationTest extends BaseDbUnitTest {

    private static final Long TENANT_ID = 1L;
    private static final Long USER_ID = 100L;
    private static final Set<String> TOOL_NAMES = ImmutableSet.of("Bash", "BashOutput", "KillShell", "Read", "Write", "Edit");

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
    @MockitoBean
    private AiSkillService skillService;
    @MockitoBean
    private AiSkillFileService skillFileService;

    private String image;
    private Path root;
    /**
     * 本用例创建的实例：实例编号 → 实例目录，兜底按标签删除容器
     */
    private final Map<Long, Path> instances = new LinkedHashMap<>();

    @BeforeEach
    @SuppressWarnings("unchecked")
    public void setUp() throws Exception {
        TenantContextHolder.setTenantId(TENANT_ID);
        image = System.getProperty("ai.sandbox.docker-it.image", "alpine:3.22");
        // 工作目录根须位于 Docker 可挂载的路径（Docker Desktop 默认共享 /Users），默认放在模块 target 下
        root = Paths.get(System.getProperty("ai.sandbox.docker-it.root", "target/ai-sandbox-docker-it"))
                .toAbsolutePath().normalize().resolve(String.valueOf(System.currentTimeMillis()));
        Files.createDirectories(root);
        // 部署基准：工作目录根是它下面直属的目录
        ReflectionTestUtils.setField(sandboxConfigService, "workspaceBase", root.getParent().toString());
        when(transactionTemplate.execute(any())).thenAnswer(invocation ->
                ((TransactionCallback<Object>) invocation.getArgument(0)).doInTransaction(
                        mock(TransactionStatus.class)));
        // 执行锁：未持有；共享实例的技能同步锁：加锁成功
        RLock lock = mock(RLock.class);
        when(lock.tryLock(anyLong(), any(TimeUnit.class))).thenReturn(true);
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
        assertTrue(inspect.contains("->/workspace"), inspect);
        assertTrue(inspect.contains("->/skills"), inspect);

        // 2. 工具：容器内执行的 Shell 与文件工具，写入落到宿主的实例目录
        Map<String, ToolCallback> tools = getTools(runtime);
        assertEquals(TOOL_NAMES, tools.keySet());
        String shell = call(tools.get("Bash"), ImmutableMap.of("command",
                "id -u; pwd; echo from-shell > /workspace/a.txt; grep CapEff /proc/self/status"));
        System.out.println("[docker-it] shell: " + shell);
        assertTrue(shell.contains("/workspace"), shell);
        assertFalse(Pattern.compile("(?m)^0$").matcher(shell).find(), shell);
        assertTrue(shell.contains("0000000000000000"), shell);
        assertEquals("from-shell", new String(Files.readAllBytes(runtime.getWorkspacePath().resolve("a.txt")), StandardCharsets.UTF_8).trim());
        String read = call(tools.get("Bash"), ImmutableMap.of("command", "cat a.txt"));
        assertTrue(read.contains("from-shell"), read);
        assertFalse(read.contains(root.toString()), read);
        call(tools.get("Bash"), ImmutableMap.of("command", "mkdir -p sub && printf 'from-bash' > sub/b.txt && cp sub/b.txt b.txt && ls -l b.txt"));
        assertEquals("from-bash", new String(Files.readAllBytes(runtime.getWorkspacePath().resolve("b.txt")), StandardCharsets.UTF_8));
        String cat = call(tools.get("Bash"), ImmutableMap.of("command", "cat /workspace/b.txt; grep -rl from-bash /workspace"));
        assertTrue(cat.contains("from-bash") && cat.contains("/workspace/sub/b.txt"), cat);
        // 2.0 canary：宿主上实例目录之外的临时文件，经容器内的符号链接也读不到（宿主 JVM 侧不再有会跟随链接的文件工具）
        Path canary = Files.write(root.getParent().resolve("ai-canary-" + System.nanoTime() + ".txt"), "ai-canary-secret".getBytes(StandardCharsets.UTF_8));
        try {
            String leak = call(tools.get("Bash"), ImmutableMap.of("command", "ln -s " + canary + " /workspace/leak.txt; cat /workspace/leak.txt; echo EXIT=$?"));
            System.out.println("[docker-it] canary: " + leak.replace('\n', ';'));
            assertFalse(leak.contains("ai-canary-secret"), leak);
            assertTrue(Files.isSymbolicLink(runtime.getWorkspacePath().resolve("leak.txt")));
            assertEquals("ai-canary-secret", new String(Files.readAllBytes(canary), StandardCharsets.UTF_8));
        } finally {
            Files.deleteIfExists(canary);
        }
        // 2.1 外网默认禁止
        String network = tools.get("Bash").call(JsonUtils.toJsonString(ImmutableMap.of("command",
                "wget -q -T 3 -O- http://1.1.1.1 >/dev/null 2>&1 && echo NET_OK || echo NET_BLOCKED")));
        assertTrue(network.contains("NET_BLOCKED"), network);
        // 2.2 只挂载本会话目录：宿主上相邻目录的文件在容器内不可见
        Files.write(root.resolve("1").resolve("ai-secret-marker.txt"), "secret".getBytes(StandardCharsets.UTF_8));
        String find = call(tools.get("Bash"), ImmutableMap.of("command",
                "find / -name ai-secret-marker.txt 2>/dev/null | wc -l"));
        assertTrue(Pattern.compile("(?m)^\\s*0\\s*$").matcher(find).find(), find);

        // 3. 释放：结束本次执行启动的后台进程，容器保留
        tools.get("Bash").call(JsonUtils.toJsonString(ImmutableMap.of("command", "sleep 600", "runInBackground", true)));
        assertTrue(waitUntil(() -> docker("exec", runtime.getContainerId(), "ps", "-o", "args").contains("sleep 600")));
        sandboxInstanceService.finishSandboxExecution(runtime);
        assertFalse(docker("exec", runtime.getContainerId(), "ps", "-o", "args").contains("sleep 600"));
        assertEquals(Boolean.TRUE, dockerClient.isContainerRunning(runtime.getContainerId()));

        // 4. 闲置回收：只删容器，实例行与目录保留
        sandboxInstanceMapper.updateById(new AiSandboxInstanceDO().setId(runtime.getInstanceId())
                .setLastActiveTime(LocalDateTime.now().minusSeconds(1300).withNano(0)));
        assertEquals(1, sandboxInstanceService.recycleIdleSandboxInstanceList());
        assertEquals(Boolean.FALSE, dockerClient.isContainerRunning(runtime.getContainerId()));
        AiSandboxInstanceDO recycled = sandboxInstanceMapper.selectById(runtime.getInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), recycled.getStatus());
        assertNull(recycled.getContainerId());
        assertTrue(Files.exists(runtime.getWorkspacePath().resolve("a.txt")));

        // 5. 下一次执行：在原实例上重建，挂回原目录
        AiSandboxRuntimeBO rebuilt = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), agent);
        assertEquals(runtime.getInstanceId(), rebuilt.getInstanceId());
        assertNotEquals(runtime.getContainerId(), rebuilt.getContainerId());
        String again = getTools(rebuilt).get("Bash").call(JsonUtils.toJsonString(ImmutableMap.of("command", "cat /workspace/a.txt /workspace/b.txt")));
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
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        assertEquals(Boolean.FALSE, dockerClient.isContainerRunning(restored.getContainerId()));
        assertFalse(Files.exists(restored.getWorkspacePath()));
        assertNull(sandboxInstanceMapper.selectById(restored.getInstanceId()).getWorkspacePath());
    }

    @Test
    public void testFileToolsAndSkillScript() throws Exception {
        AiSandboxConfigDO config = insertConfig();
        AiSessionDO session = insertSession();
        AiAgentDO agent = new AiAgentDO().setId(1L).setSandboxConfigId(config.getId()).setSkillEnabled(true).setSkillIds(ImmutableList.of(1L));
        mockSkill("#!/bin/sh\nmkdir -p \"$(dirname \"$2\")\" && printf 'artifact:%s:v1' \"$1\" > \"$2\"\n");

        // 1. 首次执行：技能快照只读挂载到 /skills
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, agent);
        instances.put(runtime.getInstanceId(), runtime.getWorkspacePath());
        String skillsPath = runtime.getSkillSnapshot().getPath();
        System.out.println("[docker-it] skills: " + skillsPath + " host=" + runtime.getSkillSnapshot().getHostPath());
        assertTrue(skillsPath.startsWith("/skills/" + session.getId() + "/"), skillsPath);
        Map<String, ToolCallback> tools = getTools(runtime);
        assertEquals(TOOL_NAMES, tools.keySet());

        // 2. Read：读取技能说明（容器内执行）
        String skillMd = call(tools.get("Read"), ImmutableMap.of("file_path", skillsPath + "/demo/SKILL.md"));
        assertTrue(skillMd.contains("description: 生成产物"), skillMd);
        // 3. Bash：直接运行授权技能的脚本，产物写到工作目录
        String run = call(tools.get("Bash"), ImmutableMap.of("command", skillsPath + "/demo/scripts/gen.sh 你好 out/result.txt && echo RUN_OK"));
        System.out.println("[docker-it] skill run: " + run.replace('\n', ';'));
        assertTrue(run.contains("RUN_OK"), run);
        // 4. Read：取回产物；宿主目录中是同样的字节
        String artifact = call(tools.get("Read"), ImmutableMap.of("file_path", "out/result.txt"));
        assertTrue(artifact.contains("artifact:你好:v1"), artifact);
        assertEquals("artifact:你好:v1", new String(Files.readAllBytes(runtime.getWorkspacePath().resolve("out/result.txt")), StandardCharsets.UTF_8));

        // 5. Write、Edit：只写工作目录，UTF-8 原样；技能目录只读（工具与 Bash 都写不进去）
        String content = "第一行\n$(id) `id` 'quote\"\n";
        assertTrue(call(tools.get("Write"), ImmutableMap.of("file_path", "w/a.txt", "content", content)).startsWith("已写入 /workspace/w/a.txt"));
        assertEquals(content, new String(Files.readAllBytes(runtime.getWorkspacePath().resolve("w/a.txt")), StandardCharsets.UTF_8));
        // 多级不存在的上级目录：逐级创建
        assertTrue(call(tools.get("Write"), ImmutableMap.of("file_path", "w/x/y/b.txt", "content", "b")).startsWith("已写入"));
        assertEquals("b", new String(Files.readAllBytes(runtime.getWorkspacePath().resolve("w/x/y/b.txt")), StandardCharsets.UTF_8));
        assertTrue(call(tools.get("Edit"), ImmutableMap.of("file_path", "w/a.txt", "old_string", "第一行", "new_string", "first"))
                .startsWith("已编辑"));
        assertTrue(new String(Files.readAllBytes(runtime.getWorkspacePath().resolve("w/a.txt")), StandardCharsets.UTF_8).startsWith("first\n$(id)"));
        assertTrue(call(tools.get("Write"), ImmutableMap.of("file_path", skillsPath + "/demo/x.txt", "content", "x")).startsWith("Error:"));
        String touch = call(tools.get("Bash"), ImmutableMap.of("command", "touch " + skillsPath + "/demo/x.txt; echo EXIT=$?"));
        assertFalse(touch.contains("EXIT=0"), touch);
        // 5.1 二进制文件不用 Read 读取
        call(tools.get("Bash"), ImmutableMap.of("command", "printf 'a\\000b' > bin.dat"));
        assertTrue(call(tools.get("Read"), ImmutableMap.of("file_path", "bin.dat")).contains("不是 UTF-8 文本"));

        // 6. 符号链接：容器内指向工作目录外的链接，Read 在容器内解析后拒绝；宿主上的 canary 也不会被读到
        Path canary = Files.write(root.getParent().resolve("ai-canary-" + System.nanoTime() + ".txt"), "ai-canary-secret".getBytes(StandardCharsets.UTF_8));
        try {
            call(tools.get("Bash"), ImmutableMap.of("command", "ln -s /etc/passwd p1; ln -s " + canary + " p2; ln -s /etc p3"));
            String p1 = call(tools.get("Read"), ImmutableMap.of("file_path", "p1"));
            String p2 = call(tools.get("Read"), ImmutableMap.of("file_path", "p2"));
            System.out.println("[docker-it] symlink read: " + p1 + " | " + p2);
            assertTrue(p1.startsWith("Error: 路径解析符号链接后不在允许的目录内"), p1);
            assertTrue(p2.startsWith("Error:") && !p2.contains("ai-canary-secret"), p2);
            String w = call(tools.get("Write"), ImmutableMap.of("file_path", "p3/evil.txt", "content", "x"));
            assertTrue(w.startsWith("Error: 路径解析符号链接后不在本会话工作目录内"), w);
            assertTrue(call(tools.get("Write"), ImmutableMap.of("file_path", "p1", "content", "x")).startsWith("Error: 目标是符号链接"));
            assertEquals("ai-canary-secret", new String(Files.readAllBytes(canary), StandardCharsets.UTF_8));
            // 6.1 链接指向工作目录外可写的目录：Write 在创建上级目录、临时文件之前拒绝，链接目标下不留下任何目录或文件
            call(tools.get("Bash"), ImmutableMap.of("command", "mkdir -p /tmp/ai-outside && ln -s /tmp/ai-outside p4"));
            for (String target : ImmutableList.of("p4/sub/deep/evil.txt", "p4/evil.txt")) {
                String w4 = call(tools.get("Write"), ImmutableMap.of("file_path", target, "content", "x"));
                assertTrue(w4.startsWith("Error: 路径解析符号链接后不在本会话工作目录内"), w4);
            }
            String outside = call(tools.get("Bash"), ImmutableMap.of("command", "echo COUNT=$(ls -A /tmp/ai-outside | wc -l)"));
            assertTrue(Pattern.compile("COUNT=\\s*0").matcher(outside).find(), outside);
        } finally {
            Files.deleteIfExists(canary);
        }
        sandboxInstanceService.finishSandboxExecution(runtime);

        // 7. 技能修改：下一轮换新快照，旧版本在容器内不可见，容器不重建
        mockSkill("#!/bin/sh\nprintf 'artifact:%s:v2' \"$1\" > \"$2\"\n");
        AiSandboxRuntimeBO second = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), agent);
        assertEquals(runtime.getContainerId(), second.getContainerId());
        String newPath = second.getSkillSnapshot().getPath();
        assertNotEquals(skillsPath, newPath);
        Map<String, ToolCallback> tools2 = getTools(second);
        String ls = call(tools2.get("Bash"), ImmutableMap.of("command", "ls /skills/" + session.getId()
                + "; " + newPath + "/demo/scripts/gen.sh x out/v2.txt; cat out/v2.txt"));
        System.out.println("[docker-it] after skill update: " + ls.replace('\n', ';'));
        assertTrue(ls.contains(newPath.substring(newPath.lastIndexOf('/') + 1)) && ls.contains("artifact:x:v2"), ls);
        assertFalse(ls.contains(skillsPath.substring(skillsPath.lastIndexOf('/') + 1)), ls);
        assertTrue(call(tools2.get("Read"), ImmutableMap.of("file_path", skillsPath + "/demo/SKILL.md")).startsWith("Error:"));
        sandboxInstanceService.finishSandboxExecution(second);

        // 8. 撤权：没有可用技能，本会话的快照全部移除，容器内不可见
        when(skillService.getUsableSkillList(any(), eq(USER_ID))).thenReturn(Collections.emptyList());
        AiSandboxRuntimeBO third = sandboxInstanceService.ensureSandboxInitialized(sessionMapper.selectById(session.getId()), agent);
        assertNull(third.getSkillSnapshot());
        assertFalse(Files.exists(second.getSkillSnapshot().getHostPath().getParent()));
        // 容器内看不到任何旧快照文件（Docker Desktop 的共享文件系统可能短暂保留已删除的空目录项，只断言没有内容）
        String gone = call(getTools(third).get("Bash"), ImmutableMap.of("command", "echo COUNT=$(ls -A /skills/" + session.getId()
                + " 2>/dev/null | wc -l); cat " + newPath + "/demo/SKILL.md 2>&1; echo EXIT=$?"));
        System.out.println("[docker-it] after revoke: " + gone.replace('\n', ';'));
        assertTrue(Pattern.compile("COUNT=\\s*0").matcher(gone).find(), gone);
        assertFalse(gone.contains("EXIT=0") || gone.contains("生成产物"), gone);
        sandboxInstanceService.finishSandboxExecution(third);

        // 9. 会话删除后：技能目录随实例目录删除
        sessionMapper.deleteById(session.getId());
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        assertFalse(Files.exists(runtime.getWorkspacePath()));
        assertFalse(Files.exists(runtime.getSkillSnapshot().getHostPath().getParent().getParent()));
    }

    @Test
    public void testReuseEnabled() throws Exception {
        AiSandboxConfigDO config = insertConfig(true);
        // skillEnabled 与库表一致非空（NOT NULL DEFAULT FALSE）：共享实例同步技能时按它判断
        AiAgentDO agent = new AiAgentDO().setId(1L).setSandboxConfigId(config.getId()).setSkillEnabled(false);
        // 共享实例在技能同步锁内按编号重读 Agent
        when(agentService.getAgent(1L)).thenReturn(agent);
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
        String pwd1 = call(tools1.get("Bash"), ImmutableMap.of("command", "pwd; echo from-s1 > mine.txt"));
        String pwd2 = call(tools2.get("Bash"), ImmutableMap.of("command", "pwd; echo from-s2 > mine.txt"));
        assertTrue(pwd1.contains("/workspace/" + session1.getId()), pwd1);
        assertTrue(pwd2.contains("/workspace/" + session2.getId()), pwd2);
        assertEquals("from-s1", new String(Files.readAllBytes(runtime1.getSessionWorkspacePath().resolve("mine.txt")), StandardCharsets.UTF_8).trim());
        assertEquals("from-s2", new String(Files.readAllBytes(runtime2.getSessionWorkspacePath().resolve("mine.txt")), StandardCharsets.UTF_8).trim());
        // 1.1 共用容器，Shell 能看到兄弟会话的目录（不宣称会话间隔离）；Write 只限本会话目录
        assertEquals(TOOL_NAMES, tools2.keySet());
        assertTrue(call(tools2.get("Write"), ImmutableMap.of("file_path", "/workspace/" + session1.getId() + "/x.txt", "content", "x"))
                .startsWith("Error:"));
        String shellCat = call(tools2.get("Bash"), ImmutableMap.of("command", "cat /workspace/" + session1.getId() + "/mine.txt"));
        System.out.println("[docker-it] shared shell cat sibling: " + shellCat);
        assertTrue(shellCat.contains("from-s1"), shellCat);

        // 2. 释放会话 1：只结束会话 1 的后台命令，会话 2 的后台命令与容器保留
        tools1.get("Bash").call(JsonUtils.toJsonString(ImmutableMap.of("command", "sleep 601", "runInBackground", true)));
        tools2.get("Bash").call(JsonUtils.toJsonString(ImmutableMap.of("command", "sleep 602", "runInBackground", true)));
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
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        assertFalse(Files.exists(runtime1.getSessionWorkspacePath()));
        assertTrue(Files.exists(runtime2.getSessionWorkspacePath().resolve("mine.txt")));
        assertEquals(Boolean.TRUE, dockerClient.isContainerRunning(containerId));
        sessionMapper.deleteById(session2.getId());
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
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
        call(getTools(runtime1).get("Bash"), ImmutableMap.of("command", "echo from-1 > /workspace/a.txt"));
        String other = call(getTools(runtime2).get("Bash"), ImmutableMap.of("command", "pwd; ls /workspace"));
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
        reqVO.setBackendConfig(new AiSandboxConfigSaveReqVO.BackendConfig());
        reqVO.getBackendConfig().setImage(image);
        reqVO.setWorkspaceRoot(root.toString());
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用：临时容器写入并读回，探测目录随后删除
        AiSandboxConfigTestRespVO result = sandboxConfigService.testSandboxConfig(reqVO);
        System.out.println("[docker-it] test: " + JsonUtils.toJsonString(result));
        // 断言
        assertTrue(result.getSuccess(), result.getMessage());
        assertNotNull(result.getDockerVersion());
        try (Stream<Path> paths = Files.list(root)) {
            assertEquals(0, paths.count());
        } catch (IOException e) {
            fail(e);
        }

        // 调用：镜像不存在时如实失败
        reqVO.getBackendConfig().setImage("ai-sandbox-not-exists:latest");
        // 断言
        assertFalse(sandboxConfigService.testSandboxConfig(reqVO).getSuccess());
    }

    private AiSandboxConfigDO insertConfig() {
        return insertConfig(false);
    }

    private AiSandboxConfigDO insertConfig(boolean reuseEnabled) {
        AiSandboxConfigDO config = new AiSandboxConfigDO().setName("docker-it-" + System.nanoTime()).setReuseEnabled(reuseEnabled)
                .setBackendType(AiSandboxBackendTypeEnum.DOCKER.getType())
                .setBackendConfig(AiSandboxConfigDO.BackendConfig.builder().image(image).build()).setWorkspaceRoot(root.toString())
                .setIdleTimeoutSeconds(AiSandboxConfigServiceImpl.DEFAULT_IDLE_TIMEOUT_SECONDS)
                .setUserIds(Collections.singletonList(USER_ID)).setStatus(CommonStatusEnum.ENABLE.getStatus());
        sandboxConfigMapper.insert(config);
        return config;
    }

    /**
     * mock 一个可用技能 demo：SKILL.md 与 scripts/gen.sh
     */
    private void mockSkill(String script) {
        when(skillService.getUsableSkillList(any(), eq(USER_ID))).thenReturn(ImmutableList.of(new AiSkillDO().setId(1L).setName("demo")));
        when(skillFileService.getSkillFileListBySkillId(1L)).thenReturn(ImmutableList.of(
                new AiSkillFileDO().setId(10L).setSkillId(1L).setParentId(0L).setName("SKILL.md")
                        .setType(AiSkillFileTypeEnum.FILE.getType()).setContent("---\nname: demo\ndescription: 生成产物\n---\n运行 scripts/gen.sh"),
                new AiSkillFileDO().setId(11L).setSkillId(1L).setParentId(0L).setName("scripts")
                        .setType(AiSkillFileTypeEnum.DIRECTORY.getType()),
                new AiSkillFileDO().setId(12L).setSkillId(1L).setParentId(11L).setName("gen.sh")
                        .setType(AiSkillFileTypeEnum.FILE.getType()).setContent(script)));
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
    private static boolean waitUntil(Callable<Boolean> condition) throws Exception {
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
        return new String(IoUtil.readBytes(process.getInputStream(), false), StandardCharsets.UTF_8).trim();
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (path == null || !Files.exists(path)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(path)) {
            for (Path item : paths.sorted(Comparator.reverseOrder()).collect(Collectors.toList())) {
                Files.deleteIfExists(item);
            }
        }
    }

}
