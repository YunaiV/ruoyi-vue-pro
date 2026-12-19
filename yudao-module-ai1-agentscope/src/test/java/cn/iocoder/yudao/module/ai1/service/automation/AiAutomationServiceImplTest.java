package cn.iocoder.yudao.module.ai1.service.automation;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.quartz.core.util.CronUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.AiAutomationPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.AiAutomationSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationLogDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.automation.AiAutomationLogMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.automation.AiAutomationMapper;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationLogStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationTargetTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationTriggerModeEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.automation.executor.AiAutomationAgentRunner;
import cn.iocoder.yudao.module.ai1.service.automation.executor.AiAutomationExecutor;
import cn.iocoder.yudao.module.ai1.service.automation.executor.AiAutomationWorkflowRunner;
import cn.iocoder.yudao.module.ai1.service.channel.AiChannelService;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowService;
import com.google.common.collect.ImmutableMap;
<<<<<<< HEAD
import javax.annotation.Resource;
=======
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiAutomationServiceImpl}、{@link AiAutomationExecutor} 的单元测试：覆盖保存校验、归属、手动执行、调度去重、
 * 补偿窗口、派发拒绝、超时收尾、引用校验
 *
 * 执行器的派发替换为同步执行（与线程池中一样在任务所属租户下执行），便于断言执行记录；
 * 执行线程池本身见 AiAutomationExecutorTest
 *
 * @author 芋道源码
 */
@Import({AiAutomationServiceImpl.class, AiAutomationLogServiceImpl.class, AiAutomationExecutor.class,
        AiAutomationWorkflowRunner.class, YudaoAiProperties.class})
public class AiAutomationServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;
    private static final Long AGENT_ID = 10L;
    private static final Long WORKFLOW_ID = 20L;
    private static final Long CHANNEL_ID = 30L;

    @Resource
    private AiAutomationServiceImpl automationService;

    @Resource
    private AiAutomationMapper automationMapper;
    @Resource
    private AiAutomationLogMapper automationLogMapper;

    @Resource
    private YudaoAiProperties aiProperties;

    @SpyBean
    private AiAutomationExecutor automationExecutor;

    @MockBean
    private AiAgentService agentService;
    @MockBean
    private AiWorkflowService workflowService;
    @MockBean
    private AiChannelService channelService;
    @MockBean
    private AiWorkflowRunService workflowRunService;
    @MockBean
    private AiAutomationAgentRunner agentRunner;

    @BeforeEach
    public void setUp() {
        mockExecuteSync();
    }

    // ========== 保存 ==========

    @Test
    public void testCreateAutomation_agent() {
        // 准备参数
        AiAutomationSaveReqVO reqVO = buildAgentReqVO("每日巡检");

        // 调用
        Long id = automationService.createAutomation(reqVO, USER_ID);
        // 断言：落库
        AiAutomationDO automation = automationMapper.selectById(id);
        assertEquals("每日巡检", automation.getName());
        assertEquals(USER_ID, automation.getUserId());
        assertEquals(AGENT_ID, automation.getTargetId());
        assertEquals(CHANNEL_ID, automation.getNotifyChannelId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), automation.getStatus());
        assertNull(automation.getLastExecuteTime());
        // 断言：以该用户的身份校验 Agent、通知渠道可用
        verify(agentService).validateAgentUsable(eq(AGENT_ID), eq(USER_ID));
        verify(channelService).validateChannelUsable(eq(CHANNEL_ID), eq(USER_ID));
    }

    @Test
    public void testCreateAutomation_cronInvalid() {
        // 准备参数
        AiAutomationSaveReqVO reqVO = buildAgentReqVO("错误 Cron").setCronExpression("every day");

        // 调用，并断言异常
        assertServiceException(() -> automationService.createAutomation(reqVO, USER_ID), AUTOMATION_CRON_INVALID);
        // 断言：没有创建
        assertEquals(0, automationMapper.selectCount());
    }

    @Test
    public void testCreateAutomation_agentInputEmpty() {
        // 准备参数
        AiAutomationSaveReqVO reqVO = buildAgentReqVO("没有输入").setInputPayload("  ");

        // 调用，并断言异常
        assertServiceException(() -> automationService.createAutomation(reqVO, USER_ID), AUTOMATION_AGENT_INPUT_EMPTY);
        // 断言：没有创建
        assertEquals(0, automationMapper.selectCount());
    }

    @Test
    public void testCreateAutomation_agentNotUsable() {
        // 准备参数
        AiAutomationSaveReqVO reqVO = buildAgentReqVO("不可用");
        // mock 方法（Agent 不存在或无权使用）
        when(agentService.validateAgentUsable(eq(AGENT_ID), eq(USER_ID))).thenThrow(exception(AGENT_NOT_ACCESSIBLE, AGENT_ID));

        // 调用，并断言异常
        assertServiceException(() -> automationService.createAutomation(reqVO, USER_ID), AGENT_NOT_ACCESSIBLE, AGENT_ID);
        // 断言：没有创建
        assertEquals(0, automationMapper.selectCount());
    }

    @Test
    public void testCreateAutomation_workflowInputInvalid() {
        // 调用，并断言异常：数组不是 JSON 对象
        assertServiceException(() -> automationService.createAutomation(buildWorkflowReqVO("数组", "[1, 2]"), USER_ID),
                AUTOMATION_INPUT_PAYLOAD_INVALID);
        // 调用，并断言异常：JSON 不完整
        assertServiceException(() -> automationService.createAutomation(buildWorkflowReqVO("坏 JSON", "{\"a\":"), USER_ID),
                AUTOMATION_INPUT_PAYLOAD_INVALID);
        // 断言：没有创建
        assertEquals(0, automationMapper.selectCount());

        // 调用：为空、JSON 对象都可以
        Long emptyInputId = automationService.createAutomation(buildWorkflowReqVO("空输入", null), USER_ID);
        Long objectInputId = automationService.createAutomation(buildWorkflowReqVO("对象", "{\"city\":\"杭州\"}"), USER_ID);
        // 断言
        assertNotNull(emptyInputId);
        assertNotNull(objectInputId);
        // 断言：先校验工作流可用，再校验输入：四次都校验了工作流
        verify(workflowService, times(4)).validateWorkflowUsable(eq(WORKFLOW_ID), eq(USER_ID));
    }

    @Test
    public void testCreateAutomation_channelDisabled() {
        // 准备参数
        AiAutomationSaveReqVO reqVO = buildAgentReqVO("渠道停用");
        // mock 方法（通知渠道已停用）
        when(channelService.validateChannelUsable(eq(CHANNEL_ID), eq(USER_ID))).thenThrow(exception(CHANNEL_DISABLE, "研发群"));

        // 调用，并断言异常
        assertServiceException(() -> automationService.createAutomation(reqVO, USER_ID), CHANNEL_DISABLE, "研发群");
        // 断言：没有创建
        assertEquals(0, automationMapper.selectCount());
    }

    @Test
    public void testUpdateAutomation_success() {
        // mock 数据
        Long id = automationService.createAutomation(buildAgentReqVO("原名"), USER_ID);
        // 准备参数：描述、通知渠道置空，Cron 带首尾空白
        AiAutomationSaveReqVO reqVO = buildAgentReqVO("新名").setId(id).setDescription(null).setNotifyChannelId(null)
                .setCronExpression(" 0 30 8 * * ? ");

        // 调用
        automationService.updateAutomation(reqVO, USER_ID);
        // 断言：描述、通知渠道允许置空，Cron 去掉首尾空白
        AiAutomationDO automation = automationMapper.selectById(id);
        assertEquals("新名", automation.getName());
        assertEquals("0 30 8 * * ?", automation.getCronExpression());
        assertNull(automation.getDescription());
        assertNull(automation.getNotifyChannelId());
    }

    @Test
    public void testUpdateAutomation_notMine() {
        // mock 数据
        Long id = automationService.createAutomation(buildAgentReqVO("原名"), USER_ID);
        // 准备参数
        AiAutomationSaveReqVO reqVO = buildAgentReqVO("新名").setId(id);

        // 调用，并断言异常：其他用户不能修改
        assertServiceException(() -> automationService.updateAutomation(reqVO, OTHER_USER_ID), AUTOMATION_NOT_EXISTS);
        // 断言：任务未被修改
        assertEquals("原名", automationMapper.selectById(id).getName());
    }

    @Test
    public void testUpdateAutomationStatus_success() {
        // mock 数据
        Long id = automationService.createAutomation(buildAgentReqVO("启停"), USER_ID);

        // 调用
        automationService.updateAutomationStatus(id, CommonStatusEnum.DISABLE.getStatus(), USER_ID);
        // 断言
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), automationMapper.selectById(id).getStatus());
    }

    @Test
    public void testUpdateAutomationStatus_notMine() {
        // mock 数据
        Long id = automationService.createAutomation(buildAgentReqVO("启停"), USER_ID);

        // 调用，并断言异常：其他用户不能启停
        assertServiceException(() -> automationService.updateAutomationStatus(id, CommonStatusEnum.DISABLE.getStatus(),
                OTHER_USER_ID), AUTOMATION_NOT_EXISTS);
        // 断言：状态未被修改
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), automationMapper.selectById(id).getStatus());
    }

    @Test
    public void testDeleteAutomation_success() {
        // mock 数据（要删除的任务及其执行记录）
        Long id = automationService.createAutomation(buildAgentReqVO("删除"), USER_ID);
        insertAutomationLog(id, AiAutomationLogStatusEnum.SUCCESS.getStatus(), LocalDateTime.now());
        // mock 数据（其它任务及其执行记录：不被波及）
        Long otherId = automationService.createAutomation(buildAgentReqVO("其它任务"), USER_ID);
        insertAutomationLog(otherId, AiAutomationLogStatusEnum.SUCCESS.getStatus(), LocalDateTime.now());

        // 调用
        automationService.deleteAutomation(id, USER_ID);
        // 断言：删除任务时同时删除执行记录
        assertNull(automationMapper.selectById(id));
        assertEquals(0, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, id));
        // 断言：其它任务及其执行记录仍在
        assertNotNull(automationMapper.selectById(otherId));
        assertEquals(1, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, otherId));
    }

    @Test
    public void testDeleteAutomation_notMine() {
        // mock 数据
        Long id = automationService.createAutomation(buildAgentReqVO("删除"), USER_ID);
        insertAutomationLog(id, AiAutomationLogStatusEnum.SUCCESS.getStatus(), LocalDateTime.now());

        // 调用，并断言异常：其他用户不能删除
        assertServiceException(() -> automationService.deleteAutomation(id, OTHER_USER_ID), AUTOMATION_NOT_EXISTS);
        // 断言：任务及其执行记录未被删除
        assertNotNull(automationMapper.selectById(id));
        assertEquals(1, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, id));
    }

    @Test
    public void testGetAutomationPage_onlyMine() {
        // mock 数据
        automationService.createAutomation(buildAgentReqVO("我的 A"), USER_ID);
        automationService.createAutomation(buildAgentReqVO("别人的"), OTHER_USER_ID);
        // 准备参数
        AiAutomationPageReqVO reqVO = new AiAutomationPageReqVO().setUserId(USER_ID);

        // 调用
        PageResult<AiAutomationDO> page = automationService.getAutomationPage(reqVO);
        // 断言：只查到自己的任务
        assertEquals(1, page.getTotal());
        assertEquals("我的 A", page.getList().get(0).getName());
    }

    // ========== 手动执行 ==========

    @Test
    public void testExecuteAutomation_workflowSuccess() {
        // mock 数据
        Long id = automationService.createAutomation(buildWorkflowReqVO("工作流", "{\"city\":\"杭州\"}"), USER_ID);
        // mock 方法（工作流运行成功）
        when(workflowRunService.executeWorkflow(eq(WORKFLOW_ID), any(), eq(USER_ID))).thenReturn(100L);
        when(workflowRunService.getWorkflowRunStatus(eq(100L))).thenReturn(AiWorkflowRunStatusEnum.SUCCESS.getStatus());
        when(workflowRunService.validateWorkflowRunExists(eq(100L))).thenReturn(new AiWorkflowRunDO().setId(100L)
                .setStatus(AiWorkflowRunStatusEnum.SUCCESS.getStatus()).setOutputs(ImmutableMap.of("answer", "晴")));

        // 调用
        Long logId = automationService.executeAutomation(id, USER_ID);
        // 断言：触发输入作为开始节点参数
        verify(workflowRunService).executeWorkflow(eq(WORKFLOW_ID), eq(ImmutableMap.of("city", "杭州")), eq(USER_ID));
        // 断言：执行记录
        AiAutomationLogDO automationLog = automationLogMapper.selectById(logId);
        assertEquals(AiAutomationTriggerModeEnum.MANUAL.getMode(), automationLog.getTriggerMode());
        assertEquals(AiAutomationLogStatusEnum.SUCCESS.getStatus(), automationLog.getStatus());
        assertEquals(100L, automationLog.getRefWorkflowRunId());
        assertEquals("{\"answer\":\"晴\"}", automationLog.getOutputSummary());
        assertNotNull(automationLog.getEndTime());
        assertNotNull(automationLog.getDurationMs());
        // 断言：任务的最近一次执行
        AiAutomationDO automation = automationMapper.selectById(id);
        assertNotNull(automation.getLastExecuteTime());
        assertEquals(AiAutomationLogStatusEnum.SUCCESS.getStatus(), automation.getLastExecuteStatus());
    }

    @Test
    public void testExecuteAutomation_workflowWaiting() {
        // mock 数据
        Long id = automationService.createAutomation(buildWorkflowReqVO("人工确认", null), USER_ID);
        // mock 方法（工作流运行到人工确认节点）
        when(workflowRunService.executeWorkflow(eq(WORKFLOW_ID), any(), eq(USER_ID))).thenReturn(101L);
        when(workflowRunService.getWorkflowRunStatus(eq(101L))).thenReturn(AiWorkflowRunStatusEnum.WAITING.getStatus());
        when(workflowRunService.validateWorkflowRunExists(eq(101L))).thenReturn(new AiWorkflowRunDO().setId(101L)
                .setStatus(AiWorkflowRunStatusEnum.WAITING.getStatus()));

        // 调用
        Long logId = automationService.executeAutomation(id, USER_ID);
        // 断言：等待人工确认记为成功
        AiAutomationLogDO automationLog = automationLogMapper.selectById(logId);
        assertEquals(AiAutomationLogStatusEnum.SUCCESS.getStatus(), automationLog.getStatus());
        assertEquals("等待人工确认（运行编号 101）", automationLog.getOutputSummary());
    }

    @Test
    public void testExecuteAutomation_workflowFailed() {
        // mock 数据
        Long id = automationService.createAutomation(buildWorkflowReqVO("失败", null), USER_ID);
        // mock 方法（工作流运行失败）
        when(workflowRunService.executeWorkflow(eq(WORKFLOW_ID), any(), eq(USER_ID))).thenReturn(102L);
        when(workflowRunService.getWorkflowRunStatus(eq(102L))).thenReturn(AiWorkflowRunStatusEnum.FAILED.getStatus());
        when(workflowRunService.validateWorkflowRunExists(eq(102L))).thenReturn(new AiWorkflowRunDO().setId(102L)
                .setStatus(AiWorkflowRunStatusEnum.FAILED.getStatus()).setErrorMessage("节点超时"));

        // 调用
        Long logId = automationService.executeAutomation(id, USER_ID);
        // 断言
        AiAutomationLogDO automationLog = automationLogMapper.selectById(logId);
        assertEquals(AiAutomationLogStatusEnum.FAILED.getStatus(), automationLog.getStatus());
        assertEquals("工作流运行失败（运行编号 102）：节点超时", automationLog.getErrorMessage());
        assertEquals(AiAutomationLogStatusEnum.FAILED.getStatus(), automationMapper.selectById(id).getLastExecuteStatus());
    }

    @Test
    public void testExecuteAutomation_workflowStartFailed() {
        // mock 数据
        Long id = automationService.createAutomation(buildWorkflowReqVO("启动失败", null), USER_ID);
        // mock 方法（工作流未发布，启动失败）
        when(workflowRunService.executeWorkflow(eq(WORKFLOW_ID), any(), eq(USER_ID)))
                .thenThrow(exception(WORKFLOW_NOT_PUBLISHED));

        // 调用
        Long logId = automationService.executeAutomation(id, USER_ID);
        // 断言
        AiAutomationLogDO automationLog = automationLogMapper.selectById(logId);
        assertEquals(AiAutomationLogStatusEnum.FAILED.getStatus(), automationLog.getStatus());
        assertEquals(WORKFLOW_NOT_PUBLISHED.getMsg(), automationLog.getErrorMessage());
        assertNull(automationLog.getRefWorkflowRunId());
    }

    @Test
    public void testExecuteAutomation_agentSuccessNotifyFailed() {
        // mock 数据
        Long id = automationService.createAutomation(buildAgentReqVO("Agent 任务"), USER_ID);
        // mock 方法（Agent 回复成功）
        when(agentRunner.run(eq(AGENT_ID), eq(USER_ID), anyString(), anyString(), anyLong()))
                .thenReturn(new AiAutomationAgentRunner.Result(200L, true, "发现 3 条慢 SQL", null));
        // mock 方法（推送失败）
        doThrow(exception(CHANNEL_SEND_FAIL, "研发群", "超时")).when(channelService)
                .sendChannelMessage(eq(CHANNEL_ID), eq(USER_ID), anyString(), anyString());

        // 调用
        Long logId = automationService.executeAutomation(id, USER_ID);
        // 断言：以任务所属用户的身份执行，超时取默认配置的 30 分钟，并推送结果
        verify(agentRunner).run(eq(AGENT_ID), eq(USER_ID), eq("定时任务 · Agent 任务"), eq("巡检昨天的慢 SQL"),
                eq(Duration.ofMinutes(30).toMillis()));
        verify(channelService).sendChannelMessage(eq(CHANNEL_ID), eq(USER_ID), eq("定时任务「Agent 任务」执行成功"),
                eq("发现 3 条慢 SQL"));
        // 断言：推送失败不改变执行状态，失败原因追加到摘要末尾
        AiAutomationLogDO automationLog = automationLogMapper.selectById(logId);
        assertEquals(AiAutomationLogStatusEnum.SUCCESS.getStatus(), automationLog.getStatus());
        assertEquals(200L, automationLog.getRefSessionId());
        assertEquals("发现 3 条慢 SQL\n\n通知推送失败：消息渠道(研发群)推送失败：超时", automationLog.getOutputSummary());
        assertNull(automationLog.getErrorMessage());
    }

    @Test
    public void testExecuteAutomation_agentFailedNotify() {
        // mock 数据
        Long id = automationService.createAutomation(buildAgentReqVO("Agent 失败"), USER_ID);
        // mock 方法（Agent 回复失败）
        when(agentRunner.run(eq(AGENT_ID), eq(USER_ID), anyString(), anyString(), anyLong()))
                .thenReturn(AiAutomationAgentRunner.Result.fail(201L, null, "模型调用失败"));

        // 调用
        Long logId = automationService.executeAutomation(id, USER_ID);
        // 断言：失败也推送
        verify(channelService).sendChannelMessage(eq(CHANNEL_ID), eq(USER_ID), eq("定时任务「Agent 失败」执行失败"),
                eq("模型调用失败"));
        // 断言：执行记录
        AiAutomationLogDO automationLog = automationLogMapper.selectById(logId);
        assertEquals(AiAutomationLogStatusEnum.FAILED.getStatus(), automationLog.getStatus());
        assertEquals(201L, automationLog.getRefSessionId());
        assertEquals("模型调用失败", automationLog.getErrorMessage());
        assertNull(automationLog.getOutputSummary());
    }

    @Test
    public void testExecuteAutomation_notMine() {
        // mock 数据
        Long id = automationService.createAutomation(buildAgentReqVO("别人的任务"), USER_ID);

        // 调用，并断言异常：其他用户不能执行
        assertServiceException(() -> automationService.executeAutomation(id, OTHER_USER_ID), AUTOMATION_NOT_EXISTS);
        // 断言：没有写入执行记录，也没有执行
        assertEquals(0, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, id));
        verifyNoInteractions(agentRunner);
    }

    @Test
    public void testExecuteAutomation_executing() {
        // mock 数据（有执行中的记录）
        Long id = automationService.createAutomation(buildAgentReqVO("执行中"), USER_ID);
        insertAutomationLog(id, AiAutomationLogStatusEnum.RUNNING.getStatus(), LocalDateTime.now());

        // 调用，并断言异常
        assertServiceException(() -> automationService.executeAutomation(id, USER_ID), AUTOMATION_EXECUTING);
        // 断言：没有新增执行记录，也没有执行
        assertEquals(1, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, id));
        verifyNoInteractions(agentRunner);
    }

    @Test
    public void testExecuteAutomation_staleRunning() {
        // mock 数据（执行中的记录已过期：实例重启没有回写）
        Long id = automationService.createAutomation(buildAgentReqVO("执行中"), USER_ID);
        AiAutomationLogDO staleLog = insertAutomationLog(id, AiAutomationLogStatusEnum.RUNNING.getStatus(),
                LocalDateTime.now().minusHours(2));
        // mock 方法
        when(agentRunner.run(eq(AGENT_ID), eq(USER_ID), anyString(), anyString(), anyLong()))
                .thenReturn(new AiAutomationAgentRunner.Result(202L, true, "ok", null));

        // 调用：可以执行
        Long logId = automationService.executeAutomation(id, USER_ID);
        // 断言
        assertNotNull(logId);
        // 断言：过期的记录已收尾为失败
        AiAutomationLogDO dbStaleLog = automationLogMapper.selectById(staleLog.getId());
        assertEquals(AiAutomationLogStatusEnum.FAILED.getStatus(), dbStaleLog.getStatus());
        assertNotNull(dbStaleLog.getEndTime());
        assertEquals("执行超过 35 分钟没有回写结果（可能是实例重启），已记为失败", dbStaleLog.getErrorMessage());

        // mock 方法：清空本次执行留下的调用
        clearInvocations(agentRunner, channelService);
        // 调用：陈旧的执行线程继续执行
        automationExecutor.executeInTenant(staleLog.getId());
        // 断言：不再执行、推送
        verifyNoInteractions(agentRunner, channelService);
    }

    @Test
    public void testExecuteAutomation_rejected() {
        // mock 数据
        Long id = automationService.createAutomation(buildAgentReqVO("线程池已满"), USER_ID);
        // mock 方法（线程池拒绝派发）
        doThrow(new TaskRejectedException("线程池已满")).when(automationExecutor).execute(any(), any());

        // 调用：派发被拒绝
        Long logId = automationService.executeAutomation(id, USER_ID);
        // 断言：记录收尾为失败，没有执行
        AiAutomationLogDO automationLog = automationLogMapper.selectById(logId);
        assertEquals(AiAutomationLogStatusEnum.FAILED.getStatus(), automationLog.getStatus());
        assertEquals("执行线程繁忙，本次没有执行，请稍后重试", automationLog.getErrorMessage());
        assertNotNull(automationLog.getEndTime());
        assertEquals(AiAutomationLogStatusEnum.FAILED.getStatus(), automationMapper.selectById(id).getLastExecuteStatus());
        verifyNoInteractions(agentRunner);

        // mock 方法：恢复派发
        mockExecuteSync();
        when(agentRunner.run(eq(AGENT_ID), eq(USER_ID), anyString(), anyString(), anyLong()))
                .thenReturn(new AiAutomationAgentRunner.Result(204L, true, "ok", null));
        // 调用：再次执行
        Long nextLogId = automationService.executeAutomation(id, USER_ID);
        // 断言：被拒绝的记录不再阻止下一次执行
        assertNotNull(nextLogId);
    }

    @Test
    public void testExecuteAutomation_staleClosedWhileRunning() {
        // mock 数据
        Long id = automationService.createAutomation(buildAgentReqVO("执行中被收尾"), USER_ID);
        // mock 方法（执行期间记录被超时收尾）
        when(agentRunner.run(eq(AGENT_ID), eq(USER_ID), anyString(), anyString(), anyLong())).thenAnswer(invocation -> {
            automationLogMapper.updateListByStatusAndStartTimeLe(AiAutomationLogStatusEnum.RUNNING.getStatus(),
                    LocalDateTime.now().plusMinutes(1), new AiAutomationLogDO()
                            .setStatus(AiAutomationLogStatusEnum.FAILED.getStatus()).setErrorMessage("已收尾"));
            return new AiAutomationAgentRunner.Result(205L, true, "ok", null);
        });

        // 调用
        Long logId = automationService.executeAutomation(id, USER_ID);
        // 断言：不推送，也不覆盖收尾的结果
        verify(channelService, never()).sendChannelMessage(any(), any(), any(), any());
        AiAutomationLogDO automationLog = automationLogMapper.selectById(logId);
        assertEquals(AiAutomationLogStatusEnum.FAILED.getStatus(), automationLog.getStatus());
        assertEquals("已收尾", automationLog.getErrorMessage());
        assertNull(automationLog.getRefSessionId());
        assertNull(automationMapper.selectById(id).getLastExecuteStatus());
    }

    @Test
    public void testExecuteAutomation_deletedWhileRunning() {
        // mock 数据
        Long id = automationService.createAutomation(buildAgentReqVO("执行中删除"), USER_ID);
        // mock 方法（执行期间任务被删除：执行记录一起删除）
        when(agentRunner.run(eq(AGENT_ID), eq(USER_ID), anyString(), anyString(), anyLong())).thenAnswer(invocation -> {
            automationService.deleteAutomation(id, USER_ID);
            return new AiAutomationAgentRunner.Result(206L, true, "ok", null);
        });

        // 调用
        Long logId = automationService.executeAutomation(id, USER_ID);
        // 断言：不推送，也不回写
        verify(channelService, never()).sendChannelMessage(any(), any(), any(), any());
        assertNull(automationLogMapper.selectById(logId));
        assertNull(automationMapper.selectById(id));
    }

    // ========== 调度 ==========

    @Test
    public void testTriggerDueAutomations() {
        // mock 数据（每分钟一次、两分钟前执行过：到点）
        LocalDateTime twoMinutesAgo = LocalDateTime.now().withNano(0).minusMinutes(2);
        Long dueId = automationService.createAutomation(buildAgentReqVO("每分钟").setCronExpression("0 * * * * ?")
                .setNotifyChannelId(null), USER_ID);
        automationMapper.updateById(new AiAutomationDO().setId(dueId).setLastExecuteTime(twoMinutesAgo));
        // mock 数据（已暂停：不触发）
        Long pausedId = automationService.createAutomation(buildAgentReqVO("已暂停").setCronExpression("0 * * * * ?")
                .setStatus(CommonStatusEnum.DISABLE.getStatus()), USER_ID);
        automationMapper.updateById(new AiAutomationDO().setId(pausedId).setLastExecuteTime(twoMinutesAgo));
        // mock 数据（每年一次、2099 年才触发：不到点）
        Long yearlyId = automationService.createAutomation(buildAgentReqVO("每年").setCronExpression("0 0 0 1 1 ? 2099"),
                USER_ID);
        // mock 方法
        when(agentRunner.run(eq(AGENT_ID), eq(USER_ID), anyString(), anyString(), anyLong()))
                .thenReturn(new AiAutomationAgentRunner.Result(300L, true, "ok", null));

        // 调用：第一次扫描
        int count = automationService.triggerDueAutomations();
        // 断言：只触发到点的任务
        assertEquals(1, count);
        AiAutomationLogDO automationLog = getOnlyLog(dueId);
        assertEquals(AiAutomationTriggerModeEnum.CRON.getMode(), automationLog.getTriggerMode());
        assertEquals(AiAutomationLogStatusEnum.SUCCESS.getStatus(), automationLog.getStatus());
        assertEquals(0, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, pausedId));
        assertEquals(0, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, yearlyId));
        assertTrue(automationMapper.selectById(dueId).getLastExecuteTime().isAfter(twoMinutesAgo));

        // 调用：同一分钟内再次扫描
        int secondCount = automationService.triggerDueAutomations();
        // 断言：最近一次执行时间已更新，不重复触发
        assertEquals(0, secondCount);
        getOnlyLog(dueId);
    }

    @Test
    public void testTriggerAutomationIfDue_concurrent() {
        // 准备参数
        LocalDateTime now = LocalDateTime.now().withNano(0);
        // mock 数据（两分钟前执行过）
        Long id = createEveryMinuteAutomation("多实例", now.minusMinutes(2));
        // 准备参数：扫描时读到的任务
        AiAutomationDO stale = automationMapper.selectById(id);
        // mock 数据（另一个实例先触发：最近一次执行时间已变化，即使按新值仍到点，也交给下一轮重新判断）
        automationMapper.updateById(new AiAutomationDO().setId(id).setLastExecuteTime(now.minusMinutes(1)));

        // 调用
        boolean triggered = automationService.triggerAutomationIfDue(stale, now);
        // 断言：不触发，不覆盖另一个实例记录的执行时间
        assertFalse(triggered);
        assertEquals(0, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, id));
        assertEquals(now.minusMinutes(1), automationMapper.selectById(id).getLastExecuteTime());
    }

    @Test
    public void testTriggerAutomationIfDue_concurrentSamePoint() {
        // 准备参数
        LocalDateTime now = LocalDateTime.now().withNano(0);
        // mock 数据（两分钟前执行过）
        Long id = createEveryMinuteAutomation("多实例同一触发点", now.minusMinutes(2));
        // 准备参数：扫描时读到的任务
        AiAutomationDO stale = automationMapper.selectById(id);
        // mock 数据（另一个实例先在本次扫描时间触发：锁定后重读，最近一次执行时间已更新，不再到点）
        automationMapper.updateById(new AiAutomationDO().setId(id).setLastExecuteTime(now));

        // 调用
        boolean triggered = automationService.triggerAutomationIfDue(stale, now);
        // 断言
        assertFalse(triggered);
        assertEquals(0, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, id));
    }

    @Test
    public void testTriggerAutomationIfDue_disabledAfterScan() {
        // 准备参数
        LocalDateTime now = LocalDateTime.now().withNano(0);
        // mock 数据（两分钟前执行过）
        Long id = createEveryMinuteAutomation("扫描后暂停", now.minusMinutes(2));
        // 准备参数：扫描时读到的任务
        AiAutomationDO scanned = automationMapper.selectById(id);
        // mock 数据（扫描后被暂停：锁定后按当前配置复核，不触发）
        automationMapper.updateById(new AiAutomationDO().setId(id).setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用
        boolean triggered = automationService.triggerAutomationIfDue(scanned, now);
        // 断言：不触发，不记录执行时间
        assertFalse(triggered);
        assertEquals(0, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, id));
        assertEquals(now.minusMinutes(2), automationMapper.selectById(id).getLastExecuteTime());
    }

    @Test
    public void testTriggerAutomationIfDue_executing() {
        // 准备参数
        LocalDateTime now = LocalDateTime.now().withNano(0);
        // mock 数据（两分钟前执行过，上一次还在执行）
        Long id = createEveryMinuteAutomation("上次未结束", now.minusMinutes(2));
        insertAutomationLog(id, AiAutomationLogStatusEnum.RUNNING.getStatus(), now.minusMinutes(1));
        // 准备参数：扫描时读到的任务
        AiAutomationDO automation = automationMapper.selectById(id);

        // 调用
        boolean triggered = automationService.triggerAutomationIfDue(automation, now);
        // 断言：跳过，不记录执行时间
        assertFalse(triggered);
        assertEquals(1, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, id));
        assertEquals(now.minusMinutes(2), automationMapper.selectById(id).getLastExecuteTime());
        verifyNoInteractions(agentRunner);
    }

    @Test
    public void testTriggerAutomationIfDue_misfireWindow() {
        // 准备参数：9:03 扫描，错过了 9:00 的触发点
        LocalDateTime now = LocalDate.now().atTime(9, 3);
        // mock 数据（每天 9 点执行，最近一次执行在前一天）
        Long id = automationService.createAutomation(buildAgentReqVO("补偿窗口").setNotifyChannelId(null), USER_ID);
        automationMapper.updateById(new AiAutomationDO().setId(id).setLastExecuteTime(now.minusDays(1)));
        // 准备参数：扫描时读到的任务
        AiAutomationDO automation = automationMapper.selectById(id);
        // mock 方法
        when(agentRunner.run(eq(AGENT_ID), eq(USER_ID), anyString(), anyString(), anyLong()))
                .thenReturn(new AiAutomationAgentRunner.Result(301L, true, "ok", null));

        // 调用：补偿窗口配置为 2 分钟，9:00 在窗口之外
        aiProperties.getAutomation().setMisfireWindowMinutes(2);
        boolean triggered;
        try {
            triggered = automationService.triggerAutomationIfDue(automation, now);
        } finally {
            aiProperties.getAutomation().setMisfireWindowMinutes(5);
        }
        // 断言：不补触发
        assertFalse(triggered);
        assertEquals(0, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, id));

        // 调用：默认补偿窗口 5 分钟，9:00 在窗口之内
        boolean triggeredInWindow = automationService.triggerAutomationIfDue(automation, now);
        // 断言：补触发一次
        assertTrue(triggeredInWindow);
        assertEquals(AiAutomationLogStatusEnum.SUCCESS.getStatus(), getOnlyLog(id).getStatus());
    }

    @Test
    public void testTriggerDueAutomations_closeStaleLog() {
        // mock 数据（已暂停的任务：一条过期、一条没过期的执行中记录）
        Long id = automationService.createAutomation(buildAgentReqVO("已暂停")
                .setStatus(CommonStatusEnum.DISABLE.getStatus()), USER_ID);
        AiAutomationLogDO staleLog = insertAutomationLog(id, AiAutomationLogStatusEnum.RUNNING.getStatus(),
                LocalDateTime.now().minusHours(2));
        AiAutomationLogDO runningLog = insertAutomationLog(id, AiAutomationLogStatusEnum.RUNNING.getStatus(),
                LocalDateTime.now().minusMinutes(10));

        // 调用
        int count = automationService.triggerDueAutomations();
        // 断言：过期的执行中记录收尾为失败，没过期的保持执行中
        assertEquals(0, count);
        assertEquals(AiAutomationLogStatusEnum.FAILED.getStatus(), automationLogMapper.selectById(staleLog.getId()).getStatus());
        assertEquals(AiAutomationLogStatusEnum.RUNNING.getStatus(), automationLogMapper.selectById(runningLog.getId()).getStatus());
    }

    @Test
    public void testGetNextTime() {
        // 准备参数
        LocalDateTime base = LocalDateTime.of(2026, 12, 13, 8, 59, 30);

        // 调用
        LocalDateTime nextTime = CronUtils.getNextTime("0 0 9 * * ?", base);
        // 断言
        assertEquals(LocalDateTime.of(2026, 12, 13, 9, 0, 0), nextTime);
    }

    @Test
    public void testGetNextTime_excludeAfterTime() {
        // 准备参数：起点正好是触发点
        LocalDateTime base = LocalDateTime.of(2026, 12, 13, 9, 0, 0);

        // 调用
        LocalDateTime nextTime = CronUtils.getNextTime("0 0 9 * * ?", base);
        // 断言：不含起点，取下一天
        assertEquals(LocalDateTime.of(2026, 12, 14, 9, 0, 0), nextTime);
    }

    @Test
    public void testGetNextTime_noNext() {
        // 准备参数
        LocalDateTime base = LocalDateTime.of(2026, 12, 13, 8, 59, 30);

        // 调用：只在 2020 年触发
        LocalDateTime nextTime = CronUtils.getNextTime("0 0 0 1 1 ? 2020", base);
        // 断言
        assertNull(nextTime);
    }

    @Test
    public void testGetNextTime_cronInvalid() {
        // 准备参数
        LocalDateTime base = LocalDateTime.of(2026, 12, 13, 8, 59, 30);

        // 调用
        LocalDateTime nextTime = CronUtils.getNextTime("bad cron", base);
        // 断言
        assertNull(nextTime);
    }

    // ========== 引用校验 ==========

    @Test
    public void testValidateAgentNotUsed() {
        // mock 数据（分别引用 Agent、工作流的任务）
        automationService.createAutomation(buildAgentReqVO("引用 Agent"), USER_ID);
        automationService.createAutomation(buildWorkflowReqVO("引用工作流", null), USER_ID);

        // 调用，并断言异常
        assertServiceException(() -> automationService.validateAgentNotUsed(AGENT_ID), AUTOMATION_AGENT_USED);
        // 断言：类型不同、编号相同时不算引用
        assertDoesNotThrow(() -> automationService.validateAgentNotUsed(WORKFLOW_ID));
    }

    @Test
    public void testValidateWorkflowNotUsed() {
        // mock 数据（分别引用 Agent、工作流的任务）
        automationService.createAutomation(buildAgentReqVO("引用 Agent"), USER_ID);
        automationService.createAutomation(buildWorkflowReqVO("引用工作流", null), USER_ID);

        // 调用，并断言异常
        assertServiceException(() -> automationService.validateWorkflowNotUsed(WORKFLOW_ID), AUTOMATION_WORKFLOW_USED);
        // 断言：类型不同、编号相同时不算引用
        assertDoesNotThrow(() -> automationService.validateWorkflowNotUsed(AGENT_ID));
    }

    // ========== 辅助方法 ==========

    /**
     * 构建 Agent 目标的保存请求：已启用，每天 9 点执行，配置了通知渠道
     *
     * @param name 任务名称
     * @return 保存请求
     */
    private static AiAutomationSaveReqVO buildAgentReqVO(String name) {
        return new AiAutomationSaveReqVO().setName(name).setDescription("描述").setCronExpression("0 0 9 * * ?")
                .setTargetType(AiAutomationTargetTypeEnum.AGENT.getType()).setTargetId(AGENT_ID)
                .setInputPayload("巡检昨天的慢 SQL").setNotifyChannelId(CHANNEL_ID)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    /**
     * 构建工作流目标的保存请求：在 {@link #buildAgentReqVO(String)} 的基础上换成工作流，不配置通知渠道
     *
     * @param name         任务名称
     * @param inputPayload 触发输入
     * @return 保存请求
     */
    private static AiAutomationSaveReqVO buildWorkflowReqVO(String name, String inputPayload) {
        return buildAgentReqVO(name).setTargetType(AiAutomationTargetTypeEnum.WORKFLOW.getType())
                .setTargetId(WORKFLOW_ID).setInputPayload(inputPayload).setNotifyChannelId(null);
    }

    /**
     * 获得任务唯一的执行记录，并断言只有一条
     *
     * @param automationId 定时任务编号
     * @return 执行记录
     */
    private AiAutomationLogDO getOnlyLog(Long automationId) {
        List<AiAutomationLogDO> logs = automationLogMapper.selectList(AiAutomationLogDO::getAutomationId, automationId);
        assertEquals(1, logs.size());
        return logs.get(0);
    }

    /**
     * 创建每分钟执行一次的 Agent 任务，并设置最近一次执行时间
     *
     * @param name            任务名称
     * @param lastExecuteTime 最近一次执行时间
     * @return 定时任务编号
     */
    private Long createEveryMinuteAutomation(String name, LocalDateTime lastExecuteTime) {
        Long id = automationService.createAutomation(buildAgentReqVO(name).setCronExpression("0 * * * * ?"), USER_ID);
        automationMapper.updateById(new AiAutomationDO().setId(id).setLastExecuteTime(lastExecuteTime));
        return id;
    }

    /**
     * 插入一条定时触发的执行记录
     *
     * @param automationId 定时任务编号
     * @param status       执行状态
     * @param startTime    开始时间
     * @return 执行记录
     */
    private AiAutomationLogDO insertAutomationLog(Long automationId, Integer status, LocalDateTime startTime) {
        AiAutomationLogDO automationLog = new AiAutomationLogDO().setAutomationId(automationId)
                .setTriggerMode(AiAutomationTriggerModeEnum.CRON.getMode()).setStatus(status).setStartTime(startTime);
        automationLogMapper.insert(automationLog);
        return automationLog;
    }

    /**
     * 派发改为在当前线程同步执行，与执行线程池中一样在任务所属租户下执行
     */
    private void mockExecuteSync() {
        doAnswer(invocation -> {
            TenantUtils.execute(invocation.<Long>getArgument(0),
                    () -> automationExecutor.executeInTenant(invocation.<Long>getArgument(1)));
            return null;
        }).when(automationExecutor).execute(any(), any());
    }

}
