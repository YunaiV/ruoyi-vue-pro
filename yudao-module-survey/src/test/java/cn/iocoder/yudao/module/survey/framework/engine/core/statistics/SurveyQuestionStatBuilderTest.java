package cn.iocoder.yudao.module.survey.framework.engine.core.statistics;

import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.survey.framework.engine.core.SurveyEngineTestUtils.newMap;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyQuestionStatBuilder} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyQuestionStatBuilderTest {

    @Test
    public void testBuild_npsDefaultRange() {
        // 调用：未设置范围，按 0 至 10 分统计
        SurveyQuestionStatRespVO.Score score = buildScore("nps", null, 10, 9, 8, 6);
        // 断言
        assertEquals(11, score.getDistributions().size());
        assertEquals(9, score.getPromoterMin());
        assertEquals(6, score.getDetractorMax());
        assertEquals(2L, score.getPromoters());
        assertEquals(1L, score.getPassives());
        assertEquals(1L, score.getDetractors());
        assertEquals(new BigDecimal("25"), score.getNps());
    }

    @Test
    public void testBuild_npsCustomRange() {
        // 准备参数：1 至 5 分，低分开启追问
        Map<String, Object> props = newMap("min", 1, "max", 5,
                "scoreConfigs", newMap("1", newMap("showInput", true)));

        // 调用：带补充说明的答案同样计入
        SurveyQuestionStatRespVO.Score score = buildScore("nps", props,
                newMap("value", 1, "reason", "座位偏少"), 3, 4, 5, 5, 5);
        // 断言：分值分布按题目范围补齐
        assertEquals(Arrays.asList("1", "2", "3", "4", "5"),
                convertList(score.getDistributions(), item -> SurveyValueUtils.toText(item.getValue())));
        assertEquals(Arrays.asList(1L, 0L, 1L, 1L, 3L),
                convertList(score.getDistributions(), SurveyQuestionStatRespVO.ScoreItem::getCount));
        // 断言：5 分为推荐者，不高于 3 分为贬损者
        assertEquals(5, score.getPromoterMin());
        assertEquals(3, score.getDetractorMax());
        assertEquals(3L, score.getPromoters());
        assertEquals(1L, score.getPassives());
        assertEquals(2L, score.getDetractors());
        assertEquals(new BigDecimal("16.67"), score.getNps());
    }

    @Test
    public void testBuild_rate() {
        // 调用
        SurveyQuestionStatRespVO.Score score = buildScore("rate", null, 4, 5);
        // 断言：非 NPS 题不返回人群边界
        assertEquals(new BigDecimal("4.5"), score.getAvg());
        assertNull(score.getNps());
        assertNull(score.getPromoterMin());
        assertNull(score.getDetractorMax());
    }

    @Test
    public void testBuild_organizationSelect() {
        // 准备参数：按提交时间倒序，成员 1 改过名
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType("user_select").setTitle("负责人")
                .setProps(newMap("multiple", true));
        SurveySchema schema = new SurveySchema().setQuestions(Collections.singletonList(question));
        SurveyQuestionStatBuilder builder = new SurveyQuestionStatBuilder(Collections.singletonList(
                new SurveyMergedQuestionRespBO().setQuestion(question).setRemoved(false)), Collections.singleton("q_1"));
        builder.add(SurveyItemProjector.project(schema, newMap("q_1",
                newMap("ids", Arrays.asList(2, 1), "names", Arrays.asList("李四", "张三（新）")))));
        builder.add(SurveyItemProjector.project(schema, newMap("q_1",
                newMap("ids", Collections.singletonList(1), "names", Collections.singletonList("张三")))));

        // 调用
        SurveyQuestionStatRespVO stat = builder.build().get(0);
        // 断言：按编号聚合，不受改名影响，名称取最近一次的快照；按人数倒序
        assertEquals("CHOICE", stat.getCard());
        assertEquals(2L, stat.getAnswerCount());
        assertEquals(Arrays.asList("1", "2"), convertList(stat.getOptions(), SurveyQuestionStatRespVO.Option::getKey));
        assertEquals(Arrays.asList("张三（新）", "李四"),
                convertList(stat.getOptions(), SurveyQuestionStatRespVO.Option::getLabel));
        assertEquals(Arrays.asList(2L, 1L), convertList(stat.getOptions(), SurveyQuestionStatRespVO.Option::getCount));
    }

    @Test
    public void testBuild_imageHotspot() {
        // 准备参数
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType("image_hotspot").setTitle("热点")
                .setProps(newMap("multiple", true)).setOptions(Arrays.asList(
                        new SurveyOption().setKey("a").setLabel("大厅"), new SurveyOption().setKey("b").setLabel("走廊"),
                        new SurveyOption().setKey("c").setLabel("餐厅")));
        SurveySchema schema = new SurveySchema().setQuestions(Collections.singletonList(question));
        SurveyQuestionStatBuilder builder = new SurveyQuestionStatBuilder(Collections.singletonList(
                new SurveyMergedQuestionRespBO().setQuestion(question).setRemoved(false)), Collections.emptySet());
        builder.add(SurveyItemProjector.project(schema, newMap("q_1", newMap("keys", Arrays.asList("a", "b")))));
        builder.add(SurveyItemProjector.project(schema, newMap("q_1", newMap("keys", Collections.singletonList("b")))));

        // 调用
        SurveyQuestionStatRespVO stat = builder.build().get(0);
        // 断言：按热区统计选择人数
        assertEquals("CHOICE", stat.getCard());
        assertEquals(2L, stat.getAnswerCount());
        assertEquals(Arrays.asList("大厅", "走廊", "餐厅"),
                convertList(stat.getOptions(), SurveyQuestionStatRespVO.Option::getLabel));
        assertEquals(Arrays.asList(1L, 2L, 0L), convertList(stat.getOptions(), SurveyQuestionStatRespVO.Option::getCount));
    }

    /**
     * 用真实引擎展开答案，并计算评分统计
     */
    private static SurveyQuestionStatRespVO.Score buildScore(String type, Map<String, Object> props, Object... answers) {
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType(type).setTitle("题目").setProps(props);
        SurveySchema schema = new SurveySchema().setQuestions(Collections.singletonList(question));
        SurveyQuestionStatBuilder builder = new SurveyQuestionStatBuilder(Collections.singletonList(
                new SurveyMergedQuestionRespBO().setQuestion(question).setRemoved(false)), Collections.emptySet());
        for (Object answer : answers) {
            builder.add(SurveyItemProjector.project(schema, newMap("q_1", answer)));
        }
        return builder.build().get(0).getScore();
    }

}
