package cn.iocoder.yudao.module.exam.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 试卷随机抽题工具类：预览、打印、开考共用，相同种子的结果相同
 *
 * 不同抽题规则的题池可能重叠，逐条比较“题池数量 >= 抽题数”不能保证抽题成功。因此：
 * 1. 按题池从小到大的顺序抽题
 * 2. 规则的可用余量 = 题池数量 - 前面与它有重叠的规则的抽题数之和
 * 3. 全部规则的可用余量都不小于抽题数时，按相同顺序不放回抽题，必定成功
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ExamPaperUtils {

    /**
     * 计算每条规则的可用余量
     *
     * @param pools 每条规则的题池，已去掉固定题
     * @param counts 每条规则的抽题数
     * @return 每条规则的可用余量，顺序与入参一致；不小于 0
     */
    public static List<Integer> getAvailableCounts(List<Set<Long>> pools, List<Integer> counts) {
        List<Integer> result = new ArrayList<>(Collections.nCopies(pools.size(), 0));
        List<Integer> orders = getDrawOrders(pools);
        for (int i = 0; i < orders.size(); i++) {
            int index = orders.get(i);
            int available = pools.get(index).size();
            for (int j = 0; j < i; j++) {
                int previous = orders.get(j);
                int overlap = countOverlap(pools.get(index), pools.get(previous));
                if (overlap > 0) {
                    available -= Math.min(counts.get(previous), overlap);
                }
            }
            result.set(index, Math.max(available, 0));
        }
        return result;
    }

    /**
     * 计算两个题池重叠的试题数量
     *
     * @param left 题池一
     * @param right 题池二
     * @return 两个题池共同包含的试题数量
     */
    private static int countOverlap(Set<Long> left, Set<Long> right) {
        // 遍历较小的题池，到较大的题池里查找，减少遍历次数
        // TODO @AI：“遍历较小的题池，到较大的题池里查找，减少遍历次数”是不是不用写噢？这个注释？
        Set<Long> small = left.size() <= right.size() ? left : right;
        Set<Long> large = left.size() <= right.size() ? right : left;
        int overlap = 0;
        for (Long id : small) {
            if (large.contains(id)) {
                overlap++;
            }
        }
        return overlap;
    }

    /**
     * 随机抽题，不同规则之间不重复
     *
     * @param pools 每条规则的题池
     * @param counts 每条规则的抽题数
     * @param excludeIds 需要排除的试题编号，即固定题
     * @param seed 随机种子
     * @return 每条规则抽中的试题编号，顺序与入参一致；题池不足时返回 null
     */
    public static List<List<Long>> draw(List<? extends Collection<Long>> pools, List<Integer> counts,
                                        Collection<Long> excludeIds, long seed) {
        Random random = new Random(seed);
        Set<Long> usedIds = new HashSet<>(excludeIds);
        List<List<Long>> result = new ArrayList<>(Collections.nCopies(pools.size(), null));
        for (Integer index : getDrawOrders(pools)) {
            // 先排序再打乱，避免题池的遍历顺序影响结果
            List<Long> pool = new ArrayList<>(pools.get(index));
            pool.removeIf(usedIds::contains);
            Collections.sort(pool);
            if (pool.size() < counts.get(index)) {
                return null;
            }
            Collections.shuffle(pool, random);
            List<Long> ids = new ArrayList<>(pool.subList(0, counts.get(index)));
            usedIds.addAll(ids);
            result.set(index, ids);
        }
        return result;
    }

    /**
     * 抽题顺序：题池小的规则先抽，相同时按规则顺序
     */
    private static List<Integer> getDrawOrders(List<? extends Collection<Long>> pools) {
        List<Integer> orders = new ArrayList<>();
        for (int i = 0; i < pools.size(); i++) {
            orders.add(i);
        }
        orders.sort(Comparator.comparingInt((Integer index) -> pools.get(index).size())
                .thenComparingInt(index -> index));
        return orders;
    }

}
