package cn.iocoder.yudao.module.survey.framework.engine.core;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionQuotaTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveyCheckItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveySchemaChecker;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyEvaluateResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.ANSWER_INVALID;
import static cn.iocoder.yudao.module.survey.framework.engine.core.SurveyEngineTestUtils.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 答案校验、内容体检与题型往返测试；同一份 JSON 由前端 engine-cases.test.mjs 运行
 *
 * @author 芋道源码
 */
class SurveyEngineCasesTest {

    private static final JsonNode CASES = readJson(ENGINE_CASES);
    private static final JsonNode GROUPS = CASES.get("groups");
    private static final String FULL_SCHEMA = CASES.get("full").toString();

    @TestFactory
    List<DynamicTest> testValidate_cases() {
        return buildTests(GROUPS.get("validate"), node -> {
            SurveySchema schema = getSchema(node);
            Map<String, Object> answers = getAnswers(node);
            return SurveyAnswerEngine.validate(schema, SurveyLogicEngine.evaluate(schema, answers), answers);
        });
    }

    @TestFactory
    List<DynamicTest> testCheck_cases() {
        return buildTests(GROUPS.get("check"), node -> convertList(SurveySchemaChecker.check(getSchema(node)),
                SurveyEngineCasesTest::buildCheckItem));
    }

    static Map<String, Object> buildCheckItem(SurveyCheckItem item) {
        Map<String, Object> map = newMap("code", item.getCode(), "target", item.getTarget(),
                "message", item.getMessage());
        if (item.getQuestionKey() != null) {
            map.put("questionKey", item.getQuestionKey());
        }
        if (item.getRuleId() != null) {
            map.put("ruleId", item.getRuleId());
        }
        return map;
    }

    @Test
    void testRoundTrip_coversAllTypes() {
        List<String> types = convertList(Arrays.asList(SurveyQuestionTypeEnum.values()), SurveyQuestionTypeEnum::getType);
        List<String> caseTypes = new ArrayList<>();
        GROUPS.get("types").forEach(node -> caseTypes.add(node.get("type").asText()));
        assertEquals(44, types.size());
        assertEquals(types, caseTypes);
    }

    @TestFactory
    List<DynamicTest> testRoundTrip_questionTypes() {
        List<DynamicTest> tests = new ArrayList<>();
        for (JsonNode node : GROUPS.get("types")) {
            tests.add(DynamicTest.dynamicTest(node.get("type").asText(), () -> assertQuestionType(node)));
        }
        return tests;
    }

    private static void assertQuestionType(JsonNode node) {
        // 准备参数
        ObjectNode source = (ObjectNode) JsonUtils.parseTree(SurveySchemaUtils.toJson(SurveySchemaUtils.parse("")));
        source.set("questions", node.get("questions"));
        SurveySchema schema = SurveySchemaUtils.parse(source.toString());
        Map<String, Object> answers = getAnswers(node);
        SurveyEvaluateResult result = SurveyLogicEngine.evaluate(schema, answers);

        // 断言：序列化往返全等，未知字段不丢失
        assertEquals(source, JsonUtils.parseTree(SurveySchemaUtils.toJson(schema)));
        // 断言：合法答案没有错误，清洗不改变答案且可重复执行
        assertEquals(new ArrayList<>(), SurveyAnswerEngine.validate(schema, result, answers));
        Map<String, Object> cleaned = SurveyAnswerEngine.clean(schema, result, answers);
        assertEquals(node.get("answers"), toTree(cleaned));
        assertEquals(toTree(cleaned), toTree(SurveyAnswerEngine.clean(schema, result, cleaned)));
        // 断言：可答题能生成投影，且不超过理论最大行数
        List<SurveyItem> items = SurveyItemProjector.project(schema, cleaned);
        assertEquals(!SurveySchemaUtils.isAnswerable(node.get("type").asText()), items.isEmpty());
        assertTrue(items.size() <= SurveyItemProjector.maxRowCount(schema));
    }

    @Test
    void testParse_allFieldsRoundTrip() {
        // 调用
        String json = SurveySchemaUtils.toJson(SurveySchemaUtils.parse(FULL_SCHEMA));
        // 断言
        assertEquals(CASES.get("full"), JsonUtils.parseTree(json));
    }

    @Test
    void testParse_blank() {
        // 调用
        SurveySchema schema = SurveySchemaUtils.parse("");
        // 断言
        assertTrue(schema.getQuestions().isEmpty());
        assertTrue(schema.getLogicRules().isEmpty());
        assertEquals(SurveySchemaUtils.createDefaultStyle(), schema.getStyle());
    }

    @Test
    void testCheck_fullSchema() {
        // 调用，并断言
        assertEquals(new ArrayList<>(), SurveySchemaChecker.check(SurveySchemaUtils.parse(FULL_SCHEMA)));
    }

    @Test
    void testStripForPublic_success() {
        // 准备参数
        SurveySchema schema = SurveySchemaUtils.parse(FULL_SCHEMA);

        // 调用
        SurveySchema result = SurveySchemaUtils.stripForPublic(schema);
        // 断言：只去掉测评规则，不修改入参
        assertNull(result.getEvaluation());
        assertEquals(schema.getQuestions(), result.getQuestions());
        assertEquals(CASES.get("full"), JsonUtils.parseTree(SurveySchemaUtils.toJson(schema)));
    }

    @Test
    void testBuildSlot() {
        // 调用，并断言
        assertEquals(new SurveySlot("q1", SurveyOptionQuotaTypeEnum.OPTION.getType(), "o1"),
                SurveySlotKeyUtils.option("q1", "o1"));
        assertEquals(new SurveySlot("q1", SurveyOptionQuotaTypeEnum.MATRIX.getType(), "r1:c1"),
                SurveySlotKeyUtils.matrix("q1", "r1", "c1"));
        assertEquals(new SurveySlot("q1", SurveyOptionQuotaTypeEnum.BOOKING.getType(), "20260725:0900-1000"),
                SurveySlotKeyUtils.booking("q1", "20260725", "0900-1000"));
    }

    @Test
    void testSplitItemKey() {
        // 调用，并断言
        assertArrayEquals(new String[]{"r1", "c1"}, SurveySlotKeyUtils.splitItemKey("r1:c1"));
        assertArrayEquals(new String[]{"20260725", "0900-1000"},
                SurveySlotKeyUtils.splitItemKey("20260725:0900-1000"));

        // 调用，并断言：格式不正确
        for (String itemKey : Arrays.asList("", "o1", "r1:", ":c1", "r1:c1:x")) {
            assertNull(SurveySlotKeyUtils.splitItemKey(itemKey), itemKey);
        }
    }

    @Test
    void testSlotComparator() {
        // 准备参数
        List<SurveySlot> slots = new ArrayList<>(Arrays.asList(SurveySlotKeyUtils.option("q2", "a"),
                SurveySlotKeyUtils.matrix("q1", "r2", "c1"), SurveySlotKeyUtils.option("q1", "o1"),
                SurveySlotKeyUtils.matrix("q1", "r1", "c2")));

        // 调用
        slots.sort(SurveySlotKeyUtils.COMPARATOR);
        // 断言：先按题目 Key，再按名额项 Key 升序，扣减时据此固定加锁顺序
        assertEquals(Arrays.asList("q1/o1", "q1/r1:c2", "q1/r2:c1", "q2/a"),
                convertList(slots, slot -> slot.getQuestionKey() + "/" + slot.getItemKey()));
    }

    @Test
    void testProject_locationWithoutAddress() {
        // 准备参数
        SurveySchema schema = SurveySchemaUtils.parse(
                "{\"questions\":[{\"key\":\"q1\",\"type\":\"location\",\"title\":\"定位\"}],\"logicRules\":[]}");

        for (String addr : Arrays.asList("", "  ")) {
            Map<String, Object> answers = newMap("q1", newMap("lng", 120.15, "lat", 30.28, "addr", addr));
            // 调用
            Map<String, Object> cleaned = SurveyAnswerEngine.clean(schema,
                    SurveyLogicEngine.evaluate(schema, answers), answers);
            List<SurveyItem> items = SurveyItemProjector.project(schema, cleaned);
            // 断言：投影一行空值用于统计已答人数，不含坐标；答案保留坐标
            assertEquals(1, items.size());
            SurveyItem item = items.get(0);
            assertEquals("q1", item.getQuestionKey());
            assertEquals("", item.getRowKey());
            assertEquals("", item.getColKey());
            assertEquals("", item.getValue());
            assertNull(item.getNumValue());
            JsonNode tree = JsonUtils.parseTree(JsonUtils.toJsonString(cleaned));
            assertEquals(120.15, tree.at("/q1/lng").asDouble());
            assertEquals(30.28, tree.at("/q1/lat").asDouble());
        }
    }

    @Test
    void testScore_totalBoundary() {
        // 准备参数
        SurveySchema schema = parseNumberScoreSchema("{}", "0.001");

        // 调用，并断言：HALF_UP 后仍在范围内
        assertEquals(new BigDecimal("99999999.99"), scoreNumber(schema, "99999999994").getTotal());
        assertEquals(new BigDecimal("-99999999.99"), scoreNumber(schema, "-99999999994").getTotal());

        // 调用，并断言异常
        assertScoreOutOfRange(schema, "99999999995");
        assertScoreOutOfRange(schema, "-99999999995");
    }

    @Test
    void testScore_unboundedNumber() {
        // 准备参数：没有上下限，发布时无法预知
        SurveySchema schema = parseNumberScoreSchema("{}", "100");

        // 调用，并断言
        assertEquals(new ArrayList<>(), SurveySchemaChecker.check(schema));

        // 调用，并断言异常
        assertScoreOutOfRange(schema, "1000000");
        assertScoreOutOfRange(schema, "-1000000");
    }

    @Test
    void testCheck_scoreRange() {
        // 调用，并断言：正负两侧越界
        assertEquals(Arrays.asList("总分的理论最高分 100000000 不能大于 99999999.99",
                        "总分的理论最低分 -100000000 不能小于 -99999999.99"),
                getCheckMessages(parseNumberScoreSchema("{\"min\":-1000000,\"max\":1000000}", "100")));

        // 调用，并断言：正负两侧恰好在边界
        assertEquals(new ArrayList<>(),
                getCheckMessages(parseNumberScoreSchema("{\"min\":-999999.9999,\"max\":999999.9999}", "100")));
    }

    @Test
    void testCheck_scoreRangeOptionSum() {
        // 准备参数：最多选择数与互斥选项不影响理论分
        SurveySchema schema = SurveySchemaUtils.parse("{\"questions\":[{\"key\":\"q1\",\"type\":\"checkbox\","
                + "\"title\":\"多选\",\"options\":[{\"key\":\"o1\",\"label\":\"一\"},"
                + "{\"key\":\"o2\",\"label\":\"二\",\"exclusive\":true}],\"props\":{\"maxSelect\":1}}],\"logicRules\":[],"
                + "\"evaluation\":{\"enabled\":true,\"items\":[{\"questionKey\":\"q1\",\"mode\":\"OPTION_SUM\","
                + "\"scores\":{\"o1\":60000000,\"o2\":60000000}}],\"dimensions\":[],\"levels\":[]}}");

        // 调用，并断言
        assertEquals(Arrays.asList("总分的理论最高分 120000000 不能大于 99999999.99"), getCheckMessages(schema));
    }

    @Test
    void testCheck_numberRangeWithoutValue() {
        // 准备参数
        List<String> expected = Arrays.asList("第 1 题的取值范围内没有可填写的数值，请调整范围或小数位数");

        // 调用，并断言：数字题
        for (String props : Arrays.asList("{\"min\":0.1,\"max\":0.9,\"precision\":0}",
                "{\"min\":-0.9,\"max\":-0.1,\"precision\":0}", "{\"min\":0.11,\"max\":0.19,\"precision\":1}",
                "{\"min\":1.00001,\"max\":1.00009}", "{\"min\":1000000000000000}", "{\"max\":-1000000000000000}")) {
            assertEquals(expected, getCheckMessages(parseNumberSchema("input_number", props)), props);
        }

        // 调用，并断言：矩阵数字
        for (String props : Arrays.asList("{\"min\":0.1,\"max\":0.9,\"precision\":0}",
                "{\"min\":-0.9,\"max\":-0.1,\"precision\":0}")) {
            assertEquals(expected, getCheckMessages(parseNumberSchema("matrix_number", props)), props);
        }

        // 调用，并断言：量表按整数取值
        assertEquals(expected, getCheckMessages(parseNumberSchema("scale", "{\"min\":1.2,\"max\":1.8}")));
    }

    @Test
    void testCheck_numberRangeWithValue() {
        // 调用，并断言：数字题
        for (String props : Arrays.asList("{\"min\":0.1,\"max\":1,\"precision\":0}",
                "{\"min\":-1,\"max\":-0.1,\"precision\":0}", "{\"min\":-0.9,\"max\":0.9,\"precision\":0}",
                "{\"min\":0.15,\"max\":0.2,\"precision\":1}", "{\"min\":0.9999,\"max\":0.9999}",
                "{\"min\":0.1,\"precision\":0}", "{\"max\":-0.1,\"precision\":0}")) {
            assertEquals(new ArrayList<>(), getCheckMessages(parseNumberSchema("input_number", props)), props);
        }

        // 调用，并断言：矩阵数字
        assertEquals(new ArrayList<>(), getCheckMessages(
                parseNumberSchema("matrix_number", "{\"min\":0.1,\"max\":1,\"precision\":0}")));

        // 调用，并断言：滑块从最小值起算步长
        assertEquals(new ArrayList<>(), getCheckMessages(
                parseNumberSchema("slider", "{\"min\":0.5,\"max\":0.9,\"step\":1}")));
    }

    @Test
    void testCheck_subformNumberRangeWithoutValue() {
        // 准备参数
        SurveySchema schema = SurveySchemaUtils.parse("{\"questions\":[{\"key\":\"q1\",\"type\":\"subform\","
                + "\"title\":\"明细\",\"children\":[{\"key\":\"n1\",\"type\":\"input_number\",\"title\":\"数量\","
                + "\"required\":true,\"props\":{\"min\":-0.9,\"max\":-0.1,\"precision\":0}}]}],\"logicRules\":[]}");

        // 调用，并断言
        assertEquals(Arrays.asList("第 1 题的取值范围内没有可填写的数值，请调整范围或小数位数"),
                getCheckMessages(schema));
    }

    private static SurveySchema parseNumberSchema(String type, String props) {
        return SurveySchemaUtils.parse("{\"questions\":[{\"key\":\"q1\",\"type\":\"" + type + "\","
                + "\"title\":\"数量\",\"required\":true,\"rows\":[{\"key\":\"r1\",\"label\":\"行\"}],"
                + "\"cols\":[{\"key\":\"c1\",\"label\":\"列\"}],\"props\":" + props + "}],\"logicRules\":[]}");
    }

    private static SurveySchema parseNumberScoreSchema(String props, String factor) {
        return SurveySchemaUtils.parse("{\"questions\":[{\"key\":\"q1\",\"type\":\"input_number\",\"title\":\"数量\","
                + "\"props\":" + props + "}],\"logicRules\":[],\"evaluation\":{\"enabled\":true,\"items\":["
                + "{\"questionKey\":\"q1\",\"mode\":\"NUMBER_VALUE\",\"factor\":" + factor + "}],"
                + "\"dimensions\":[],\"levels\":[]}}");
    }

    private static SurveyScoreResult scoreNumber(SurveySchema schema, String value) {
        Map<String, Object> answers = newMap("q1", new BigDecimal(value));
        return SurveyScoreEngine.score(schema, SurveyLogicEngine.evaluate(schema, answers), answers);
    }

    private static void assertScoreOutOfRange(SurveySchema schema, String value) {
        ServiceException exception = assertThrows(ServiceException.class, () -> scoreNumber(schema, value));
        assertEquals(ANSWER_INVALID.getCode(), exception.getCode());
    }

    private static List<String> getCheckMessages(SurveySchema schema) {
        return convertList(SurveySchemaChecker.check(schema), SurveyCheckItem::getMessage);
    }

}
