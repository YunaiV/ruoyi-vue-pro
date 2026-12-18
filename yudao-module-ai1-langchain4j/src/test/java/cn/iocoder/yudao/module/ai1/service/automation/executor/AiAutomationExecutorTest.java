package cn.iocoder.yudao.module.ai1.service.automation.executor;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationLogDO;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationLogStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationTargetTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.automation.AiAutomationLogService;
import cn.iocoder.yudao.module.ai1.service.automation.AiAutomationService;
import cn.iocoder.yudao.module.ai1.service.channel.AiChannelService;
import com.alibaba.ttl.TransmittableThreadLocal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.springframework.core.task.TaskRejectedException;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiAutomationExecutor} 的单元测试：覆盖独立执行线程池的正常执行、租户与线程上下文、满载拒绝、停机收尾
 *
 * @author 芋道源码
 */
public class AiAutomationExecutorTest extends BaseMockitoUnitTest {

    private static final Long TENANT_ID = 1L;
    private static final Long AUTOMATION_ID = 10L;
    private static final Long AGENT_ID = 20L;
    private static final Long USER_ID = 30L;

    /**
     * 模拟调用方的线程上下文（登录用户等同样使用 TransmittableThreadLocal）
     */
    private static final TransmittableThreadLocal<String> CALLER_CONTEXT = new TransmittableThreadLocal<>();

    @InjectMocks
    private AiAutomationExecutor automationExecutor;

    @Mock
    private AiAutomationService automationService;
    @Mock
    private AiAutomationLogService automationLogService;
    @Mock
    private AiChannelService channelService;
    @Mock
    private AiAutomationWorkflowRunner workflowRunner;
    @Mock
    private AiAutomationAgentRunner agentRunner;
    @Spy
    private YudaoAiProperties aiProperties = new YudaoAiProperties();

    @BeforeEach
    public void setUp() {
        // 1 个执行线程、1 个排队位置，便于构造满载
        aiProperties.getAutomation().setExecuteThreadCount(1);
        aiProperties.getAutomation().setExecuteQueueCapacity(1);
        automationExecutor.init();
    }

    @AfterEach
    public void tearDown() {
        automationExecutor.stop();
        CALLER_CONTEXT.remove();
    }

    @Test
    public void testExecute_success() throws Exception {
        // mock 数据
        AiAutomationLogDO automationLog = buildRunningLog(1L);
        // mock 方法：在执行线程里记下线程名、租户
        AtomicReference<String> threadName = new AtomicReference<>();
        AtomicReference<Long> tenantId = new AtomicReference<>();
        when(automationLogService.getAutomationLog(eq(1L))).thenAnswer(invocation -> {
            threadName.set(Thread.currentThread().getName());
            tenantId.set(TenantContextHolder.getTenantId());
            return automationLog;
        });
        when(automationService.getAutomation(eq(AUTOMATION_ID))).thenReturn(buildAgentAutomation());
        when(agentRunner.run(eq(AGENT_ID), eq(USER_ID), anyString(), anyString(), anyLong()))
                .thenReturn(new AiAutomationAgentRunner.Result(202L, true, "ok", null));
        CountDownLatch finished = new CountDownLatch(1);
        when(automationService.updateAutomationLogFinished(same(automationLog), any())).thenAnswer(invocation -> {
            finished.countDown();
            return true;
        });

        // 调用：调用方线程没有租户
        automationExecutor.execute(TENANT_ID, 1L);

        // 断言：在独立的执行线程池、任务所属租户下执行并回写成功
        assertTrue(finished.await(5, TimeUnit.SECONDS));
        assertTrue(threadName.get().startsWith("ai1-automation-execute-"), threadName.get());
        assertEquals(TENANT_ID, tenantId.get());
        verify(automationService).updateAutomationLogFinished(same(automationLog), argThat(updateObj ->
                AiAutomationLogStatusEnum.SUCCESS.getStatus().equals(updateObj.getStatus())
                        && Long.valueOf(202L).equals(updateObj.getRefSessionId())));
        assertNull(TenantContextHolder.getTenantId());
    }

    @Test
    public void testExecute_transmitCallerContext() throws Exception {
        // mock 方法：记下执行时的调用方上下文，记录已不是执行中，跳过执行
        List<String> contexts = new CopyOnWriteArrayList<>();
        CountDownLatch finished = new CountDownLatch(2);
        when(automationLogService.getAutomationLog(anyLong())).thenAnswer(invocation -> {
            contexts.add(String.valueOf(CALLER_CONTEXT.get()));
            finished.countDown();
            return null;
        });

        // 调用：第一次执行时创建的线程继承了 first；第二次复用该线程，上下文应是第二次提交时的
        CALLER_CONTEXT.set("first");
        automationExecutor.execute(TENANT_ID, 1L);
        CALLER_CONTEXT.set("second");
        automationExecutor.execute(TENANT_ID, 2L);

        // 断言
        assertTrue(finished.await(5, TimeUnit.SECONDS));
        assertEquals("first", contexts.get(0));
        assertEquals("second", contexts.get(1));
    }

    @Test
    public void testExecute_rejectedWhenFull() throws Exception {
        // mock 方法：第一个执行阻塞，占住唯一的执行线程
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(2);
        List<String> threadNames = new CopyOnWriteArrayList<>();
        when(automationLogService.getAutomationLog(anyLong())).thenAnswer(invocation -> {
            threadNames.add(Thread.currentThread().getName());
            started.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            finished.countDown();
            return null;
        });
        automationExecutor.execute(TENANT_ID, 1L);
        assertTrue(started.await(5, TimeUnit.SECONDS));
        // 第二个执行排队
        automationExecutor.execute(TENANT_ID, 2L);

        // 调用，并断言：线程、队列都满时直接拒绝，不在调用方线程执行
        assertThrows(TaskRejectedException.class, () -> automationExecutor.execute(TENANT_ID, 3L));
        assertEquals(1, threadNames.size());

        // 调用：释放后排队的执行继续
        release.countDown();
        assertTrue(finished.await(5, TimeUnit.SECONDS));
        // 断言：被拒绝的执行没有运行，执行都在执行线程里
        verify(automationLogService, never()).getAutomationLog(eq(3L));
        String callerThreadName = Thread.currentThread().getName();
        for (String threadName : threadNames) {
            assertNotEquals(callerThreadName, threadName);
        }
    }

    @Test
    public void testStop_interruptRunningAndFailQueued() throws Exception {
        // mock 数据
        AiAutomationLogDO runningLog = buildRunningLog(1L);
        AiAutomationLogDO queuedLog = buildRunningLog(2L);
        // mock 方法：执行中的 Agent 等待回复，被中断时与实际的执行器一样返回「执行被中断」
        when(automationLogService.getAutomationLog(eq(1L))).thenReturn(runningLog);
        AtomicReference<Long> queuedTenantId = new AtomicReference<>();
        when(automationLogService.getAutomationLog(eq(2L))).thenAnswer(invocation -> {
            queuedTenantId.set(TenantContextHolder.getTenantId());
            return queuedLog;
        });
        when(automationService.getAutomation(eq(AUTOMATION_ID))).thenReturn(buildAgentAutomation());
        CountDownLatch started = new CountDownLatch(1);
        when(agentRunner.run(eq(AGENT_ID), eq(USER_ID), anyString(), anyString(), anyLong())).thenAnswer(invocation -> {
            started.countDown();
            try {
                Thread.sleep(30_000);
                return new AiAutomationAgentRunner.Result(202L, true, "ok", null);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return AiAutomationAgentRunner.Result.fail(202L, "", "执行被中断，Agent 回复已停止");
            }
        });
        when(automationService.updateAutomationLogFinished(any(), any())).thenReturn(true);
        automationExecutor.execute(TENANT_ID, 1L);
        assertTrue(started.await(5, TimeUnit.SECONDS));
        automationExecutor.execute(TENANT_ID, 2L);

        // 调用：停机
        automationExecutor.stop();

        // 断言：执行中的被中断并回写失败
        verify(automationService).updateAutomationLogFinished(same(runningLog), argThat(updateObj ->
                AiAutomationLogStatusEnum.FAILED.getStatus().equals(updateObj.getStatus())
                        && updateObj.getErrorMessage().contains("执行被中断")));
        // 断言：尚未开始的不再执行，在任务所属租户下回写失败
        verify(automationService).updateAutomationLogFinished(same(queuedLog), argThat(updateObj ->
                AiAutomationLogStatusEnum.FAILED.getStatus().equals(updateObj.getStatus())
                        && AiAutomationExecutor.SHUTDOWN_MESSAGE.equals(updateObj.getErrorMessage())));
        assertEquals(TENANT_ID, queuedTenantId.get());
        verify(agentRunner, times(1)).run(any(), any(), any(), any(), anyLong());
        // 断言：线程池已释放，之后的派发被拒绝，由派发方回写失败
        assertFalse(automationExecutor.isRunning());
        assertThrows(TaskRejectedException.class, () -> automationExecutor.execute(TENANT_ID, 3L));
    }

    @Test
    public void testStop_queuedNotRunningSkipped() throws Exception {
        // mock 数据：排队中的执行记录已被超时收尾
        AiAutomationLogDO finishedLog = buildRunningLog(2L).setStatus(AiAutomationLogStatusEnum.FAILED.getStatus());
        // mock 方法：执行中的记录阻塞，直到被停机中断
        CountDownLatch started = new CountDownLatch(1);
        when(automationLogService.getAutomationLog(eq(1L))).thenAnswer(invocation -> {
            started.countDown();
            try {
                Thread.sleep(30_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        });
        when(automationLogService.getAutomationLog(eq(2L))).thenReturn(finishedLog);
        automationExecutor.execute(TENANT_ID, 1L);
        assertTrue(started.await(5, TimeUnit.SECONDS));
        automationExecutor.execute(TENANT_ID, 2L);

        // 调用
        automationExecutor.stop();

        // 断言：不再改写已结束的记录
        verify(automationService, never()).updateAutomationLogFinished(any(), any());
    }

    // ========== 测试数据 ==========

    private static AiAutomationLogDO buildRunningLog(Long id) {
        return new AiAutomationLogDO().setId(id).setAutomationId(AUTOMATION_ID)
                .setStatus(AiAutomationLogStatusEnum.RUNNING.getStatus());
    }

    private static AiAutomationDO buildAgentAutomation() {
        return new AiAutomationDO().setId(AUTOMATION_ID).setName("每日巡检").setUserId(USER_ID)
                .setTargetType(AiAutomationTargetTypeEnum.AGENT.getType()).setTargetId(AGENT_ID).setInputPayload("巡检");
    }

}
