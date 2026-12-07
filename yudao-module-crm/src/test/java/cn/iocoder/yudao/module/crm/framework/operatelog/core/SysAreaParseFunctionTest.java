package cn.iocoder.yudao.module.crm.framework.operatelog.core;

import cn.iocoder.yudao.framework.ip.core.Area;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link SysAreaParseFunction} 的单元测试类
 *
 * @author 芋道源码
 */
public class SysAreaParseFunctionTest {

    private final SysAreaParseFunction function = new SysAreaParseFunction();

    @Test
    public void testApply() {
        // 准备参数：取中国下的第一个省份
        Area province = AreaUtils.getArea(Area.ID_CHINA).getChildren().get(0);

        // 调用
        String result = function.apply(String.valueOf(province.getId()));
        // 断言：地区编号解析成地区名称
        assertTrue(result.contains(province.getName()));
    }

    @Test
    public void testApply_empty() {
        // 调用，并断言
        assertEquals("", function.apply(null));
        assertEquals("", function.apply(""));
    }

}
