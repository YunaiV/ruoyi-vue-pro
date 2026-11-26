package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link AjExcelSheetExpander} 的单元测试：工作簿 JSON 都是手写的，断言值按 AJ-Report 源的展开算法推出
 *
 * 约定：一个单元格 JSON 是 {"r":行,"c":列,"v":{"v":文本,...}}；展开后按 (r,c) 取单元格
 *
 * @author 芋道源码
 */
public class AjExcelSheetExpanderTest {

    private AjDataSetService dataSetService;

    @BeforeEach
    public void setUp() {
        dataSetService = Mockito.mock(AjDataSetService.class);
    }

    // ========== 构造工具 ==========

    private static String cell(int r, int c, String text) {
        return "{\"r\":" + r + ",\"c\":" + c + ",\"v\":{\"v\":\"" + text + "\",\"m\":\"" + text + "\"}}";
    }

    private static String cell(int r, int c, String text, String extra) {
        return "{\"r\":" + r + ",\"c\":" + c + ",\"v\":{\"v\":\"" + text + "\",\"m\":\"" + text + "\"," + extra + "}}";
    }

    private static List<JSONObject> sheets(String... cells) {
        String json = "[{\"name\":\"Sheet1\",\"index\":\"1\",\"data\":[[1]],\"config\":{\"merge\":{\"9_9\":{\"r\":9,\"c\":9,\"rs\":1,\"cs\":1}}},"
                + "\"celldata\":[" + String.join(",", cells) + "]}]";
        return new ArrayList<>(JSON.parseArray(json).toJavaList(JSONObject.class));
    }

    private static JSONObject rowOf(Object... keyValues) {
        JSONObject row = new JSONObject();
        for (int i = 0; i < keyValues.length; i += 2) {
            row.put((String) keyValues[i], keyValues[i + 1]);
        }
        return row;
    }

    private void mockData(String setCode, JSONObject... rows) {
        Mockito.when(dataSetService.getDataSetDataPage(eq(setCode), any()))
                .thenReturn(new PageResult<>(Arrays.asList(rows), 0L));
    }

    private AjExcelSheetExpander expander(String setParam) {
        return new AjExcelSheetExpander(dataSetService, setParam == null ? null : JSON.parseObject(setParam), null);
    }

    /**
     * 展开后的单元格：key 为 "r,c"
     */
    private static Map<String, JSONObject> cells(JSONObject sheet) {
        Map<String, JSONObject> map = new LinkedHashMap<>();
        for (Object o : sheet.getJSONArray("celldata")) {
            JSONObject cell = (JSONObject) o;
            map.put(cell.getInteger("r") + "," + cell.getInteger("c"), cell);
        }
        return map;
    }

    private static String text(Map<String, JSONObject> cells, int r, int c) {
        JSONObject cell = cells.get(r + "," + c);
        assertNotNull(cell, "(" + r + "," + c + ") 应该有单元格，实际有 " + cells.keySet());
        return cell.getJSONObject("v").getString("v");
    }

    // ========== 静态单元格 ==========

    @Test
    public void testExpand_staticOnly_keepsStyledCellsAndDropsBlank() {
        // 准备参数：两个有值的静态单元格，另有一个无值但有背景色的单元格和一个空白文本的单元格
        List<JSONObject> sheets = sheets(
                cell(0, 0, "标题"),
                cell(1, 0, "ABC"),
                "{\"r\":2,\"c\":0,\"v\":{\"bg\":\"#ff0000\"}}", // 没有值但有背景色：按静态单元格输出（源丢弃）
                "{\"r\":3,\"c\":0,\"v\":{\"v\":\"  \"}}"); // 空白文本、没有样式：空白单元格，不输出

        // 调用
        expander(null).expand(sheets);

        // 断言：输出有值和有样式的单元格，二维 data 被丢弃，config.merge 被清空，不取数
        JSONObject sheet = sheets.get(0);
        assertFalse(sheet.containsKey("data"), "二维 data 被丢弃");
        Map<String, JSONObject> cells = cells(sheet);
        assertEquals(new ArrayList<>(Arrays.asList("0,0", "1,0", "2,0")), new ArrayList<>(cells.keySet()));
        assertEquals("标题", text(cells, 0, 0));
        assertEquals("ABC", text(cells, 1, 0));
        assertEquals(JSON.parseObject("{\"bg\":\"#ff0000\"}"), cells.get("2,0").getJSONObject("v"), "样式原样保留，不补值");
        // config.merge 先清空，再由展开过程重建：原来的 9_9 不应保留
        assertTrue(sheet.getJSONObject("config").getJSONObject("merge").isEmpty());
        Mockito.verifyNoInteractions(dataSetService);
    }

    @Test
    public void testExpand_missingConfigOrMerge_mergeAddedOnlyWhenCellsMerged() {
        // 没有 config（源抛 NPE）：创建 config；没有合并单元格时不加 merge，同源只清空已有的 merge
        List<JSONObject> sheets = new ArrayList<>(JSON.parseArray("[{\"celldata\":[" + cell(0, 0, "a") + "]}]")
                .toJavaList(JSONObject.class));
        // 调用
        expander(null).expand(sheets);
        // 断言：没有 config 时创建空 config，没有合并单元格则不加 merge
        assertEquals(new JSONObject(), sheets.get(0).getJSONObject("config"));
        assertEquals(1, sheets.get(0).getJSONArray("celldata").size());

        // config 没有 merge 但有合并单元格（源抛 NPE）：创建 merge，登记合并信息
        sheets = new ArrayList<>(JSON.parseArray("[{\"config\":{},\"celldata\":["
                + cell(0, 0, "a", "\"mc\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":2}") + "]}]").toJavaList(JSONObject.class));
        // 调用
        expander(null).expand(sheets);
        // 断言：有合并单元格时创建 merge 并登记 0_0
        assertEquals(Collections.singleton("0_0"), sheets.get(0).getJSONObject("config").getJSONObject("merge").keySet());
    }

    /**
     * 空白单元格、合并单元格的边界，对照 AJ-Report V1.7.1 编译产物的实际输出：
     * 夹具 preview-blank-cells.json 含带样式无值、v 为空串、空白、NBSP、只有 m、v 为 null、有值与无值的合并锚点及其被覆盖格、
     * 未配置的坐标、动态单元格的空白 / NBSP / null 字段值；第二个工作表的 config 没有 merge。
     * 期望值 preview-blank-cells-source-expanded.json 由源 jar（aj-report-1.7.1.RELEASE.jar）里的
     * ReportExcelServiceImpl.analysisReportData 展开同一夹具、同一数据得到。
     * 与源的唯一差异（类注释差异 3）：无值但有样式的单元格、无值的合并起始格不再丢弃，按静态单元格输出；
     * 断言把这些单元格单独拿出来核对，其余单元格与 config 仍须和源 jar 的输出逐个一致
     */
    @Test
    public void testExpand_blankAndMergeCells_sameAsSourceJar() {
        // 准备参数：读取夹具 preview-blank-cells.json
        List<JSONObject> sheets = new ArrayList<>(JSON.parseArray(resource("preview-blank-cells.json")).toJavaList(JSONObject.class));
        // mock 方法：数据集 sales 返回含空白、NBSP、null 的三行数据
        mockData("sales", rowOf("name", "张三", "note", "  "), rowOf("name", "\u00a0", "note", null),
                rowOf("name", "王五", "note", "超额"));

        // 调用：传入 sales 的查询参数
        expander("{\"sales\":{\"region\":\"华南\"}}").expand(sheets);

        // 断言：无值但有样式、无值的合并起始格按静态输出（源丢弃），位置随本列扩展下移，样式原样保留；
        // (6,1) 所在的第 1 列被第 5 行的动态单元格扩展了 2 行，下移到 (8,1)；被覆盖的格子仍不输出
        JSONArray expected = JSON.parseArray(resource("preview-blank-cells-source-expanded.json"));
        JSONArray actual = JSON.parseArray(JSON.toJSONString(sheets, SerializerFeature.DisableCircularReferenceDetect));
        // 这些位置在源 jar 的输出里都没有单元格（动态单元格空值替换出的空串不在其中）
        List<String> keptPositions = Arrays.asList("1,0", "1,1", "2,0", "8,1"); // (1,3) 是 NBSP，源已输出
        JSONArray sheet0Cells = actual.getJSONObject(0).getJSONArray("celldata");
        Map<String, JSONObject> keptWithoutValue = new LinkedHashMap<>();
        for (Iterator<Object> it = sheet0Cells.iterator(); it.hasNext(); ) {
            JSONObject cell = (JSONObject) it.next();
            String position = cell.getInteger("r") + "," + cell.getInteger("c");
            if (keptPositions.contains(position)) {
                keptWithoutValue.put(position, cell.getJSONObject("v"));
                it.remove();
            }
        }
        assertEquals(keptPositions, new ArrayList<>(keptWithoutValue.keySet()));
        assertEquals(JSON.parseObject("{\"bg\":\"#ffe599\",\"bl\":1}"), keptWithoutValue.get("1,0"));
        assertEquals(JSON.parseObject("{\"v\":\"\",\"m\":\"\",\"bg\":\"#ff0000\"}"), keptWithoutValue.get("1,1"));
        assertEquals(JSON.parseObject("{\"bg\":\"#cccccc\",\"mc\":{\"r\":2,\"c\":0,\"rs\":2,\"cs\":2}}"), keptWithoutValue.get("2,0"));
        assertEquals(JSON.parseObject("{\"bg\":\"#eeeeee\"}"), keptWithoutValue.get("8,1"));
        // 断言：无值的合并起始格保留合并，config.merge 多出 2_0；其余单元格与 config 和源 jar 的输出逐个工作表一致
        JSONObject actualMerge = actual.getJSONObject(0).getJSONObject("config").getJSONObject("merge");
        assertEquals(JSON.parseObject("{\"r\":2,\"c\":0,\"rs\":2,\"cs\":2}"), actualMerge.remove("2_0"));
        for (int i = 0; i < expected.size(); i++) {
            assertEquals(expected.getJSONObject(i), actual.getJSONObject(i), "工作表 " + i);
        }
        assertEquals(expected.size(), actual.size());
        // 断言：数据集只取一次，且带的是自己的查询参数
        verify(dataSetService).getDataSetDataPage("sales", Collections.singletonMap("region", "华南"));
    }

    @Test
    public void testExpand_richTextWithoutValue_keptAsStatic() {
        // 准备参数：只有富文本段 ct.s 的单元格（合并后换行的文字常这样存）；只有格式 ct、没有 s 的单元格
        List<JSONObject> sheets = sheets(
                "{\"r\":0,\"c\":0,\"v\":{\"ct\":{\"fa\":\"General\",\"t\":\"inlineStr\","
                        + "\"s\":[{\"v\":\"第一行\\r\\n\",\"fc\":\"#ff0000\"},{\"v\":\"第二行\"}]}}}",
                "{\"r\":1,\"c\":0,\"v\":{\"ct\":{\"fa\":\"General\",\"t\":\"inlineStr\",\"s\":[]}}}",
                "{\"r\":2,\"c\":0,\"v\":{\"ct\":{\"fa\":\"General\",\"t\":\"g\"}}}");

        // 调用
        expander(null).expand(sheets);

        // 断言：富文本单元格原样输出；空的 s、只有格式的单元格仍是空白
        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals(Collections.singletonList("0,0"), new ArrayList<>(cells.keySet()));
        assertEquals(2, cells.get("0,0").getJSONObject("v").getJSONObject("ct").getJSONArray("s").size());
        Mockito.verifyNoInteractions(dataSetService);
    }

    @Test
    public void testExpand_emptyMergeStart_keepsMerge_coveredCellsDoNotOverwrite() {
        // 准备参数：左上角为空、有边框样式的合并区域 (0,0) 2 行 2 列，三个被覆盖的格子带背景色；左边的 (0,2) 有值
        List<JSONObject> sheets = sheets(
                "{\"r\":0,\"c\":0,\"v\":{\"ht\":0,\"mc\":{\"r\":0,\"c\":0,\"rs\":2,\"cs\":2}}}",
                "{\"r\":0,\"c\":1,\"v\":{\"bg\":\"#ff0000\",\"mc\":{\"r\":0,\"c\":0}}}",
                "{\"r\":1,\"c\":0,\"v\":{\"bg\":\"#ff0000\",\"mc\":{\"r\":0,\"c\":0}}}",
                "{\"r\":1,\"c\":1,\"v\":{\"bg\":\"#ff0000\",\"mc\":{\"r\":0,\"c\":0}}}",
                cell(0, 2, "右侧"));

        // 调用
        expander(null).expand(sheets);

        // 断言：只输出合并起始格和有值的格子；config.merge 只有完整的 0_0
        JSONObject sheet = sheets.get(0);
        assertEquals(new ArrayList<>(Arrays.asList("0,0", "0,2")), new ArrayList<>(cells(sheet).keySet()));
        assertEquals(JSON.parseObject("{\"0_0\":{\"r\":0,\"c\":0,\"rs\":2,\"cs\":2}}"),
                sheet.getJSONObject("config").getJSONObject("merge"));
    }

    @Test
    public void testExpand_coveredCellsWithHiddenValue_keepMergeStart() {
        // 准备参数：第 0、1 列第 0 行是 3 行数据的动态单元格（两列各下移 2 行）；
        // (1,0) 起 1 行 2 列的合并区域，被覆盖的 (1,1) 带隐藏值、显示文本、背景色和格式；
        // (3,0) 起 2 行 1 列的合并区域，被覆盖的 (4,0) 带隐藏的占位符并勾选了自动扩展；(6,0) 是普通格子
        List<JSONObject> sheets = sheets(
                cell(0, 0, "#{sales.name}"),
                cell(0, 1, "#{sales.name}"),
                "{\"r\":1,\"c\":0,\"v\":{\"v\":\"合计\",\"m\":\"合计\",\"mc\":{\"r\":1,\"c\":0,\"rs\":1,\"cs\":2}}}",
                "{\"r\":1,\"c\":1,\"v\":{\"v\":\"隐藏\",\"m\":\"隐藏\",\"bg\":\"#ff0000\","
                        + "\"ct\":{\"fa\":\"General\",\"t\":\"g\"},\"mc\":{\"r\":1,\"c\":0}}}",
                "{\"r\":3,\"c\":0,\"v\":{\"v\":\"备注\",\"mc\":{\"r\":3,\"c\":0,\"rs\":2,\"cs\":1}}}",
                "{\"r\":4,\"c\":0,\"v\":{\"v\":\"#{sales.name}\",\"auto\":\"1\",\"mc\":{\"r\":3,\"c\":0}}}",
                cell(6, 0, "尾"));
        mockData("sales", rowOf("name", "a"), rowOf("name", "b"), rowOf("name", "c"));

        // 调用
        expander(null).expand(sheets);

        // 断言：config.merge 只有两个起始格，rs、cs 完整，行号随本列下移
        JSONObject sheet = sheets.get(0);
        assertEquals(JSON.parseObject("{\"3_0\":{\"r\":3,\"c\":0,\"rs\":1,\"cs\":2},\"5_0\":{\"r\":5,\"c\":0,\"rs\":2,\"cs\":1}}"),
                sheet.getJSONObject("config").getJSONObject("merge"));
        // 断言：被覆盖的格子原样输出（隐藏值、样式、格式不变），mc 指向下移后的起始格；隐藏的占位符不取数、不扩展
        Map<String, JSONObject> cells = cells(sheet);
        assertEquals(JSON.parseObject("{\"v\":\"隐藏\",\"m\":\"隐藏\",\"bg\":\"#ff0000\","
                + "\"ct\":{\"fa\":\"General\",\"t\":\"g\"},\"mc\":{\"r\":3,\"c\":0}}"), cells.get("3,1").getJSONObject("v"));
        assertEquals(JSON.parseObject("{\"v\":\"#{sales.name}\",\"auto\":\"1\",\"mc\":{\"r\":5,\"c\":0}}"),
                cells.get("6,0").getJSONObject("v"));
        assertEquals("尾", text(cells, 8, 0));
        assertEquals(Arrays.asList("0,0", "1,0", "2,0", "0,1", "1,1", "2,1", "3,0", "3,1", "5,0", "6,0", "8,0"),
                new ArrayList<>(cells.keySet()));
        verify(dataSetService).getDataSetDataPage(eq("sales"), any());
    }

    @Test
    public void testExpand_coveredCellWithHiddenValue_columnsExpandedDifferently() {
        // 准备参数：第 0、2、3 列第 0 行是 3 行数据的动态单元格（下移 2 行），第 1 列第 0 行是静态格子（不下移）；
        // 反例：(1,0) 起 1 行 2 列的合并区域，被覆盖的 (1,1) 带隐藏值，两列下移的行数不同；第 1 列的 (2,1) 是普通格子
        // 正例：(1,2) 起 1 行 2 列的合并区域，被覆盖的 (1,3) 带隐藏值，两列下移的行数相同
        List<JSONObject> sheets = sheets(
                cell(0, 0, "#{sales.name}"),
                cell(0, 1, "b1"),
                cell(0, 2, "#{sales.name}"),
                cell(0, 3, "#{sales.name}"),
                "{\"r\":1,\"c\":0,\"v\":{\"v\":\"合计\",\"mc\":{\"r\":1,\"c\":0,\"rs\":1,\"cs\":2}}}",
                "{\"r\":1,\"c\":1,\"v\":{\"v\":\"隐藏B2\",\"bg\":\"#ff0000\",\"mc\":{\"r\":1,\"c\":0}}}",
                "{\"r\":1,\"c\":2,\"v\":{\"v\":\"右合计\",\"mc\":{\"r\":1,\"c\":2,\"rs\":1,\"cs\":2}}}",
                "{\"r\":1,\"c\":3,\"v\":{\"v\":\"隐藏D2\",\"ct\":{\"fa\":\"General\",\"t\":\"g\"},\"mc\":{\"r\":1,\"c\":2}}}",
                cell(2, 1, "b3"));
        mockData("sales", rowOf("name", "a"), rowOf("name", "b"), rowOf("name", "c"));

        // 调用
        expander(null).expand(sheets);

        // 断言：两个起始格都下移到第 3 行，合并定义完整
        JSONObject sheet = sheets.get(0);
        assertEquals(JSON.parseObject("{\"3_0\":{\"r\":3,\"c\":0,\"rs\":1,\"cs\":2},\"3_2\":{\"r\":3,\"c\":2,\"rs\":1,\"cs\":2}}"),
                sheet.getJSONObject("config").getJSONObject("merge"));
        Map<String, JSONObject> cells = cells(sheet);
        // 断言（反例）：两列下移的行数不同，隐藏的 B2 不输出（既不留在 (1,1)，也不落到 (3,1)），第 1 列的 b1、b3 原位不变
        assertFalse(cells.containsKey("1,1"));
        assertFalse(cells.containsKey("3,1"));
        assertFalse(sheet.getJSONArray("celldata").toJSONString().contains("隐藏B2"));
        assertEquals("b1", text(cells, 0, 1));
        assertEquals("b3", text(cells, 2, 1));
        // 断言（正例）：两列下移的行数相同，隐藏的 D2 跟着起始格下移到 (3,3)，值、格式原样，mc 指向 (3,2)
        assertEquals(JSON.parseObject("{\"v\":\"隐藏D2\",\"ct\":{\"fa\":\"General\",\"t\":\"g\"},\"mc\":{\"r\":3,\"c\":2}}"),
                cells.get("3,3").getJSONObject("v"));
        assertEquals(Arrays.asList("0,0", "1,0", "2,0", "0,1", "0,2", "1,2", "2,2", "0,3", "1,3", "2,3", "3,0", "3,2", "3,3", "2,1"),
                new ArrayList<>(cells.keySet()));
    }

    @Test
    public void testExpand_coveredCellWithHiddenValue_verticalMerge() {
        // 准备参数（反例）：(0,0) 起 2 行 1 列的动态合并单元格（3 行数据），被覆盖的 (1,0) 带隐藏值；
        // (0,2) 起 2 行 1 列、勾选自动扩展的合并单元格（右侧 (0,3) 是 3 行数据的动态单元格，扩展后变成 3 行），被覆盖的 (1,2) 带隐藏值
        // 准备参数（正例）：(0,1) 是 3 行数据的动态单元格（第 1 列下移 2 行）；(1,1) 起 2 行 1 列的静态合并区域，被覆盖的 (2,1) 带隐藏值和背景色
        List<JSONObject> sheets = sheets(
                "{\"r\":0,\"c\":0,\"v\":{\"v\":\"#{sales.name}\",\"mc\":{\"r\":0,\"c\":0,\"rs\":2,\"cs\":1}}}",
                cell(0, 1, "#{sales.name}"),
                "{\"r\":0,\"c\":2,\"v\":{\"v\":\"分组\",\"auto\":\"1\",\"mc\":{\"r\":0,\"c\":2,\"rs\":2,\"cs\":1}}}",
                cell(0, 3, "#{sales.name}"),
                "{\"r\":1,\"c\":0,\"v\":{\"v\":\"隐藏A2\",\"mc\":{\"r\":0,\"c\":0}}}",
                "{\"r\":1,\"c\":1,\"v\":{\"v\":\"备注\",\"mc\":{\"r\":1,\"c\":1,\"rs\":2,\"cs\":1}}}",
                "{\"r\":1,\"c\":2,\"v\":{\"v\":\"隐藏C2\",\"mc\":{\"r\":0,\"c\":2}}}",
                "{\"r\":2,\"c\":1,\"v\":{\"v\":\"隐藏B3\",\"bg\":\"#00ff00\",\"mc\":{\"r\":1,\"c\":1}}}");
        mockData("sales", rowOf("name", "a"), rowOf("name", "b"), rowOf("name", "c"));

        // 调用
        expander(null).expand(sheets);

        // 断言：动态合并每行数据一个 2 行区域，自动扩展的区域变成 3 行，静态合并区域下移 2 行
        JSONObject sheet = sheets.get(0);
        assertEquals(JSON.parseObject("{\"0_0\":{\"r\":0,\"c\":0,\"rs\":2,\"cs\":1},\"2_0\":{\"r\":2,\"c\":0,\"rs\":2,\"cs\":1},"
                        + "\"4_0\":{\"r\":4,\"c\":0,\"rs\":2,\"cs\":1},\"0_2\":{\"r\":0,\"c\":2,\"rs\":3,\"cs\":1},"
                        + "\"3_1\":{\"r\":3,\"c\":1,\"rs\":2,\"cs\":1}}"),
                sheet.getJSONObject("config").getJSONObject("merge"));
        // 断言（反例）：起始格是动态、自动扩展的（区域形状已变、本列已按起始格扩展），隐藏的 A2、C2 不输出
        String output = sheet.getJSONArray("celldata").toJSONString();
        assertFalse(output.contains("隐藏A2"), output);
        assertFalse(output.contains("隐藏C2"), output);
        // 断言（正例）：静态合并的起始格下移到 (3,1)，隐藏的 B3 跟着下移到 (4,1)，值、背景色原样，mc 指向 (3,1)
        Map<String, JSONObject> cells = cells(sheet);
        assertEquals("备注", text(cells, 3, 1));
        assertEquals(JSON.parseObject("{\"v\":\"隐藏B3\",\"bg\":\"#00ff00\",\"mc\":{\"r\":3,\"c\":1}}"),
                cells.get("4,1").getJSONObject("v"));
        assertEquals(Arrays.asList("0,0", "2,0", "4,0", "0,1", "1,1", "2,1", "0,2", "0,3", "1,3", "2,3", "3,1", "4,1"),
                new ArrayList<>(cells.keySet()));
    }

    @Test
    public void testExpand_styledCellWithoutValue_ignoresAuto() {
        // 准备参数：无值、有背景色、勾选了自动扩展的 (0,0)，右侧是 3 行数据的动态单元格
        List<JSONObject> sheets = sheets(
                "{\"r\":0,\"c\":0,\"v\":{\"bg\":\"#ff0000\",\"auto\":\"1\"}}",
                cell(0, 1, "#{sales.name}"));
        mockData("sales", rowOf("name", "a"), rowOf("name", "b"), rowOf("name", "c"));

        // 调用
        expander(null).expand(sheets);

        // 断言：无值的单元格按普通静态单元格输出，不向下合并
        JSONObject sheet = sheets.get(0);
        Map<String, JSONObject> cells = cells(sheet);
        assertFalse(cells.get("0,0").getJSONObject("v").containsKey("mc"));
        assertTrue(sheet.getJSONObject("config").getJSONObject("merge").isEmpty());
        assertEquals("c", text(cells, 2, 1));
    }

    static String resource(String name) {
        try (java.io.InputStream in = AjExcelSheetExpanderTest.class.getResourceAsStream("/ajreport/excel/" + name)) {
            assertNotNull(in, name);
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }

    // ========== 动态单元格 ==========

    @Test
    public void testExpand_dynamicByRow_shiftsCellsBelow() {
        // 准备参数
        // 表头在第 0 行，占位符在第 1 行，“合计”在第 2 行
        List<JSONObject> sheets = sheets(
                cell(0, 0, "姓名"), cell(0, 1, "年龄"),
                cell(1, 0, "#{emp.name}"), cell(1, 1, "#{emp.age}"),
                cell(2, 0, "合计"));
        // mock 方法：数据集 emp 返回 3 行
        mockData("emp", rowOf("name", "张三", "age", 20), rowOf("name", "李四", "age", 30), rowOf("name", "王五", "age", 40));
        AjExcelSheetExpander expander = expander(null);

        // 调用
        expander.expand(sheets);

        // 断言：动态单元格按行向下展开，下方单元格下移
        Map<String, JSONObject> cells = cells(sheets.get(0));
        // 2 个表头 + 3 行 × 2 列 + 合计 = 9 个单元格
        assertEquals(9, cells.size());
        assertEquals("姓名", text(cells, 0, 0));
        assertEquals("张三", text(cells, 1, 0));
        assertEquals("李四", text(cells, 2, 0));
        assertEquals("王五", text(cells, 3, 0));
        assertEquals("20", text(cells, 1, 1));
        assertEquals("30", text(cells, 2, 1));
        assertEquals("40", text(cells, 3, 1));
        // 第 0 列已向下扩展 3 - 1 = 2 行：合计从第 2 行下移到第 4 行
        assertEquals("合计", text(cells, 4, 0));
        assertEquals("王五", text(cells, 3, 0)); // 原第 2 行的位置已被数据占用，合计不在第 2 行
        assertNotEquals("合计", text(cells, 2, 0));
        // 展开出来的单元格 m 与 v 一致
        assertEquals("张三", cells.get("1,0").getJSONObject("v").getString("m"));
        // 同一个数据集一次展开只取一次数
        verify(dataSetService, times(1)).getDataSetDataPage(eq("emp"), any());
    }

    @Test
    public void testExpand_dynamicColumnsAreIndependent() {
        // 准备参数
        // 第 0 列展开 3 行，第 1 列的“合计”不受第 0 列影响
        List<JSONObject> sheets = sheets(cell(0, 0, "#{emp.name}"), cell(1, 1, "底部"), cell(1, 0, "尾"));
        // mock 方法
        mockData("emp", rowOf("name", "a"), rowOf("name", "b"), rowOf("name", "c"));

        // 调用
        expander(null).expand(sheets);

        // 断言：各列独立展开
        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals("a", text(cells, 0, 0));
        assertEquals("c", text(cells, 2, 0));
        assertEquals("底部", text(cells, 1, 1)); // 第 1 列没有扩展，保持第 1 行
        assertEquals("尾", text(cells, 3, 0)); // 第 0 列扩展了 2 行：1 -> 3
    }

    @Test
    public void testExpand_textAroundPlaceholder_isKept_onlyFirstPlaceholderReplaced() {
        // 准备参数：占位符前后带文字，且同一占位符出现两次
        List<JSONObject> sheets = sheets(cell(0, 0, "姓名：#{emp.name}！#{emp.name}"));
        // mock 方法
        mockData("emp", rowOf("name", "张三"));

        // 调用
        expander(null).expand(sheets);

        // 同源：String.replace 会替换同一占位符的所有出现
        // 断言：前后文字保留，同一占位符的所有出现都被替换
        assertEquals("姓名：张三！张三", text(cells(sheets.get(0)), 0, 0));
    }

    @Test
    public void testExpand_nullAndBlankField_becomeEmptyString() {
        // 准备参数
        List<JSONObject> sheets = sheets(cell(0, 0, "#{emp.name}"));
        // mock 方法：三行，字段值分别为 null、字段不存在、空白文本
        mockData("emp", rowOf("name", null), rowOf("other", 1), rowOf("name", "  "));

        // 调用
        expander(null).expand(sheets);

        // 断言：三行都展开成空字符串
        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals(3, cells.size());
        assertEquals("", text(cells, 0, 0));
        assertEquals("", text(cells, 1, 0));
        assertEquals("", text(cells, 2, 0));
    }

    @Test
    public void testExpand_emptyDataset_cellVanishesAndNothingShifts() {
        // 准备参数
        List<JSONObject> sheets = sheets(cell(0, 0, "#{emp.name}"), cell(1, 0, "下面"));
        // mock 方法：数据集返回空列表
        mockData("emp");

        // 调用
        expander(null).expand(sheets);

        // 断言：动态单元格消失，下方单元格不下移
        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals(1, cells.size());
        assertEquals("下面", text(cells, 1, 0)); // 同源：数据集为空时，下方单元格不下移
    }

    @Test
    public void testExpand_invalidPlaceholder_keptAsStaticTextWithoutFetch() {
        // 没有 "."、字段为空，都不是合法占位符：原样输出，不取数
        List<JSONObject> sheets = sheets(cell(0, 0, "#{abc}"), cell(1, 0, "#{emp.}"), cell(2, 0, "}#{emp.name}"));

        // 调用
        expander(null).expand(sheets);

        // 断言：非法占位符原样输出，不取数
        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals("#{abc}", text(cells, 0, 0));
        assertEquals("#{emp.}", text(cells, 1, 0));
        assertEquals("}#{emp.name}", text(cells, 2, 0));
        Mockito.verifyNoInteractions(dataSetService);
    }

    // ========== 合并单元格 ==========

    @Test
    public void testExpand_staticMerge_positionAndMergeConfigFollowTheColumn() {
        // (0,0) 动态展开 2 行；(1,1) 无关；(2,0) 静态合并 2 行 1 列
        // 准备参数
        List<JSONObject> sheets = sheets(
                cell(0, 0, "#{emp.name}"),
                cell(2, 0, "合并", "\"mc\":{\"r\":2,\"c\":0,\"rs\":2,\"cs\":1}"));
        // mock 方法
        mockData("emp", rowOf("name", "a"), rowOf("name", "b"));

        // 调用
        expander(null).expand(sheets);

        // 断言：静态合并单元格随所在列下移，mc 与 config.merge 同步
        JSONObject sheet = sheets.get(0);
        Map<String, JSONObject> cells = cells(sheet);
        // 第 0 列扩展 2 - 1 = 1 行：合并单元格从第 2 行下移到第 3 行，mc.r 同步
        JSONObject merged = cells.get("3,0");
        assertNotNull(merged);
        assertEquals(3, merged.getJSONObject("v").getJSONObject("mc").getIntValue("r"));
        assertEquals(2, merged.getJSONObject("v").getJSONObject("mc").getIntValue("rs"));
        JSONObject mergeConfig = sheet.getJSONObject("config").getJSONObject("merge");
        assertEquals(new HashSet<>(Collections.singletonList("3_0")), mergeConfig.keySet());
        assertEquals(2, mergeConfig.getJSONObject("3_0").getIntValue("rs"));
    }

    @Test
    public void testExpand_dynamicMerge_eachRowOccupiesRsRows_sameQuirkAsSource() {
        // (1,0) 动态合并单元格，占 2 行；数据 2 行；(3,0) 在其下方
        // 准备参数
        List<JSONObject> sheets = sheets(
                cell(1, 0, "#{emp.name}", "\"mc\":{\"r\":1,\"c\":0,\"rs\":2,\"cs\":1}"),
                cell(3, 0, "结尾"));
        // mock 方法
        mockData("emp", rowOf("name", "a"), rowOf("name", "b"));

        // 调用
        expander(null).expand(sheets);

        // 断言：动态合并单元格每行占 rs 行，与源的行为一致
        JSONObject sheet = sheets.get(0);
        Map<String, JSONObject> cells = cells(sheet);
        // 第 j 行数据的位置是 cnt + r + rs * j：1、3
        assertEquals("a", text(cells, 1, 0));
        assertEquals("b", text(cells, 3, 0));
        assertEquals(1, cells.get("1,0").getJSONObject("v").getJSONObject("mc").getIntValue("r"));
        assertEquals(3, cells.get("3,0").getJSONObject("v").getJSONObject("mc").getIntValue("r"));
        assertEquals(new HashSet<>(Arrays.asList("1_0", "3_0")), sheet.getJSONObject("config").getJSONObject("merge").keySet());
        // 同源：列扩展行数记为 cnt + rs * 行数 - 1 = 3（严格应是 rs * 行数 - rs = 2），所以结尾从 3 下移到 6
        assertEquals("结尾", text(cells, 6, 0));
    }

    @Test
    public void testExpand_staticAuto_mergesDownByRightDynamicRows() {
        // 部门列 (1,0) 是静态扩展（auto=1），右侧 (1,1) 是动态单元格，数据 3 行
        // 准备参数
        List<JSONObject> sheets = sheets(
                cell(1, 0, "研发部", "\"auto\":\"1\""),
                cell(1, 1, "#{emp.name}"),
                cell(2, 0, "尾巴"));
        // mock 方法
        mockData("emp", rowOf("name", "a"), rowOf("name", "b"), rowOf("name", "c"));

        // 调用
        expander(null).expand(sheets);

        // 断言：静态扩展单元格按右侧动态行数向下合并
        JSONObject sheet = sheets.get(0);
        Map<String, JSONObject> cells = cells(sheet);
        // 右侧动态单元格 3 行 -> 静态单元格变为向下合并 3 行 1 列
        JSONObject dept = cells.get("1,0");
        assertEquals("研发部", dept.getJSONObject("v").getString("v"));
        JSONObject mc = dept.getJSONObject("v").getJSONObject("mc");
        assertEquals(3, mc.getIntValue("rs"));
        assertEquals(1, mc.getIntValue("cs"));
        assertEquals(1, mc.getIntValue("r"));
        assertEquals(0, mc.getIntValue("c"));
        assertEquals(new HashSet<>(Collections.singletonList("1_0")), sheet.getJSONObject("config").getJSONObject("merge").keySet());
        // 右侧 3 个值
        assertEquals("a", text(cells, 1, 1));
        assertEquals("b", text(cells, 2, 1));
        assertEquals("c", text(cells, 3, 1));
        // 第 0 列扩展 3 - 1 = 2 行：原来第 2 行的单元格下移到第 4 行
        assertEquals("尾巴", text(cells, 4, 0));
    }

    @Test
    public void testExpand_staticAuto_singleRightRow_staysUnmerged() {
        // 准备参数
        List<JSONObject> sheets = sheets(cell(1, 0, "研发部", "\"auto\":\"1\""), cell(1, 1, "#{emp.name}"));
        // mock 方法
        mockData("emp", rowOf("name", "only"));

        // 调用
        expander(null).expand(sheets);

        // 断言：右侧只有 1 行时不合并，config.merge 为空
        JSONObject dept = cells(sheets.get(0)).get("1,0");
        assertFalse(dept.getJSONObject("v").containsKey("mc"), "右侧只有 1 行时不合并");
        assertTrue(sheets.get(0).getJSONObject("config").getJSONObject("merge").isEmpty());
    }

    @Test
    public void testExpand_staticMergeAuto_rsReplacedByRightRows() {
        // (1,0) 静态合并扩展，原本合并 2 行；右侧 (1,1) 动态 3 行，(2,1) 静态
        // rows = 3（动态，size>1 取 size）+ 1（静态）= 4
        // 准备参数
        List<JSONObject> sheets = sheets(
                cell(1, 0, "组", "\"auto\":\"1\",\"mc\":{\"r\":1,\"c\":0,\"rs\":2,\"cs\":1}"),
                cell(1, 1, "#{emp.name}"),
                cell(2, 1, "静态"),
                cell(3, 0, "尾"));
        // mock 方法
        mockData("emp", rowOf("name", "a"), rowOf("name", "b"), rowOf("name", "c"));

        // 调用
        expander(null).expand(sheets);

        // 断言：合并行数被右侧行数取代，下方单元格按扩展行数下移
        JSONObject sheet = sheets.get(0);
        Map<String, JSONObject> cells = cells(sheet);
        JSONObject group = cells.get("1,0");
        assertEquals(4, group.getJSONObject("v").getJSONObject("mc").getIntValue("rs"));
        assertEquals(4, sheet.getJSONObject("config").getJSONObject("merge").getJSONObject("1_0").getIntValue("rs"));
        // 第 0 列扩展 cnt + rows - 原 rs = 4 - 2 = 2 行：尾从 3 下移到 5
        assertEquals("尾", text(cells, 5, 0));
        // 第 1 列：动态 3 行占 1..3，扩展 2 行，原第 2 行的静态单元格下移到第 4 行
        assertEquals("c", text(cells, 3, 1));
        assertEquals("静态", text(cells, 4, 1));
    }

    // ========== 数据集与查询参数 ==========

    @Test
    public void testExpand_twoDataSets_withQueryParams() {
        // 准备参数
        List<JSONObject> sheets = sheets(cell(0, 0, "#{a.x}"), cell(0, 1, "#{b.y}"));
        // mock 方法
        mockData("a", rowOf("x", "a1"), rowOf("x", "a2"));
        mockData("b", rowOf("y", "b1"));
        // 准备参数：为 a、b 配置各自的查询参数，另有未用到的 c
        AjExcelSheetExpander expander = expander("{\"a\":{\"year\":\"2024\"},\"b\":{\"dept\":\"R&D\"},\"c\":{\"unused\":1}}");

        // 调用
        expander.expand(sheets);

        // 断言：两个数据集各自展开
        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals("a1", text(cells, 0, 0));
        assertEquals("a2", text(cells, 1, 0));
        assertEquals("b1", text(cells, 0, 1));
        assertEquals(3, cells.size());
        // 每个数据集只拿到自己的查询参数
        verify(dataSetService).getDataSetDataPage("a", Collections.singletonMap("year", "2024"));
        verify(dataSetService).getDataSetDataPage("b", Collections.singletonMap("dept", "R&D"));
        verify(dataSetService, never()).getDataSetDataPage(eq("c"), any());
    }

    @Test
    public void testExpand_withoutSetParam_contextDataIsNull_withParamButNoEntry_isEmptyMap() {
        // 准备参数：没有查询参数
        List<JSONObject> sheets = sheets(cell(0, 0, "#{a.x}"));
        // mock 方法
        mockData("a", rowOf("x", "1"));
        // 调用
        expander(null).expand(sheets);
        // 断言：没有查询参数时，取数参数为 null
        verify(dataSetService).getDataSetDataPage("a", null);

        Mockito.clearInvocations(dataSetService);
        // 准备参数：配置了查询参数，但没有数据集 a 的条目
        sheets = sheets(cell(0, 0, "#{a.x}"));
        // 调用
        expander("{\"other\":{\"k\":\"v\"}}").expand(sheets);
        // 断言：取数参数为空 Map
        verify(dataSetService).getDataSetDataPage("a", new HashMap<>());
    }

    @Test
    public void testExpand_setCodeFilter_deniedSetIsNotFetchedAndKeptAsText() {
        // 准备参数
        List<JSONObject> sheets = sheets(cell(0, 0, "#{a.x}"), cell(0, 1, "#{secret.y}"));
        // mock 方法
        mockData("a", rowOf("x", "ok"));
        // 准备参数：数据集过滤器只放行 a
        AjExcelSheetExpander expander = new AjExcelSheetExpander(dataSetService, null, "a"::equals);

        // 调用
        expander.expand(sheets);

        // 断言：被拒绝的数据集不取数，占位符保留为文本
        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals("ok", text(cells, 0, 0));
        assertEquals("#{secret.y}", text(cells, 0, 1));
        verify(dataSetService, never()).getDataSetDataPage(eq("secret"), any());
    }

    @Test
    public void testExpand_mergedResultSerializesWithoutRefs() {
        // 合并信息与单元格共用同一个 mc 对象，序列化时不能出现 $ref
        // 准备参数
        List<JSONObject> sheets = sheets(
                cell(1, 0, "研发部", "\"auto\":\"1\""),
                cell(1, 1, "#{emp.name}"));
        // mock 方法
        mockData("emp", rowOf("name", "a"), rowOf("name", "b"));

        // 调用
        expander(null).expand(sheets);

        // 断言：序列化结果没有 $ref，重新解析后合并信息正确
        String json = JSON.toJSONString(sheets, SerializerFeature.DisableCircularReferenceDetect);
        assertFalse(json.contains("$ref"), json);
        JSONArray reparsed = JSON.parseArray(json);
        assertEquals(2, reparsed.getJSONObject(0).getJSONObject("config").getJSONObject("merge").getJSONObject("1_0").getIntValue("rs"));
    }

}
