package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveyCheckItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationDimension;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationLevel;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyHttpOptionConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLogicCondition;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLogicRule;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
                .setCollect(new SurveyDO.Collect().setResultMessage("<p>感谢参与<b>博彩</b></p>")
                        .setWechatShareTitle("刷单").setWechatShareDesc("博彩"));

        // 调用
        List<SurveyCheckItem> items = check(survey);
        // 断言：同一位置合并为一项
        assertEquals(Arrays.asList(
                new SurveyCheckItem().setCode("E11").setTarget("survey").setMessage("问卷标题包含敏感词：刷单、博彩"),
                new SurveyCheckItem().setCode("E11").setTarget("survey").setMessage("问卷说明包含敏感词：兼职日结"),
                new SurveyCheckItem().setCode("E11").setTarget("setting").setMessage("收集设置中的感谢语包含敏感词：博彩"),
                new SurveyCheckItem().setCode("E11").setTarget("setting").setMessage("收集设置中的微信分享文案包含敏感词：刷单、博彩")), items);
    }

    @Test
    public void testCheck_sensitiveWordCollect() {
        // 准备参数
        SurveyDO survey = SurveyTestData.buildSurvey().setCollect(new SurveyDO.Collect()
                .setClosedMessage("<p>博彩</p>").setSubmitConfirmMessage("确认刷单吗"));

        // 调用，并断言
        assertEquals(Arrays.asList(
                new SurveyCheckItem().setCode("E11").setTarget("setting").setMessage("收集设置中的关闭提示包含敏感词：博彩"),
                new SurveyCheckItem().setCode("E11").setTarget("setting").setMessage("收集设置中的提交确认提示包含敏感词：刷单")),
                check(survey));
    }

    @Test
    public void testCheck_sensitiveWordEvaluation() {
        // 准备参数：总分与维度的等级
        SurveyEvaluationLevel level = new SurveyEvaluationLevel().setKey("lv_1").setName("刷单").setDescription("正常");
        SurveyEvaluationLevel dimensionLevel = new SurveyEvaluationLevel().setKey("lv_2").setName("正常")
                .setDescription("<p>博彩</p>");
        SurveyEvaluationConfig evaluation = new SurveyEvaluationConfig().setEnabled(true)
                .setLevels(Collections.singletonList(level)).setDimensions(Collections.singletonList(
                        new SurveyEvaluationDimension().setKey("d_1").setName("兼职日结")
                                .setLevels(Collections.singletonList(dimensionLevel))));
        SurveyDO survey = SurveyTestData.buildSurvey();
        survey.getContent().setEvaluation(evaluation);

        // 调用，并断言
        assertEquals(Collections.singletonList(new SurveyCheckItem().setCode("E11").setTarget("evaluation")
                .setMessage("测评的维度或等级包含敏感词：兼职日结、刷单、博彩")), check(survey));

        // 调用，并断言：没有开启测评时不检查
        evaluation.setEnabled(false);
        assertTrue(check(survey).isEmpty());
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
        for (String type : Arrays.asList("radio", "checkbox", "image_radio", "image_checkbox")) {
            assertQuestionHit(buildQuestion(type).setOptions(Collections.singletonList(
                    new SurveyOption().setKey("o_3").setLabel("名称").setDescription("刷单"))));
        }

        // 调用，并断言：矩阵行列与填空项
        assertQuestionHit(buildQuestion("matrix_radio").setRows(Collections.singletonList(axis)));
        assertQuestionHit(buildQuestion("matrix_radio").setCols(Collections.singletonList(axis)));
        assertQuestionHit(buildQuestion("matrix_mixed").setCols(Collections.singletonList(optionAxis)));
        assertQuestionHit(buildQuestion("multi_blank").setBlanks(Collections.singletonList(placeholderAxis)));

        // 调用，并断言：题型属性、分值释义与追问提示
        for (String prop : Arrays.asList("placeholder", "unit", "lowText", "highText", "template",
                "patternMessage", "otherPlaceholder", "quotaFullText", "defaultValue")) {
            assertQuestionHit(buildQuestion("input_text").setProps(MapUtil.of(prop, "刷单")));
        }
        for (String type : Arrays.asList("matrix_scale", "matrix_rate")) {
            assertQuestionHit(buildQuestion(type).setProps(MapUtil.of("lowText", "刷单")));
            assertQuestionHit(buildQuestion(type).setProps(MapUtil.of("highText", "刷单")));
        }
        for (String prop : Arrays.asList("explain", "placeholder")) {
            assertQuestionHit(buildQuestion("rate").setProps(MapUtil.of("scoreConfigs",
                    MapUtil.of("1", MapUtil.of(prop, "刷单")))));
        }

        // 调用，并断言：子表单的子题
        assertQuestionHit(buildQuestion("subform").setChildren(Collections.singletonList(
                buildQuestion("radio").setKey("q_child").setOptions(Collections.singletonList(option)))));
    }

    @Test
    public void testCheck_sensitiveWordImage() {
        // 准备参数：第 2 张图片的说明包含敏感词
        SurveyQuestion carousel = buildQuestion("carousel").setTitle("").setProps(MapUtil.of("images", Arrays.asList(
                MapUtil.of("url", "https://www.iocoder.cn/a.png"),
                MapUtil.builder("url", "https://www.iocoder.cn/b.png").put("caption", "兼职刷单").build())));

        // 调用，并断言：图片轮播的图片说明
        assertEquals(Collections.singletonList(new SurveyCheckItem().setCode("E11").setTarget("question")
                .setQuestionKey("q_question").setMessage("图片轮播包含敏感词：刷单")), check(buildSurvey(carousel)));

        // 调用，并断言：图片热点的热区名称
        assertQuestionHit(buildQuestion("image_hotspot").setOptions(Collections.singletonList(
                new SurveyOption().setKey("o_1").setLabel("刷单"))));
    }

    @Test
    public void testCheck_dictOption() {
        // 准备参数：字典值为数字，且两道题绑定同一字典
        SurveyQuestion first = buildDictQuestion("q_a").setOptions(Arrays.asList(
                new SurveyOption().setKey("0").setLabel("否"), new SurveyOption().setKey("1").setLabel("是")));
        SurveyQuestion second = buildDictQuestion("q_b").setOptions(first.getOptions());

        // 调用，并断言：不检查 Key 的格式与全卷唯一
        assertTrue(checkOptionSource(Collections.emptySet(), first, second).isEmpty());

        // 调用，并断言：字典没有可用项时只提示一次，不提示没有选项
        assertEquals(Collections.singletonList(new SurveyCheckItem().setCode("E12").setTarget("question")
                        .setQuestionKey("q_b").setMessage("第 2 题绑定的系统字典不存在或无可用项")),
                checkOptionSource(Collections.emptySet(), first, second.setOptions(null)));

        // 调用，并断言：没有选择字典类型
        assertEquals(Collections.singletonList("第 1 题没有选择系统字典"), convertList(checkOptionSource(
                Collections.emptySet(), first.setOptionDictType(null)), SurveyCheckItem::getMessage));
    }

    @Test
    public void testCheck_dictOptionReference() {
        // 准备参数：q_text 在 q_a 选择 9 时显示，但字典已没有 9
        SurveyQuestion question = buildDictQuestion("q_a").setOptions(Collections.singletonList(
                new SurveyOption().setKey("0").setLabel("否")));
        SurveyDO survey = buildSurvey(question, buildQuestion("input_text").setKey("q_text"));
        survey.getContent().setLogicRules(Collections.singletonList(new SurveyLogicRule().setId("l_1").setAction("show")
                .setMatch("all").setTargets(Collections.singletonList("q_text")).setConditions(Collections.singletonList(
                        new SurveyLogicCondition().setQuestionKey("q_a").setOp("in")
                                .setValue(Collections.singletonList("9"))))));

        // 调用，并断言
        List<SurveyCheckItem> items = checkOptionSource(Collections.emptySet(), survey);
        assertEquals(1, items.size());
        assertEquals("E02", items.get(0).getCode());
    }

    @Test
    public void testCheck_dynamicOptionUnsupported() {
        // 准备参数：同时设置了选项名额与按选项计分
        SurveyDO survey = buildSurvey(buildDictQuestion("q_a").setOptions(Collections.singletonList(
                new SurveyOption().setKey("0").setLabel("否"))));
        survey.getContent().setEvaluation(new SurveyEvaluationConfig().setEnabled(true)
                .setItems(Collections.singletonList(new SurveyEvaluationItem().setQuestionKey("q_a").setMode("OPTION_SUM")
                        .setScores(Collections.singletonMap("0", BigDecimal.ONE)))));

        // 调用，并断言
        List<String> messages = convertList(checkOptionSource(Collections.singleton("q_a"), survey),
                SurveyCheckItem::getMessage);
        assertTrue(messages.contains("第 1 题的选项来自系统字典或外部接口，暂不支持按选项计分，请改为静态选项或移除该计分题"), messages::toString);
        assertTrue(messages.contains("第 1 题的选项来自系统字典或外部接口，暂不支持选项名额，请删除名额或改为静态选项"), messages::toString);
    }

    @Test
    public void testCheck_httpOption() {
        // 准备参数
        SurveyHttpOptionConfig config = new SurveyHttpOptionConfig().setLabelField("label").setValueField("value");
        SurveyQuestion question = buildQuestion("select_radio").setOptionSource("http").setOptionHttp(config)
                .setOptions(Collections.singletonList(new SurveyOption().setKey("CN-SH").setLabel("上海")));

        // 调用，并断言：地址缺失、不是 http、为内网地址
        assertEquals(Collections.singletonList("第 1 题的外部接口地址不能为空"),
                convertList(checkOptionSource(Collections.emptySet(), question), SurveyCheckItem::getMessage));
        config.setUrl("ftp://www.iocoder.cn/options");
        assertEquals(Collections.singletonList("第 1 题的外部接口地址仅支持 http 或 https"),
                convertList(checkOptionSource(Collections.emptySet(), question), SurveyCheckItem::getMessage));
        config.setUrl("http://169.254.169.254/latest/meta-data");
        assertEquals(Collections.singletonList("第 1 题的外部接口地址不能是内网地址"),
                convertList(checkOptionSource(Collections.emptySet(), question), SurveyCheckItem::getMessage));

        // 调用，并断言：配置正确
        config.setUrl("https://www.iocoder.cn/options");
        assertTrue(checkOptionSource(Collections.emptySet(), question).isEmpty());
    }

    @Test
    public void testCheck_quotaFullText() {
        // 调用，并断言：长度按码点计算，最多 60 个字
        SurveyQuestion question = buildQuestion("booking").setProps(MapUtil.of("quotaFullText", StrUtil.repeat("😀", 60)));
        assertTrue(checkStructure(buildSurvey(question)).isEmpty());

        // 调用，并断言：超过上限
        question.setProps(MapUtil.of("quotaFullText", StrUtil.repeat('满', 61)));
        assertEquals(Collections.singletonList(new SurveyCheckItem().setCode("E01").setTarget("question")
                .setQuestionKey(question.getKey()).setMessage("第 1 题的满额提示文案不能超过 60 个字")),
                checkStructure(buildSurvey(question)));
    }

    @Test
    public void testCheck_headerVideo() {
        // 准备参数
        SurveyDO survey = buildSurvey(buildQuestion("input_text"));
        SurveyStyleConfig style = new SurveyStyleConfig();
        survey.getContent().setStyle(style);

        // 调用，并断言：没有设置，或地址正确
        assertTrue(checkStructure(survey).isEmpty());
        style.setHeaderVideo("https://www.iocoder.cn/a.mp4");
        assertTrue(checkStructure(survey).isEmpty());

        // 调用，并断言：其它协议
        style.setHeaderVideo("javascript:alert(1)");
        assertEquals(Collections.singletonList(new SurveyCheckItem().setCode("E01").setTarget("survey")
                .setMessage("页眉视频地址不正确，请在外观中修改")), checkStructure(survey));
    }

    @Test
    public void testCheck_randomDraw() {
        // 准备参数：q_1 固定，q_2、q_3 为随机池，说明不参与抽题
        SurveyDO survey = buildSurvey(buildQuestion("input_text").setKey("q_1"), buildQuestion("input_text").setKey("q_2"),
                buildQuestion("input_text").setKey("q_3"), buildQuestion("description").setKey("q_desc"));
        SurveyStyleConfig style = new SurveyStyleConfig().setRandomDrawEnabled(true).setRandomDrawCount(2)
                .setFixedQuestionKeys(Collections.singletonList("q_1"));
        survey.getContent().setStyle(style);

        // 调用，并断言
        assertTrue(checkStructure(survey).isEmpty());

        // 调用，并断言：抽取题数不正确
        style.setRandomDrawCount(0);
        assertEquals(Collections.singletonList("卷内随机抽题的抽取题数不能小于 1，请在外观中修改"),
                convertList(checkStructure(survey), SurveyCheckItem::getMessage));
        style.setRandomDrawCount(3);
        assertEquals(Collections.singletonList("卷内随机抽题每次抽取 3 题，超过了随机池的 2 题，请在外观中修改"),
                convertList(checkStructure(survey), SurveyCheckItem::getMessage));
        style.setRandomDrawEnabled(false);
        assertTrue(checkStructure(survey).isEmpty());
    }

    @Test
    public void testCheck_randomDrawReference() {
        // 准备参数：规则、公式与文案都引用了随机池的题目
        SurveyDO survey = buildSurvey(buildQuestion("input_number").setKey("q_1"), buildQuestion("input_number").setKey("q_2"),
                buildQuestion("input_text").setKey("q_3").setTitle("您填写了 {{q_1}}"),
                buildQuestion("formula").setKey("q_4").setProps(MapUtil.of("expression", "{q_1} + 1")));
        survey.getContent().setLogicRules(Collections.singletonList(buildSetValueRule("q_1", "q_2", 1)))
                .setStyle(new SurveyStyleConfig().setRandomDrawEnabled(true).setRandomDrawCount(1)
                        .setFixedQuestionKeys(Arrays.asList("q_2", "q_3", "q_4")));

        // 调用，并断言：逐处提示
        List<String> messages = filterList(convertList(checkAll(survey), SurveyCheckItem::getMessage),
                message -> message.contains("随机池"));
        assertEquals(3, messages.size(), messages::toString);
        messages.forEach(message -> assertTrue(message.contains("引用了随机池中的第 1 题"), message));

        // 调用，并断言：设为固定题后没有错误
        survey.getContent().getStyle().setFixedQuestionKeys(Arrays.asList("q_1", "q_2", "q_3"));
        survey.getContent().getQuestions().get(3).setProps(MapUtil.of("expression", "{q_2} + 1"));
        assertTrue(checkAll(survey).isEmpty(), () -> checkAll(survey).toString());
    }

    @Test
    public void testCheck_setValue() {
        SurveyOption optionA = new SurveyOption().setKey("a").setLabel("甲");
        SurveyOption optionB = new SurveyOption().setKey("b").setLabel("乙");
        // 准备参数
        SurveyQuestion[] questions = {buildQuestion("input_number").setKey("q_1"),
                buildQuestion("radio").setKey("q_radio").setOptions(Arrays.asList(optionA, optionB)),
                buildQuestion("checkbox").setKey("q_checkbox").setOptions(Arrays.asList(optionA, optionB)),
                buildQuestion("input_text").setKey("q_text"), buildQuestion("input_number").setKey("q_number"),
                buildQuestion("boolean").setKey("q_boolean").setOptions(Arrays.asList(optionA, optionB)),
                buildQuestion("signature").setKey("q_signature")};

        // 调用，并断言：赋值内容与题型一致
        assertSetValueError(null, "q_radio", choice("a"), questions);
        assertSetValueError(null, "q_checkbox", choice("a", "b"), questions);
        assertSetValueError(null, "q_text", "已满足", questions);
        assertSetValueError(null, "q_number", 5, questions);
        assertSetValueError(null, "q_boolean", false, questions);

        // 调用，并断言：内容缺失、类型不符、选项不存在
        assertSetValueError("缺少赋值内容", "q_radio", null, questions);
        assertSetValueError("缺少赋值内容", "q_radio", choice(), questions);
        assertSetValueError("的赋值内容有误", "q_radio", choice("x"), questions);
        assertSetValueError("的赋值内容有误", "q_radio", choice("a", "b"), questions);
        assertSetValueError("的赋值内容与题型不一致", "q_text", 1, questions);
        assertSetValueError("的赋值内容与题型不一致", "q_number", "5", questions);
        assertSetValueError("的赋值内容与题型不一致", "q_boolean", "true", questions);

        // 调用，并断言：目标题不存在、不支持，或不在条件题之后
        assertSetValueError("的目标题不存在", "q_none", "1", questions);
        assertSetValueError("该题型不支持", "q_signature", "1", questions);
        assertSetValueError("的条件题必须在目标第 1 题之前", "q_1", 1, questions);
    }

    private static Map<String, Object> choice(String... keys) {
        return MapUtil.of("keys", Arrays.asList(keys));
    }

    private static SurveyLogicRule buildSetValueRule(String questionKey, String targetKey, Object value) {
        return new SurveyLogicRule().setId("l_1").setAction("set_value").setMatch("all").setTargetQuestionKey(targetKey)
                .setSetValue(value).setConditions(Collections.singletonList(
                        new SurveyLogicCondition().setQuestionKey(questionKey).setOp("gt").setValue(1)));
    }

    /**
     * 断言以第 1 题为条件的赋值规则的检查结果
     *
     * @param message 错误提示中包含的内容，为空时没有错误
     */
    private static void assertSetValueError(String message, String targetKey, Object value, SurveyQuestion... questions) {
        SurveyDO survey = buildSurvey(questions);
        survey.getContent().setLogicRules(Collections.singletonList(buildSetValueRule("q_1", targetKey, value)));
        List<String> messages = filterList(convertList(checkAll(survey), SurveyCheckItem::getMessage), item -> item.contains("条逻辑"));
        if (message == null) {
            assertTrue(messages.isEmpty(), messages::toString);
            return;
        }
        assertEquals(1, messages.size(), messages::toString);
        assertTrue(messages.get(0).contains(message), messages.get(0));
    }

    private static List<SurveyCheckItem> checkAll(SurveyDO survey) {
        return SurveyPublishCheckUtils.check(survey, null, Collections.emptySet(), Collections.emptySet(),
                Collections.emptyList(), text -> Collections.emptyList(), question -> null);
    }

    /**
     * 执行发布检查，只返回内容结构的检查结果
     */
    private static List<SurveyCheckItem> checkStructure(SurveyDO survey) {
        List<SurveyCheckItem> items = SurveyPublishCheckUtils.check(survey, null, Collections.emptySet(),
                Collections.emptySet(), Collections.emptyList(), text -> Collections.emptyList(), question -> null);
        return filterList(items, item -> "E01".equals(item.getCode()));
    }

    private static SurveyQuestion buildDictQuestion(String key) {
        return buildQuestion("radio").setKey(key).setOptionSource("dict").setOptionDictType("infra_boolean_string");
    }

    private static List<SurveyCheckItem> checkOptionSource(Set<String> optionQuotaQuestionKeys, SurveyQuestion... questions) {
        return checkOptionSource(optionQuotaQuestionKeys, buildSurvey(questions));
    }

    /**
     * 执行发布检查；动态选项为空时视为不可用
     */
    private static List<SurveyCheckItem> checkOptionSource(Set<String> optionQuotaQuestionKeys, SurveyDO survey) {
        return SurveyPublishCheckUtils.check(survey, null, Collections.emptySet(), optionQuotaQuestionKeys,
                Collections.emptyList(), text -> Collections.emptyList(),
                question -> "dict".equals(question.getOptionSource()) && question.getOptionDictType() != null
                        && question.getOptions() == null ? "绑定的系统字典不存在或无可用项" : null);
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
                Collections.emptySet(), Collections.emptyList(), text -> filterList(SENSITIVE_WORDS, text::contains),
                question -> null);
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
