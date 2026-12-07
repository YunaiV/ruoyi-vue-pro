package cn.iocoder.yudao.module.bpm.framework.flowable.core.listener;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceQueryService;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceUpdateService;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEntityEvent;
import org.flowable.engine.delegate.event.FlowableCancelledEvent;
import org.flowable.engine.runtime.ProcessInstance;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link BpmProcessInstanceEventListener} 的单元测试类
 *
 * @author 芋道源码
 */
public class BpmProcessInstanceEventListenerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private BpmProcessInstanceEventListener processInstanceEventListener;

    @Mock
    private BpmProcessInstanceQueryService processInstanceQueryService;
    @Mock
    private BpmProcessInstanceUpdateService processInstanceUpdateService;

    @Test
    public void testProcessCreated() {
        // 准备参数
        ProcessInstance processInstance = mock(ProcessInstance.class);
        FlowableEngineEntityEvent event = mock(FlowableEngineEntityEvent.class);
        when(event.getEntity()).thenReturn(processInstance);

        // 调用
        processInstanceEventListener.processCreated(event);
        // 断言
        verify(processInstanceUpdateService).processProcessInstanceCreated(processInstance);
    }

    @Test
    public void testProcessCompleted_tenant() {
        // 准备参数：流程实例属于租户 2
        ProcessInstance processInstance = mock(ProcessInstance.class);
        when(processInstance.getTenantId()).thenReturn("2");
        FlowableEngineEntityEvent event = mock(FlowableEngineEntityEvent.class);
        when(event.getEntity()).thenReturn(processInstance);
        // mock 方法：记录回调执行时的租户
        AtomicReference<Long> tenantIdInCallback = new AtomicReference<>();
        doAnswer(invocation -> {
            tenantIdInCallback.set(TenantContextHolder.getTenantId());
            return null;
        }).when(processInstanceUpdateService).processProcessInstanceCompleted(processInstance);

        // 调用
        processInstanceEventListener.processCompleted(event);
        // 断言：回调在流程实例所属的租户下执行，执行后恢复
        assertEquals(2L, tenantIdInCallback.get());
        assertNull(TenantContextHolder.getTenantId());
    }

    @Test
    public void testProcessCancelled() {
        // 准备参数
        FlowableCancelledEvent event = mock(FlowableCancelledEvent.class);
        when(event.getProcessInstanceId()).thenReturn("process-instance-1");
        // mock 方法：流程实例还存在
        ProcessInstance processInstance = mock(ProcessInstance.class);
        when(processInstanceQueryService.getProcessInstance("process-instance-1")).thenReturn(processInstance);

        // 调用
        processInstanceEventListener.processCancelled(event);
        // 断言：按流程结束处理
        verify(processInstanceUpdateService).processProcessInstanceCompleted(processInstance);
    }

    @Test
    public void testProcessCancelled_processInstanceNotExists() {
        // 准备参数
        FlowableCancelledEvent event = mock(FlowableCancelledEvent.class);
        when(event.getProcessInstanceId()).thenReturn("process-instance-1");

        // 调用
        processInstanceEventListener.processCancelled(event);
        // 断言：流程实例已不存在时不处理
        verifyNoInteractions(processInstanceUpdateService);
    }

}
