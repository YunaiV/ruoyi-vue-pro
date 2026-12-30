package cn.iocoder.yudao.module.crm.util;

import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.module.crm.enums.common.CrmAuditStatusEnum;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link CrmAuditStatusUtils} 的单元测试类
 *
 * 入参是流程实例事件里的状态，所以用 {@link BpmProcessInstanceStatusEnum} 造数
 *
 * @author 芋道源码
 */
public class CrmAuditStatusUtilsTest {

    @Test
    public void testConvertBpmResultToAuditStatus() {
        // 审批通过
        assertEquals(CrmAuditStatusEnum.APPROVE.getStatus(),
                CrmAuditStatusUtils.convertBpmResultToAuditStatus(BpmProcessInstanceStatusEnum.APPROVE.getStatus()));
        // 审批不通过
        assertEquals(CrmAuditStatusEnum.REJECT.getStatus(),
                CrmAuditStatusUtils.convertBpmResultToAuditStatus(BpmProcessInstanceStatusEnum.REJECT.getStatus()));
        // 已取消：返回 CRM 的 40，而不是 BPM 的 4
        assertEquals(CrmAuditStatusEnum.CANCEL.getStatus(),
                CrmAuditStatusUtils.convertBpmResultToAuditStatus(BpmProcessInstanceStatusEnum.CANCEL.getStatus()));
    }

    @Test
    public void testConvertBpmResultToAuditStatus_unknown() {
        // 审批中、空值：不是审批结果，转换失败
        assertThrows(IllegalArgumentException.class,
                () -> CrmAuditStatusUtils.convertBpmResultToAuditStatus(BpmProcessInstanceStatusEnum.RUNNING.getStatus()));
        assertThrows(IllegalArgumentException.class,
                () -> CrmAuditStatusUtils.convertBpmResultToAuditStatus(null));
    }

}
