package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_EXCEL_LAYOUT_UNSUPPORTED;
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

    @Test
    public void testExpand_horizontalMergedDynamic_coveredColumnsShiftWithIt() {
        // 准备参数：表一两层表头，数据行的姓名 (2,0) 横向合并 2 列（合并列），(2,2) 是成绩；
        // 表二（第二表头）在第 4 行，A、B、C 三列各一个表头，第 5 行是数据和引用表一成绩的合计
        List<JSONObject> sheets = sheets(
                cell(0, 0, "学生", "\"mc\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":2}"), cell(0, 2, "成绩"),
                cell(1, 0, "姓名", "\"mc\":{\"r\":1,\"c\":0,\"rs\":1,\"cs\":2}"), cell(1, 2, "分数"),
                cell(2, 0, "#{s.name}", "\"mc\":{\"r\":2,\"c\":0,\"rs\":1,\"cs\":2}"),
                "{\"r\":2,\"c\":1,\"v\":{\"mc\":{\"r\":2,\"c\":0}}}",
                cell(2, 2, "#{s.score}"),
                cell(4, 0, "班级"), cell(4, 1, "说明"), cell(4, 2, "人数"),
                cell(5, 1, "备注"), cell(5, 2, "=SUM(B3:C3)", "\"f\":\"=SUM(B3:C3)\""));
        // mock 方法：3 行数据
        mockData("s", rowOf("name", "a", "score", 10), rowOf("name", "b", "score", 20), rowOf("name", "c", "score", 30));

        // 调用
        expander(null).expand(sheets);

        // 断言：每行数据横向合并 2 列
        JSONObject sheet = sheets.get(0);
        Map<String, JSONObject> cells = cells(sheet);
        assertEquals(new HashSet<>(Arrays.asList("0_0", "1_0", "2_0", "3_0", "4_0")),
                sheet.getJSONObject("config").getJSONObject("merge").keySet());
        assertEquals("c", text(cells, 4, 0));
        // 断言：被合并覆盖的第 1 列与第 0、2 列同样下移 2 行，第二表头仍在同一行（源只下移第 0 列，「说明」留在第 4 行被遮住）
        assertEquals("班级", text(cells, 6, 0));
        assertEquals("说明", text(cells, 6, 1));
        assertEquals("人数", text(cells, 6, 2));
        assertEquals("备注", text(cells, 7, 1));
        assertFalse(cells.containsKey("4,1"), "第 4 行第 1 列在合并区域里，不应有单元格");
        // 断言：引用第 1 列的公式区域同样按扩展改写
        assertEquals("=SUM(B3:C5)", cells.get("7,2").getJSONObject("v").getString("f"));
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

    // ========== 上游跟进：字段名带点号、数值类型、公式引用 ==========

    @Test
    public void testExpand_fieldLabelWithDots_splitAtFirstDot() {
        // 准备参数：字段名本身带点号（未起别名的表前缀、函数表达式），以及普通别名、带前缀文本的占位符（上游跟进 UP-05）
        List<JSONObject> sheets = sheets(
                cell(0, 0, "#{s.t.name}"),
                cell(0, 1, "#{s.FROM_UNIXTIME(t.c/1000)}"),
                cell(0, 2, "#{s.alias_name}"),
                cell(0, 3, "时间：#{s.FROM_UNIXTIME(t.c/1000)}"));
        // mock 方法
        mockData("s", rowOf("t.name", "张三", "FROM_UNIXTIME(t.c/1000)", "2024-01-02 03:04:05", "alias_name", "别名"));

        // 调用
        expander(null).expand(sheets);

        // 断言：只按第一个点号切出数据集编码，其后整段是字段名；同一数据集只取一次
        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals("张三", text(cells, 0, 0));
        assertEquals("2024-01-02 03:04:05", text(cells, 0, 1));
        assertEquals("别名", text(cells, 0, 2));
        assertEquals("时间：2024-01-02 03:04:05", text(cells, 0, 3));
        verify(dataSetService, times(1)).getDataSetDataPage(eq("s"), any());
    }

    @Test
    public void testExpand_numericFields_writtenAsNumbersAndTextKept() {
        // 准备参数：同一组字段放在不同格式的单元格里（上游跟进 UP-30）
        List<JSONObject> sheets = sheets(
                cell(0, 0, "#{s.amount}"), // 没有格式：数值，常规显示
                cell(0, 1, "#{s.amount}", "\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"}"), // 数值格式：按格式显示
                cell(0, 2, "#{s.code}"), // 前导零的文本：保持文本
                cell(0, 3, "#{s.amount}", "\"ct\":{\"fa\":\"@\",\"t\":\"s\"}"), // 文本格式：保持文本
                cell(0, 4, "金额#{s.amount}"), // 带前后缀：文本
                cell(0, 5, "#{s.text}", "\"ct\":{\"fa\":\"0.0\",\"t\":\"n\"}"), // 数值格式下的数字文本：数值
                cell(0, 6, "#{s.big}")); // 超过 15 位有效数字：文本
        // mock 方法
        mockData("s",
                rowOf("amount", new BigDecimal("1234.5"), "code", "007", "text", "12", "big", new BigDecimal("1234567890123456.7")),
                rowOf("amount", 2000, "code", null, "text", "x", "big", 1L));

        // 调用
        expander(null).expand(sheets);

        // 断言：第一行
        Map<String, JSONObject> cells = cells(sheets.get(0));
        JSONObject number = cells.get("0,0").getJSONObject("v");
        assertEquals(1234.5, ((Number) number.get("v")).doubleValue());
        assertEquals("1234.5", number.getString("m"));
        assertEquals("n", number.getJSONObject("ct").getString("t"));
        assertEquals("General", number.getJSONObject("ct").getString("fa"));
        assertEquals("1,234.50", cells.get("0,1").getJSONObject("v").getString("m"));
        assertEquals("#,##0.00", cells.get("0,1").getJSONObject("v").getJSONObject("ct").getString("fa"));
        assertEquals("007", cells.get("0,2").getJSONObject("v").get("v"));
        assertNull(cells.get("0,2").getJSONObject("v").get("ct"));
        assertEquals("1234.5", cells.get("0,3").getJSONObject("v").get("v"));
        assertEquals("s", cells.get("0,3").getJSONObject("v").getJSONObject("ct").getString("t"));
        assertEquals("金额1234.5", cells.get("0,4").getJSONObject("v").get("v"));
        assertEquals(12L, cells.get("0,5").getJSONObject("v").get("v"));
        assertEquals("12.0", cells.get("0,5").getJSONObject("v").getString("m"));
        assertEquals("1234567890123456.7", cells.get("0,6").getJSONObject("v").get("v"));
        // 断言：第二行，整数存成整数；数值格式下的非数字文本、空值仍是文本
        assertEquals(2000L, cells.get("1,0").getJSONObject("v").get("v"));
        assertEquals("2000", cells.get("1,0").getJSONObject("v").getString("m"));
        assertEquals("", cells.get("1,2").getJSONObject("v").get("v"));
        assertEquals("x", cells.get("1,5").getJSONObject("v").get("v"));
        assertEquals(1L, cells.get("1,6").getJSONObject("v").get("v"));
    }

    @Test
    public void testExpand_largeIntegersAsDouble_highPrecisionKeptAsText() {
        // 准备参数：同一个金额占位符（数值格式）展开多行；另一列是文本格式（上游跟进 UP-30）
        List<JSONObject> sheets = sheets(cell(0, 0, "#{s.amount}", "\"ct\":{\"fa\":\"General\",\"t\":\"n\"}"),
                cell(0, 1, "#{s.amount}", "\"ct\":{\"fa\":\"@\",\"t\":\"s\"}"));
        // mock 方法：DECIMAL(20) 的 ±10^19（BigDecimal、BigInteger 两种 JDBC 类型）、真正超过 15 位有效数字的数、
        // double 溢出与下溢、Infinity、15 位整数、小数
        mockData("s",
                rowOf("amount", new BigDecimal("10000000000000000000")),
                rowOf("amount", new java.math.BigInteger("-10000000000000000000")),
                rowOf("amount", new BigDecimal("10000000000000000001")),
                rowOf("amount", new BigDecimal("1E+400")),
                rowOf("amount", new BigDecimal("1E-400")),
                rowOf("amount", Double.POSITIVE_INFINITY),
                rowOf("amount", new BigDecimal("999999999999999")),
                rowOf("amount", new BigDecimal("-0.000001")));

        // 调用
        expander(null).expand(sheets);

        // 断言：±10^19 超出 long 但 Excel 能准确表示，存成 double 数值，不溢出成负数
        Map<String, JSONObject> cells = cells(sheets.get(0));
        JSONObject positive = cells.get("0,0").getJSONObject("v");
        assertEquals(1e19, positive.get("v"));
        assertEquals("10000000000000000000", positive.getString("m")); // 常规格式显示完整数字（POI NumberToTextConverter）
        assertEquals("n", positive.getJSONObject("ct").getString("t"));
        assertEquals(-1e19, cells.get("1,0").getJSONObject("v").get("v"));
        // 断言：真正超过 15 位有效数字、double 溢出或下溢、Infinity 的保持原值文本
        assertEquals("10000000000000000001", cells.get("2,0").getJSONObject("v").get("v"));
        assertTrue(cells.get("3,0").getJSONObject("v").get("v") instanceof String);
        assertTrue(cells.get("4,0").getJSONObject("v").get("v") instanceof String);
        assertEquals("Infinity", cells.get("5,0").getJSONObject("v").get("v"));
        // 断言：15 位整数仍是整数，小数仍是数值
        assertEquals(999999999999999L, cells.get("6,0").getJSONObject("v").get("v"));
        assertEquals(-0.000001, ((Number) cells.get("7,0").getJSONObject("v").get("v")).doubleValue());
        // 断言：文本格式的列不变，仍为原值文本
        assertEquals("10000000000000000000", cells.get("0,1").getJSONObject("v").get("v"));
        assertEquals("s", cells.get("0,1").getJSONObject("v").getJSONObject("ct").getString("t"));
    }

    /**
     * 公式引用随展开改写的模板：A2 展开；A3 合计、A4 引用合计、B1 引用上方、B2 引用展开格本身、C3 跨两列的区域；第二个工作表跨表引用
     */
    private static List<JSONObject> formulaSheets() {
        String sheet1 = "{\"name\":\"明细\",\"config\":{},\"calcChain\":[{\"r\":2,\"c\":0,\"index\":0},{\"r\":3,\"c\":0,\"index\":0},"
                + "{\"r\":0,\"c\":1,\"index\":0},{\"r\":2,\"c\":2,\"index\":0}],\"celldata\":["
                + cell(0, 0, "金额") + "," + cell(1, 0, "#{s.amount}") + ","
                + "{\"r\":2,\"c\":0,\"v\":{\"v\":0,\"f\":\"=SUM(A2:A2)\"}},"
                + "{\"r\":3,\"c\":0,\"v\":{\"v\":0,\"f\":\"=A3*2\"}},"
                + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"金额\",\"f\":\"=A1\"}},"
                + "{\"r\":1,\"c\":1,\"v\":{\"v\":0,\"f\":\"=A2\"}},"
                + "{\"r\":2,\"c\":2,\"v\":{\"v\":0,\"f\":\"=SUM(A2:B2)\"}},"
                + "{\"r\":3,\"c\":2,\"v\":{\"v\":0,\"f\":\"=SUM(A3\"}}]}";
        String sheet2 = "{\"name\":\"汇总\",\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":0,\"f\":\"=SUM(明细!A2:A2)\"}},"
                + "{\"r\":1,\"c\":0,\"v\":{\"v\":0,\"f\":\"=明细!A3+A1\"}}]}";
        return new ArrayList<>(JSON.parseArray("[" + sheet1 + "," + sheet2 + "]").toJavaList(JSONObject.class));
    }

    private static String formula(Map<String, JSONObject> cells, int r, int c) {
        JSONObject cell = cells.get(r + "," + c);
        assertNotNull(cell, "(" + r + "," + c + ") 应该有单元格，实际有 " + cells.keySet());
        return cell.getJSONObject("v").getString("f");
    }

    @Test
    public void testExpand_formulaReferencesFollowExpandedRows() {
        // 准备参数：A2 展开 3 行（上游跟进 UP-30）
        List<JSONObject> sheets = formulaSheets();
        // mock 方法
        mockData("s", rowOf("amount", 10), rowOf("amount", 20), rowOf("amount", 30));

        // 调用
        expander(null).expand(sheets);

        // 断言：展开的数值
        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals(30L, cells.get("3,0").getJSONObject("v").get("v"));
        // 断言：下方的公式单元格下移 2 行；合计区间延伸到展开后的最后一行，引用合计的公式跟着下移
        assertEquals("=SUM(A2:A4)", formula(cells, 4, 0));
        assertEquals("=A5*2", formula(cells, 5, 0));
        // 断言：引用上方单元格、引用展开格本身（第一行）的公式不变
        assertEquals("=A1", formula(cells, 0, 1));
        assertEquals("=A2", formula(cells, 1, 1));
        // 断言：跨两列的区域取最晚的结束行；无法解析的公式原样保留
        assertEquals("=SUM(A2:B4)", formula(cells, 2, 2));
        assertEquals("=SUM(A3", formula(cells, 3, 2));
        // 断言：跨工作表引用按被引用工作表的扩展改写，本表引用不变
        Map<String, JSONObject> summary = cells(sheets.get(1));
        assertEquals("=SUM(明细!A2:A4)", formula(summary, 0, 0));
        assertEquals("=明细!A5+A1", formula(summary, 1, 0));
        // 断言：计算链的行号同公式单元格的新位置
        JSONArray calcChain = sheets.get(0).getJSONArray("calcChain");
        assertEquals(Arrays.asList(4, 5, 0, 2), calcChain.stream().map(o -> ((JSONObject) o).getInteger("r"))
                .collect(java.util.stream.Collectors.toList()));
    }

    @Test
    public void testExpand_formulaReferences_noRowsOrSingleRow_unchanged() {
        // 准备参数、mock 方法：数据集 0 行（展开格消失、下方不上移）
        List<JSONObject> empty = formulaSheets();
        mockData("s");
        expander(null).expand(empty);
        // 断言：没有扩展，公式与位置都不变
        Map<String, JSONObject> cells = cells(empty.get(0));
        assertEquals("=SUM(A2:A2)", formula(cells, 2, 0));
        assertEquals("=A3*2", formula(cells, 3, 0));
        assertEquals("=SUM(明细!A2:A2)", formula(cells(empty.get(1)), 0, 0));

        // 准备参数、mock 方法：数据集 1 行
        List<JSONObject> single = formulaSheets();
        mockData("s", rowOf("amount", 10));
        expander(null).expand(single);
        // 断言：1 行不扩展，公式与位置都不变
        cells = cells(single.get(0));
        assertEquals("=SUM(A2:A2)", formula(cells, 2, 0));
        assertEquals("=A3*2", formula(cells, 3, 0));
    }

    @Test
    public void testExpand_formulaReferences_mergedDynamicAndAutoCells() {
        // 准备参数：A2 是纵向合并 2 行的动态单元格；B2 是自动扩展的静态格，右侧 C2 动态；A6 合计 A2:A3，C6 合计 C2
        List<JSONObject> sheets = sheets(
                cell(1, 0, "#{s.v}", "\"mc\":{\"r\":1,\"c\":0,\"rs\":2,\"cs\":1}"),
                "{\"r\":2,\"c\":0,\"v\":{\"mc\":{\"r\":1,\"c\":0}}}",
                cell(1, 1, "分组", "\"auto\":\"1\""),
                cell(1, 2, "#{s.v}"),
                "{\"r\":5,\"c\":0,\"v\":{\"v\":0,\"f\":\"=SUM(A2:A3)\"}}",
                "{\"r\":5,\"c\":2,\"v\":{\"v\":0,\"f\":\"=SUM(C2:C2)\"}}");
        // mock 方法
        mockData("s", rowOf("v", 1), rowOf("v", 2));

        // 调用
        expander(null).expand(sheets);

        // 断言：合并的动态格每行占 2 行，A 列扩展 2 * 2 - 1 = 3 行（同源）；合计跟着下移，区间到展开后实际占到的最后一行（A5，
        // 第二行数据的合并 A4:A5），引用的 A3 在模板合并范围内，同样取实际的最后一行
        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals(2L, cells.get("3,0").getJSONObject("v").get("v"));
        assertEquals("=SUM(A2:A5)", formula(cells, 8, 0));
        // 断言：C 列扩展 1 行
        assertEquals("=SUM(C2:C3)", formula(cells, 6, 2));
    }

    /**
     * 展开后 A 列的公式单元格（按行号）：同一位置可能有合并留下的空格子，只取带公式的
     */
    private static String formulaInColumn(JSONObject sheet, int r, int c) {
        for (Object o : sheet.getJSONArray("celldata")) {
            JSONObject cell = (JSONObject) o;
            if (cell.getIntValue("r") == r && cell.getIntValue("c") == c && cell.getJSONObject("v").get("f") != null) {
                return cell.getJSONObject("v").getString("f");
            }
        }
        return fail("(" + r + "," + c + ") 应该有公式单元格");
    }

    @Test
    public void testExpand_formulaReferences_sheetNameCaseAndDuplicateNames() {
        // 准备参数：Data 表 A2 展开；Summary 表用小写的 data! 跨表引用；两个没有名称（默认名）的工作表各自展开不同行数（上游跟进 UP-30）
        String data = "{\"name\":\"Data\",\"celldata\":[" + cell(1, 0, "#{s.v}") + "]}";
        String summary = "{\"name\":\"Summary\",\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"v\":0,\"f\":\"=SUM(data!A2:A2)\"}}]}";
        String unnamed1 = "{\"celldata\":[" + cell(1, 0, "#{s.v}") + ",{\"r\":2,\"c\":0,\"v\":{\"v\":0,\"f\":\"=SUM(A2:A2)\"}}]}";
        String unnamed2 = "{\"celldata\":[" + cell(1, 0, "#{t.v}") + ",{\"r\":2,\"c\":0,\"v\":{\"v\":0,\"f\":\"=SUM(A2:A2)\"}}]}";
        List<JSONObject> sheets = new ArrayList<>(JSON.parseArray("[" + data + "," + summary + "," + unnamed1 + "," + unnamed2 + "]")
                .toJavaList(JSONObject.class));
        // mock 方法：s 3 行、t 2 行
        mockData("s", rowOf("v", 1), rowOf("v", 2), rowOf("v", 3));
        mockData("t", rowOf("v", 1), rowOf("v", 2));

        // 调用
        expander(null).expand(sheets);

        // 断言：跨表引用的表名大小写不同也按 Data 的扩展改写，表名原样保留
        assertEquals("=SUM(data!A2:A4)", formula(cells(sheets.get(1)), 0, 0));
        // 断言：两个默认名工作表各按自己的扩展改写，互不覆盖
        assertEquals("=SUM(A2:A4)", formula(cells(sheets.get(2)), 4, 0));
        assertEquals("=SUM(A2:A3)", formula(cells(sheets.get(3)), 3, 0));
    }

    @Test
    public void testExpand_formulaReferences_staticAutoMergeShrinkAndGrow() {
        // 准备参数：A2 是自动扩展的静态合并格（模板占 A2:A4），右侧 B2 动态；A5 引用合并起始格与整个合并范围
        String merged = cell(1, 0, "分组", "\"auto\":\"1\",\"mc\":{\"r\":1,\"c\":0,\"rs\":3,\"cs\":1}");
        String covered1 = "{\"r\":2,\"c\":0,\"v\":{\"mc\":{\"r\":1,\"c\":0}}}";
        String covered2 = "{\"r\":3,\"c\":0,\"v\":{\"mc\":{\"r\":1,\"c\":0}}}";
        String formulas = "{\"r\":4,\"c\":0,\"v\":{\"v\":0,\"f\":\"=COUNTA(A2:A2)+COUNTA(A2:A4)\"}}";
        // mock 方法：B2 只有 1 行，合并缩短为 1 行（A 列上移 2 行）
        List<JSONObject> shrink = sheets(merged, covered1, covered2, cell(1, 1, "#{s.v}"), formulas);
        mockData("s", rowOf("v", 1));
        expander(null).expand(shrink);
        // 断言：合计上移到第 3 行；引用合并范围的都落在实际的 A2，没有负的、倒序的行号
        assertEquals("=COUNTA(A2:A2)+COUNTA(A2:A2)", formulaInColumn(shrink.get(0), 2, 0));

        // mock 方法：B2 有 5 行，合并变长为 5 行（A 列下移 2 行）
        List<JSONObject> grow = sheets(merged, covered1, covered2, cell(1, 1, "#{s.v}"), formulas);
        mockData("s", rowOf("v", 1), rowOf("v", 2), rowOf("v", 3), rowOf("v", 4), rowOf("v", 5));
        expander(null).expand(grow);
        // 断言：合计下移到第 7 行；引用合并起始格的区间也延伸到实际的最后一行 A6
        assertEquals("=COUNTA(A2:A6)+COUNTA(A2:A6)", formulaInColumn(grow.get(0), 6, 0));
    }

    // ========== 上游跟进：展开超过工作表行数 ==========

    @Test
    public void testExpand_rowCount_coversExpandedMergesAndKeepsLargerTemplate() {
        // 准备参数：A1 动态、每行数据合并 2 行；模板行数 10，另有不带 row 的同样模板
        String dynamicMerge = cell(0, 0, "#{s.v}", "\"mc\":{\"r\":0,\"c\":0,\"rs\":2,\"cs\":1}");
        // mock 方法：s 有 100 行，A 列占到第 200 行（末行数据合并在 A199:A200，最后一个单元格在第 199 行）
        JSONObject[] rows = new JSONObject[100];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = rowOf("v", i);
        }
        mockData("s", rows);

        // 调用：模板行数 10，小于展开后占到的行数
        List<JSONObject> small = sheets(dynamicMerge);
        small.get(0).put("row", 10);
        expander(null).expand(small);
        // 断言：行数扩到末行合并的最后一行，不只到最后一个单元格
        assertEquals(198, small.get(0).getJSONArray("celldata").getJSONObject(99).getIntValue("r"));
        assertEquals(200, small.get(0).getIntValue("row"));

        // 调用：模板行数 1000，大于展开后占到的行数
        List<JSONObject> large = sheets(dynamicMerge);
        large.get(0).put("row", 1000);
        expander(null).expand(large);
        // 断言：保持模板的行数，留出的空白行照常显示
        assertEquals(1000, large.get(0).getIntValue("row"));

        // 调用：没有 row，按 Luckysheet 默认的 84 行比较
        List<JSONObject> missing = sheets(dynamicMerge);
        expander(null).expand(missing);
        // 断言：超过默认行数时写入
        assertEquals(200, missing.get(0).getIntValue("row"));

        // 调用：没有 row、展开后不超过默认行数
        List<JSONObject> fits = sheets(cell(0, 0, "a"), cell(83, 0, "b"));
        expander(null).expand(fits);
        // 断言：不写入 row，同源
        assertFalse(fits.get(0).containsKey("row"));
    }

    // ========== 上游 I9AKF7：延迟生成，与流式写出的结果同逐格展开、内存写出 ==========

    /**
     * 延迟生成、流式写出用的纯表格模板：两层带样式的表头（合并、边框、行高、列宽）、数值 / 文本 / 日期格式 / 前后缀的动态列、
     * 静态自动扩展列、纵向合并的动态列（不延迟）、表格下方的静态单元格与第二个数据集的表格
     */
    private static List<JSONObject> deferTemplate() {
        String json = "[{\"name\":\"明细\",\"status\":1,\"row\":40,\"config\":{"
                + "\"columnlen\":{\"0\":120,\"1\":90,\"3\":140},\"rowlen\":{\"0\":32,\"2\":24,\"12\":28},"
                + "\"borderInfo\":["
                + "{\"rangeType\":\"range\",\"borderType\":\"border-all\",\"style\":1,\"color\":\"#333333\",\"range\":[{\"row\":[0,2],\"column\":[0,5]}]},"
                + "{\"rangeType\":\"cell\",\"value\":{\"row_index\":4,\"col_index\":6,\"b\":{\"style\":2,\"color\":\"#ff0000\"}}}]},"
                + "\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"销售明细\",\"m\":\"销售明细\",\"bl\":1,\"fs\":16,\"ht\":0,\"bg\":\"#ffcc00\",\"mc\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":6}}},"
                + "{\"r\":0,\"c\":1,\"v\":{\"mc\":{\"r\":0,\"c\":0}}},"
                + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"地区\",\"m\":\"地区\",\"bl\":1}},"
                + "{\"r\":1,\"c\":1,\"v\":{\"v\":\"名称\",\"m\":\"名称\",\"bl\":1}},"
                + "{\"r\":1,\"c\":2,\"v\":{\"v\":\"金额\",\"m\":\"金额\",\"bl\":1,\"ht\":2}},"
                + "{\"r\":1,\"c\":3,\"v\":{\"v\":\"日期\",\"m\":\"日期\",\"bl\":1}},"
                + "{\"r\":1,\"c\":4,\"v\":{\"v\":\"说明\",\"m\":\"说明\",\"bl\":1}},"
                + "{\"r\":1,\"c\":5,\"v\":{\"v\":\"编号\",\"m\":\"编号\",\"bl\":1}},"
                // 静态自动扩展列：按右侧动态列的行数向下合并
                + "{\"r\":2,\"c\":0,\"v\":{\"v\":\"华东\",\"m\":\"华东\",\"auto\":\"1\",\"vt\":0}},"
                + "{\"r\":2,\"c\":1,\"v\":{\"v\":\"#{big.name}\",\"m\":\"#{big.name}\",\"fc\":\"#0000ff\"}},"
                + "{\"r\":2,\"c\":2,\"v\":{\"v\":\"#{big.amount}\",\"m\":\"#{big.amount}\",\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"},\"ht\":2}},"
                + "{\"r\":2,\"c\":3,\"v\":{\"v\":\"#{big.day}\",\"m\":\"#{big.day}\",\"ct\":{\"fa\":\"yyyy-MM-dd\",\"t\":\"d\"}}},"
                + "{\"r\":2,\"c\":4,\"v\":{\"v\":\"备注：#{big.memo}\",\"m\":\"备注：#{big.memo}\",\"tb\":\"2\"}},"
                + "{\"r\":2,\"c\":5,\"v\":{\"v\":\"#{big.code}\",\"m\":\"#{big.code}\",\"ct\":{\"fa\":\"@\",\"t\":\"s\"}}},"
                // 纵向合并的动态列（每行占 2 行，不延迟生成）
                + "{\"r\":2,\"c\":7,\"v\":{\"v\":\"#{sub.label}\",\"m\":\"#{sub.label}\",\"mc\":{\"r\":2,\"c\":7,\"rs\":2,\"cs\":1}}},"
                + "{\"r\":3,\"c\":7,\"v\":{\"mc\":{\"r\":2,\"c\":7}}},"
                // 表格下方：静态单元格（随扩展下移）、第二个数据集
                + "{\"r\":4,\"c\":0,\"v\":{\"v\":\"合计行（静态）\",\"m\":\"合计行（静态）\",\"it\":1}},"
                + "{\"r\":4,\"c\":6,\"v\":{\"v\":\"只有边框的右侧格\",\"m\":\"只有边框的右侧格\"}},"
                + "{\"r\":6,\"c\":1,\"v\":{\"v\":\"#{sub.label}\",\"m\":\"#{sub.label}\",\"bg\":\"#eeeeee\"}},"
                + "{\"r\":6,\"c\":2,\"v\":{\"v\":\"#{sub.value}\",\"m\":\"#{sub.value}\"}},"
                + "{\"r\":12,\"c\":0,\"v\":{\"v\":\"页脚\",\"m\":\"页脚\"}}"
                + "]}]";
        return new ArrayList<>(JSON.parseArray(json).toJavaList(JSONObject.class));
    }

    private void mockBigData(int bigRows) {
        List<JSONObject> big = new ArrayList<>();
        for (int i = 0; i < bigRows; i++) {
            JSONObject row = new JSONObject();
            row.put("name", "名称" + i);
            row.put("amount", i % 7 == 0 ? new BigDecimal(i + ".25") : (Object) (i * 3));
            row.put("day", "2026-11-" + String.format("%02d", i % 28 + 1));
            row.put("memo", i % 5 == 0 ? null : "第" + i + "行");
            row.put("code", String.format("%05d", i));
            big.add(row);
        }
        Mockito.when(dataSetService.getDataSetDataPage(eq("big"), any())).thenReturn(new PageResult<>(big, 0L));
        List<JSONObject> sub = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            JSONObject row = new JSONObject();
            row.put("label", "子" + i);
            row.put("value", i * 1.5);
            sub.add(row);
        }
        Mockito.when(dataSetService.getDataSetDataPage(eq("sub"), any())).thenReturn(new PageResult<>(sub, 0L));
    }

    private List<JSONObject> expandBig(boolean defer) {
        List<JSONObject> sheets = deferTemplate();
        new AjExcelSheetExpander(dataSetService, null, null).setDeferDynamicCells(defer).expand(sheets);
        return sheets;
    }

    private static XSSFWorkbook streamingXlsx(List<JSONObject> sheets) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        AjXlsExportUtil.writeXlsxStreaming(sheets, out);
        return new XSSFWorkbook(new ByteArrayInputStream(out.toByteArray()));
    }

    private static XSSFWorkbook inMemoryXlsx(List<JSONObject> sheets) throws IOException {
        return new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(sheets)));
    }

    @Test
    public void testExpand_deferred_materializeSameAsEager() {
        // 准备参数
        mockBigData(50);

        // 调用：不延迟、延迟后原位展开
        List<JSONObject> eager = expandBig(false);
        List<JSONObject> deferred = expandBig(true);
        long deferredCells = AjExcelSheetExpander.countDeferredCells(deferred);
        AjExcelSheetExpander.materialize(deferred);

        // 断言：5 个不合并的动态列 × 50 行延迟生成；纵向合并、第二个数据集的 2 列 × 3 行也延迟（各 3 行），合并的不延迟
        assertEquals(5 * 50 + 2 * 3, deferredCells);
        // 断言：原位展开后的工作表（celldata 顺序、合并、行数）与不延迟时完全相同
        assertEquals(JSON.toJSONString(eager, SerializerFeature.DisableCircularReferenceDetect),
                JSON.toJSONString(deferred, SerializerFeature.DisableCircularReferenceDetect));
        assertEquals(0, AjExcelSheetExpander.countDeferredCells(deferred));
    }

    @Test
    public void testExpand_deferred_streamingSameAsInMemory() throws IOException {
        // 准备参数：模板可流式写出；数据跨过刷盘间隔
        assertTrue(AjXlsExportUtil.isStreamable(deferTemplate()));
        mockBigData(2600);

        // 调用：原来的逐格展开 + 内存写出、延迟生成 + 流式写出
        try (XSSFWorkbook expected = inMemoryXlsx(expandBig(false));
             XSSFWorkbook actual = streamingXlsx(expandBig(true))) {
            // 断言：逐个单元格的值、显示文本、样式一致
            assertWorkbookEquals(expected, actual);
            // 断言：抽查几个位置
            Sheet sheet = actual.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.CHINA);
            assertEquals("名称2599", sheet.getRow(2 + 2599).getCell(1).getStringCellValue());
            assertEquals(CellType.NUMERIC, sheet.getRow(2 + 7).getCell(2).getCellType());
            assertEquals("7.25", formatter.formatCellValue(sheet.getRow(2 + 7).getCell(2)).replace(",", ""));
            assertEquals("00005", sheet.getRow(2 + 5).getCell(5).getStringCellValue());
            assertEquals("备注：", sheet.getRow(2 + 5).getCell(4).getStringCellValue());
            assertEquals("合计行（静态）", sheet.getRow(2 + 2600 + 1).getCell(0).getStringCellValue());
            assertTrue(sheet.getMergedRegions().contains(CellRangeAddress.valueOf("A3:A2602")));
        }
    }

    @Test
    public void testExpand_deferred_streamingBordersBeyondContentSameAsInMemory() throws IOException {
        // 准备参数：边框逐行叠加，范围远超内容（跨过刷盘间隔）、彼此交叠、有清除、有只落在空白位置的单格边框、有不合法的
        mockBigData(120);
        List<JSONObject> eager = expandBig(false);
        List<JSONObject> deferred = expandBig(true);
        for (List<JSONObject> sheets : Arrays.asList(eager, deferred)) {
            sheets.get(0).getJSONObject("config").put("borderInfo", JSON.parseArray("["
                    + "{\"rangeType\":\"range\",\"borderType\":\"border-all\",\"style\":1,\"color\":\"#333333\",\"range\":[{\"row\":[0,3500],\"column\":[0,3]}]},"
                    + "{\"rangeType\":\"range\",\"borderType\":\"border-outside\",\"style\":5,\"color\":\"#ff0000\",\"range\":[{\"row\":[10,2999],\"column\":[1,6]}]},"
                    + "{\"rangeType\":\"range\",\"borderType\":\"border-inside\",\"style\":2,\"range\":[{\"row\":[50,60],\"column\":[2,4]}]},"
                    + "{\"rangeType\":\"range\",\"borderType\":\"border-none\",\"range\":[{\"row\":[100,105],\"column\":[0,1]}]},"
                    + "{\"rangeType\":\"cell\",\"value\":{\"row_index\":3200,\"col_index\":8,\"t\":{\"style\":2,\"color\":\"#00ff00\"}}},"
                    + "{\"rangeType\":\"cell\",\"value\":{\"row_index\":20,\"col_index\":2,\"l\":{\"style\":99}}},"
                    + "{\"rangeType\":\"range\",\"borderType\":\"border-all\",\"range\":\"bad\"},"
                    + "{\"rangeType\":\"range\",\"borderType\":\"border-bottom\",\"style\":1,\"range\":[{\"row\":[4000,4001],\"column\":[0,0]}]}"
                    + "]"));
        }

        // 调用、断言：逐个单元格（含只有边框的行）的值、样式、行高与内存写出一致
        try (XSSFWorkbook expected = inMemoryXlsx(eager);
             XSSFWorkbook actual = streamingXlsx(deferred)) {
            assertWorkbookEquals(expected, actual);
            assertEquals(4001, actual.getSheetAt(0).getLastRowNum());
            assertEquals(BorderStyle.MEDIUM, actual.getSheetAt(0).getRow(3200).getCell(8).getCellStyle().getBorderTop());
        }
    }

    @Test
    public void testExpand_deferred_streamingHiddenRowsSameAsInMemory() throws IOException {
        // 准备参数：120 行数据展开后，数据在第 3..122 行，合计行 124、第二个表格 126..128、页脚 132（下标从 0 起为 123、125..127、131）；
        // 隐藏：有内容的数据行 5、两表之间的空白行 124、页脚前的空白行 129、页脚之后的空白行 200 与跨过刷盘间隔的 3000；
        // 空白行 124 另设行高（建出的隐藏行同非流式不设行高），不隐藏的空白行 122、128、130 不建
        mockBigData(120);
        List<JSONObject> eager = expandBig(false);
        List<JSONObject> deferred = expandBig(true);
        for (List<JSONObject> sheets : Arrays.asList(eager, deferred)) {
            JSONObject config = sheets.get(0).getJSONObject("config");
            config.put("rowhidden", JSON.parseObject("{\"5\":0,\"124\":0,\"129\":0,\"200\":0,\"3000\":0,\"bad\":0,\"-1\":0}"));
            config.getJSONObject("rowlen").put("5", 30);
            config.getJSONObject("rowlen").put("124", 40);
        }

        // 调用：原来的逐格展开 + 内存写出、延迟生成 + 流式写出
        try (XSSFWorkbook expected = inMemoryXlsx(eager);
             XSSFWorkbook actual = streamingXlsx(deferred)) {
            // 断言：逐行一致（含隐藏、行高、只建隐藏行的空白行）
            assertWorkbookEquals(expected, actual);
            Sheet sheet = actual.getSheetAt(0);
            assertEquals(3000, sheet.getLastRowNum());
            for (int r : new int[]{5, 124, 129, 200, 3000}) {
                assertTrue(sheet.getRow(r).getZeroHeight(), "隐藏行 " + r);
            }
            assertEquals("名称3", sheet.getRow(5).getCell(1).getStringCellValue());
            assertEquals(30f, sheet.getRow(5).getHeightInPoints());
            assertEquals(0, sheet.getRow(124).getPhysicalNumberOfCells());
            assertEquals(sheet.getDefaultRowHeightInPoints(), sheet.getRow(124).getHeightInPoints());
            assertFalse(sheet.getRow(4).getZeroHeight());
            // 断言：不隐藏的空白行不建
            assertNull(sheet.getRow(122));
            assertNull(sheet.getRow(128));
            assertNull(sheet.getRow(130));
            assertNull(sheet.getRow(201));
        }
        // 断言：PDF 的工作簿只隐藏最后一行之前的行（AjXlsPdfWriter 不画隐藏行，见 AjXlsExportUtil 的差异 12），之后的不建，不会多画空白行
        AjExcelSheetExpander.materialize(deferred);
        try (XSSFWorkbook pdf = AjXlsExportUtil.buildPdfWorkbook(deferred)) {
            assertEquals(131, pdf.getSheetAt(0).getLastRowNum());
            assertTrue(pdf.getSheetAt(0).getRow(5).getZeroHeight());
            assertTrue(pdf.getSheetAt(0).getRow(124).getZeroHeight());
            assertTrue(pdf.getSheetAt(0).getRow(129).getZeroHeight());
            assertFalse(pdf.getSheetAt(0).getRow(4).getZeroHeight());
        }
    }

    /**
     * 不能流式写出的模板：在 {@link #deferTemplate} 上加公式（同表整列求和、跨工作表引用）、富文本、嵌入图片、图表，
     * 以及第二个工作表里带公式的动态单元格（不延迟生成）
     */
    private static List<JSONObject> complexTemplate() {
        List<JSONObject> sheets = deferTemplate();
        JSONObject sheet = sheets.get(0);
        JSONArray cellData = sheet.getJSONArray("celldata");
        cellData.add(JSON.parseObject("{\"r\":4,\"c\":2,\"v\":{\"f\":\"=SUM(C3:C3)\",\"v\":0,\"m\":\"0\",\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"},\"bl\":1}}"));
        cellData.add(JSON.parseObject("{\"r\":12,\"c\":3,\"v\":{\"ct\":{\"fa\":\"General\",\"t\":\"inlineStr\",\"s\":[{\"v\":\"粗\",\"bl\":1},{\"v\":\"体\"}]}}}"));
        sheet.put("images", JSON.parseObject("{\"img\":{\"type\":\"3\",\"src\":\"data:image/png;base64,"
                + "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==\","
                + "\"default\":{\"left\":500,\"top\":30,\"width\":40,\"height\":20}}}"));
        sheet.put("chart", JSON.parseArray("[{\"chart_id\":\"c1\",\"width\":400,\"height\":250,\"left\":600,\"top\":0,"
                + "\"chartOptions\":{\"chart_id\":\"c1\",\"chartAllType\":\"echarts|column|default\",\"rangeTxt\":\"B2:C3\","
                + "\"rangeArray\":[{\"row\":[1,2],\"column\":[1,2]}],"
                + "\"rangeColCheck\":{\"exits\":true,\"range\":[0,0]},\"rangeRowCheck\":{\"exits\":true,\"range\":[0,0]},"
                + "\"defaultOption\":{\"title\":{\"show\":true,\"text\":\"金额\"},\"legend\":{\"show\":true}}}}]"));
        sheets.add(JSON.parseObject("{\"name\":\"汇总\",\"config\":{},\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"明细合计\",\"m\":\"明细合计\"}},"
                + "{\"r\":0,\"c\":1,\"v\":{\"f\":\"=SUM(明细!C3:C3)\",\"v\":0,\"m\":\"0\"}},"
                + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"#{sub.label}\",\"m\":\"#{sub.label}\"}},"
                + "{\"r\":1,\"c\":1,\"v\":{\"v\":\"#{sub.value}\",\"m\":\"#{sub.value}\",\"f\":\"=A2\"}}]}"));
        return sheets;
    }

    @Test
    public void testExpand_deferred_complexInMemorySameAsEager() throws IOException {
        // 准备参数：有公式、富文本、图片、图表，不能流式写出
        assertFalse(AjXlsExportUtil.isStreamable(complexTemplate()));
        mockBigData(300);

        // 调用：原来的逐格展开 + 内存写出、延迟生成 + 内存写出（建到哪一行才生成）
        List<JSONObject> eager = complexTemplate();
        new AjExcelSheetExpander(dataSetService, null, null).expand(eager);
        List<JSONObject> deferred = complexTemplate();
        new AjExcelSheetExpander(dataSetService, null, null).setDeferDynamicCells(true).expand(deferred);
        // 断言：不合并的动态列延迟生成；带公式的动态单元格（汇总!B2）不延迟，同公式一样逐个改写引用
        assertEquals(5 * 300 + 2 * 3 + 3, AjExcelSheetExpander.countDeferredCells(deferred));
        try (XSSFWorkbook expected = inMemoryXlsx(eager);
             XSSFWorkbook actual = inMemoryXlsx(deferred)) {
            // 断言：逐个单元格的值（公式单元格比公式文本）、样式、合并、行高列宽一致
            assertWorkbookEquals(expected, actual);
            // 断言：公式按展开后的数据改写、缓存值一致
            for (int i = 0; i < expected.getNumberOfSheets(); i++) {
                for (Row row : expected.getSheetAt(i)) {
                    for (Cell cell : row) {
                        if (cell.getCellType() != CellType.FORMULA) {
                            continue;
                        }
                        Cell other = actual.getSheetAt(i).getRow(cell.getRowIndex()).getCell(cell.getColumnIndex());
                        assertEquals(cell.getCachedFormulaResultType(), other.getCachedFormulaResultType());
                        assertEquals(String.valueOf(cell), String.valueOf(other));
                        if (cell.getCachedFormulaResultType() == CellType.NUMERIC) {
                            assertEquals(cell.getNumericCellValue(), other.getNumericCellValue(), 0.000001);
                        }
                    }
                }
            }
            Sheet detail = actual.getSheetAt(0);
            double total = 0;
            for (int r = 2; r < 2 + 300; r++) {
                total += detail.getRow(r).getCell(2).getNumericCellValue();
            }
            Cell sum = null;
            boolean richText = false;
            for (Row row : detail) {
                Cell amount = row.getCell(2);
                if (amount != null && amount.getCellType() == CellType.FORMULA) {
                    sum = amount;
                }
                Cell memo = row.getCell(3);
                richText |= memo != null && memo.getCellType() == CellType.STRING && "粗体".equals(memo.getStringCellValue());
            }
            assertNotNull(sum);
            assertEquals("SUM(C3:C302)", sum.getCellFormula());
            assertEquals(total, sum.getNumericCellValue(), 0.000001);
            assertEquals(total, actual.getSheetAt(1).getRow(0).getCell(1).getNumericCellValue(), 0.000001);
            assertTrue(richText);
            // 断言：图片、图表一致，图表的数据区域随展开延伸
            assertEquals(1, actual.getAllPictures().size());
            List<XSSFChart> expectedCharts = ((XSSFSheet) expected.getSheetAt(0)).getDrawingPatriarch().getCharts();
            List<XSSFChart> actualCharts = ((XSSFSheet) detail).getDrawingPatriarch().getCharts();
            assertEquals(1, actualCharts.size());
            assertEquals(expectedCharts.get(0).getCTChart().toString(), actualCharts.get(0).getCTChart().toString());
            assertTrue(actualCharts.get(0).getCTChart().toString().contains("$C$3:$C$302"));
        }
        // 断言：PDF 的工作簿同样直接按延迟生成的单元格建，与逐格展开时一致
        try (XSSFWorkbook expected = AjXlsExportUtil.buildPdfWorkbook(eager);
             XSSFWorkbook actual = AjXlsExportUtil.buildPdfWorkbook(deferred)) {
            assertWorkbookEquals(expected, actual);
        }
    }

    private static void assertWorkbookEquals(XSSFWorkbook expected, XSSFWorkbook actual) {
        assertEquals(expected.getNumberOfSheets(), actual.getNumberOfSheets());
        DataFormatter formatter = new DataFormatter(Locale.CHINA);
        for (int i = 0; i < expected.getNumberOfSheets(); i++) {
            Sheet e = expected.getSheetAt(i);
            Sheet a = actual.getSheetAt(i);
            assertEquals(e.getSheetName(), a.getSheetName());
            assertEquals(e.isSelected(), a.isSelected());
            assertEquals(new HashSet<>(e.getMergedRegions()), new HashSet<>(a.getMergedRegions()), "合并区域");
            for (int col = 0; col < 10; col++) {
                assertEquals(e.getColumnWidth(col), a.getColumnWidth(col), "列宽 " + col);
            }
            assertEquals(e.getLastRowNum(), a.getLastRowNum(), "最后一行");
            int compared = 0;
            for (int r = 0; r <= e.getLastRowNum(); r++) {
                Row er = e.getRow(r);
                Row ar = a.getRow(r);
                assertEquals(er == null, ar == null, "行 " + r);
                if (er == null) {
                    continue;
                }
                assertEquals(er.getHeightInPoints(), ar.getHeightInPoints(), "行高 " + r);
                assertEquals(er.getZeroHeight(), ar.getZeroHeight(), "隐藏 " + r);
                assertEquals(cellKeys(er), cellKeys(ar), "行 " + r + " 的单元格");
                for (Cell ec : er) {
                    Cell ac = ar.getCell(ec.getColumnIndex());
                    String where = ec.getAddress().formatAsString();
                    assertEquals(ec.getCellType(), ac.getCellType(), where);
                    assertEquals(formatter.formatCellValue(ec), formatter.formatCellValue(ac), where);
                    assertEquals(styleKey((XSSFCellStyle) ec.getCellStyle()), styleKey((XSSFCellStyle) ac.getCellStyle()), where);
                    compared++;
                }
            }
            assertTrue(compared > 0);
        }
    }

    private static Set<Integer> cellKeys(Row row) {
        Set<Integer> keys = new TreeSet<>();
        row.forEach(cell -> keys.add(cell.getColumnIndex()));
        return keys;
    }

    private static String styleKey(XSSFCellStyle style) {
        XSSFFont font = style.getFont();
        return Arrays.stream(new Object[]{style.getDataFormatString(), style.getAlignment(), style.getVerticalAlignment(),
                style.getWrapText(), style.getRotation(), style.getFillPattern(), hex(style.getFillForegroundColorColor()),
                style.getBorderLeft(), style.getBorderRight(), style.getBorderTop(), style.getBorderBottom(),
                hex(style.getBottomBorderXSSFColor()), font.getFontName(), font.getFontHeightInPoints(), font.getBold(),
                font.getItalic(), font.getStrikeout(), font.getUnderline(), hex(font.getXSSFColor())})
                .map(String::valueOf).collect(Collectors.joining("|"));
    }

    private static String hex(XSSFColor color) {
        return color == null ? null : color.getARGBHex();
    }

    // TODO @AI：AjExcelSheetExpander 所爱 的 Test 噢。DONE：（原 AjExcelSheetExpanderLayoutTest，并入为本类的 @Nested LayoutTest；用例测的都是 AjExcelSheetExpander 的展开）
    /**
     * {@link AjExcelSheetExpander} 的主从、横向扩展、分组与交叉表、条件隐藏行（类注释的差异 11，上游跟进 UP-F05）的单元测试；
     * 模板按上游 issue 的场景手写：I5YB0O 主从、IC1MSV 横向排列、IDP517 交叉表、IIB434 按条件隐藏行
     */
    @Nested
    class LayoutTest {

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

        private static List<JSONObject> sheets(String config, String... cells) {
            String json = "[{\"name\":\"Sheet1\",\"index\":\"1\",\"row\":20,\"column\":4,\"config\":" + config + ","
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

        private List<JSONObject> expand(List<JSONObject> sheets) {
            new AjExcelSheetExpander(dataSetService, null, null).expand(sheets);
            return sheets;
        }

        private static Map<String, JSONObject> cells(JSONObject sheet) {
            Map<String, JSONObject> map = new LinkedHashMap<>();
            for (Object o : sheet.getJSONArray("celldata")) {
                JSONObject cell = (JSONObject) o;
                assertNull(map.put(cell.getInteger("r") + "," + cell.getInteger("c"), cell), "位置重复：" + cell);
            }
            return map;
        }

        private static Object value(Map<String, JSONObject> cells, int r, int c) {
            JSONObject cell = cells.get(r + "," + c);
            assertNotNull(cell, "(" + r + "," + c + ") 应该有单元格，实际有 " + cells.keySet());
            return cell.getJSONObject("v").get("v");
        }

        private static List<JSONObject> salesRows() {
            return Arrays.asList(rowOf("region", "华东", "month", "1月", "amount", 10),
                    rowOf("region", "华东", "month", "2月", "amount", 20),
                    rowOf("region", "华北", "month", "1月", "amount", 5),
                    rowOf("region", "华东", "month", "1月", "amount", new BigDecimal("1.5")),
                    rowOf("region", "华南", "month", "2月", "amount", 7));
        }

        // ========== 主从（已可表达） ==========

        @Test
        public void testExpand_masterDetail_twoDataSets() {
            // 准备参数：I5YB0O 的主从——主表一行（家庭地址、成员数量），明细两行（姓名、年龄），下方还有备注
            mockData("family", rowOf("address", "XX 路 1 号", "members", 2));
            mockData("member", rowOf("name", "张三", "age", 10), rowOf("name", "李四", "age", 20));
            List<JSONObject> sheets = sheets("{}",
                    cell(0, 0, "家庭地址"), cell(0, 1, "#{family.address}"),
                    cell(1, 0, "家庭成员数量"), cell(1, 1, "#{family.members}"),
                    cell(2, 0, "姓名"), cell(2, 1, "年龄"),
                    cell(3, 0, "#{member.name}"), cell(3, 1, "#{member.age}"),
                    cell(5, 0, "备注"));

            // 调用
            Map<String, JSONObject> cells = cells(expand(sheets).get(0));

            // 断言：主表字段各一格，明细向下两行，备注随明细下移一行
            assertEquals("XX 路 1 号", value(cells, 0, 1));
            assertEquals(2L, ((Number) value(cells, 1, 1)).longValue());
            assertEquals("张三", value(cells, 3, 0));
            assertEquals("李四", value(cells, 4, 0));
            assertEquals(20L, ((Number) value(cells, 4, 1)).longValue());
            assertEquals("备注", value(cells, 6, 0));
        }

        // ========== 横向扩展 ==========

        @Test
        public void testExpand_horizontal_shiftsRightCellsAndMerges() {
            // 准备参数：IC1MSV 的横向排列——姓名、分数两行都横向扩展，右侧有「合计」和一个横向合并的静态单元格
            mockData("score", rowOf("name", "甲", "score", 80), rowOf("name", "乙", "score", 50),
                    rowOf("name", "丙", "score", 70));
            List<JSONObject> sheets = sheets("{\"merge\":{\"1_3\":{\"r\":1,\"c\":3,\"rs\":1,\"cs\":2}},\"columnlen\":{\"1\":120}}",
                    cell(0, 0, "姓名"), cell(0, 1, "#{score.name}", "\"expand\":\"h\""), cell(0, 2, "合计"),
                    cell(1, 0, "分数"), cell(1, 1, "#{score.score}", "\"expand\":\"h\""),
                    cell(1, 3, "说明", "\"mc\":{\"r\":1,\"c\":3,\"rs\":1,\"cs\":2}"),
                    cell(3, 1, "下方"));

            // 调用
            JSONObject sheet = expand(sheets).get(0);
            Map<String, JSONObject> cells = cells(sheet);

            // 断言：B..D 依次为三行数据，「合计」右移到 E，合并单元格右移到 F 并按新位置登记，下方不动
            assertEquals("甲", value(cells, 0, 1));
            assertEquals("乙", value(cells, 0, 2));
            assertEquals("丙", value(cells, 0, 3));
            assertEquals("合计", value(cells, 0, 4));
            assertEquals(50L, ((Number) value(cells, 1, 2)).longValue());
            assertEquals("说明", value(cells, 1, 5));
            JSONObject merge = sheet.getJSONObject("config").getJSONObject("merge");
            assertEquals(Collections.singleton("1_5"), merge.keySet());
            assertEquals(5, merge.getJSONObject("1_5").getIntValue("c"));
            assertEquals(5, cells.get("1,5").getJSONObject("v").getJSONObject("mc").getIntValue("c"));
            assertEquals("下方", value(cells, 3, 1));
            // 列数扩到实际占到的列数，扩展出的列沿用模板列宽
            assertEquals(7, sheet.getIntValue("column"));
            JSONObject columnLen = sheet.getJSONObject("config").getJSONObject("columnlen");
            assertEquals(120, columnLen.getIntValue("2"));
            assertEquals(120, columnLen.getIntValue("3"));
            assertFalse(columnLen.containsKey("4"));
        }

        @Test
        public void testExpand_horizontal_formulasBordersCoveredCells() throws Exception {
            // 准备参数：A1 横向扩展 3 格；同一行右侧 B1 常量 10、C1 =B1*2、D1:E1 横向合并（E1 带隐藏值）、F1:F2 跨行合并（F2 带隐藏值）；
            // 第 2 行没有横向扩展：A2 常量 5、C2 =B1+A2；第 3 行引用第 1 行：=C1、SUM(A1:A1)（跨行且各行右移不同的区域见 testExpand_horizontal_reshapedRangeRejected）
            mockData("score", rowOf("name", "甲"), rowOf("name", "乙"), rowOf("name", "丙"));
            String border = "\"borderInfo\":["
                    + "{\"rangeType\":\"cell\",\"value\":{\"row_index\":0,\"col_index\":1,\"l\":{\"style\":1,\"color\":\"#000000\"}}},"
                    + "{\"rangeType\":\"range\",\"borderType\":\"border-all\",\"style\":1,\"range\":[{\"row\":[0,0],\"column\":[1,2]}]},"
                    + "{\"rangeType\":\"range\",\"borderType\":\"border-all\",\"style\":1,\"range\":[{\"row\":[0,1],\"column\":[1,1]}]},"
                    + "{\"rangeType\":\"range\",\"borderType\":\"border-all\",\"range\":\"bad\"}]";
            List<JSONObject> sheets = sheets("{" + border + "}",
                    cell(0, 0, "#{score.name}", "\"expand\":\"h\""),
                    "{\"r\":0,\"c\":1,\"v\":{\"v\":10,\"m\":\"10\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}}",
                    "{\"r\":0,\"c\":2,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=B1*2\"}}",
                    cell(0, 3, "合并", "\"mc\":{\"r\":0,\"c\":3,\"rs\":1,\"cs\":2}"),
                    cell(0, 4, "隐藏E", "\"mc\":{\"r\":0,\"c\":3}"),
                    cell(0, 5, "跨行", "\"mc\":{\"r\":0,\"c\":5,\"rs\":2,\"cs\":1}"),
                    "{\"r\":1,\"c\":0,\"v\":{\"v\":5,\"m\":\"5\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}}",
                    "{\"r\":1,\"c\":2,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=B1+A2\"}}",
                    cell(1, 5, "隐藏F", "\"mc\":{\"r\":0,\"c\":5}"),
                    "{\"r\":2,\"c\":0,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=C1\"}}",
                    "{\"r\":2,\"c\":1,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=SUM(A1:A1)\"}}");
            sheets.get(0).put("calcChain", JSON.parseArray("[{\"r\":0,\"c\":2,\"index\":\"1\"},{\"r\":2,\"c\":0,\"index\":\"1\"}]"));

            // 调用
            JSONObject sheet = expand(sheets).get(0);
            Map<String, JSONObject> cells = cells(sheet);

            // 断言：A1..C1 为三行数据；常量、公式、合并整体右移 2 列，公式引用同一行右移后的常量（不是填进旧 B1 的数据）
            assertEquals("丙", value(cells, 0, 2));
            assertEquals(10, ((Number) value(cells, 0, 3)).intValue());
            assertEquals("=D1*2", formula(cells, 0, 4));
            // 断言：横向合并 D1:E1 → F1:G1，被覆盖的 G1 的 mc 指向新起始格；跨行合并 F1:F2 → H1:H2，下方被覆盖的 H2 跟随起始格
            JSONObject merge = sheet.getJSONObject("config").getJSONObject("merge");
            assertEquals(new HashSet<>(Arrays.asList("0_5", "0_7")), merge.keySet());
            assertEquals(2, merge.getJSONObject("0_5").getIntValue("cs"));
            assertEquals(5, cells.get("0,6").getJSONObject("v").getJSONObject("mc").getIntValue("c"));
            assertEquals(7, cells.get("1,7").getJSONObject("v").getJSONObject("mc").getIntValue("c"));
            assertEquals(0, cells.get("1,7").getJSONObject("v").getJSONObject("mc").getIntValue("r"));
            assertNull(cells.get("1,5"));
            // 断言：第 2、3 行不右移；交叉引用按被引用格所在行的右移改写
            assertEquals(5, ((Number) value(cells, 1, 0)).intValue());
            assertEquals("=D1+A2", formula(cells, 1, 2));
            assertEquals("=E1", formula(cells, 2, 0));
            assertEquals("=SUM(A1:C1)", formula(cells, 2, 1));
            // 断言：计算链、边框的列号同样右移；跨两行右移不同的选区边框、不合法的边框原样保留
            assertEquals(Arrays.asList(4, 0), Arrays.asList(sheet.getJSONArray("calcChain").getJSONObject(0).getIntValue("c"),
                    sheet.getJSONArray("calcChain").getJSONObject(1).getIntValue("c")));
            JSONArray borders = sheet.getJSONObject("config").getJSONArray("borderInfo");
            assertEquals(3, borders.getJSONObject(0).getJSONObject("value").getIntValue("col_index"));
            assertEquals("[3,4]", borders.getJSONObject(1).getJSONArray("range").getJSONObject(0).getString("column"));
            assertEquals("[1,1]", borders.getJSONObject(2).getJSONArray("range").getJSONObject(0).getString("column"));
            assertEquals("bad", borders.getJSONObject(3).getString("range"));

            // 调用、断言：导出 xlsx 的公式缓存值按右移后的位置计算（E1 = D1 * 2 = 20，C2 = D1 + A2 = 15），合并区域、边框在新位置
            try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(sheets)))) {
                Sheet xlsx = workbook.getSheetAt(0);
                assertEquals(20, xlsx.getRow(0).getCell(4).getNumericCellValue());
                assertEquals(15, xlsx.getRow(1).getCell(2).getNumericCellValue());
                assertTrue(xlsx.getMergedRegions().contains(CellRangeAddress.valueOf("F1:G1")));
                assertTrue(xlsx.getMergedRegions().contains(CellRangeAddress.valueOf("H1:H2")));
                assertEquals(BorderStyle.THIN, xlsx.getRow(0).getCell(3).getCellStyle().getBorderLeft());
                assertEquals(BorderStyle.THIN, xlsx.getRow(0).getCell(4).getCellStyle().getBorderTop());
            }
        }

        @Test
        public void testExpand_horizontal_crossRowMergeShiftsSpannedRows() throws Exception {
            // 准备参数：A1 横向扩展 3 格；B1:B2 跨两行合并（常量 10）；第 2 行没有横向扩展，D2 是独立的值、E2 =B1，B2 左边框
            //（Codex codex-f05-cross-row 的场景：合并区域右移到 D1:D2 后，第 2 行原来的 D2 被盖住）
            mockData("score", rowOf("score", 80), rowOf("score", 50), rowOf("score", 70));
            List<JSONObject> sheets = sheets("{\"merge\":{\"0_1\":{\"r\":0,\"c\":1,\"rs\":2,\"cs\":1}},\"borderInfo\":["
                            + "{\"rangeType\":\"cell\",\"value\":{\"row_index\":1,\"col_index\":1,\"l\":{\"style\":1,\"color\":\"#000000\"}}}]}",
                    cell(0, 0, "#{score.score}", "\"expand\":\"h\""),
                    "{\"r\":0,\"c\":1,\"v\":{\"v\":10,\"m\":\"10\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"},\"mc\":{\"r\":0,\"c\":1,\"rs\":2,\"cs\":1}}}",
                    "{\"r\":1,\"c\":1,\"v\":{\"mc\":{\"r\":0,\"c\":1}}}",
                    cell(1, 3, "在第二行的独立值"),
                    "{\"r\":1,\"c\":4,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=B1\"}}");

            // 调用
            JSONObject sheet = expand(sheets).get(0);
            Map<String, JSONObject> cells = cells(sheet);

            // 断言：合并区域右移到 D1:D2；它跨到的第 2 行，原来在 B 列及右侧的单元格同样右移 2 列，不被盖住；公式、边框同样右移
            JSONObject merge = sheet.getJSONObject("config").getJSONObject("merge");
            assertEquals(Collections.singleton("0_3"), merge.keySet());
            assertEquals(2, merge.getJSONObject("0_3").getIntValue("rs"));
            assertNull(cells.get("1,3"));
            assertEquals("在第二行的独立值", value(cells, 1, 5));
            assertEquals("=D1", formula(cells, 1, 6));
            assertEquals(3, sheet.getJSONObject("config").getJSONArray("borderInfo").getJSONObject(0)
                    .getJSONObject("value").getIntValue("col_index"));

            // 调用、断言：导出 xlsx 同样（合并 D1:D2、F2 的值还在、G2 = D1 = 10）
            try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(sheets)))) {
                Sheet xlsx = workbook.getSheetAt(0);
                assertTrue(xlsx.getMergedRegions().contains(CellRangeAddress.valueOf("D1:D2")));
                assertEquals("在第二行的独立值", xlsx.getRow(1).getCell(5).getStringCellValue());
                assertEquals(10, xlsx.getRow(1).getCell(6).getNumericCellValue());
                assertEquals(BorderStyle.THIN, xlsx.getRow(1).getCell(3).getCellStyle().getBorderLeft());
            }
        }

        @Test
        public void testExpand_horizontal_reshapedRangeRejected() {
            // 准备参数：A1 横向扩展 3 格（80、50、70），B1 = 10、B2 = 5，C3 引用 B1:B2；B1 右移到 D1、B2 不动，区域不再是矩形
            //（Codex codex-f05-reshaped-range 的场景：原公式保留时读到 A1 扩展出的 50，算成 55 而不是 15）
            mockData("score", rowOf("score", 80), rowOf("score", 50), rowOf("score", 70));
            for (String f : Arrays.asList("=SUM(B1:B2)", "=INDEX(B1:B2,2)")) {
                List<JSONObject> sheets = sheets("{}",
                        cell(0, 0, "#{score.score}", "\"expand\":\"h\""),
                        "{\"r\":0,\"c\":1,\"v\":{\"v\":10,\"m\":\"10\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}}",
                        "{\"r\":1,\"c\":1,\"v\":{\"v\":5,\"m\":\"5\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}}",
                        "{\"r\":2,\"c\":2,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"" + f + "\"}}");

                // 调用，并断言：明确报错，不静默返回旧公式
                ServiceException ex = assertThrows(ServiceException.class, () -> expand(sheets));
                assertEquals(AJ_EXCEL_LAYOUT_UNSUPPORTED.getCode(), ex.getCode());
                assertEquals("模板暂不支持：公式 " + f + " 引用的区域 B1:B2 横向扩展后各行错位，请调整模板后重试", ex.getMessage());
            }
        }

        @Test
        public void testExpand_horizontal_crossRowMergeOverlapsOwnExpansionRejected() {
            // 准备参数：A1 横向扩展 3 格使 B1:B2 合并右移到 D1:D2；第 2 行 A2 自身横向扩展
            mockData("score", rowOf("score", 80), rowOf("score", 50), rowOf("score", 70));
            mockData("five", rowOf("n", 1), rowOf("n", 2), rowOf("n", 3), rowOf("n", 4), rowOf("n", 5));
            mockData("two", rowOf("n", 1), rowOf("n", 2));
            String merge = "{\"merge\":{\"0_1\":{\"r\":0,\"c\":1,\"rs\":2,\"cs\":1}}}";
            String mergeStart = "{\"r\":0,\"c\":1,\"v\":{\"v\":10,\"m\":\"10\",\"mc\":{\"r\":0,\"c\":1,\"rs\":2,\"cs\":1}}}";
            String covered = "{\"r\":1,\"c\":1,\"v\":{\"mc\":{\"r\":0,\"c\":1}}}";

            // 调用、断言：A2 扩 5 格到 A2:E2，第 4 格 D2 落进合并区域 D1:D2，明确报错（不吞值）
            ServiceException ex = assertThrows(ServiceException.class, () -> expand(sheets(merge,
                    cell(0, 0, "#{score.score}", "\"expand\":\"h\""), mergeStart, covered,
                    cell(1, 0, "#{five.n}", "\"expand\":\"h\""))));
            assertEquals(AJ_EXCEL_LAYOUT_UNSUPPORTED.getCode(), ex.getCode());
            assertEquals("模板暂不支持：A2 横向扩展后与合并区域 B1:B2 重叠，请调整模板后重试", ex.getMessage());
            // 调用、断言：合并区域不右移时，A2 扩到 B2 同样被盖住，同样报错
            assertThrows(ServiceException.class, () -> expand(sheets(merge, mergeStart, covered,
                    cell(1, 0, "#{five.n}", "\"expand\":\"h\""))));

            // 调用、断言：A2 只扩 2 格到 A2:B2，在右移后的 D1:D2 左侧，不重叠，照常展开
            JSONObject sheet = expand(sheets(merge, cell(0, 0, "#{score.score}", "\"expand\":\"h\""), mergeStart, covered,
                    cell(1, 0, "#{two.n}", "\"expand\":\"h\""))).get(0);
            Map<String, JSONObject> cells = cells(sheet);
            assertEquals(Collections.singleton("0_3"), sheet.getJSONObject("config").getJSONObject("merge").keySet());
            assertEquals(1, ((Number) value(cells, 1, 0)).intValue());
            assertEquals(2, ((Number) value(cells, 1, 1)).intValue());
        }

        private static String formula(Map<String, JSONObject> cells, int r, int c) {
            JSONObject cell = cells.get(r + "," + c);
            assertNotNull(cell, "(" + r + "," + c + ") 应该有单元格，实际有 " + cells.keySet());
            return cell.getJSONObject("v").getString("f");
        }

        // ========== 分组与交叉表 ==========

        @Test
        public void testExpand_crossTab() {
            // 准备参数：IDP517 的交叉表——月份横向分组、地区纵向分组、金额在交叉处；下方 B、C 列的说明在交叉表覆盖的列，D 列不在
            mockData("sales", salesRows().toArray(new JSONObject[0]));
            List<JSONObject> sheets = sheets("{}",
                    cell(0, 0, "地区"), cell(0, 1, "#{sales.month}", "\"expand\":\"h\",\"group\":\"1\""),
                    cell(1, 0, "#{sales.region}", "\"group\":\"1\""), cell(1, 1, "#{sales.amount}"),
                    cell(3, 0, "合计行"), cell(3, 1, "说明B"), cell(3, 2, "说明C"), cell(3, 3, "说明D"));

            // 调用
            Map<String, JSONObject> cells = cells(expand(sheets).get(0));

            // 断言：表头 1月、2月；地区按出现顺序；交叉处为求和，没有数据的格子为空
            assertEquals("1月", value(cells, 0, 1));
            assertEquals("2月", value(cells, 0, 2));
            assertEquals("华东", value(cells, 1, 0));
            assertEquals("华北", value(cells, 2, 0));
            assertEquals("华南", value(cells, 3, 0));
            assertEquals(11.5, ((Number) value(cells, 1, 1)).doubleValue());
            assertEquals(20L, ((Number) value(cells, 1, 2)).longValue());
            assertEquals(5L, ((Number) value(cells, 2, 1)).longValue());
            assertEquals("", value(cells, 2, 2));
            assertEquals("", value(cells, 3, 1));
            assertEquals(7L, ((Number) value(cells, 3, 2)).longValue());
            // 下方：A、B、C 列随交叉表下移两行，D 列不在交叉表覆盖的列里、不动
            assertEquals("合计行", value(cells, 5, 0));
            assertEquals("说明B", value(cells, 5, 1));
            assertEquals("说明C", value(cells, 5, 2));
            assertEquals("说明D", value(cells, 3, 3));
        }

        @Test
        public void testExpand_groupedVerticalSum() {
            // 准备参数：地区纵向分组，金额按地区汇总；左侧自动扩展的静态单元格按分组的行数合并
            mockData("sales", salesRows().toArray(new JSONObject[0]));
            List<JSONObject> sheets = sheets("{}",
                    cell(0, 0, "销售", "\"auto\":\"1\""), cell(0, 1, "#{sales.region}", "\"group\":\"1\""),
                    cell(0, 2, "#{sales.amount}"));

            // 调用
            JSONObject sheet = expand(sheets).get(0);
            Map<String, JSONObject> cells = cells(sheet);

            // 断言：三个地区三行，金额为各地区之和；自动扩展的单元格合并 3 行（不是数据集的 5 行）
            assertEquals("华东", value(cells, 0, 1));
            assertEquals(31.5, ((Number) value(cells, 0, 2)).doubleValue());
            assertEquals(5L, ((Number) value(cells, 1, 2)).longValue());
            assertEquals(7L, ((Number) value(cells, 2, 2)).longValue());
            assertEquals(3, cells.get("0,0").getJSONObject("v").getJSONObject("mc").getIntValue("rs"));
            assertEquals(7, cells.size());
        }

        // ========== 条件隐藏行 ==========

        @Test
        public void testExpand_hideIf() {
            // 准备参数：IIB434 的按条件隐藏行——分数低于 60 的行隐藏；另一张表按地区汇总，金额为 5 的行隐藏
            mockData("score", rowOf("name", "甲", "score", 80), rowOf("name", "乙", "score", 50),
                    rowOf("name", "丙", "score", 70));
            mockData("sales", salesRows().toArray(new JSONObject[0]));
            List<JSONObject> sheets = sheets("{}",
                    cell(0, 0, "#{score.name}"), cell(0, 1, "#{score.score}", "\"hideIf\":\"<60\""),
                    cell(4, 0, "#{sales.region}", "\"group\":\"1\""), cell(4, 1, "#{sales.amount}", "\"hideIf\":\"=5\""));

            // 调用
            JSONObject sheet = expand(sheets).get(0);

            // 断言：第 2 行（乙）隐藏；汇总表从第 6 行起（上方下移 2 行），华北（第 7 行）隐藏；单元格照常输出
            JSONObject rowHidden = sheet.getJSONObject("config").getJSONObject("rowhidden");
            assertEquals(new HashSet<>(Arrays.asList("1", "7")), rowHidden.keySet());
            assertEquals("乙", value(cells(sheet), 1, 0));
            assertEquals("华北", value(cells(sheet), 7, 0));
        }

        @Test
        public void testMatchesCondition() {
            assertTrue(AjExcelSheetExpander.matchesCondition("空", null));
            assertTrue(AjExcelSheetExpander.matchesCondition("为空", " "));
            assertFalse(AjExcelSheetExpander.matchesCondition("空", 0));
            assertTrue(AjExcelSheetExpander.matchesCondition("非空", "a"));
            assertTrue(AjExcelSheetExpander.matchesCondition(">=10", 10));
            assertTrue(AjExcelSheetExpander.matchesCondition("< 0", new BigDecimal("-0.5")));
            assertFalse(AjExcelSheetExpander.matchesCondition("<0", "abc"));
            assertTrue(AjExcelSheetExpander.matchesCondition("=0", new BigDecimal("0.00")));
            assertTrue(AjExcelSheetExpander.matchesCondition("!=作废", "正常"));
            assertTrue(AjExcelSheetExpander.matchesCondition("=作废", "作废"));
            assertFalse(AjExcelSheetExpander.matchesCondition("作废", "作废"));
            assertFalse(AjExcelSheetExpander.matchesCondition("", "作废"));
        }

        @Test
        public void testExport_hiddenRows_xlsxAndStreaming() throws Exception {
            // 准备参数：隐藏第 2 行（乙）
            mockData("score", rowOf("name", "甲", "score", 80), rowOf("name", "乙", "score", 50),
                    rowOf("name", "丙", "score", 70));
            String[] template = {cell(0, 0, "#{score.name}"), cell(0, 1, "#{score.score}", "\"hideIf\":\"<60\"")};

            // 调用、断言：内存写出与流式写出（延迟生成）都把第 2 行写成隐藏行，其他行不隐藏
            List<JSONObject> eager = expand(sheets("{}", template));
            assertHiddenRow(AjXlsExportUtil.toXlsxBytes(eager));
            List<JSONObject> deferred = sheets("{}", template);
            new AjExcelSheetExpander(dataSetService, null, null).setDeferDynamicCells(true).expand(deferred);
            assertEquals(6, AjExcelSheetExpander.countDeferredCells(deferred));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            AjXlsExportUtil.writeXlsxStreaming(deferred, out);
            assertHiddenRow(out.toByteArray());
        }

        private static void assertHiddenRow(byte[] xlsx) throws Exception {
            try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
                Sheet sheet = workbook.getSheetAt(0);
                assertFalse(sheet.getRow(0).getZeroHeight());
                assertTrue(sheet.getRow(1).getZeroHeight());
                assertEquals("乙", sheet.getRow(1).getCell(0).getStringCellValue());
                assertFalse(sheet.getRow(2).getZeroHeight());
            }
        }
    }

}
