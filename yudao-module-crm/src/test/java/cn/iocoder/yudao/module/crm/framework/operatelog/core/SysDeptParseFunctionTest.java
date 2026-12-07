package cn.iocoder.yudao.module.crm.framework.operatelog.core;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link SysDeptParseFunction} 的单元测试类
 *
 * @author 芋道源码
 */
public class SysDeptParseFunctionTest extends BaseMockitoUnitTest {

    @InjectMocks
    private SysDeptParseFunction function;

    @Mock
    private DeptApi deptApi;

    @Test
    public void testApply() {
        // mock 方法（部门记录）
        when(deptApi.getDept(1L)).thenReturn(new DeptRespDTO().setId(1L).setName("销售部"));

        // 调用，并断言：编号解析成部门名称；查不到时为空串
        assertEquals("销售部", function.apply(1L));
        assertEquals("", function.apply("2"));
    }

    @Test
    public void testApply_empty() {
        // 调用，并断言：空值不查询
        assertEquals("", function.apply(null));
        assertEquals("", function.apply(""));
        verifyNoInteractions(deptApi);
    }

}
