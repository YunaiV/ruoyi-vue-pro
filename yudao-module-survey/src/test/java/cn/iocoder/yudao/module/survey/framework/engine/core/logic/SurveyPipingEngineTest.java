package cn.iocoder.yudao.module.survey.framework.engine.core.logic;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static cn.iocoder.yudao.module.survey.framework.engine.core.SurveyEngineTestUtils.newMap;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link SurveyPipingEngine} 的单元测试；用例与前端 piping.test.mjs 保持一致
 *
 * @author 芋道源码
 */
class SurveyPipingEngineTest {

    @Test
    void testRender_textLiteral() {
        // 准备参数：答案、不转义的结果、转义的结果
        String[][] cases = {
                {"List<String>", "List<String>", "List&lt;String&gt;"},
                {"<b>加粗</b>", "<b>加粗</b>", "&lt;b&gt;加粗&lt;/b&gt;"},
                {"<br>", "<br>", "&lt;br&gt;"},
                {"a<!-- b -->c", "a<!-- b -->c", "a&lt;!-- b --&gt;c"},
                {"&lt;b&gt;&nbsp;", "&lt;b&gt;&nbsp;", "&amp;lt;b&amp;gt;&amp;nbsp;"},
                {" \n List<String> ", "List<String>", "List&lt;String&gt;"},
                {"{{q1}}<T>", "{{q1}}<T>", "{{q1}}&lt;T&gt;"},
                {"It's \"A\"", "It's \"A\"", "It&#039;s &quot;A&quot;"},
        };

        // 调用，并断言
        for (String type : Arrays.asList("input_text", "input_textarea")) {
            SurveySchema schema = parseSchema("{\"key\":\"q1\",\"type\":\"" + type + "\",\"title\":\"类型\"}");
            for (String[] item : cases) {
                assertEquals(item[1], render("{{q1}}", schema, item[0], false));
                assertEquals(item[2], render("{{q1}}", schema, item[0], true));
                // 题干再转纯文本时，只去掉题干自身的标签
                assertEquals(item[1], SurveyTextUtils.toPlainText(render("<p>{{q1}}</p>", schema, item[0], true)));
            }
        }
    }

    @Test
    void testRender_choiceLabelAndText() {
        // 准备参数：选项文案是富文本，补充文本是用户输入
        SurveySchema schema = parseSchema("{\"key\":\"q1\",\"type\":\"checkbox\",\"title\":\"类型\",\"options\":["
                + "{\"key\":\"o1\",\"label\":\"<b>集合</b>&amp;数组\"},{\"key\":\"o2\",\"label\":\"&lt;T&gt;\"},"
                + "{\"key\":\"o3\",\"label\":\"<i>其他</i>\",\"other\":true}]}");
        Object answer = newMap("keys", Arrays.asList("o1", "o2", "o3"), "texts", newMap("o3", " Map<K, V> "));

        // 调用，并断言
        assertEquals("集合&数组、<T>、其他：Map<K, V>", render("{{q1}}", schema, answer, false));
        assertEquals("集合&amp;数组、&lt;T&gt;、其他：Map&lt;K, V&gt;", render("{{q1}}", schema, answer, true));
    }

    @Test
    void testRender_choiceLabelSnapshot() {
        // 准备参数：选项 1 仍可选；2 已下线但有文案快照，3 没有快照
        SurveySchema schema = parseSchema("{\"key\":\"q1\",\"type\":\"checkbox\",\"title\":\"部门\",\"optionSource\":\"dict\","
                + "\"options\":[{\"key\":\"1\",\"label\":\"研发部\"}]}");
        Object answer = newMap("keys", Arrays.asList("1", "2", "3"), "labels", newMap("1", "旧名称", "2", "<市场部>"));

        // 调用，并断言：依次取当前文案、快照、Key；快照按纯文本转义
        assertEquals("研发部、<市场部>、3", render("{{q1}}", schema, answer, false));
        assertEquals("研发部、&lt;市场部&gt;、3", render("{{q1}}", schema, answer, true));
    }

    @Test
    void testRender_addressDetail() {
        // 准备参数
        SurveySchema schema = parseSchema("{\"key\":\"q1\",\"type\":\"address\",\"title\":\"地址\","
                + "\"props\":{\"level\":2,\"detail\":true}}");
        Object answer = newMap("paths", Arrays.asList("330000", "330100"), "detail", "1 号楼<A 座>");

        // 调用，并断言
        assertEquals("330000/3301001 号楼<A 座>", render("{{q1}}", schema, answer, false));
        assertEquals("330000/3301001 号楼&lt;A 座&gt;", render("{{q1}}", schema, answer, true));
    }

    @Test
    void testRender_organizationSelect() {
        // 准备参数：昵称相同的成员都需要展示
        SurveySchema schema = parseSchema("{\"key\":\"q1\",\"type\":\"user_select\",\"title\":\"负责人\","
                + "\"props\":{\"multiple\":true}}");
        Object answer = newMap("ids", Arrays.asList(1, 2, 3), "names", Arrays.asList("张三", "<李四>", "张三"));

        // 调用，并断言
        assertEquals("张三、<李四>、张三", render("{{q1}}", schema, answer, false));
        assertEquals("张三、&lt;李四&gt;、张三", render("{{q1}}", schema, answer, true));
    }

    @Test
    void testRender_scoreReason() {
        // 准备参数
        SurveySchema schema = parseSchema("{\"key\":\"q1\",\"type\":\"rate\",\"title\":\"评分\","
                + "\"props\":{\"scoreConfigs\":{\"1\":{\"showInput\":true}}}}");

        // 调用，并断言：只引用分值，不带补充说明
        assertEquals("1", render("{{q1}}", schema, newMap("value", 1, "reason", "座位偏少"), false));
        assertEquals("4", render("{{q1}}", schema, 4, false));
    }

    @Test
    void testRender_truncateBeforeEscape() {
        // 准备参数
        SurveySchema schema = parseSchema("{\"key\":\"q1\",\"type\":\"input_text\",\"title\":\"类型\"}");
        String answer = "<a>" + StrUtil.repeat('x', 98);

        // 调用，并断言
        assertEquals("<a>" + StrUtil.repeat('x', 97) + "…", render("{{q1}}", schema, answer, false));
        assertEquals("&lt;a&gt;" + StrUtil.repeat('x', 97) + "…", render("{{q1}}", schema, answer, true));
    }

    private static SurveySchema parseSchema(String question) {
        return SurveySchemaUtils.parse("{\"questions\":[" + question + "],\"logicRules\":[]}");
    }

    private static String render(String text, SurveySchema schema, Object answer, boolean escape) {
        return SurveyPipingEngine.render(text, schema, newMap("q1", answer), null, escape);
    }

}
