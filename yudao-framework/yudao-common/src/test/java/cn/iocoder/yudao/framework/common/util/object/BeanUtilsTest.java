package cn.iocoder.yudao.framework.common.util.object;

import lombok.Data;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link BeanUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class BeanUtilsTest {

    @Test
    public void testToBean_mapIgnoreCase() {
        // 调用，并断言：全大写、全小写、驼峰的 key 都能匹配
        assertStat(BeanUtils.toBean(buildRow("GROUPID", 1L, "FINISHTOTAL", 2), StatBO.class), 1L, 2L);
        assertStat(BeanUtils.toBean(buildRow("groupid", 3L, "finishtotal", 4), StatBO.class), 3L, 4L);
        assertStat(BeanUtils.toBean(buildRow("groupId", 5L, "finishTotal", 6), StatBO.class), 5L, 6L);
    }

    @Test
    public void testToBean_mapListIgnoreCase() {
        // 准备参数
        List<Map<String, Object>> rows = Arrays.asList(
                buildRow("GROUPID", 1L, "FINISHTOTAL", 2),
                buildRow("groupid", 3L, "finishtotal", 4));

        // 调用
        List<StatBO> stats = BeanUtils.toBean(rows, StatBO.class);
        // 断言
        assertEquals(2, stats.size());
        assertStat(stats.get(0), 1L, 2L);
        assertStat(stats.get(1), 3L, 4L);
    }

    @Test
    public void testToBean_mapListEmpty() {
        // 准备参数
        List<Map<String, Object>> rows = Collections.emptyList();

        // 调用，并断言
        assertTrue(BeanUtils.toBean(rows, StatBO.class).isEmpty());
    }

    @Test
    public void testToBean_beanCaseSensitive() {
        // 准备参数
        SourceBO source = new SourceBO();
        source.setGroupid(1L);
        source.setFinishTotal(2L);

        // 调用
        StatBO stat = BeanUtils.toBean(source, StatBO.class);
        // 断言：非 Map 仍区分大小写，groupid 不会拷贝到 groupId
        assertNull(stat.getGroupId());
        assertEquals(2L, stat.getFinishTotal());
    }

    private static Map<String, Object> buildRow(String groupIdKey, Object groupId,
                                                String finishTotalKey, Object finishTotal) {
        Map<String, Object> row = new HashMap<>();
        row.put(groupIdKey, groupId);
        row.put(finishTotalKey, finishTotal);
        return row;
    }

    private static void assertStat(StatBO stat, Long groupId, Long finishTotal) {
        assertEquals(groupId, stat.getGroupId());
        assertEquals(finishTotal, stat.getFinishTotal());
    }

    @Data
    public static class StatBO {

        private Long groupId;
        private Long finishTotal;

    }

    @Data
    public static class SourceBO {

        private Long groupid;
        private Long finishTotal;

    }

}
