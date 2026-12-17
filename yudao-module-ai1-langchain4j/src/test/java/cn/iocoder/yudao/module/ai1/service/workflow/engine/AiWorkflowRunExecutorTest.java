package cn.iocoder.yudao.module.ai1.service.workflow.engine;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeRunStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import cn.iocoder.yudao.module.ai1.service.workflow.node.impl.AiWorkflowConditionNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.impl.AiWorkflowEndNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.impl.AiWorkflowStartNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.impl.AiWorkflowTemplateNodeHandler;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_NODE_OUTPUT_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
 * {@link AiWorkflowRunExecutor} 的单元测试：真实编译、执行 LangGraph4j 图，数据库用 Mock 记录写入
 *
 * 覆盖：条件分支只走一个出口且未命中节点不写节点运行、节点失败即停、停止后不再推进、节点超时与重试；
 * 模型输出不符合要求时按次数重试，其它业务异常（含被包装的）不重试；
 * 节点输入、输出完整保存（可超过 1 MB）、成功结果写库失败时节点与运行失败且不再推进；
 * 并行分叉（单节点分支 + 顺序链子图）同时执行与一次汇合、任一分支失败即停、停止取消全部在途分支
 *
 * @author 芋道源码
 */
public class AiWorkflowRunExecutorTest {

    private AiWorkflowRunExecutor executor;
    private AiWorkflowRunService workflowRunService;

    /**
     * 插入的节点运行（按顺序）
     */
    private final List<AiWorkflowNodeRunDO> insertedNodeRuns = new java.util.concurrent.CopyOnWriteArrayList<>();
    /**
     * 节点运行的最终更新：节点运行编号 → 更新内容
     */
    private final Map<Long, AiWorkflowNodeRunDO> nodeRunUpdates = new java.util.concurrent.ConcurrentHashMap<>();
    /**
     * 运行的最终更新
     */
    private final List<AiWorkflowRunDO> runUpdates = new java.util.concurrent.CopyOnWriteArrayList<>();

    @BeforeEach
    public void setUp() {
        workflowRunService = mock(AiWorkflowRunService.class);
        AtomicLong idGenerator = new AtomicLong();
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
        when(workflowRunService.getWorkflowRunStatus(anyLong())).thenReturn(AiWorkflowRunStatusEnum.RUNNING.getStatus());
        setUpExecutor(ImmutableList.of());
    }

    private void setUpExecutor(List<AiWorkflowNodeHandler> extraHandlers) {
        setUpExecutor(extraHandlers, new YudaoAiProperties());
    }

    private void setUpExecutor(List<AiWorkflowNodeHandler> extraHandlers, YudaoAiProperties aiProperties) {
        if (executor != null) {
            executor.destroy();
        }
        executor = new AiWorkflowRunExecutor();
        List<AiWorkflowNodeHandler> handlers = new ArrayList<>(ImmutableList.of(new AiWorkflowStartNodeHandler(),
                new AiWorkflowTemplateNodeHandler(), new AiWorkflowConditionNodeHandler(), new AiWorkflowEndNodeHandler()));
        handlers.addAll(extraHandlers);
        ReflectionTestUtils.setField(executor, "workflowRunService", workflowRunService);
        ReflectionTestUtils.setField(executor, "aiProperties", aiProperties);
        ReflectionTestUtils.setField(executor, "nodeHandlers", handlers);
        executor.init();
    }

    @AfterEach
    public void tearDown() {
        executor.destroy();
    }

    /**
     * 开始 → 条件（n > 10 → big；默认 → small）→ 结束；结束只能引用支配节点
     */
    private static final String BRANCH_GRAPH = "{\"nodes\":["
            + "{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{\"parameters\":[{\"name\":\"n\",\"required\":true}]}}},"
            + "{\"id\":\"cond_1\",\"type\":\"condition\",\"data\":{\"config\":{\"cases\":[{\"id\":\"c1\",\"conditions\":"
            + "[{\"left\":\"{{start.n}}\",\"operator\":\"GT\",\"right\":\"10\"}]}]}}},"
            + "{\"id\":\"big\",\"type\":\"template\",\"data\":{\"config\":{\"template\":\"大：{{start.n}}\"}}},"
            + "{\"id\":\"small\",\"type\":\"template\",\"data\":{\"config\":{\"template\":\"小：{{start.n}}\"}}},"
            + "{\"id\":\"end\",\"type\":\"end\",\"data\":{\"config\":{\"outputs\":[{\"name\":\"branch\",\"value\":\"{{cond_1.branch}}\"},"
            + "{\"name\":\"n\",\"value\":\"{{start.n}}\"}]}}}],"
            + "\"edges\":[{\"id\":\"e1\",\"source\":\"start\",\"target\":\"cond_1\"},"
            + "{\"id\":\"e2\",\"source\":\"cond_1\",\"sourceHandle\":\"case:c1\",\"target\":\"big\"},"
            + "{\"id\":\"e3\",\"source\":\"cond_1\",\"sourceHandle\":\"default\",\"target\":\"small\"},"
            + "{\"id\":\"e4\",\"source\":\"big\",\"target\":\"end\"},{\"id\":\"e5\",\"source\":\"small\",\"target\":\"end\"}]}";

    @Test
    public void testExecute_conditionBranch() {
        executor.execute(run(ImmutableMap.of("n", 18)), graph(BRANCH_GRAPH), null);

        // 只走命中分支：small 不写节点运行
        assertEquals(ImmutableList.of("start", "cond_1", "big", "end"), insertedNodeRuns.stream().map(AiWorkflowNodeRunDO::getNodeKey).collect(Collectors.toList()));
        insertedNodeRuns.forEach(nodeRun -> assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(),
                nodeRunUpdates.get(nodeRun.getId()).getStatus()));
        assertEquals(ImmutableMap.of("output", "大：18"), nodeRunUpdates.get(insertedNodeRuns.get(2).getId()).getOutputs());
        // 运行成功，输出保留原始类型
        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), runUpdates.get(0).getStatus());
        assertEquals(ImmutableMap.of("branch", "c1", "n", 18), runUpdates.get(0).getOutputs());

        // 默认分支
        insertedNodeRuns.clear();
        runUpdates.clear();
        executor.execute(run(ImmutableMap.of("n", "3")), graph(BRANCH_GRAPH), null);
        assertEquals(ImmutableList.of("start", "cond_1", "small", "end"), insertedNodeRuns.stream().map(AiWorkflowNodeRunDO::getNodeKey).collect(Collectors.toList()));
        assertEquals(ImmutableMap.of("branch", "default", "n", "3"), runUpdates.get(0).getOutputs());
    }

    @Test
    public void testExecute_nodeFailed() {
        executor.execute(run(ImmutableMap.of()), graph(BRANCH_GRAPH), null);

        // 开始节点失败，后续节点不执行
        assertEquals(ImmutableList.of("start"), insertedNodeRuns.stream().map(AiWorkflowNodeRunDO::getNodeKey).collect(Collectors.toList()));
        AiWorkflowNodeRunDO startUpdate = nodeRunUpdates.get(insertedNodeRuns.get(0).getId());
        assertEquals(AiWorkflowNodeRunStatusEnum.FAILED.getStatus(), startUpdate.getStatus());
        assertEquals("缺少必填参数(n)", startUpdate.getErrorMessage());
        assertEquals(AiWorkflowRunStatusEnum.FAILED.getStatus(), runUpdates.get(0).getStatus());
        assertEquals("节点(start)执行失败：缺少必填参数(n)", runUpdates.get(0).getErrorMessage());
        assertNull(runUpdates.get(0).getOutputs());
    }

    @Test
    public void testExecute_stopped() {
        // 第二个节点开始前，库中状态已变为已取消（例如说其它实例上调用了停止）
        AtomicInteger checkCount = new AtomicInteger();
        when(workflowRunService.getWorkflowRunStatus(anyLong())).thenAnswer(invocation -> checkCount.incrementAndGet() == 1
                ? AiWorkflowRunStatusEnum.RUNNING.getStatus() : AiWorkflowRunStatusEnum.CANCELED.getStatus());

        executor.execute(run(ImmutableMap.of("n", 18)), graph(BRANCH_GRAPH), null);

        assertEquals(ImmutableList.of("start"), insertedNodeRuns.stream().map(AiWorkflowNodeRunDO::getNodeKey).collect(Collectors.toList()));
        assertTrue(runUpdates.isEmpty()); // 已取消由停止接口写入，执行器不再改运行状态
    }

    @Test
    public void testExecute_nodeTimeoutAndRetry() {
        // 模拟一个超时 1 秒、重试 1 次的节点，执行 3 秒
        AtomicInteger attemptCount = new AtomicInteger();
        setUpExecutor(ImmutableList.of(new AiWorkflowNodeHandler() {

            @Override
            public AiWorkflowNodeTypeEnum getType() {
                return AiWorkflowNodeTypeEnum.LLM;
            }

            @Override
            public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
                return ImmutableMap.of("prompt", "p");
            }

            @Override
            public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> input) {
                attemptCount.incrementAndGet();
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                return AiWorkflowNodeResult.of(ImmutableMap.of("text", "late"));
            }

            @Override
            public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
                return 1;
            }

            @Override
            public int getMaxRetries(AiWorkflowRunGraph.Node node) {
                return 1;
            }

        }));
        String graph = "{\"nodes\":[{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}},"
                + "{\"id\":\"llm_1\",\"type\":\"llm\",\"data\":{\"config\":{\"modelId\":1,\"userPrompt\":\"hi\"}}},"
                + "{\"id\":\"end\",\"type\":\"end\",\"data\":{\"config\":{\"outputs\":[{\"name\":\"text\",\"value\":\"{{llm_1.text}}\"}]}}}],"
                + "\"edges\":[{\"id\":\"e1\",\"source\":\"start\",\"target\":\"llm_1\"},{\"id\":\"e2\",\"source\":\"llm_1\",\"target\":\"end\"}]}";

        executor.execute(run(ImmutableMap.of()), graph(graph), null);

        assertEquals(2, attemptCount.get());
        AiWorkflowNodeRunDO llmUpdate = nodeRunUpdates.get(insertedNodeRuns.get(1).getId());
        assertEquals(AiWorkflowNodeRunStatusEnum.FAILED.getStatus(), llmUpdate.getStatus());
        assertEquals("执行超时（1 秒）", llmUpdate.getErrorMessage());
        assertEquals(1, llmUpdate.getRetryCount());
        assertEquals(ImmutableMap.of("prompt", "p"), llmUpdate.getInputs());
        assertEquals(AiWorkflowRunStatusEnum.FAILED.getStatus(), runUpdates.get(0).getStatus());
    }

    @Test
    public void testExecute_outputInvalidRetried() {
        // 模拟重试 2 次的大模型节点：第 1 次模型输出不符合要求（例如说结构化输出缺少必填属性），第 2 次成功
        AtomicInteger attemptCount = new AtomicInteger();
        setUpExecutor(ImmutableList.of(new AiWorkflowNodeHandler() {

            @Override
            public AiWorkflowNodeTypeEnum getType() {
                return AiWorkflowNodeTypeEnum.LLM;
            }

            @Override
            public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
                return ImmutableMap.of("prompt", "p");
            }

            @Override
            public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> input) {
                if (attemptCount.incrementAndGet() == 1) {
                    throw exception0(WORKFLOW_NODE_OUTPUT_INVALID.getCode(), "结构化输出缺少必填属性(city)");
                }
                return AiWorkflowNodeResult.of(ImmutableMap.of("text", "ok"));
            }

            @Override
            public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
                return 5;
            }

            @Override
            public int getMaxRetries(AiWorkflowRunGraph.Node node) {
                return 2;
            }

        }));

        executor.execute(run(ImmutableMap.of()), graph(LLM_GRAPH), null);

        // 断言：重试 1 次后成功
        assertEquals(2, attemptCount.get());
        AiWorkflowNodeRunDO llmUpdate = nodeRunUpdates.get(insertedNodeRuns.get(1).getId());
        assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), llmUpdate.getStatus());
        assertEquals(1, llmUpdate.getRetryCount());
        assertEquals(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), runUpdates.get(0).getStatus());
        assertEquals(ImmutableMap.of("text", "ok"), runUpdates.get(0).getOutputs());
    }

    @Test
    public void testIsRetryable() {
        // 没有业务异常：超时、网络、模型服务报错等，可以重试
        assertTrue(AiWorkflowRunExecutor.isRetryable(new IllegalStateException("connection reset")));
        // 模型输出不符合要求：重新调用可能成功，被包装时也能识别
        ServiceException outputInvalid = exception0(WORKFLOW_NODE_OUTPUT_INVALID.getCode(), "模型回复无法识别出意图：x");
        assertTrue(AiWorkflowRunExecutor.isRetryable(outputInvalid));
        assertTrue(AiWorkflowRunExecutor.isRetryable(new CompletionException(outputInvalid)));
        // 其它业务异常：重试也不会成功，被包装时同样不重试；不整体放开 WORKFLOW_EXECUTE_FAIL
        ServiceException executeFail = exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "用户提示词渲染后为空");
        assertFalse(AiWorkflowRunExecutor.isRetryable(executeFail));
        assertFalse(AiWorkflowRunExecutor.isRetryable(new CompletionException(executeFail)));
    }

    // ========== 节点输入、输出的保存 ==========

    /**
     * 开始 → llm_1 → 结束（输出 llm_1.text）
     */
    private static final String LLM_GRAPH = "{\"nodes\":[{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}},"
            + "{\"id\":\"llm_1\",\"type\":\"llm\",\"data\":{\"config\":{\"modelId\":1,\"userPrompt\":\"hi\"}}},"
            + "{\"id\":\"end\",\"type\":\"end\",\"data\":{\"config\":{\"outputs\":[{\"name\":\"text\",\"value\":\"{{llm_1.text}}\"}]}}}],"
            + "\"edges\":[{\"id\":\"e1\",\"source\":\"start\",\"target\":\"llm_1\"},{\"id\":\"e2\",\"source\":\"llm_1\",\"target\":\"end\"}]}";

    /**
     * 模拟大模型节点：返回固定的输入、输出
     */
    private static class FixedLlmNodeHandler implements AiWorkflowNodeHandler {

        private final Map<String, Object> input;
        private final Map<String, Object> output;

        private FixedLlmNodeHandler(Map<String, Object> input, Map<String, Object> output) {
            this.input = input;
            this.output = output;
        }

        @Override
        public AiWorkflowNodeTypeEnum getType() {
            return AiWorkflowNodeTypeEnum.LLM;
        }

        @Override
        public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
            return input;
        }

        @Override
        public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> input) {
            return AiWorkflowNodeResult.of(output);
        }

    }

    /**
     * 超过 1 MB 的文本（中文按 UTF-8 每字 3 字节）
     */
    private static final String LARGE_TEXT = StrUtil.repeat("中", 400 * 1024);

    @Test
    public void testExecute_nodeDataSavedInFull() {
        // 输入、输出超过 1 MB 也完整保存，不裁剪；结束节点只引用其中的小字段
        Map<String, Object> input = ImmutableMap.of("prompt", LARGE_TEXT);
        Map<String, Object> output = ImmutableMap.of("text", "ok", "big", LARGE_TEXT);
        assertTrue(JsonUtils.toJsonString(output).getBytes(StandardCharsets.UTF_8).length > 1024 * 1024);
        setUpExecutor(ImmutableList.of(new FixedLlmNodeHandler(input, output)));

        executor.execute(run(ImmutableMap.of()), graph(LLM_GRAPH), null);

        AiWorkflowNodeRunDO llmUpdate = nodeRunUpdates.get(insertedNodeRuns.get(1).getId());
        assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), llmUpdate.getStatus());
        assertEquals(input, llmUpdate.getInputs());
        assertEquals(output, llmUpdate.getOutputs());
        assertEquals(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), runUpdates.get(0).getStatus());
        assertEquals(ImmutableMap.of("text", "ok"), runUpdates.get(0).getOutputs());
    }

    @Test
    public void testExecute_nodeRunUpdateFailed() {
        // 成功结果写库被拒绝（例如说超过列长度）：节点、运行失败，下游不执行，失败收尾不再带上同一负载
        doAnswer(invocation -> {
            AiWorkflowNodeRunDO update = invocation.getArgument(2);
            if (AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus().equals(update.getStatus())
                    && update.getOutputs() != null && update.getOutputs().containsKey("big")) {
                throw new IllegalStateException("Data too long for column 'outputs'");
            }
            nodeRunUpdates.put(invocation.getArgument(1), update);
            return 1;
        }).when(workflowRunService).finishWorkflowNodeRun(anyLong(), anyLong(), any());
        setUpExecutor(ImmutableList.of(new FixedLlmNodeHandler(ImmutableMap.of("prompt", LARGE_TEXT), ImmutableMap.of("text", "ok", "big", LARGE_TEXT))));

        executor.execute(run(ImmutableMap.of()), graph(LLM_GRAPH), null);

        String message = "IllegalStateException: Data too long for column 'outputs'";
        assertEquals(ImmutableList.of("start", "llm_1"), insertedNodeRuns.stream().map(AiWorkflowNodeRunDO::getNodeKey).collect(Collectors.toList()));
        AiWorkflowNodeRunDO llmUpdate = nodeRunUpdates.get(insertedNodeRuns.get(1).getId());
        assertEquals(AiWorkflowNodeRunStatusEnum.FAILED.getStatus(), llmUpdate.getStatus());
        assertEquals(message, llmUpdate.getErrorMessage());
        assertNull(llmUpdate.getInputs());
        assertNull(llmUpdate.getOutputs());
        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.FAILED.getStatus(), runUpdates.get(0).getStatus());
        assertEquals("节点(llm_1)执行失败：" + message, runUpdates.get(0).getErrorMessage());
    }

    @Test
    public void testExecute_runOutputUpdateFailed() {
        // 运行输出不限制大小：成功结果写库被拒绝时改为失败，不停在运行中
        doAnswer(invocation -> {
            AiWorkflowRunDO update = invocation.getArgument(2);
            if (AiWorkflowRunStatusEnum.SUCCESS.getStatus().equals(update.getStatus())) {
                throw new IllegalStateException("Data too long for column 'outputs'");
            }
            runUpdates.add(update);
            return 1;
        }).when(workflowRunService).updateWorkflowRunByIdAndStatus(anyLong(), eq(AiWorkflowRunStatusEnum.RUNNING.getStatus()), any());

        executor.execute(run(ImmutableMap.of("n", 18)), graph(BRANCH_GRAPH), null);

        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.FAILED.getStatus(), runUpdates.get(0).getStatus());
        assertNull(runUpdates.get(0).getOutputs());
        assertEquals("运行输出写入失败：IllegalStateException: Data too long for column 'outputs'", runUpdates.get(0).getErrorMessage());
    }

    // ========== 并行分叉 ==========

    /**
     * 模拟大模型节点：userPrompt 为 sleep:毫秒 时睡眠后输出，为 fail 时 100 毫秒后失败；配置 timeoutSeconds 时在节点线程中执行（可被中断）
     */
    private static class FakeLlmNodeHandler implements AiWorkflowNodeHandler {

        private final Map<String, String> threadNameMap = new java.util.concurrent.ConcurrentHashMap<>();

        @Override
        public AiWorkflowNodeTypeEnum getType() {
            return AiWorkflowNodeTypeEnum.LLM;
        }

        @Override
        public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
            return ImmutableMap.of("prompt", context.getNode().getConfig().getString("userPrompt"));
        }

        @Override
        public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> input) {
            threadNameMap.put(context.getNode().getId(), Thread.currentThread().getName());
            String prompt = (String) input.get("prompt");
            try {
                if (prompt.equals("fail")) {
                    Thread.sleep(100);
                    throw new IllegalStateException("模型调用失败");
                }
                Thread.sleep(Long.parseLong(prompt.substring("sleep:".length())));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("被中断");
            }
            return AiWorkflowNodeResult.of(ImmutableMap.of("text", "T-" + context.getNode().getId()));
        }

        @Override
        public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
            return node.getConfig().getInteger("timeoutSeconds");
        }

    }

    /**
     * 开始 → 分叉 {llm_a；llm_b1 → tpl_b2（顺序链，编成子图）} → 汇合 join → 结束
     */
    private static String parallelGraph(String promptA, String promptB1, Integer timeoutSeconds) {
        String timeout = timeoutSeconds != null ? ",\"timeoutSeconds\":" + timeoutSeconds : "";
        return "{\"nodes\":["
                + "{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}},"
                + "{\"id\":\"llm_a\",\"type\":\"llm\",\"data\":{\"config\":{\"modelId\":1,\"userPrompt\":\"" + promptA + "\"" + timeout + "}}},"
                + "{\"id\":\"llm_b1\",\"type\":\"llm\",\"data\":{\"config\":{\"modelId\":1,\"userPrompt\":\"" + promptB1 + "\"" + timeout + "}}},"
                + "{\"id\":\"tpl_b2\",\"type\":\"template\",\"data\":{\"config\":{\"template\":\"{{llm_b1.text}}!\"}}},"
                + "{\"id\":\"join\",\"type\":\"template\",\"data\":{\"config\":{\"template\":\"{{llm_a.text}}|{{tpl_b2.output}}\"}}},"
                + "{\"id\":\"end\",\"type\":\"end\",\"data\":{\"config\":{\"outputs\":[{\"name\":\"text\",\"value\":\"{{join.output}}\"}]}}}],"
                + "\"edges\":[{\"id\":\"e1\",\"source\":\"start\",\"target\":\"llm_a\"},{\"id\":\"e2\",\"source\":\"start\",\"target\":\"llm_b1\"},"
                + "{\"id\":\"e3\",\"source\":\"llm_b1\",\"target\":\"tpl_b2\"},{\"id\":\"e4\",\"source\":\"llm_a\",\"target\":\"join\"},"
                + "{\"id\":\"e5\",\"source\":\"tpl_b2\",\"target\":\"join\"},{\"id\":\"e6\",\"source\":\"join\",\"target\":\"end\"}]}";
    }

    private Map<String, AiWorkflowNodeRunDO> nodeRunUpdateMap() {
        Map<String, AiWorkflowNodeRunDO> map = new java.util.HashMap<>();
        insertedNodeRuns.forEach(nodeRun -> map.put(nodeRun.getNodeKey(), nodeRunUpdates.get(nodeRun.getId())));
        return map;
    }

    @Test
    public void testExecute_parallel() {
        FakeLlmNodeHandler llmHandler = new FakeLlmNodeHandler();
        setUpExecutor(ImmutableList.of(llmHandler));

        long startMillis = System.currentTimeMillis();
        executor.execute(run(ImmutableMap.of()), graph(parallelGraph("sleep:800", "sleep:800", null)), null);
        long elapsed = System.currentTimeMillis() - startMillis;

        // 两个分支同时执行：串行需要 1600 毫秒
        assertTrue(elapsed < 1400, "elapsed=" + elapsed);
        assertTrue(llmHandler.threadNameMap.get("llm_a").startsWith("ai-workflow-branch-"), llmHandler.threadNameMap.toString());
        // 每个节点都写节点运行；汇合节点在全部分支完成后执行一次，拿到两个分支的结果
        Map<String, AiWorkflowNodeRunDO> updateMap = nodeRunUpdateMap();
        assertEquals(ImmutableSet.of("start", "llm_a", "llm_b1", "tpl_b2", "join", "end"), updateMap.keySet());
        assertEquals(6, insertedNodeRuns.size());
        updateMap.values().forEach(update -> assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), update.getStatus()));
        assertEquals(ImmutableMap.of("output", "T-llm_b1!"), updateMap.get("tpl_b2").getOutputs());
        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), runUpdates.get(0).getStatus());
        assertEquals(ImmutableMap.of("text", "T-llm_a|T-llm_b1!"), runUpdates.get(0).getOutputs());
    }

    @Test
    public void testExecute_parallelFailFast() {
        setUpExecutor(ImmutableList.of(new FakeLlmNodeHandler()));

        long startMillis = System.currentTimeMillis();
        executor.execute(run(ImmutableMap.of()), graph(parallelGraph("fail", "sleep:3000", 10)), null);
        long elapsed = System.currentTimeMillis() - startMillis;

        // 分支 a 失败后，分支 b 正在等待的节点被取消，链上后续节点、汇合节点都不执行
        assertTrue(elapsed < 2500, "elapsed=" + elapsed);
        Map<String, AiWorkflowNodeRunDO> updateMap = nodeRunUpdateMap();
        assertEquals(ImmutableSet.of("start", "llm_a", "llm_b1"), updateMap.keySet());
        assertEquals(AiWorkflowNodeRunStatusEnum.FAILED.getStatus(), updateMap.get("llm_a").getStatus());
        assertEquals(AiWorkflowNodeRunStatusEnum.CANCELED.getStatus(), updateMap.get("llm_b1").getStatus());
        assertEquals("其它并行分支失败，已取消", updateMap.get("llm_b1").getErrorMessage());
        // 运行失败原因为首个失败的分支
        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.FAILED.getStatus(), runUpdates.get(0).getStatus());
        assertEquals("节点(llm_a)执行失败：IllegalStateException: 模型调用失败", runUpdates.get(0).getErrorMessage());
    }

    @Test
    public void testExecute_parallelStopped() throws Exception {
        setUpExecutor(ImmutableList.of(new FakeLlmNodeHandler()));
        Thread runThread = new Thread(() -> executor.execute(run(ImmutableMap.of()), graph(parallelGraph("sleep:3000", "sleep:3000", 10)), null));
        long startMillis = System.currentTimeMillis();
        runThread.start();
        // 等两个分支的节点都在等待
        while (insertedNodeRuns.size() < 3 && System.currentTimeMillis() - startMillis < 2000) {
            Thread.sleep(20);
        }
        Thread.sleep(100);
        executor.cancel(1L);
        runThread.join(5000);

        assertTrue(System.currentTimeMillis() - startMillis < 2500);
        Map<String, AiWorkflowNodeRunDO> updateMap = nodeRunUpdateMap();
        assertEquals(ImmutableSet.of("start", "llm_a", "llm_b1"), updateMap.keySet());
        assertEquals(AiWorkflowNodeRunStatusEnum.CANCELED.getStatus(), updateMap.get("llm_a").getStatus());
        assertEquals(AiWorkflowNodeRunStatusEnum.CANCELED.getStatus(), updateMap.get("llm_b1").getStatus());
        assertEquals("运行已停止", updateMap.get("llm_b1").getErrorMessage());
        assertTrue(runUpdates.isEmpty()); // 已取消由停止接口写入
    }

    // ========== 停止后的结果写入 ==========

    /**
     * 大模型节点：准备输入时调用 onBuildInputs，执行时调用 onExecute 并返回固定输出；有超时时在节点线程中执行，没有时在运行线程中直接执行
     */
    private AiWorkflowNodeHandler llmHandler(final Runnable onBuildInputs, final Runnable onExecute, final AtomicInteger executeCount,
                                             final Integer timeoutSeconds) {
        return new AiWorkflowNodeHandler() {

            @Override
            public AiWorkflowNodeTypeEnum getType() {
                return AiWorkflowNodeTypeEnum.LLM;
            }

            @Override
            public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
                onBuildInputs.run();
                return java.util.Collections.<String, Object>singletonMap("prompt", "p");
            }

            @Override
            public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> input) {
                executeCount.incrementAndGet();
                onExecute.run();
                return AiWorkflowNodeResult.of(java.util.Collections.<String, Object>singletonMap("text", "ok"));
            }

            @Override
            public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
                return timeoutSeconds;
            }

        };
    }

    /**
     * 模拟停止已提交（含其它实例上的停止）：stopped 后结果写入（运行仍为运行中的条件）不再命中，已取消按节点运行状态写入
     */
    private void mockStopped(final java.util.concurrent.atomic.AtomicBoolean stopped) {
        doAnswer(invocation -> {
            if (stopped.get()) {
                return 0;
            }
            nodeRunUpdates.put(invocation.getArgument(1), invocation.getArgument(2));
            return 1;
        }).when(workflowRunService).finishWorkflowNodeRun(anyLong(), anyLong(), any());
    }

    @Test
    public void testExecute_stoppedBeforeResultWritten() {
        // 节点执行期间停止已提交（本实例没有取消标记，例如说其它实例上调用了停止）：结果不写成功、不写输出，记为已取消，不再推进
        final java.util.concurrent.atomic.AtomicBoolean stopped = new java.util.concurrent.atomic.AtomicBoolean();
        mockStopped(stopped);
        AtomicInteger executeCount = new AtomicInteger();
        setUpExecutor(java.util.Collections.singletonList(llmHandler(() -> { }, () -> stopped.set(true), executeCount, 10)));

        executor.execute(run(new java.util.HashMap<String, Object>()), graph(LLM_GRAPH), null);

        assertEquals(1, executeCount.get());
        Map<String, AiWorkflowNodeRunDO> updateMap = nodeRunUpdateMap();
        assertEquals(java.util.Arrays.asList("start", "llm_1"), nodeKeys());
        assertEquals(AiWorkflowNodeRunStatusEnum.CANCELED.getStatus(), updateMap.get("llm_1").getStatus());
        assertNull(updateMap.get("llm_1").getOutputs());
        assertEquals(java.util.Collections.singletonMap("prompt", "p"), updateMap.get("llm_1").getInputs());
        assertEquals("运行已停止", updateMap.get("llm_1").getErrorMessage());
        assertTrue(runUpdates.isEmpty());
    }

    @Test
    public void testExecute_stoppedBeforeFailureWritten() {
        // 节点执行失败时停止已提交：不写失败，记为已取消，运行不写失败
        final java.util.concurrent.atomic.AtomicBoolean stopped = new java.util.concurrent.atomic.AtomicBoolean();
        mockStopped(stopped);
        setUpExecutor(java.util.Collections.singletonList(llmHandler(() -> { }, () -> {
            stopped.set(true);
            throw new IllegalStateException("模型调用失败");
        }, new AtomicInteger(), 10)));

        executor.execute(run(new java.util.HashMap<String, Object>()), graph(LLM_GRAPH), null);

        assertEquals(java.util.Arrays.asList("start", "llm_1"), nodeKeys());
        assertEquals(AiWorkflowNodeRunStatusEnum.CANCELED.getStatus(), nodeRunUpdateMap().get("llm_1").getStatus());
        assertTrue(runUpdates.isEmpty());
    }

    @Test
    public void testExecute_stoppedBeforeSubmit() {
        // 准备输入期间本实例收到停止：不再执行（例如说生图，提交即计费）；用没有超时、直接执行的路径，节点线程路径同一处检查
        AtomicInteger executeCount = new AtomicInteger();
        setUpExecutor(java.util.Collections.singletonList(llmHandler(() -> executor.cancel(1L), () -> { }, executeCount, null)));

        executor.execute(run(new java.util.HashMap<String, Object>()), graph(LLM_GRAPH), null);

        assertEquals(0, executeCount.get());
        assertEquals(AiWorkflowNodeRunStatusEnum.CANCELED.getStatus(), nodeRunUpdateMap().get("llm_1").getStatus());
        assertTrue(runUpdates.isEmpty());
    }

    private List<String> nodeKeys() {
        List<String> keys = new ArrayList<>();
        for (AiWorkflowNodeRunDO nodeRun : insertedNodeRuns) {
            keys.add(nodeRun.getNodeKey());
        }
        return keys;
    }

    // ========== 并发与最长执行时长的配置 ==========

    @Test
    public void testCreateExecutor() {
        // 0：不限线程数，不排队
        ThreadPoolExecutor unlimited = AiWorkflowRunExecutor.createExecutor(0, "test-", 60);
        try {
            assertEquals(0, unlimited.getCorePoolSize());
            assertEquals(Integer.MAX_VALUE, unlimited.getMaximumPoolSize());
            assertTrue(unlimited.getQueue() instanceof SynchronousQueue);
        } finally {
            unlimited.shutdownNow();
        }
        // 正数：最多 limit 个线程，超出的 FIFO 排队，队列不设上限
        ThreadPoolExecutor limited = AiWorkflowRunExecutor.createExecutor(2, "test-", 60);
        try {
            assertEquals(2, limited.getCorePoolSize());
            assertEquals(2, limited.getMaximumPoolSize());
            assertTrue(limited.getQueue() instanceof LinkedBlockingQueue);
            assertEquals(Integer.MAX_VALUE, limited.getQueue().remainingCapacity());
        } finally {
            limited.shutdownNow();
        }
        // 节点线程：始终直接交接不排队，0 不限线程数，正数为线程上限（满了拒绝）
        ThreadPoolExecutor unlimitedNode = AiWorkflowRunExecutor.createNodeExecutor(0);
        try {
            assertEquals(Integer.MAX_VALUE, unlimitedNode.getMaximumPoolSize());
            assertTrue(unlimitedNode.getQueue() instanceof SynchronousQueue);
        } finally {
            unlimitedNode.shutdownNow();
        }
        ThreadPoolExecutor limitedNode = AiWorkflowRunExecutor.createNodeExecutor(2);
        try {
            assertEquals(0, limitedNode.getCorePoolSize());
            assertEquals(2, limitedNode.getMaximumPoolSize());
            assertTrue(limitedNode.getQueue() instanceof SynchronousQueue);
        } finally {
            limitedNode.shutdownNow();
        }
    }

    @Test
    public void testExecute_branchConcurrencyQueued() {
        // 每个运行只允许 1 个并行分支同时执行：另一个分支排队，而不是失败
        YudaoAiProperties aiProperties = new YudaoAiProperties();
        aiProperties.getWorkflow().setBranchConcurrency(1);
        setUpExecutor(ImmutableList.of(new FakeLlmNodeHandler()), aiProperties);

        long startMillis = System.currentTimeMillis();
        executor.execute(run(ImmutableMap.of()), graph(parallelGraph("sleep:500", "sleep:500", null)), null);
        long elapsed = System.currentTimeMillis() - startMillis;

        assertTrue(elapsed >= 1000, "elapsed=" + elapsed);
        nodeRunUpdateMap().values().forEach(update -> assertEquals(AiWorkflowNodeRunStatusEnum.SUCCESS.getStatus(), update.getStatus()));
        assertEquals(1, runUpdates.size());
        assertEquals(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), runUpdates.get(0).getStatus());
    }

    @Test
    public void testCreateNodeExecutor_full() throws InterruptedException {
        // 只有 1 个节点线程：唯一线程被占住时，新提交的任务不排队，直接拒绝
        ThreadPoolExecutor nodeExecutor = AiWorkflowRunExecutor.createNodeExecutor(1);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try {
            nodeExecutor.execute(() -> {
                started.countDown();
                try {
                    release.await();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(started.await(5, TimeUnit.SECONDS));

            assertThrows(RejectedExecutionException.class, () -> nodeExecutor.execute(() -> {}));
        } finally {
            release.countDown();
            nodeExecutor.shutdownNow();
        }
    }

    @Test
    public void testExecute_noRunTimeout() {
        // 默认不限最长执行时长：开始时间很早的运行也正常执行
        AiWorkflowRunDO run = run(ImmutableMap.of("n", 18)).setStartTime(LocalDateTime.now().minusDays(1));

        executor.execute(run, graph(BRANCH_GRAPH), null);

        assertEquals(AiWorkflowRunStatusEnum.SUCCESS.getStatus(), runUpdates.get(0).getStatus());
    }

    @Test
    public void testExecute_runTimeout() {
        // 配置为正数时沿用原逻辑：超过最长执行时长，节点开始前运行失败
        YudaoAiProperties aiProperties = new YudaoAiProperties();
        aiProperties.getWorkflow().setRunTimeout(Duration.ofMinutes(10));
        setUpExecutor(ImmutableList.of(), aiProperties);
        AiWorkflowRunDO run = run(ImmutableMap.of("n", 18)).setStartTime(LocalDateTime.now().minusMinutes(20));

        executor.execute(run, graph(BRANCH_GRAPH), null);

        assertTrue(insertedNodeRuns.isEmpty());
        assertEquals(AiWorkflowRunStatusEnum.FAILED.getStatus(), runUpdates.get(0).getStatus());
        assertEquals("超过最长执行时长（10 分钟）", runUpdates.get(0).getErrorMessage());
    }

    @Test
    public void testStaleRun_noRunTimeout() {
        // 默认不限最长执行时长：不按时长判定残留，启动时也不扫描
        assertNull(executor.getStaleRunStartTime());
        executor.cleanStaleRunList();
        verify(workflowRunService, never()).getWorkflowRunListByStatusAndStartTimeLt(any(), any());
    }

    @Test
    public void testStaleRun_runTimeout() {
        YudaoAiProperties aiProperties = new YudaoAiProperties();
        aiProperties.getWorkflow().setRunTimeout(Duration.ofMinutes(10));
        setUpExecutor(ImmutableList.of(), aiProperties);

        // 判定时间 = 当前时间 - 最长执行时长 - 余量
        LocalDateTime staleRunStartTime = executor.getStaleRunStartTime();
        assertTrue(staleRunStartTime.isBefore(LocalDateTime.now().minusMinutes(10)));
        assertTrue(staleRunStartTime.isAfter(LocalDateTime.now().minusMinutes(10).minus(AiWorkflowRunExecutor.STALE_RUN_GRACE)
                .minusMinutes(1)));
    }

    // ========== 单节点试跑 ==========

    @Test
    public void testDebugNode_success() {
        AiWorkflowRunGraph.Node node = AiWorkflowGraphParser.findNode(BRANCH_GRAPH, "big");

        AiWorkflowRunExecutor.NodeDebugResult result = executor.debugNode(1L, 1L, node, ImmutableMap.of("start", ImmutableMap.of("n", 5)));

        // 用手填的上游输出渲染；不创建节点运行
        assertTrue(result.success());
        assertEquals(ImmutableMap.of("output", "大：5"), result.outputs());
        assertNull(result.errorMessage());
        assertTrue(insertedNodeRuns.isEmpty());
        verify(workflowRunService, never()).createWorkflowNodeRun(any());
    }

    @Test
    public void testDebugNode_failed() {
        AiWorkflowRunGraph.Node node = AiWorkflowGraphParser.findNode(BRANCH_GRAPH, "start");

        AiWorkflowRunExecutor.NodeDebugResult result = executor.debugNode(1L, 1L, node, ImmutableMap.of());

        // 失败：返回原因与已准备的输入，不抛出异常
        assertEquals(false, result.success());
        assertEquals("缺少必填参数(n)", result.errorMessage());
        assertEquals(ImmutableMap.of("inputs", ImmutableMap.of()), result.inputs());
        assertNull(result.outputs());
    }

    @Test
    public void testDebugNode_timeout() {
        // 配置了超时的节点：提交到节点线程，超时后失败
        CountDownLatch release = new CountDownLatch(1);
        AiWorkflowNodeHandler slowHandler = new AiWorkflowNodeHandler() {
            @Override
            public AiWorkflowNodeTypeEnum getType() {
                return AiWorkflowNodeTypeEnum.HTTP;
            }

            @Override
            public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
                return ImmutableMap.of("url", "http://example.com");
            }

            @Override
            public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return AiWorkflowNodeResult.of(ImmutableMap.of("body", "late"));
            }

            @Override
            public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
                return 1;
            }
        };
        setUpExecutor(ImmutableList.of(slowHandler));
        AiWorkflowRunGraph.Node node = new AiWorkflowRunGraph.Node("http_1", AiWorkflowNodeTypeEnum.HTTP.getType(), "http_1",
                new com.alibaba.fastjson2.JSONObject());

        AiWorkflowRunExecutor.NodeDebugResult result = executor.debugNode(1L, 1L, node, ImmutableMap.of());
        release.countDown();

        assertEquals(false, result.success());
        assertEquals("执行超时（1 秒）", result.errorMessage());
        assertEquals(ImmutableMap.of("url", "http://example.com"), result.inputs());
    }

    private static AiWorkflowRunDO run(Map<String, Object> input) {
        AiWorkflowRunDO run = new AiWorkflowRunDO().setId(1L).setWorkflowId(1L).setUserId(1L).setInputs(input)
                .setStatus(AiWorkflowRunStatusEnum.RUNNING.getStatus()).setStartTime(LocalDateTime.now());
        run.setTenantId(1L);
        return run;
    }

    private static AiWorkflowRunGraph graph(String graph) {
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(graph);
        assertEquals(ImmutableList.of(), result.getErrors());
        return result.getGraph();
    }

}
