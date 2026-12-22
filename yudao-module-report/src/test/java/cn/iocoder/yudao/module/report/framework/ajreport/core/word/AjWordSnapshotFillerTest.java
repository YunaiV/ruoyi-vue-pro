package cn.iocoder.yudao.module.report.framework.ajreport.core.word;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_WORD_TEMPLATE_UNSUPPORTED;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjWordSnapshotFiller} 的单元测试：模板为 yudao-univer 生成的标准快照，填好的正文同 yudao-univer fillDatasetIntoDocSnapshot 的结果
 *
 * @author 芋道源码
 */
public class AjWordSnapshotFillerTest {

    @Test
    public void testCollectSetCodes() {
        // 占位符、SDT 绑定、明细行 listKey 引用的数据集
        assertEquals(new HashSet<>(Arrays.asList("summary", "sales", "other")),
                AjWordSnapshotFiller.collectSetCodes(template()));
    }

    @Test
    public void testFill_manyRows() throws Exception {
        // 调用：明细 3 行
        JSONObject snapshot = AjWordSnapshotFiller.fill(template(), data(salesRows()));
        writeSample("filled-many.json", snapshot.toJSONString());
        // 断言：正文同 yudao-univer；序号从 1 开始；明细行外取第一行；未取数的数据集原样保留
        JSONObject body = snapshot.getJSONObject("body");
        assertEquals(filledStream(new String[]{"1", "张三", "300"}, new String[]{"2", "李四", "200"},
                new String[]{"3", "王五", "100"}), body.getString("dataStream"));
        // 断言：页眉同样填数
        assertEquals("页眉 华东 销售报告\r\n", snapshot.getJSONObject("headers").getJSONObject("header_1")
                .getJSONObject("body").getString("dataStream"));
        // 断言：表格 5 行，第一行为跨页重复的表头，复制的行不是表头
        JSONArray rows = snapshot.getJSONObject("tableSource").getJSONObject("tbl_sales").getJSONArray("tableRows");
        assertEquals(5, rows.size());
        assertEquals(1, rows.getJSONObject(0).getIntValue("repeatHeaderRow"));
        assertEquals(1, rows.getJSONObject(0).getIntValue("isFirstRow"));
        for (int r = 1; r < rows.size(); r++) {
            assertEquals(0, rows.getJSONObject(r).getIntValue("repeatHeaderRow"));
        }
        // 断言：复制的行保留单元格样式（姓名列红色），每个单元格有自己的段落
        String stream = body.getString("dataStream");
        for (String name : new String[]{"张三", "李四", "王五"}) {
            assertEquals("#C00000", styleAt(body, stream.indexOf(name)).getJSONObject("cl").getString("rgb"), name);
        }
        assertEquals(count(stream, '\r'), body.getJSONArray("paragraphs").size());
        // 断言：标题格式保留，占位符替换后的文字沿用占位符的样式
        assertEquals(1, styleAt(body, stream.indexOf("2024")).getIntValue("bl"));
        assertEquals("#1F4E79", styleAt(body, stream.indexOf("王经理")).getJSONObject("cl").getString("rgb"));
        // 断言：SDT 写入值、不再显示占位提示，区间覆盖写入的文字；样式换成已填写（深色字、绑定数据的浅绿底），同 yudao-univer
        JSONObject sdt = body.getJSONArray("customRanges").getJSONObject(0);
        assertEquals("600", stream.substring(sdt.getIntValue("startIndex"), sdt.getIntValue("endIndex") + 1));
        assertEquals("600", sdt.getJSONObject("properties").getString("sdtValue"));
        assertFalse(sdt.getJSONObject("properties").getBooleanValue("showingPlaceholder"));
        assertEquals("{\"bg\":{\"rgb\":\"#ecfdf5\"},\"cl\":{\"rgb\":\"#0f172a\"},\"bl\":0}",
                styleAt(body, sdt.getIntValue("startIndex")).toJSONString());
        // 断言：结果去掉模板元数据；表格区间与 dataStream 一致
        assertTrue(snapshot.getJSONArray("resources").isEmpty());
        JSONObject table = body.getJSONArray("tables").getJSONObject(0);
        assertEquals('\u001A', stream.charAt(table.getIntValue("startIndex")));
        assertEquals('\u000F', stream.charAt(table.getIntValue("endIndex") - 1));
    }

    @Test
    public void testFill_oneRowAndEmpty() {
        // 调用
        JSONObject one = AjWordSnapshotFiller.fill(template(), data(Collections.singletonList(salesRows().get(0))));
        // 断言：明细 1 行
        assertEquals(filledStream(new String[]{"1", "张三", "300"}), one.getJSONObject("body").getString("dataStream"));

        // 调用
        JSONObject empty = AjWordSnapshotFiller.fill(template(), data(Collections.emptyList()));
        // 断言：明细没有数据，按模板的 placeholder 留一行写「暂无明细数据」，同 yudao-univer
        assertEquals(filledStream(new String[]{"暂无明细数据", "", ""}), empty.getJSONObject("body").getString("dataStream"));
        assertEquals(3, empty.getJSONObject("tableSource").getJSONObject("tbl_sales").getJSONArray("tableRows").size());

        // 调用
        JSONObject removed = AjWordSnapshotFiller.fill(withLoop("emptyStrategy", "remove"), data(Collections.emptyList()));
        // 断言：改为 remove 时删掉明细行
        assertEquals(filledStream(), removed.getJSONObject("body").getString("dataStream"));
        assertEquals(2, removed.getJSONObject("tableSource").getJSONObject("tbl_sales").getJSONArray("tableRows").size());

        // 调用
        JSONObject blank = AjWordSnapshotFiller.fill(withLoop("emptyStrategy", "keep-blank"), data(Collections.emptyList()));
        // 断言：改为 keep-blank 时留一行、占位符填空
        assertEquals(filledStream(new String[]{"", "", ""}), blank.getJSONObject("body").getString("dataStream"));
    }

    @Test
    public void testFill_setNotQueried_keptAsIs() {
        // 调用：没有取数（数据集不在登记范围）
        JSONObject snapshot = AjWordSnapshotFiller.fill(template(), new HashMap<>());
        // 断言：占位符、明细行原样保留
        String stream = snapshot.getJSONObject("body").getString("dataStream");
        assertTrue(stream.contains("销售报告 #{summary.year}"), stream);
        assertTrue(stream.contains("#{sales.name}"), stream);
        assertEquals(3, snapshot.getJSONObject("tableSource").getJSONObject("tbl_sales").getJSONArray("tableRows").size());
    }

    @Test
    public void testFill_mergedLoopRowRejected() {
        // 准备参数：明细行的第一格跨两行
        JSONObject snapshot = template();
        snapshot.getJSONObject("tableSource").getJSONObject("tbl_sales").getJSONArray("tableRows").getJSONObject(1)
                .getJSONArray("tableCells").getJSONObject(0).put("rowSpan", 2);

        // 调用，并断言异常：不猜测合并怎么延伸
        assertServiceException(() -> AjWordSnapshotFiller.fill(snapshot, data(salesRows())), AJ_WORD_TEMPLATE_UNSUPPORTED,
                "明细行（第 2 行）里不能有跨行合并的单元格");
    }

    @Test
    public void testFill_pathsHashTokenAndNullRows() {
        // 准备参数：负责人改成对象、数组路径与带点号的列名；明细行姓名改成 #{#sales.name}
        JSONObject snapshot = template();
        AjWordDocBody body = AjWordDocBody.parse(snapshot.getJSONObject("body"));
        replaceText(body, "${summary.owner}", "${summary.boss.name}|#{summary.tags[1]}|#{summary.ext.label}");
        replaceText(body, "#{sales.name}", "#{#sales.name}");
        replaceText(body, "#{other.name}", "#{#other.name}");
        snapshot.put("body", body.toJSON());

        // 调用，并断言：明细行外的 #{#other.name} 不取 other 数据集，缺集时不影响整份报表
        assertEquals(new HashSet<>(Arrays.asList("summary", "sales")), AjWordSnapshotFiller.collectSetCodes(snapshot));
        JSONObject summary = new JSONObject(summaryRows().get(0));
        summary.put("boss", new JSONObject().fluentPut("name", "刘总"));
        summary.put("tags", Arrays.asList("甲", "乙"));
        summary.put("ext", new JSONObject().fluentPut("label", "次选"));
        summary.put("ext.label", "精确列名");
        Map<String, List<JSONObject>> data = new HashMap<>();
        data.put("summary", Collections.singletonList(summary));
        data.put("sales", Arrays.asList(salesRows().get(0), null, salesRows().get(1))); // 为 null 的行跳过
        data.put("other", Collections.singletonList(new JSONObject().fluentPut("name", "x")));

        // 调用
        JSONObject filled = AjWordSnapshotFiller.fill(snapshot, data);
        // 断言：先按完整列名，再按对象、数组路径，同 yudao-univer 的 resolvePathValue
        String stream = filled.getJSONObject("body").getString("dataStream");
        assertTrue(stream.contains("负责人：刘总|乙|精确列名，地区：华东"), stream);
        // 断言：明细行里 #{#sales.name} 同 #{sales.name}；明细行外的 #{#…} 原样保留；null 行不产生明细
        assertTrue(stream.contains("\u001C张三\r\n\u001D") && stream.contains("\u001C李四\r\n\u001D"), stream);
        assertTrue(stream.contains("#{#other.name}"), stream);
        assertEquals(4, filled.getJSONObject("tableSource").getJSONObject("tbl_sales").getJSONArray("tableRows").size());
    }

    @Test
    public void testFill_emptyPlaceholderOverSdt() {
        // 准备参数：明细行第一格是绑定数据的 SDT；空数据时的提示有两行
        JSONObject snapshot = withLoop("emptyPlaceholderText", "暂无\n明细");
        AjWordDocBody body = AjWordDocBody.parse(snapshot.getJSONObject("body"));
        int index = body.text().indexOf("#{sales._index}");
        body.markRange(index, index + "#{sales._index}".length() - 1, new JSONObject().fluentPut("rangeId", "sdt_index")
                .fluentPut("rangeType", 2).fluentPut("properties", new JSONObject().fluentPut("kind", "text")
                        .fluentPut("alias", "序号").fluentPut("bindingPath", "summary.year")));
        snapshot.put("body", body.toJSON());

        // 调用：明细没有数据
        JSONObject filled = AjWordSnapshotFiller.fill(snapshot, data(Collections.emptyList()));
        // 断言：第一格是两段提示，不再被 SDT 的值覆盖；段落都有定义
        JSONObject filledBody = filled.getJSONObject("body");
        String stream = filledBody.getString("dataStream");
        assertTrue(stream.contains("\u001C暂无\r明细\r\n\u001D"), stream);
        assertEquals(count(stream, '\r'), filledBody.getJSONArray("paragraphs").size());
        assertFalse(filledBody.toJSONString().contains("sdt_index"));
    }

    /**
     * 把正文里第一次出现的 text 换成 replacement（找不到时断言失败）
     */
    private static void replaceText(AjWordDocBody body, String text, String replacement) {
        int index = body.text().indexOf(text);
        assertTrue(index >= 0, text);
        body.replace(index, index + text.length(), replacement);
    }

    /**
     * 修改模板元数据里明细行的设置
     */
    private static JSONObject withLoop(String key, Object value) {
        JSONObject snapshot = template();
        JSONObject resource = snapshot.getJSONArray("resources").getJSONObject(0);
        JSONObject metadata = JSONObject.parseObject(resource.getString("data"));
        metadata.getJSONObject("tableRowLoops").getJSONObject("tbl_sales:1").put(key, value);
        resource.put("data", metadata.toJSONString());
        return snapshot;
    }

    /**
     * 位置 index 上的文字样式（ts），没有样式时为空对象
     */
    private static JSONObject styleAt(JSONObject body, int index) {
        for (Object item : body.getJSONArray("textRuns")) {
            JSONObject run = (JSONObject) item;
            if (run.getIntValue("st") <= index && index < run.getIntValue("ed")) {
                return run.getJSONObject("ts");
            }
        }
        return new JSONObject();
    }

    private static int count(String text, char c) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            count += text.charAt(i) == c ? 1 : 0;
        }
        return count;
    }

}
