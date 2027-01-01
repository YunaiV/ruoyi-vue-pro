package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerFilterLogicEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerFilterReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.map;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.ANSWER_FILTER_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyAnswerUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyAnswerUtilsTest {

    @Test
    public void testFormat_score() {
        for (String type : Arrays.asList("rate", "nps")) {
            // 准备参数
            SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType(type);

            // 调用，并断言：有补充说明时一并展示
            assertEquals("1 分（座位偏少）", SurveyAnswerUtils.format(question,
                    map("value", new BigDecimal("1"), "reason", "座位偏少")));
            // 调用，并断言：没有补充说明时只有分值
            assertEquals("4", SurveyAnswerUtils.format(question, new BigDecimal("4")));
            assertEquals("4", SurveyAnswerUtils.format(question, map("value", 4)));
            assertEquals("", SurveyAnswerUtils.format(question, null));
        }
    }

    @Test
    public void testFormat_subformScore() {
        // 准备参数
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType("subform").setChildren(
                Collections.singletonList(new SurveyQuestion().setKey("s1").setType("rate").setTitle("评分")));

        // 调用，并断言
        assertEquals("1 分（座位偏少）", SurveyAnswerUtils.formatColumn(question,
                Collections.singletonList(map("s1", map("value", 1, "reason", "座位偏少"))), "s1"));
    }

    @Test
    public void testFormat_organizationSelect() {
        for (String type : Arrays.asList("user_select", "dept_select")) {
            // 准备参数
            SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType(type);

            // 调用，并断言：展示快照中的名称，没有名称时展示编号
            assertEquals("张三，李四", SurveyAnswerUtils.format(question,
                    map("ids", Arrays.asList(1, 2), "names", Arrays.asList("张三", "李四"))));
            assertEquals("张三，2", SurveyAnswerUtils.format(question,
                    map("ids", Arrays.asList(1, 2), "names", Arrays.asList("张三", ""))));
            assertEquals("", SurveyAnswerUtils.format(question, null));
        }
    }

    @Test
    public void testMatchFilters_organizationSelect() {
        // 准备参数
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType("user_select").setProps(map("multiple", true));
        Object answer = map("ids", Arrays.asList(1, 2), "names", Arrays.asList("张三", "李四"));

        // 调用，并断言：按编号筛选
        assertTrue(matchFilter(question, answer, null, "eq", "2", null));
        assertFalse(matchFilter(question, answer, null, "eq", "3", null));
        assertFalse(matchFilter(question, answer, null, "ne", "2", null));
        assertTrue(matchFilter(question, answer, null, "not_null", null, null));
        assertTrue(matchFilter(question, null, null, "is_null", null, null));
    }

    @Test
    public void testMatchFilters_randomNumber() {
        // 准备参数
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType("random_number");

        // 调用，并断言：按文本筛选
        assertEquals("BM-20261231-482910", SurveyAnswerUtils.format(question, "BM-20261231-482910"));
        assertTrue(matchFilter(question, "BM-20261231-482910", null, "eq", "BM-20261231-482910", null));
        assertTrue(matchFilter(question, "BM-20261231-482910", null, "like", "482910", null));
        assertFalse(matchFilter(question, "BM-20261231-482910", null, "like", "482911", null));
    }

    @Test
    public void testMatchFilters_color() {
        // 准备参数
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType("color");

        // 调用，并断言：筛选值统一为大写
        assertEquals("#FF0000", SurveyAnswerUtils.format(question, "#FF0000"));
        assertTrue(matchFilter(question, "#FF0000", null, "eq", "#ff0000", null));
        assertTrue(matchFilter(question, "#FF0000", null, "eq", "#f00", null));
        assertTrue(matchFilter(question, "#FF0000", null, "like", "ff00", null));
        assertFalse(matchFilter(question, "#FF0000", null, "eq", "#00FF00", null));
    }

    @Test
    public void testMatchFilters_imageHotspot() {
        // 准备参数
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType("image_hotspot")
                .setProps(map("multiple", true)).setOptions(Arrays.asList(
                        new SurveyOption().setKey("a").setLabel("大厅"), new SurveyOption().setKey("b").setLabel("走廊")));

        // 调用，并断言：展示热区名称，按热区筛选
        assertEquals("大厅，走廊", SurveyAnswerUtils.format(question, map("keys", Arrays.asList("a", "b"))));
        assertTrue(matchFilter(question, map("keys", Arrays.asList("a", "b")), null, "eq", "b", null));
        assertFalse(matchFilter(question, map("keys", Collections.singletonList("a")), null, "eq", "b", null));
    }

    @Test
    public void testIsSameShape_colorAndHotspot() {
        // 准备参数
        SurveyQuestion color = new SurveyQuestion().setKey("q_1").setType("color");
        SurveyQuestion hotspot = new SurveyQuestion().setKey("q_1").setType("image_hotspot");

        // 调用，并断言：颜色不与文本互换，热点与选择题形态相同
        assertTrue(SurveyAnswerUtils.isSameShape(color, color));
        assertFalse(SurveyAnswerUtils.isSameShape(color, new SurveyQuestion().setKey("q_1").setType("input_text")));
        assertTrue(SurveyAnswerUtils.isSameShape(hotspot, new SurveyQuestion().setKey("q_1").setType("radio")));
        assertFalse(SurveyAnswerUtils.isSameShape(hotspot, color));
    }

    @Test
    public void testMatchFilters_time() {
        // 准备参数
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType("time");

        // 调用，并断言：时间区间含两端
        assertTrue(matchFilter(question, "10:00", null, "between", "09:00", "10:00"));
        assertTrue(matchFilter(question, "09:00", null, "between", "09:00", "10:00"));
        assertFalse(matchFilter(question, "10:01", null, "between", "09:00", "10:00"));
        assertFalse(matchFilter(question, null, null, "between", "09:00", "10:00"));

        // 调用，并断言异常：起止倒置、不是时间、日期与时间混用
        for (String value2 : Arrays.asList("08:59", "abc", "2026-01-10")) {
            ServiceException exception = assertThrows(ServiceException.class,
                    () -> matchFilter(question, "10:00", null, "between", "09:00", value2));
            assertEquals(ANSWER_FILTER_INVALID.getCode(), exception.getCode());
        }
    }

    @Test
    public void testMatchFilters_dateGranularity() {
        // 准备参数
        SurveyQuestion month = new SurveyQuestion().setKey("q_1").setType("date").setProps(map("granularity", "month"));
        SurveyQuestion datetime = new SurveyQuestion().setKey("q_1").setType("date").setProps(map("granularity", "datetime"));

        // 调用，并断言：按填写粒度比较，区间含两端
        assertTrue(matchFilter(month, "2026-03", null, "between", "2026-01", "2026-03"));
        assertFalse(matchFilter(month, "2026-04", null, "between", "2026-01", "2026-03"));
        assertTrue(matchFilter(datetime, "2026-01-31 09:30:00", null, "between", "2026-01-31 00:00:00", "2026-01-31 09:30:00"));

        // 调用，并断言异常：起止值的粒度不同
        ServiceException exception = assertThrows(ServiceException.class,
                () -> matchFilter(month, "2026-03", null, "between", "2026-01", "2026-03-31"));
        // 断言
        assertEquals(ANSWER_FILTER_INVALID.getCode(), exception.getCode());
    }

    @Test
    public void testMatchFilters_longText() {
        // 准备参数：第一空是超长文本，第二空没有填写
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType("multi_blank").setBlanks(Arrays.asList(
                new SurveyAxis().setKey("b1").setLabel("优点"), new SurveyAxis().setKey("b2").setLabel("缺点")));
        Object answer = map("b1", StrUtil.repeat("好", 129));

        // 调用，并断言：超长文本算已作答，且只影响所在的空
        assertFalse(matchFilter(question, answer, "b1", "is_null", null, null));
        assertTrue(matchFilter(question, answer, "b1", "not_null", null, null));
        assertTrue(matchFilter(question, answer, "b2", "is_null", null, null));
        assertFalse(matchFilter(question, answer, "b2", "not_null", null, null));
        assertTrue(matchFilter(question, answer, null, "not_null", null, null));

        // 调用，并断言：没有原文，一定不等于，无法确认不包含
        assertTrue(matchFilter(question, answer, "b1", "ne", "好", null));
        assertFalse(matchFilter(question, answer, "b1", "eq", "1", null));
        assertFalse(matchFilter(question, answer, "b1", "like", "1", null));
        assertFalse(matchFilter(question, answer, "b1", "not_like", "差", null));
        assertTrue(matchFilter(question, answer, "b2", "not_like", "差", null));
    }

    @Test
    public void testMatchFilters_logic() {
        // 准备参数：第一个条件满足，第二个条件不满足
        List<SurveyAnswerFilterReqBO> filters = Arrays.asList(
                new SurveyAnswerFilterReqBO().setQuestionKey("q_1").setOperator("eq").setValue("a"),
                new SurveyAnswerFilterReqBO().setQuestionKey("q_2").setOperator("not_null"));
        List<SurveyItem> items = Collections.singletonList(new SurveyItem().setQuestionKey("q_1").setValue("a"));

        // 调用，并断言
        assertFalse(SurveyAnswerUtils.matchFilters(filters, items));
        assertFalse(SurveyAnswerUtils.matchFilters(filters, null, items));
        assertFalse(SurveyAnswerUtils.matchFilters(filters, SurveyAnswerFilterLogicEnum.AND.getLogic(), items));
        assertTrue(SurveyAnswerUtils.matchFilters(filters, SurveyAnswerFilterLogicEnum.OR.getLogic(), items));
    }

    @Test
    public void testIsNotRepeat() {
        // 调用，并断言：支持的题型
        for (String type : Arrays.asList("input_text", "input_mobile", "input_email", "input_id_card", "input_number")) {
            assertTrue(SurveyAnswerUtils.isNotRepeat(new SurveyQuestion().setType(type).setProps(map("notRepeat", true))));
            assertFalse(SurveyAnswerUtils.isNotRepeat(new SurveyQuestion().setType(type).setProps(map("notRepeat", false))));
            assertFalse(SurveyAnswerUtils.isNotRepeat(new SurveyQuestion().setType(type)));
        }

        // 调用，并断言：其它题型残留的设置不生效
        for (String type : Arrays.asList("input_textarea", "radio", "date")) {
            assertFalse(SurveyAnswerUtils.isNotRepeat(new SurveyQuestion().setType(type).setProps(map("notRepeat", true))));
        }
    }

    @Test
    public void testGetNotRepeatValue() {
        // 调用，并断言：数值等价
        assertEquals("100", getNotRepeatValue("input_number", new BigDecimal("1E+2")));
        assertEquals("100", getNotRepeatValue("input_number", "100.00"));
        assertEquals("0", getNotRepeatValue("input_number", new BigDecimal("0.00")));

        // 调用，并断言：文本去首尾空白，区分大小写；邮箱不区分大小写
        assertEquals("Ab c", getNotRepeatValue("input_text", " Ab c "));
        assertEquals("a@b.com", getNotRepeatValue("input_email", " A@B.com "));
        assertEquals("13800138000", getNotRepeatValue("input_mobile", " 138-0013-8000 "));

        // 调用，并断言：没有作答
        assertNull(getNotRepeatValue("input_text", "  "));
        assertNull(getNotRepeatValue("input_number", null));
    }

    private static String getNotRepeatValue(String type, Object answer) {
        return SurveyAnswerUtils.getNotRepeatValue(new SurveyQuestion().setKey("q_1").setType(type), answer);
    }

    /**
     * 解析单个条件，并匹配只有一道题的答卷
     */
    private static boolean matchFilter(SurveyQuestion question, Object answer, String columnKey, String operator,
                                       String value, String value2) {
        String json = JsonUtils.toJsonString(Collections.singletonList(map("questionKey", question.getKey(),
                "columnKey", columnKey, "operator", operator, "value", value, "value2", value2)));
        List<SurveyAnswerFilterReqBO> filters = SurveyAnswerUtils.parseFilters(json,
                Collections.singletonMap(question.getKey(), new SurveyMergedQuestionRespBO().setQuestion(question)));
        return SurveyAnswerUtils.matchFilters(filters, SurveyItemProjector.project(
                new SurveySchema().setQuestions(Collections.singletonList(question)), map(question.getKey(), answer)));
    }

}
