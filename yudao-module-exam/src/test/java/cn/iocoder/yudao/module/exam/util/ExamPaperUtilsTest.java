package cn.iocoder.yudao.module.exam.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ExamPaperUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamPaperUtilsTest {

    @Test
    public void testGetAvailableCounts_overlap() {
        // 准备参数：两条规则的题池重叠，单独比较时都足够，合计不足
        List<Set<Long>> pools = Arrays.asList(range(1, 10), range(1, 10));

        // 调用，并断言
        assertEquals(Arrays.asList(10, 4), ExamPaperUtils.getAvailableCounts(pools, Arrays.asList(6, 6)));
        assertNull(ExamPaperUtils.draw(pools, Arrays.asList(6, 6), Collections.emptySet(), 1L));
    }

    @Test
    public void testGetAvailableCounts_smallPoolFirst() {
        // 准备参数：大题池在前，小题池是它的子集；必须先抽小题池
        List<Set<Long>> pools = Arrays.asList(range(1, 10), range(1, 2));
        List<Integer> counts = Arrays.asList(8, 2);

        // 调用，并断言：可用余量按抽题顺序计算
        assertEquals(Arrays.asList(8, 2), ExamPaperUtils.getAvailableCounts(pools, counts));
        for (long seed = 0; seed < 100; seed++) {
            List<List<Long>> result = ExamPaperUtils.draw(pools, counts, Collections.emptySet(), seed);
            assertNotNull(result);
            assertEquals(range(1, 2), new HashSet<>(result.get(1)));
        }
    }

    @Test
    public void testDraw_sameSeed() {
        // 准备参数：题池的顺序不同，内容相同
        List<Long> pool = new ArrayList<>(range(1, 50));
        List<Long> shuffledPool = new ArrayList<>(pool);
        Collections.shuffle(shuffledPool, new Random(3));
        List<Integer> counts = Collections.singletonList(10);

        // 调用
        List<List<Long>> result1 = ExamPaperUtils.draw(Collections.singletonList(pool), counts,
                Collections.emptySet(), 7L);
        List<List<Long>> result2 = ExamPaperUtils.draw(Collections.singletonList(shuffledPool), counts,
                Collections.emptySet(), 7L);
        // 断言：相同种子的结果相同，不同种子的结果不同
        assertEquals(result1, result2);
        assertFalse(result1.equals(ExamPaperUtils.draw(Collections.singletonList(pool), counts,
                Collections.emptySet(), 8L)));
    }

    @Test
    public void testDraw_excludeIds() {
        // 调用：排除固定题
        List<List<Long>> result = ExamPaperUtils.draw(Collections.singletonList(range(1, 5)),
                Collections.singletonList(2), range(1, 3), 1L);
        // 断言
        assertEquals(range(4, 5), new HashSet<>(result.get(0)));
        assertNull(ExamPaperUtils.draw(Collections.singletonList(range(1, 5)),
                Collections.singletonList(3), range(1, 3), 1L));
    }

    @Test
    public void testDraw_successWhenAvailableEnough() {
        // 准备参数：随机生成重叠的题池，验证“可用余量足够时，抽题必定成功、且不重复”
        Random random = new Random(1);
        int checkedCount = 0;
        for (int i = 0; i < 2000; i++) {
            List<Set<Long>> pools = new ArrayList<>();
            List<Integer> counts = new ArrayList<>();
            for (int j = 0; j < 4; j++) {
                long begin = random.nextInt(15) + 1;
                pools.add(range(begin, begin + random.nextInt(12)));
                counts.add(random.nextInt(5) + 1);
            }
            List<Integer> availableCounts = ExamPaperUtils.getAvailableCounts(pools, counts);
            boolean enough = true;
            for (int j = 0; j < counts.size(); j++) {
                enough = enough && availableCounts.get(j) >= counts.get(j);
            }
            if (!enough) {
                continue;
            }
            checkedCount++;

            // 调用
            List<List<Long>> result = ExamPaperUtils.draw(pools, counts, Collections.emptySet(), i);
            // 断言
            assertNotNull(result);
            Set<Long> ids = new HashSet<>();
            for (int j = 0; j < counts.size(); j++) {
                assertEquals(counts.get(j), result.get(j).size());
                assertTrue(pools.get(j).containsAll(result.get(j)));
                result.get(j).forEach(id -> assertTrue(ids.add(id)));
            }
        }
        assertTrue(checkedCount > 100, "有效样本数：" + checkedCount);
    }

    /**
     * 构建连续的试题编号集合
     *
     * @param begin 起始编号，包含
     * @param end 结束编号，包含
     * @return 试题编号集合
     */
    private static Set<Long> range(long begin, long end) {
        Set<Long> ids = new HashSet<>();
        for (long id = begin; id <= end; id++) {
            ids.add(id);
        }
        return ids;
    }

}
