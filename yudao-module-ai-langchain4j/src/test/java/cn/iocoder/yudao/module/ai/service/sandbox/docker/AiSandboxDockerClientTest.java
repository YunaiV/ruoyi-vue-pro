package cn.iocoder.yudao.module.ai.service.sandbox.docker;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.service.sandbox.docker.AiSandboxDockerClient.CommandResult;
import cn.iocoder.yudao.module.ai.service.sandbox.docker.AiSandboxDockerClient.ContainerSpec;
import org.junit.jupiter.api.Test;
import org.mockito.Spy;

import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

/**
 * {@link AiSandboxDockerClient} 的单元测试：docker CLI 调用由 execute 桩替代，不依赖本机 Docker
 *
 * @author 芋道源码
 */
public class AiSandboxDockerClientTest extends BaseMockitoUnitTest {

    @Spy
    private AiSandboxDockerClient dockerClient;

    @Test
    public void testListContainerIds_notTruncated() {
        // 准备参数：200 个完整编号，远超 4000 个字符的默认输出上限
        List<String> ids = IntStream.range(0, 200).mapToObj(i -> String.format("%064d", i)).collect(Collectors.toList());
        // mock 方法（docker ps）：按调用方传入的上限保留输出
        doAnswer(invocation -> new CommandResult(0, String.join("\n", ids) + "\n", "", false,
                invocation.<Integer>getArgument(2))).when(dockerClient).execute(anyList(), anyLong(), anyInt());

        // 调用
        List<String> result = dockerClient.listContainerIds(1L, 2L, Paths.get("/data/2"));
        // 断言：列表完整，没有漏掉或截断编号
        assertEquals(ids, result);
    }

    @Test
    public void testListContainerIds_tooLong() {
        // mock 方法（docker ps）：输出超过编号列表的上限
        doAnswer(invocation -> {
            int maxStdoutLength = invocation.<Integer>getArgument(2);
            return new CommandResult(0, StrUtil.repeat('a', maxStdoutLength), "", false, maxStdoutLength);
        }).when(dockerClient).execute(anyList(), anyLong(), anyInt());

        // 调用，并断言异常：显式失败，不返回截断的列表
        AiSandboxDockerException exception = assertThrows(AiSandboxDockerException.class,
                () -> dockerClient.listContainerIds(1L, 2L, Paths.get("/data/2")));
        // 断言
        assertTrue(exception.getMessage().contains("容器编号列表超过"), exception.getMessage());
        assertFalse(exception.isDefinite());
    }

    @Test
    public void testCreateContainer_inspectUnknown() {
        // 准备参数
        ContainerSpec spec = ContainerSpec.builder().tenantId(1L).instanceId(2L).image("alpine")
                .hostDirectory(Paths.get("/data/2")).user("501:20").build();
        // mock 方法（docker run 成功；inspect 超时，无法确认运行状态；rm 成功）
        doAnswer(invocation -> {
            List<String> argv = invocation.getArgument(0);
            if ("run".equals(argv.get(1))) {
                return new CommandResult(0, "cid-1\n", "", false);
            }
            if ("container".equals(argv.get(1))) {
                return new CommandResult(-1, "", "执行超时：30000ms", true);
            }
            return new CommandResult(0, "", "", false);
        }).when(dockerClient).execute(anyList(), anyLong());

        // 调用，并断言异常：提示无法确认运行状态，而不是镜像问题
        AiSandboxDockerException exception = assertThrows(AiSandboxDockerException.class,
                () -> dockerClient.createContainer(spec));
        // 断言
        assertTrue(exception.getMessage().contains("无法确认运行状态"), exception.getMessage());
        assertFalse(exception.getMessage().contains("镜像"), exception.getMessage());
        // 断言：新容器已删除，确认没有残留
        assertTrue(exception.isDefinite());
        verify(dockerClient).execute(eq(Arrays.asList(AiSandboxDockerClient.DOCKER_COMMAND, "rm", "-f", "cid-1")), anyLong());
    }

}
