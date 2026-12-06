package cn.iocoder.yudao.module.crm.framework.operatelog.core;

import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.module.crm.enums.DictTypeConstants;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mockStatic;

/**
 * {@link CrmReceivableReturnTypeParseFunction} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmReceivableReturnTypeParseFunctionTest {

    private final CrmReceivableReturnTypeParseFunction function = new CrmReceivableReturnTypeParseFunction();

    @Test
    public void testApply() {
        // 静态 Mock 只在 try 块内生效，不改 DictFrameworkUtils 的全局字典 API 和缓存
        try (MockedStatic<DictFrameworkUtils> dictFrameworkUtilsMock = mockStatic(DictFrameworkUtils.class)) {
            // mock 方法（回款方式字典：只有值 2）
            dictFrameworkUtilsMock.when(() -> DictFrameworkUtils.parseDictDataLabel(DictTypeConstants.CRM_RECEIVABLE_RETURN_TYPE, "2"))
                    .thenReturn("现金");

            // 调用，并断言：按回款方式字典把值解析成标签；字典里没有的值为空
            assertEquals("现金", function.apply(2));
            assertNull(function.apply("999"));
        }
    }

    @Test
    public void testApply_empty() {
        try (MockedStatic<DictFrameworkUtils> dictFrameworkUtilsMock = mockStatic(DictFrameworkUtils.class)) {
            // 调用，并断言：空值不查询字典
            assertEquals("", function.apply(null));
            assertEquals("", function.apply(""));
            dictFrameworkUtilsMock.verifyNoInteractions();
        }
    }

}
