package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveyCheckItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link SurveyPublishCheckUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyPublishCheckUtilsTest {

    private static final List<String> SENSITIVE_WORDS = Arrays.asList("刷单", "博彩", "兼职日结", "red", "q_1");

    @Test
    public void testCheck_sensitiveWordNone() {
        // 调用，并断言：没有敏感词，且空文案不参与检查
        assertTrue(check(SurveyTestData.buildSurvey().setTitle(null).setDescription(null).setCollect(null)).isEmpty());
        assertTrue(check(SurveyTestData.buildSurvey()).isEmpty());
    }

    @Test
    public void testCheck_sensitiveWordSurvey() {
        // 准备参数：标题包含多个敏感词
        SurveyDO survey = SurveyTestData.buildSurvey().setTitle("博彩与刷单").setDescription("<p>兼职日结</p>")
                .setCollect(new SurveyDO.Collect().setResultMessage("<p>感谢参与<b>博彩</b></p>"));

        // 调用
        List<SurveyCheckItem> items = check(survey);
        // 断言：同一位置合并为一项
        assertEquals(Arrays.asList(
                new SurveyCheckItem().setCode("E11").setTarget("survey").setMessage("问卷标题包含敏感词：刷单、博彩"),
                new SurveyCheckItem().setCode("E11").setTarget("survey").setMessage("问卷说明包含敏感词：兼职日结"),
                new SurveyCheckItem().setCode("E11").setTarget("setting").setMessage("收集设置中的感谢语包含敏感词：博彩")), items);
    }

    @Test
    public void testCheck_sensitiveWordHtml() {
        // 调用，并断言：标签属性、引用的题目 Key 不误报，引用两侧的文字不拼接
        assertTrue(check(SurveyTestData.buildSurvey().setDescription("<font color=\"red\">说明</font>")).isEmpty());
        assertTrue(check(buildSurvey(buildQuestion("input_text").setTitle("选择 {{q_1}} 的原因"))).isEmpty());
        assertTrue(check(buildSurvey(buildQuestion("input_text").setTitle("刷{{q_0}}单"))).isEmpty());

        // 调用，并断言：被标签拆开、使用实体编码的词也能命中
        assertQuestionHit(buildQuestion("input_text").setTitle("刷<b>单</b>"));
        assertQuestionHit(buildQuestion("input_text").setTitle("刷<!-- 注释 -->&#21333;"));
    }

    @Test
    public void testCheck_sensitiveWordLabel() {
        // 准备参数：图文说明、分页符不计入题号；同一题多处命中
        SurveyQuestion description = buildQuestion("description").setKey("q_a")
                .setProps(MapUtil.of("content", "<p>刷单</p>"));
        SurveyQuestion first = buildQuestion("input_text").setKey("q_b");
        SurveyQuestion pageBreak = buildQuestion("page_break").setKey("q_c").setTitle("博彩");
        SurveyQuestion second = buildQuestion("radio").setKey("q_d").setTitle("刷单与博彩")
                .setOptions(Collections.singletonList(new SurveyOption().setKey("o_1").setLabel("刷单")));

        // 调用
        List<SurveyCheckItem> items = check(buildSurvey(description, first, pageBreak, second));
        // 断言：每题一项，敏感词去重
        assertEquals(Arrays.asList("图文说明包含敏感词：刷单", "分页符包含敏感词：博彩", "第 2 题包含敏感词：刷单、博彩"),
                convertList(items, SurveyCheckItem::getMessage));
        assertEquals(Arrays.asList("q_a", "q_c", "q_d"), convertList(items, SurveyCheckItem::getQuestionKey));
    }

    @Test
    public void testCheck_sensitiveWordQuestion() {
        // 准备参数
        SurveyOption option = new SurveyOption().setKey("o_1").setLabel("刷单");
        SurveyOption parentOption = new SurveyOption().setKey("o_2").setLabel("上级")
                .setChildren(Collections.singletonList(option));
        SurveyAxis axis = new SurveyAxis().setKey("a_1").setLabel("刷单");
        SurveyAxis placeholderAxis = new SurveyAxis().setKey("a_2").setLabel("名称").setPlaceholder("刷单");
        SurveyAxis optionAxis = new SurveyAxis().setKey("a_3").setLabel("名称").setOptions(Collections.singletonList(option));

        // 调用，并断言：题目说明与各级选项
        assertQuestionHit(buildQuestion("input_text").setDescription("刷单"));
        assertQuestionHit(buildQuestion("radio").setOptions(Collections.singletonList(option)));
        assertQuestionHit(buildQuestion("cascader").setOptions(Collections.singletonList(parentOption)));

        // 调用，并断言：矩阵行列与填空项
        assertQuestionHit(buildQuestion("matrix_radio").setRows(Collections.singletonList(axis)));
        assertQuestionHit(buildQuestion("matrix_radio").setCols(Collections.singletonList(axis)));
        assertQuestionHit(buildQuestion("matrix_mixed").setCols(Collections.singletonList(optionAxis)));
        assertQuestionHit(buildQuestion("multi_blank").setBlanks(Collections.singletonList(placeholderAxis)));

        // 调用，并断言：题型属性、分值释义与追问提示
        for (String prop : Arrays.asList("placeholder", "unit", "lowText", "highText", "template")) {
            assertQuestionHit(buildQuestion("input_text").setProps(MapUtil.of(prop, "刷单")));
        }
        for (String prop : Arrays.asList("explain", "placeholder")) {
            assertQuestionHit(buildQuestion("rate").setProps(MapUtil.of("scoreConfigs",
                    MapUtil.of("1", MapUtil.of(prop, "刷单")))));
        }

        // 调用，并断言：子表单的子题
        assertQuestionHit(buildQuestion("subform").setChildren(Collections.singletonList(
                buildQuestion("radio").setKey("q_child").setOptions(Collections.singletonList(option)))));
    }

    private static void assertQuestionHit(SurveyQuestion question) {
        assertEquals(Collections.singletonList(new SurveyCheckItem().setCode("E11").setTarget("question")
                .setQuestionKey(question.getKey()).setMessage("第 1 题包含敏感词：刷单")), check(buildSurvey(question)));
    }

    /**
     * 执行发布检查，只返回敏感词的检查结果
     */
    private static List<SurveyCheckItem> check(SurveyDO survey) {
        List<SurveyCheckItem> items = SurveyPublishCheckUtils.check(survey, null, Collections.emptySet(),
                Collections.emptyList(), text -> filterList(SENSITIVE_WORDS, text::contains));
        return filterList(items, item -> "E11".equals(item.getCode()));
    }

    private static SurveyDO buildSurvey(SurveyQuestion... questions) {
        return SurveyTestData.buildSurvey().setContent(new SurveySchema().setQuestions(Arrays.asList(questions))
                .setLogicRules(Collections.emptyList()));
    }

    private static SurveyQuestion buildQuestion(String type) {
        return new SurveyQuestion().setKey("q_question").setType(type).setTitle("题目");
    }

}
