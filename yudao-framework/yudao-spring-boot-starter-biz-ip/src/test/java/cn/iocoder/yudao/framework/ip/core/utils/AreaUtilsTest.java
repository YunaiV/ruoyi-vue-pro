package cn.iocoder.yudao.framework.ip.core.utils;


import cn.iocoder.yudao.framework.ip.core.Area;
import cn.iocoder.yudao.framework.ip.core.enums.AreaTypeEnum;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AreaUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class AreaUtilsTest {

    @Test
    public void testGetArea() {
        // 调用：北京
        Area area = AreaUtils.getArea(110100);
        // 断言
        assertEquals(110100, area.getId());
        assertEquals("北京市", area.getName());
        assertEquals(AreaTypeEnum.CITY.getType(), area.getType());
        assertEquals(110000, area.getParent().getId());
        assertEquals(16, area.getChildren().size());
    }

    @Test
    public void testFormat() {
        assertEquals("北京市 北京市 朝阳区", AreaUtils.format(110105));
        assertEquals("中国", AreaUtils.format(1));
        assertEquals("蒙古", AreaUtils.format(2));
        // 中国台湾省：省/市/区三级
        assertEquals("台湾省 台北市 中正区", AreaUtils.format(710101));
        // 自定义分隔符
        assertEquals("北京市/北京市/朝阳区", AreaUtils.format(110105, "/"));
        // 不存在的编号
        assertNull(AreaUtils.format(-1));
    }

    @Test
    public void testParseArea() {
        // 调用：通过路径解析得到地区
        Area area = AreaUtils.parseArea("北京市/北京市/朝阳区");
        // 断言
        assertNotNull(area);
        assertEquals(110105, area.getId());
        // 路径不存在时返回 null
        assertNull(AreaUtils.parseArea("不存在/路径"));
    }

    @Test
    public void testGetParentIdByType() {
        // 调用：朝阳区向上找省
        Integer provinceId = AreaUtils.getParentIdByType(110105, AreaTypeEnum.PROVINCE);
        // 断言
        assertEquals(110000, provinceId);
        // 自身就是目标类型
        assertEquals(110000, AreaUtils.getParentIdByType(110000, AreaTypeEnum.PROVINCE));
        // 不存在的编号返回 null
        assertNull(AreaUtils.getParentIdByType(-1, AreaTypeEnum.PROVINCE));
    }

    @Test
    public void testGetByType() {
        // 调用：获取所有省份
        List<Area> provinces = AreaUtils.getByType(AreaTypeEnum.PROVINCE, area -> area);
        // 断言：包含北京、台湾、香港、澳门
        assertTrue(provinces.stream().anyMatch(area -> "北京市".equals(area.getName())));
        assertTrue(provinces.stream().anyMatch(area -> "台湾省".equals(area.getName())));
        assertTrue(provinces.stream().anyMatch(area -> "香港特别行政区".equals(area.getName())));
        assertTrue(provinces.stream().anyMatch(area -> "澳门特别行政区".equals(area.getName())));
    }

}
