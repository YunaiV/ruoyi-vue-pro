package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunConfirmReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowNodeRunMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowRunMapper;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeRunStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.engine.AiWorkflowRunExecutor;
import cn.iocoder.yudao.module.ai1.service.workflow.node.impl.AiWorkflowConfirmNodeHandler;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;

import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_RUN_NOT_RUNNING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowRunServiceImpl} 的单元测试：停止、超时、提交确认的状态一致性
 *
 * 覆盖：停止先提交已取消再通知运行线程、停止入口不开事务（顺带处理的超时不随停止失败回滚）；
 * 超时绑定本次等待的节点运行（运行已进入下一次等待时回滚）、读不到等待确认的节点运行时不处理；
 * 提交确认后无法转交运行线程、而停止先到时，不把已停止运行的节点运行改为失败
 *
 * @author HUIHUI
 */
public class AiWorkflowRunServiceImplTest extends BaseMockitoUnitTest {

    private static final Integer RUN_RUNNING = AiWorkflowRunStatusEnum.RUNNING.getStatus();
    private static final Integer RUN_WAITING = AiWorkflowRunStatusEnum.WAITING.getStatus();
    private static final Integer NODE_RUNNING = AiWorkflowNodeRunStatusEnum.RUNNING.getStatus();
    private static final Integer NODE_WAITING = AiWorkflowNodeRunStatusEnum.WAITING.getStatus();

    /**
     * 开始 → 人工确认 → 结束
     */
    private static final String CONFIRM_GRAPH = "{\"nodes\":["
            + "{\"id\":\"start\",\"type\":\"start\",\"data\":{\"name\":\"start\",\"config\":{\"parameters\":[]}}},"
            + "{\"id\":\"confirm_1\",\"type\":\"confirm\",\"data\":{\"name\":\"confirm_1\",\"config\":{\"message\":\"请确认\","
            + "\"fields\":[{\"name\":\"approved\",\"type\":\"boolean\",\"required\":true}]}}},"
            + "{\"id\":\"end\",\"type\":\"end\",\"data\":{\"name\":\"end\",\"config\":{\"outputs\":"
            + "[{\"name\":\"approved\",\"value\":\"{{confirm_1.approved}}\"}]}}}],"
            + "\"edges\":[{\"id\":\"e1\",\"source\":\"start\",\"target\":\"confirm_1\"},"
            + "{\"id\":\"e2\",\"source\":\"confirm_1\",\"target\":\"end\"}]}";

    @InjectMocks
    private AiWorkflowRunServiceImpl workflowRunService;

    @Mock
    private AiWorkflowRunMapper workflowRunMapper;
    @Mock
    private AiWorkflowNodeRunMapper workflowNodeRunMapper;
    @Mock
    private AiWorkflowService workflowService;
    @Mock
    private AiWorkflowRunExecutor workflowRunExecutor;

    // ========== 停止 ==========

    @Test
    public void testStopWorkflowRun_running() throws Exception {
        when(workflowRunMapper.selectById(1L)).thenReturn(run(RUN_RUNNING));
        when(workflowRunMapper.updateByIdAndStatusAndClearCheckpoint(eq(1L), eq(RUN_RUNNING), any())).thenReturn(1);

        try (MockedStatic<SpringUtil> ignored = mockSelf()) {
            workflowRunService.stopWorkflowRun(1L);
        }

        // 先在事务方法中提交运行、运行中节点运行的已取消，再通知运行线程
        InOrder inOrder = inOrder(workflowRunMapper, workflowNodeRunMapper, workflowRunExecutor);
        inOrder.verify(workflowRunMapper).updateByIdAndStatusAndClearCheckpoint(eq(1L), eq(RUN_RUNNING),
                argThat(update -> AiWorkflowRunStatusEnum.CANCELED.getStatus().equals(update.getStatus())));
        inOrder.verify(workflowNodeRunMapper).updateByRunIdAndStatus(eq(1L), eq(NODE_WAITING),
                argThat(update -> AiWorkflowNodeRunStatusEnum.CANCELED.getStatus().equals(update.getStatus())));
        inOrder.verify(workflowNodeRunMapper).updateByRunIdAndStatus(eq(1L), eq(NODE_RUNNING),
                argThat(update -> AiWorkflowNodeRunStatusEnum.CANCELED.getStatus().equals(update.getStatus())));
        inOrder.verify(workflowRunExecutor).cancel(1L);
        // 事务边界：停止入口不开事务，已取消在独立的事务方法中提交
        assertNull(AiWorkflowRunServiceImpl.class.getMethod("stopWorkflowRun", Long.class).getAnnotation(Transactional.class));
        assertNotNull(AiWorkflowRunServiceImpl.class.getMethod("cancelWorkflowRun", AiWorkflowRunDO.class)
                .getAnnotation(Transactional.class));
    }

    @Test
    public void testStopWorkflowRun_confirmExpired() {
        // 等待确认已超时：查询时改为失败（独立事务，已提交），停止提示已结束，不通知运行线程
        AiWorkflowRunDO failedRun = run(AiWorkflowRunStatusEnum.FAILED.getStatus());
        when(workflowRunMapper.selectById(1L)).thenReturn(run(RUN_WAITING), failedRun);
        when(workflowNodeRunMapper.selectFirstByRunIdAndStatus(1L, NODE_WAITING)).thenReturn(waitingNodeRun(System.currentTimeMillis() - 1000));
        when(workflowRunMapper.updateByIdAndStatusAndClearCheckpoint(eq(1L), eq(RUN_WAITING), any())).thenReturn(1);
        when(workflowNodeRunMapper.updateByIdAndStatus(eq(10L), eq(NODE_WAITING), any())).thenReturn(1);

        try (MockedStatic<SpringUtil> ignored = mockSelf()) {
            ServiceException ex = assertThrows(ServiceException.class, () -> workflowRunService.stopWorkflowRun(1L));
            assertEquals(WORKFLOW_RUN_NOT_RUNNING.getCode(), ex.getCode());
        }

        verify(workflowRunMapper).updateByIdAndStatusAndClearCheckpoint(eq(1L), eq(RUN_WAITING),
                argThat(update -> AiWorkflowRunStatusEnum.FAILED.getStatus().equals(update.getStatus())));
        verify(workflowRunExecutor, never()).cancel(anyLong());
    }

    // ========== 等待确认超时 ==========

    @Test
    public void testExpireWorkflowRunIfTimeout_success() {
        when(workflowNodeRunMapper.selectFirstByRunIdAndStatus(1L, NODE_WAITING)).thenReturn(waitingNodeRun(System.currentTimeMillis() - 1000));
        when(workflowRunMapper.updateByIdAndStatusAndClearCheckpoint(eq(1L), eq(RUN_WAITING), any())).thenReturn(1);
        when(workflowNodeRunMapper.updateByIdAndStatus(eq(10L), eq(NODE_WAITING), any())).thenReturn(1);

        assertTrue(workflowRunService.expireWorkflowRunIfTimeout(run(RUN_WAITING)));

        // 本次等待的节点运行、其它运行中的节点运行（例如说循环节点）一并失败
        verify(workflowNodeRunMapper).updateByIdAndStatus(eq(10L), eq(NODE_WAITING),
                argThat(update -> AiWorkflowNodeRunStatusEnum.FAILED.getStatus().equals(update.getStatus())));
        verify(workflowNodeRunMapper).updateByRunIdAndStatus(eq(1L), eq(NODE_RUNNING), any());
    }

    @Test
    public void testExpireWorkflowRunIfTimeout_nextWait() {
        // 读到已超时的等待后，运行被提交确认、又在下一个确认节点挂起：运行条件更新命中新的等待，但读到的节点运行已不在等待确认
        when(workflowNodeRunMapper.selectFirstByRunIdAndStatus(1L, NODE_WAITING)).thenReturn(waitingNodeRun(System.currentTimeMillis() - 1000));
        when(workflowRunMapper.updateByIdAndStatusAndClearCheckpoint(eq(1L), eq(RUN_WAITING), any())).thenReturn(1);
        when(workflowNodeRunMapper.updateByIdAndStatus(eq(10L), eq(NODE_WAITING), any())).thenReturn(0);
        TransactionStatus transactionStatus = mock(TransactionStatus.class);

        try (MockedStatic<TransactionAspectSupport> transactionMock = mockStatic(TransactionAspectSupport.class)) {
            transactionMock.when(TransactionAspectSupport::currentTransactionStatus).thenReturn(transactionStatus);
            assertFalse(workflowRunService.expireWorkflowRunIfTimeout(run(RUN_WAITING)));
        }

        // 回滚，不终结新的等待
        verify(transactionStatus).setRollbackOnly();
        verify(workflowNodeRunMapper, never()).updateByRunIdAndStatus(anyLong(), any(), any());
    }

    @Test
    public void testExpireWorkflowRunIfTimeout_noWaitingNodeRun() {
        // 读不到等待确认的节点运行（已被提交确认或停止）：不处理，不按超时终结
        assertFalse(workflowRunService.expireWorkflowRunIfTimeout(run(RUN_WAITING)));

        verify(workflowRunMapper, never()).updateByIdAndStatusAndClearCheckpoint(anyLong(), any(), any());
    }

    @Test
    public void testExpireWorkflowRunIfTimeout_notExpired() {
        when(workflowNodeRunMapper.selectFirstByRunIdAndStatus(1L, NODE_WAITING)).thenReturn(waitingNodeRun(System.currentTimeMillis() + 60_000L));

        assertFalse(workflowRunService.expireWorkflowRunIfTimeout(run(RUN_WAITING)));

        verify(workflowRunMapper, never()).updateByIdAndStatusAndClearCheckpoint(anyLong(), any(), any());
    }

    // ========== 节点结果写入 ==========

    @Test
    public void testFinishWorkflowNodeRun_success() throws Exception {
        AiWorkflowNodeRunDO updateObj = new AiWorkflowNodeRunDO().setStatus(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus());
        when(workflowRunMapper.updateByIdAndStatus(eq(1L), eq(RUN_RUNNING), any())).thenReturn(1);
        when(workflowNodeRunMapper.updateByIdAndStatus(10L, NODE_RUNNING, updateObj)).thenReturn(1);

        assertEquals(1, workflowRunService.finishWorkflowNodeRun(1L, 10L, updateObj));

        // 同一事务内先锁运行行（仍为运行中，状态不变），再写节点运行：与停止的加锁顺序一致
        InOrder inOrder = inOrder(workflowRunMapper, workflowNodeRunMapper);
        inOrder.verify(workflowRunMapper).updateByIdAndStatus(eq(1L), eq(RUN_RUNNING),
                argThat(update -> RUN_RUNNING.equals(update.getStatus())));
        inOrder.verify(workflowNodeRunMapper).updateByIdAndStatus(10L, NODE_RUNNING, updateObj);
        assertNotNull(AiWorkflowRunServiceImpl.class.getMethod("finishWorkflowNodeRun", Long.class, Long.class,
                AiWorkflowNodeRunDO.class).getAnnotation(Transactional.class));
    }

    @Test
    public void testFinishWorkflowNodeRun_runStopped() {
        // 运行已不在运行中（停止已提交，或与停止并发时等其提交后重新判断）：不写节点结果
        when(workflowRunMapper.updateByIdAndStatus(eq(1L), eq(RUN_RUNNING), any())).thenReturn(0);

        assertEquals(0, workflowRunService.finishWorkflowNodeRun(1L, 10L,
                new AiWorkflowNodeRunDO().setStatus(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus())));

        verify(workflowNodeRunMapper, never()).updateByIdAndStatus(anyLong(), any(), any());
    }

    // ========== 提交确认 ==========

    @Test
    public void testConfirmWorkflowRun_rejectedAfterStopped() {
        // 已改为运行中，转交运行线程被拒绝；此时运行已被停止（停止已结束节点运行）：不改为失败，节点运行不再改动
        AiWorkflowRunDO run = run(RUN_WAITING).setGraph(CONFIRM_GRAPH).setCheckpoint("{}");
        AiWorkflowNodeRunDO nodeRun = waitingNodeRun(System.currentTimeMillis() + 60_000L);
        when(workflowRunMapper.selectById(1L)).thenReturn(run);
        when(workflowNodeRunMapper.selectFirstByRunIdAndStatus(1L, NODE_WAITING)).thenReturn(nodeRun);
        when(workflowNodeRunMapper.selectByRunIdAndNodeKey(1L, "confirm_1", AiWorkflowNodeRunDO.ITERATION_INDEX_NONE)).thenReturn(nodeRun);
        when(workflowRunMapper.updateByIdAndStatusAndClearCheckpoint(eq(1L), eq(RUN_WAITING), any())).thenReturn(1);
        when(workflowNodeRunMapper.updateByIdAndStatus(eq(10L), eq(NODE_WAITING), any())).thenReturn(1);
        doThrow(new RejectedExecutionException()).when(workflowRunExecutor).resume(any(), any(), any(), any());
        when(workflowRunMapper.updateByIdAndStatus(eq(1L), eq(RUN_RUNNING), any())).thenReturn(0);
        AiWorkflowRunConfirmReqVO reqVO = new AiWorkflowRunConfirmReqVO();
        reqVO.setRunId(1L);
        reqVO.setNodeKey("confirm_1");
        reqVO.setValues(Collections.<String, Object>singletonMap("approved", true));

        try (MockedStatic<SpringUtil> ignored = mockSelf()) {
            ServiceException ex = assertThrows(ServiceException.class, () -> workflowRunService.confirmWorkflowRun(reqVO, 2L));
            assertEquals(WORKFLOW_EXECUTE_FAIL.getCode(), ex.getCode());
        }

        verify(workflowNodeRunMapper, never()).updateByRunIdAndStatus(anyLong(), any(), any());
    }

    // ========== 辅助 ==========

    private MockedStatic<SpringUtil> mockSelf() {
        MockedStatic<SpringUtil> springUtilMock = mockStatic(SpringUtil.class);
        springUtilMock.when(() -> SpringUtil.getBean(AiWorkflowRunServiceImpl.class)).thenReturn(workflowRunService);
        return springUtilMock;
    }

    private static AiWorkflowRunDO run(Integer status) {
        return new AiWorkflowRunDO().setId(1L).setWorkflowId(1L).setStatus(status)
                .setStartTime(LocalDateTime.now().minusMinutes(1));
    }

    private static AiWorkflowNodeRunDO waitingNodeRun(long expireTime) {
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(AiWorkflowConfirmNodeHandler.INPUT_EXPIRE_TIME, expireTime);
        return new AiWorkflowNodeRunDO().setId(10L).setRunId(1L).setNodeKey("confirm_1")
                .setIterationIndex(AiWorkflowNodeRunDO.ITERATION_INDEX_NONE).setStatus(NODE_WAITING)
                .setInputs(inputs).setStartTime(LocalDateTime.now().minusMinutes(1));
    }

}
