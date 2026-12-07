package cn.iocoder.yudao.module.crm.framework.operatelog.core;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.dal.dataobject.contract.CrmContractDO;
import cn.iocoder.yudao.module.crm.service.contract.CrmContractService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmContractParseFunction} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmContractParseFunctionTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmContractParseFunction function;

    @Mock
    private CrmContractService contractService;

    @Test
    public void testApply() {
        // mock 方法（合同记录）
        when(contractService.getContract(1L)).thenReturn(new CrmContractDO().setId(1L).setName("芋道"));

        // 调用，并断言：编号解析成合同名称；查不到时为空串
        assertEquals("芋道", function.apply(1L));
        assertEquals("", function.apply("2"));
    }

    @Test
    public void testApply_empty() {
        // 调用，并断言：空值不查询
        assertEquals("", function.apply(null));
        assertEquals("", function.apply(""));
        verifyNoInteractions(contractService);
    }

}
