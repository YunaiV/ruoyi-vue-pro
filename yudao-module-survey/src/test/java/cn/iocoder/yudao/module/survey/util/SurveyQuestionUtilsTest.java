package cn.iocoder.yudao.module.survey.util;

import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyQuestionUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyQuestionUtilsTest {

    @Test
    public void testMergeQuestionMap_historyScoreInput() {
        // 准备参数：只有历史版本的 1 分开启追问
        SurveyQuestion history = buildQuestion(SurveyQuestionTypeEnum.RATE).setProps(Collections.singletonMap(
                "scoreConfigs", Collections.singletonMap("1", Collections.singletonMap("showInput", true))));

        // 调用，并断言：答案形态相同的题型可以合并，形态不同时不登记
        assertTrue(merge(buildQuestion(SurveyQuestionTypeEnum.RATE), history).getHistoryScoreInput());
        assertTrue(merge(buildQuestion(SurveyQuestionTypeEnum.SCALE), history).getHistoryScoreInput());
        assertFalse(merge(buildQuestion(SurveyQuestionTypeEnum.INPUT_TEXT), history).getHistoryScoreInput());
        assertFalse(merge(buildQuestion(SurveyQuestionTypeEnum.RATE),
                buildQuestion(SurveyQuestionTypeEnum.RATE)).getHistoryScoreInput());
    }

    @Test
    public void testMarkRemoved_cascader() {
        // 准备参数：最新版本删除了 a2 与整个 b 分支
        SurveyMergedQuestionRespBO merged = merge(
                buildQuestion(SurveyQuestionTypeEnum.CASCADER).setOptions(Arrays.asList(option("a", option("a1")))),
                buildQuestion(SurveyQuestionTypeEnum.CASCADER).setOptions(Arrays.asList(
                        option("a", option("a1"), option("a2")), option("b", option("b1")))));

        // 调用
        SurveyQuestionUtils.markRemoved(merged);
        // 断言：整个分支被删除时，只标注最上层
        List<SurveyOption> options = merged.getQuestion().getOptions();
        assertEquals(Arrays.asList("a", "b（已删除）"), convertList(options, SurveyOption::getLabel));
        assertEquals(Arrays.asList("a1", "a2（已删除）"),
                convertList(options.get(0).getChildren(), SurveyOption::getLabel));
        assertEquals(Arrays.asList("b1"), convertList(options.get(1).getChildren(), SurveyOption::getLabel));
    }

    @Test
    public void testMarkRemoved_matrix() {
        // 准备参数：最新版本删除了 r2 与 c2；r2 没有文案
        SurveyMergedQuestionRespBO merged = merge(
                buildQuestion(SurveyQuestionTypeEnum.MATRIX_RADIO).setRows(Arrays.asList(axis("r1")))
                        .setCols(Arrays.asList(axis("c1"))),
                buildQuestion(SurveyQuestionTypeEnum.MATRIX_RADIO)
                        .setRows(Arrays.asList(axis("r1"), axis("r2").setLabel("")))
                        .setCols(Arrays.asList(axis("c1"), axis("c2"))));

        // 调用
        SurveyQuestionUtils.markRemoved(merged);
        // 断言：没有文案时使用 Key
        assertEquals(Arrays.asList("r1", "r2（已删除）"), convertList(merged.getQuestion().getRows(), SurveyAxis::getLabel));
        assertEquals(Arrays.asList("c1", "c2（已删除）"), convertList(merged.getQuestion().getCols(), SurveyAxis::getLabel));
    }

    @Test
    public void testMarkRemoved_blankAndChild() {
        // 准备参数：最新版本删除了填空项 b2、子题 s2，以及子题 s1 的选项 y
        SurveyQuestion child = buildQuestion(SurveyQuestionTypeEnum.RADIO).setKey("s1").setTitle("子题一");
        SurveyMergedQuestionRespBO merged = merge(
                buildQuestion(SurveyQuestionTypeEnum.SUBFORM).setBlanks(Arrays.asList(axis("b1")))
                        .setChildren(Arrays.asList(child.setOptions(Arrays.asList(option("x"))))),
                buildQuestion(SurveyQuestionTypeEnum.SUBFORM).setBlanks(Arrays.asList(axis("b1"), axis("b2")))
                        .setChildren(Arrays.asList(
                                buildQuestion(SurveyQuestionTypeEnum.RADIO).setKey("s1")
                                        .setOptions(Arrays.asList(option("x"), option("y"))),
                                buildQuestion(SurveyQuestionTypeEnum.INPUT_TEXT).setKey("s2").setTitle("子题二"))));

        // 调用
        SurveyQuestionUtils.markRemoved(merged);
        // 断言
        SurveyQuestion question = merged.getQuestion();
        assertEquals(Arrays.asList("b1", "b2（已删除）"), convertList(question.getBlanks(), SurveyAxis::getLabel));
        assertEquals(Arrays.asList("子题一", "子题二（已删除）"),
                convertList(question.getChildren(), SurveyQuestion::getTitle));
        assertEquals(Arrays.asList("x", "y（已删除）"),
                convertList(question.getChildren().get(0).getOptions(), SurveyOption::getLabel));
    }

    private static SurveyMergedQuestionRespBO merge(SurveyQuestion latest, SurveyQuestion history) {
        return SurveyQuestionUtils.mergeQuestionMap(
                Arrays.asList(new SurveyVersionDO().setVersion(2), new SurveyVersionDO().setVersion(1)),
                version -> new SurveySchema().setQuestions(Arrays.asList(version == 2 ? latest : history))).get("q_1");
    }

    private static SurveyQuestion buildQuestion(SurveyQuestionTypeEnum type) {
        return new SurveyQuestion().setKey("q_1").setType(type.getType()).setTitle("题目");
    }

    private static SurveyOption option(String key, SurveyOption... children) {
        return new SurveyOption().setKey(key).setLabel(key).setChildren(Arrays.asList(children));
    }

    private static SurveyAxis axis(String key) {
        return new SurveyAxis().setKey(key).setLabel(key);
    }

}
