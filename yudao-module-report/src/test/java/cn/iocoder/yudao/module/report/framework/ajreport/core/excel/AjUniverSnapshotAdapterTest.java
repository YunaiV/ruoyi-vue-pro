package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.hutool.core.io.resource.ResourceUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjUniverSnapshotReader}、{@link AjUniverSnapshotWriter}、{@link AjUniverSnapshotUtil} 的单元测试（上游跟进 AF.24）
 *
 * 往返判据不是「规范化后的 JSON 相等」，而是导出文件逐格相同：旧内容直接导出的 xlsx，与「旧内容 → 快照 → 内部模型」后导出的 xlsx，
 * 值、公式、样式、合并、行高列宽、图片、图表都一致，见 {@link AjXlsxAssert}
 *
 * @author 芋道源码
 */
class AjUniverSnapshotAdapterTest {

    /**
     * 样例快照：设计器保存的真实快照；带图表、图片、跨表公式的两张表；样式、边框、富文本、隐藏行；大量合并；冻结与公式；
     * 条件格式、数据验证、筛选与超链接；裁剪过的图片
     */
    static Stream<String> snapshotFixtures() {
        return Stream.of("ajreport/excel/univer-saved-snapshot.json", "ajreport/excel/snapshot/sales-chart-image.json",
                "ajreport/excel/snapshot/styles-rich.json", "ajreport/excel/snapshot/merged-tall.json",
                "ajreport/excel/snapshot/frozen-hidden-formula.json", "ajreport/excel/snapshot/features.json",
                "ajreport/excel/snapshot/cropped-image.json");
    }

    /**
     * 样例快照读成内部模型
     */
    static List<JSONObject> readSheets(String resource) {
        return AjUniverSnapshotReader.read(AjUniverSnapshotUtil.parse(ResourceUtil.readUtf8Str(resource)));
    }

    /**
     * 内部模型写成快照，并把公式放回 f：写出器只有预览这一种写法（公式格只带值，公式文本在 custom.ajFormula），
     * 放回之后与设计器保存的模板同形，可以再读一遍比较
     */
    private static JSONObject write(List<JSONObject> sheets) {
        JSONObject snapshot = AjUniverSnapshotWriter.writePreview(sheets);
        for (Object sheet : snapshot.getJSONObject("sheets").values()) {
            JSONObject cellData = ((JSONObject) sheet).getJSONObject("cellData");
            if (cellData == null) {
                continue;
            }
            for (Object row : cellData.values()) {
                for (Object item : ((JSONObject) row).values()) {
                    JSONObject cell = (JSONObject) item;
                    JSONObject custom = cell.getJSONObject("custom");
                    if (custom != null && custom.get(AjUniverSnapshotUtil.KEY_PREVIEW_FORMULA) != null) {
                        cell.put("f", custom.remove(AjUniverSnapshotUtil.KEY_PREVIEW_FORMULA));
                        if (custom.isEmpty()) {
                            cell.remove("custom");
                        }
                    }
                }
            }
        }
        return snapshot;
    }

    /**
     * 快照 → 内部模型 → 快照（JSON 文本）→ 内部模型
     */
    private static List<JSONObject> roundTrip(String resource) {
        String content = JSON.toJSONString(write(readSheets(resource)));
        return AjUniverSnapshotReader.read(AjUniverSnapshotUtil.parse(content));
    }

    @ParameterizedTest
    @MethodSource("snapshotFixtures")
    void testRoundTrip_exportedXlsxUnchanged(String resource) throws IOException {
        // 准备参数：同一份快照各读一次，导出会改写工作表对象
        byte[] expected = AjXlsExportUtil.toXlsxBytes(readSheets(resource));

        // 调用：读入、写出、再读入之后导出
        byte[] actual = AjXlsExportUtil.toXlsxBytes(roundTrip(resource));

        // 断言：逐格相同
        AjXlsxAssert.assertSameWorkbook(expected, actual, resource);
    }

    @ParameterizedTest
    @MethodSource("snapshotFixtures")
    void testRoundTrip_previewWorkbookUnchanged(String resource) throws IOException {
        // 准备参数：PDF、Word 用的工作簿（隐式对齐等口径与 xlsx 不同），重算公式后比较
        List<JSONObject> direct = readSheets(resource);
        List<JSONObject> converted = roundTrip(resource);
        AjXlsExportUtil.recalculateFormulas(direct);
        AjXlsExportUtil.recalculateFormulas(converted);

        // 调用
        byte[] expected;
        byte[] actual;
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook workbook = AjXlsExportUtil.buildPdfWorkbook(direct)) {
            expected = toBytes(workbook);
        }
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook workbook = AjXlsExportUtil.buildPdfWorkbook(converted)) {
            actual = toBytes(workbook);
        }

        // 断言
        AjXlsxAssert.assertSameWorkbook(expected, actual, resource);
    }

    private static byte[] toBytes(org.apache.poi.xssf.usermodel.XSSFWorkbook workbook) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        workbook.write(out);
        return out.toByteArray();
    }

    @ParameterizedTest
    @MethodSource("snapshotFixtures")
    void testRoundTrip_secondPassStable(String resource) {
        // 准备参数：第一遍 快照 → 内部模型 → 快照
        String first = JSON.toJSONString(write(readSheets(resource)));

        // 调用：第二、三遍
        String second = JSON.toJSONString(write(
                AjUniverSnapshotReader.read(AjUniverSnapshotUtil.parse(first))));
        String third = JSON.toJSONString(write(
                AjUniverSnapshotReader.read(AjUniverSnapshotUtil.parse(second))));

        // 断言：读回再写出不再变化（第一遍会把样式编号重排、把常规对齐写成显式对齐等，之后稳定）
        assertEquals(second, third, resource);
    }

    @Test
    void testRead_univerSavedSnapshot() {
        // 准备参数：真实 Univer 1.6.2 的 save() 结果（浏览器里编辑后保存，见 fable-delivery/progress.md）
        JSONObject snapshot = AjUniverSnapshotUtil.parse(ResourceUtil.readUtf8Str("ajreport/excel/univer-saved-snapshot.json"));

        // 调用
        List<JSONObject> sheets = AjUniverSnapshotReader.read(snapshot);

        // 断言：工作表
        assertEquals(1, sheets.size());
        JSONObject sheet = sheets.get(0);
        assertEquals("销售", sheet.getString("name"));
        assertEquals(30, sheet.getIntValue("row"));
        assertEquals(12, sheet.getIntValue("column"));
        assertEquals(23, sheet.getIntValue("defaultRowHeight"), "快照的 24 是整格间距，内部模型不含 1 像素网格线");
        assertEquals(87, sheet.getIntValue("defaultColWidth"));
        // 断言：查看设置回到第一个工作表
        assertEquals("landscape", sheet.getJSONObject("ajViewConfig").getString("pageOrientation"));
        assertTrue(sheet.getJSONObject("ajViewConfig").getBooleanValue("hideHeaders"));
        // 断言：合并，左上角带 rs、cs；被盖住的格在快照里没有内容，不补单元格
        JSONObject config = sheet.getJSONObject("config");
        assertEquals("{\"r\":0,\"c\":0,\"rs\":1,\"cs\":3}", com.alibaba.fastjson2.JSON.toJSONString(config.getJSONObject("merge").get("0_0")));
        assertEquals("{\"r\":0,\"c\":0,\"rs\":1,\"cs\":3}", com.alibaba.fastjson2.JSON.toJSONString(cell(sheet, 0, 0).getJSONObject("mc")));
        assertEquals(14, sheet.getJSONArray("celldata").size());
        // 断言：行高、列宽、隐藏行
        assertEquals(31, config.getJSONObject("rowlen").getIntValue("1"));
        assertEquals(139, config.getJSONObject("columnlen").getIntValue("2"));
        assertTrue(config.getJSONObject("rowhidden").containsKey("8"));
        // 断言：值、类型、样式
        JSONObject title = cell(sheet, 0, 0);
        assertEquals("销售明细", title.getString("v"));
        assertEquals(1, title.getIntValue("bl"));
        assertEquals(14, title.getIntValue("fs"));
        assertEquals(0, title.getIntValue("ht"), "Univer 的居中 2 是内部模型的 0");
        assertFalse(title.containsKey("vt"), "工作表默认垂直居中，是内部模型的缺省值，不写");
        assertEquals("#ddeeff", cell(sheet, 1, 1).getString("bg"));
        JSONObject amount = cell(sheet, 2, 2);
        assertEquals("#{sales.amount}", amount.getString("v"));
        assertEquals("#,##0.00", amount.getJSONObject("ct").getString("fa"));
        assertEquals("#ff0000", amount.getString("fc"));
        assertEquals("宋体", amount.getString("ff"));
        assertEquals(12.5, cell(sheet, 5, 0).getDoubleValue("v"));
        assertEquals("n", cell(sheet, 5, 0).getJSONObject("ct").getString("t"));
        assertEquals(Boolean.TRUE, cell(sheet, 5, 1).get("v"));
        assertEquals(1, cell(sheet, 5, 2).getIntValue("vt"), "靠上");
        assertEquals(2, cell(sheet, 5, 2).getIntValue("tb"), "自动换行");
        // 断言：扩展属性
        assertEquals("v", cell(sheet, 2, 0).getString("expand"));
        assertEquals("1", cell(sheet, 2, 0).getString("group"));
        assertEquals("1", cell(sheet, 3, 0).getString("auto"));
        // 断言：公式与计算链
        assertEquals("=SUM(B3:B3)", cell(sheet, 3, 1).getString("f"));
        assertEquals("=SUM(C3)", cell(sheet, 3, 2).getString("f"));
        assertEquals(2, sheet.getJSONArray("calcChain").size());
        // 断言：富文本
        assertEquals("[{\"v\":\"粗体\",\"bl\":1,\"fc\":\"#ff0000\"},{\"v\":\"普通\"}]",
                com.alibaba.fastjson2.JSON.toJSONString(cell(sheet, 6, 0).getJSONObject("ct").getJSONArray("s")));
        assertEquals("inlineStr", cell(sheet, 6, 0).getJSONObject("ct").getString("t"));
        // 断言：边框摊成单格条目，表头三格各四条边
        JSONArray borderInfo = config.getJSONArray("borderInfo");
        assertEquals(3, borderInfo.size());
        JSONObject border = borderInfo.getJSONObject(0).getJSONObject("value");
        assertEquals(1, border.getIntValue("row_index"));
        assertEquals(1, border.getJSONObject("l").getIntValue("style"));
        assertEquals("#000000", border.getJSONObject("b").getString("color"));
        // 断言：图片、图表，像素位置原样
        JSONObject image = (JSONObject) sheet.getJSONObject("images").values().iterator().next();
        assertTrue(image.getString("src").startsWith("data:image/png;base64,"));
        assertEquals(2, image.getJSONObject("default").getIntValue("width"));
        JSONObject chart = sheet.getJSONArray("chart").getJSONObject(0);
        assertEquals("chart_fx", chart.getString("chart_id"));
        assertEquals(374, chart.getIntValue("left"), "快照里缓存的 420 含行号栏的 46 像素；内部模型从 A1 的左上角算起");
        assertEquals(140, chart.getIntValue("top"), "同理，160 含列标栏的 20 像素");
        assertEquals(400, chart.getIntValue("width"));
        assertEquals("echarts|column|default", chart.getJSONObject("chartOptions").getString("chartAllType"));
    }

    @Test
    void testRead_univerSavedSnapshot_writeBackKeepsUniverContent() {
        // 准备参数
        JSONObject snapshot = AjUniverSnapshotUtil.parse(ResourceUtil.readUtf8Str("ajreport/excel/univer-saved-snapshot.json"));

        // 调用：读入再写出（预览走的路径，这里不展开数据）
        JSONObject written = write(
                AjUniverSnapshotReader.read(snapshot));

        // 断言：冻结、工作表默认样式、其他插件的资源、格式版本标记都还在
        AjUniverSnapshotUtil.validate(written);
        JSONObject sheet = written.getJSONObject("sheets").getJSONObject("s1");
        assertEquals(snapshot.getJSONObject("sheets").getJSONObject("s1").getJSONObject("freeze"), sheet.getJSONObject("freeze"));
        assertEquals(2, sheet.getJSONObject("defaultStyle").getIntValue("vt"));
        assertEquals(24, sheet.getIntValue("defaultRowHeight"));
        assertEquals(88, sheet.getIntValue("defaultColumnWidth"));
        assertEquals(snapshot.getJSONArray("resources").size(), written.getJSONArray("resources").size());
        assertEquals("landscape", written.getJSONObject("custom").getJSONObject("ajViewConfig").getString("pageOrientation"));
        // 断言：单元格、合并、行列与原快照一致（样式编号会重排，按样式内容比较）。
        // 这个工作表没有默认水平对齐，没设对齐的数值、逻辑值在 Univer 里按「常规」显示为靠右、居中；读入时把它写成显式的对齐
        //（导出才能与显示一致），所以写回后这些格多了显式的靠右（3）、居中（2），显示不变。比较前把原快照按同样的规则补上
        assertEquals(resolveStyles(snapshot, "s1", true), resolveStyles(written, "s1", false));
        assertEquals(mergeKeys(snapshot.getJSONObject("sheets").getJSONObject("s1").getJSONArray("mergeData")), mergeKeys(sheet.getJSONArray("mergeData")));
        assertEquals(snapshot.getJSONObject("sheets").getJSONObject("s1").getJSONObject("rowData"), sheet.getJSONObject("rowData"));
        assertEquals(snapshot.getJSONObject("sheets").getJSONObject("s1").getJSONObject("columnData"), sheet.getJSONObject("columnData"));
        // 断言：图片、图表的位置与内容不变
        JSONObject before = drawingData(snapshot);
        JSONObject after = drawingData(written);
        assertEquals(before.keySet(), after.keySet());
        for (String id : before.keySet()) {
            assertEquals(before.getJSONObject(id).getJSONObject("transform").getDoubleValue("left"),
                    after.getJSONObject(id).getJSONObject("transform").getDoubleValue("left"), id);
            assertEquals(before.getJSONObject(id).getJSONObject("transform").getDoubleValue("top"),
                    after.getJSONObject(id).getJSONObject("transform").getDoubleValue("top"), id);
            assertEquals(before.getJSONObject(id).getJSONObject("axisAlignSheetTransform").getJSONObject("from"),
                    after.getJSONObject(id).getJSONObject("axisAlignSheetTransform").getJSONObject("from"), id + " 的起点锚点");
            assertEquals(before.getJSONObject(id).get("data"), after.getJSONObject(id).get("data"), id);
            assertEquals(before.getJSONObject(id).get("source"), after.getJSONObject(id).get("source"), id);
        }
    }

    /**
     * 单元格矩阵里的样式编号换成样式内容，去掉 Univer 的展示缓存类字段，便于比较两份快照
     */
    private static String resolveStyles(JSONObject snapshot, String sheetId, boolean explicitGeneralAlign) {
        JSONObject styles = snapshot.getJSONObject("styles");
        JSONObject cellData = (JSONObject) AjUniverSnapshotUtil.copy(snapshot.getJSONObject("sheets").getJSONObject(sheetId).getJSONObject("cellData"));
        java.util.TreeMap<String, Object> sorted = new java.util.TreeMap<>();
        for (String r : cellData.keySet()) {
            JSONObject row = cellData.getJSONObject(r);
            for (String c : row.keySet()) {
                JSONObject cell = row.getJSONObject(c);
                JSONObject style = cell.get("s") instanceof String
                        ? (JSONObject) AjUniverSnapshotUtil.copy(styles.getJSONObject(cell.getString("s"))) : new JSONObject();
                style.remove("stf");
                if (explicitGeneralAlign && !style.containsKey("ht") && cell.get("v") != null && cell.getIntValue("t") != 1) {
                    style.put("ht", cell.getIntValue("t") == 3 ? 2 : 3);
                }
                if (!style.isEmpty()) {
                    cell.put("s", sorted(style));
                }
                cell.remove("si"); // 共享公式编号：读入时已还原成公式文本
                JSONObject document = cell.getJSONObject("p");
                if (document != null) { // 富文本只比较文字与文本区间
                    JSONObject body = document.getJSONObject("body");
                    cell.put("p", body.getString("dataStream") + body.getJSONArray("textRuns"));
                }
                sorted.put(r + "_" + c, new java.util.TreeMap<>(cell));
            }
        }
        return JSON.toJSONString(sorted);
    }

    /**
     * 对象的键逐层排序，比较时不受键顺序影响
     */
    private static Object sorted(Object value) {
        if (value instanceof java.util.Map) {
            java.util.TreeMap<String, Object> map = new java.util.TreeMap<>();
            for (java.util.Map.Entry<?, ?> entry : ((java.util.Map<?, ?>) value).entrySet()) {
                map.put(String.valueOf(entry.getKey()), sorted(entry.getValue()));
            }
            return map;
        }
        return value;
    }

    private static List<String> mergeKeys(JSONArray mergeData) {
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < mergeData.size(); i++) {
            JSONObject range = mergeData.getJSONObject(i);
            keys.add(range.get("startRow") + "," + range.get("endRow") + "," + range.get("startColumn") + "," + range.get("endColumn"));
        }
        return keys;
    }

    private static JSONObject drawingData(JSONObject snapshot) {
        for (Object item : snapshot.getJSONArray("resources")) {
            JSONObject resource = (JSONObject) item;
            if ("SHEET_DRAWING_PLUGIN".equals(resource.get("name"))) {
                return JSON.parseObject(resource.getString("data")).getJSONObject("s1").getJSONObject("data");
            }
        }
        return new JSONObject();
    }

    private static JSONObject cell(JSONObject sheet, int r, int c) {
        for (Object item : sheet.getJSONArray("celldata")) {
            JSONObject cell = (JSONObject) item;
            if (cell.getIntValue("r") == r && cell.getIntValue("c") == c) {
                return cell.getJSONObject("v");
            }
        }
        return fail("没有单元格 " + r + "," + c);
    }

    @Test
    void testWritePreview_formulaCellsCarryValuesOnly() {
        // 准备参数：公式格带重算后的值
        List<JSONObject> sheets = com.alibaba.fastjson2.JSON.parseArray("[{\"name\":\"s\",\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":3,\"m\":\"3\",\"f\":\"=1+2\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
                + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"#VALUE!\",\"m\":\"#VALUE!\",\"f\":\"=NOPE()\"}}]}]", JSONObject.class);

        // 调用
        JSONObject preview = AjUniverSnapshotWriter.writePreview(sheets);

        // 断言：预览不带公式，只有值，公式文本在 custom 里供查看
        JSONObject previewRow = preview.getJSONObject("sheets").getJSONObject("sheet-1").getJSONObject("cellData").getJSONObject("0");
        assertFalse(previewRow.getJSONObject("0").containsKey("f"));
        assertEquals("=1+2", previewRow.getJSONObject("0").getJSONObject("custom").getString("ajFormula"));
        assertEquals(3, previewRow.getJSONObject("0").getIntValue("v"));
        assertEquals("#VALUE!", previewRow.getJSONObject("1").getString("v"));
    }

    @Test
    void testRead_withoutSheetDefault_verticalBottom() {
        // 准备参数：Univer 里新加的工作表没有默认样式，没设置垂直对齐的单元格显示为靠下
        JSONObject snapshot = JSON.parseObject("{\"id\":\"w\",\"sheetOrder\":[\"a\"],\"styles\":{},\"custom\":{\"ajFormat\":{\"type\":\"univer\",\"version\":1}},"
                + "\"sheets\":{\"a\":{\"id\":\"a\",\"name\":\"A\",\"cellData\":{\"0\":{\"0\":{\"v\":\"x\",\"t\":1},\"1\":{\"v\":\"y\",\"t\":1,\"s\":{\"vt\":2}}}}}}}");

        // 调用
        List<JSONObject> sheets = AjUniverSnapshotReader.read(snapshot);

        // 断言：没设置的按 Univer 的靠下写成 2；显式居中写成 0（工作表没有默认居中，不能省，否则写回后会变成靠下）
        assertEquals(2, cell(sheets.get(0), 0, 0).getIntValue("vt"));
        assertEquals(0, cell(sheets.get(0), 0, 1).get("vt"));
        // 断言：水平对齐同理，这个工作表没有默认水平对齐：文本靠左是缺省不写
        assertFalse(cell(sheets.get(0), 0, 0).containsKey("ht"));
    }

    @Test
    void testRead_withoutSheetDefault_generalAlignByValueType() {
        // 准备参数：没有默认样式的工作表里，数值、逻辑值、文本都没设水平对齐；另一个工作表默认靠左（迁移来的、设计器新建的）
        String cells = "{\"0\":{\"0\":{\"v\":12.5,\"t\":2},\"1\":{\"v\":1,\"t\":3},\"2\":{\"v\":\"文本\",\"t\":1},\"3\":{\"v\":7,\"t\":2,\"s\":{\"ht\":1}}}}";
        JSONObject snapshot = JSON.parseObject("{\"id\":\"w\",\"sheetOrder\":[\"a\",\"b\"],\"styles\":{},\"custom\":{\"ajFormat\":{\"type\":\"univer\",\"version\":1}},"
                + "\"sheets\":{\"a\":{\"id\":\"a\",\"name\":\"A\",\"cellData\":" + cells + "},"
                + "\"b\":{\"id\":\"b\",\"name\":\"B\",\"defaultStyle\":{\"vt\":2,\"ht\":1},\"cellData\":" + cells + "}}}");

        // 调用
        List<JSONObject> sheets = AjUniverSnapshotReader.read(snapshot);

        // 断言：没有默认水平对齐时，数值靠右、逻辑值居中、文本不写（靠左）、显式靠左保留，导出与 Univer 里看到的一致
        assertEquals(2, cell(sheets.get(0), 0, 0).get("ht"));
        assertEquals(0, cell(sheets.get(0), 0, 1).get("ht"));
        assertFalse(cell(sheets.get(0), 0, 2).containsKey("ht"));
        assertEquals(1, cell(sheets.get(0), 0, 3).get("ht"));
        // 断言：工作表默认靠左时不换算，导出仍按没有设置处理
        assertFalse(cell(sheets.get(1), 0, 0).containsKey("ht"));
        assertFalse(cell(sheets.get(1), 0, 1).containsKey("ht"));
        assertEquals(1, cell(sheets.get(1), 0, 3).get("ht"));
    }

    @Test
    void testParse_invalid() {
        // 调用并断言：顶层是数组（如改造前的工作表数组）、没有格式版本标记、版本不认识、工作表缺失
        assertEquals("顶层不是 JSON 对象", assertThrows(IllegalArgumentException.class,
                () -> AjUniverSnapshotUtil.parse("[{\"name\":\"s\"}]")).getMessage());
        assertThrows(IllegalArgumentException.class, () -> AjUniverSnapshotUtil.parse("{bad"));
        assertThrows(IllegalArgumentException.class, () -> AjUniverSnapshotUtil.parse("\"text\""));
        assertThrows(IllegalArgumentException.class, () -> AjUniverSnapshotUtil.parse("{\"sheetOrder\":[\"a\"],\"sheets\":{\"a\":{}}}"));
        assertThrows(IllegalArgumentException.class, () -> AjUniverSnapshotUtil.parse(
                "{\"custom\":{\"ajFormat\":{\"type\":\"univer\",\"version\":2}},\"sheetOrder\":[\"a\"],\"sheets\":{\"a\":{}}}"));
        assertThrows(IllegalArgumentException.class, () -> AjUniverSnapshotUtil.parse(
                "{\"custom\":{\"ajFormat\":{\"type\":\"univer\",\"version\":1}},\"sheetOrder\":[\"a\",\"b\"],\"sheets\":{\"a\":{}}}"));
        assertThrows(IllegalArgumentException.class, () -> AjUniverSnapshotUtil.parse(
                "{\"custom\":{\"ajFormat\":{\"type\":\"univer\",\"version\":1}},\"sheetOrder\":[],\"sheets\":{}}"));
        // 断言：合法的最小快照
        assertNotNull(AjUniverSnapshotUtil.parse(
                "{\"custom\":{\"ajFormat\":{\"type\":\"univer\",\"version\":1}},\"sheetOrder\":[\"a\"],\"sheets\":{\"a\":{}}}"));
    }

    @Test
    void testShiftFormula() {
        // 调用并断言：相对引用平移，绝对引用、字符串、函数名、带引号的工作表名不动
        assertEquals("=A8*2", AjUniverSnapshotReader.shiftFormula("=A7*2", 1, 0));
        assertEquals("=SUM(C3:C9)+$B$1+B$1+$A3", AjUniverSnapshotReader.shiftFormula("=SUM(B2:B8)+$B$1+A$1+$A2", 1, 1));
        assertEquals("=IF(B2>0,\"A1\",LOG10(B2))", AjUniverSnapshotReader.shiftFormula("=IF(A1>0,\"A1\",LOG10(A1))", 1, 1));
        assertEquals("='Sheet A1'!B3+Sheet2!B3", AjUniverSnapshotReader.shiftFormula("='Sheet A1'!A2+Sheet2!A2", 1, 1));
        assertEquals("=#REF!+1", AjUniverSnapshotReader.shiftFormula("=A1+1", -1, 0));
        assertEquals("=A1", AjUniverSnapshotReader.shiftFormula("=A1", 0, 0));
        // 结构化引用里的列名不是单元格引用
        assertEquals("=SUM(Table1[Q1])+A2", AjUniverSnapshotReader.shiftFormula("=SUM(Table1[Q1])+A1", 1, 0));
    }

    @Test
    void testRoundTrip_rowColumnDefaultStyleIds() {
        // 准备参数：真实 Univer 快照上加整行样式、整列样式、工作表默认样式，都用样式编号；列样式与行样式内容相同、键的先后不同
        JSONObject snapshot = JSON.parseObject(ResourceUtil.readUtf8Str("ajreport/excel/univer-saved-snapshot.json"));
        String sheetId = snapshot.getJSONArray("sheetOrder").getString(0);
        JSONObject sheet = snapshot.getJSONObject("sheets").getJSONObject(sheetId);
        snapshot.getJSONObject("styles").put("wholeRowBg", JSON.parseObject("{\"bg\":{\"rgb\":\"#123456\"},\"bl\":1}"));
        snapshot.getJSONObject("styles").put("wholeColumnBg", JSON.parseObject("{\"bl\":1,\"bg\":{\"rgb\":\"#123456\"}}"));
        snapshot.getJSONObject("styles").put("sheetDefault", JSON.parseObject("{\"vt\":2,\"ht\":1,\"fs\":12}"));
        if (sheet.getJSONObject("rowData") == null) {
            sheet.put("rowData", new JSONObject());
        }
        if (sheet.getJSONObject("columnData") == null) {
            sheet.put("columnData", new JSONObject());
        }
        sheet.getJSONObject("rowData").put("40", JSON.parseObject("{\"s\":\"wholeRowBg\"}"));
        sheet.getJSONObject("rowData").put("41", JSON.parseObject("{\"s\":\"missing\",\"h\":30}"));
        sheet.getJSONObject("columnData").put("20", JSON.parseObject("{\"s\":\"wholeColumnBg\"}"));
        sheet.put("defaultStyle", "sheetDefault");

        // 调用：读成内部模型再写出（预览、模板两种）
        for (boolean preview : new boolean[]{true, false}) {
            List<JSONObject> internal = AjUniverSnapshotReader.read(snapshot);
            JSONObject written = preview ? AjUniverSnapshotWriter.writePreview(internal) : write(internal);

            // 断言：行、列、默认样式仍是编号，都能在新的样式表里查到，内容不变；内容相同的行列样式共用一个编号；查不到的编号去掉
            JSONObject styles = written.getJSONObject("styles");
            JSONObject out = written.getJSONObject("sheets").getJSONObject(sheetId);
            String rowStyle = out.getJSONObject("rowData").getJSONObject("40").getString("s");
            String columnStyle = out.getJSONObject("columnData").getJSONObject("20").getString("s");
            assertEquals(sorted(JSON.parseObject("{\"bg\":{\"rgb\":\"#123456\"},\"bl\":1}")), sorted(styles.get(rowStyle)));
            assertEquals(rowStyle, columnStyle, "内容相同的样式只存一份");
            assertTrue(out.get("defaultStyle") instanceof String, "默认样式仍是编号");
            assertEquals(sorted(JSON.parseObject("{\"vt\":2,\"ht\":1,\"fs\":12}")), sorted(styles.get(out.getString("defaultStyle"))));
            assertFalse(out.getJSONObject("rowData").getJSONObject("41").containsKey("s"));
            assertFalse(out.containsKey("ajStyleRef"));
            // 断言：快照里所有的样式编号都查得到
            for (Object row : out.getJSONObject("cellData").values()) {
                for (Object cell : ((JSONObject) row).values()) {
                    Object s = ((JSONObject) cell).get("s");
                    assertTrue(!(s instanceof String) || styles.containsKey(s), "单元格样式 " + s);
                }
            }
            // 断言：再读再写不变
            JSONObject again = write(AjUniverSnapshotReader.read(AjUniverSnapshotUtil.parse(JSON.toJSONString(write(internal)))));
            assertEquals(JSON.toJSONString(write(internal)), JSON.toJSONString(again));
        }
    }

    @Test
    void testRoundTrip_featureResourcesAndHyperlink() throws IOException {
        // 准备参数：带条件格式、数据验证、筛选三种资源的快照，F1 是带超链接的文本
        String resource = "ajreport/excel/snapshot/features.json";
        JSONObject snapshot = AjUniverSnapshotUtil.parse(ResourceUtil.readUtf8Str(resource));

        // 调用：读成内部模型再写出（预览走的路径）
        List<JSONObject> internal = readSheets(resource);
        JSONObject written = AjUniverSnapshotWriter.writePreview(internal);

        // 断言：三种资源原样带出
        for (String name : new String[]{"SHEET_CONDITIONAL_FORMATTING_PLUGIN", "SHEET_DATA_VALIDATION_PLUGIN", "SHEET_FILTER_PLUGIN"}) {
            assertEquals(resource(snapshot, name), resource(written, name), name);
        }
        assertEquals(3, resource(written, "SHEET_CONDITIONAL_FORMATTING_PLUGIN").getJSONArray("s1").size());
        assertEquals(3, resource(written, "SHEET_DATA_VALIDATION_PLUGIN").getJSONArray("s1").size());
        // 断言：超链接在内部模型里是普通文本（导出不变成富文本），写出后链接区间还在、覆盖整段文字
        JSONObject link = cell(readSheets(resource).get(0), 0, 5);
        assertEquals("官网", link.get("v"));
        assertNotEquals("inlineStr", link.getJSONObject("ct").getString("t"));
        JSONObject body = written.getJSONObject("sheets").getJSONObject("s1").getJSONObject("cellData").getJSONObject("0")
                .getJSONObject("5").getJSONObject("p").getJSONObject("body");
        assertEquals("官网\r\n", body.getString("dataStream"));
        JSONObject range = body.getJSONArray("customRanges").getJSONObject(0);
        assertEquals(0, range.getIntValue("startIndex"));
        assertEquals(1, range.getIntValue("endIndex"));
        assertEquals("https://example.com/a?b=1", range.getJSONObject("properties").getString("url"));
        // 断言：导出的 xlsx 里这一格是文本「官网」
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook(
                new java.io.ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(readSheets(resource))))) {
            assertEquals("官网", workbook.getSheetAt(0).getRow(0).getCell(5).getStringCellValue());
        }
    }

    @Test
    void testRoundTrip_croppedImage() throws IOException {
        // 准备参数：快照里裁剪过的图片：绘图项的位置是可见区域 120×60，裁剪框是整张图在四边各超出的像素（Univer 的口径）
        String resource = "ajreport/excel/snapshot/cropped-image.json";
        JSONObject drawing = drawingData(AjUniverSnapshotUtil.parse(ResourceUtil.readUtf8Str(resource))).getJSONObject("img1");
        assertEquals(120d, drawing.getJSONObject("transform").getDoubleValue("width"));
        assertEquals("{\"bottom\":30,\"left\":20,\"right\":60,\"top\":10}", JSON.toJSONString(sorted(drawing.getJSONObject("srcRect"))));

        // 调用
        List<JSONObject> sheets = readSheets(resource);

        // 断言：内部模型里是整张图 200×100 放在 (50,40)，可见区域是其中 (20,10) 起的 120×60
        JSONObject image = sheets.get(0).getJSONObject("images").getJSONObject("img1");
        assertEquals(200d, image.getJSONObject("default").getDoubleValue("width"));
        assertEquals(100d, image.getJSONObject("default").getDoubleValue("height"));
        assertEquals(50d, image.getJSONObject("default").getDoubleValue("left"));
        assertEquals(40d, image.getJSONObject("default").getDoubleValue("top"));
        assertEquals(120d, image.getJSONObject("crop").getDoubleValue("width"));
        assertEquals(20d, image.getJSONObject("crop").getDoubleValue("offsetLeft"));
        assertEquals(10d, image.getJSONObject("crop").getDoubleValue("offsetTop"));
        // 断言：写出后裁剪框不变
        assertEquals(sorted(drawing.getJSONObject("srcRect")),
                sorted(drawingData(AjUniverSnapshotWriter.writePreview(readSheets(resource))).getJSONObject("img1").getJSONObject("srcRect")));
        // 断言：导出的 xlsx 带裁剪比例
        byte[] exported = AjXlsExportUtil.toXlsxBytes(sheets);
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(exported))) {
            String description = AjXlsxAssert.describe(workbook);
            assertTrue(description.contains("l=\"10000\"") && description.contains("t=\"10000\"")
                    && description.contains("r=\"30000\"") && description.contains("b=\"30000\""), "导出的裁剪比例\n" + description);
        }
        // 断言：导出的文件再导入，裁剪仍在，再导出相同
        JSONObject imported = AjXlsxSnapshotImporter.importXlsx(exported);
        JSONObject importedDrawing = JSON.parseObject(((JSONObject) imported.getJSONArray("resources").get(0)).getString("data"))
                .getJSONObject("sheet-1").getJSONObject("data");
        JSONObject importedRect = ((JSONObject) importedDrawing.values().iterator().next()).getJSONObject("srcRect");
        assertEquals(20d, importedRect.getDoubleValue("left"), 0.01);
        assertEquals(60d, importedRect.getDoubleValue("right"), 0.01);
        AjXlsxAssert.assertSameWorkbook(exported, AjXlsExportUtil.toXlsxBytes(
                AjUniverSnapshotReader.read(imported)), "裁剪过的图片导出后再导入");
    }

    private static JSONObject resource(JSONObject snapshot, String name) {
        for (Object item : snapshot.getJSONArray("resources")) {
            if (name.equals(((JSONObject) item).get("name"))) {
                return JSON.parseObject(((JSONObject) item).getString("data"));
            }
        }
        return fail("没有资源 " + name);
    }

}
