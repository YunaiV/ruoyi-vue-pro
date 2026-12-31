package cn.iocoder.yudao.module.survey.framework.engine.core.statistics;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItem;
import cn.iocoder.yudao.module.survey.service.statistics.bo.SurveyStatCountRespBO;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 统计计数器：逐份累加答卷的统计明细，按题目、行、列、值四级聚合
 *
 * 只保留聚合结果，占用的内存取决于取值的种类，不随答卷数增长
 *
 * @author 芋道源码
 */
public class SurveyStatCounter {

    /**
     * 聚合结果，外层 Key 为题目 Key；内层 Key 依次为行、列、值，空列表表示整题
     */
    private final Map<String, Map<List<String>, SurveyStatCountRespBO>> countMap = new HashMap<>();
    /**
     * 需要按值聚合的题目 Key；数字、文本的取值可能和答卷一样多，不应按值聚合
     */
    private final Set<String> valueQuestionKeys;

    /**
     * @param questionKeys 需要统计的题目 Key，也可以是系统键
     * @param valueQuestionKeys 其中需要按值聚合的题目 Key
     */
    public SurveyStatCounter(Collection<String> questionKeys, Set<String> valueQuestionKeys) {
        questionKeys.forEach(questionKey -> countMap.put(questionKey, new LinkedHashMap<>()));
        this.valueQuestionKeys = valueQuestionKeys;
    }

    /**
     * 累加一份答卷
     *
     * @param items 该答卷的全部统计明细
     */
    public void add(List<SurveyItem> items) {
        Set<SurveyStatCountRespBO> answeredCounts = Collections.newSetFromMap(new IdentityHashMap<>());
        for (SurveyItem item : items) {
            Map<List<String>, SurveyStatCountRespBO> counts = countMap.get(item.getQuestionKey());
            if (counts == null) {
                continue;
            }
            String rowKey = item.getRowKey();
            String columnKey = item.getColumnKey();
            addItem(counts, answeredCounts, item, Collections.emptyList());
            addItem(counts, answeredCounts, item, Collections.singletonList(rowKey));
            addItem(counts, answeredCounts, item, Arrays.asList(rowKey, columnKey));
            if (valueQuestionKeys.contains(item.getQuestionKey())) {
                addItem(counts, answeredCounts, item, Arrays.asList(rowKey, columnKey, item.getValue()));
            }
        }
    }

    /**
     * 将一条明细累加到指定分组；同一份答卷在同一分组有多条明细时，只计 1 份答卷
     */
    private static void addItem(Map<List<String>, SurveyStatCountRespBO> counts, Set<SurveyStatCountRespBO> answeredCounts,
                                SurveyItem item, List<String> groupKey) {
        SurveyStatCountRespBO count = counts.computeIfAbsent(groupKey, key -> new SurveyStatCountRespBO()
                .setRowKey(CollUtil.get(key, 0)).setColumnKey(CollUtil.get(key, 1)).setValue(CollUtil.get(key, 2)));
        if (answeredCounts.add(count)) {
            count.setAnswerCount(count.getAnswerCount() + 1);
        }
        if (groupKey.size() == 3 && StrUtil.isEmpty(count.getLabel())) {
            count.setLabel(item.getLabel());
        }
        BigDecimal number = item.getNumberValue();
        if (number != null) {
            count.setNumCount(count.getNumCount() + 1).setSumValue(NumberUtil.add(count.getSumValue(), number))
                    .setMinValue(count.getMinValue() == null ? number : count.getMinValue().min(number))
                    .setMaxValue(count.getMaxValue() == null ? number : count.getMaxValue().max(number));
        }
    }

    /**
     * 获得题目的作答人数
     */
    public long getAnswerCount(String questionKey) {
        return getCount(questionKey, Collections.emptyList()).getAnswerCount();
    }

    /**
     * 获得题目某一行的作答人数
     */
    public long getRowAnswerCount(String questionKey, String rowKey) {
        return getCount(questionKey, Collections.singletonList(rowKey)).getAnswerCount();
    }

    /**
     * 获得题目某一格的聚合结果；没有作答时，返回人数为 0 的空结果
     */
    public SurveyStatCountRespBO getCellCount(String questionKey, String rowKey, String columnKey) {
        return getCount(questionKey, Arrays.asList(rowKey, columnKey));
    }

    private SurveyStatCountRespBO getCount(String questionKey, List<String> groupKey) {
        SurveyStatCountRespBO count = countMap.get(questionKey).get(groupKey);
        return count != null ? count : new SurveyStatCountRespBO();
    }

    /**
     * 获得题目按行、列、值聚合的全部结果
     */
    public List<SurveyStatCountRespBO> getValueCountList(String questionKey) {
        return convertList(countMap.get(questionKey).entrySet(), Map.Entry::getValue,
                entry -> entry.getKey().size() == 3);
    }

}
