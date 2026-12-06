package cn.iocoder.yudao.module.crm.job.customer;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.service.customer.CrmCustomerService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

/**
 * {@link CrmCustomerAutoPutPoolJob} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmCustomerAutoPutPoolJobTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmCustomerAutoPutPoolJob job;

    @Mock
    private CrmCustomerService customerService;

    @Test
    public void testExecute() {
        // mock 方法（掉入公海 3 个客户）
        when(customerService.autoPutCustomerPool()).thenReturn(3);

        // 调用
        String result = job.execute(null);
        // 断言：返回执行结果，记录到任务日志
        assertEquals("掉入公海客户 3 个", result);
    }

}
