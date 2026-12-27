package cn.iocoder.yudao.framework.mybatis.core.query;

import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import lombok.Data;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

/**
 * {@link LambdaQueryWrapperX} 的单元测试
 *
 * @author 芋道源码
 */
public class LambdaQueryWrapperXTest {

    @BeforeAll
    public static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), TestDO.class);
    }

    @Test
    public void testBetweenIfPresent_overlap() {
        // 调用，并断言：空范围不追加条件
        assertEquals("", new LambdaQueryWrapperX<TestDO>()
                .betweenIfPresent(TestDO::getStartTime, TestDO::getEndTime, null)
                .getSqlSegment());

        // 调用，并断言：双边范围使用闭区间重叠条件
        LocalDateTime beginTime = LocalDateTime.of(2026, 8, 1, 0, 0);
        LocalDateTime endTime = LocalDateTime.of(2026, 8, 31, 23, 59);
        String sqlSegment = new LambdaQueryWrapperX<TestDO>()
                .betweenIfPresent(TestDO::getStartTime, TestDO::getEndTime,
                        new LocalDateTime[]{beginTime, endTime})
                .getSqlSegment();
        assertTrue(sqlSegment.contains("start_time <="));
        assertTrue(sqlSegment.contains("end_time >="));

        // 调用，并断言：单边范围只追加对应的重叠边界
        sqlSegment = new LambdaQueryWrapperX<TestDO>()
                .betweenIfPresent(TestDO::getStartTime, TestDO::getEndTime,
                        new LocalDateTime[]{beginTime})
                .getSqlSegment();
        assertTrue(sqlSegment.contains("end_time >="));
        sqlSegment = new LambdaQueryWrapperX<TestDO>()
                .betweenIfPresent(TestDO::getStartTime, TestDO::getEndTime,
                        new LocalDateTime[]{null, endTime})
                .getSqlSegment();
        assertTrue(sqlSegment.contains("start_time <="));
    }

    @Test
    public void testFindInSet_value() {
        try (MockedStatic<JdbcUtils> jdbcUtils = mockStatic(JdbcUtils.class)) {
            // mock 方法
            jdbcUtils.when(JdbcUtils::getDbType).thenReturn(DbType.MYSQL);

            // 调用，并断言：整段条件带括号，匹配值使用参数绑定
            LambdaQueryWrapperX<TestDO> query = new LambdaQueryWrapperX<TestDO>()
                    .findInSet(TestDO::getTagIds, 1L);
            assertEquals("((FIND_IN_SET(#{ew.paramNameValuePairs.MPGENVAL1}, tag_ids) <> 0))",
                    query.getSqlSegment());
            assertEquals(1L, query.getParamNameValuePairs().get("MPGENVAL1"));

            // 调用，并断言：有值时 findInSetIfPresent 追加相同的条件
            query = new LambdaQueryWrapperX<TestDO>().findInSetIfPresent(TestDO::getTagIds, 1L);
            assertEquals("((FIND_IN_SET(#{ew.paramNameValuePairs.MPGENVAL1}, tag_ids) <> 0))",
                    query.getSqlSegment());
            assertEquals(1L, query.getParamNameValuePairs().get("MPGENVAL1"));

            // 调用，并断言：列名声明的反引号被去除
            query = new LambdaQueryWrapperX<TestDO>().findInSet(TestDO::getUserIds, 1L);
            assertEquals("((FIND_IN_SET(#{ew.paramNameValuePairs.MPGENVAL1}, user_ids) <> 0))",
                    query.getSqlSegment());
        }
    }

    @Test
    public void testFindInSetIfPresent_emptyValue() {
        // 准备参数
        Object nullValue = null;
        Object emptyValue = "";

        // 调用，并断言：空值不追加条件
        assertEquals("", new LambdaQueryWrapperX<TestDO>()
                .findInSetIfPresent(TestDO::getTagIds, nullValue).getSqlSegment());
        assertEquals("", new LambdaQueryWrapperX<TestDO>()
                .findInSetIfPresent(TestDO::getTagIds, emptyValue).getSqlSegment());
    }

    @Test
    public void testFindInSet_collection() {
        try (MockedStatic<JdbcUtils> jdbcUtils = mockStatic(JdbcUtils.class)) {
            // mock 方法
            jdbcUtils.when(JdbcUtils::getDbType).thenReturn(DbType.MYSQL);
            // 准备参数
            List<Long> values = Arrays.asList(1L, 2L);

            // 调用，并断言：多个值使用独立参数，OR 条件整体带括号
            LambdaQueryWrapperX<TestDO> query = new LambdaQueryWrapperX<TestDO>()
                    .findInSet(TestDO::getTagIds, values);
            assertEquals("((FIND_IN_SET(#{ew.paramNameValuePairs.MPGENVAL1}, tag_ids) <> 0"
                            + " OR FIND_IN_SET(#{ew.paramNameValuePairs.MPGENVAL2}, tag_ids) <> 0))",
                    query.getSqlSegment());
            assertEquals(1L, query.getParamNameValuePairs().get("MPGENVAL1"));
            assertEquals(2L, query.getParamNameValuePairs().get("MPGENVAL2"));

            // 调用，并断言：与其它条件组合时，OR 不影响前面的条件
            query = new LambdaQueryWrapperX<TestDO>()
                    .eq(TestDO::getName, "test")
                    .findInSetIfPresent(TestDO::getTagIds, values);
            assertEquals("(name = #{ew.paramNameValuePairs.MPGENVAL1}"
                            + " AND (FIND_IN_SET(#{ew.paramNameValuePairs.MPGENVAL2}, tag_ids) <> 0"
                            + " OR FIND_IN_SET(#{ew.paramNameValuePairs.MPGENVAL3}, tag_ids) <> 0))",
                    query.getSqlSegment());
        }
    }

    @Test
    public void testFindInSet_emptyCollection() {
        try (MockedStatic<JdbcUtils> jdbcUtils = mockStatic(JdbcUtils.class)) {
            // mock 方法
            jdbcUtils.when(JdbcUtils::getDbType).thenReturn(DbType.MYSQL);
            // 准备参数
            List<Long> nullValues = null;
            List<Long> emptyValues = Collections.emptyList();

            // 调用，并断言：空集合不追加条件
            assertEquals("", new LambdaQueryWrapperX<TestDO>()
                    .findInSetIfPresent(TestDO::getTagIds, nullValues).getSqlSegment());
            assertEquals("", new LambdaQueryWrapperX<TestDO>()
                    .findInSetIfPresent(TestDO::getTagIds, emptyValues).getSqlSegment());
            // 调用，并断言异常：findInSet 拒绝空集合，避免遗漏条件
            assertThrows(IllegalArgumentException.class, () -> new LambdaQueryWrapperX<TestDO>()
                    .findInSet(TestDO::getTagIds, emptyValues));
        }
    }

    @Data
    @TableName("test_data")
    private static class TestDO {

        private String name;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private String tagIds;
        @TableField("`user_ids`")
        private String userIds;

    }

}
