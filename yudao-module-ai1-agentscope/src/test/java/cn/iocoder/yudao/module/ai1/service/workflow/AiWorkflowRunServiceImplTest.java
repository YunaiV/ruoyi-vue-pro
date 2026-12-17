package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowNodeDebugReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowNodeDebugRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunConfirmReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowVersionDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowNodeRunMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowRunMapper;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeRunStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.engine.AiWorkflowRunExecutor;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.node.impl.AiWorkflowConfirmNodeHandler;
import com.google.common.collect.ImmutableMap;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_DISABLED;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_GRAPH_INVALID;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_NODE_DEBUG_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_NOT_OWNER;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_NOT_PUBLISHED;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_RUN_NOT_OWNER;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_RUN_NOT_RUNNING;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_VERSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_RUN_NOT_WAITING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
 * 覆盖：停止先提交已取消再通知运行线程、停止入口不开事务（顺带处理的超时不随停止失败回滚）、停止条件同时覆盖运行中与等待确认；
 * 超时绑定本次等待的节点运行（运行已进入下一次等待时回滚）、读不到等待确认的节点运行时不处理；
 * 提交确认保留检查点、确认结果写入节点运行；无法转交运行线程时退回等待确认，停止、领取先到时不处理；
 * 领取恢复
 *
 * @author HUIHUI
 */
public class AiWorkflowRunServiceImplTest extends BaseMockitoUnitTest {

    private static final Integer RUN_RUNNING = AiWorkflowRunStatusEnum.RUNNING.getStatus();
    private static final Integer RUN_WAITING = AiWorkflowRunStatusEnum.WAITING.getStatus();
    private static final Integer NODE_RUNNING = AiWorkflowNodeRunStatusEnum.RUNNING.getStatus();
    private static final Integer NODE_WAITING = AiWorkflowNodeRunStatusEnum.WAITING.getStatus();
    /**
     * 可以停止的运行状态：运行中、等待确认
     */
    private static final Collection<Integer> RUN_STOPPABLE = Arrays.asList(RUN_RUNNING, RUN_WAITING);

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

    // ========== 调试、正式运行 ==========

    @Test
    public void testDebugWorkflow_draft() {
        // mock 数据：自己的工作流
        when(workflowService.validateWorkflowOwner(10L, 1L)).thenReturn(new AiWorkflowDO().setId(10L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setUserId(1L));

        // 调用
        TenantUtils.execute(1L, () -> workflowRunService.debugWorkflow(10L, CONFIRM_GRAPH, null, 1L));
        // 断言：草稿调试不记录版本号，图保存到运行
        verify(workflowRunMapper).insert(argThat((AiWorkflowRunDO run) -> run.getVersion() == null
                && CONFIRM_GRAPH.equals(run.getGraph()) && Long.valueOf(10L).equals(run.getWorkflowId())));
        verify(workflowRunExecutor).submit(any(), any());
    }

    @Test
    public void testDebugWorkflow_notOwnerOrDisabled() {
        // 他人的工作流：不能调试
        when(workflowService.validateWorkflowOwner(10L, 2L)).thenThrow(exception(WORKFLOW_NOT_OWNER));
        assertServiceException(() -> workflowRunService.debugWorkflow(10L, CONFIRM_GRAPH, null, 2L), WORKFLOW_NOT_OWNER);
        // 已停用：不能调试
        when(workflowService.validateWorkflowOwner(10L, 1L)).thenReturn(new AiWorkflowDO().setId(10L)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()).setUserId(1L));
        assertServiceException(() -> workflowRunService.debugWorkflow(10L, CONFIRM_GRAPH, null, 1L), WORKFLOW_DISABLED);
        // 断言：都没有创建运行
        verify(workflowRunMapper, never()).insert(any(AiWorkflowRunDO.class));
    }

    @Test
    public void testDebugWorkflowNode_success() {
        // mock 数据：自己的工作流；试跑结束节点
        when(workflowService.validateWorkflowOwner(10L, 1L)).thenReturn(new AiWorkflowDO().setId(10L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setUserId(1L));
        when(workflowRunExecutor.debugNode(eq(1L), eq(1L), argThat(node -> "end".equals(node.getId())), eq(ImmutableMap.of("confirm_1", ImmutableMap.of("approved", true)))))
                .thenReturn(new AiWorkflowRunExecutor.NodeDebugResult(true, ImmutableMap.of("a", 1), ImmutableMap.of("approved", true), null, 12L));

        // 调用：不创建运行
        AiWorkflowNodeDebugRespVO result = TenantUtils.execute(1L, () -> workflowRunService.debugWorkflowNode(new AiWorkflowNodeDebugReqVO()
                .setWorkflowId(10L).setGraph(CONFIRM_GRAPH).setNodeKey("end").setState(ImmutableMap.of("confirm_1", ImmutableMap.of("approved", true))), 1L));
        assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), result.getStatus());
        assertEquals(ImmutableMap.of("approved", true), result.getOutputs());
        assertEquals(12L, result.getDuration());
        verify(workflowRunMapper, never()).insert(any(AiWorkflowRunDO.class));
    }

    @Test
    public void testDebugWorkflowNode_invalid() {
        when(workflowService.validateWorkflowOwner(10L, 1L)).thenReturn(new AiWorkflowDO().setId(10L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setUserId(1L));
        AiWorkflowNodeDebugReqVO reqVO = new AiWorkflowNodeDebugReqVO().setWorkflowId(10L).setGraph(CONFIRM_GRAPH);

        // 节点不存在；开始、人工确认节点不支持试跑
        assertServiceException(() -> workflowRunService.debugWorkflowNode(reqVO.setNodeKey("ghost"), 1L), WORKFLOW_GRAPH_INVALID, "节点(ghost)不存在");
        assertServiceException(() -> workflowRunService.debugWorkflowNode(reqVO.setNodeKey("start"), 1L), WORKFLOW_NODE_DEBUG_NOT_SUPPORTED, "开始");
        assertServiceException(() -> workflowRunService.debugWorkflowNode(reqVO.setNodeKey("confirm_1"), 1L), WORKFLOW_NODE_DEBUG_NOT_SUPPORTED, "人工确认");
        // 已停用：不能试跑
        when(workflowService.validateWorkflowOwner(10L, 1L)).thenReturn(new AiWorkflowDO().setId(10L)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()).setUserId(1L));
        assertServiceException(() -> workflowRunService.debugWorkflowNode(reqVO.setNodeKey("end"), 1L), WORKFLOW_DISABLED);
        verify(workflowRunExecutor, never()).debugNode(any(), any(), any(), any());
    }

    @Test
    public void testDebugWorkflowNode_configInvalid() {
        // mock 数据：自己的工作流
        when(workflowService.validateWorkflowOwner(10L, 1L)).thenReturn(new AiWorkflowDO().setId(10L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setUserId(1L));
        // 准备参数：大模型节点开了结构化输出，没有填 JSON Schema
        String graph = "{\"nodes\":[{\"id\":\"llm_1\",\"type\":\"llm\",\"data\":{\"config\":{\"modelId\":1,\"userPrompt\":\"hi\","
                + "\"structuredOutput\":{\"enabled\":true}}}}]}";
        AiWorkflowNodeDebugReqVO reqVO = new AiWorkflowNodeDebugReqVO().setWorkflowId(10L).setGraph(graph).setNodeKey("llm_1");

        // 调用，并断言异常：与完整校验同一口径
        assertServiceException(() -> workflowRunService.debugWorkflowNode(reqVO, 1L), WORKFLOW_GRAPH_INVALID,
                "节点(llm_1)的结构化输出的 JSON Schema 不能为空");
        // 断言：没有执行节点
        verify(workflowRunExecutor, never()).debugNode(any(), any(), any(), any());
    }

    @Test
    public void testDebugWorkflowNode_onlyValidateNode() {
        // mock 数据：自己的工作流
        when(workflowService.validateWorkflowOwner(10L, 1L)).thenReturn(new AiWorkflowDO().setId(10L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setUserId(1L));
        // 准备参数：图里没有开始、结束节点和连线，另一个节点配置不完整；引用的上游节点不在图里，由手填的输出提供
        String graph = "{\"nodes\":[{\"id\":\"llm_1\",\"type\":\"llm\",\"data\":{\"config\":{\"modelId\":1,\"userPrompt\":\"{{up.text}}\"}}},"
                + "{\"id\":\"llm_2\",\"type\":\"llm\",\"data\":{\"config\":{}}}]}";
        Map<String, Object> state = ImmutableMap.of("up", ImmutableMap.of("text", "hi"));
        AiWorkflowNodeDebugReqVO reqVO = new AiWorkflowNodeDebugReqVO().setWorkflowId(10L).setGraph(graph)
                .setNodeKey("llm_1").setState(state);
        // mock 方法
        when(workflowRunExecutor.debugNode(eq(1L), eq(1L), argThat(node -> "llm_1".equals(node.getId())), eq(state)))
                .thenReturn(new AiWorkflowRunExecutor.NodeDebugResult(true, ImmutableMap.of(), ImmutableMap.of("text", "ok"), null, 5L));

        // 调用
        AiWorkflowNodeDebugRespVO result = TenantUtils.execute(1L, () -> workflowRunService.debugWorkflowNode(reqVO, 1L));
        // 断言
        assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), result.getStatus());
        assertEquals(ImmutableMap.of("text", "ok"), result.getOutputs());
    }

    @Test
    public void testExecuteWorkflow_version() {
        // mock 数据：线上版本 v3
        when(workflowService.validateWorkflowUsable(10L, 2L)).thenReturn(new AiWorkflowDO().setId(10L).setVersion(3)
                .setGraph("{\"draft\":true}"));
        when(workflowService.getWorkflowVersion(10L, 3)).thenReturn(new AiWorkflowVersionDO().setWorkflowId(10L)
                .setVersion(3).setGraph(CONFIRM_GRAPH));

        // 调用
        TenantUtils.execute(1L, () -> workflowRunService.executeWorkflow(10L, null, 2L));
        // 断言：正式运行只记录版本号，不保存图；执行的是版本的图而不是草稿
        verify(workflowRunMapper).insert(argThat((AiWorkflowRunDO run) -> Integer.valueOf(3).equals(run.getVersion())
                && run.getGraph() == null && Long.valueOf(2L).equals(run.getUserId())));
        verify(workflowRunExecutor).submit(any(), argThat(runGraph -> runGraph.getNodeMap().containsKey("confirm_1")));
    }

    @Test
    public void testExecuteWorkflow_notUsable() {
        // 没有发布：不能正式运行
        when(workflowService.validateWorkflowUsable(10L, 1L)).thenThrow(exception(WORKFLOW_NOT_PUBLISHED));
        assertServiceException(() -> workflowRunService.executeWorkflow(10L, null, 1L), WORKFLOW_NOT_PUBLISHED);
        // 版本读不到：不能正式运行
        when(workflowService.validateWorkflowUsable(11L, 1L)).thenReturn(new AiWorkflowDO().setId(11L).setVersion(1));
        assertServiceException(() -> workflowRunService.executeWorkflow(11L, null, 1L), WORKFLOW_VERSION_NOT_EXISTS);
        verify(workflowRunMapper, never()).insert(any(AiWorkflowRunDO.class));
    }

    @Test
    public void testGetWorkflowRunGraph() {
        // 草稿调试：取运行上保存的图
        assertEquals(CONFIRM_GRAPH, workflowRunService.getWorkflowRunGraph(
                new AiWorkflowRunDO().setWorkflowId(10L).setGraph(CONFIRM_GRAPH)));
        // 正式运行：按版本号取版本的图；版本读不到时为空
        when(workflowService.getWorkflowVersion(10L, 3)).thenReturn(new AiWorkflowVersionDO().setGraph("{\"v\":3}"));
        assertEquals("{\"v\":3}", workflowRunService.getWorkflowRunGraph(new AiWorkflowRunDO().setWorkflowId(10L).setVersion(3)));
        assertNull(workflowRunService.getWorkflowRunGraph(new AiWorkflowRunDO().setWorkflowId(10L).setVersion(4)));
    }

    @Test
    public void testValidateWorkflowRunAccessible() {
        // mock 数据：用户 2 在用户 1 的工作流上触发的运行，已结束
        AiWorkflowRunDO run = new AiWorkflowRunDO().setId(1L).setWorkflowId(10L).setUserId(2L)
                .setStatus(AiWorkflowRunStatusEnum.SUCCESS.getStatus()).setStartTime(LocalDateTime.now());
        when(workflowRunMapper.selectById(1L)).thenReturn(run);
        when(workflowService.getWorkflow(10L)).thenReturn(new AiWorkflowDO().setId(10L).setUserId(1L));

        // 触发用户本人、工作流所有者、管理员可以访问；其他用户不可以
        assertSame(run, workflowRunService.validateWorkflowRunAccessible(1L, 2L, false));
        assertSame(run, workflowRunService.validateWorkflowRunAccessible(1L, 1L, false));
        assertSame(run, workflowRunService.validateWorkflowRunAccessible(1L, 3L, true));
        assertServiceException(() -> workflowRunService.validateWorkflowRunAccessible(1L, 3L, false), WORKFLOW_RUN_NOT_OWNER);
        // 工作流已删除：只有触发用户本人、管理员可以访问
        when(workflowService.getWorkflow(10L)).thenReturn(null);
        assertServiceException(() -> workflowRunService.validateWorkflowRunAccessible(1L, 1L, false), WORKFLOW_RUN_NOT_OWNER);
    }

    // ========== 停止 ==========

    @Test
    public void testStopWorkflowRun_running() throws Exception {
        when(workflowRunMapper.selectById(1L)).thenReturn(run(RUN_RUNNING));
        when(workflowRunMapper.updateForFinishByIdAndStatusIn(eq(1L), eq(RUN_STOPPABLE), any())).thenReturn(1);

        try (MockedStatic<SpringUtil> ignored = mockSelf()) {
            workflowRunService.stopWorkflowRun(1L);
        }

        // 先在事务方法中提交运行、运行中节点运行的已取消，再通知运行线程
        InOrder inOrder = inOrder(workflowRunMapper, workflowNodeRunMapper, workflowRunExecutor);
        inOrder.verify(workflowRunMapper).updateForFinishByIdAndStatusIn(eq(1L), eq(RUN_STOPPABLE),
                argThat(update -> AiWorkflowRunStatusEnum.CANCELED.getStatus().equals(update.getStatus())));
        inOrder.verify(workflowNodeRunMapper).updateListByRunIdAndStatus(eq(1L), eq(NODE_WAITING),
                argThat(update -> AiWorkflowNodeRunStatusEnum.CANCELED.getStatus().equals(update.getStatus())));
        inOrder.verify(workflowNodeRunMapper).updateListByRunIdAndStatus(eq(1L), eq(NODE_RUNNING),
                argThat(update -> AiWorkflowNodeRunStatusEnum.CANCELED.getStatus().equals(update.getStatus())));
        inOrder.verify(workflowRunExecutor).cancel(1L);
        // 事务边界：停止入口不开事务，已取消在独立的事务方法中提交
        assertNull(AiWorkflowRunServiceImpl.class.getMethod("stopWorkflowRun", Long.class).getAnnotation(Transactional.class));
        assertNotNull(AiWorkflowRunServiceImpl.class.getMethod("cancelWorkflowRun", AiWorkflowRunDO.class)
                .getAnnotation(Transactional.class));
    }

    @Test
    public void testStopWorkflowRun_switchedToWaiting() {
        // 读到运行中后，运行挂起为等待确认（或反过来提交确认）：条件同时覆盖两种状态，仍然停止成功，而不是提示已结束
        when(workflowRunMapper.selectById(1L)).thenReturn(run(RUN_RUNNING));
        when(workflowRunMapper.updateForFinishByIdAndStatusIn(eq(1L), argThat(statuses ->
                statuses.contains(RUN_RUNNING) && statuses.contains(RUN_WAITING)), any())).thenReturn(1);

        try (MockedStatic<SpringUtil> ignored = mockSelf()) {
            workflowRunService.stopWorkflowRun(1L);
        }

        verify(workflowRunExecutor).cancel(1L);
    }

    @Test
    public void testStopWorkflowRun_finished() {
        // 读取后运行已结束：条件更新不命中，提示已结束，不通知运行线程
        when(workflowRunMapper.selectById(1L)).thenReturn(run(RUN_RUNNING));

        try (MockedStatic<SpringUtil> ignored = mockSelf()) {
            ServiceException ex = assertThrows(ServiceException.class, () -> workflowRunService.stopWorkflowRun(1L));
            assertEquals(WORKFLOW_RUN_NOT_RUNNING.getCode(), ex.getCode());
        }

        verify(workflowNodeRunMapper, never()).updateListByRunIdAndStatus(anyLong(), any(), any());
        verify(workflowRunExecutor, never()).cancel(anyLong());
    }

    @Test
    public void testStopWorkflowRun_confirmExpired() {
        // 等待确认已超时：查询时改为失败（独立事务，已提交），停止提示已结束，不通知运行线程
        AiWorkflowRunDO failedRun = run(AiWorkflowRunStatusEnum.FAILED.getStatus());
        when(workflowRunMapper.selectById(1L)).thenReturn(run(RUN_WAITING), failedRun);
        when(workflowNodeRunMapper.selectFirstByRunIdAndStatus(1L, NODE_WAITING)).thenReturn(waitingNodeRun(System.currentTimeMillis() - 1000));
        when(workflowRunMapper.updateForFinishByIdAndStatus(eq(1L), eq(RUN_WAITING), any())).thenReturn(1);
        when(workflowNodeRunMapper.updateByIdAndStatus(eq(10L), eq(NODE_WAITING), any())).thenReturn(1);

        try (MockedStatic<SpringUtil> ignored = mockSelf()) {
            ServiceException ex = assertThrows(ServiceException.class, () -> workflowRunService.stopWorkflowRun(1L));
            assertEquals(WORKFLOW_RUN_NOT_RUNNING.getCode(), ex.getCode());
        }

        verify(workflowRunMapper).updateForFinishByIdAndStatus(eq(1L), eq(RUN_WAITING),
                argThat(update -> AiWorkflowRunStatusEnum.FAILED.getStatus().equals(update.getStatus())));
        verify(workflowRunExecutor, never()).cancel(anyLong());
    }

    // ========== 等待确认超时 ==========

    @Test
    public void testExpireWorkflowRunIfTimeout_nextWait() {
        // 读到已超时的等待后，运行被提交确认、又在下一个确认节点挂起：运行条件更新命中新的等待，但读到的节点运行已不在等待确认
        when(workflowNodeRunMapper.selectFirstByRunIdAndStatus(1L, NODE_WAITING)).thenReturn(waitingNodeRun(System.currentTimeMillis() - 1000));
        when(workflowRunMapper.updateForFinishByIdAndStatus(eq(1L), eq(RUN_WAITING), any())).thenReturn(1);
        when(workflowNodeRunMapper.updateByIdAndStatus(eq(10L), eq(NODE_WAITING), any())).thenReturn(0);
        TransactionStatus transactionStatus = mock(TransactionStatus.class);

        try (MockedStatic<TransactionAspectSupport> transactionMock = mockStatic(TransactionAspectSupport.class)) {
            transactionMock.when(TransactionAspectSupport::currentTransactionStatus).thenReturn(transactionStatus);
            assertFalse(workflowRunService.expireWorkflowRunIfTimeout(run(RUN_WAITING)));
        }

        // 回滚，不终结新的等待
        verify(transactionStatus).setRollbackOnly();
        verify(workflowNodeRunMapper, never()).updateListByRunIdAndStatus(anyLong(), any(), any());
    }

    @Test
    public void testExpireWorkflowRunIfTimeout_noWaitingNodeRun() {
        // 读不到等待确认的节点运行（已被提交确认或停止）：不处理，不按超时终结
        assertFalse(workflowRunService.expireWorkflowRunIfTimeout(run(RUN_WAITING)));

        verify(workflowRunMapper, never()).updateForFinishByIdAndStatus(anyLong(), any(), any());
    }

    @Test
    public void testExpireWorkflowRunIfTimeout_notExpired() {
        when(workflowNodeRunMapper.selectFirstByRunIdAndStatus(1L, NODE_WAITING)).thenReturn(waitingNodeRun(System.currentTimeMillis() + 60_000L));

        assertFalse(workflowRunService.expireWorkflowRunIfTimeout(run(RUN_WAITING)));

        verify(workflowRunMapper, never()).updateForFinishByIdAndStatus(anyLong(), any(), any());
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
    public void testConfirmWorkflowRun_success() {
        // 运行改为运行中但保留检查点（由运行线程领取时清空），确认结果写入节点运行，再转交运行线程
        AiWorkflowRunDO run = mockWaitingRun();
        when(workflowRunMapper.updateByIdAndStatus(eq(1L), eq(RUN_WAITING), any())).thenReturn(1);
        when(workflowNodeRunMapper.updateByIdAndStatus(eq(10L), eq(NODE_WAITING), any())).thenReturn(1);

        try (MockedStatic<SpringUtil> ignored = mockSelf()) {
            workflowRunService.confirmWorkflowRun(confirmReqVO(), 2L);
        }

        InOrder inOrder = inOrder(workflowRunMapper, workflowNodeRunMapper, workflowRunExecutor);
        inOrder.verify(workflowRunMapper).updateByIdAndStatus(eq(1L), eq(RUN_WAITING),
                argThat(update -> RUN_RUNNING.equals(update.getStatus())));
        inOrder.verify(workflowNodeRunMapper).updateByIdAndStatus(eq(10L), eq(NODE_WAITING), argThat(update ->
                NODE_RUNNING.equals(update.getStatus()) && Boolean.TRUE.equals(update.getOutputs().get("approved"))
                        && Long.valueOf(2L).equals(update.getOutputs().get(AiWorkflowGraphParser.OUTPUT_CONFIRM_USER_ID))));
        inOrder.verify(workflowRunExecutor).resume(eq(run), any(), eq("{}"));
        verify(workflowRunMapper, never()).updateForFinishByIdAndStatus(anyLong(), any(), any());
        verify(workflowRunMapper, never()).updateCheckpointToNullByIdAndStatusAndCheckpoint(anyLong(), any(), any());
    }

    @Test
    public void testConfirmWorkflowRun_rejected() {
        // 转交运行线程被拒绝：退回等待确认（检查点仍在、未被领取），丢弃确认结果，提示稍后重新提交
        mockWaitingRun();
        when(workflowRunMapper.updateByIdAndStatus(eq(1L), eq(RUN_WAITING), any())).thenReturn(1);
        when(workflowNodeRunMapper.updateByIdAndStatus(eq(10L), eq(NODE_WAITING), any())).thenReturn(1);
        doThrow(new RejectedExecutionException()).when(workflowRunExecutor).resume(any(), any(), any());
        when(workflowRunMapper.updateByIdAndStatusAndCheckpoint(eq(1L), eq(RUN_RUNNING), eq("{}"), any())).thenReturn(1);
        when(workflowNodeRunMapper.updateForRevertByIdAndStatus(eq(10L), eq(NODE_RUNNING), any())).thenReturn(1);

        try (MockedStatic<SpringUtil> ignored = mockSelf()) {
            ServiceException ex = assertThrows(ServiceException.class, () -> workflowRunService.confirmWorkflowRun(confirmReqVO(), 2L));
            assertEquals(WORKFLOW_EXECUTE_FAIL.getCode(), ex.getCode());
        }

        // 退回绑定本次等待的检查点：运行已进入下一次等待时不命中
        verify(workflowRunMapper).updateByIdAndStatusAndCheckpoint(eq(1L), eq(RUN_RUNNING), eq("{}"),
                argThat(update -> RUN_WAITING.equals(update.getStatus())));
        verify(workflowNodeRunMapper).updateForRevertByIdAndStatus(eq(10L), eq(NODE_RUNNING),
                argThat(update -> NODE_WAITING.equals(update.getStatus())));
        // 不改为失败
        verify(workflowNodeRunMapper, never()).updateListByRunIdAndStatus(anyLong(), any(), any());
    }

    @Test
    public void testConfirmWorkflowRun_rejectedAfterStopped() {
        // 转交运行线程被拒绝；此时运行已被停止（或已被领取）：不退回，节点运行不再改动
        mockWaitingRun();
        when(workflowRunMapper.updateByIdAndStatus(eq(1L), eq(RUN_WAITING), any())).thenReturn(1);
        when(workflowNodeRunMapper.updateByIdAndStatus(eq(10L), eq(NODE_WAITING), any())).thenReturn(1);
        doThrow(new RejectedExecutionException()).when(workflowRunExecutor).resume(any(), any(), any());
        when(workflowRunMapper.updateByIdAndStatusAndCheckpoint(eq(1L), eq(RUN_RUNNING), eq("{}"), any())).thenReturn(0);

        try (MockedStatic<SpringUtil> ignored = mockSelf()) {
            workflowRunService.confirmWorkflowRun(confirmReqVO(), 2L);
        }

        verify(workflowNodeRunMapper, never()).updateForRevertByIdAndStatus(anyLong(), any(), any());
        verify(workflowNodeRunMapper, never()).updateListByRunIdAndStatus(anyLong(), any(), any());
    }

    // ========== 恢复执行 ==========

    @Test
    public void testClaimWorkflowRunResume() {
        // 运行中并且检查点仍是请求带的时清空检查点，先到者领取（检查点按请求带的内容绑定，不是只判断非空）
        when(workflowRunMapper.updateCheckpointToNullByIdAndStatusAndCheckpoint(1L, RUN_RUNNING, "cp-a")).thenReturn(1, 0);

        assertTrue(workflowRunService.claimWorkflowRunResume(1L, "cp-a"));
        assertFalse(workflowRunService.claimWorkflowRunResume(1L, "cp-a"));
    }

    // ========== 挂起 ==========

    @Test
    public void testWaitWorkflowRun() throws Exception {
        // 同一条更新中改为等待确认并写入检查点，再插入等待确认的节点运行；同一事务
        when(workflowRunMapper.updateByIdAndStatus(eq(1L), eq(RUN_RUNNING), any())).thenReturn(1);
        AiWorkflowNodeRunDO nodeRun = new AiWorkflowNodeRunDO().setRunId(1L).setStatus(NODE_WAITING);

        assertTrue(workflowRunService.waitWorkflowRun(1L, "cp-a", nodeRun));

        InOrder inOrder = inOrder(workflowRunMapper, workflowNodeRunMapper);
        inOrder.verify(workflowRunMapper).updateByIdAndStatus(eq(1L), eq(RUN_RUNNING),
                argThat(update -> RUN_WAITING.equals(update.getStatus()) && "cp-a".equals(update.getCheckpoint())));
        inOrder.verify(workflowNodeRunMapper).insert(nodeRun);
        assertNotNull(AiWorkflowRunServiceImpl.class.getMethod("waitWorkflowRun", Long.class, String.class,
                AiWorkflowNodeRunDO.class).getAnnotation(Transactional.class));
    }

    @Test
    public void testWaitWorkflowRun_stopped() {
        // 停止先到：不写检查点、不插入
        assertFalse(workflowRunService.waitWorkflowRun(1L, "cp-a", new AiWorkflowNodeRunDO()));

        verify(workflowNodeRunMapper, never()).insert(any(AiWorkflowNodeRunDO.class));
    }

    // ========== 辅助 ==========

    private MockedStatic<SpringUtil> mockSelf() {
        MockedStatic<SpringUtil> springUtilMock = mockStatic(SpringUtil.class);
        springUtilMock.when(() -> SpringUtil.getBean(AiWorkflowRunServiceImpl.class)).thenReturn(workflowRunService);
        return springUtilMock;
    }

    /**
     * 等待确认的运行（带检查点）、未超时的确认节点运行
     */
    private AiWorkflowRunDO mockWaitingRun() {
        AiWorkflowRunDO run = run(RUN_WAITING).setGraph(CONFIRM_GRAPH).setCheckpoint("{}");
        AiWorkflowNodeRunDO nodeRun = waitingNodeRun(System.currentTimeMillis() + 60_000L);
        when(workflowRunMapper.selectById(1L)).thenReturn(run);
        when(workflowNodeRunMapper.selectFirstByRunIdAndStatus(1L, NODE_WAITING)).thenReturn(nodeRun);
        when(workflowNodeRunMapper.selectByRunIdAndNodeKeyAndIterationIndex(1L, "confirm_1", AiWorkflowNodeRunDO.ITERATION_INDEX_NONE)).thenReturn(nodeRun);
        return run;
    }

    private static AiWorkflowRunConfirmReqVO confirmReqVO() {
        AiWorkflowRunConfirmReqVO reqVO = new AiWorkflowRunConfirmReqVO();
        reqVO.setRunId(1L);
        reqVO.setNodeKey("confirm_1");
        reqVO.setValues(Collections.<String, Object>singletonMap("approved", true));
        return reqVO;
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

    // ========== 实际数据库 ==========

    /**
     * 在 H2 中验证状态守卫的条件更新
     *
     * 与外层用例的差异：外层 Mapper 为 mock，只能核对调用参数；本类用真实 Mapper 与 Spring 事务，
     * 从 Service 入口放入状态不符的记录，断言条件更新不命中、数据不变，以及事务内后一步不命中时前一步回滚
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AiWorkflowRunServiceImpl.class, TransactionAutoConfiguration.class})
    class DbTest extends BaseDbUnitTest {

        // 与外层的 mock 同名：本类内是 Spring 容器中的真实实现
        @Resource
        private AiWorkflowRunServiceImpl workflowRunService;
        @Resource
        private AiWorkflowRunMapper workflowRunMapper;
        @Resource
        private AiWorkflowNodeRunMapper workflowNodeRunMapper;

        @MockitoBean
        private AiWorkflowService workflowService;
        @MockitoBean
        private AiWorkflowRunExecutor workflowRunExecutor;

        @Test
        public void testStopWorkflowRun_waiting() {
            // mock 数据：等待确认的运行（带检查点），其等待确认、运行中、已成功的节点运行，以及另一个运行的等待确认节点运行
            AiWorkflowRunDO run = insertRun(RUN_WAITING, "cp");
            AiWorkflowNodeRunDO waitingNodeRun = insertNodeRun(run.getId(), "confirm_1", NODE_WAITING, futureInputs());
            AiWorkflowNodeRunDO runningNodeRun = insertNodeRun(run.getId(), "loop_1", NODE_RUNNING, null);
            AiWorkflowNodeRunDO successNodeRun = insertNodeRun(run.getId(), "start",
                    AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), null);
            AiWorkflowRunDO otherRun = insertRun(RUN_WAITING, "cp-other");
            AiWorkflowNodeRunDO otherNodeRun = insertNodeRun(otherRun.getId(), "confirm_1", NODE_WAITING, futureInputs());

            // 调用
            workflowRunService.stopWorkflowRun(run.getId());
            // 断言：运行改为已取消并清空检查点，本运行等待确认、运行中的节点运行改为已取消
            AiWorkflowRunDO dbRun = workflowRunMapper.selectById(run.getId());
            assertEquals(AiWorkflowRunStatusEnum.CANCELED.getStatus(), dbRun.getStatus());
            assertNull(dbRun.getCheckpoint());
            assertEquals(AiWorkflowNodeRunStatusEnum.CANCELED.getStatus(), workflowNodeRunMapper.selectById(waitingNodeRun.getId()).getStatus());
            assertEquals(AiWorkflowNodeRunStatusEnum.CANCELED.getStatus(), workflowNodeRunMapper.selectById(runningNodeRun.getId()).getStatus());
            // 断言：已结束的节点运行、其它运行不受影响
            assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), workflowNodeRunMapper.selectById(successNodeRun.getId()).getStatus());
            assertEquals(RUN_WAITING, workflowRunMapper.selectById(otherRun.getId()).getStatus());
            assertEquals("cp-other", workflowRunMapper.selectById(otherRun.getId()).getCheckpoint());
            assertEquals(NODE_WAITING, workflowNodeRunMapper.selectById(otherNodeRun.getId()).getStatus());
            verify(workflowRunExecutor).cancel(run.getId());
        }

        @Test
        public void testCancelWorkflowRun_finished() {
            // mock 数据：读到运行中后，运行已成功结束
            AiWorkflowRunDO run = insertRun(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), "cp");
            AiWorkflowNodeRunDO nodeRun = insertNodeRun(run.getId(), "loop_1", NODE_RUNNING, null);
            // 准备参数：读取时的快照仍为运行中
            AiWorkflowRunDO snapshot = workflowRunMapper.selectById(run.getId()).setStatus(RUN_RUNNING);

            // 调用，并断言异常
            assertServiceException(() -> workflowRunService.cancelWorkflowRun(snapshot), WORKFLOW_RUN_NOT_RUNNING);
            // 断言：运行、节点运行都没有改
            AiWorkflowRunDO dbRun = workflowRunMapper.selectById(run.getId());
            assertEquals(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), dbRun.getStatus());
            assertEquals("cp", dbRun.getCheckpoint());
            assertEquals(NODE_RUNNING, workflowNodeRunMapper.selectById(nodeRun.getId()).getStatus());
        }

        @Test
        public void testExpireWorkflowRunIfTimeout_success() {
            // mock 数据：等待确认已超时的运行，以及运行中的循环节点运行
            AiWorkflowRunDO run = insertRun(RUN_WAITING, "cp");
            AiWorkflowNodeRunDO waitingNodeRun = insertNodeRun(run.getId(), "confirm_1", NODE_WAITING,
                    expireInputs(System.currentTimeMillis() - 1000));
            AiWorkflowNodeRunDO runningNodeRun = insertNodeRun(run.getId(), "loop_1", NODE_RUNNING, null);

            // 调用
            boolean expired = workflowRunService.expireWorkflowRunIfTimeout(workflowRunMapper.selectById(run.getId()));
            // 断言：运行改为失败并清空检查点，节点运行都改为失败
            assertTrue(expired);
            AiWorkflowRunDO dbRun = workflowRunMapper.selectById(run.getId());
            assertEquals(AiWorkflowRunStatusEnum.FAILED.getStatus(), dbRun.getStatus());
            assertEquals(AiWorkflowRunServiceImpl.CONFIRM_TIMEOUT_ERROR_MESSAGE, dbRun.getErrorMessage());
            assertNull(dbRun.getCheckpoint());
            assertEquals(AiWorkflowNodeRunStatusEnum.FAILED.getStatus(), workflowNodeRunMapper.selectById(waitingNodeRun.getId()).getStatus());
            assertEquals(AiWorkflowNodeRunStatusEnum.FAILED.getStatus(), workflowNodeRunMapper.selectById(runningNodeRun.getId()).getStatus());
        }

        @Test
        public void testExpireWorkflowRunIfTimeout_confirmedFirst() {
            // mock 数据：读到等待确认后，运行已被提交确认改为运行中，节点运行仍是超时的等待确认
            AiWorkflowRunDO run = insertRun(RUN_RUNNING, "cp");
            AiWorkflowNodeRunDO nodeRun = insertNodeRun(run.getId(), "confirm_1", NODE_WAITING,
                    expireInputs(System.currentTimeMillis() - 1000));
            // 准备参数：读取时的快照仍为等待确认
            AiWorkflowRunDO snapshot = workflowRunMapper.selectById(run.getId()).setStatus(RUN_WAITING);

            // 调用
            boolean expired = workflowRunService.expireWorkflowRunIfTimeout(snapshot);
            // 断言：运行的状态条件不命中，运行、节点运行都没有改
            assertFalse(expired);
            AiWorkflowRunDO dbRun = workflowRunMapper.selectById(run.getId());
            assertEquals(RUN_RUNNING, dbRun.getStatus());
            assertEquals("cp", dbRun.getCheckpoint());
            assertEquals(NODE_WAITING, workflowNodeRunMapper.selectById(nodeRun.getId()).getStatus());
        }

        @Test
        public void testConfirmWorkflowRun_success() {
            // mock 数据：等待确认的运行（带检查点）、未超时的确认节点运行
            AiWorkflowRunDO run = insertRun(RUN_WAITING, "cp");
            AiWorkflowNodeRunDO nodeRun = insertNodeRun(run.getId(), "confirm_1", NODE_WAITING, futureInputs());
            // 准备参数
            AiWorkflowRunConfirmReqVO reqVO = confirmReqVO();
            reqVO.setRunId(run.getId());

            // 调用
            workflowRunService.confirmWorkflowRun(reqVO, 100L);
            // 断言：运行改为运行中、检查点保留到运行线程领取；确认结果写入节点运行
            AiWorkflowRunDO dbRun = workflowRunMapper.selectById(run.getId());
            assertEquals(RUN_RUNNING, dbRun.getStatus());
            assertEquals("cp", dbRun.getCheckpoint());
            AiWorkflowNodeRunDO dbNodeRun = workflowNodeRunMapper.selectById(nodeRun.getId());
            assertEquals(NODE_RUNNING, dbNodeRun.getStatus());
            assertEquals(true, dbNodeRun.getOutputs().get("approved"));
            verify(workflowRunExecutor).resume(any(), any(), eq("cp"));
        }

        @Test
        public void testConfirmWorkflowRun_rejectedThenReverted() {
            // mock 数据：等待确认的运行、未超时的确认节点运行
            AiWorkflowRunDO run = insertRun(RUN_WAITING, "cp");
            AiWorkflowNodeRunDO nodeRun = insertNodeRun(run.getId(), "confirm_1", NODE_WAITING, futureInputs());
            // 准备参数
            AiWorkflowRunConfirmReqVO reqVO = confirmReqVO();
            reqVO.setRunId(run.getId());
            // mock 方法：运行线程不接受
            doThrow(new RejectedExecutionException()).when(workflowRunExecutor).resume(any(), any(), any());

            // 调用，并断言异常
            assertServiceException(() -> workflowRunService.confirmWorkflowRun(reqVO, 100L), WORKFLOW_EXECUTE_FAIL,
                    "当前无法继续运行，请稍后重新提交");
            // 断言：退回等待确认，检查点不变，确认结果被丢弃
            AiWorkflowRunDO dbRun = workflowRunMapper.selectById(run.getId());
            assertEquals(RUN_WAITING, dbRun.getStatus());
            assertEquals("cp", dbRun.getCheckpoint());
            AiWorkflowNodeRunDO dbNodeRun = workflowNodeRunMapper.selectById(nodeRun.getId());
            assertEquals(NODE_WAITING, dbNodeRun.getStatus());
            assertNull(dbNodeRun.getOutputs());
        }

        @Test
        public void testResumeWaitingRun_notWaiting() {
            // mock 数据：运行已被其它提交改为运行中
            AiWorkflowRunDO run = insertRun(RUN_RUNNING, "cp");
            AiWorkflowNodeRunDO nodeRun = insertNodeRun(run.getId(), "confirm_1", NODE_WAITING, futureInputs());

            // 调用，并断言异常
            assertServiceException(() -> workflowRunService.resumeWaitingRun(run.getId(), nodeRun.getId(),
                    Collections.singletonMap("approved", true)), WORKFLOW_RUN_NOT_WAITING);
            // 断言：节点运行没有写入确认结果
            AiWorkflowNodeRunDO dbNodeRun = workflowNodeRunMapper.selectById(nodeRun.getId());
            assertEquals(NODE_WAITING, dbNodeRun.getStatus());
            assertNull(dbNodeRun.getOutputs());
        }

        @Test
        public void testRevertResumedRun_checkpointClaimed() {
            // mock 数据：运行中，检查点已是下一次等待的
            AiWorkflowRunDO run = insertRun(RUN_RUNNING, "cp-next");
            AiWorkflowNodeRunDO nodeRun = insertNodeRun(run.getId(), "confirm_1", NODE_RUNNING, null);

            // 调用
            boolean reverted = workflowRunService.revertResumedRun(run.getId(), nodeRun.getId(), "cp");
            // 断言：检查点条件不命中，运行、节点运行都没有改
            assertFalse(reverted);
            assertEquals(RUN_RUNNING, workflowRunMapper.selectById(run.getId()).getStatus());
            assertEquals(NODE_RUNNING, workflowNodeRunMapper.selectById(nodeRun.getId()).getStatus());
        }

        @Test
        public void testRevertResumedRun_nodeRunFinishedRollback() {
            // mock 数据：运行中且检查点仍是本次的，但确认节点运行已结束
            AiWorkflowRunDO run = insertRun(RUN_RUNNING, "cp");
            AiWorkflowNodeRunDO nodeRun = insertNodeRun(run.getId(), "confirm_1",
                    AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), null);

            // 调用
            boolean reverted = workflowRunService.revertResumedRun(run.getId(), nodeRun.getId(), "cp");
            // 断言：节点运行的条件不命中，已退回的运行随事务回滚，仍为运行中
            assertFalse(reverted);
            assertEquals(RUN_RUNNING, workflowRunMapper.selectById(run.getId()).getStatus());
            assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), workflowNodeRunMapper.selectById(nodeRun.getId()).getStatus());
        }

        @Test
        public void testClaimWorkflowRunResume() {
            // mock 数据：运行中待领取的运行、已进入下一次等待（检查点已换）的运行、已取消的运行
            AiWorkflowRunDO run = insertRun(RUN_RUNNING, "cp");
            AiWorkflowRunDO nextRun = insertRun(RUN_RUNNING, "cp-next");
            AiWorkflowRunDO canceledRun = insertRun(AiWorkflowRunStatusEnum.CANCELED.getStatus(), "cp");

            // 调用：按正确检查点领取两次，按旧检查点领取已换检查点的运行，以及领取已取消的运行
            boolean claimed = workflowRunService.claimWorkflowRunResume(run.getId(), "cp");
            boolean claimedAgain = workflowRunService.claimWorkflowRunResume(run.getId(), "cp");
            boolean staleClaimed = workflowRunService.claimWorkflowRunResume(nextRun.getId(), "cp");
            boolean canceledClaimed = workflowRunService.claimWorkflowRunResume(canceledRun.getId(), "cp");
            // 断言：只有第一次领取命中并清空检查点
            assertTrue(claimed);
            assertFalse(claimedAgain);
            assertNull(workflowRunMapper.selectById(run.getId()).getCheckpoint());
            // 断言：旧检查点不命中，当前检查点、状态不变
            assertFalse(staleClaimed);
            AiWorkflowRunDO dbNextRun = workflowRunMapper.selectById(nextRun.getId());
            assertEquals("cp-next", dbNextRun.getCheckpoint());
            assertEquals(RUN_RUNNING, dbNextRun.getStatus());
            // 断言：已取消的不命中、检查点不变
            assertFalse(canceledClaimed);
            assertEquals("cp", workflowRunMapper.selectById(canceledRun.getId()).getCheckpoint());
        }

        @Test
        public void testWaitWorkflowRun() {
            // mock 数据：运行中的运行、已取消的运行
            AiWorkflowRunDO run = insertRun(RUN_RUNNING, null);
            AiWorkflowRunDO canceledRun = insertRun(AiWorkflowRunStatusEnum.CANCELED.getStatus(), null);
            // 准备参数
            AiWorkflowNodeRunDO nodeRun = buildNodeRun(run.getId(), "confirm_1", NODE_WAITING, futureInputs());
            AiWorkflowNodeRunDO canceledNodeRun = buildNodeRun(canceledRun.getId(), "confirm_1", NODE_WAITING, futureInputs());

            // 调用
            boolean waited = workflowRunService.waitWorkflowRun(run.getId(), "cp-a", nodeRun);
            boolean canceledWaited = workflowRunService.waitWorkflowRun(canceledRun.getId(), "cp-b", canceledNodeRun);
            // 断言：运行中的改为等待确认、写入检查点并插入节点运行；已取消的不写检查点、不插入
            assertTrue(waited);
            AiWorkflowRunDO dbRun = workflowRunMapper.selectById(run.getId());
            assertEquals(RUN_WAITING, dbRun.getStatus());
            assertEquals("cp-a", dbRun.getCheckpoint());
            assertNotNull(workflowNodeRunMapper.selectById(nodeRun.getId()));
            assertFalse(canceledWaited);
            assertNull(workflowRunMapper.selectById(canceledRun.getId()).getCheckpoint());
            assertNull(canceledNodeRun.getId());
        }

        @Test
        public void testUpdateWorkflowRunCheckpoint() {
            // mock 数据：运行中的运行、已取消的运行（带检查点）
            AiWorkflowRunDO run = insertRun(RUN_RUNNING, null);
            AiWorkflowRunDO canceledRun = insertRun(AiWorkflowRunStatusEnum.CANCELED.getStatus(), "cp-old");

            // 调用：写入运行中、已取消的检查点
            workflowRunService.updateWorkflowRunCheckpoint(run.getId(), "cp");
            workflowRunService.updateWorkflowRunCheckpoint(canceledRun.getId(), "cp-new");
            // 断言：写入只对运行中生效
            assertEquals("cp", workflowRunMapper.selectById(run.getId()).getCheckpoint());
            assertEquals("cp-old", workflowRunMapper.selectById(canceledRun.getId()).getCheckpoint());

            // 调用：清空已取消的检查点
            workflowRunService.updateWorkflowRunCheckpoint(canceledRun.getId(), null);
            // 断言：清空不限状态
            assertNull(workflowRunMapper.selectById(canceledRun.getId()).getCheckpoint());
        }

        @Test
        public void testFinishWorkflowNodeRun() {
            // mock 数据：运行中的运行及其运行中、已取消的节点运行；已取消的运行及其运行中的节点运行
            AiWorkflowRunDO run = insertRun(RUN_RUNNING, null);
            AiWorkflowNodeRunDO nodeRun = insertNodeRun(run.getId(), "template_1", NODE_RUNNING, null);
            AiWorkflowNodeRunDO canceledNodeRun = insertNodeRun(run.getId(), "template_2",
                    AiWorkflowNodeRunStatusEnum.CANCELED.getStatus(), null);
            AiWorkflowRunDO canceledRun = insertRun(AiWorkflowRunStatusEnum.CANCELED.getStatus(), null);
            AiWorkflowNodeRunDO stoppedNodeRun = insertNodeRun(canceledRun.getId(), "template_1", NODE_RUNNING, null);
            // 准备参数
            Integer success = AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus();

            // 调用
            int updated = workflowRunService.finishWorkflowNodeRun(run.getId(), nodeRun.getId(),
                    new AiWorkflowNodeRunDO().setStatus(success));
            int canceledUpdated = workflowRunService.finishWorkflowNodeRun(run.getId(), canceledNodeRun.getId(),
                    new AiWorkflowNodeRunDO().setStatus(success));
            int stoppedUpdated = workflowRunService.finishWorkflowNodeRun(canceledRun.getId(), stoppedNodeRun.getId(),
                    new AiWorkflowNodeRunDO().setStatus(success));
            // 断言：只有运行、节点运行都仍为运行中时写入
            assertEquals(1, updated);
            assertEquals(success, workflowNodeRunMapper.selectById(nodeRun.getId()).getStatus());
            assertEquals(0, canceledUpdated);
            assertEquals(AiWorkflowNodeRunStatusEnum.CANCELED.getStatus(), workflowNodeRunMapper.selectById(canceledNodeRun.getId()).getStatus());
            assertEquals(0, stoppedUpdated);
            assertEquals(NODE_RUNNING, workflowNodeRunMapper.selectById(stoppedNodeRun.getId()).getStatus());
        }

        private AiWorkflowRunDO insertRun(Integer status, String checkpoint) {
            AiWorkflowRunDO run = new AiWorkflowRunDO().setWorkflowId(1L).setGraph(CONFIRM_GRAPH).setStatus(status)
                    .setUserId(100L).setStartTime(LocalDateTime.now().minusMinutes(1)).setCheckpoint(checkpoint);
            workflowRunMapper.insert(run);
            return run;
        }

        private AiWorkflowNodeRunDO insertNodeRun(Long runId, String nodeKey, Integer status, Map<String, Object> inputs) {
            AiWorkflowNodeRunDO nodeRun = buildNodeRun(runId, nodeKey, status, inputs);
            workflowNodeRunMapper.insert(nodeRun);
            return nodeRun;
        }

        private AiWorkflowNodeRunDO buildNodeRun(Long runId, String nodeKey, Integer status, Map<String, Object> inputs) {
            return new AiWorkflowNodeRunDO().setRunId(runId).setNodeKey(nodeKey)
                    .setIterationIndex(AiWorkflowNodeRunDO.ITERATION_INDEX_NONE).setStatus(status)
                    .setInputs(inputs).setStartTime(LocalDateTime.now().minusMinutes(1));
        }

        private Map<String, Object> futureInputs() {
            return expireInputs(System.currentTimeMillis() + 60_000L);
        }

        private Map<String, Object> expireInputs(long expireTime) {
            Map<String, Object> inputs = new LinkedHashMap<>();
            inputs.put(AiWorkflowConfirmNodeHandler.INPUT_EXPIRE_TIME, expireTime);
            return inputs;
        }

    }

}
