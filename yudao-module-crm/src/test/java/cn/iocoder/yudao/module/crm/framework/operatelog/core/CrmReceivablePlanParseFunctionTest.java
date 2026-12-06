package cn.iocoder.yudao.module.crm.framework.operatelog.core;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.dal.dataobject.receivable.CrmReceivablePlanDO;
import cn.iocoder.yudao.module.crm.service.receivable.CrmReceivablePlanService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmReceivablePlanParseFunction} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmReceivablePlanParseFunctionTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmReceivablePlanParseFunction function;

    @Mock
    private CrmReceivablePlanService receivablePlanService;

    @Test
    public void testApply() {
        // mock 方法（回款计划记录）
        when(receivablePlanService.getReceivablePlan(1L)).thenReturn(new CrmReceivablePlanDO().setId(1L).setPeriod(3));

        // 调用，并断言：编号解析成回款计划的期数；查不到时为空串
        assertEquals("3", function.apply(1L));
        assertEquals("", function.apply("2"));
    }

    @Test
    public void testApply_empty() {
        // 调用，并断言：空值不查询
        assertEquals("", function.apply(null));
        assertEquals("", function.apply(""));
        verifyNoInteractions(receivablePlanService);
    }

}
