package cn.iocoder.yudao.framework.common.util.collection;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link CollectionUtils} 的单元测试
 */
public class CollectionUtilsTest {

    @Test
    public void testAddIfNotBlank() {
        // 准备参数
        List<String> values = new ArrayList<>();

        // 调用
        CollectionUtils.addIfNotBlank(values, "a", null, "", " ", "b");
        // 断言
        assertEquals(Arrays.asList("a", "b"), values);
    }

    @Test
    public void testConvertMultiMapWithLinkedHashMap() {
        // 准备参数
        List<String> values = Arrays.asList("b1", "a1", "b2");

        // 调用
        Map<String, List<String>> result = CollectionUtils.convertMultiMap(
                values, value -> value.substring(0, 1),
                value -> value, LinkedHashMap::new);
        // 断言
        assertEquals(Arrays.asList("b", "a"), new ArrayList<>(result.keySet()));
        assertEquals(Arrays.asList("b1", "b2"), result.get("b"));
    }

    @Data
    @AllArgsConstructor
    private static class Dog {

        private Integer id;
        private String name;
        private String code;

    }

    @Test
    public void testSum() {
        assertEquals(6L, CollectionUtils.sum(Arrays.asList(1L, 2L, 3L), Long::longValue));
        assertEquals(0L, CollectionUtils.sum(Collections.<Long>emptyList(), Long::longValue));
    }

    @Test
    public void testCount() {
        assertEquals(2L, CollectionUtils.count(Arrays.asList(1, 2, 3, 4), value -> value % 2 == 0));
        assertEquals(0L, CollectionUtils.count(Collections.emptyList(), value -> true));
    }

    @Test
    public void testDistinctCount() {
        assertEquals(3L, CollectionUtils.distinctCount(Arrays.asList("a", "b", "a", "c"), value -> value));
        assertEquals(0L, CollectionUtils.distinctCount(Collections.emptyList(), value -> value));
    }

    @Test
    public void testConvertSet_withSupplier() {
        // 调用，并断言：按指定 Set 类型完成转换、去重和排序
        TreeSet<Integer> result = CollectionUtils.convertSetBySupplier(
                Arrays.asList("3", "1", null, "3", "2"),
                value -> value == null ? null : Integer.valueOf(value), TreeSet::new);
        assertEquals(Arrays.asList(1, 2, 3), Arrays.asList(result.toArray(new Integer[0])));

        // 调用，并断言：空集合仍返回指定 Set 类型
        result = CollectionUtils.convertSetBySupplier(Collections.<String>emptyList(),
                Integer::valueOf, TreeSet::new);
        assertEquals(TreeSet.class, result.getClass());
    }

    @Test
    public void testConvertCountMap() {
        // 调用：包含为 null 的元素
        Map<String, Integer> result = CollectionUtils.convertCountMap(Arrays.asList("a", "b", null, "a"));
        // 断言：按元素计数，忽略 null
        assertEquals(2, result.size());
        assertEquals(2, result.get("a"));
        assertEquals(1, result.get("b"));
    }

    @Test
    public void testConvertCountMap_withKeyFunc() {
        // 准备参数
        List<Dog> dogs = Arrays.asList(
                new Dog(1, "花花", "hh"),
                new Dog(2, "花花 2", "hh"),
                new Dog(3, "旺财", "wc"),
                new Dog(4, "无编码", null)
        );

        // 调用
        Map<String, Integer> result = CollectionUtils.convertCountMap(dogs, Dog::getCode);
        // 断言：按 key 计数，忽略 key 为 null 的元素
        assertEquals(2, result.size());
        assertEquals(2, result.get("hh"));
        assertEquals(1, result.get("wc"));
    }

    @Test
    public void testConvertCountMap_nullOrEmpty() {
        // 调用，并断言：null 返回空 HashMap
        assertEquals(new HashMap<>(), CollectionUtils.convertCountMap(null));
        assertEquals(new HashMap<>(), CollectionUtils.convertCountMap(null, Dog::getCode));

        // 调用，并断言：空集合返回可变的空 HashMap
        Map<String, Integer> result = CollectionUtils.convertCountMap(Collections.<String>emptyList());
        assertEquals(HashMap.class, result.getClass());
        result.put("a", 1);
        assertEquals(1, result.size());
    }

    @Test
    public void testDiffList() {
        // 准备参数
        Collection<Dog> oldList = Arrays.asList(
                new Dog(1, "花花", "hh"),
                new Dog(2, "旺财", "wc")
        );
        Collection<Dog> newList = Arrays.asList(
                new Dog(null, "花花2", "hh"),
                new Dog(null, "小白", "xb")
        );
        BiFunction<Dog, Dog, Boolean> sameFunc = (oldObj, newObj) -> {
            boolean same = oldObj.getCode().equals(newObj.getCode());
            // 如果相等的情况下，需要设置下 id，后续好更新
            if (same) {
                newObj.setId(oldObj.getId());
            }
            return same;
        };

        // 调用
        List<List<Dog>> result = CollectionUtils.diffList(oldList, newList, sameFunc);
        // 断言
        assertEquals(3, result.size());
        // 断言 create
        assertEquals(1, result.get(0).size());
        assertEquals(new Dog(null, "小白", "xb"), result.get(0).get(0));
        // 断言 update
        assertEquals(1, result.get(1).size());
        assertEquals(new Dog(1, "花花2", "hh"), result.get(1).get(0));
        // 断言 delete
        assertEquals(1, result.get(2).size());
        assertEquals(new Dog(2, "旺财", "wc"), result.get(2).get(0));
    }

    @Test
    public void testConvertPage_nullOrEmpty() {
        // 调用，并断言：null 返回 null
        assertNull(CollectionUtils.convertPage(null, Dog::getName));

        // 调用，并断言：列表为空时保留 total
        PageResult<String> result = CollectionUtils.convertPage(
                new PageResult<>(Collections.<Dog>emptyList(), 10L), Dog::getName);
        assertEquals(10L, result.getTotal());
        assertEquals(Collections.emptyList(), result.getList());
    }

}
