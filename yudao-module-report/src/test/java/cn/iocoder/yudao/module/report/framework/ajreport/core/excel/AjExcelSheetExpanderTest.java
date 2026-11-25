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
    public void testExpand_staticOnly_keepsCellsAndDropsBlank() {
        List<JSONObject> sheets = sheets(
                cell(0, 0, "标题"),
                cell(1, 0, "ABC"),
                "{\"r\":2,\"c\":0,\"v\":{\"bg\":\"#ff0000\"}}", // 没有值：空白单元格，不输出
                "{\"r\":3,\"c\":0,\"v\":{\"v\":\"  \"}}"); // 空白文本：同样是空白单元格

        expander(null).expand(sheets);

        JSONObject sheet = sheets.get(0);
        assertFalse(sheet.containsKey("data"), "二维 data 被丢弃");
        Map<String, JSONObject> cells = cells(sheet);
        assertEquals(new ArrayList<>(Arrays.asList("0,0", "1,0")), new ArrayList<>(cells.keySet()));
        assertEquals("标题", text(cells, 0, 0));
        assertEquals("ABC", text(cells, 1, 0));
        // config.merge 先清空，再由展开过程重建：原来的 9_9 不应保留
        assertTrue(sheet.getJSONObject("config").getJSONObject("merge").isEmpty());
        Mockito.verifyNoInteractions(dataSetService);
    }

    @Test
    public void testExpand_missingConfigOrMerge_mergeAddedOnlyWhenCellsMerged() {
        // 没有 config（源抛 NPE）：创建 config；没有合并单元格时不加 merge，同源只清空已有的 merge
        List<JSONObject> sheets = new ArrayList<>(JSON.parseArray("[{\"celldata\":[" + cell(0, 0, "a") + "]}]")
                .toJavaList(JSONObject.class));
        expander(null).expand(sheets);
        assertEquals(new JSONObject(), sheets.get(0).getJSONObject("config"));
        assertEquals(1, sheets.get(0).getJSONArray("celldata").size());

        // config 没有 merge 但有合并单元格（源抛 NPE）：创建 merge，登记合并信息
        sheets = new ArrayList<>(JSON.parseArray("[{\"config\":{},\"celldata\":["
                + cell(0, 0, "a", "\"mc\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":2}") + "]}]").toJavaList(JSONObject.class));
        expander(null).expand(sheets);
        assertEquals(Collections.singleton("0_0"), sheets.get(0).getJSONObject("config").getJSONObject("merge").keySet());
    }

    /**
     * 空白单元格、合并单元格的边界，对照 AJ-Report V1.7.1 编译产物的实际输出：
     * 夹具 preview-blank-cells.json 含带样式无值、v 为空串、空白、NBSP、只有 m、v 为 null、有值与无值的合并锚点及其被覆盖格、
     * 未配置的坐标、动态单元格的空白 / NBSP / null 字段值；第二个工作表的 config 没有 merge。
     * 期望值 preview-blank-cells-source-expanded.json 由源 jar（aj-report-1.7.1.RELEASE.jar）里的
     * ReportExcelServiceImpl.analysisReportData 展开同一夹具、同一数据得到
     */
    @Test
    public void testExpand_blankAndMergeCells_sameAsSourceJar() {
        List<JSONObject> sheets = new ArrayList<>(JSON.parseArray(resource("preview-blank-cells.json")).toJavaList(JSONObject.class));
        mockData("sales", rowOf("name", "张三", "note", "  "), rowOf("name", "\u00a0", "note", null),
                rowOf("name", "王五", "note", "超额"));

        expander("{\"sales\":{\"region\":\"华南\"}}").expand(sheets);

        JSONArray expected = JSON.parseArray(resource("preview-blank-cells-source-expanded.json"));
        JSONArray actual = JSON.parseArray(JSON.toJSONString(sheets, SerializerFeature.DisableCircularReferenceDetect));
        for (int i = 0; i < expected.size(); i++) {
            assertEquals(expected.getJSONObject(i), actual.getJSONObject(i), "工作表 " + i);
        }
        assertEquals(expected.size(), actual.size());
        verify(dataSetService).getDataSetDataPage("sales", Collections.singletonMap("region", "华南"));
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
        // 表头在第 0 行，占位符在第 1 行，“合计”在第 2 行
        List<JSONObject> sheets = sheets(
                cell(0, 0, "姓名"), cell(0, 1, "年龄"),
                cell(1, 0, "#{emp.name}"), cell(1, 1, "#{emp.age}"),
                cell(2, 0, "合计"));
        mockData("emp", rowOf("name", "张三", "age", 20), rowOf("name", "李四", "age", 30), rowOf("name", "王五", "age", 40));
        AjExcelSheetExpander expander = expander(null);

        expander.expand(sheets);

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
        // 第 0 列展开 3 行，第 1 列的“合计”不受第 0 列影响
        List<JSONObject> sheets = sheets(cell(0, 0, "#{emp.name}"), cell(1, 1, "底部"), cell(1, 0, "尾"));
        mockData("emp", rowOf("name", "a"), rowOf("name", "b"), rowOf("name", "c"));

        expander(null).expand(sheets);

        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals("a", text(cells, 0, 0));
        assertEquals("c", text(cells, 2, 0));
        assertEquals("底部", text(cells, 1, 1)); // 第 1 列没有扩展，保持第 1 行
        assertEquals("尾", text(cells, 3, 0)); // 第 0 列扩展了 2 行：1 -> 3
    }

    @Test
    public void testExpand_textAroundPlaceholder_isKept_onlyFirstPlaceholderReplaced() {
        List<JSONObject> sheets = sheets(cell(0, 0, "姓名：#{emp.name}！#{emp.name}"));
        mockData("emp", rowOf("name", "张三"));

        expander(null).expand(sheets);

        // 同源：String.replace 会替换同一占位符的所有出现
        assertEquals("姓名：张三！张三", text(cells(sheets.get(0)), 0, 0));
    }

    @Test
    public void testExpand_nullAndBlankField_becomeEmptyString() {
        List<JSONObject> sheets = sheets(cell(0, 0, "#{emp.name}"));
        mockData("emp", rowOf("name", null), rowOf("other", 1), rowOf("name", "  "));

        expander(null).expand(sheets);

        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals(3, cells.size());
        assertEquals("", text(cells, 0, 0));
        assertEquals("", text(cells, 1, 0));
        assertEquals("", text(cells, 2, 0));
    }

    @Test
    public void testExpand_emptyDataset_cellVanishesAndNothingShifts() {
        List<JSONObject> sheets = sheets(cell(0, 0, "#{emp.name}"), cell(1, 0, "下面"));
        mockData("emp");

        expander(null).expand(sheets);

        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals(1, cells.size());
        assertEquals("下面", text(cells, 1, 0)); // 同源：数据集为空时，下方单元格不下移
    }

    @Test
    public void testExpand_invalidPlaceholder_keptAsStaticTextWithoutFetch() {
        // 没有 "."、字段为空，都不是合法占位符：原样输出，不取数
        List<JSONObject> sheets = sheets(cell(0, 0, "#{abc}"), cell(1, 0, "#{emp.}"), cell(2, 0, "}#{emp.name}"));

        expander(null).expand(sheets);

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
        List<JSONObject> sheets = sheets(
                cell(0, 0, "#{emp.name}"),
                cell(2, 0, "合并", "\"mc\":{\"r\":2,\"c\":0,\"rs\":2,\"cs\":1}"));
        mockData("emp", rowOf("name", "a"), rowOf("name", "b"));

        expander(null).expand(sheets);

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
        List<JSONObject> sheets = sheets(
                cell(1, 0, "#{emp.name}", "\"mc\":{\"r\":1,\"c\":0,\"rs\":2,\"cs\":1}"),
                cell(3, 0, "结尾"));
        mockData("emp", rowOf("name", "a"), rowOf("name", "b"));

        expander(null).expand(sheets);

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
        List<JSONObject> sheets = sheets(
                cell(1, 0, "研发部", "\"auto\":\"1\""),
                cell(1, 1, "#{emp.name}"),
                cell(2, 0, "尾巴"));
        mockData("emp", rowOf("name", "a"), rowOf("name", "b"), rowOf("name", "c"));

        expander(null).expand(sheets);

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
        List<JSONObject> sheets = sheets(cell(1, 0, "研发部", "\"auto\":\"1\""), cell(1, 1, "#{emp.name}"));
        mockData("emp", rowOf("name", "only"));

        expander(null).expand(sheets);

        JSONObject dept = cells(sheets.get(0)).get("1,0");
        assertFalse(dept.getJSONObject("v").containsKey("mc"), "右侧只有 1 行时不合并");
        assertTrue(sheets.get(0).getJSONObject("config").getJSONObject("merge").isEmpty());
    }

    @Test
    public void testExpand_staticMergeAuto_rsReplacedByRightRows() {
        // (1,0) 静态合并扩展，原本合并 2 行；右侧 (1,1) 动态 3 行，(2,1) 静态
        // rows = 3（动态，size>1 取 size）+ 1（静态）= 4
        List<JSONObject> sheets = sheets(
                cell(1, 0, "组", "\"auto\":\"1\",\"mc\":{\"r\":1,\"c\":0,\"rs\":2,\"cs\":1}"),
                cell(1, 1, "#{emp.name}"),
                cell(2, 1, "静态"),
                cell(3, 0, "尾"));
        mockData("emp", rowOf("name", "a"), rowOf("name", "b"), rowOf("name", "c"));

        expander(null).expand(sheets);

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
        List<JSONObject> sheets = sheets(cell(0, 0, "#{a.x}"), cell(0, 1, "#{b.y}"));
        mockData("a", rowOf("x", "a1"), rowOf("x", "a2"));
        mockData("b", rowOf("y", "b1"));
        AjExcelSheetExpander expander = expander("{\"a\":{\"year\":\"2024\"},\"b\":{\"dept\":\"R&D\"},\"c\":{\"unused\":1}}");

        expander.expand(sheets);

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
        List<JSONObject> sheets = sheets(cell(0, 0, "#{a.x}"));
        mockData("a", rowOf("x", "1"));
        expander(null).expand(sheets);
        verify(dataSetService).getDataSetDataPage("a", null);

        Mockito.clearInvocations(dataSetService);
        sheets = sheets(cell(0, 0, "#{a.x}"));
        expander("{\"other\":{\"k\":\"v\"}}").expand(sheets);
        verify(dataSetService).getDataSetDataPage("a", new HashMap<>());
    }

    @Test
    public void testExpand_setCodeFilter_deniedSetIsNotFetchedAndKeptAsText() {
        List<JSONObject> sheets = sheets(cell(0, 0, "#{a.x}"), cell(0, 1, "#{secret.y}"));
        mockData("a", rowOf("x", "ok"));
        AjExcelSheetExpander expander = new AjExcelSheetExpander(dataSetService, null, "a"::equals);

        expander.expand(sheets);

        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals("ok", text(cells, 0, 0));
        assertEquals("#{secret.y}", text(cells, 0, 1));
        verify(dataSetService, never()).getDataSetDataPage(eq("secret"), any());
    }

    @Test
    public void testExpand_noLimit_expandsAllRows() {
        // 同源，不限制单元格数
        List<JSONObject> sheets = sheets(cell(0, 0, "#{a.x}"), cell(1, 0, "尾"));
        JSONObject[] rows = new JSONObject[11];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = rowOf("x", i);
        }
        mockData("a", rows);
        AjExcelSheetExpander expander = new AjExcelSheetExpander(dataSetService, null, null);

        expander.expand(sheets);

        Map<String, JSONObject> cells = cells(sheets.get(0));
        assertEquals(12, cells.size());
        assertEquals("10", text(cells, 10, 0));
        assertEquals("尾", text(cells, 11, 0));
    }

    @Test
    public void testExpand_mergedResultSerializesWithoutRefs() {
        // 合并信息与单元格共用同一个 mc 对象，序列化时不能出现 $ref
        List<JSONObject> sheets = sheets(
                cell(1, 0, "研发部", "\"auto\":\"1\""),
                cell(1, 1, "#{emp.name}"));
        mockData("emp", rowOf("name", "a"), rowOf("name", "b"));

        expander(null).expand(sheets);

        String json = JSON.toJSONString(sheets, SerializerFeature.DisableCircularReferenceDetect);
        assertFalse(json.contains("$ref"), json);
        JSONArray reparsed = JSON.parseArray(json);
        assertEquals(2, reparsed.getJSONObject(0).getJSONObject("config").getJSONObject("merge").getJSONObject("1_0").getIntValue("rs"));
    }

}
