package cn.iocoder.yudao.module.survey.framework.engine.core.statistics;

import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyCrossStatRespVO;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.STATISTICS_CROSS_INVALID;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.STATISTICS_CROSS_TOO_LARGE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link SurveyCrossStatBuilder} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyCrossStatBuilderTest {

    @Test
    public void testConstructor_sameQuestion() {
        // 调用，并断言异常：矩阵的两行、级联省略层级与指定层级都属于同一道题
        assertServiceException(() -> buildBuilder("q_1.r1", "q_1.r2"),
                STATISTICS_CROSS_INVALID, "行变量与列变量不能是同一道题");
        assertServiceException(() -> buildBuilder("q_1", "q_1.L1"),
                STATISTICS_CROSS_INVALID, "行变量与列变量不能是同一道题");
    }

    @Test
    public void testConstructor_invalid() {
        // 调用，并断言异常
        assertServiceException(() -> buildBuilder("q_1", "q_99"), STATISTICS_CROSS_INVALID, "题目不存在");
        assertServiceException(() -> new SurveyCrossStatBuilder(buildQuestionMap(), true, "$channel", "q_1"),
                STATISTICS_CROSS_INVALID, "匿名问卷不支持按渠道分析");
        assertServiceException(() -> new SurveyCrossStatBuilder(buildQuestionMap(), true, "q_1", "$dept"),
                STATISTICS_CROSS_INVALID, "匿名问卷不支持按部门分析");
    }

    @Test
    public void testBuild_empty() {
        // 准备参数
        SurveyCrossStatBuilder builder = buildBuilder("q_1", "q_2");
        builder.add(buildItems(Collections.singleton("1"), Collections.emptySet()));
        builder.add(buildItems(Collections.emptySet(), Collections.singleton("2")));

        // 调用
        SurveyCrossStatRespVO respVO = build(builder);
        // 断言：只答了行变量或列变量的不计入样本，也不产生空的行与列
        assertEquals(0L, respVO.getSampleCount());
        assertTrue(respVO.getRows().isEmpty());
        assertTrue(respVO.getCols().isEmpty());
    }

    @Test
    public void testBuild_maxCellCount() {
        // 准备参数：60 * 50 = 3000，正好等于上限
        SurveyCrossStatBuilder builder = buildBuilder("q_1", "q_2");
        builder.add(buildItems(buildValues(60), buildValues(50)));

        // 调用
        SurveyCrossStatRespVO respVO = build(builder);
        // 断言
        assertEquals(60, respVO.getRows().size());
        assertEquals(50, respVO.getCols().size());

        // 准备参数：61 * 50 = 3050
        builder.add(buildItems(buildValues(61), buildValues(50)));

        // 调用，并断言异常
        assertServiceException(() -> build(builder), STATISTICS_CROSS_TOO_LARGE);
    }

    @Test
    public void testBuild_multipleDistinct() {
        // 准备参数：第 1 份在行、列上都有 2 个取值；分值按大小而非字符串排序
        SurveyCrossStatBuilder builder = buildBuilder("q_1", "q_2");
        builder.add(buildItems(Arrays.asList("10", "2"), Arrays.asList("10", "9")));
        builder.add(buildItems(Collections.singleton("2"), Collections.singleton("9")));

        // 调用
        SurveyCrossStatRespVO respVO = build(builder);
        // 断言：样本数、行合计都是去重人数，不等于单元格之和
        assertEquals(2L, respVO.getSampleCount());
        assertEquals(Arrays.asList("9", "10"), convertList(respVO.getCols(), SurveyCrossStatRespVO.Col::getKey));
        assertEquals(Arrays.asList("2", "10"), convertList(respVO.getRows(), SurveyCrossStatRespVO.Row::getKey));
        SurveyCrossStatRespVO.Row row = respVO.getRows().get(0);
        assertEquals(2L, row.getTotal());
        assertEquals(Arrays.asList(2L, 1L), convertList(row.getCells(), SurveyCrossStatRespVO.Cell::getCount));
        assertEquals(0, new BigDecimal("0.5").compareTo(row.getCells().get(1).getRowRate()));
        // 断言：列占比的分母是该列的去重人数
        assertEquals(0, BigDecimal.ONE.compareTo(row.getCells().get(1).getColRate()));
        assertEquals(0, new BigDecimal("0.5").compareTo(respVO.getRows().get(1).getCells().get(0).getColRate()));
    }

    /**
     * 随机造多选数据，与「按组合收集答卷编号再去重」的朴素算法逐格比对
     */
    @Test
    public void testBuild_sameAsNaive() {
        // 准备参数：3000 份答卷，约 20% 未答
        Random random = new Random(1024);
        SurveyCrossStatBuilder builder = buildBuilder("q_1", "q_2");
        Map<String, Set<Integer>> rowIds = new HashMap<>();
        Map<String, Set<Integer>> cellIds = new HashMap<>();
        Set<Integer> sampleIds = new HashSet<>();
        for (int i = 0; i < 3000; i++) {
            int id = i;
            Set<String> rowValues = buildRandomValues(random, 4);
            Set<String> colValues = buildRandomValues(random, 5);
            builder.add(buildItems(rowValues, colValues));
            rowValues.forEach(rowValue -> colValues.forEach(colValue -> {
                sampleIds.add(id);
                rowIds.computeIfAbsent(rowValue, key -> new HashSet<>()).add(id);
                cellIds.computeIfAbsent(rowValue + ":" + colValue, key -> new HashSet<>()).add(id);
            }));
        }

        // 调用
        SurveyCrossStatRespVO respVO = build(builder);
        // 断言
        assertEquals(sampleIds.size(), respVO.getSampleCount());
        assertEquals(4, respVO.getRows().size());
        assertEquals(5, respVO.getCols().size());
        for (SurveyCrossStatRespVO.Row row : respVO.getRows()) {
            assertEquals(rowIds.get(row.getKey()).size(), row.getTotal());
            for (int i = 0; i < respVO.getCols().size(); i++) {
                assertEquals(cellIds.get(row.getKey() + ":" + respVO.getCols().get(i).getKey()).size(),
                        row.getCells().get(i).getCount());
            }
        }
    }

    @Test
    public void testBuild_imageHotspot() {
        // 准备参数
        Map<String, SurveyMergedQuestionRespBO> questionMap = buildQuestionMap();
        questionMap.get("q_1").getQuestion().setType("image_hotspot").setOptions(Arrays.asList(
                new SurveyOption().setKey("a").setLabel("大厅"), new SurveyOption().setKey("b").setLabel("走廊")));
        SurveyCrossStatBuilder builder = new SurveyCrossStatBuilder(questionMap, false, "q_1", "q_2");
        builder.add(buildItems(Arrays.asList("a", "b"), Collections.singleton("1")));
        builder.add(buildItems(Collections.singleton("b"), Collections.singleton("2")));

        // 调用
        SurveyCrossStatRespVO respVO = build(builder);
        // 断言：每个热区为一行
        assertEquals(2, respVO.getSampleCount());
        assertEquals(Arrays.asList("a", "b"), convertList(respVO.getRows(), SurveyCrossStatRespVO.Row::getKey));
        assertEquals(Arrays.asList(1L, 2L), convertList(respVO.getRows(), SurveyCrossStatRespVO.Row::getTotal));
    }

    @Test
    public void testBuild_optionLabelSnapshot() {
        // 准备参数：选项 b 已下线
        Map<String, SurveyMergedQuestionRespBO> questionMap = buildQuestionMap();
        questionMap.get("q_1").getQuestion().setType("radio").setOptions(Collections.singletonList(
                new SurveyOption().setKey("a").setLabel("研发部")));
        SurveyCrossStatBuilder builder = new SurveyCrossStatBuilder(questionMap, false, "q_1", "q_2");
        List<SurveyItem> items = buildItems(Collections.singleton("b"), Collections.singleton("1"));
        items.get(0).setLabel("市场部");
        builder.add(items);

        // 调用，并断言：使用答案中的文案快照
        assertEquals(Arrays.asList("研发部", "市场部"),
                convertList(build(builder).getRows(), SurveyCrossStatRespVO.Row::getLabel));
    }

    private static SurveyCrossStatRespVO build(SurveyCrossStatBuilder builder) {
        return builder.build((systemKey, values) -> Collections.emptyMap());
    }

    private static SurveyCrossStatBuilder buildBuilder(String rowCode, String colCode) {
        return new SurveyCrossStatBuilder(buildQuestionMap(), false, rowCode, colCode);
    }

    /**
     * 构建 2 道滑块题，滑块题的取值只来自实际作答
     */
    private static Map<String, SurveyMergedQuestionRespBO> buildQuestionMap() {
        Map<String, SurveyMergedQuestionRespBO> questionMap = new HashMap<>();
        for (String key : Arrays.asList("q_1", "q_2")) {
            SurveyQuestion question = new SurveyQuestion();
            question.setKey(key);
            question.setType("slider");
            question.setTitle(key);
            questionMap.put(key, new SurveyMergedQuestionRespBO().setQuestion(question));
        }
        return questionMap;
    }

    private static List<SurveyItem> buildItems(Collection<String> rowValues, Collection<String> colValues) {
        List<SurveyItem> items = new ArrayList<>();
        rowValues.forEach(value -> items.add(new SurveyItem().setQuestionKey("q_1").setValue(value)));
        colValues.forEach(value -> items.add(new SurveyItem().setQuestionKey("q_2").setValue(value)));
        return items;
    }

    private static Set<String> buildValues(int count) {
        Set<String> values = new HashSet<>();
        for (int i = 0; i < count; i++) {
            values.add(String.valueOf(i));
        }
        return values;
    }

    private static Set<String> buildRandomValues(Random random, int optionCount) {
        Set<String> values = new HashSet<>();
        if (random.nextInt(5) == 0) {
            return values;
        }
        for (int i = 0; i < optionCount; i++) {
            if (random.nextInt(3) == 0) {
                values.add(String.valueOf(i));
            }
        }
        return values;
    }

}
