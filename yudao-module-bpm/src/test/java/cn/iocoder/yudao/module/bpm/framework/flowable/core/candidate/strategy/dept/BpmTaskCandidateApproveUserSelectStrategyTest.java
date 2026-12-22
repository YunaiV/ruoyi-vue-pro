package cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.strategy.dept;

import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceQueryService;
import org.assertj.core.util.Sets;
import org.flowable.engine.delegate.DelegateExecution;
import org.flowable.engine.runtime.ProcessInstance;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link BpmTaskCandidateApproveUserSelectStrategy} 的单元测试类
 *
 * @author 芋道源码
 */
public class BpmTaskCandidateApproveUserSelectStrategyTest extends BaseMockitoUnitTest {

    @InjectMocks
    private BpmTaskCandidateApproveUserSelectStrategy strategy;

    @Mock
    private BpmProcessInstanceQueryService processInstanceQueryService;

    @Test
    public void testCalculateUsersByTask() {
        // mock 方法（流程实例：审批人为 activity_001 选择了下一个节点的审批人）
        DelegateExecution execution = mockExecution("activity_001");

        // 调用
        Set<Long> userIds = strategy.calculateUsersByTask(execution, null);
        // 断言
        assertEquals(Sets.newLinkedHashSet(1L, 2L), userIds);
    }

    @Test
    public void testCalculateUsersByTask_activityNotSelected() {
        // mock 方法（当前节点没有被选择审批人）
        DelegateExecution execution = mockExecution("activity_002");

        // 调用
        Set<Long> userIds = strategy.calculateUsersByTask(execution, null);
        // 断言
        assertTrue(userIds.isEmpty());
    }

    @Test
    public void testCalculateUsersByActivity() {
        // 准备参数
        Map<String, Object> processVariables = buildProcessVariables();

        // 调用，并断言：命中选择的节点
        assertEquals(Sets.newLinkedHashSet(1L, 2L), strategy.calculateUsersByActivity(null, "activity_001", null,
                null, null, processVariables));

        // 调用，并断言：未选择的节点、没有选择记录、没有流程变量时，返回空，由前端提示选择
        assertTrue(strategy.calculateUsersByActivity(null, "activity_002", null,
                null, null, processVariables).isEmpty());
        assertTrue(strategy.calculateUsersByActivity(null, "activity_001", null,
                null, null, new HashMap<>()).isEmpty());
        assertTrue(strategy.calculateUsersByActivity(null, "activity_001", null,
                null, null, null).isEmpty());
    }

    private DelegateExecution mockExecution(String activityId) {
        DelegateExecution execution = mock(DelegateExecution.class);
        when(execution.getProcessInstanceId()).thenReturn("process-instance-1");
        when(execution.getCurrentActivityId()).thenReturn(activityId);
        ProcessInstance processInstance = mock(ProcessInstance.class);
        when(processInstance.getProcessVariables()).thenReturn(buildProcessVariables());
        when(processInstanceQueryService.getProcessInstance("process-instance-1")).thenReturn(processInstance);
        return execution;
    }

    private static Map<String, Object> buildProcessVariables() {
        Map<String, Object> processVariables = new HashMap<>();
        processVariables.put(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_APPROVE_USER_SELECT_ASSIGNEES,
                MapUtil.of("activity_001", ListUtil.of(1L, 2L)));
        return processVariables;
    }

}
