package cn.iocoder.yudao.module.report.framework.ajreport.core.pdf;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjPdfSnapshotFiller} 的单元测试：绑定、占位符规则同 yudao-univer 的 resolveTemplateString（提交 4b140af）
 *
 * @author 芋道源码
 */
public class AjPdfSnapshotFillerTest {

    /**
     * 一页的快照：元素按传入顺序放进 page-1
     */
    static JSONObject snapshot(JSONObject... elements) {
        JSONObject byId = new JSONObject();
        JSONArray order = new JSONArray();
        for (JSONObject element : elements) {
            byId.put(element.getString("id"), element);
            order.add(element.getString("id"));
        }
        return new JSONObject().fluentPut("schema", "univer-pdf-unit").fluentPut("schemaVersion", 1).fluentPut("id", "pdf-1")
                .fluentPut("document", new JSONObject().fluentPut("pageSize", new JSONObject().fluentPut("width", 595.28).fluentPut("height", 841.89))
                        .fluentPut("pages", new JSONObject().fluentPut("page-1", new JSONObject().fluentPut("id", "page-1")))
                        .fluentPut("pageOrder", JSONArray.of("page-1")))
                .fluentPut("editState", new JSONObject().fluentPut("elementsByPage", new JSONObject().fluentPut("page-1", byId))
                        .fluentPut("elementOrderByPage", new JSONObject().fluentPut("page-1", order)))
                .fluentPut("metadata", new JSONObject().fluentPut("sampleData", new JSONObject().fluentPut("order.no", "SAMPLE"))
                        .fluentPut("datasets", JSONArray.of(new JSONObject().fluentPut("code", "order"))));
    }

    static JSONObject element(String id, String type) {
        return new JSONObject().fluentPut("id", id).fluentPut("type", type).fluentPut("transform",
                new JSONObject().fluentPut("left", 10).fluentPut("top", 10).fluentPut("width", 200).fluentPut("height", 40));
    }

    static JSONObject text(String id, String content, String bindingField) {
        return element(id, "text").fluentPut("content", content).fluentPut("bindingField", bindingField);
    }

    private static Map<String, List<JSONObject>> data() {
        Map<String, List<JSONObject>> data = new HashMap<>();
        data.put("order", Collections.singletonList(new JSONObject().fluentPut("no", "A001").fluentPut("customer", "张三")
                .fluentPut("amount", new BigDecimal("1234.50")).fluentPut("logo", "https://files.example.com/logo.png")
                .fluentPut("paid", "1").fluentPut("level", "VIP").fluentPut("remark", null)
                .fluentPut("addr", new JSONObject().fluentPut("city", "上海"))));
        data.put("items", Arrays.asList(new JSONObject().fluentPut("name", "笔").fluentPut("qty", 2),
                new JSONObject().fluentPut("name", "本").fluentPut("qty", 3)));
        data.put("empty", Collections.emptyList());
        return data;
    }

    private static JSONObject elementOf(JSONObject snapshot, String id) {
        return snapshot.getJSONObject("editState").getJSONObject("elementsByPage").getJSONObject("page-1").getJSONObject(id);
    }

    @Test
    public void testCollectSetCodes() {
        // 绑定字段、各种占位符、列表、富文本、二维码；{{page}} 与普通花括号文字不算
        JSONObject snapshot = snapshot(text("t1", "单号 ${order.no}", null), text("t2", "", "customer.name"),
                text("t3", "第 {{page}} 页 {plain} #{items.name}", null).fluentPut("richSpans", JSONArray.of(new JSONObject().fluentPut("text", "${rich.a}"))),
                element("l1", "list").fluentPut("items", JSONArray.of("{listset.x}")),
                element("q1", "qrcode").fluentPut("content", "${qr.code}"),
                element("tb", "table").fluentPut("bindingField", "rows"),
                element("i1", "image").fluentPut("fieldKey", "img.src"));

        // 数据集编码按出现顺序；单花括号的 {plain} 也按路径收集（取数时不在登记范围就不取）
        assertEquals(Arrays.asList("order", "customer", "items", "plain", "rich", "listset", "qr", "rows", "img"),
                new ArrayList<>(AjPdfSnapshotFiller.collectSetCodes(snapshot)));
    }

    @Test
    public void testFill_textBindingAndPlaceholders() {
        // 准备参数
        JSONObject snapshot = snapshot(
                text("bound", "示例客户", "order.customer"), // 绑定标量、content 没有占位符：换成绑定值
                text("boundEmpty", "", "order.amount"), // content 为空：绑定值（BigDecimal 不用科学计数法）
                text("mixed", "客户 ${order.customer}，单号 {order.no}，备注 ${order.remark}", "order.no"), // 有占位符：替换
                text("placeholders", "${order.no}|#{order.addr.city}|{order.level}|${order.remark}|{order.remark}|${other.x}|{{page}}/{{totalPages}}", null),
                text("emptyRows", "${empty.x}|{empty.x}", null),
                text("fieldKey", "原文", "order.no").fluentPut("fieldKey", "form_key"), // fieldKey 优先，取不到时按 content
                element("list", "list").fluentPut("items", JSONArray.of("${order.no}", "第 {{page}} 页")),
                element("table", "table").fluentPut("bindingField", "items").fluentPut("columns", JSONArray.of(
                        new JSONObject().fluentPut("field", "name"), new JSONObject().fluentPut("field", "qty"),
                        new JSONObject().fluentPut("field", "missing"))).fluentPut("rows", JSONArray.of(JSONArray.of("样例"))),
                element("staticTable", "table").fluentPut("rows", JSONArray.of(JSONArray.of("静态"))),
                element("image", "image").fluentPut("src", "data:image/png;base64,AA==").fluentPut("bindingField", "order.logo"),
                element("checkbox", "checkbox").fluentPut("checked", false).fluentPut("bindingField", "order.paid"),
                element("select", "select").fluentPut("value", "").fluentPut("bindingField", "order.level"));

        // 调用
        AjPdfSnapshotFiller.fill(snapshot, data());
        // 断言：文本
        assertEquals("张三", elementOf(snapshot, "bound").getString("content"));
        assertEquals("1234.50", elementOf(snapshot, "boundEmpty").getString("content"));
        assertEquals("客户 张三，单号 A001，备注 ${order.remark}", elementOf(snapshot, "mixed").getString("content"));
        assertEquals("A001|上海|VIP||{order.remark}|${other.x}|{{page}}/{{totalPages}}",
                elementOf(snapshot, "placeholders").getString("content"));
        assertEquals("|{empty.x}", elementOf(snapshot, "emptyRows").getString("content"));
        assertEquals("原文", elementOf(snapshot, "fieldKey").getString("content"));
        assertEquals(JSONArray.of("A001", "第 {{page}} 页"), elementOf(snapshot, "list").getJSONArray("items"));
        // 断言：表格按列取每行的值；没有绑定的表格保留静态行
        assertEquals(JSON.parseArray("[[\"笔\",\"2\",\"\"],[\"本\",\"3\",\"\"]]"), elementOf(snapshot, "table").getJSONArray("rows"));
        assertEquals(JSON.parseArray("[[\"静态\"]]"), elementOf(snapshot, "staticTable").getJSONArray("rows"));
        // 断言：图片、勾选框、下拉
        assertEquals("https://files.example.com/logo.png", elementOf(snapshot, "image").getString("src"));
        assertTrue(elementOf(snapshot, "checkbox").getBooleanValue("checked"));
        assertEquals("VIP", elementOf(snapshot, "select").getString("value"));
        // 断言：去掉设计期的示例数据、字段结构
        assertFalse(snapshot.getJSONObject("metadata").containsKey("sampleData"));
        assertFalse(snapshot.getJSONObject("metadata").containsKey("datasets"));
    }

    @Test
    public void testFill_noData_keptAsIs() {
        // 准备参数：数据集都不在登记范围（没有取数）
        JSONObject snapshot = snapshot(text("t", "${order.no} {order.no}", "order.customer"),
                element("table", "table").fluentPut("bindingField", "items").fluentPut("rows", JSONArray.of(JSONArray.of("样例"))));

        // 调用
        AjPdfSnapshotFiller.fill(snapshot, new HashMap<>());
        // 断言：占位符、静态行原样保留
        assertEquals("${order.no} {order.no}", elementOf(snapshot, "t").getString("content"));
        assertEquals(JSON.parseArray("[[\"样例\"]]"), elementOf(snapshot, "table").getJSONArray("rows"));
    }

    @Test
    public void testProject_onlyVisibleOrderedPagesAndElements() {
        // 准备参数：第 1 页有隐藏的元素、不在绘制顺序里的元素、顺序里重复与不存在的编号；不在页面顺序里的页面、原生文字；
        // 图片资源三个：被保留的元素引用、只被隐藏的元素引用、字体
        JSONObject snapshot = snapshot(text("visible", "${order.no}", null),
                text("hidden", "${secret.v}", null).fluentPut("hidden", true),
                element("img", "image").fluentPut("resourceId", "res-used"),
                element("hiddenImg", "image").fluentPut("resourceId", "res-hidden").fluentPut("hidden", true));
        JSONObject editState = snapshot.getJSONObject("editState");
        editState.getJSONObject("elementsByPage").getJSONObject("page-1").put("unordered", text("unordered", "${secret2.v}", "secret3.v"));
        editState.getJSONObject("elementOrderByPage").getJSONArray("page-1").addAll(Arrays.asList("visible", "missing"));
        snapshot.getJSONObject("document").getJSONObject("pages").put("page-orphan", new JSONObject().fluentPut("id", "page-orphan"));
        editState.getJSONObject("elementsByPage").put("page-orphan", new JSONObject().fluentPut("o", text("o", "${secret.v}", null)));
        editState.put("nativeTextSpansByPage", new JSONObject().fluentPut("page-1", new JSONArray()).fluentPut("page-orphan", new JSONArray()));
        snapshot.put("resourceBindings", new JSONObject()
                .fluentPut("res-used", new JSONObject().fluentPut("type", "image").fluentPut("dataUri", "data:image/png;base64,AA=="))
                .fluentPut("res-hidden", new JSONObject().fluentPut("type", "image").fluentPut("dataUri", "data:image/png;base64,BB=="))
                .fluentPut("res-font", new JSONObject().fluentPut("type", "font").fluentPut("dataUri", "data:font/ttf;base64,CC==")));

        // 调用
        AjPdfSnapshotFiller.project(snapshot);
        // 断言：只剩顺序里、不隐藏的元素，顺序改写；不在页面顺序里的页面去掉；资源只留被引用的与字体
        assertEquals(new LinkedHashSet<>(Arrays.asList("visible", "img")),
                editState.getJSONObject("elementsByPage").getJSONObject("page-1").keySet());
        assertEquals(JSONArray.of("visible", "img"), editState.getJSONObject("elementOrderByPage").getJSONArray("page-1"));
        assertEquals(Collections.singleton("page-1"), editState.getJSONObject("elementsByPage").keySet());
        assertEquals(Collections.singleton("page-1"), snapshot.getJSONObject("document").getJSONObject("pages").keySet());
        assertEquals(Collections.singleton("page-1"), editState.getJSONObject("nativeTextSpansByPage").keySet());
        assertEquals(new HashSet<>(Arrays.asList("res-used", "res-font")), snapshot.getJSONObject("resourceBindings").keySet());
        // 断言：只收集输出的元素引用的数据集
        assertEquals(Collections.singleton("order"), AjPdfSnapshotFiller.collectSetCodes(snapshot));
    }

    @Test
    public void testFill_boundImageOverridesDesignResource() {
        // 准备参数：图片绑定到图片地址，同时带设计时的图片资源；另一张没有绑定值，保留资源
        JSONObject snapshot = snapshot(element("bound", "image").fluentPut("bindingField", "order.logo").fluentPut("resourceId", "res-old"),
                element("unbound", "image").fluentPut("bindingField", "order.remark").fluentPut("resourceId", "res-keep"));

        // 调用
        AjPdfSnapshotFiller.fill(snapshot, data());
        // 断言：绑定的图片地址写进 src，去掉 resourceId（导出、浏览器都按 resourceId 优先）；没有值的不变
        assertEquals("https://files.example.com/logo.png", elementOf(snapshot, "bound").getString("src"));
        assertFalse(elementOf(snapshot, "bound").containsKey("resourceId"));
        assertEquals("res-keep", elementOf(snapshot, "unbound").getString("resourceId"));
        assertNull(elementOf(snapshot, "unbound").get("src"));
    }

}
