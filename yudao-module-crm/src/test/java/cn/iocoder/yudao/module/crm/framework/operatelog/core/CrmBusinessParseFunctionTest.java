package cn.iocoder.yudao.module.crm.framework.operatelog.core;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.dal.dataobject.business.CrmBusinessDO;
import cn.iocoder.yudao.module.crm.service.business.CrmBusinessService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmBusinessParseFunction} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmBusinessParseFunctionTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmBusinessParseFunction function;

    @Mock
    private CrmBusinessService businessService;

    @Test
    public void testApply() {
        // mock 方法（商机记录）
        when(businessService.getBusiness(1L)).thenReturn(new CrmBusinessDO().setId(1L).setName("芋道"));

        // 调用，并断言：编号解析成商机名称；查不到时为空串
        assertEquals("芋道", function.apply(1L));
        assertEquals("", function.apply("2"));
    }

    @Test
    public void testApply_empty() {
        // 调用，并断言：空值不查询
        assertEquals("", function.apply(null));
        assertEquals("", function.apply(""));
        verifyNoInteractions(businessService);
    }

}
