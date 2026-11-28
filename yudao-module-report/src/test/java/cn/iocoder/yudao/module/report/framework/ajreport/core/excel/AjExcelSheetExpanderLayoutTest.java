package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.*;

import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_EXCEL_LAYOUT_UNSUPPORTED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

// TODO @AI：AjExcelSheetExpander 所爱 的 Test 噢。
/**
 * {@link AjExcelSheetExpander} 的主从、横向扩展、分组与交叉表、条件隐藏行（类注释的差异 11，上游跟进 UP-F05）的单元测试；
 * 模板按上游 issue 的场景手写：I5YB0O 主从、IC1MSV 横向排列、IDP517 交叉表、IIB434 按条件隐藏行
 *
 * @author 芋道源码
 */
public class AjExcelSheetExpanderLayoutTest {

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
