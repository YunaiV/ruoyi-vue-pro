package cn.iocoder.yudao.module.survey.framework.engine.core.statistics;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.NumberUtil;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyEvaluationStatRespVO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveySystemKeyEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationDimension;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationLevel;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import cn.iocoder.yudao.module.survey.service.statistics.bo.SurveyStatCountRespBO;
import cn.iocoder.yudao.module.survey.util.SurveyStatUtils;
import lombok.RequiredArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector.COLUMN_LEVEL;
import static cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector.COLUMN_RATE;
import static cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector.COLUMN_SCORE;

/**
 * 测评汇总计算
 *
 * @author 芋道源码
 */
@RequiredArgsConstructor
public class SurveyEvaluationStatBuilder {

    /**
     * 直方图分段数
     */
    private static final int HISTOGRAM_SIZE = 10;

    /**
     * 测评总分的系统键
     */
    private static final String TOTAL_KEY = SurveySystemKeyEnum.TOTAL.getKey();
    /**
     * 测评维度的系统键
     */
    private static final String DIM_KEY = SurveySystemKeyEnum.DIM.getKey();

    /**
     * 开启了测评的各版本内容，按版本号倒序；等级、维度的名称以最新的为准
     */
    private final List<SurveySchema> schemas;

    /**
     * 测评总分与维度的计数器，只有总分按值聚合
     */
    private final SurveyStatCounter counter = new SurveyStatCounter(Arrays.asList(TOTAL_KEY, DIM_KEY),
            Collections.singleton(TOTAL_KEY));

    /**
     * 累加一份答卷
     *
     * @param items 该答卷的全部统计明细
     */
    public void add(List<SurveyItem> items) {
        counter.add(items);
    }

    /**
     * 计算测评汇总
     */
    public SurveyEvaluationStatRespVO build() {
        SurveyEvaluationStatRespVO respVO = new SurveyEvaluationStatRespVO().setCount(0L)
                .setHistograms(Collections.emptyList()).setLevels(Collections.emptyList())
                .setDimensions(Collections.emptyList());
        if (CollUtil.isEmpty(schemas)) {
            return respVO;
        }
        fillTotal(respVO);
        return respVO.setLevels(buildLevels(respVO.getCount())).setDimensions(buildDimensions());
    }

    /**
     * 总分的均值、极值、中位数与直方图
     */
    private void fillTotal(SurveyEvaluationStatRespVO respVO) {
        SurveyScoreResult range = SurveyScoreEngine.range(schemas.get(0));
        respVO.setTheoryMin(range.getMin()).setTheoryMax(range.getMax());
        SortedMap<BigDecimal, Long> frequencies = new TreeMap<>();
        for (SurveyStatCountRespBO count : counter.getValueCountList(TOTAL_KEY)) {
            if (COLUMN_SCORE.equals(count.getColumnKey()) && NumberUtil.isNumber(count.getValue())) {
                frequencies.merge(new BigDecimal(count.getValue()), count.getAnswerCount(), Long::sum);
            }
        }
        long total = SurveyStatUtils.count(frequencies);
        respVO.setCount(total);
        // 历史版本的得分可能超出最新版本的理论区间，区间取两者的并集
        BigDecimal lower = range.getMin();
        BigDecimal upper = range.getMax();
        if (total > 0) {
            respVO.setAvg(SurveyStatUtils.divide(SurveyStatUtils.sum(frequencies), total, 2))
                    .setMedian(SurveyStatUtils.median(frequencies))
                    .setMin(frequencies.firstKey()).setMax(frequencies.lastKey());
            lower = lower.min(frequencies.firstKey());
            upper = upper.max(frequencies.lastKey());
        }
        respVO.setHistograms(buildHistogram(frequencies, lower, upper));
    }

    /**
     * 直方图：等分 10 段，左闭右开，最后一段含上界
     */
    private static List<SurveyEvaluationStatRespVO.Bucket> buildHistogram(SortedMap<BigDecimal, Long> frequencies,
                                                                          BigDecimal lower, BigDecimal upper) {
        if (lower.compareTo(upper) == 0) {
            return Collections.singletonList(new SurveyEvaluationStatRespVO.Bucket(lower, upper,
                    SurveyStatUtils.count(frequencies)));
        }
        List<SurveyEvaluationStatRespVO.Bucket> buckets = new ArrayList<>(HISTOGRAM_SIZE);
        BigDecimal from = lower;
        for (int i = 1; i <= HISTOGRAM_SIZE; i++) {
            boolean last = i == HISTOGRAM_SIZE;
            BigDecimal to = last ? upper : lower.add(upper.subtract(lower).multiply(BigDecimal.valueOf(i))
                    .divide(BigDecimal.valueOf(HISTOGRAM_SIZE), 2, RoundingMode.HALF_UP));
            SortedMap<BigDecimal, Long> range = last ? frequencies.tailMap(from) : frequencies.subMap(from, to);
            buckets.add(new SurveyEvaluationStatRespVO.Bucket(from, to, SurveyStatUtils.count(range)));
            from = to;
        }
        return buckets;
    }

    /**
     * 等级分布：最新版本的等级全部列出，历史版本独有的等级有人时才补在后面
     */
    private List<SurveyEvaluationStatRespVO.Level> buildLevels(long total) {
        Map<String, Long> countMap = new HashMap<>();
        for (SurveyStatCountRespBO count : counter.getValueCountList(TOTAL_KEY)) {
            if (COLUMN_LEVEL.equals(count.getColumnKey())) {
                countMap.merge(count.getValue(), count.getAnswerCount(), Long::sum);
            }
        }
        Set<String> latestKeys = convertSet(schemas.get(0).getEvaluation().getLevels(), SurveyEvaluationLevel::getKey);
        List<SurveyEvaluationStatRespVO.Level> levels = new ArrayList<>();
        getLevelNameMap(schemas).forEach((key, name) -> {
            long count = countMap.getOrDefault(key, 0L);
            if (count > 0 || latestKeys.contains(key)) {
                levels.add(new SurveyEvaluationStatRespVO.Level(key, name, count,
                        SurveyStatUtils.rate(count, total)));
            }
        });
        return levels;
    }

    /**
     * 维度均值：最新版本的维度全部列出，历史版本独有的维度有样本时才补在后面
     */
    private List<SurveyEvaluationStatRespVO.Dimension> buildDimensions() {
        Set<String> latestKeys = convertSet(schemas.get(0).getEvaluation().getDimensions(),
                SurveyEvaluationDimension::getKey);
        Map<String, BigDecimal> maxScoreMap = getDimensionMaxScoreMap();
        List<SurveyEvaluationStatRespVO.Dimension> dimensions = new ArrayList<>();
        getDimensionNameMap().forEach((key, name) -> {
            BigDecimal avgScore = getDimensionAvg(key, COLUMN_SCORE);
            if (latestKeys.contains(key) || avgScore != null) {
                dimensions.add(new SurveyEvaluationStatRespVO.Dimension(key, name, avgScore, maxScoreMap.get(key),
                        getDimensionAvg(key, COLUMN_RATE)));
            }
        });
        return dimensions;
    }

    /**
     * 获得各版本的测评维度满分，同一维度取首个版本的满分
     */
    private Map<String, BigDecimal> getDimensionMaxScoreMap() {
        Map<String, BigDecimal> maxScores = new HashMap<>();
        for (SurveySchema schema : schemas) {
            for (SurveyScoreResult.Dimension dimension : CollUtil.emptyIfNull(SurveyScoreEngine.range(schema).getDimensions())) {
                maxScores.putIfAbsent(dimension.getKey(), dimension.getMax());
            }
        }
        return maxScores;
    }

    /**
     * 获得维度某一列的平均值，没有样本时返回 null
     */
    private BigDecimal getDimensionAvg(String dimensionKey, String columnKey) {
        SurveyStatCountRespBO count = counter.getCellCount(DIM_KEY, dimensionKey, columnKey);
        return SurveyStatUtils.divide(count.getSumValue(), count.getNumCount(), 2);
    }

    /**
     * 获得各版本的测评维度名称，同一维度取首个版本的名称
     */
    private Map<String, String> getDimensionNameMap() {
        Map<String, String> names = new LinkedHashMap<>();
        for (SurveySchema schema : schemas) {
            for (SurveyEvaluationDimension dimension : CollUtil.emptyIfNull(schema.getEvaluation().getDimensions())) {
                names.putIfAbsent(dimension.getKey(), dimension.getName());
            }
        }
        return names;
    }

    /**
     * 合并各版本的总分等级名，Key 为等级 Key，同名 Key 以靠前的版本为准
     *
     * @param schemas 开启了测评的各版本内容，按版本号倒序
     * @return 等级名 Map
     */
    public static Map<String, String> getLevelNameMap(List<SurveySchema> schemas) {
        Map<String, String> names = new LinkedHashMap<>();
        for (SurveySchema schema : schemas) {
            for (SurveyEvaluationLevel level : CollUtil.emptyIfNull(schema.getEvaluation().getLevels())) {
                names.putIfAbsent(level.getKey(), level.getName());
            }
        }
        return names;
    }

}
