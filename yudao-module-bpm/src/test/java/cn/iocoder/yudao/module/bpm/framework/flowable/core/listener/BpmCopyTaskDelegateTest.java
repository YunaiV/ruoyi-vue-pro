package cn.iocoder.yudao.module.bpm.framework.flowable.core.listener;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceCopyService;
import org.assertj.core.util.Sets;
import org.flowable.bpmn.model.ServiceTask;
import org.flowable.engine.delegate.DelegateExecution;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Collections;
import java.util.Set;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link BpmCopyTaskDelegate} 的单元测试类
 *
 * @author 芋道源码
 */
public class BpmCopyTaskDelegateTest extends BaseMockitoUnitTest {

    @InjectMocks
    private BpmCopyTaskDelegate copyTaskDelegate;

    @Mock
    private BpmTaskCandidateInvoker taskCandidateInvoker;
    @Mock
    private BpmProcessInstanceCopyService processInstanceCopyService;

    @Test
    public void testExecute_copy() {
        // 准备参数
        ServiceTask copyNode = new ServiceTask();
        copyNode.setId("copy-1");
        copyNode.setName("抄送财务");
        DelegateExecution execution = mock(DelegateExecution.class);
        when(execution.getCurrentFlowElement()).thenReturn(copyNode);
        when(execution.getProcessInstanceId()).thenReturn("process-instance-1");
        // mock 方法（抄送人）
        Set<Long> userIds = Sets.newLinkedHashSet(1L, 2L);
        when(taskCandidateInvoker.calculateUsersByTask(execution)).thenReturn(userIds);

        // 调用
        copyTaskDelegate.execute(execution);
        // 断言：按当前抄送节点的编号和名字抄送，不关联任务
        verify(processInstanceCopyService).createProcessInstanceCopy(userIds, null,
                "process-instance-1", "copy-1", "抄送财务", null);
    }

    @Test
    public void testExecute_noUsers() {
        // mock 方法（没有抄送人）
        DelegateExecution execution = mock(DelegateExecution.class);
        when(taskCandidateInvoker.calculateUsersByTask(execution)).thenReturn(Collections.emptySet());

        // 调用
        copyTaskDelegate.execute(execution);
        // 断言：不抄送
        verifyNoInteractions(processInstanceCopyService);
    }

}
