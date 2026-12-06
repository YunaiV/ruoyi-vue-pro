package cn.iocoder.yudao.module.crm.framework.excel.core;

import cn.iocoder.yudao.framework.ip.core.Area;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AreaExcelColumnSelectFunction} 的单元测试类
 *
 * @author 芋道源码
 */
public class AreaExcelColumnSelectFunctionTest {

    private final AreaExcelColumnSelectFunction function = new AreaExcelColumnSelectFunction();

    @Test
    public void testGetName() {
        // 调用，并断言：函数名带 Crm，避免和别的模块重名
        assertEquals(AreaExcelColumnSelectFunction.NAME, function.getName());
    }

    @Test
    public void testGetOptions() {
        // 准备参数：取中国下的第一个省份
        Area province = AreaUtils.getArea(Area.ID_CHINA).getChildren().get(0);

        // 调用
        List<String> options = function.getOptions();
        // 断言：下拉数据是中国下各级地区的路径
        assertFalse(options.isEmpty());
        assertTrue(options.stream().anyMatch(option -> option.contains(province.getName())));
    }

}
