package cn.iocoder.yudao.module.ai1.service.automation.executor;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiAutomationWorkflowRunner} 的单元测试：等待运行结束、超时停止、已停止的运行
 *
 * 启动、成功、等待人工确认、失败的结果回写由 AiAutomationServiceImplTest 从执行入口覆盖
 *
 * @author 芋道源码
 */
public class AiAutomationWorkflowRunnerTest extends BaseMockitoUnitTest {

    private static final Long WORKFLOW_ID = 20L;
    private static final Long USER_ID = 1L;
    private static final Long RUN_ID = 100L;

    @InjectMocks
    private AiAutomationWorkflowRunner workflowRunner;

    @Mock
    private AiWorkflowRunService workflowRunService;

    @Test
    public void testRun_waitUntilFinished() {
        // 准备参数
        Map<String, Object> inputs = Collections.singletonMap("city", "杭州");
        // mock 方法（启动运行）
        when(workflowRunService.executeWorkflow(eq(WORKFLOW_ID), eq(inputs), eq(USER_ID))).thenReturn(RUN_ID);
        // mock 方法（运行状态：第一次查询仍在运行，第二次成功）
        when(workflowRunService.getWorkflowRunStatus(eq(RUN_ID))).thenReturn(
                AiWorkflowRunStatusEnum.RUNNING.getStatus(), AiWorkflowRunStatusEnum.SUCCESS.getStatus());
        when(workflowRunService.validateWorkflowRunExists(eq(RUN_ID))).thenReturn(new AiWorkflowRunDO().setId(RUN_ID)
                .setStatus(AiWorkflowRunStatusEnum.SUCCESS.getStatus()).setOutputs(Collections.singletonMap("answer", "晴")));

        // 调用
        AiAutomationWorkflowRunner.Result result = workflowRunner.run(WORKFLOW_ID, USER_ID, inputs, 60_000L);
        // 断言：等到运行结束，按最终结果返回
        assertTrue(result.isSuccess());
        assertEquals(RUN_ID, result.getRunId());
        assertEquals("{\"answer\":\"晴\"}", result.getText());
        assertNull(result.getErrorMessage());
        verify(workflowRunService, times(2)).getWorkflowRunStatus(eq(RUN_ID));
        verify(workflowRunService, never()).stopWorkflowRun(any());
    }

    @Test
    public void testRun_timeout() {
        // mock 方法（启动运行，一直在运行）
        when(workflowRunService.executeWorkflow(eq(WORKFLOW_ID), any(), eq(USER_ID))).thenReturn(RUN_ID);
        when(workflowRunService.getWorkflowRunStatus(eq(RUN_ID))).thenReturn(AiWorkflowRunStatusEnum.RUNNING.getStatus());

        // 调用：超时为 0，首次查询即超时
        AiAutomationWorkflowRunner.Result result = workflowRunner.run(WORKFLOW_ID, USER_ID, Collections.emptyMap(), 0L);
        // 断言：记为失败，保留运行编号
        assertFalse(result.isSuccess());
        assertEquals(RUN_ID, result.getRunId());
        assertNull(result.getText());
        assertEquals("工作流运行超过 0 分钟没有结束，已停止（运行编号 100）", result.getErrorMessage());
        // 断言：停止这次运行，不再读取运行结果
        verify(workflowRunService).stopWorkflowRun(eq(RUN_ID));
        verify(workflowRunService, never()).validateWorkflowRunExists(any());
    }

    @Test
    public void testBuildResult_canceled() {
        // 准备参数
        AiWorkflowRunDO run = new AiWorkflowRunDO().setId(RUN_ID).setStatus(AiWorkflowRunStatusEnum.CANCELED.getStatus());

        // 调用
        AiAutomationWorkflowRunner.Result result = AiAutomationWorkflowRunner.buildResult(run);
        // 断言
        assertFalse(result.isSuccess());
        assertEquals(RUN_ID, result.getRunId());
        assertEquals("工作流运行已停止（运行编号 100）", result.getErrorMessage());
    }

}
