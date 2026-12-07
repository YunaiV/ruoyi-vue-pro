package cn.iocoder.yudao.module.crm.service.contract.listener;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.module.crm.service.contract.CrmContractService;
import cn.iocoder.yudao.module.crm.service.contract.CrmContractServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * {@link CrmContractStatusListener} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmContractStatusListenerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmContractStatusListener listener;

    @Mock
    private CrmContractService contractService;

    @Test
    public void testOnApplicationEvent_contractProcess() {
        // 准备参数：合同审批流程的结果事件
        BpmProcessInstanceStatusEvent event = new BpmProcessInstanceStatusEvent(this)
                .setProcessDefinitionKey(CrmContractServiceImpl.BPM_PROCESS_DEFINITION_KEY)
                .setStatus(BpmProcessInstanceStatusEnum.APPROVE.getStatus()).setBusinessKey("10");

        // 调用
        listener.onApplicationEvent(event);
        // 断言：业务编号转成合同编号，更新合同的审批状态
        verify(contractService).updateContractAuditStatus(10L, BpmProcessInstanceStatusEnum.APPROVE.getStatus());
    }

    @Test
    public void testOnApplicationEvent_otherProcess() {
        // 准备参数：其它流程的结果事件
        BpmProcessInstanceStatusEvent event = new BpmProcessInstanceStatusEvent(this)
                .setProcessDefinitionKey("crm-receivable-audit")
                .setStatus(BpmProcessInstanceStatusEnum.APPROVE.getStatus()).setBusinessKey("10");

        // 调用
        listener.onApplicationEvent(event);
        // 断言：不处理
        verifyNoInteractions(contractService);
    }

}
