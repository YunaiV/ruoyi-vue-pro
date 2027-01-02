package cn.iocoder.yudao.module.survey.framework.engine.core.answer;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyEvaluateResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.survey.framework.engine.core.SurveyEngineTestUtils.newMap;
import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.asMap;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyAnswerEngine} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyAnswerEngineTest {

    /**
     * 评分、NPS 的低分开启追问；q3 在评分不高于 2 时显示，f1 引用两题的分值
     */
    private static final String SCHEMA = "{\"questions\":["
            + "{\"key\":\"q1\",\"type\":\"rate\",\"title\":\"评分\",\"props\":{\"max\":5,\"scoreConfigs\":{"
            + "\"1\":{\"explain\":\"非常不满意\",\"showInput\":true,\"required\":true},\"5\":{\"explain\":\"非常满意\"}}}},"
            + "{\"key\":\"q2\",\"type\":\"nps\",\"title\":\"推荐\",\"props\":{\"min\":0,\"max\":5,\"scoreConfigs\":{"
            + "\"0\":{\"showInput\":true}}}},"
            + "{\"key\":\"q3\",\"type\":\"input_text\",\"title\":\"建议\"},"
            + "{\"key\":\"f1\",\"type\":\"formula\",\"title\":\"合计\",\"props\":{\"expression\":\"{q1}*10+{q2}\"}}],"
            + "\"logicRules\":[{\"id\":\"l1\",\"action\":\"show\",\"targets\":[\"q3\"],\"match\":\"all\","
            + "\"conditions\":[{\"questionKey\":\"q1\",\"op\":\"lte\",\"value\":2}]}],"
            + "\"evaluation\":{\"enabled\":true,\"items\":["
            + "{\"questionKey\":\"q1\",\"mode\":\"NUMBER_VALUE\",\"factor\":2},"
            + "{\"questionKey\":\"q2\",\"mode\":\"ALL_CORRECT\",\"correctKeys\":[\"0\"],\"fullScore\":10}],"
            + "\"dimensions\":[],\"levels\":[]}}";

    private final SurveySchema schema = SurveySchemaUtils.parse(SCHEMA);

    @Test
    public void testClean_scoreReason() {
        // 调用，并断言：分值规范化，补充说明裁剪空白；0 分的 NPS 有效
        Map<String, Object> cleaned = clean(newMap("q1", newMap("value", "1.0", "reason", " 座位偏少\n"),
                "q2", newMap("value", 0, "reason", "不方便")));
        assertEquals(newMap("value", new BigDecimal("1"), "reason", "座位偏少"), cleaned.get("q1"));
        assertEquals(newMap("value", new BigDecimal("0"), "reason", "不方便"), cleaned.get("q2"));
        // 断言：可重复执行
        assertEquals(cleaned, clean(cleaned));

        // 调用，并断言：没有补充说明，或该分值未开启追问时为纯数值
        cleaned = clean(newMap("q1", newMap("value", 1, "reason", " "), "q2", newMap("value", 3, "reason", "多余")));
        assertEquals(new BigDecimal("1"), cleaned.get("q1"));
        assertEquals(new BigDecimal("3"), cleaned.get("q2"));

        // 调用，并断言：历史的纯数值答案保持不变
        assertEquals(new BigDecimal("4"), clean(newMap("q1", 4)).get("q1"));

        // 调用，并断言：0 星等同未评，没有分值时不保留补充说明
        cleaned = clean(newMap("q1", newMap("value", 0, "reason", "说明"), "q2", newMap("reason", "说明")));
        assertFalse(cleaned.containsKey("q1"));
        assertFalse(cleaned.containsKey("q2"));
    }

    @Test
    public void testDynamicOption() {
        // 准备参数：字典与外部接口的选项 Key 不受静态选项的格式限制
        SurveySchema dynamicSchema = SurveySchemaUtils.parse("{\"questions\":["
                + "{\"key\":\"q1\",\"type\":\"radio\",\"title\":\"字典\",\"optionSource\":\"dict\",\"optionDictType\":\"t\","
                + "\"options\":[{\"key\":\"0\",\"label\":\"否\"},{\"key\":\"1\",\"label\":\"是\"}]},"
                + "{\"key\":\"q2\",\"type\":\"select_checkbox\",\"title\":\"接口\",\"optionSource\":\"http\","
                + "\"options\":[{\"key\":\"dept-a\",\"label\":\"A\"},{\"key\":\"中文\",\"label\":\"B\"},{\"key\":\"101\",\"label\":\"C\"}]}]}");
        Map<String, Object> answers = newMap("q1", newMap("keys", Collections.singletonList("0")),
                "q2", newMap("keys", Arrays.asList("dept-a", "中文", "101")));
        SurveyEvaluateResult result = SurveyLogicEngine.evaluate(dynamicSchema, answers);

        // 调用，并断言：校验通过，清洗后保持不变；数字形式的 Key 也能匹配
        assertTrue(SurveyAnswerEngine.validate(dynamicSchema, result, answers).isEmpty());
        assertEquals(answers, SurveyAnswerEngine.clean(dynamicSchema, result, answers));
        assertTrue(SurveyAnswerEngine.validate(dynamicSchema, result,
                newMap("q1", newMap("keys", Collections.singletonList(1)))).isEmpty());

        // 调用，并断言：提交已停用的选项时明确报错
        Map<String, Object> removedAnswers = newMap("q1", newMap("keys", Collections.singletonList("9")));
        List<SurveyAnswerError> errors = SurveyAnswerEngine.validate(dynamicSchema,
                SurveyLogicEngine.evaluate(dynamicSchema, removedAnswers), removedAnswers);
        assertEquals(1, errors.size());
        assertEquals("OPTION", errors.get(0).getCode());

        // 调用，并断言：历史答案归一化时保留已无定义的选项；静态选项仍然剔除
        SurveyQuestion question = dynamicSchema.getQuestions().get(0);
        assertEquals(removedAnswers.get("q1"), SurveyAnswerNormalizer.normalize(question, removedAnswers.get("q1")));
        assertNull(SurveyAnswerNormalizer.normalize(question.setOptionSource(null), removedAnswers.get("q1")));
    }

    @Test
    public void testFillOptionLabels() {
        // 准备参数：q1 绑定字典，文案为富文本，选项 9 已删除且没有文案；q2 为静态选项；前端伪造了文案
        SurveySchema dynamicSchema = SurveySchemaUtils.parse("{\"questions\":["
                + "{\"key\":\"q1\",\"type\":\"checkbox\",\"title\":\"字典\",\"optionSource\":\"dict\",\"optionDictType\":\"t\","
                + "\"options\":[{\"key\":\"0\",\"label\":\"<b>否</b>\"},{\"key\":\"1\",\"label\":\"是\"},{\"key\":\"9\",\"label\":\"9\"}]},"
                + "{\"key\":\"q2\",\"type\":\"radio\",\"title\":\"静态\",\"options\":[{\"key\":\"a\",\"label\":\"甲\"}]}]}");
        dynamicSchema.getQuestions().get(0).getOptions().get(2).setRemoved(true);
        Map<String, Object> answers = newMap("q1", newMap("keys", Arrays.asList("0", "1", "9"), "labels", newMap("0", "伪造")),
                "q2", newMap("keys", Collections.singletonList("a")));

        // 调用：首次提交
        SurveyAnswerEngine.fillOptionLabels(dynamicSchema, answers, Collections.emptyMap());
        // 断言：以选项的纯文本为准，已删除且没有文案的不保存；静态选项不保存
        assertEquals(newMap("0", "否", "1", "是"), asMap(answers.get("q1")).get("labels"));
        assertFalse(asMap(answers.get("q2")).containsKey("labels"));

        // 准备参数：修改答案时，选项 1 已改名，选项 0 取消选择
        dynamicSchema.getQuestions().get(0).getOptions().get(1).setLabel("是（新）");
        Map<String, Object> newAnswers = newMap("q1", newMap("keys", Arrays.asList("1", "9")));

        // 调用
        SurveyAnswerEngine.fillOptionLabels(dynamicSchema, newAnswers, answers);
        // 断言：仍选中的沿用提交时的文案
        assertEquals(newMap("1", "是"), asMap(newAnswers.get("q1")).get("labels"));
    }

    @Test
    public void testNormalize_optionLabels() {
        // 准备参数
        SurveyQuestion question = new SurveyQuestion().setKey("q1").setType("checkbox").setOptionSource("dict");
        Map<String, Object> answer = newMap("keys", Collections.singletonList("1"), "labels", newMap("1", "是", "2", "未选中"));

        // 调用，并断言：动态选项题只保留选中项的文案，静态选项题不保留
        assertEquals(newMap("keys", Collections.singletonList("1"), "labels", newMap("1", "是")),
                SurveyAnswerNormalizer.normalize(question, answer));
        question.setOptionSource(null).setOptions(Collections.singletonList(new SurveyOption().setKey("1").setLabel("是")));
        assertEquals(newMap("keys", Collections.singletonList("1")), SurveyAnswerNormalizer.normalize(question, answer));
    }

    @Test
    public void testClean_otherText() {
        // 准备参数：补充内容为手机号、邮箱与数字
        SurveySchema otherSchema = SurveySchemaUtils.parse("{\"questions\":["
                + "{\"key\":\"q1\",\"type\":\"radio\",\"title\":\"手机\",\"props\":{\"otherFormat\":\"mobile\"},"
                + "\"options\":[{\"key\":\"o1\",\"label\":\"其他\",\"other\":true}]},"
                + "{\"key\":\"q2\",\"type\":\"checkbox\",\"title\":\"邮箱\",\"props\":{\"otherFormat\":\"email\"},"
                + "\"options\":[{\"key\":\"o2\",\"label\":\"甲\"},{\"key\":\"o3\",\"label\":\"其他\",\"other\":true}]},"
                + "{\"key\":\"q3\",\"type\":\"select_radio\",\"title\":\"不限\","
                + "\"options\":[{\"key\":\"o4\",\"label\":\"其他\",\"other\":true}]}]}");
        Map<String, Object> answers = newMap(
                "q1", newMap("keys", Collections.singletonList("o1"), "texts", newMap("o1", " 138-0013-8000 ")),
                "q2", newMap("keys", Arrays.asList("o2", "o3"), "texts", newMap("o2", "多余", "o3", " Demo@Example.com ")),
                "q3", newMap("keys", Collections.singletonList("o4"), "texts", newMap("o4", " 原样 ")));

        // 调用
        Map<String, Object> cleaned = SurveyAnswerEngine.clean(otherSchema,
                SurveyLogicEngine.evaluate(otherSchema, answers), answers);
        // 断言：按格式统一写法，没有设置格式时保持原样
        assertEquals(newMap("keys", Collections.singletonList("o1"), "texts", newMap("o1", "13800138000")), cleaned.get("q1"));
        assertEquals(newMap("keys", Arrays.asList("o2", "o3"), "texts", newMap("o3", "demo@example.com")), cleaned.get("q2"));
        assertEquals(answers.get("q3"), cleaned.get("q3"));
    }

    @Test
    public void testClean_blankText() {
        // 准备参数：填空项为手机号、邮箱、不限与数字；q2 在邮箱等于指定值时显示，比较值为大写
        SurveySchema blankSchema = SurveySchemaUtils.parse("{\"questions\":["
                + "{\"key\":\"q1\",\"type\":\"multi_blank\",\"title\":\"信息\",\"blanks\":["
                + "{\"key\":\"b1\",\"label\":\"手机\",\"format\":\"mobile\"},{\"key\":\"b2\",\"label\":\"邮箱\",\"format\":\"email\"},"
                + "{\"key\":\"b3\",\"label\":\"备注\"},{\"key\":\"b4\",\"label\":\"人数\",\"type\":\"number\",\"format\":\"mobile\"}]},"
                + "{\"key\":\"q2\",\"type\":\"input_text\",\"title\":\"说明\"}],"
                + "\"logicRules\":[{\"id\":\"l1\",\"action\":\"show\",\"targets\":[\"q2\"],\"match\":\"all\","
                + "\"conditions\":[{\"questionKey\":\"q1\",\"colKey\":\"b2\",\"op\":\"eq\",\"value\":\"Demo@Example.com\"}]}]}");
        Map<String, Object> answers = newMap("q1", newMap("b1", " 138-0013-8000 ", "b2", " Demo@Example.com ",
                "b3", " 原样 ", "b4", "3.0"), "q2", "可见");

        // 调用
        SurveyEvaluateResult result = SurveyLogicEngine.evaluate(blankSchema, answers);
        Map<String, Object> cleaned = SurveyAnswerEngine.clean(blankSchema, result, answers);
        // 断言：按格式统一写法，没有设置格式时保持原样，数字不受格式影响
        assertEquals(newMap("b1", "13800138000", "b2", "demo@example.com", "b3", " 原样 ", "b4", new BigDecimal("3")),
                cleaned.get("q1"));
        // 断言：条件的比较值使用相同写法
        assertEquals("可见", cleaned.get("q2"));
        // 断言：校验通过，且可重复执行
        assertTrue(SurveyAnswerEngine.validate(blankSchema, result, answers).isEmpty());
        assertEquals(cleaned, SurveyAnswerEngine.clean(blankSchema,
                SurveyLogicEngine.evaluate(blankSchema, cleaned), cleaned));
    }

    @Test
    public void testRemoveInvalidAnswers_otherText() {
        // 准备参数：补充内容必填，且为邮箱
        SurveySchema otherSchema = SurveySchemaUtils.parse("{\"questions\":[{\"key\":\"q1\",\"type\":\"radio\",\"title\":\"来源\","
                + "\"props\":{\"otherRequired\":true,\"otherFormat\":\"email\"},"
                + "\"options\":[{\"key\":\"o1\",\"label\":\"其他\",\"other\":true}]}]}");
        Map<String, Object> answers = newMap("q1", newMap("keys", Collections.singletonList("o1")));

        // 调用，并断言：限时结束后自动提交时，保留已选中的选项；格式不正确时剔除
        assertEquals(answers, SurveyAnswerEngine.removeInvalidAnswers(otherSchema, answers));
        assertTrue(SurveyAnswerEngine.removeInvalidAnswers(otherSchema, newMap("q1",
                newMap("keys", Collections.singletonList("o1"), "texts", newMap("o1", "demo@")))).isEmpty());
    }

    @Test
    public void testRemoveInvalidAnswers() {
        // 准备参数：q1 未答时才显示 q2；q3 的两行均必填
        SurveySchema invalidSchema = SurveySchemaUtils.parse("{\"questions\":["
                + "{\"key\":\"q1\",\"type\":\"input_number\",\"title\":\"数量\",\"required\":true,\"props\":{\"max\":5}},"
                + "{\"key\":\"q2\",\"type\":\"input_email\",\"title\":\"邮箱\"},"
                + "{\"key\":\"q3\",\"type\":\"matrix_radio\",\"title\":\"矩阵\",\"required\":true,"
                + "\"rows\":[{\"key\":\"r1\",\"label\":\"甲\"},{\"key\":\"r2\",\"label\":\"乙\"}],"
                + "\"cols\":[{\"key\":\"c1\",\"label\":\"好\"}]}],"
                + "\"logicRules\":[{\"id\":\"l1\",\"action\":\"show\",\"targets\":[\"q2\"],\"match\":\"all\","
                + "\"conditions\":[{\"questionKey\":\"q1\",\"op\":\"not_answered\"}]}]}");

        // 调用，并断言：剔除 q1 后 q2 才显示，其格式同样不正确，一并剔除；q3 保留已填的行
        assertEquals(newMap("q3", newMap("r1", "c1")), SurveyAnswerEngine.removeInvalidAnswers(invalidSchema,
                newMap("q1", 9, "q2", "abc", "q3", newMap("r1", "c1"))));

        // 调用，并断言：合法的答案保持不变
        Map<String, Object> answers = newMap("q1", 5, "q3", newMap("r1", "c1", "r2", "c1"));
        assertEquals(answers, SurveyAnswerEngine.removeInvalidAnswers(invalidSchema, answers));
    }

    @Test
    public void testValidate_scoreReason() {
        // 调用，并断言：必填的补充说明缺失
        List<SurveyAnswerError> errors = validate(newMap("q1", 1, "q2", 0));
        assertEquals(1, errors.size());
        assertEquals("REQUIRED", errors.get(0).getCode());
        assertEquals("第 1 题「评分」请填写补充说明", errors.get(0).getMessage());

        // 调用，并断言：按码点计算字数，上限 500
        String reason = StrUtil.repeat("😀", 500);
        assertTrue(validate(newMap("q1", newMap("value", 1, "reason", " " + reason + " "))).isEmpty());
        errors = validate(newMap("q1", newMap("value", 1, "reason", reason + "长")));
        assertEquals(1, errors.size());
        assertEquals("LENGTH", errors.get(0).getCode());
        assertEquals("第 1 题「评分」补充说明最多输入 500 个字", errors.get(0).getMessage());

        // 调用，并断言：未开启追问的分值，忽略多余的内容
        assertTrue(validate(newMap("q1", newMap("value", 5, "reason", reason + reason))).isEmpty());
    }

    @Test
    public void testScoreReason_logicFormulaAndScore() {
        // 准备参数：同样的分值，分别带与不带补充说明
        Map<String, Object> answers = newMap("q1", newMap("value", 1, "reason", "座位偏少"),
                "q2", newMap("value", 0, "reason", "不方便"));
        Map<String, Object> plainAnswers = newMap("q1", 1, "q2", 0);

        // 调用，并断言：条件、公式与计分只使用分值
        for (Map<String, Object> item : Arrays.asList(answers, plainAnswers)) {
            SurveyEvaluateResult result = SurveyLogicEngine.evaluate(schema, item);
            assertTrue(result.getVisibleKeys().contains("q3"));
            assertEquals(new BigDecimal("10"), clean(item).get("f1"));
            assertEquals(0, new BigDecimal("12").compareTo(SurveyScoreEngine.score(schema, result, item).getTotal()));
        }
        assertFalse(SurveyLogicEngine.evaluate(schema, newMap("q1", 3)).getVisibleKeys().contains("q3"));
    }

    @Test
    public void testScoreReason_project() {
        // 调用
        List<SurveyItem> items = SurveyItemProjector.project(schema,
                clean(newMap("q1", newMap("value", 1, "reason", "座位偏少"), "q2", 4)));
        // 断言：只投影分值，不含补充说明
        assertEquals(Arrays.asList("q1", "q2", "f1"), convertList(items, SurveyItem::getQuestionKey));
        assertEquals(Arrays.asList("1", "4", "14"), convertList(items, SurveyItem::getValue));
        assertEquals(0, BigDecimal.ONE.compareTo(items.get(0).getNumberValue()));
    }

    @Test
    public void testGetAnswerKeys_score() {
        // 准备参数
        SurveyQuestion question = new SurveyQuestion().setKey("q1").setType("nps");

        // 调用，并断言
        assertEquals(Collections.singletonList("1"),
                SurveyAnswerEngine.getAnswerKeys(question, newMap("value", new BigDecimal("1"), "reason", "说明")));
        assertEquals(Collections.singletonList("1"), SurveyAnswerEngine.getAnswerKeys(question, new BigDecimal("1")));
        assertTrue(SurveyAnswerEngine.getAnswerKeys(question, null).isEmpty());
    }

    @Test
    public void testColor() {
        // 准备参数
        SurveyQuestion question = new SurveyQuestion().setKey("q1").setType("color").setTitle("颜色").setRequired(true);

        // 调用，并断言：去首尾空白并转大写，3 位缩写补齐为 6 位
        assertEquals("#FF0000", clean(question, " #ff0000 ").get("q1"));
        assertEquals("#FF00AA", clean(question, "#f0a").get("q1"));
        assertTrue(validate(question, "#f0a").isEmpty());

        // 调用，并断言：格式不正确
        for (String value : Arrays.asList("red", "FF0000", "#FF00", "#GG0000", "#FF0000FF", "rgb(255, 0, 0)")) {
            List<SurveyAnswerError> errors = validate(question, value);
            assertEquals(1, errors.size(), value);
            assertEquals("FORMAT", errors.get(0).getCode(), value);
        }

        // 调用，并断言：没有作答
        assertEquals("REQUIRED", validate(question, " ").get(0).getCode());
    }

    @Test
    public void testColor_defaultValue() {
        // 准备参数
        SurveyQuestion question = new SurveyQuestion().setKey("q1").setType("color").setTitle("颜色");

        // 调用，并断言：未设置与格式正确
        assertTrue(SurveyAnswerEngine.validateDefaultValue(question).isEmpty());
        assertTrue(SurveyAnswerEngine.validateDefaultValue(
                question.setProps(newMap("defaultValue", "#FF0000"))).isEmpty());

        // 调用，并断言：格式不正确
        List<SurveyAnswerError> errors = SurveyAnswerEngine.validateDefaultValue(
                question.setProps(newMap("defaultValue", "red")));
        assertEquals(1, errors.size());
        assertEquals("FORMAT", errors.get(0).getCode());
    }

    @Test
    public void testImageHotspot_radio() {
        // 准备参数：没有设置 multiple 时为单选
        SurveyQuestion question = buildHotspot(newMap("image", "https://www.iocoder.cn/map.png"));

        // 调用，并断言：单选保留最先选中的一项；无效热区被剔除，不保存补充内容
        assertEquals(newMap("keys", Collections.singletonList("b")),
                clean(question, newMap("keys", Arrays.asList("b", "a"))).get("q1"));
        assertEquals(newMap("keys", Collections.singletonList("a")),
                clean(question, newMap("keys", Arrays.asList("z", "a"), "texts", newMap("a", "补充"))).get("q1"));
        assertNull(clean(question, newMap("keys", Collections.singletonList("z"))).get("q1"));

        // 调用，并断言：只能选择 1 项
        assertTrue(validate(question, newMap("keys", Collections.singletonList("a"))).isEmpty());
        assertEquals("COUNT", validate(question, newMap("keys", Arrays.asList("a", "b"))).get(0).getCode());
        assertEquals("OPTION", validate(question, newMap("keys", Collections.singletonList("z"))).get(0).getCode());
    }

    @Test
    public void testImageHotspot_checkbox() {
        // 准备参数
        SurveyQuestion question = buildHotspot(newMap("multiple", true, "minSelect", 2, "maxSelect", 2));

        // 调用，并断言：按热区的顺序保存
        Map<String, Object> answers = clean(question, newMap("keys", Arrays.asList("c", "a")));
        assertEquals(newMap("keys", Arrays.asList("a", "c")), answers.get("q1"));

        // 调用，并断言：检查选择数
        assertTrue(validate(question, newMap("keys", Arrays.asList("c", "a"))).isEmpty());
        assertEquals("COUNT", validate(question, newMap("keys", Collections.singletonList("a"))).get(0).getCode());
        assertEquals("COUNT", validate(question, newMap("keys", Arrays.asList("a", "b", "c"))).get(0).getCode());

        // 调用，并断言：每个选中的热区投影为一行
        List<SurveyItem> items = SurveyItemProjector.project(
                new SurveySchema().setQuestions(Collections.singletonList(question)), answers);
        assertEquals(Arrays.asList("a", "c"), convertList(items, SurveyItem::getValue));
    }

    @Test
    public void testInputText_scanEnabled() {
        // 准备参数
        SurveyQuestion question = new SurveyQuestion().setKey("q1").setType("input_text").setTitle("条码")
                .setProps(newMap("scanEnabled", true, "maxLength", 13));

        // 调用，并断言：识别结果按单行文本保存与校验
        assertEquals("6901234567892", clean(question, "6901234567892").get("q1"));
        assertTrue(validate(question, "6901234567892").isEmpty());
        assertEquals("LENGTH", validate(question, "https://www.iocoder.cn").get(0).getCode());
    }

    private static SurveyQuestion buildHotspot(Map<String, Object> props) {
        return new SurveyQuestion().setKey("q1").setType("image_hotspot").setTitle("热点").setProps(props)
                .setOptions(convertList(Arrays.asList("a", "b", "c"), key -> new SurveyOption().setKey(key).setLabel(key)
                        .setX(0D).setY(0D).setW(10D).setH(10D)));
    }

    private static Map<String, Object> clean(SurveyQuestion question, Object answer) {
        SurveySchema schema = new SurveySchema().setQuestions(Collections.singletonList(question));
        Map<String, Object> answers = newMap(question.getKey(), answer);
        return SurveyAnswerEngine.clean(schema, SurveyLogicEngine.evaluate(schema, answers), answers);
    }

    private static List<SurveyAnswerError> validate(SurveyQuestion question, Object answer) {
        SurveySchema schema = new SurveySchema().setQuestions(Collections.singletonList(question));
        Map<String, Object> answers = newMap(question.getKey(), answer);
        return SurveyAnswerEngine.validate(schema, SurveyLogicEngine.evaluate(schema, answers), answers);
    }

    private Map<String, Object> clean(Map<String, Object> answers) {
        return SurveyAnswerEngine.clean(schema, SurveyLogicEngine.evaluate(schema, answers), answers);
    }

    private List<SurveyAnswerError> validate(Map<String, Object> answers) {
        return SurveyAnswerEngine.validate(schema, SurveyLogicEngine.evaluate(schema, answers), answers);
    }

}
