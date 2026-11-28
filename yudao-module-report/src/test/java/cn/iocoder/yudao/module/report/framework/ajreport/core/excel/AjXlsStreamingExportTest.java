package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

// TODO @AI：直接在 AjExcelSheetExpander 写 Test 把，我们一般是跟着类走的，修复下；
/**
 * 大表导出（上游 I9AKF7）：{@link AjExcelSheetExpander} 的延迟生成与 {@link AjXlsExportUtil#writeXlsxStreaming} 的单元测试，
 * 断言延迟生成、流式写出的结果与原来的逐格展开、内存写出一致
 *
 * @author 芋道源码
 */
public class AjXlsStreamingExportTest {

    private AjDataSetService dataSetService;

    @BeforeEach
    public void setUp() {
        dataSetService = Mockito.mock(AjDataSetService.class);
    }

    // ========== 构造工具 ==========

    /**
     * 纯表格模板：两层带样式的表头（合并、边框、行高、列宽）、数值 / 文本 / 日期格式 / 前后缀的动态列、
     * 静态自动扩展列、纵向合并的动态列（不延迟）、表格下方的静态单元格与第二个数据集的表格
     */
    private static List<JSONObject> template() {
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

    private void mockData(int bigRows) {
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

    private List<JSONObject> expand(boolean defer) {
        List<JSONObject> sheets = template();
        new AjExcelSheetExpander(dataSetService, null, null).setDeferDynamicCells(defer).expand(sheets);
        return sheets;
    }

    private static XSSFWorkbook streaming(List<JSONObject> sheets) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        AjXlsExportUtil.writeXlsxStreaming(sheets, out);
        return new XSSFWorkbook(new ByteArrayInputStream(out.toByteArray()));
    }

    private static XSSFWorkbook inMemory(List<JSONObject> sheets) throws IOException {
        return new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(sheets)));
    }

    // ========== 延迟生成 ==========

    @Test
    public void testDeferred_materializeSameAsEager() {
        // 准备参数
        mockData(50);

        // 调用：不延迟、延迟后原位展开
        List<JSONObject> eager = expand(false);
        List<JSONObject> deferred = expand(true);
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
    public void testIsStreamable() {
        assertTrue(AjXlsExportUtil.isStreamable(template()));
        // 有公式、富文本、图片、图表的不能流式写出
        for (String extra : Arrays.asList(
                "\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"v\":1,\"f\":\"=SUM(A2:A3)\"}}]",
                "\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"ct\":{\"t\":\"inlineStr\",\"s\":[{\"v\":\"a\"}]}}}]",
                "\"images\":{\"img1\":{\"src\":\"data:image/png;base64,AA==\"}}",
                "\"chart\":[{\"chart_id\":\"c1\"}]")) {
            List<JSONObject> sheets = new ArrayList<>(JSON.parseArray("[{\"name\":\"s\"," + extra + "}]").toJavaList(JSONObject.class));
            assertFalse(AjXlsExportUtil.isStreamable(sheets), extra);
        }
    }

    // ========== 流式写出 ==========

    @Test
    public void testStreaming_sameAsInMemory() throws IOException {
        // 准备参数：跨过刷盘间隔
        mockData(2600);

        // 调用：原来的逐格展开 + 内存写出、延迟生成 + 流式写出
        try (XSSFWorkbook expected = inMemory(expand(false));
             XSSFWorkbook actual = streaming(expand(true))) {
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
    public void testStreaming_bordersBeyondContentSameAsInMemory() throws IOException {
        // 准备参数：边框逐行叠加，范围远超内容（跨过刷盘间隔）、彼此交叠、有清除、有只落在空白位置的单格边框、有不合法的
        mockData(120);
        List<JSONObject> eager = expand(false);
        List<JSONObject> deferred = expand(true);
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
        try (XSSFWorkbook expected = inMemory(eager);
             XSSFWorkbook actual = streaming(deferred)) {
            assertWorkbookEquals(expected, actual);
            assertEquals(4001, actual.getSheetAt(0).getLastRowNum());
            assertEquals(BorderStyle.MEDIUM, actual.getSheetAt(0).getRow(3200).getCell(8).getCellStyle().getBorderTop());
        }
    }

    @Test
    public void testStreaming_hiddenRowsSameAsInMemory() throws IOException {
        // 准备参数：120 行数据展开后，数据在第 3..122 行，合计行 124、第二个表格 126..128、页脚 132（下标从 0 起为 123、125..127、131）；
        // 隐藏：有内容的数据行 5、两表之间的空白行 124、页脚前的空白行 129、页脚之后的空白行 200 与跨过刷盘间隔的 3000；
        // 空白行 124 另设行高（建出的隐藏行同非流式不设行高），不隐藏的空白行 122、128、130 不建
        mockData(120);
        List<JSONObject> eager = expand(false);
        List<JSONObject> deferred = expand(true);
        for (List<JSONObject> sheets : Arrays.asList(eager, deferred)) {
            JSONObject config = sheets.get(0).getJSONObject("config");
            config.put("rowhidden", JSON.parseObject("{\"5\":0,\"124\":0,\"129\":0,\"200\":0,\"3000\":0,\"bad\":0,\"-1\":0}"));
            config.getJSONObject("rowlen").put("5", 30);
            config.getJSONObject("rowlen").put("124", 40);
        }

        // 调用：原来的逐格展开 + 内存写出、延迟生成 + 流式写出
        try (XSSFWorkbook expected = inMemory(eager);
             XSSFWorkbook actual = streaming(deferred)) {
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

    @Test
    public void testStreaming_noCells() throws IOException {
        // 没有工作表、空工作表也能写出合法的 xlsx
        try (XSSFWorkbook workbook = streaming(null)) {
            assertEquals(1, workbook.getNumberOfSheets());
        }
        List<JSONObject> sheets = new ArrayList<>(JSON.parseArray("[{\"name\":\"空\",\"celldata\":[]}]").toJavaList(JSONObject.class));
        try (XSSFWorkbook workbook = streaming(sheets)) {
            assertEquals("空", workbook.getSheetName(0));
        }
    }

    // ========== 比较工具 ==========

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

}
