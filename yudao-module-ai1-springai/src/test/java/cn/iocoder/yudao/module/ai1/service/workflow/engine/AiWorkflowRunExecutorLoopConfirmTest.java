package cn.iocoder.yudao.module.ai1.service.workflow.engine;

import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeRunStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import cn.iocoder.yudao.module.ai1.service.workflow.node.impl.AiWorkflowConditionNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.impl.AiWorkflowConfirmNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.impl.AiWorkflowEndNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.impl.AiWorkflowStartNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.impl.AiWorkflowTemplateNodeHandler;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowRunExecutor} 循环、人工确认的单元测试：真实编译、执行 LangGraph4j 图，数据库用 Mock 记录写入
 *
 * 覆盖：循环 ARRAY / COUNT（体内条件分支）/ 空数组 / 超过最大轮数；人工确认挂起（检查点写库、不释放）与按检查点 JSON 恢复、
 * 循环内两轮确认、挂起时已停止、没有已提交的确认；恢复执行先领取（领取不到不执行）、启动时恢复已提交确认还没领取的运行
 *
 * @author 芋道源码
 */
public class AiWorkflowRunExecutorLoopConfirmTest {

    private AiWorkflowRunExecutor executor;
    private AiWorkflowRunService workflowRunService;

    /**
     * 插入的节点运行（按顺序）
     */
    private final List<AiWorkflowNodeRunDO> insertedNodeRuns = new CopyOnWriteArrayList<>();
    /**
     * 节点运行的最终更新：节点运行编号 → 更新内容
     */
    private final Map<Long, AiWorkflowNodeRunDO> nodeRunUpdates = new ConcurrentHashMap<>();
    /**
     * 运行的最终更新
     */
    private final List<AiWorkflowRunDO> runUpdates = new CopyOnWriteArrayList<>();
    /**
     * 挂起时插入的等待确认节点运行（按顺序）
     */
    private final List<AiWorkflowNodeRunDO> waitingNodeRuns = new CopyOnWriteArrayList<>();
    /**
     * 检查点列的写入（按顺序），null 表示清空
     */
    private final List<String> checkpointWrites = Collections.synchronizedList(new ArrayList<String>());
    /**
     * 按运行编号结束运行中节点运行的更新内容
     */
    private final List<AiWorkflowNodeRunDO> runningNodeRunFinishes = new CopyOnWriteArrayList<>();
    /**
     * 挂起时 {@link AiWorkflowRunService#waitWorkflowRun} 的返回：false 表示停止先到
     */
    private volatile boolean waitResult = true;
    /**
     * 已提交确认的节点运行：运行编号#节点编号#轮次 → 节点运行，模拟提交确认写入的确认结果
     */
    private final Map<String, AiWorkflowNodeRunDO> confirmedNodeRuns = new ConcurrentHashMap<>();
    /**
     * 恢复执行时 {@link AiWorkflowRunService#claimWorkflowRunResume} 的返回：false 表示已停止或已被领取
     */
    private volatile boolean claimResult = true;
    /**
     * 阻塞的大模型节点开始执行
     */
    private final CountDownLatch blockingLlmStarted = new CountDownLatch(1);

    @BeforeEach
    public void setUp() {
        workflowRunService = mock(AiWorkflowRunService.class);
        final AtomicLong idGenerator = new AtomicLong();
        when(workflowRunService.createWorkflowNodeRun(any(AiWorkflowNodeRunDO.class))).thenAnswer(invocation -> {
            AiWorkflowNodeRunDO nodeRun = invocation.getArgument(0);
            nodeRun.setId(idGenerator.incrementAndGet());
            insertedNodeRuns.add(nodeRun);
            return nodeRun.getId();
        });
        when(workflowRunService.updateWorkflowNodeRunByIdAndStatus(anyLong(), eq(AiWorkflowNodeRunStatusEnum.RUNNING.getStatus()), any()))
                .thenAnswer(invocation -> {
                    nodeRunUpdates.put(invocation.getArgument(0), invocation.getArgument(2));
                    return 1;
                });
        when(workflowRunService.finishWorkflowNodeRun(anyLong(), anyLong(), any()))
                .thenAnswer(invocation -> {
                    nodeRunUpdates.put(invocation.getArgument(1), invocation.getArgument(2));
                    return 1;
                });
        when(workflowRunService.updateWorkflowRunByIdAndStatus(anyLong(), eq(AiWorkflowRunStatusEnum.RUNNING.getStatus()), any()))
                .thenAnswer(invocation -> {
                    runUpdates.add(invocation.getArgument(2));
                    return 1;
                });
        when(workflowRunService.updateWorkflowNodeRunListByRunIdAndStatus(anyLong(), eq(AiWorkflowNodeRunStatusEnum.RUNNING.getStatus()), any()))
                .thenAnswer(invocation -> {
                    runningNodeRunFinishes.add(invocation.getArgument(2));
                    return 1;
                });
        when(workflowRunService.waitWorkflowRun(anyLong(), any(), any(AiWorkflowNodeRunDO.class))).thenAnswer(invocation -> {
            // 停止先到：同一事务中不改状态、不写检查点、不插入
            if (!waitResult) {
                return false;
            }
            checkpointWrites.add(invocation.getArgument(1));
            AiWorkflowNodeRunDO nodeRun = invocation.getArgument(2);
            nodeRun.setId(idGenerator.incrementAndGet());
            waitingNodeRuns.add(nodeRun);
            return true;
        });
        doAnswer(invocation -> {
            checkpointWrites.add(invocation.getArgument(1));
            return null;
        }).when(workflowRunService).updateWorkflowRunCheckpoint(anyLong(), any());
        when(workflowRunService.getWorkflowRunStatus(anyLong())).thenReturn(AiWorkflowRunStatusEnum.RUNNING.getStatus());
        when(workflowRunService.getWorkflowRunGraph(any())).thenAnswer(invocation ->
                ((AiWorkflowRunDO) invocation.getArgument(0)).getGraph());
        when(workflowRunService.claimWorkflowRunResume(anyLong(), any())).thenAnswer(invocation -> claimResult);
        when(workflowRunService.getWorkflowNodeRunByRunIdAndNodeKeyAndIterationIndex(anyLong(), any(), any())).thenAnswer(invocation ->
                confirmedNodeRuns.get(invocation.getArgument(0) + "#" + invocation.getArgument(1) + "#" + invocation.getArgument(2)));

        executor = new AiWorkflowRunExecutor();
        YudaoAiProperties aiProperties = new YudaoAiProperties();
        AiWorkflowConfirmNodeHandler confirmNodeHandler = new AiWorkflowConfirmNodeHandler();
        ReflectionTestUtils.setField(confirmNodeHandler, "aiProperties", aiProperties);
        List<AiWorkflowNodeHandler> handlers = new ArrayList<>(Arrays.asList(new AiWorkflowStartNodeHandler(),
                new AiWorkflowTemplateNodeHandler(), new AiWorkflowConditionNodeHandler(), new AiWorkflowEndNodeHandler(),
                confirmNodeHandler, new BlockingLlmNodeHandler()));
        ReflectionTestUtils.setField(executor, "workflowRunService", workflowRunService);
        ReflectionTestUtils.setField(executor, "aiProperties", aiProperties);
        ReflectionTestUtils.setField(executor, "nodeHandlers", handlers);
        executor.init();
    }

    @AfterEach
    public void tearDown() {
        executor.destroy();
    }

    // ========== 循环 ==========

    /**
     * 开始 → 循环（ARRAY 遍历 start.list；体内：模板）→ 结束
     */
    private static String arrayLoopGraph(int maxIterations) {
        return graph(Arrays.asList(
                node("start", "start", "{\"parameters\":[{\"name\":\"list\"}]}"),
                node("loop_1", "loop", "{\"mode\":\"ARRAY\",\"items\":\"{{start.list}}\",\"maxIterations\":" + maxIterations
                        + ",\"outputs\":[{\"name\":\"texts\",\"value\":\"{{tpl_b.output}}\"}]}"),
                bodyNode("tpl_b", "template", "loop_1", "{\"template\":\"第{{loop_1.index}}项：{{loop_1.item}}\"}"),
                node("end", "end", "{\"outputs\":[{\"name\":\"texts\",\"value\":\"{{loop_1.texts}}\"},"
                        + "{\"name\":\"count\",\"value\":\"{{loop_1.count}}\"}]}")),
                Arrays.asList(edge("e1", "start", "loop_1", null), edge("e2", "loop_1", "end", null)));
    }

    @Test
    public void testLoop_array() {
        executor.execute(run(params("list", Arrays.asList("a", "b", "c"))), graph(arrayLoopGraph(5)), null);

        // 体内节点每轮一条节点运行，轮次从 0 开始；循环自身一条
        assertEquals(Arrays.asList("start", "loop_1", "tpl_b", "tpl_b", "tpl_b", "end"), nodeKeys());
        assertEquals(Arrays.asList(-1, -1, 0, 1, 2, -1), iterationIndexes());
        AiWorkflowNodeRunDO loopUpdate = nodeRunUpdates.get(insertedNodeRuns.get(1).getId());
        assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), loopUpdate.getStatus());
        assertEquals(3, loopUpdate.getOutputs().get("count"));
        // 运行成功：逐轮收集的数组、轮数
        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), runUpdates.get(0).getStatus());
        assertEquals(Arrays.asList("第0项：a", "第1项：b", "第2项：c"), runUpdates.get(0).getOutputs().get("texts"));
        assertEquals(3, runUpdates.get(0).getOutputs().get("count"));
    }

    @Test
    public void testLoop_emptyArray() {
        executor.execute(run(params("list", new ArrayList<Object>())), graph(arrayLoopGraph(5)), null);

        // 0 轮：体内节点不执行
        assertEquals(Arrays.asList("start", "loop_1", "end"), nodeKeys());
        assertEquals(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), runUpdates.get(0).getStatus());
        assertEquals(new ArrayList<Object>(), runUpdates.get(0).getOutputs().get("texts"));
        assertEquals(0, runUpdates.get(0).getOutputs().get("count"));
    }

    @Test
    public void testLoop_exceedMaxIterations() {
        executor.execute(run(params("list", Arrays.asList("a", "b", "c"))), graph(arrayLoopGraph(2)), null);

        // 循环节点失败，体内与后续节点不执行
        assertEquals(Arrays.asList("start", "loop_1"), nodeKeys());
        assertEquals(AiWorkflowNodeRunStatusEnum.FAILED.getStatus(), nodeRunUpdates.get(insertedNodeRuns.get(1).getId()).getStatus());
        assertEquals(AiWorkflowRunStatusEnum.FAILED.getStatus(), runUpdates.get(0).getStatus());
        assertEquals("节点(loop_1)执行失败：循环有 3 轮，超过最大轮数 2", runUpdates.get(0).getErrorMessage());
    }

    @Test
    public void testLoop_notArray() {
        executor.execute(run(params("list", "abc")), graph(arrayLoopGraph(5)), null);

        assertEquals(AiWorkflowRunStatusEnum.FAILED.getStatus(), runUpdates.get(0).getStatus());
        assertTrue(runUpdates.get(0).getErrorMessage().contains("循环数组的值不是数组"), runUpdates.get(0).getErrorMessage());
    }

    @Test
    public void testLoop_countWithCondition() {
        // 循环 COUNT 2 轮；体内：条件（index > 0 → tpl_x；默认 → tpl_y），两个出口都回到循环
        String graph = graph(Arrays.asList(
                node("start", "start", "{\"parameters\":[]}"),
                node("loop_1", "loop", "{\"mode\":\"COUNT\",\"count\":2,"
                        + "\"outputs\":[{\"name\":\"branches\",\"value\":\"{{cond_b.branch}}\"}]}"),
                bodyNode("cond_b", "condition", "loop_1", "{\"cases\":[{\"id\":\"c1\",\"conditions\":"
                        + "[{\"left\":\"{{loop_1.index}}\",\"operator\":\"GT\",\"right\":\"0\"}]}]}"),
                bodyNode("tpl_x", "template", "loop_1", "{\"template\":\"x\"}"),
                bodyNode("tpl_y", "template", "loop_1", "{\"template\":\"y\"}"),
                node("end", "end", "{\"outputs\":[{\"name\":\"branches\",\"value\":\"{{loop_1.branches}}\"}]}")),
                Arrays.asList(edge("e1", "start", "loop_1", null), edge("e2", "loop_1", "end", null),
                        edge("e3", "cond_b", "tpl_x", "case:c1"), edge("e4", "cond_b", "tpl_y", "default")));

        executor.execute(run(new LinkedHashMap<String, Object>()), graph(graph), null);

        assertEquals(Arrays.asList("start", "loop_1", "cond_b", "tpl_y", "cond_b", "tpl_x", "end"), nodeKeys());
        assertEquals(Arrays.asList(-1, -1, 0, 0, 1, 1, -1), iterationIndexes());
        assertEquals(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), runUpdates.get(0).getStatus());
        assertEquals(Arrays.asList("default", "c1"), runUpdates.get(0).getOutputs().get("branches"));
    }

    // ========== 人工确认 ==========

    private static final String CONFIRM_CONFIG = "{\"message\":\"请确认：{{tpl_a.output}}\",\"timeoutHours\":2,\"fields\":["
            + "{\"name\":\"approved\",\"label\":\"是否通过\",\"type\":\"boolean\",\"required\":true},"
            + "{\"name\":\"note\",\"type\":\"text\"}]}";

    /**
     * 开始 → 模板 → 人工确认 → 结束
     */
    private static final String CONFIRM_GRAPH = graph(Arrays.asList(
            node("start", "start", "{\"parameters\":[{\"name\":\"q\"}]}"),
            node("tpl_a", "template", "{\"template\":\"草稿：{{start.q}}\"}"),
            node("confirm_1", "confirm", CONFIRM_CONFIG),
            node("end", "end", "{\"outputs\":[{\"name\":\"approved\",\"value\":\"{{confirm_1.approved}}\"},"
                    + "{\"name\":\"note\",\"value\":\"{{confirm_1.note}}\"},"
                    + "{\"name\":\"user\",\"value\":\"{{confirm_1.confirmUserId}}\"},"
                    + "{\"name\":\"draft\",\"value\":\"{{tpl_a.output}}\"}]}")),
            Arrays.asList(edge("e1", "start", "tpl_a", null), edge("e2", "tpl_a", "confirm_1", null),
                    edge("e3", "confirm_1", "end", null)));

    @Test
    public void testConfirm_suspendAndResume() {
        AiWorkflowRunGraph runGraph = graph(CONFIRM_GRAPH);
        AiWorkflowRunDO run = run(params("q", "hi"));

        // 1. 执行到确认节点前挂起：插入等待确认的节点运行，检查点写库且不清空，不写运行结果
        executor.execute(run, runGraph, null);
        assertEquals(Arrays.asList("start", "tpl_a"), nodeKeys());
        assertEquals(1, waitingNodeRuns.size());
        AiWorkflowNodeRunDO waiting = waitingNodeRuns.get(0);
        assertEquals("confirm_1", waiting.getNodeKey());
        assertEquals(-1, waiting.getIterationIndex());
        assertEquals(AiWorkflowNodeRunStatusEnum.WAITING.getStatus(), waiting.getStatus());
        assertEquals("请确认：草稿：hi", waiting.getInputs().get("message"));
        long expireTime = ((Number) waiting.getInputs().get(AiWorkflowConfirmNodeHandler.INPUT_EXPIRE_TIME)).longValue();
        assertTrue(Math.abs(expireTime - System.currentTimeMillis() - 2 * 3600_000L) < 60_000L);
        assertTrue(runUpdates.isEmpty());
        String checkpointJson = lastCheckpoint();
        assertNotNull(checkpointJson);

        // 2. 提交确认后从检查点 JSON 恢复：先领取，确认结果取自确认节点运行；确认节点沿用原节点运行，之前的节点不重复执行
        Map<String, Object> values = AiWorkflowConfirmNodeHandler.validateValues(JSONObject.parseObject(CONFIRM_CONFIG),
                params("approved", "true", "note", "ok"));
        executor.execute(run, runGraph, confirm(waiting, values, 2L));
        // 领取绑定本次挂起写入的检查点：滞后的请求领取不到下一次等待的
        verify(workflowRunService).claimWorkflowRunResume(1L, checkpointJson);

        assertEquals(Arrays.asList("start", "tpl_a", "end"), nodeKeys());
        AiWorkflowNodeRunDO confirmUpdate = nodeRunUpdates.get(waiting.getId());
        assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), confirmUpdate.getStatus());
        assertEquals(Boolean.TRUE, confirmUpdate.getOutputs().get("approved"));
        assertEquals(2L, ((Number) confirmUpdate.getOutputs().get("confirmUserId")).longValue());
        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), runUpdates.get(0).getStatus());
        Map<String, Object> outputs = runUpdates.get(0).getOutputs();
        assertEquals(Boolean.TRUE, outputs.get("approved"));
        assertEquals("ok", outputs.get("note"));
        assertEquals(2L, ((Number) outputs.get("user")).longValue());
        assertEquals("草稿：hi", outputs.get("draft"));
        // 运行结束后清空库中检查点
        assertNull(lastCheckpoint());
    }

    @Test
    public void testConfirm_insideLoop() {
        // 循环 COUNT 2 轮，体内只有确认节点：每轮挂起一次
        String graph = graph(Arrays.asList(
                node("start", "start", "{\"parameters\":[]}"),
                node("loop_1", "loop", "{\"mode\":\"COUNT\",\"count\":2,"
                        + "\"outputs\":[{\"name\":\"notes\",\"value\":\"{{confirm_b.note}}\"}]}"),
                bodyNode("confirm_b", "confirm", "loop_1", "{\"message\":\"第{{loop_1.index}}轮\","
                        + "\"fields\":[{\"name\":\"note\",\"type\":\"text\",\"required\":true}]}"),
                node("end", "end", "{\"outputs\":[{\"name\":\"notes\",\"value\":\"{{loop_1.notes}}\"}]}")),
                Arrays.asList(edge("e1", "start", "loop_1", null), edge("e2", "loop_1", "end", null)));
        AiWorkflowRunGraph runGraph = graph(graph);
        AiWorkflowRunDO run = run(new LinkedHashMap<String, Object>());

        // 第 0 轮挂起
        executor.execute(run, runGraph, null);
        assertEquals(1, waitingNodeRuns.size());
        assertEquals(0, waitingNodeRuns.get(0).getIterationIndex());
        assertEquals("第0轮", waitingNodeRuns.get(0).getInputs().get("message"));
        // 提交第 0 轮：进入第 1 轮再次挂起
        executor.execute(run, runGraph, confirm(waitingNodeRuns.get(0), params("note", "x"), 1L));
        assertTrue(runUpdates.isEmpty());
        assertEquals(2, waitingNodeRuns.size());
        assertEquals(1, waitingNodeRuns.get(1).getIterationIndex());
        assertEquals("第1轮", waitingNodeRuns.get(1).getInputs().get("message"));
        assertNotNull(lastCheckpoint());
        // 提交第 1 轮：循环结束，运行成功
        executor.execute(run, runGraph, confirm(waitingNodeRuns.get(1), params("note", "y"), 1L));
        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), runUpdates.get(0).getStatus());
        assertEquals(Arrays.asList("x", "y"), runUpdates.get(0).getOutputs().get("notes"));
        assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), nodeRunUpdates.get(waitingNodeRuns.get(0).getId()).getStatus());
        assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), nodeRunUpdates.get(waitingNodeRuns.get(1).getId()).getStatus());
        // 循环节点只有一条节点运行，最终成功
        assertEquals(Arrays.asList("start", "loop_1", "end"), nodeKeys());
        assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), nodeRunUpdates.get(insertedNodeRuns.get(1).getId()).getStatus());
        assertNull(lastCheckpoint());
    }

    @Test
    public void testConfirm_stoppedBeforeSuspend() {
        // 挂起时运行已不在运行中（停止先到）：不等待确认，检查点与等待在同一事务中，未写入
        waitResult = false;
        executor.execute(run(params("q", "hi")), graph(CONFIRM_GRAPH), null);

        assertTrue(waitingNodeRuns.isEmpty());
        assertTrue(runUpdates.isEmpty());
        assertTrue(checkpointWrites.isEmpty());
        assertEquals(1, runningNodeRunFinishes.size());
        assertEquals(AiWorkflowNodeRunStatusEnum.CANCELED.getStatus(), runningNodeRunFinishes.get(0).getStatus());
    }

    @Test
    public void testConfirm_noConfirmedNodeRun() {
        // 领取后读不到已提交的确认（确认节点运行不是运行中、没有确认结果）：运行失败，不执行确认节点之后的节点
        AiWorkflowRunGraph runGraph = graph(CONFIRM_GRAPH);
        AiWorkflowRunDO run = run(params("q", "hi"));
        executor.execute(run, runGraph, null);

        executor.execute(run, runGraph, new AiWorkflowRunExecutor.ResumeRequest(lastCheckpoint(), LocalDateTime.now()));

        assertEquals(Arrays.asList("start", "tpl_a"), nodeKeys());
        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.FAILED.getStatus(), runUpdates.get(0).getStatus());
        assertTrue(runUpdates.get(0).getErrorMessage().contains("没有找到已提交的确认"), runUpdates.get(0).getErrorMessage());
        assertNull(lastCheckpoint());
    }

    @Test
    public void testConfirm_claimFailed() {
        // 领取不到（已被停止，或已由其它实例、启动时的恢复领取）：不执行，不写运行结果，也不再动检查点
        AiWorkflowRunGraph runGraph = graph(CONFIRM_GRAPH);
        AiWorkflowRunDO run = run(params("q", "hi"));
        executor.execute(run, runGraph, null);
        int checkpointWriteCount = checkpointWrites.size();
        int nodeRunUpdateCount = nodeRunUpdates.size();
        AiWorkflowRunExecutor.ResumeRequest resumeRequest = confirm(waitingNodeRuns.get(0), params("approved", true), 2L);
        claimResult = false;

        executor.execute(run, runGraph, resumeRequest);

        assertEquals(Arrays.asList("start", "tpl_a"), nodeKeys());
        assertTrue(runUpdates.isEmpty());
        assertEquals(nodeRunUpdateCount, nodeRunUpdates.size());
        assertEquals(checkpointWriteCount, checkpointWrites.size());
        verify(workflowRunService, never()).getWorkflowNodeRunByRunIdAndNodeKeyAndIterationIndex(anyLong(), any(), any());
        assertFalse(executor.isLocalRunning(1L));
    }

    @Test
    public void testResumeConfirmedRunList() throws Exception {
        // 提交确认后、运行线程领取前进程中断：启动时恢复已提交确认的运行；挂起写库中途中断（没有确认结果）的跳过
        AiWorkflowRunDO run = run(params("q", "hi"));
        executor.execute(run, graph(CONFIRM_GRAPH), null);
        confirm(waitingNodeRuns.get(0), params("approved", true), 2L);
        AiWorkflowRunDO confirmedRun = run(params("q", "hi")).setGraph(CONFIRM_GRAPH).setCheckpoint(lastCheckpoint());
        AiWorkflowRunDO unconfirmedRun = run(params("q", "hi")).setId(2L).setGraph(CONFIRM_GRAPH).setCheckpoint(lastCheckpoint());
        when(workflowRunService.getWorkflowRunListToResume()).thenReturn(Arrays.asList(confirmedRun, unconfirmedRun));

        executor.resumeConfirmedRunList();

        long deadline = System.currentTimeMillis() + 5000L;
        while (runUpdates.isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20L);
        }
        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), runUpdates.get(0).getStatus());
        assertEquals(Boolean.TRUE, runUpdates.get(0).getOutputs().get("approved"));
        verify(workflowRunService).claimWorkflowRunResume(1L, confirmedRun.getCheckpoint());
        verify(workflowRunService, never()).claimWorkflowRunResume(eq(2L), any());
    }

    @Test
    public void testResumeConfirmedRunList_badCheckpoint() throws Exception {
        // 启动恢复时检查点无法解析：转交运行线程，按同一检查点领取后改为失败，不一直停在运行中
        AiWorkflowRunDO badRun = run(params("q", "hi")).setGraph(CONFIRM_GRAPH).setCheckpoint("坏检查点");
        when(workflowRunService.getWorkflowRunListToResume()).thenReturn(Collections.singletonList(badRun));

        executor.resumeConfirmedRunList();

        long deadline = System.currentTimeMillis() + 5000L;
        while (runUpdates.isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20L);
        }
        verify(workflowRunService).claimWorkflowRunResume(1L, "坏检查点");
        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.FAILED.getStatus(), runUpdates.get(0).getStatus());
    }

    @Test
    public void testConfirm_resumedBeforeSuspendedThreadExits() throws Exception {
        // 挂起已提交、挂起线程收尾前，本实例上已提交确认并恢复执行：旧线程收尾不能移除新执行的句柄，停止仍能中断新执行
        String graph = graph(Arrays.asList(
                node("start", "start", "{\"parameters\":[{\"name\":\"q\"}]}"),
                node("tpl_a", "template", "{\"template\":\"草稿：{{start.q}}\"}"),
                node("confirm_1", "confirm", CONFIRM_CONFIG),
                node("llm_1", "llm", "{\"modelId\":1,\"userPrompt\":\"hi\",\"timeoutSeconds\":30}"),
                node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{llm_1.text}}\"}]}")),
                Arrays.asList(edge("e1", "start", "tpl_a", null), edge("e2", "tpl_a", "confirm_1", null),
                        edge("e3", "confirm_1", "llm_1", null), edge("e4", "llm_1", "end", null)));
        final AiWorkflowRunGraph runGraph = graph(graph);
        final AiWorkflowRunDO run = run(params("q", "hi"));
        final Thread[] resumeThread = new Thread[1];
        when(workflowRunService.waitWorkflowRun(anyLong(), any(), any(AiWorkflowNodeRunDO.class))).thenAnswer(invocation -> {
            checkpointWrites.add(invocation.getArgument(1));
            AiWorkflowNodeRunDO nodeRun = invocation.getArgument(2);
            nodeRun.setId(100L);
            waitingNodeRuns.add(nodeRun);
            // 挂起已提交：恢复执行到大模型节点后，挂起线程才返回、收尾
            Map<String, Object> values = AiWorkflowConfirmNodeHandler.validateValues(JSONObject.parseObject(CONFIRM_CONFIG),
                    params("approved", "true"));
            final AiWorkflowRunExecutor.ResumeRequest resumeRequest = confirm(nodeRun, values, 2L);
            resumeThread[0] = new Thread(() -> executor.execute(run, runGraph, resumeRequest));
            resumeThread[0].start();
            assertTrue(blockingLlmStarted.await(5, TimeUnit.SECONDS));
            return true;
        });

        executor.execute(run, runGraph, null);

        // 新执行的句柄仍在：本实例上执行，停止可以中断它
        assertTrue(executor.isLocalRunning(1L));
        executor.cancel(1L);
        resumeThread[0].join(5000);
        assertFalse(resumeThread[0].isAlive());
        assertFalse(executor.isLocalRunning(1L));
        AiWorkflowNodeRunDO llmUpdate = nodeRunUpdates.get(insertedNodeRuns.get(insertedNodeRuns.size() - 1).getId());
        assertEquals(AiWorkflowNodeRunStatusEnum.CANCELED.getStatus(), llmUpdate.getStatus());
        assertTrue(runUpdates.isEmpty());
    }

    @Test
    public void testConfirm_badCheckpoint() {
        // 领取到的检查点无法解析：运行失败，不遗留本实例的执行句柄
        executor.execute(run(params("q", "hi")), graph(CONFIRM_GRAPH),
                new AiWorkflowRunExecutor.ResumeRequest("坏检查点", LocalDateTime.now()));

        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.FAILED.getStatus(), runUpdates.get(0).getStatus());
        assertFalse(executor.isLocalRunning(1L));
    }

    @Test
    public void testRunThreadInterrupted() throws Exception {
        // 没有停止，运行线程被中断（例如说服务停止时关闭线程池）：运行改为失败，不停在运行中
        String graph = graph(Arrays.asList(
                node("start", "start", "{\"parameters\":[]}"),
                node("llm_1", "llm", "{\"modelId\":1,\"userPrompt\":\"hi\",\"timeoutSeconds\":30}"),
                node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{llm_1.text}}\"}]}")),
                Arrays.asList(edge("e1", "start", "llm_1", null), edge("e2", "llm_1", "end", null)));
        final AiWorkflowRunGraph runGraph = graph(graph);
        Thread runThread = new Thread(() -> executor.execute(run(new LinkedHashMap<String, Object>()), runGraph, null));
        runThread.start();
        assertTrue(blockingLlmStarted.await(5, TimeUnit.SECONDS));

        runThread.interrupt();
        runThread.join(5000);

        assertFalse(runThread.isAlive());
        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.FAILED.getStatus(), runUpdates.get(0).getStatus());
        assertEquals(AiWorkflowRunExecutor.STALE_RUN_ERROR_MESSAGE, runUpdates.get(0).getErrorMessage());
        assertFalse(executor.isLocalRunning(1L));
    }

    // ========== 辅助 ==========

    /**
     * 阻塞的大模型节点：在节点线程中等待到被中断（停止）
     */
    private class BlockingLlmNodeHandler implements AiWorkflowNodeHandler {

        @Override
        public AiWorkflowNodeTypeEnum getType() {
            return AiWorkflowNodeTypeEnum.LLM;
        }

        @Override
        public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
            return new LinkedHashMap<>();
        }

        @Override
        public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
            blockingLlmStarted.countDown();
            try {
                Thread.sleep(30_000L);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("被中断");
            }
            return AiWorkflowNodeResult.of(new LinkedHashMap<String, Object>());
        }

        @Override
        public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
            return 30;
        }

    }

    private List<String> nodeKeys() {
        List<String> keys = new ArrayList<>();
        for (AiWorkflowNodeRunDO nodeRun : insertedNodeRuns) {
            keys.add(nodeRun.getNodeKey());
        }
        return keys;
    }

    private List<Integer> iterationIndexes() {
        List<Integer> indexes = new ArrayList<>();
        for (AiWorkflowNodeRunDO nodeRun : insertedNodeRuns) {
            indexes.add(nodeRun.getIterationIndex());
        }
        return indexes;
    }

    /**
     * 模拟提交确认：确认节点运行改为运行中并写入确认结果，返回按库中检查点恢复的请求
     */
    private AiWorkflowRunExecutor.ResumeRequest confirm(AiWorkflowNodeRunDO waiting, Map<String, Object> values, Long userId) {
        AiWorkflowNodeRunDO confirmed = new AiWorkflowNodeRunDO().setId(waiting.getId()).setRunId(waiting.getRunId())
                .setNodeKey(waiting.getNodeKey()).setIterationIndex(waiting.getIterationIndex())
                .setStatus(AiWorkflowNodeRunStatusEnum.RUNNING.getStatus()).setStartTime(waiting.getStartTime())
                .setOutputs(AiWorkflowConfirmNodeHandler.buildOutputs(values, userId));
        confirmedNodeRuns.put(waiting.getRunId() + "#" + waiting.getNodeKey() + "#" + waiting.getIterationIndex(), confirmed);
        return new AiWorkflowRunExecutor.ResumeRequest(lastCheckpoint(), LocalDateTime.now());
    }

    private String lastCheckpoint() {
        assertTrue(!checkpointWrites.isEmpty(), "没有写过检查点");
        return checkpointWrites.get(checkpointWrites.size() - 1);
    }

    private static Map<String, Object> params(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    private static AiWorkflowRunDO run(Map<String, Object> input) {
        AiWorkflowRunDO run = new AiWorkflowRunDO().setId(1L).setWorkflowId(1L).setUserId(1L).setInputs(input)
                .setStatus(AiWorkflowRunStatusEnum.RUNNING.getStatus()).setStartTime(LocalDateTime.now());
        run.setTenantId(1L);
        return run;
    }

    private static AiWorkflowRunGraph graph(String graph) {
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(graph);
        assertEquals(Collections.emptyList(), result.getErrors());
        return result.getGraph();
    }

    private static String node(String id, String type, String config) {
        return "{\"id\":\"" + id + "\",\"type\":\"" + type + "\",\"data\":{\"name\":\"" + id + "\",\"config\":" + config + "}}";
    }

    private static String bodyNode(String id, String type, String parentId, String config) {
        return "{\"id\":\"" + id + "\",\"type\":\"" + type + "\",\"parentNode\":\"" + parentId + "\","
                + "\"data\":{\"name\":\"" + id + "\",\"config\":" + config + "}}";
    }

    private static String edge(String id, String source, String target, String sourceHandle) {
        return "{\"id\":\"" + id + "\",\"source\":\"" + source + "\",\"target\":\"" + target + "\""
                + (sourceHandle != null ? ",\"sourceHandle\":\"" + sourceHandle + "\"" : "") + "}";
    }

    private static String graph(List<String> nodes, List<String> edges) {
        StringBuilder builder = new StringBuilder("{\"nodes\":[");
        for (int i = 0; i < nodes.size(); i++) {
            builder.append(i > 0 ? "," : "").append(nodes.get(i));
        }
        builder.append("],\"edges\":[");
        for (int i = 0; i < edges.size(); i++) {
            builder.append(i > 0 ? "," : "").append(edges.get(i));
        }
        return builder.append("]}").toString();
    }

}
