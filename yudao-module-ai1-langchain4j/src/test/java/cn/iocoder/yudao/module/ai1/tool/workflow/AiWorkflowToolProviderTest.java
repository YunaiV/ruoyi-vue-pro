package cn.iocoder.yudao.module.ai1.tool.workflow;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowVersionDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowService;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiWorkflowToolProvider} 的单元测试：注册范围与顺序、入参 Schema、调用前复核、只传声明的参数、
 * 等待运行结束、成功 / 失败 / 停止 / 等待确认的结果、超时停止、回复停止时停止运行、不能运行时的错误
 *
 * @author 芋道源码
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class AiWorkflowToolProviderTest {

    private static final Long USER_ID = 100L;
    private static final Long OTHER_USER_ID = 200L;
    private static final String GRAPH = "{\"nodes\":[{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{\"parameters\":["
            + "{\"name\":\" city \",\"required\":true},{\"name\":\"days\"},{\"name\":\"\"},{\"name\":\"city\"}]}}},"
            + "{\"id\":\"end\",\"type\":\"end\",\"data\":{\"config\":{}}}],\"edges\":[]}";

    @InjectMocks
    private AiWorkflowToolProvider provider;

    @Mock
    private AiWorkflowService workflowService;
    @Mock
    private AiWorkflowRunService workflowRunService;
    @Mock
    private YudaoAiProperties aiProperties;

    private YudaoAiProperties.Session session;
    private AiWorkflowDO mine;
    private AiWorkflowDO publicOther;
    private AiToolContext context;

    @BeforeEach
    public void setUp() {
        session = new YudaoAiProperties.Session();
        session.getTool().setWorkflowTimeoutSeconds(30);
        when(aiProperties.getSession()).thenReturn(session);

        mine = workflow(1L, "出行规划", USER_ID, false, 3);
        mine.setRemark("按城市和天数生成行程");
        publicOther = workflow(2L, "报销审批", OTHER_USER_ID, true, 1);
        AiAgentDO agent = AiAgentDO.builder().userId(USER_ID).workflowEnabled(true).workflowIds(ImmutableList.of(2L, 1L, 2L)).build();
        context = AiToolContext.builder().userId(USER_ID).agent(agent).build();
        when(workflowService.getWorkflowMap(anyCollection())).thenReturn(ImmutableMap.of(1L, mine, 2L, publicOther));
        when(workflowService.getWorkflow(1L)).thenReturn(mine);
        when(workflowService.getWorkflowVersion(anyLong(), anyInt())).thenAnswer(invocation -> new AiWorkflowVersionDO()
                .setWorkflowId(invocation.getArgument(0)).setVersion(invocation.getArgument(1)).setGraph(GRAPH));
    }

    private static AiWorkflowDO workflow(Long id, String name, Long userId, boolean publicStatus, Integer version) {
        AiWorkflowDO workflow = new AiWorkflowDO();
        workflow.setId(id);
        workflow.setName(name);
        workflow.setUserId(userId);
        workflow.setPublicStatus(publicStatus);
        workflow.setStatus(0);
        workflow.setVersion(version);
        return workflow;
    }

    private AiWorkflowToolProvider.WorkflowTool tool() {
        return AiWorkflowToolProvider.buildWorkflowTool(mine, GRAPH);
    }

    // ========== 注册 ==========

    @Test
    public void testGetToolCallbacks_orderAndTitle() {
        List<?> callbacks = provider.getToolCallbacks(context);

        // 按挂载顺序、去重；标题登记为「工作流 · 名称」
        List<AiWorkflowToolProvider.WorkflowTool> tools = provider.getWorkflowTools(context);
        assertEquals(2, callbacks.size());
        assertEquals(ImmutableList.of("workflow_2", "workflow_1"), tools.stream().map(AiWorkflowToolProvider.WorkflowTool::getName).collect(Collectors.toList()));
        assertEquals("工作流 · 出行规划", context.getToolTitles().get("workflow_1"));
        assertEquals("工作流 · 报销审批", context.getToolTitles().get("workflow_2"));
    }

    @Test
    public void testGetToolCallbacks_skipUnusable() {
        // 他人未公开、停用、未发布的都不注册；线上版本缺失的也跳过
        publicOther.setPublicStatus(false);
        AiWorkflowDO disabled = workflow(3L, "停用", USER_ID, false, 1);
        disabled.setStatus(1);
        AiWorkflowDO unpublished = workflow(4L, "未发布", USER_ID, false, null);
        AiWorkflowDO noVersion = workflow(5L, "缺版本", USER_ID, false, 9);
        when(workflowService.getWorkflowMap(anyCollection())).thenReturn(ImmutableMap.of(1L, mine, 2L, publicOther, 3L, disabled,
                4L, unpublished, 5L, noVersion));
        when(workflowService.getWorkflowVersion(5L, 9)).thenReturn(null);
        context.getAgent().setWorkflowIds(ImmutableList.of(1L, 2L, 3L, 4L, 5L));

        List<AiWorkflowToolProvider.WorkflowTool> tools = provider.getWorkflowTools(context);

        assertEquals(ImmutableList.of("workflow_1"), tools.stream().map(AiWorkflowToolProvider.WorkflowTool::getName).collect(Collectors.toList()));
    }

    @Test
    public void testGetToolCallbacks_disabled() {
        context.getAgent().setWorkflowEnabled(false);

        assertTrue(provider.getToolCallbacks(context).isEmpty());
        verify(workflowService, never()).getWorkflowMap(anyCollection());
    }

    @Test
    public void testBuildWorkflowTool_schema() {
        AiWorkflowToolProvider.WorkflowTool tool = tool();

        // 参数名去掉首尾空格，空名、重复的跳过；必填的列入 required
        assertEquals(ImmutableList.of("city", "days"), tool.getParameterNames());
        Map<String, Object> schema = JsonUtils.parseMap(tool.getInputSchema());
        assertEquals("object", schema.get("type"));
        assertEquals(ImmutableList.of("city", "days"), ImmutableList.copyOf(((Map<?, ?>) schema.get("properties")).keySet()));
        assertEquals(ImmutableList.of("city"), schema.get("required"));
        assertEquals("运行工作流「出行规划」：按城市和天数生成行程。按参数调用，等待运行结束后返回工作流的输出", tool.getDescription());
        // 没有开始节点：空的 object Schema
        AiWorkflowToolProvider.WorkflowTool empty = AiWorkflowToolProvider.buildWorkflowTool(mine, "{\"nodes\":[],\"edges\":[]}");
        assertEquals("{\"type\":\"object\",\"properties\":{}}", empty.getInputSchema());
    }

    // ========== 调用 ==========

    @Test
    public void testExecute_success() {
        when(workflowRunService.executeWorkflow(eq(1L), anyMap(), eq(USER_ID))).thenReturn(91L);
        when(workflowRunService.getWorkflowRunStatus(91L)).thenReturn(AiWorkflowRunStatusEnum.RUNNING.getStatus(),
                AiWorkflowRunStatusEnum.SUCCESS.getStatus());
        when(workflowRunService.validateWorkflowRunExists(91L)).thenReturn(new AiWorkflowRunDO().setId(91L)
                .setStatus(AiWorkflowRunStatusEnum.SUCCESS.getStatus()).setOutputs(ImmutableMap.of("plan", "三天行程")));

        String result = provider.execute(context, tool(), ImmutableMap.of("city", "杭州", "days", "3", "extra", "x"));

        // 只传开始节点声明的参数；等到运行结束后返回输出
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> inputs = ArgumentCaptor.forClass(Map.class);
        verify(workflowRunService).executeWorkflow(eq(1L), inputs.capture(), eq(USER_ID));
        assertEquals(ImmutableMap.of("city", "杭州", "days", "3"), inputs.getValue());
        verify(workflowRunService, times(2)).getWorkflowRunStatus(91L);
        assertEquals("工作流运行成功（运行编号 91），输出：{\"plan\":\"三天行程\"}", result);
    }

    @Test
    public void testExecute_failed() {
        mockFinishedRun(AiWorkflowRunStatusEnum.FAILED.getStatus(), "缺少必填参数(city)");

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> provider.execute(context, tool(), ImmutableMap.of()));

        assertEquals("工作流运行失败（运行编号 91）：缺少必填参数(city)", ex.getMessage());
    }

    @Test
    public void testExecute_canceled() {
        mockFinishedRun(AiWorkflowRunStatusEnum.CANCELED.getStatus(), null);

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> provider.execute(context, tool(), null));

        assertEquals("工作流运行已停止（运行编号 91）", ex.getMessage());
    }

    @Test
    public void testExecute_waiting() {
        mockFinishedRun(AiWorkflowRunStatusEnum.WAITING.getStatus(), null);

        String result = provider.execute(context, tool(), ImmutableMap.of("city", "杭州"));

        // 运行到人工确认节点：不再等待，也不停止
        assertTrue(result.startsWith("工作流运行到人工确认节点，正在等待确认（运行编号 91）"), result);
        verify(workflowRunService, never()).stopWorkflowRun(anyLong());
    }

    @Test
    public void testExecute_timeout() {
        session.getTool().setWorkflowTimeoutSeconds(0);
        when(workflowRunService.executeWorkflow(eq(1L), anyMap(), eq(USER_ID))).thenReturn(91L);
        when(workflowRunService.getWorkflowRunStatus(91L)).thenReturn(AiWorkflowRunStatusEnum.RUNNING.getStatus());

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> provider.execute(context, tool(), ImmutableMap.of()));

        // 超时：停止这次运行，作为工具错误返回
        assertEquals("工作流运行超过 0 秒没有结束，已停止（运行编号 91）", ex.getMessage());
        verify(workflowRunService).stopWorkflowRun(91L);
    }

    @Test
    public void testExecute_timeoutStopFail() {
        // mock 方法（超时后停止失败：例如说运行恰好结束）
        session.getTool().setWorkflowTimeoutSeconds(0);
        when(workflowRunService.executeWorkflow(eq(1L), anyMap(), eq(USER_ID))).thenReturn(91L);
        when(workflowRunService.getWorkflowRunStatus(91L)).thenReturn(AiWorkflowRunStatusEnum.RUNNING.getStatus());
        doThrow(new ServiceException(1_040_011_102, "运行已结束")).when(workflowRunService).stopWorkflowRun(91L);

        // 调用，并断言异常：没有停止成功时不说已停止
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> provider.execute(context, tool(), ImmutableMap.of()));
        assertEquals("工作流运行超过 0 秒没有结束，停止未成功，请到「工作流 → 运行记录」中查看（运行编号 91）", ex.getMessage());
    }

    @Test
    public void testExecute_interrupted() throws Exception {
        // 等待期间回复被停止（生成线程被中断）：在独立线程里停止这次运行，作为工具错误返回，中断标记保留给上层
        when(workflowRunService.executeWorkflow(eq(1L), anyMap(), eq(USER_ID))).thenReturn(91L);
        when(workflowRunService.getWorkflowRunStatus(91L)).thenAnswer(invocation -> {
            Thread.currentThread().interrupt();
            return AiWorkflowRunStatusEnum.RUNNING.getStatus();
        });
        AtomicBoolean interruptedWhenStop = new AtomicBoolean(true);
        CountDownLatch stopped = new CountDownLatch(1);
        doAnswer(invocation -> {
            interruptedWhenStop.set(Thread.currentThread().isInterrupted());
            stopped.countDown();
            return null;
        }).when(workflowRunService).stopWorkflowRun(91L);

        try {
            IllegalStateException ex = assertThrows(IllegalStateException.class, () -> provider.execute(context, tool(), ImmutableMap.of()));

            assertEquals("回复已停止，已请求停止工作流运行，结果以运行记录为准（运行编号 91）", ex.getMessage());
            assertTrue(Thread.currentThread().isInterrupted());
            // 带着中断标志访问数据库会失败：停止在独立线程里执行，不带中断标志。先清除本线程的中断标志再等待
            Thread.interrupted();
            assertTrue(stopped.await(5, TimeUnit.SECONDS));
            assertFalse(interruptedWhenStop.get());
        } finally {
            // 清除中断标记，避免影响后续用例
            Thread.interrupted();
        }
    }

    @Test
    public void testExecute_unusable() {
        // 调用时按会话用户复核：已停用
        mine.setStatus(1);

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> provider.execute(context, tool(), ImmutableMap.of()));

        assertEquals("工作流已删除、停用、取消公开或还没有发布，不能运行", ex.getMessage());
        verify(workflowRunService, never()).executeWorkflow(anyLong(), anyMap(), anyLong());
    }

    @Test
    public void testExecute_executeFail() {
        // 发起运行失败（例如说图不合法）：业务错误原样返回给模型
        when(workflowRunService.executeWorkflow(eq(1L), anyMap(), eq(USER_ID)))
                .thenThrow(new ServiceException(1_040_011_003, "工作流图不合法：缺少结束节点"));

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> provider.execute(context, tool(), ImmutableMap.of()));

        assertEquals("工作流图不合法：缺少结束节点", ex.getMessage());
    }

    private void mockFinishedRun(Integer status, String errorMessage) {
        when(workflowRunService.executeWorkflow(eq(1L), anyMap(), eq(USER_ID))).thenReturn(91L);
        when(workflowRunService.getWorkflowRunStatus(91L)).thenReturn(status);
        when(workflowRunService.validateWorkflowRunExists(91L)).thenReturn(new AiWorkflowRunDO().setId(91L)
                .setStatus(status).setErrorMessage(errorMessage));
    }

}
