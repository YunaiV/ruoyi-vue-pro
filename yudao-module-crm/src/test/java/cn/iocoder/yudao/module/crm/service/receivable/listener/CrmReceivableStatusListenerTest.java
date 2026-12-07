package cn.iocoder.yudao.module.crm.service.receivable.listener;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.module.crm.service.receivable.CrmReceivableService;
import cn.iocoder.yudao.module.crm.service.receivable.CrmReceivableServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * {@link CrmReceivableStatusListener} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmReceivableStatusListenerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmReceivableStatusListener listener;

    @Mock
    private CrmReceivableService receivableService;

    @Test
    public void testOnApplicationEvent_receivableProcess() {
        // 准备参数：回款审批流程的结果事件
        BpmProcessInstanceStatusEvent event = new BpmProcessInstanceStatusEvent(this)
                .setProcessDefinitionKey(CrmReceivableServiceImpl.BPM_PROCESS_DEFINITION_KEY)
                .setStatus(BpmProcessInstanceStatusEnum.REJECT.getStatus()).setBusinessKey("10");

        // 调用
        listener.onApplicationEvent(event);
        // 断言：业务编号转成回款编号，更新回款的审批状态
        verify(receivableService).updateReceivableAuditStatus(10L, BpmProcessInstanceStatusEnum.REJECT.getStatus());
    }

    @Test
    public void testOnApplicationEvent_otherProcess() {
        // 准备参数：其它流程的结果事件
        BpmProcessInstanceStatusEvent event = new BpmProcessInstanceStatusEvent(this)
                .setProcessDefinitionKey("crm-contract-audit")
                .setStatus(BpmProcessInstanceStatusEnum.REJECT.getStatus()).setBusinessKey("10");

        // 调用
        listener.onApplicationEvent(event);
        // 断言：不处理
        verifyNoInteractions(receivableService);
    }

}
