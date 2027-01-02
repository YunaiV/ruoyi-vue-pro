package cn.iocoder.yudao.module.survey.framework.engine.core.statistics;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.enums.statistics.SurveyStatCardEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import cn.iocoder.yudao.module.survey.service.statistics.bo.SurveyStatCountRespBO;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerUtils;
import cn.iocoder.yudao.module.survey.util.SurveyStatUtils;

import java.math.BigDecimal;
import java.util.*;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum.*;

/**
 * 分题统计的指标计算
 *
 * 各占比的分母是本题（矩阵为本行）的作答人数
 *
 * @author 芋道源码
 */
public class SurveyQuestionStatBuilder {

    /**
     * 跨版本合并后的题目
     */
    private final List<SurveyMergedQuestionRespBO> questions;
    /**
     * 任一版本为多选的题目 Key
     */
    private final Set<String> multiChoiceKeys;

    /**
     * 各题目的计数器
     */
    private final SurveyStatCounter counter;

    /**
     * @param questions 题目列表
     * @param multiChoiceKeys 任一版本为多选的题目 Key
     */
    public SurveyQuestionStatBuilder(List<SurveyMergedQuestionRespBO> questions, Set<String> multiChoiceKeys) {
        this.questions = questions;
        this.multiChoiceKeys = multiChoiceKeys;
        this.counter = new SurveyStatCounter(convertList(questions, merged -> merged.getQuestion().getKey()),
                convertSet(questions, merged -> merged.getQuestion().getKey(), SurveyQuestionStatBuilder::isCountByValue));
    }

    /**
     * 是否需要按值聚合；数字、公式、矩阵数值与文本的取值可能和答卷一样多，按值聚合没有意义
     */
    private static boolean isCountByValue(SurveyMergedQuestionRespBO merged) {
        SurveyStatCardEnum card = getCard(merged);
        return card != SurveyStatCardEnum.LIST && card != SurveyStatCardEnum.NUMBER
                && getType(merged.getQuestion()) != MATRIX_NUMBER;
    }

    /**
     * 累加一份答卷
     *
     * @param items 该答卷的全部统计明细
     */
    public void add(List<SurveyItem> items) {
        counter.add(items);
    }

    /**
     * 获得题型；合并后的题目均为已知题型
     */
    private static SurveyQuestionTypeEnum getType(SurveyQuestion question) {
        return SurveyQuestionTypeEnum.of(question.getType());
    }

    /**
     * 获得题目对应的统计卡片
     */
    private static SurveyStatCardEnum getCard(SurveyMergedQuestionRespBO merged) {
        return SurveyStatCardEnum.of(merged.getQuestion().getType());
    }

    /**
     * 计算各题的统计，顺序同入参；列表卡的作答内容由调用方补充
     */
    public List<SurveyQuestionStatRespVO> build() {
        return convertList(questions, this::buildQuestion);
    }

    /**
     * 构建一道题的统计结果
     */
    private SurveyQuestionStatRespVO buildQuestion(SurveyMergedQuestionRespBO merged) {
        SurveyQuestion question = merged.getQuestion();
        SurveyStatCardEnum card = getCard(merged);
        SurveyQuestionStatRespVO stat = new SurveyQuestionStatRespVO().setQuestionKey(question.getKey())
                .setTitle(SurveyAnswerUtils.toSingleLineText(question.getTitle())).setType(question.getType())
                .setCard(card.name()).setRemoved(merged.getRemoved())
                .setStatEnabled(SurveyValueUtils.isStatEnabled(question))
                .setAnswerCount(counter.getAnswerCount(question.getKey()))
                .setMultiple(multiChoiceKeys.contains(question.getKey())
                        || getType(question) == MATRIX_CHECKBOX);
        switch (card) {
            case CHOICE:
                if (getType(question) == CASCADER) {
                    stat.setLevels(buildLevels(merged, stat.getAnswerCount()));
                } else if (getType(question).isOrganizationSelect()) {
                    stat.setOptions(buildOrganizationOptions(question.getKey(), stat.getAnswerCount()));
                } else {
                    stat.setOptions(buildChoiceOptions(merged, stat.getAnswerCount()));
                }
                break;
            case MATRIX:
                stat.setMatrix(new SurveyQuestionStatRespVO.Matrix().setRows(buildMatrixRows(merged)));
                break;
            case SCORE:
                stat.setScore(buildScore(question));
                break;
            case NUMBER:
                stat.setNumber(buildNumber(question));
                break;
            case SORT:
                stat.setSorts(getType(question) == SORT ? buildSort(merged, stat.getAnswerCount())
                        : buildProportion(merged, stat.getAnswerCount()));
                break;
            default:
                break;
        }
        return stat;
    }

    // ==================== 选择 ====================

    /**
     * 构建选择题的分布；动态选项被删除后没有定义，但已有答卷选择，以答卷中的文案快照展示并排在最后，没有快照时展示 Key
     */
    private List<SurveyQuestionStatRespVO.Option> buildChoiceOptions(SurveyMergedQuestionRespBO merged, long total) {
        SurveyQuestion question = merged.getQuestion();
        Map<String, Long> counts = getValueCountMap(question.getKey(), "", "");
        List<SurveyQuestionStatRespVO.Option> options = buildOptions(SurveyAnswerUtils.getOptions(question),
                merged.getRemovedOptionKeys(), counts, total);
        if (Boolean.TRUE.equals(merged.getDynamicOption())) {
            appendUndefinedOptions(question.getKey(), options, counts, total);
        }
        return options;
    }

    /**
     * 追加没有定义但已被答卷选择的选项，文案取答卷中的快照
     */
    private void appendUndefinedOptions(String questionKey, List<SurveyQuestionStatRespVO.Option> options,
                                        Map<String, Long> counts, long total) {
        Map<String, Long> undefinedCounts = new TreeMap<>(counts);
        undefinedCounts.keySet().removeAll(convertSet(options, SurveyQuestionStatRespVO.Option::getKey));
        if (undefinedCounts.isEmpty()) {
            return;
        }
        Map<String, String> labels = convertMap(counter.getValueCountList(questionKey),
                SurveyStatCountRespBO::getValue, count -> StrUtil.blankToDefault(count.getLabel(), count.getValue()));
        undefinedCounts.forEach((key, count) -> options.add(new SurveyQuestionStatRespVO.Option().setKey(key)
                .setLabel(labels.get(key)).setCount(count).setRate(SurveyStatUtils.rate(count, total)).setRemoved(true)));
    }

    /**
     * 按选项定义的顺序组装分布
     */
    private static List<SurveyQuestionStatRespVO.Option> buildOptions(List<SurveyOption> options, Set<String> removedKeys,
                                                                      Map<String, Long> counts, long total) {
        return convertList(options, option -> {
            long count = counts.getOrDefault(option.getKey(), 0L);
            return new SurveyQuestionStatRespVO.Option().setKey(option.getKey())
                    .setLabel(SurveyAnswerUtils.toSingleLineText(option.getLabel()))
                    .setCount(count).setRate(SurveyStatUtils.rate(count, total))
                    .setRemoved(removedKeys.contains(option.getKey()) || Boolean.TRUE.equals(option.getRemoved()));
        });
    }

    /**
     * 成员、部门：题目没有选项，按编号聚合实际被选中的对象，名称取答卷快照；按人数倒序
     */
    private List<SurveyQuestionStatRespVO.Option> buildOrganizationOptions(String questionKey, long total) {
        List<SurveyQuestionStatRespVO.Option> options = convertList(counter.getValueCountList(questionKey),
                count -> new SurveyQuestionStatRespVO.Option().setKey(count.getValue())
                        .setLabel(StrUtil.blankToDefault(count.getLabel(), count.getValue()))
                        .setCount(count.getAnswerCount()).setRate(SurveyStatUtils.rate(count.getAnswerCount(), total))
                        .setRemoved(false));
        options.sort(Comparator.comparing(SurveyQuestionStatRespVO.Option::getCount).reversed()
                .thenComparing(SurveyQuestionStatRespVO.Option::getKey));
        return options;
    }

    /**
     * 级联：逐层统计，第 n 层投影在 L{n} 列；动态选项追加已不存在、但有答卷选择的选项
     */
    private List<List<SurveyQuestionStatRespVO.Option>> buildLevels(SurveyMergedQuestionRespBO merged, long total) {
        String questionKey = merged.getQuestion().getKey();
        boolean dynamicOption = Boolean.TRUE.equals(merged.getDynamicOption());
        List<List<SurveyQuestionStatRespVO.Option>> levels = new ArrayList<>();
        List<SurveyOption> current = CollUtil.emptyIfNull(merged.getQuestion().getOptions());
        Map<String, Long> counts = getValueCountMap(questionKey, "", "L1");
        while (CollUtil.isNotEmpty(current) || (dynamicOption && !counts.isEmpty())) {
            List<SurveyQuestionStatRespVO.Option> options = buildOptions(current, merged.getRemovedOptionKeys(), counts, total);
            if (dynamicOption) {
                appendUndefinedOptions(questionKey, options, counts, total);
            }
            levels.add(options);
            List<SurveyOption> children = new ArrayList<>();
            current.forEach(option -> children.addAll(CollUtil.emptyIfNull(option.getChildren())));
            current = children;
            counts = getValueCountMap(questionKey, "", "L" + (levels.size() + 1));
        }
        return levels;
    }

    // ==================== 矩阵 ====================

    /**
     * 构建矩阵题各行的统计结果
     */
    private List<SurveyQuestionStatRespVO.MatrixRow> buildMatrixRows(SurveyMergedQuestionRespBO merged) {
        SurveyQuestion question = merged.getQuestion();
        switch (getType(question)) {
            case MATRIX_RADIO:
            case MATRIX_CHECKBOX:
                List<SurveyOption> cols = SurveyAnswerUtils.getColAsOptions(question);
                return convertList(question.getRows(), row -> buildMatrixRow(merged, row, null)
                        .setCells(buildOptions(cols, merged.getRemovedColumnKeys(),
                                getValueCountMap(question.getKey(), row.getKey(), ""),
                                counter.getRowAnswerCount(question.getKey(), row.getKey()))));
            case MATRIX_SELECT:
            case MATRIX_NUMBER:
                return buildExpandedMatrixRows(merged);
            default:
                return buildScoreMatrixRows(merged);
        }
    }

    /**
     * 分值类矩阵：列是分值，全部行共用同一组列
     */
    private List<SurveyQuestionStatRespVO.MatrixRow> buildScoreMatrixRows(SurveyMergedQuestionRespBO merged) {
        SurveyQuestion question = merged.getQuestion();
        Set<BigDecimal> values = getDefinedScores(question);
        counter.getValueCountList(question.getKey()).forEach(count -> addNumber(values, count.getValue()));
        List<SurveyOption> cols = convertList(values, value -> {
            String text = SurveyValueUtils.toText(value);
            return new SurveyOption().setKey(text).setLabel(text);
        });
        return convertList(question.getRows(), row -> {
            SurveyStatCountRespBO cell = counter.getCellCount(question.getKey(), row.getKey(), "");
            return buildMatrixRow(merged, row, null)
                    .setAvg(SurveyStatUtils.divide(cell.getSumValue(), cell.getNumCount(), 2))
                    .setCells(buildOptions(cols, Collections.emptySet(),
                            getValueCountMap(question.getKey(), row.getKey(), ""),
                            counter.getRowAnswerCount(question.getKey(), row.getKey())));
        });
    }

    /**
     * 矩阵下拉、矩阵数值：每个「行 × 列」是独立的一问，展开为一行，分母是该格的作答人数
     */
    private List<SurveyQuestionStatRespVO.MatrixRow> buildExpandedMatrixRows(SurveyMergedQuestionRespBO merged) {
        SurveyQuestion question = merged.getQuestion();
        boolean number = getType(question) == MATRIX_NUMBER; // 下拉没有均分，选项 Key 即使是数字也不计算
        List<SurveyQuestionStatRespVO.MatrixRow> rows = new ArrayList<>();
        for (SurveyAxis row : CollUtil.emptyIfNull(question.getRows())) {
            for (SurveyAxis col : CollUtil.emptyIfNull(question.getCols())) {
                SurveyStatCountRespBO cell = counter.getCellCount(question.getKey(), row.getKey(), col.getKey());
                long total = cell.getAnswerCount();
                List<SurveyOption> options = SurveyValueUtils.getCellOptions(question, col);
                rows.add(buildMatrixRow(merged, row, col).setAnswerCount(total)
                        .setAvg(number ? SurveyStatUtils.divide(cell.getSumValue(), cell.getNumCount(), 2) : null)
                        .setCells(buildOptions(options, merged.getRemovedOptionKeys(),
                                getValueCountMap(question.getKey(), row.getKey(), col.getKey()), total)));
            }
        }
        return rows;
    }

    /**
     * 构建矩阵题一行的统计结果；col 不为空时，统计该行指定的列
     */
    private SurveyQuestionStatRespVO.MatrixRow buildMatrixRow(SurveyMergedQuestionRespBO merged, SurveyAxis row,
                                                              SurveyAxis col) {
        String rowLabel = SurveyAnswerUtils.toSingleLineText(row.getLabel());
        boolean removed = merged.getRemovedRowKeys().contains(row.getKey());
        if (col == null) {
            return new SurveyQuestionStatRespVO.MatrixRow().setKey(row.getKey()).setLabel(rowLabel).setRemoved(removed)
                    .setAnswerCount(counter.getRowAnswerCount(merged.getQuestion().getKey(), row.getKey()));
        }
        return new SurveyQuestionStatRespVO.MatrixRow().setKey(row.getKey() + "." + col.getKey())
                .setLabel(rowLabel + " - " + SurveyAnswerUtils.toSingleLineText(col.getLabel()))
                .setRemoved(removed || merged.getRemovedColumnKeys().contains(col.getKey()));
    }

    // ==================== 评分、数字 ====================

    /**
     * 构建评分类题目的均分与分布
     */
    private SurveyQuestionStatRespVO.Score buildScore(SurveyQuestion question) {
        // 1. 频次表：均分等指标只用有人选的分值
        SortedMap<BigDecimal, Long> frequencies = getFrequencies(question.getKey(), "");
        long total = SurveyStatUtils.count(frequencies);

        // 2. 分布：没人选的定义分值补 0
        Set<BigDecimal> values = getDefinedScores(question);
        values.addAll(frequencies.keySet());
        List<SurveyQuestionStatRespVO.ScoreItem> distributions = convertList(values, value -> {
            long count = frequencies.getOrDefault(value, 0L);
            return new SurveyQuestionStatRespVO.ScoreItem().setValue(value).setCount(count)
                    .setRate(SurveyStatUtils.rate(count, total));
        });
        SurveyQuestionStatRespVO.Score score = new SurveyQuestionStatRespVO.Score()
                .setAvg(SurveyStatUtils.divide(SurveyStatUtils.sum(frequencies), total, 2))
                .setMedian(SurveyStatUtils.median(frequencies))
                .setStdDev(SurveyStatUtils.stdDev(frequencies)).setDistributions(distributions);
        if (getType(question) != NPS) {
            return score;
        }

        // 3. NPS：推荐者占比 - 贬损者占比，人群边界随分值范围变化
        int min = SurveyValueUtils.getIntProp(question, "min", 0);
        int max = SurveyValueUtils.getIntProp(question, "max", 10);
        int promoterMin = SurveyStatUtils.getPromoterMin(min, max);
        int detractorMax = SurveyStatUtils.getDetractorMax(min, max);
        long promoters = 0;
        long detractors = 0;
        for (Map.Entry<BigDecimal, Long> entry : frequencies.entrySet()) {
            if (entry.getKey().compareTo(BigDecimal.valueOf(promoterMin)) >= 0) {
                promoters += entry.getValue();
            } else if (entry.getKey().compareTo(BigDecimal.valueOf(detractorMax)) <= 0) {
                detractors += entry.getValue();
            }
        }
        return score.setPromoters(promoters).setDetractors(detractors).setPassives(total - promoters - detractors)
                .setPromoterMin(promoterMin).setDetractorMax(detractorMax)
                .setNps(SurveyStatUtils.nps(promoters, detractors, total));
    }

    /**
     * 获得题目定义的全部分值；滑块刻度过多，只展示实际出现的分值
     */
    private static Set<BigDecimal> getDefinedScores(SurveyQuestion question) {
        Set<BigDecimal> values = new TreeSet<>();
        int min;
        int max;
        switch (getType(question)) {
            case NPS:
                min = SurveyValueUtils.getIntProp(question, "min", 0);
                max = SurveyValueUtils.getIntProp(question, "max", 10);
                break;
            case RATE:
            case MATRIX_RATE:
                min = 1;
                max = SurveyValueUtils.getIntProp(question, "max", 5);
                break;
            case SCALE:
            case MATRIX_SCALE:
                min = SurveyValueUtils.getIntProp(question, "min", 1);
                max = SurveyValueUtils.getIntProp(question, "max", 5);
                break;
            default:
                return values;
        }
        for (int i = min; i <= max; i++) {
            values.add(BigDecimal.valueOf(i));
        }
        return values;
    }

    /**
     * 构建数字题的最值、合计与平均值
     */
    private SurveyQuestionStatRespVO.NumberStat buildNumber(SurveyQuestion question) {
        SurveyStatCountRespBO cell = counter.getCellCount(question.getKey(), "", "");
        return new SurveyQuestionStatRespVO.NumberStat().setMin(cell.getMinValue()).setMax(cell.getMaxValue())
                .setSum(cell.getSumValue())
                .setAvg(SurveyStatUtils.divide(cell.getSumValue(), cell.getNumCount(), 4));
    }

    // ==================== 排序 ====================

    /**
     * 排序题：第 1 名计选项总数分，逐名减 1，再除以作答人数
     */
    private List<SurveyQuestionStatRespVO.Sort> buildSort(SurveyMergedQuestionRespBO merged, long total) {
        SurveyQuestion question = merged.getQuestion();
        // 各版本的选项数可能不同，取当前选项数与实际最大名次中较大的，避免出现负分
        int size = CollUtil.count(CollUtil.emptyIfNull(question.getOptions()),
                option -> !merged.getRemovedOptionKeys().contains(option.getKey()));
        for (SurveyStatCountRespBO count : counter.getValueCountList(question.getKey())) {
            size = Math.max(size, NumberUtil.isNumber(count.getValue()) ? new BigDecimal(count.getValue()).intValue() : 0);
        }
        int maxRank = size;
        return convertList(question.getOptions(), option -> {
            SortedMap<BigDecimal, Long> frequencies = getFrequencies(question.getKey(), option.getKey());
            List<Long> ranks = new ArrayList<>();
            long points = 0;
            for (int rank = 1; rank <= maxRank; rank++) {
                long count = frequencies.getOrDefault(BigDecimal.valueOf(rank), 0L);
                ranks.add(count);
                points += count * (maxRank - rank + 1);
            }
            return buildSortItem(merged, option, SurveyStatUtils.divide(BigDecimal.valueOf(points), total, 2), ranks)
                    .setAvgRank(SurveyStatUtils.divide(SurveyStatUtils.sum(frequencies),
                            SurveyStatUtils.count(frequencies), 2));
        });
    }

    /**
     * 比重题：得分是平均比重，没有名次
     */
    private List<SurveyQuestionStatRespVO.Sort> buildProportion(SurveyMergedQuestionRespBO merged, long total) {
        String questionKey = merged.getQuestion().getKey();
        return convertList(merged.getQuestion().getOptions(), option -> buildSortItem(merged, option,
                SurveyStatUtils.divide(counter.getCellCount(questionKey, "", option.getKey()).getSumValue(), total, 2),
                Collections.emptyList()));
    }

    /**
     * 构建排序题一个选项的统计结果
     */
    private static SurveyQuestionStatRespVO.Sort buildSortItem(SurveyMergedQuestionRespBO merged, SurveyOption option,
                                                               BigDecimal score, List<Long> ranks) {
        return new SurveyQuestionStatRespVO.Sort().setKey(option.getKey())
                .setLabel(SurveyAnswerUtils.toSingleLineText(option.getLabel()))
                .setScore(score != null ? score : BigDecimal.ZERO).setRanks(ranks)
                .setRemoved(merged.getRemovedOptionKeys().contains(option.getKey()));
    }

    // ==================== 取数 ====================

    /**
     * 获得某一格的「值 → 人数」
     */
    private Map<String, Long> getValueCountMap(String questionKey, String rowKey, String columnKey) {
        return convertMap(filterList(counter.getValueCountList(questionKey),
                        count -> count.getRowKey().equals(rowKey) && count.getColumnKey().equals(columnKey)),
                SurveyStatCountRespBO::getValue, SurveyStatCountRespBO::getAnswerCount);
    }

    /**
     * 获得某一列的「数值 → 人数」，按数值升序
     */
    private SortedMap<BigDecimal, Long> getFrequencies(String questionKey, String columnKey) {
        SortedMap<BigDecimal, Long> frequencies = new TreeMap<>();
        getValueCountMap(questionKey, "", columnKey).forEach((value, count) -> {
            if (NumberUtil.isNumber(value)) {
                frequencies.merge(new BigDecimal(value), count, Long::sum);
            }
        });
        return frequencies;
    }

    /**
     * 添加数字，忽略不是数字的值
     */
    private static void addNumber(Set<BigDecimal> values, String value) {
        if (NumberUtil.isNumber(value)) {
            values.add(new BigDecimal(value));
        }
    }

}
