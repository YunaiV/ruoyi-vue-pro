package cn.iocoder.yudao.module.bpm.framework.flowable;

import cn.hutool.core.io.resource.ResourceUtil;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskApproveReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskRejectReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskReturnReqVO;
import cn.iocoder.yudao.module.bpm.dal.dataobject.definition.BpmProcessDefinitionInfoDO;
import cn.iocoder.yudao.module.bpm.enums.definition.BpmAutoApproveTypeEnum;
import cn.iocoder.yudao.module.bpm.enums.definition.BpmModelTypeEnum;
import cn.iocoder.yudao.module.bpm.enums.definition.BpmUserTaskAssignStartUserHandlerTypeEnum;
import cn.iocoder.yudao.module.bpm.enums.task.BpmReasonEnum;
import cn.iocoder.yudao.module.bpm.enums.task.BpmTaskStatusEnum;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnModelConstants;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.FlowableUtils;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceQueryServiceImpl;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceUpdateServiceImpl;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskQueryServiceImpl;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskUpdateServiceImpl;
import jakarta.annotation.Resource;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.delegate.DelegateExecution;
import org.flowable.task.api.Task;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link BpmTaskUpdateServiceImpl} 审批节点自动去重的 Flowable 集成测试
 *
 * <p>流程为 task1 -> task2 -> task3，其中 task3 不通过时驳回到 task1。</p>
 *
 * @author 芋道源码
 */
public class BpmTaskAutoApprovalFlowableTest extends BaseFlowableUnitTest {

    /**
     * 流程发起人，默认不参与审批
     */
    private static final Long START_USER_ID = 100L;

    @Resource
    private RepositoryService repositoryService;

    @Resource
    private BpmTaskQueryServiceImpl taskQueryService;
    @Resource
    private BpmTaskUpdateServiceImpl taskUpdateService;
    @Resource
    private BpmProcessInstanceQueryServiceImpl processInstanceQueryService;
    @Resource
    private BpmProcessInstanceUpdateServiceImpl processInstanceUpdateService;

    /**
     * 各节点追加的扩展元素
     */
    private final Map<String, String> extensionElements = new HashMap<>();
    private String deploymentId;

    @BeforeEach
    public void setUp() {
        mockFlowableBackedServices(repositoryService);
    }

    @AfterEach
    public void tearDown() {
        if (deploymentId != null) {
            repositoryService.deleteDeployment(deploymentId, true);
        }
    }

    @Test
    public void testProcessTaskAssigned_nodeApproveAll() {
        // 准备参数：流程不自动通过，task3 仅审批一次；task1、task3 都由用户 2 审批
        mockFlowAutoApprovalType(BpmAutoApproveTypeEnum.NONE);
        addAutoApprovalType("task3", BpmAutoApproveTypeEnum.APPROVE_ALL);
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 3L, 2L);

        // 调用
        approveTask(processInstanceId, "task1", 2L);
        approveTask(processInstanceId, "task2", 3L);
        // 断言：用户 2 已经审批过 task1，虽然不连续，task3 仍然自动通过，流程结束
        assertLastTask(processInstanceId, "task3", BpmTaskStatusEnum.APPROVE, BpmAutoApproveTypeEnum.APPROVE_ALL.getName());
        assertNull(processInstanceQueryService.getProcessInstance(processInstanceId));
    }

    @Test
    public void testProcessTaskAssigned_nodeApproveAll_flowNotConfig() {
        // 准备参数：流程未配置自动去重，task2 仅审批一次
        mockFlowAutoApprovalType(null);
        addAutoApprovalType("task2", BpmAutoApproveTypeEnum.APPROVE_ALL);
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 2L, 2L);

        // 调用
        approveTask(processInstanceId, "task1", 2L);
        // 断言：task2 自动通过；task3 未配置，跟随流程，需要人工审批
        assertLastTask(processInstanceId, "task2", BpmTaskStatusEnum.APPROVE, BpmAutoApproveTypeEnum.APPROVE_ALL.getName());
        assertRunningTask(processInstanceId, "task3", 2L);
    }

    @Test
    public void testProcessTaskAssigned_nodeApproveSequent() {
        // 准备参数：流程不自动通过，task2、task3 仅连续审批时自动通过
        mockFlowAutoApprovalType(BpmAutoApproveTypeEnum.NONE);
        addAutoApprovalType("task2", BpmAutoApproveTypeEnum.APPROVE_SEQUENT);
        addAutoApprovalType("task3", BpmAutoApproveTypeEnum.APPROVE_SEQUENT);
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 2L, 3L);

        // 调用
        approveTask(processInstanceId, "task1", 2L);
        // 断言：task2 的上一节点也由用户 2 审批，自动通过；task3 由用户 3 审批，不自动通过
        assertLastTask(processInstanceId, "task2", BpmTaskStatusEnum.APPROVE, BpmAutoApproveTypeEnum.APPROVE_SEQUENT.getName());
        assertRunningTask(processInstanceId, "task3", 3L);
    }

    @Test
    public void testProcessTaskAssigned_nodeApproveSequent_overrideFlow() {
        // 准备参数：流程仅审批一次，task3 仅连续审批时自动通过；task1、task3 都由用户 2 审批
        mockFlowAutoApprovalType(BpmAutoApproveTypeEnum.APPROVE_ALL);
        addAutoApprovalType("task3", BpmAutoApproveTypeEnum.APPROVE_SEQUENT);
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 3L, 2L);

        // 调用
        approveTask(processInstanceId, "task1", 2L);
        approveTask(processInstanceId, "task2", 3L);
        // 断言：task3 的上一节点由用户 3 审批，不连续，需要人工审批
        assertRunningTask(processInstanceId, "task3", 2L);
    }

    @Test
    public void testProcessTaskAssigned_nodeNone() {
        // 准备参数：流程仅审批一次，task2 不自动通过；所有节点都由用户 2 审批
        mockFlowAutoApprovalType(BpmAutoApproveTypeEnum.APPROVE_ALL);
        addAutoApprovalType("task2", BpmAutoApproveTypeEnum.NONE);
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 2L, 2L);

        // 调用：审批 task1
        approveTask(processInstanceId, "task1", 2L);
        // 断言：task2 需要人工审批，并发送待办通知
        assertRunningTaskNotified(processInstanceId, "task2", 2L);

        // 调用：审批 task2
        approveTask(processInstanceId, "task2", 2L);
        // 断言：只影响 task2，task3 仍然跟随流程自动通过
        assertLastTask(processInstanceId, "task3", BpmTaskStatusEnum.APPROVE, BpmAutoApproveTypeEnum.APPROVE_ALL.getName());
        assertNull(processInstanceQueryService.getProcessInstance(processInstanceId));
    }

    @Test
    public void testProcessTaskAssigned_nodeNone_startUserSkip() {
        // 准备参数：task2 不自动去重，但是配置了审批人与发起人相同时自动跳过；发起人、审批人都是用户 2
        mockFlowAutoApprovalType(BpmAutoApproveTypeEnum.APPROVE_ALL);
        addAutoApprovalType("task2", BpmAutoApproveTypeEnum.NONE);
        addExtensionElement("task2", BpmnModelConstants.USER_TASK_ASSIGN_START_USER_HANDLER_TYPE,
                BpmUserTaskAssignStartUserHandlerTypeEnum.SKIP.getType());
        String processInstanceId = startProcessInstance(2L, 2L, 2L, 3L);

        // 调用
        approveTask(processInstanceId, "task1", 2L);
        // 断言：关闭自动去重，不影响发起人自动跳过
        assertLastTask(processInstanceId, "task2", BpmTaskStatusEnum.APPROVE,
                BpmReasonEnum.ASSIGN_START_USER_APPROVE_WHEN_SKIP.getReason());
        assertRunningTask(processInstanceId, "task3", 3L);
    }

    @Test
    public void testProcessTaskAssigned_nodeInherit() {
        // 准备参数：流程仅连续审批时自动通过；task2 的配置为空，task3 未配置
        mockFlowAutoApprovalType(BpmAutoApproveTypeEnum.APPROVE_SEQUENT);
        addExtensionElement("task2", BpmnModelConstants.USER_TASK_AUTO_APPROVAL_TYPE, "");
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 2L, 2L);

        // 调用
        approveTask(processInstanceId, "task1", 2L);
        // 断言：task2、task3 都跟随流程，自动通过
        assertLastTask(processInstanceId, "task2", BpmTaskStatusEnum.APPROVE, BpmAutoApproveTypeEnum.APPROVE_SEQUENT.getName());
        assertLastTask(processInstanceId, "task3", BpmTaskStatusEnum.APPROVE, BpmAutoApproveTypeEnum.APPROVE_SEQUENT.getName());
        assertNull(processInstanceQueryService.getProcessInstance(processInstanceId));
    }

    @Test
    public void testProcessTaskAssigned_nodeInherit_blank() {
        // 准备参数：流程仅审批一次；task2 的配置为空格，task3 的配置为换行
        mockFlowAutoApprovalType(BpmAutoApproveTypeEnum.APPROVE_ALL);
        addExtensionElement("task2", BpmnModelConstants.USER_TASK_AUTO_APPROVAL_TYPE, "  ");
        addExtensionElement("task3", BpmnModelConstants.USER_TASK_AUTO_APPROVAL_TYPE, "\n");
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 2L, 2L);

        // 调用
        approveTask(processInstanceId, "task1", 2L);
        // 断言：task2、task3 都跟随流程，自动通过
        assertLastTask(processInstanceId, "task2", BpmTaskStatusEnum.APPROVE, BpmAutoApproveTypeEnum.APPROVE_ALL.getName());
        assertLastTask(processInstanceId, "task3", BpmTaskStatusEnum.APPROVE, BpmAutoApproveTypeEnum.APPROVE_ALL.getName());
        assertNull(processInstanceQueryService.getProcessInstance(processInstanceId));
    }

    @Test
    public void testProcessTaskAssigned_nodeInvalid() {
        // 准备参数：流程仅审批一次；task2 的配置为非法文本，task3 的配置为非法数字
        mockFlowAutoApprovalType(BpmAutoApproveTypeEnum.APPROVE_ALL);
        addExtensionElement("task2", BpmnModelConstants.USER_TASK_AUTO_APPROVAL_TYPE, "abc");
        addExtensionElement("task3", BpmnModelConstants.USER_TASK_AUTO_APPROVAL_TYPE, 9);
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 2L, 2L);

        // 调用，并断言：不自动通过，正常发送待办通知
        approveTask(processInstanceId, "task1", 2L);
        assertRunningTaskNotified(processInstanceId, "task2", 2L);
        approveTask(processInstanceId, "task2", 2L);
        assertRunningTaskNotified(processInstanceId, "task3", 2L);
    }

    @Test
    public void testProcessTaskAssigned_nodeApproveAll_returnTarget() {
        // 准备参数：task2 仅审批一次，用户 3 已经审批过 task2
        addAutoApprovalType("task2", BpmAutoApproveTypeEnum.APPROVE_ALL);
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 3L, 4L);
        approveTask(processInstanceId, "task1", 2L);
        approveTask(processInstanceId, "task2", 3L);

        // 调用：task3 退回到 task2
        returnTask(processInstanceId, "task3", 4L, "task2");
        // 断言：task2 需要用户 3 重新审批，不会因为退回前的审批自动通过
        assertRunningTaskNotified(processInstanceId, "task2", 3L);
    }

    @Test
    public void testProcessTaskAssigned_nodeApproveSequent_returnTarget() {
        // 准备参数：task2 仅连续审批时自动通过，task1、task2 都由用户 2 审批
        addAutoApprovalType("task2", BpmAutoApproveTypeEnum.APPROVE_SEQUENT);
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 2L, 4L);
        approveTask(processInstanceId, "task1", 2L);

        // 调用：task3 退回到 task2
        returnTask(processInstanceId, "task3", 4L, "task2");
        // 断言：task2 需要用户 2 重新审批，不会因为退回前审批过 task1 自动通过
        assertRunningTaskNotified(processInstanceId, "task2", 2L);
    }

    @Test
    public void testProcessTaskAssigned_nodeApproveAll_rejectReturn() {
        // 准备参数：task2 仅审批一次，用户 3 已经审批过 task2
        addAutoApprovalType("task2", BpmAutoApproveTypeEnum.APPROVE_ALL);
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 3L, 4L);
        approveTask(processInstanceId, "task1", 2L);
        approveTask(processInstanceId, "task2", 3L);

        // 调用：task3 不通过，驳回到 task1，由用户 2 重新审批
        taskUpdateService.rejectTask(4L, new BpmTaskRejectReqVO()
                .setId(assertRunningTask(processInstanceId, "task3", 4L).getId()).setReason("退回修改"));
        approveTask(processInstanceId, "task1", 2L);
        // 断言：再次流转到 task2 时，需要用户 3 重新审批
        assertRunningTaskNotified(processInstanceId, "task2", 3L);
    }

    @Test
    public void testProcessTaskAssigned_nodeApproveAll_approveAfterReturn() {
        // 准备参数：task2 仅审批一次，task1、task2 都由用户 2 审批
        addAutoApprovalType("task2", BpmAutoApproveTypeEnum.APPROVE_ALL);
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 2L, 4L);
        approveTask(processInstanceId, "task1", 2L);
        String task2Id = getLastTask(processInstanceId, "task2").getId();

        // 调用：task3 退回到 task1，用户 2 重新审批 task1
        returnTask(processInstanceId, "task3", 4L, "task1");
        approveTask(processInstanceId, "task1", 2L);
        // 断言：退回之后用户 2 已经重新审批过，新的 task2 自动通过
        assertNotEquals(task2Id, getLastTask(processInstanceId, "task2").getId());
        assertLastTask(processInstanceId, "task2", BpmTaskStatusEnum.APPROVE, BpmAutoApproveTypeEnum.APPROVE_ALL.getName());
        assertRunningTask(processInstanceId, "task3", 4L);
    }

    @Test
    public void testProcessTaskAssigned_nodeApproveAll_withdraw() {
        // 准备参数：task1 仅审批一次，用户 2 已经审批过 task1
        addAutoApprovalType("task1", BpmAutoApproveTypeEnum.APPROVE_ALL);
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 3L, 4L);
        String task1Id = approveTask(processInstanceId, "task1", 2L);

        // 调用：用户 2 撤回 task1
        taskUpdateService.withdrawTask(2L, task1Id);
        // 断言：task1 需要重新审批，不会因为撤回前的审批自动通过
        assertNotEquals(task1Id, assertRunningTaskNotified(processInstanceId, "task1", 2L).getId());
    }

    @Test
    public void testProcessTaskAssigned_nodeApproveAll_signEnable() {
        // 准备参数：task3 仅审批一次，并且需要签名
        addAutoApprovalType("task3", BpmAutoApproveTypeEnum.APPROVE_ALL);
        addExtensionElement("task3", BpmnModelConstants.SIGN_ENABLE, true);
        String processInstanceId = startProcessInstance(START_USER_ID, 2L, 3L, 2L);
        approveTask(processInstanceId, "task1", 2L);

        // 调用：审批 task2
        approveTask(processInstanceId, "task2", 3L);
        // 断言：task3 需要签名，不自动通过，正常发送待办通知
        Task task3 = assertRunningTaskNotified(processInstanceId, "task3", 2L);

        // 调用：用户 2 签名并审批 task3
        taskUpdateService.approveTask(2L, new BpmTaskApproveReqVO().setId(task3.getId()).setReason("同意")
                .setSignPicUrl("https://www.iocoder.cn/sign.png"));
        // 断言：流程结束
        assertLastTask(processInstanceId, "task3", BpmTaskStatusEnum.APPROVE, "同意");
        assertNull(processInstanceQueryService.getProcessInstance(processInstanceId));
    }

    /**
     * 设置流程的自动去重类型，未调用时为未配置
     */
    private void mockFlowAutoApprovalType(BpmAutoApproveTypeEnum autoApproveType) {
        doAnswer(invocation -> new BpmProcessDefinitionInfoDO().setProcessDefinitionId(invocation.getArgument(0))
                .setModelType(BpmModelTypeEnum.BPMN.getType())
                .setAutoApprovalType(autoApproveType != null ? autoApproveType.getType() : null))
                .when(processDefinitionService).getProcessDefinitionInfo(anyString());
    }

    private void addAutoApprovalType(String taskDefinitionKey, BpmAutoApproveTypeEnum autoApproveType) {
        addExtensionElement(taskDefinitionKey, BpmnModelConstants.USER_TASK_AUTO_APPROVAL_TYPE, autoApproveType.getType());
    }

    private void addExtensionElement(String taskDefinitionKey, String name, Object value) {
        extensionElements.merge(taskDefinitionKey,
                String.format("<flowable:%s>%s</flowable:%s>", name, value, name), String::concat);
    }

    /**
     * 部署追加扩展元素后的流程，并发起流程实例
     */
    private String startProcessInstance(Long startUserId, Long task1UserId, Long task2UserId, Long task3UserId) {
        // 1. 部署流程
        String xml = ResourceUtil.readUtf8Str("bpmn/three-step-approve.bpmn20.xml");
        for (Map.Entry<String, String> entry : extensionElements.entrySet()) {
            int index = xml.indexOf("</extensionElements>", xml.indexOf("<userTask id=\"" + entry.getKey() + "\""));
            xml = xml.substring(0, index) + entry.getValue() + xml.substring(index);
        }
        deploymentId = repositoryService.createDeployment().addString("three-step-approve.bpmn20.xml", xml).deploy().getId();

        // 2. 设置各节点的审批人
        Map<String, Long> userIds = new HashMap<>();
        userIds.put("task1", task1UserId);
        userIds.put("task2", task2UserId);
        userIds.put("task3", task3UserId);
        when(taskCandidateInvoker.calculateUsersByTask(any())).thenAnswer(invocation -> Collections.singleton(
                userIds.get(((DelegateExecution) invocation.getArgument(0)).getCurrentActivityId())));

        // 3. 发起流程
        return processInstanceUpdateService.createProcessInstance(startUserId, new BpmProcessInstanceCreateReqDTO()
                .setProcessDefinitionKey("threeStepApprove").setBusinessKey("business-1"));
    }

    private String approveTask(String processInstanceId, String taskDefinitionKey, Long userId) {
        Task task = assertRunningTask(processInstanceId, taskDefinitionKey, userId);
        taskUpdateService.approveTask(userId, new BpmTaskApproveReqVO().setId(task.getId()).setReason("同意"));
        return task.getId();
    }

    private void returnTask(String processInstanceId, String taskDefinitionKey, Long userId, String targetTaskDefinitionKey) {
        Task task = assertRunningTask(processInstanceId, taskDefinitionKey, userId);
        taskUpdateService.returnTask(userId, new BpmTaskReturnReqVO().setId(task.getId())
                .setTargetTaskDefinitionKey(targetTaskDefinitionKey).setReason("退回修改"));
    }

    /**
     * 获得节点最近一次创建的任务，包括已结束的任务
     */
    private HistoricTaskInstance getLastTask(String processInstanceId, String taskDefinitionKey) {
        List<HistoricTaskInstance> tasks = taskQueryService.getTaskListByProcessInstanceId(processInstanceId, false).stream()
                .filter(task -> taskDefinitionKey.equals(task.getTaskDefinitionKey())).collect(Collectors.toList());
        assertFalse(tasks.isEmpty());
        return tasks.get(0);
    }

    private void assertLastTask(String processInstanceId, String taskDefinitionKey, BpmTaskStatusEnum status, String reason) {
        HistoricTaskInstance task = getLastTask(processInstanceId, taskDefinitionKey);
        assertEquals(status.getStatus(), FlowableUtils.getTaskStatus(task));
        assertEquals(reason, FlowableUtils.getTaskReason(task));
    }

    /**
     * 断言流程实例只有一个进行中的任务，并返回该任务
     */
    private Task assertRunningTask(String processInstanceId, String taskDefinitionKey, Long userId) {
        List<Task> tasks = taskQueryService.getRunningTaskListByProcessInstanceId(processInstanceId, null, null);
        assertEquals(1, tasks.size());
        Task task = tasks.get(0);
        assertEquals(taskDefinitionKey, task.getTaskDefinitionKey());
        assertEquals(String.valueOf(userId), task.getAssignee());
        assertEquals(BpmTaskStatusEnum.RUNNING.getStatus(), FlowableUtils.getTaskStatus(task));
        return task;
    }

    /**
     * 断言流程实例只有一个进行中的任务，并且已经通知审批人处理
     */
    private Task assertRunningTaskNotified(String processInstanceId, String taskDefinitionKey, Long userId) {
        Task task = assertRunningTask(processInstanceId, taskDefinitionKey, userId);
        verify(messageService).sendMessageWhenTaskAssigned(argThat(reqDTO -> task.getId().equals(reqDTO.getTaskId())));
        return task;
    }

}
