package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.apache.poi.xddf.usermodel.chart.*;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFGraphicFrame;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTAxDataSource;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTLineSer;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTNumData;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTNumDataSource;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTNumVal;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTSerTx;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTStrData;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTStrVal;
import org.openxmlformats.schemas.drawingml.x2006.chart.STLegendPos;
import org.apache.xmlbeans.XmlObject;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

/**
 * {@link AjExcelChartUtil} 的单元测试：图表随数据展开（上游 IB74GZ）
 *
 * @author 芋道源码
 */
public class AjExcelChartUtilTest {

    private AjDataSetService dataSetService;

    @BeforeEach
    public void setUp() {
        dataSetService = Mockito.mock(AjDataSetService.class);
        List<JSONObject> rows = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            rows.add(new JSONObject().fluentPut("name", "n" + i).fluentPut("score", i * 10).fluentPut("text", String.valueOf(i)));
        }
        Mockito.when(dataSetService.getDataSetDataPage(eq("s"), any())).thenReturn(new PageResult<>(rows, 0L));
    }

    /**
     * 同真实设计器保存的模板（N/r3/item10-chart-base.json）：A1:B2 为表头和占位符行，插入图表时 chartData 缓存的是占位符
     *
     * @param type     图表类型，如 echarts|pie|default
     * @param position 图表的 left、top
     */
    private static String chart(String id, String type, String range, int rows, int left, int top) {
        return "{\"chart_id\":\"" + id + "\",\"width\":400,\"height\":250,\"left\":" + left + ",\"top\":" + top
                + ",\"chartOptions\":{\"chart_id\":\"" + id + "\",\"chartAllType\":\"" + type + "\",\"rangeTxt\":\"" + range + "\","
                + "\"rangeArray\":[{\"row\":[0," + (rows - 1) + "],\"column\":[0,1],\"top\":0,\"height\":19}],"
                + "\"chartData\":[[{\"v\":\"姓名\"},{\"v\":\"分数\"}],[{\"v\":\"#{s.name}\"},{\"v\":\"#{s.score}\"}]],"
                + "\"rangeColCheck\":{\"exits\":false,\"range\":[0,0]},\"rangeRowCheck\":{\"exits\":false,\"range\":[0,0]},"
                + "\"defaultOption\":{\"title\":{\"show\":true,\"text\":\"成绩\"},\"legend\":{\"show\":true}}}}";
    }

    private static List<JSONObject> sheets(String scoreCell, String... charts) {
        String json = "[{\"name\":\"图表\",\"config\":{},\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"姓名\",\"m\":\"姓名\",\"ct\":{\"fa\":\"General\",\"t\":\"g\"}}},"
                + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"分数\",\"m\":\"分数\",\"ct\":{\"fa\":\"General\",\"t\":\"g\"}}},"
                + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"#{s.name}\",\"m\":\"#{s.name}\",\"ct\":{\"fa\":\"@\",\"t\":\"s\"}}},"
                + scoreCell + "],\"chart\":[" + String.join(",", charts) + "]}]";
        return new ArrayList<>(JSON.parseArray(json).toJavaList(JSONObject.class));
    }

    private static final String SCORE_NUMBER = "{\"r\":1,\"c\":1,\"v\":{\"v\":\"#{s.score}\",\"m\":\"#{s.score}\"}}";
    private static final String SCORE_TEXT = "{\"r\":1,\"c\":1,\"v\":{\"v\":\"#{s.text}\",\"m\":\"#{s.text}\",\"ct\":{\"fa\":\"@\",\"t\":\"s\"}}}";

    private List<JSONObject> expand(List<JSONObject> sheets) {
        new AjExcelSheetExpander(dataSetService, null, null).expand(sheets);
        return sheets;
    }

    private static JSONObject options(List<JSONObject> sheets, int index) {
        return sheets.get(0).getJSONArray("chart").getJSONObject(index).getJSONObject("chartOptions");
    }

    @Test
    public void testExpandCharts_rangeAndChartData() {
        // 调用：展开只改数据区域；预览在重算后取 chartData
        List<JSONObject> sheets = expand(sheets(SCORE_NUMBER, chart("c1", "echarts|column|default", "A1:B2", 2, 300, 0)));
        assertEquals(2, options(sheets, 0).getJSONArray("chartData").size());
        AjExcelChartUtil.refreshCharts(sheets);
        // 断言：数据区域随展开改为 A1:B4，chartData 是展开后的单元格
        JSONObject options = options(sheets, 0);
        assertEquals("A1:B4", options.getString("rangeTxt"));
        assertEquals(Arrays.asList(0, 3), options.getJSONArray("rangeArray").getJSONObject(0).getJSONArray("row").toJavaList(Integer.class));
        JSONArray chartData = options.getJSONArray("chartData");
        assertEquals(4, chartData.size());
        assertEquals("n3", chartData.getJSONArray(3).getJSONObject(0).getString("v"));
        assertEquals(30, chartData.getJSONArray(3).getJSONObject(1).getIntValue("v"));
        // 断言：标题行、标题列按 chartmix 规则识别，区域划分为 normal
        assertTrue(options.getJSONObject("rangeRowCheck").getBooleanValue("exits"));
        assertTrue(options.getJSONObject("rangeColCheck").getBooleanValue("exits"));
        JSONObject split = options.getJSONObject("rangeSplitArray");
        assertEquals("normal", split.getString("type"));
        assertEquals(Arrays.asList(1, 3), split.getJSONObject("content").getJSONArray("row").toJavaList(Integer.class));
        assertEquals(Arrays.asList(1, 1), split.getJSONObject("content").getJSONArray("column").toJavaList(Integer.class));
        // 断言：图表在 D 列右侧（没有扩展的列），位置不变
        assertEquals(0, sheets.get(0).getJSONArray("chart").getJSONObject(0).getIntValue("top"));
    }

    @Test
    public void testExpandCharts_positionBelowTable() {
        // 准备参数：图表左上角在第 4 行（top 80 = 4 行 × 20 像素），横跨 A、B 列，与扩展的列重叠
        List<JSONObject> sheets = expand(sheets(SCORE_NUMBER, chart("c1", "echarts|line|default", "A1:B2", 2, 10, 85)));

        // 断言：扩展多出 2 行，图表下移 2 行（每行 19 + 1 像素），格内偏移 5 不变
        assertEquals(125, sheets.get(0).getJSONArray("chart").getJSONObject(0).getDoubleValue("top"), 0.001);
    }

    @Test
    public void testRowColCheck() {
        // 全是数值：contentonly
        JSONArray numbers = JSON.parseArray("[[{\"v\":1},{\"v\":2}],[{\"v\":3},{\"v\":4}]]");
        JSONObject[] checks = AjExcelChartUtil.rowColCheck(numbers);
        assertFalse(checks[0].getBooleanValue("exits"));
        assertFalse(checks[1].getBooleanValue("exits"));
        assertEquals("contentonly", AjExcelChartUtil.splitArray(numbers, new JSONObject(), checks[1], checks[0]).getString("type"));
        // 第一列是文字：leftright
        JSONArray labels = JSON.parseArray("[[{\"v\":\"a\"},{\"v\":2}],[{\"v\":\"b\"},{\"v\":\"4\"}]]");
        checks = AjExcelChartUtil.rowColCheck(labels);
        assertFalse(checks[0].getBooleanValue("exits"));
        assertTrue(checks[1].getBooleanValue("exits"));
        assertEquals("leftright", AjExcelChartUtil.splitArray(labels, new JSONObject(), checks[1], checks[0]).getString("type"));
        // 模板里的占位符（都是文字）：标题占满全部行列，不算标题
        JSONArray placeholders = JSON.parseArray("[[{\"v\":\"姓名\"},{\"v\":\"分数\"}],[{\"v\":\"#{s.name}\"},{\"v\":\"#{s.score}\"}]]");
        checks = AjExcelChartUtil.rowColCheck(placeholders);
        assertFalse(checks[0].getBooleanValue("exits"));
        assertFalse(checks[1].getBooleanValue("exits"));
    }

    @Test
    public void testWriteCharts_xlsx() throws IOException {
        // 准备参数：柱状图（数值列）、饼图（文本格式的数字列）、雷达图（不支持导出）
        List<JSONObject> column = expand(sheets(SCORE_NUMBER, chart("c1", "echarts|column|stack", "A1:B2", 2, 300, 0),
                chart("c2", "echarts|radar|default", "A1:B2", 2, 300, 300)));
        List<JSONObject> pie = expand(sheets(SCORE_TEXT, chart("c3", "echarts|pie|ring", "A1:B2", 2, 300, 0)));

        // 调用
        byte[] columnBytes = AjXlsExportUtil.toXlsxBytes(column);
        // 断言：柱状图引用展开后的区域，带缓存值；雷达图跳过
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(columnBytes))) {
            XSSFDrawing drawing = workbook.getSheetAt(0).getDrawingPatriarch();
            List<XSSFChart> charts = drawing.getCharts();
            assertEquals(1, charts.size());
            XSSFChart chart = charts.get(0);
            assertTrue(chart.getCTChart().getTitle().xmlText().contains("成绩"));
            assertFalse(chart.getCTChart().isSetAutoTitleDeleted() && chart.getCTChart().getAutoTitleDeleted().getVal());
            XDDFChartData data = chart.getChartSeries().get(0);
            assertInstanceOf(XDDFBarChartData.class, data);
            assertEquals(BarGrouping.STACKED, ((XDDFBarChartData) data).getBarGrouping());
            assertTrue(chart.getCTChart().getPlotArea().getBarChartArray(0).getOverlap().xmlText().contains("val=\"100\""));
            XDDFChartData.Series series = data.getSeries(0);
            assertEquals("图表!$B$2:$B$4", series.getValuesData().getDataRangeReference());
            assertEquals("图表!$A$2:$A$4", series.getCategoryData().getDataRangeReference());
            assertEquals(30d, series.getValuesData().getPointAt(2).doubleValue(), 0.001);
            assertEquals("n1", series.getCategoryData().getPointAt(0));
            // 锚点：left 300 像素在 E 列（4 × 74 = 296）
            XSSFClientAnchor anchor = drawing.getShapes().stream().filter(shape -> shape instanceof XSSFGraphicFrame)
                    .map(shape -> ((XSSFGraphicFrame) shape).getAnchor()).findFirst().orElseThrow(IllegalStateException::new);
            assertEquals(4, anchor.getCol1());
            assertEquals(0, anchor.getRow1());
        }

        // 调用
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(pie)))) {
            // 断言：环形饼图；值是文本格式的数字，只写缓存值不引用单元格
            XSSFChart chart = workbook.getSheetAt(0).getDrawingPatriarch().getCharts().get(0);
            XDDFChartData data = chart.getChartSeries().get(0);
            assertInstanceOf(XDDFDoughnutChartData.class, data);
            XDDFChartData.Series series = data.getSeries(0);
            assertTrue(series.getValuesData().isLiteral());
            assertEquals(3, series.getValuesData().getPointCount());
            assertEquals(2d, series.getValuesData().getPointAt(1).doubleValue(), 0.001);
        }
    }

    @Test
    public void testWriteCharts_xlsx_deferredCellsBeyondDeclaredColumns() throws IOException {
        // 准备参数：图表区域 B1:C1 超出模板声明的列数 column（1、2），两列都是纵向扩展的动态单元格
        for (int declaredColumns : new int[]{1, 2}) {
            List<List<JSONObject>> results = new ArrayList<>();
            for (boolean defer : new boolean[]{false, true}) {
                List<JSONObject> sheets = new ArrayList<>(JSON.parseArray("[{\"name\":\"图表\",\"config\":{},\"column\":" + declaredColumns
                        + ",\"celldata\":[{\"r\":0,\"c\":1,\"v\":{\"v\":\"#{s.name}\",\"m\":\"#{s.name}\"}},"
                        + "{\"r\":0,\"c\":2,\"v\":{\"v\":\"#{s.score}\",\"m\":\"#{s.score}\"}}],"
                        + "\"chart\":[" + chart("c1", "echarts|column|default", "B1:C1", 1, 200, 200)
                        .replace("\"column\":[0,1]", "\"column\":[1,2]") + "]}]").toJavaList(JSONObject.class));
                new AjExcelSheetExpander(dataSetService, null, null).setDeferDynamicCells(defer).expand(sheets);
                results.add(sheets);
            }
            List<JSONObject> eager = results.get(0);
            List<JSONObject> deferred = results.get(1);
            assertEquals(2 * 3, AjExcelSheetExpander.countDeferredCells(deferred));

            // 调用：计算有效范围
            int[] eagerExtent = AjExcelChartUtil.sheetExtent(eager.get(0));
            int[] deferredExtent = AjExcelChartUtil.sheetExtent(deferred.get(0));
            // 断言：有效范围计入延迟生成的单元格，同逐格展开
            assertArrayEquals(eagerExtent, deferredExtent);
            assertEquals(3, deferredExtent[1]);

            // 调用：写出
            try (XSSFWorkbook expected = new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(eager)));
                 XSSFWorkbook actual = new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(deferred)))) {
                // 断言：写出的图表与逐格展开时一致，数据区域含 C 列
                assertEquals(30d, actual.getSheetAt(0).getRow(2).getCell(2).getNumericCellValue(), 0.001);
                List<XSSFChart> expectedCharts = expected.getSheetAt(0).getDrawingPatriarch().getCharts();
                XSSFDrawing drawing = actual.getSheetAt(0).getDrawingPatriarch();
                assertNotNull(drawing, "声明列数 " + declaredColumns);
                assertEquals(1, drawing.getCharts().size());
                String chartXml = drawing.getCharts().get(0).getCTChart().xmlText();
                assertEquals(expectedCharts.get(0).getCTChart().xmlText(), chartXml);
                assertTrue(chartXml.contains("图表!$C$1:$C$3"), chartXml);
            }
        }
    }

    // TODO @AI：应该AjDataSetService 所爱 的 Test 噢。DONE：（原 AjExcelChartPairingTest，并入为本类的 @Nested PairingTest；实际被测的是 AjExcelChartUtil.refreshCharts，AjDataSetService 只是 mock 的数据来源）
    /**
     * 图表（上游 IB74GZ）的配对与系列顺序：
     * 1. 只有部分列扩展、各列下移的行数不同时，同一图表里的 x 值、y 值按模板行（及扩展序号）配对，不按展开后的物理行
     * 2. 作者在 chartmix 里拖动的系列顺序（chartDataSeriesOrder）在预览、xlsx 里保留；系列数随展开变化时无法对应，按原顺序
     * 3. 同一模板行左侧的横向扩展使图表的单元格右移时，按模板单元格展开后的列取数（同公式引用的改写）
     */
    @Nested
    class PairingTest {

        private AjDataSetService dataSetService;

        @BeforeEach
        public void setUp() {
            dataSetService = Mockito.mock(AjDataSetService.class);
            List<JSONObject> rows = new ArrayList<>();
            int[] scores = {80, 50, 70};
            for (int i = 0; i < scores.length; i++) {
                rows.add(new JSONObject().fluentPut("name", "n" + (i + 1)).fluentPut("score", scores[i]));
            }
            Mockito.when(dataSetService.getDataSetDataPage(eq("s"), any())).thenReturn(new PageResult<>(rows, 0L));
        }

        // ========== 模板 ==========

        private static String cell(int r, int c, String v) {
            return "{\"r\":" + r + ",\"c\":" + c + ",\"v\":" + v + "}";
        }

        private static String text(int r, int c, String text) {
            return cell(r, c, "{\"v\":\"" + text + "\",\"m\":\"" + text + "\"}");
        }

        private static String number(int r, int c, int value) {
            return cell(r, c, "{\"v\":" + value + ",\"m\":\"" + value + "\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}");
        }

        private static String chart(String id, String type, int[] rows, int[] columns, String chartData,
                                    String rowCheck, String columnCheck, boolean transpose, String seriesOrder) {
            return "{\"chart_id\":\"" + id + "\",\"width\":400,\"height\":250,\"left\":600,\"top\":0,"
                    + "\"chartOptions\":{\"chart_id\":\"" + id + "\",\"chartAllType\":\"" + type + "\",\"rangeTxt\":\"\","
                    + "\"rangeArray\":[{\"row\":[" + rows[0] + "," + rows[1] + "],\"column\":[" + columns[0] + "," + columns[1] + "]}],"
                    + "\"chartData\":" + chartData + ",\"rangeRowCheck\":" + rowCheck + ",\"rangeColCheck\":" + columnCheck
                    + ",\"rangeConfigCheck\":" + transpose
                    + (seriesOrder == null ? "" : ",\"chartDataSeriesOrder\":" + seriesOrder)
                    + ",\"defaultOption\":{\"title\":{\"show\":false},\"legend\":{\"show\":true}}}}";
        }

        private static List<JSONObject> sheets(String cells, String charts) {
            String json = "[{\"name\":\"s\",\"config\":{},\"celldata\":[" + cells + "],\"chart\":[" + charts + "]}]";
            return new ArrayList<>(JSON.parseArray(json).toJavaList(JSONObject.class));
        }

        private static final String CHECK_NONE = "{\"exits\":false,\"range\":[0,0]}";
        private static final String CHECK_FIRST = "{\"exits\":true,\"range\":[0,0]}";

        /**
         * Codex 复现（qa/codex-chart-row-origin.py）：A1 是图外的单列动态单元格（展开 3 行，A 列下移 2 行），
         * 图表选 A2:B3：A2 甲类、B2 10，A3 乙类、B3 =B2*2（模板缓存 0）；B 列不下移
         */
        private static List<JSONObject> originRow() {
            return sheets(text(0, 0, "#{s.score}") + "," + text(1, 0, "甲类") + "," + number(1, 1, 10) + ","
                            + text(2, 0, "乙类") + "," + cell(2, 1, "{\"v\":0,\"m\":\"0\",\"f\":\"=B2*2\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}"),
                    chart("origin", "echarts|column|default", new int[]{1, 2}, new int[]{0, 1},
                            "[[{\"v\":\"甲类\"},{\"v\":10}],[{\"v\":\"乙类\"},{\"v\":20,\"f\":\"=B2*2\"}]]",
                            CHECK_NONE, CHECK_FIRST, false, null));
        }

        /**
         * 图表 A2:B3 里 A2 是动态单元格（展开 3 行）、B2 静态 5；下一模板行 A3「尾」、B3 7：
         * 按模板行配对是 [n1,5] [n2,空] [n3,空] [尾,7]；按物理行会把 7 配给 n2
         */
        private static List<JSONObject> mixedRows() {
            return sheets(text(1, 0, "#{s.name}") + "," + number(1, 1, 5) + "," + text(2, 0, "尾") + "," + number(2, 1, 7),
                    chart("mixed", "echarts|column|default", new int[]{1, 2}, new int[]{0, 1},
                            "[[{\"v\":\"#{s.name}\"},{\"v\":5}],[{\"v\":\"尾\"},{\"v\":7}]]", CHECK_NONE, CHECK_FIRST, false, null));
        }

        /**
         * Codex 复现（qa/codex-chart-col-origin.py）：A1 横向扩展 3 列（同一模板行右侧的 B1「类别」、C1「销量」右移到 D1、E1），
         * 图表 B1:C3：B2 甲类、C2 10，B3 乙类、C3 =C2*2（模板缓存 0）；第 2、3 行不右移。图表 row1 只选 B1:C1（整体右移）
         */
        private static List<JSONObject> originColumn() {
            return sheets(cell(0, 0, "{\"v\":\"#{s.score}\",\"m\":\"#{s.score}\",\"expand\":\"h\"}") + ","
                            + text(0, 1, "类别") + "," + text(0, 2, "销量") + ","
                            + text(1, 1, "甲类") + "," + number(1, 2, 10) + ","
                            + text(2, 1, "乙类") + "," + cell(2, 2, "{\"v\":0,\"m\":\"0\",\"f\":\"=C2*2\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}"),
                    chart("origin", "echarts|column|default", new int[]{0, 2}, new int[]{1, 2},
                            "[[{\"v\":\"类别\"},{\"v\":\"销量\"}],[{\"v\":\"甲类\"},{\"v\":10}],[{\"v\":\"乙类\"},{\"v\":20,\"f\":\"=C2*2\"}]]",
                            CHECK_FIRST, CHECK_FIRST, false, null) + ","
                            + chart("row1", "echarts|column|default", new int[]{0, 0}, new int[]{1, 2},
                            "[[{\"v\":\"类别\"},{\"v\":\"销量\"}]]", CHECK_NONE, CHECK_NONE, false, null));
        }

        /**
         * 静态表 A1:C3（表头 + 两行数值，两个系列「分数」「加分」）；作者把「加分」拖到第一位：chartDataSeriesOrder {0:1, 1:0}
         */
        private static String staticTable() {
            return text(0, 0, "姓名") + "," + text(0, 1, "分数") + "," + text(0, 2, "加分") + ","
                    + text(1, 0, "甲") + "," + number(1, 1, 80) + "," + number(1, 2, 3) + ","
                    + text(2, 0, "乙") + "," + number(2, 1, 50) + "," + number(2, 2, 4);
        }

        private static final String STATIC_DATA = "[[{\"v\":\"姓名\"},{\"v\":\"分数\"},{\"v\":\"加分\"}],"
                + "[{\"v\":\"甲\"},{\"v\":80},{\"v\":3}],[{\"v\":\"乙\"},{\"v\":50},{\"v\":4}]]";
        private static final String SWAPPED = "{\"0\":1,\"1\":0,\"length\":2}";

        // ========== 调用 ==========

        private List<JSONObject> preview(List<JSONObject> sheets) {
            new AjExcelSheetExpander(dataSetService, null, null).expand(sheets);
            AjXlsExportUtil.recalculateFormulas(sheets);
            AjExcelChartUtil.refreshCharts(sheets);
            return sheets;
        }

        private XSSFWorkbook xlsx(List<JSONObject> sheets) throws IOException {
            new AjExcelSheetExpander(dataSetService, null, null).expand(sheets);
            AjExcelSheetExpander.materialize(sheets);
            return new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(sheets)));
        }

        private static JSONObject options(List<JSONObject> sheets, int index) {
            return sheets.get(0).getJSONArray("chart").getJSONObject(index).getJSONObject("chartOptions");
        }

        /**
         * chartData 的取值：每格取 v，没有单元格为 null
         */
        private static List<List<Object>> values(JSONArray chartData) {
            List<List<Object>> result = new ArrayList<>();
            for (Object line : chartData) {
                List<Object> row = new ArrayList<>();
                for (Object o : (List<?>) line) {
                    row.add(o == null ? null : ((JSONObject) o).get("v"));
                }
                result.add(row);
            }
            return result;
        }

        private static XSSFChart xlsxChart(XSSFWorkbook workbook, int index) {
            return workbook.getSheetAt(0).getDrawingPatriarch().getCharts().get(index);
        }

        /**
         * 第 index 个系列（柱状或饼图）的 ser 元素
         */
        private static XmlObject ser(XSSFChart chart, int index) {
            if (chart.getCTChart().getPlotArea().sizeOfPieChartArray() > 0) {
                return chart.getCTChart().getPlotArea().getPieChartArray(0).getSerArray(index);
            }
            return chart.getCTChart().getPlotArea().getBarChartArray(0).getSerArray(index);
        }

        private static int seriesCount(XSSFChart chart) {
            if (chart.getCTChart().getPlotArea().sizeOfPieChartArray() > 0) {
                return chart.getCTChart().getPlotArea().getPieChartArray(0).sizeOfSerArray();
            }
            return chart.getCTChart().getPlotArea().getBarChartArray(0).sizeOfSerArray();
        }

        private static CTSerTx tx(XmlObject ser) {
            return ser instanceof org.openxmlformats.schemas.drawingml.x2006.chart.CTPieSer
                    ? ((org.openxmlformats.schemas.drawingml.x2006.chart.CTPieSer) ser).getTx()
                    : ((org.openxmlformats.schemas.drawingml.x2006.chart.CTBarSer) ser).getTx();
        }

        /**
         * 系列名：引用单元格时取缓存，否则取文字
         */
        private static String seriesName(XmlObject ser) {
            CTSerTx tx = tx(ser);
            return tx.isSetStrRef() ? tx.getStrRef().getStrCache().getPtArray(0).getV() : tx.getV();
        }

        private static CTAxDataSource cat(XmlObject ser) {
            return ser instanceof org.openxmlformats.schemas.drawingml.x2006.chart.CTPieSer
                    ? ((org.openxmlformats.schemas.drawingml.x2006.chart.CTPieSer) ser).getCat()
                    : ((org.openxmlformats.schemas.drawingml.x2006.chart.CTBarSer) ser).getCat();
        }

        private static CTNumDataSource val(XmlObject ser) {
            return ser instanceof org.openxmlformats.schemas.drawingml.x2006.chart.CTPieSer
                    ? ((org.openxmlformats.schemas.drawingml.x2006.chart.CTPieSer) ser).getVal()
                    : ((org.openxmlformats.schemas.drawingml.x2006.chart.CTBarSer) ser).getVal();
        }

        /**
         * 分类的缓存文字：按 ptCount、各点的 idx 读出，没有的点为 null
         */
        private static List<String> categories(XmlObject ser) {
            CTAxDataSource cat = cat(ser);
            CTStrData data = cat.isSetStrRef() ? cat.getStrRef().getStrCache() : cat.getStrLit();
            String[] values = new String[(int) data.getPtCount().getVal()];
            for (CTStrVal point : data.getPtList()) {
                values[(int) point.getIdx()] = point.getV();
            }
            return Arrays.asList(values);
        }

        private static String categoryReference(XmlObject ser) {
            return cat(ser).isSetStrRef() ? cat(ser).getStrRef().getF() : null;
        }

        /**
         * 值的缓存：按 ptCount、各点的 idx 读出，没有的点为 null
         */
        private static List<Double> values(XmlObject ser) {
            CTNumDataSource val = val(ser);
            CTNumData data = val.isSetNumRef() ? val.getNumRef().getNumCache() : val.getNumLit();
            Double[] values = new Double[(int) data.getPtCount().getVal()];
            for (CTNumVal point : data.getPtList()) {
                values[(int) point.getIdx()] = Double.valueOf(point.getV());
            }
            return Arrays.asList(values);
        }

        private static String valueReference(XmlObject ser) {
            return val(ser).isSetNumRef() ? val(ser).getNumRef().getF() : null;
        }

        // ========== 1. 按模板行配对 ==========

        @Test
        public void testPreview_pairsByTemplateRow_notPhysicalRow() {
            List<JSONObject> sheets = preview(originRow());

            // 断言：A 列的甲类、乙类下移到 A4、A5，B 列的 10、=B2*2 仍在 B2、B3：按模板行配对，公式取重算后的 20
            JSONArray chartData = options(sheets, 0).getJSONArray("chartData");
            assertEquals(Arrays.asList(Arrays.asList("甲类", 10), Arrays.asList("乙类", 20d)), values(chartData));
            // 断言：暂存的布局用完即移除，不返回给查看器
            assertFalse(options(sheets, 0).containsKey(AjExcelChartUtil.KEY_LAYOUT));
        }

        @Test
        public void testXlsx_pairsByTemplateRow_notPhysicalRow() throws IOException {
            try (XSSFWorkbook workbook = xlsx(originRow())) {
                XmlObject ser = ser(xlsxChart(workbook, 0), 0);
                // 断言：分类引用 A4:A5（甲类、乙类），值引用 B2:B3（10、公式重算后的 20），同预览
                assertEquals(Arrays.asList("甲类", "乙类"), categories(ser));
                assertEquals("s!$A$4:$A$5", categoryReference(ser));
                assertEquals(Arrays.asList(10d, 20d), values(ser));
                assertEquals("s!$B$2:$B$3", valueReference(ser));
            }
        }

        @Test
        public void testPreview_expandedRowPaddedWithinTemplateRow() {
            List<JSONObject> sheets = preview(mixedRows());

            // 断言：模板第 2 行的扩展序号 0~2 配 B2 的 5 与空，模板第 3 行的「尾」配 7（物理行配对会把 7 配给 n2）
            assertEquals(Arrays.asList(Arrays.asList("n1", 5), Arrays.asList("n2", null), Arrays.asList("n3", null),
                    Arrays.asList("尾", 7)), values(options(sheets, 0).getJSONArray("chartData")));
        }

        @Test
        public void testXlsx_expandedRowPaddedWithinTemplateRow() throws IOException {
            try (XSSFWorkbook workbook = xlsx(mixedRows())) {
                XmlObject ser = ser(xlsxChart(workbook, 0), 0);
                // 断言：分类引用连续的 A2:A5；值不连续（B2、空、空、B3），只写缓存值，不引用单元格
                assertEquals(Arrays.asList("n1", "n2", "n3", "尾"), categories(ser));
                assertEquals("s!$A$2:$A$5", categoryReference(ser));
                assertEquals(Arrays.asList(5d, null, null, 7d), values(ser));
                assertNull(valueReference(ser));
            }
        }

        // ========== 3. 横向扩展右移 ==========

        @Test
        public void testPreview_horizontalShift_mapsTemplateColumn() {
            List<JSONObject> sheets = preview(originColumn());

            // 断言：表头取右移后的 D1、E1，数据仍取 B2:C3，公式取重算后的 20（按物理列会取到 B1 的 80 等扩展值）
            JSONObject options = options(sheets, 0);
            assertEquals(Arrays.asList(Arrays.asList("类别", "销量"), Arrays.asList("甲类", 10), Arrays.asList("乙类", 20d)),
                    values(options.getJSONArray("chartData")));
            // 断言：区域记各列的并集，只用于显示；暂存的布局用完即移除
            assertEquals("B1:E3", options.getString("rangeTxt"));
            assertFalse(options.containsKey(AjExcelChartUtil.KEY_LAYOUT));
            // 断言：整体右移的 B1:C1 改成 D1:E1，仍是矩形
            JSONObject row1 = options(sheets, 1);
            assertEquals("D1:E1", row1.getString("rangeTxt"));
            assertEquals(Arrays.asList(3, 4), row1.getJSONArray("rangeArray").getJSONObject(0).getJSONArray("column"));
            assertEquals(Collections.singletonList(Arrays.asList("类别", "销量")), values(row1.getJSONArray("chartData")));
        }

        @Test
        public void testXlsx_horizontalShift_mapsTemplateColumn() throws IOException {
            try (XSSFWorkbook workbook = xlsx(originColumn())) {
                XmlObject ser = ser(xlsxChart(workbook, 0), 0);
                // 断言：系列名取右移后的 E1，分类引用 B2:B3，值引用 C2:C3（10、公式重算后的 20），同预览
                assertEquals(1, seriesCount(xlsxChart(workbook, 0)));
                assertEquals("销量", seriesName(ser));
                assertEquals(Arrays.asList("甲类", "乙类"), categories(ser));
                assertEquals("s!$B$2:$B$3", categoryReference(ser));
                assertEquals(Arrays.asList(10d, 20d), values(ser));
                assertEquals("s!$C$2:$C$3", valueReference(ser));
            }
        }

        // ========== 2. 系列顺序 ==========

        @Test
        public void testXlsx_seriesOrderKept_columnAndPie() throws IOException {
            List<JSONObject> sheets = sheets(staticTable(),
                    chart("column", "echarts|column|default", new int[]{0, 2}, new int[]{0, 2}, STATIC_DATA,
                            CHECK_FIRST, CHECK_FIRST, false, SWAPPED) + ","
                            + chart("pie", "echarts|pie|default", new int[]{0, 2}, new int[]{0, 2}, STATIC_DATA,
                            CHECK_FIRST, CHECK_FIRST, false, SWAPPED) + ","
                            + chart("plain", "echarts|column|default", new int[]{0, 2}, new int[]{0, 2}, STATIC_DATA,
                            CHECK_FIRST, CHECK_FIRST, false, null));
            try (XSSFWorkbook workbook = xlsx(sheets)) {
                // 断言：柱状图按作者的顺序，第一个系列是「加分」（C 列），第二个是「分数」
                XSSFChart column = xlsxChart(workbook, 0);
                assertEquals(2, seriesCount(column));
                assertEquals("加分", seriesName(ser(column, 0)));
                assertEquals("s!$C$2:$C$3", valueReference(ser(column, 0)));
                assertEquals("分数", seriesName(ser(column, 1)));
                // 断言：饼图只画排在第一位的系列（chartmix 取顺序为 0 的系列），即「加分」
                XSSFChart pie = xlsxChart(workbook, 1);
                assertEquals(1, seriesCount(pie));
                assertEquals(Arrays.asList(3d, 4d), values(ser(pie, 0)));
                // 断言：没有顺序（或顺序不变）的普通图表不变
                XSSFChart plain = xlsxChart(workbook, 2);
                assertEquals("分数", seriesName(ser(plain, 0)));
                assertEquals("s!$B$2:$B$3", valueReference(ser(plain, 0)));
            }
        }

        @Test
        public void testPreview_seriesOrderKept_orResetWhenSeriesCountChanges() {
            // 准备参数：静态图表保留作者的顺序；转置的动态图表（每个数据行一个系列）展开后系列数由 1 变成 3，顺序无法对应
            String dynamic = text(4, 0, "#{s.name}") + "," + cell(4, 1, "{\"v\":\"#{s.score}\",\"m\":\"#{s.score}\"}");
            List<JSONObject> sheets = preview(sheets(staticTable() + "," + dynamic,
                    chart("column", "echarts|column|default", new int[]{0, 2}, new int[]{0, 2}, STATIC_DATA,
                            CHECK_FIRST, CHECK_FIRST, false, SWAPPED) + ","
                            + chart("trans", "echarts|column|default", new int[]{4, 4}, new int[]{0, 1},
                            "[[{\"v\":\"#{s.name}\"},{\"v\":\"#{s.score}\"}]]", CHECK_NONE, CHECK_FIRST, true,
                            "{\"0\":0,\"length\":1}")));

            // 断言：静态图表的系列顺序原样返回，查看器按它重画
            assertEquals(JSON.parseObject(SWAPPED), options(sheets, 0).getJSONObject("chartDataSeriesOrder"));
            // 断言：转置后 3 个系列（n1~n3），保存的 1 个系列的顺序无法对应，按原顺序返回（不冒充作者的设置）
            assertEquals(3, options(sheets, 1).getJSONArray("chartData").size());
            assertEquals(JSON.parseObject("{\"0\":0,\"1\":1,\"2\":2,\"length\":3}"), options(sheets, 1).getJSONObject("chartDataSeriesOrder"));
        }
    }

    // TODO @AI：应该AjDataSetService 所爱 的 Test 噢。DONE：（原 AjExcelChartReviewTest，并入为本类的 @Nested ReviewTest；实际被测的是 AjExcelChartUtil.refreshCharts，AjDataSetService 只是 mock 的数据来源）
    /**
     * 图表（上游 IB74GZ）的评审场景：公式重算后的 chartData 与 xlsx 缓存、作者显式的转置与标题设置、
     * 不需要图表的路径与大范围图表的 chartData、只有部分列扩展的数据区域、数据恰好一行（展开前后行列数相同）时的标题识别
     */
    @Nested
    class ReviewTest {

        private AjDataSetService dataSetService;

        @BeforeEach
        public void setUp() {
            dataSetService = Mockito.mock(AjDataSetService.class);
            List<JSONObject> rows = new ArrayList<>();
            for (int i = 1; i <= 3; i++) {
                rows.add(new JSONObject().fluentPut("name", "n" + i).fluentPut("score", i * 10).fluentPut("bonus", i));
            }
            Mockito.when(dataSetService.getDataSetDataPage(eq("s"), any())).thenReturn(new PageResult<>(rows, 0L));
            List<JSONObject> one = new ArrayList<>();
            one.add(new JSONObject().fluentPut("name", "单").fluentPut("score", 42));
            Mockito.when(dataSetService.getDataSetDataPage(eq("one"), any())).thenReturn(new PageResult<>(one, 0L));
        }

        // ========== 模板 ==========

        private static final String CHECK_NONE = "{\"exits\":false,\"range\":[0,0]}";
        private static final String CHECK_FIRST = "{\"exits\":true,\"range\":[0,0]}";

        /**
         * 「图表」工作表 A1:C3：表头、占位符行（分数、加分是数值）、合计行（SUM 公式，模板缓存的是对着占位符算出的 0）
         */
        private static final String TABLE_CHART_DATA = "[[{\"v\":\"姓名\"},{\"v\":\"分数\"},{\"v\":\"加分\"}],"
                + "[{\"v\":\"#{s.name}\"},{\"v\":\"#{s.score}\"},{\"v\":\"#{s.bonus}\"}],"
                + "[{\"v\":\"合计\"},{\"v\":0,\"m\":\"0\",\"f\":\"=SUM(B2:B2)\"},{\"v\":0,\"m\":\"0\",\"f\":\"=SUM(C2:C2)\"}]]";
        /**
         * 「汇总」工作表 A1:D3：3 行 × 4 列，D2 跨表引用「图表」的分数列（模板缓存 0）
         */
        private static final String SUMMARY_CHART_DATA = "[[null,{\"v\":\"一月\"},{\"v\":\"二月\"},{\"v\":\"三月\"}],"
                + "[{\"v\":\"甲\"},{\"v\":1},{\"v\":2},{\"v\":0,\"m\":\"0\",\"f\":\"=SUM(图表!B2:B2)\"}],"
                + "[{\"v\":\"乙\"},{\"v\":4},{\"v\":5},{\"v\":6}]]";

        private static String chart(String id, String type, int[] rows, int[] columns, int left, int top, String chartData,
                                    String rowCheck, String columnCheck, boolean transpose) {
            return "{\"chart_id\":\"" + id + "\",\"width\":400,\"height\":250,\"left\":" + left + ",\"top\":" + top
                    + ",\"chartOptions\":{\"chart_id\":\"" + id + "\",\"chartAllType\":\"" + type + "\",\"rangeTxt\":\"\","
                    + "\"rangeArray\":[{\"row\":[" + rows[0] + "," + rows[1] + "],\"column\":[" + columns[0] + "," + columns[1] + "]}],"
                    + "\"chartData\":" + chartData + ",\"rangeRowCheck\":" + rowCheck + ",\"rangeColCheck\":" + columnCheck
                    + ",\"rangeConfigCheck\":" + transpose + ",\"defaultOption\":{\"title\":{\"show\":false},\"legend\":{\"show\":true}}}}";
        }

        private static String cell(int r, int c, String v) {
            return "{\"r\":" + r + ",\"c\":" + c + ",\"v\":" + v + "}";
        }

        /**
         * 工作簿：
         * 1. 「图表」：A1:C3 展开成 A1:C5，合计行在第 5 行；三个图表引用 A1:C3：自动识别的柱状图、显式转置的柱状图、显式转置的饼图
         * 2. 「汇总」：静态表格，显式转置的图表（A1:D3，非方形，含跨表公式）、自定义标题的纯数值图表（A5:C6，首行为标题）
         * 3. 「换行」：A2 是三行文字，图表在第 4 行（top 65 = 3 行 × 20 + 5）
         * 4. 「大范围」：只有两个单元格，图表的数据区域是 A1:D200000
         * 4. 「单列」：图表 A1:B2，只有 A2 是动态单元格（展开成 3 行），B2 是静态数值；B3、B4 是图表区域外的其他内容（文字、数值）
         * 5. 「一行」：图表 A1:B2，表头 + 占位符行，数据集恰好一行（展开前后行列数相同）；保存的标题行列是 chartmix 对占位符的识别结果（都没有）
         */
        private static List<JSONObject> workbook() {
            String chartSheet = "{\"name\":\"图表\",\"config\":{},\"celldata\":["
                    + cell(0, 0, "{\"v\":\"姓名\",\"m\":\"姓名\"}") + "," + cell(0, 1, "{\"v\":\"分数\",\"m\":\"分数\"}") + ","
                    + cell(0, 2, "{\"v\":\"加分\",\"m\":\"加分\"}") + ","
                    + cell(1, 0, "{\"v\":\"#{s.name}\",\"m\":\"#{s.name}\",\"ct\":{\"fa\":\"@\",\"t\":\"s\"}}") + ","
                    + cell(1, 1, "{\"v\":\"#{s.score}\",\"m\":\"#{s.score}\"}") + ","
                    + cell(1, 2, "{\"v\":\"#{s.bonus}\",\"m\":\"#{s.bonus}\"}") + ","
                    + cell(2, 0, "{\"v\":\"合计\",\"m\":\"合计\"}") + ","
                    + cell(2, 1, "{\"v\":0,\"m\":\"0\",\"f\":\"=SUM(B2:B2)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}") + ","
                    + cell(2, 2, "{\"v\":0,\"m\":\"0\",\"f\":\"=SUM(C2:C2)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}")
                    + "],\"chart\":["
                    // 自动：保存的标题行列就是 chartmix 对模板缓存的识别结果（标题行 0~1、标题列 0），没有转置
                    + chart("auto", "echarts|column|default", new int[]{0, 2}, new int[]{0, 2}, 300, 0, TABLE_CHART_DATA,
                    "{\"exits\":true,\"range\":[0,1]}", CHECK_FIRST, false) + ","
                    + chart("trans", "echarts|column|default", new int[]{0, 2}, new int[]{0, 2}, 300, 300, TABLE_CHART_DATA,
                    CHECK_FIRST, CHECK_FIRST, true) + ","
                    + chart("pie", "echarts|pie|default", new int[]{0, 2}, new int[]{0, 2}, 300, 600, TABLE_CHART_DATA,
                    CHECK_FIRST, CHECK_FIRST, true)
                    + "]}";
            String summarySheet = "{\"name\":\"汇总\",\"config\":{},\"celldata\":["
                    + cell(0, 1, "{\"v\":\"一月\",\"m\":\"一月\"}") + "," + cell(0, 2, "{\"v\":\"二月\",\"m\":\"二月\"}") + ","
                    + cell(0, 3, "{\"v\":\"三月\",\"m\":\"三月\"}") + ","
                    + cell(1, 0, "{\"v\":\"甲\",\"m\":\"甲\"}") + "," + cell(1, 1, "{\"v\":1,\"m\":\"1\"}") + ","
                    + cell(1, 2, "{\"v\":2,\"m\":\"2\"}") + ","
                    + cell(1, 3, "{\"v\":0,\"m\":\"0\",\"f\":\"=SUM(图表!B2:B2)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}") + ","
                    + cell(2, 0, "{\"v\":\"乙\",\"m\":\"乙\"}") + "," + cell(2, 1, "{\"v\":4,\"m\":\"4\"}") + ","
                    + cell(2, 2, "{\"v\":5,\"m\":\"5\"}") + "," + cell(2, 3, "{\"v\":6,\"m\":\"6\"}") + ","
                    + cell(4, 0, "{\"v\":1,\"m\":\"1\"}") + "," + cell(4, 1, "{\"v\":2,\"m\":\"2\"}") + "," + cell(4, 2, "{\"v\":3,\"m\":\"3\"}") + ","
                    + cell(5, 0, "{\"v\":4,\"m\":\"4\"}") + "," + cell(5, 1, "{\"v\":5,\"m\":\"5\"}") + "," + cell(5, 2, "{\"v\":6,\"m\":\"6\"}")
                    + "],\"chart\":["
                    + chart("static", "echarts|line|default", new int[]{0, 2}, new int[]{0, 3}, 400, 40, SUMMARY_CHART_DATA,
                    CHECK_FIRST, CHECK_FIRST, true) + ","
                    // 自定义标题：纯数值区域，作者勾选了「第 1 行为标题」（chartmix 自动识别为没有标题）
                    + chart("custom", "echarts|column|default", new int[]{4, 5}, new int[]{0, 2}, 400, 400,
                    "[[{\"v\":1},{\"v\":2},{\"v\":3}],[{\"v\":4},{\"v\":5},{\"v\":6}]]", CHECK_FIRST, CHECK_NONE, false)
                    + "]}";
            String bigSheet = "{\"name\":\"大范围\",\"config\":{},\"celldata\":["
                    + cell(0, 0, "{\"v\":\"x\",\"m\":\"x\"}") + "," + cell(1, 0, "{\"v\":1,\"m\":\"1\"}")
                    + "],\"chart\":["
                    + chart("big", "echarts|column|default", new int[]{0, 199_999}, new int[]{0, 3}, 400, 0,
                    "[[{\"v\":\"x\"},null,null,null],[{\"v\":1},null,null,null]]", CHECK_NONE, CHECK_NONE, false)
                    + "]}";
            String singleSheet = "{\"name\":\"单列\",\"config\":{},\"celldata\":["
                    + cell(0, 0, "{\"v\":\"名称\",\"m\":\"名称\"}") + "," + cell(0, 1, "{\"v\":\"分数\",\"m\":\"分数\"}") + ","
                    + cell(1, 0, "{\"v\":\"#{s.name}\",\"m\":\"#{s.name}\"}") + "," + cell(1, 1, "{\"v\":5,\"m\":\"5\"}") + ","
                    + cell(2, 1, "{\"v\":\"邻列\",\"m\":\"邻列\"}") + "," + cell(3, 1, "{\"v\":99,\"m\":\"99\"}")
                    + "],\"chart\":["
                    + chart("single", "echarts|column|default", new int[]{0, 1}, new int[]{0, 1}, 400, 0,
                    "[[{\"v\":\"名称\"},{\"v\":\"分数\"}],[{\"v\":\"#{s.name}\"},{\"v\":5}]]", CHECK_FIRST, CHECK_FIRST, false)
                    + "]}";
            String oneSheet = "{\"name\":\"一行\",\"config\":{},\"celldata\":["
                    + cell(0, 0, "{\"v\":\"姓名\",\"m\":\"姓名\"}") + "," + cell(0, 1, "{\"v\":\"分数\",\"m\":\"分数\"}") + ","
                    + cell(1, 0, "{\"v\":\"#{one.name}\",\"m\":\"#{one.name}\"}") + ","
                    + cell(1, 1, "{\"v\":\"#{one.score}\",\"m\":\"#{one.score}\"}")
                    + "],\"chart\":["
                    + chart("one", "echarts|column|default", new int[]{0, 1}, new int[]{0, 1}, 400, 0,
                    "[[{\"v\":\"姓名\"},{\"v\":\"分数\"}],[{\"v\":\"#{one.name}\"},{\"v\":\"#{one.score}\"}]]",
                    CHECK_NONE, CHECK_NONE, false)
                    + "]}";
            String json = "[" + chartSheet + "," + summarySheet + "," + bigSheet + "," + singleSheet + "," + oneSheet + "]";
            return new ArrayList<>(JSON.parseArray(json).toJavaList(JSONObject.class));
        }

        // ========== 调用 ==========

        private List<JSONObject> expand() {
            List<JSONObject> sheets = workbook();
            new AjExcelSheetExpander(dataSetService, null, null).expand(sheets);
            return sheets;
        }

        /**
         * 预览：同 AjExcelServiceImpl#buildPreviewRespVO 的顺序
         */
        private List<JSONObject> preview() {
            List<JSONObject> sheets = expand();
            AjXlsExportUtil.recalculateFormulas(sheets);
            AjExcelChartUtil.refreshCharts(sheets);
            return sheets;
        }

        /**
         * 导出 xlsx；指定了 -Daj.review.out（文件路径）时另存一份，供人工打开、比对
         */
        private XSSFWorkbook xlsx() throws IOException {
            List<JSONObject> sheets = expand();
            AjExcelSheetExpander.materialize(sheets);
            byte[] bytes = AjXlsExportUtil.toXlsxBytes(sheets);
            String out = System.getProperty("aj.review.out");
            if (out != null && !out.isEmpty()) {
                Files.write(Paths.get(out), bytes);
            }
            return new XSSFWorkbook(new ByteArrayInputStream(bytes));
        }

        private static JSONObject chartObj(List<JSONObject> sheets, int sheet, String id) {
            for (Object item : sheets.get(sheet).getJSONArray("chart")) {
                if (id.equals(((JSONObject) item).getString("chart_id"))) {
                    return (JSONObject) item;
                }
            }
            throw new IllegalArgumentException(id);
        }

        private static JSONObject options(List<JSONObject> sheets, int sheet, String id) {
            return chartObj(sheets, sheet, id).getJSONObject("chartOptions");
        }

        private static XDDFChartData chartData(XSSFWorkbook workbook, int sheet, int index) {
            List<XSSFChart> charts = workbook.getSheetAt(sheet).getDrawingPatriarch().getCharts();
            return charts.get(index).getChartSeries().get(0);
        }

        private static List<Double> values(XDDFChartData.Series series) {
            List<Double> values = new ArrayList<>();
            for (int i = 0; i < series.getValuesData().getPointCount(); i++) {
                Number value = series.getValuesData().getPointAt(i);
                values.add(value == null ? null : value.doubleValue());
            }
            return values;
        }

        private static List<String> categories(XDDFChartData.Series series) {
            List<String> categories = new ArrayList<>();
            for (int i = 0; i < series.getCategoryData().getPointCount(); i++) {
                categories.add(String.valueOf(series.getCategoryData().getPointAt(i)));
            }
            return categories;
        }

        /**
         * 柱状图第 index 个系列的缓存值：按 ptCount、各点的 idx 读出，没有的点为 null（只写缓存值时空值不写点，POI 的 getPointAt 读不了）
         */
        private static List<Double> barCachedValues(XSSFWorkbook workbook, int sheet, int chart, int index) {
            XSSFChart xssfChart = workbook.getSheetAt(sheet).getDrawingPatriarch().getCharts().get(chart);
            CTNumDataSource val = xssfChart.getCTChart().getPlotArea().getBarChartArray(0).getSerArray(index).getVal();
            CTNumData data = val.isSetNumRef() ? val.getNumRef().getNumCache() : val.getNumLit();
            Double[] values = new Double[(int) data.getPtCount().getVal()];
            for (CTNumVal point : data.getPtList()) {
                values[(int) point.getIdx()] = Double.valueOf(point.getV());
            }
            return Arrays.asList(values);
        }

        /**
         * 柱状图第 index 个系列的名称
         */
        private static String barSeriesName(XSSFWorkbook workbook, int sheet, int chart, int index) {
            XSSFChart xssfChart = workbook.getSheetAt(sheet).getDrawingPatriarch().getCharts().get(chart);
            return xssfChart.getCTChart().getPlotArea().getBarChartArray(0).getSerArray(index).getTx().getV();
        }

        // ========== 1. 公式重算后的值 ==========

        @Test
        public void testPreview_chartDataAfterFormulaRecalculation() {
            List<JSONObject> sheets = preview();

            // 展开后合计行在第 5 行：chartData 取重算后的 60，不是模板缓存的 0
            JSONArray data = options(sheets, 0, "auto").getJSONArray("chartData");
            assertEquals(5, data.size());
            assertEquals(60d, data.getJSONArray(4).getJSONObject(1).getDoubleValue("v"), 0.001);
            assertEquals("60", data.getJSONArray(4).getJSONObject(1).getString("m"));
            // 跨表公式：汇总!D2 = SUM(图表!B2:B4)
            JSONArray summary = options(sheets, 1, "static").getJSONArray("chartData");
            assertEquals(60d, summary.getJSONArray(1).getJSONObject(3).getDoubleValue("v"), 0.001);
        }

        @Test
        public void testXlsx_seriesCacheAfterFormulaRecalculation() throws IOException {
            try (XSSFWorkbook workbook = xlsx()) {
                // 自动识别的柱状图：每个内容列一个系列，合计行的缓存是重算后的 60、6
                XDDFChartData auto = chartData(workbook, 0, 0);
                assertEquals(2, auto.getSeriesCount());
                assertEquals(Arrays.asList(10d, 20d, 30d, 60d), values(auto.getSeries(0)));
                assertEquals(Arrays.asList(1d, 2d, 3d, 6d), values(auto.getSeries(1)));
                assertEquals("图表!$B$2:$B$5", auto.getSeries(0).getValuesData().getDataRangeReference());
                // 跨表公式的缓存：汇总!D2 是 60
                XDDFChartData summary = chartData(workbook, 1, 0);
                assertEquals(Arrays.asList(1d, 2d, 60d), values(summary.getSeries(0)));
            }
        }

        // ========== 2. 作者显式的转置、标题设置 ==========

        @Test
        public void testPreview_explicitSettingsKept() {
            List<JSONObject> sheets = preview();

            // 显式转置（扩行）：保留转置与标题行列，区域划分按展开后的行数
            JSONObject trans = options(sheets, 0, "trans");
            assertTrue(trans.getBooleanValue("rangeConfigCheck"));
            assertEquals(JSON.parseObject(CHECK_FIRST), trans.getJSONObject("rangeRowCheck"));
            assertEquals(JSON.parseObject(CHECK_FIRST), trans.getJSONObject("rangeColCheck"));
            JSONObject split = trans.getJSONObject("rangeSplitArray");
            assertEquals("normal", split.getString("type"));
            assertEquals(Arrays.asList(1, 4), split.getJSONObject("content").getJSONArray("row").toJavaList(Integer.class));
            // 自动识别（扩行）：按展开后的数据重新识别为标题行 0、标题列 0
            JSONObject auto = options(sheets, 0, "auto");
            assertFalse(auto.getBooleanValue("rangeConfigCheck"));
            assertEquals(JSON.parseObject(CHECK_FIRST), auto.getJSONObject("rangeRowCheck"));
            assertEquals(JSON.parseObject(CHECK_FIRST), auto.getJSONObject("rangeColCheck"));
            // 静态图表：转置、自定义标题原样保留
            assertTrue(options(sheets, 1, "static").getBooleanValue("rangeConfigCheck"));
            JSONObject custom = options(sheets, 1, "custom");
            assertEquals(JSON.parseObject(CHECK_FIRST), custom.getJSONObject("rangeRowCheck"));
            assertEquals(JSON.parseObject(CHECK_NONE), custom.getJSONObject("rangeColCheck"));
            assertEquals("topbottom", custom.getJSONObject("rangeSplitArray").getString("type"));
        }

        @Test
        public void testXlsx_explicitTransposeAndTitles() throws IOException {
            try (XSSFWorkbook workbook = xlsx()) {
                // 显式转置（扩行）：每个内容行一个系列（n1、n2、n3、合计），分类取标题行
                XDDFChartData trans = chartData(workbook, 0, 1);
                assertEquals(4, trans.getSeriesCount());
                assertEquals(Arrays.asList(10d, 1d), values(trans.getSeries(0)));
                assertEquals(Arrays.asList(60d, 6d), values(trans.getSeries(3)));
                assertEquals(Arrays.asList("分数", "加分"), categories(trans.getSeries(0)));
                assertEquals("图表!$B$2:$C$2", trans.getSeries(0).getValuesData().getDataRangeReference());
                assertEquals("图表!$B$1:$C$1", trans.getSeries(0).getCategoryData().getDataRangeReference());
                assertEquals("合计", barSeriesName(workbook, 0, 1, 3));
                // 显式转置的饼图：取第一个内容行
                XDDFChartData pie = chartData(workbook, 0, 2);
                assertInstanceOf(XDDFPieChartData.class, pie);
                assertEquals(1, pie.getSeriesCount());
                assertEquals(Arrays.asList(10d, 1d), values(pie.getSeries(0)));
                assertEquals(Arrays.asList("分数", "加分"), categories(pie.getSeries(0)));
                // 静态、显式转置、非方形：甲、乙两个系列，各 3 个分类
                XDDFChartData summary = chartData(workbook, 1, 0);
                assertEquals(2, summary.getSeriesCount());
                assertEquals(Arrays.asList("一月", "二月", "三月"), categories(summary.getSeries(0)));
                assertEquals(Arrays.asList(4d, 5d, 6d), values(summary.getSeries(1)));
                // 自定义标题（首行为标题、没有标题列）：3 个系列，系列名取首行，一个分类
                XDDFChartData custom = chartData(workbook, 1, 1);
                assertEquals(3, custom.getSeriesCount());
                assertEquals(Arrays.asList(5d), values(custom.getSeries(1)));
                assertEquals("2", barSeriesName(workbook, 1, 1, 1));
            }
        }

        // ========== 3. 不需要图表的路径、大范围图表 ==========

        @Test
        public void testExpand_noChartDataForPdf() {
            // 公共的展开（PDF、xlsx 都经过）不生成 chartData：大范围图表保留模板里的 2 行
            List<JSONObject> sheets = expand();
            assertEquals(2, options(sheets, 2, "big").getJSONArray("chartData").size());
        }

        @Test
        public void testPreview_bigRangeClampedToSheet() throws IOException {
            // 预览：chartData 只到工作表的有效行数（Luckysheet 默认 84 行），没有单元格的行共用一个空行
            List<JSONObject> sheets = preview();
            JSONArray data = options(sheets, 2, "big").getJSONArray("chartData");
            assertEquals(84, data.size());
            assertSame(data.get(10), data.get(80));
            assertEquals(4, data.getJSONArray(10).size());
            // xlsx：同样只到有效行数
            try (XSSFWorkbook workbook = xlsx()) {
                XDDFChartData big = chartData(workbook, 2, 0);
                assertTrue(big.getSeries(0).getValuesData().getPointCount() <= 84);
            }
        }

        // ========== 4. 只有部分列扩展、数据恰好一行 ==========

        @Test
        public void testPreview_singleColumnExpand_noNeighbourRowsMixedIn() {
            List<JSONObject> sheets = preview();

            // 数据区域按 A 列扩展到 A1:B4；A 列 3 行数据全部保留（不截断），B 列只有原来的 B1:B2，B3「邻列」、B4 99 不混入
            JSONObject options = options(sheets, 3, "single");
            assertEquals(Arrays.asList(0, 3), options.getJSONArray("rangeArray").getJSONObject(0).getJSONArray("row").toJavaList(Integer.class));
            assertEquals("A1:B4", options.getString("rangeTxt"));
            JSONArray data = options.getJSONArray("chartData");
            assertEquals(4, data.size());
            assertEquals(Arrays.asList("名称", "n1", "n2", "n3"), Arrays.asList(data.getJSONArray(0).getJSONObject(0).getString("v"),
                    data.getJSONArray(1).getJSONObject(0).getString("v"), data.getJSONArray(2).getJSONObject(0).getString("v"),
                    data.getJSONArray(3).getJSONObject(0).getString("v")));
            assertEquals(5, data.getJSONArray(1).getJSONObject(1).getIntValue("v"));
            assertNull(data.getJSONArray(2).get(1));
            assertNull(data.getJSONArray(3).get(1));
            // 暂存的布局用完即移除，不返回给查看器
            assertFalse(options.containsKey(AjExcelChartUtil.KEY_LAYOUT));
        }

        @Test
        public void testXlsx_singleColumnExpand_sameDataAsPreview() throws IOException {
            try (XSSFWorkbook workbook = xlsx()) {
                // 同预览：分类 n1~n3（引用 A2:A4），「分数」系列 5、空、空；B 列只写缓存值，不引用 B2:B4（会带进邻列的 99）
                XDDFChartData single = chartData(workbook, 3, 0);
                assertEquals(1, single.getSeriesCount());
                assertEquals(Arrays.asList("n1", "n2", "n3"), categories(single.getSeries(0)));
                assertEquals("单列!$A$2:$A$4", single.getSeries(0).getCategoryData().getDataRangeReference());
                assertEquals(Arrays.asList(5d, null, null), barCachedValues(workbook, 3, 0, 0));
                assertFalse(workbook.getSheetAt(3).getDrawingPatriarch().getCharts().get(0).getCTChart().getPlotArea()
                        .getBarChartArray(0).getSerArray(0).getVal().isSetNumRef());
                assertEquals("分数", barSeriesName(workbook, 3, 0, 0));
            }
        }

        @Test
        public void testPreview_oneRowDynamic_headerInferenceRefreshed() {
            List<JSONObject> sheets = preview();

            // 展开前后都是 2 行 × 2 列：保存的「都没有标题」是对占位符的识别结果，按展开后的数据重新识别为标题行 0、标题列 0
            JSONObject options = options(sheets, 4, "one");
            assertEquals(2, options.getJSONArray("chartData").size());
            assertEquals(JSON.parseObject(CHECK_FIRST), options.getJSONObject("rangeRowCheck"));
            assertEquals(JSON.parseObject(CHECK_FIRST), options.getJSONObject("rangeColCheck"));
            assertEquals("normal", options.getJSONObject("rangeSplitArray").getString("type"));
        }

        @Test
        public void testXlsx_oneRowDynamic_headerInferenceRefreshed() throws IOException {
            try (XSSFWorkbook workbook = xlsx()) {
                // 同预览：一个系列「分数」，分类「单」，值 42
                XDDFChartData one = chartData(workbook, 4, 0);
                assertEquals(1, one.getSeriesCount());
                assertEquals("分数", barSeriesName(workbook, 4, 0, 0));
                assertEquals(Arrays.asList("单"), categories(one.getSeries(0)));
                assertEquals(Arrays.asList(42d), values(one.getSeries(0)));
            }
        }
    }

    /**
     * 显式系列（浏览器导入的跨工作表图表，chartOptions.seriesRefs）：展开按公式引用改写、预览重取 chartData、导出 xlsx 写跨表引用
     */
    @Nested
    class SeriesRefsTest {

        /**
         * 浏览器导入时持久化的显式系列（前端 xlsxNative.ts 的 toSeriesRefs，harness/xlsx-native-check.mjs 断言同一写法）：
         * 分类、数值即使是一格也写成区域（$A$2:$A$2），系列名是一格（$B$1）
         */
        private static final String BROWSER_REFS = "{\"categoryRef\":\"'销售数据'!$A$2:$A$2\",\"series\":["
                + "{\"nameRef\":\"'销售数据'!$B$1\",\"valueRef\":\"'销售数据'!$B$2:$B$2\"},"
                + "{\"name\":\"预算\",\"valueRef\":\"'趋势'!$B$2:$B$4\"}]}";

        private List<JSONObject> workbook(String type) {
            return workbook(type, BROWSER_REFS);
        }

        /**
         * 工作表 0「趋势」放图表，B2:B4 是静态的「预算」；工作表 1「销售数据」A2、B2 是占位符，展开成 3 行。
         * 图表两个系列：「分数」引用销售数据的 B 列（系列名引用 B1），「预算」是字面名、引用趋势的 B2:B4；分类取销售数据的 A 列
         */
        private List<JSONObject> workbook(String type, String refs) {
            String chart = "{\"chart_id\":\"x\",\"width\":400,\"height\":250,\"left\":300,\"top\":0,\"chartOptions\":{"
                    + "\"chart_id\":\"x\",\"chartAllType\":\"" + type + "\",\"rangeArray\":[],\"rangeTxt\":\"\","
                    + "\"seriesRefs\":" + refs + ","
                    + "\"chartData\":[],\"rangeRowCheck\":{\"exits\":true,\"range\":[0,0]},\"rangeColCheck\":{\"exits\":true,\"range\":[0,0]},"
                    + "\"defaultOption\":{\"title\":{\"show\":true,\"text\":\"跨表\"},\"legend\":{\"show\":false}}}}";
            String json = "[{\"name\":\"趋势\",\"config\":{},\"celldata\":["
                    + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"预算\",\"m\":\"预算\"}},"
                    + "{\"r\":1,\"c\":1,\"v\":{\"v\":15,\"m\":\"15\"}},{\"r\":2,\"c\":1,\"v\":{\"v\":18,\"m\":\"18\"}},"
                    + "{\"r\":3,\"c\":1,\"v\":{\"v\":32,\"m\":\"32\"}}],\"chart\":[" + chart + "]},"
                    + "{\"name\":\"销售数据\",\"config\":{},\"celldata\":["
                    + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"姓名\",\"m\":\"姓名\"}},{\"r\":0,\"c\":1,\"v\":{\"v\":\"分数\",\"m\":\"分数\"}},"
                    + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"#{s.name}\",\"m\":\"#{s.name}\"}}," + SCORE_NUMBER + "]}]";
            return expand(new ArrayList<>(JSON.parseArray(json).toJavaList(JSONObject.class)));
        }

        /**
         * 不展开的两表：「趋势」放图表；「数据」A2:A5 为 m1..m4，B2、B4、B5 为 1、3、4（B3 空），工作表声明 10 行。
         * 图表的分类、数值引用到第 70 行（末尾超出声明的行数、全空），一个系列没有系列名，图例在右上
         */
        private static List<JSONObject> blankTailWorkbook() {
            String chart = "{\"chart_id\":\"t\",\"width\":400,\"height\":250,\"left\":300,\"top\":0,\"chartOptions\":{"
                    + "\"chart_id\":\"t\",\"chartAllType\":\"echarts|line|default\",\"rangeArray\":[],\"rangeTxt\":\"\","
                    + "\"seriesRefs\":{\"categoryRef\":\"'数据'!$A$2:$A$70\",\"series\":[{\"valueRef\":\"'数据'!$B$2:$B$70\"}]},"
                    + "\"chartData\":[],\"rangeRowCheck\":{\"exits\":true,\"range\":[0,0]},\"rangeColCheck\":{\"exits\":true,\"range\":[0,0]},"
                    + "\"defaultOption\":{\"title\":{\"show\":false},"
                    + "\"legend\":{\"show\":true,\"position\":{\"value\":\"right-top\",\"direction\":\"vertical\"}}}}}";
            StringBuilder cells = new StringBuilder();
            int[] values = {1, 0, 3, 4};
            for (int i = 0; i < values.length; i++) {
                cells.append(cells.length() > 0 ? "," : "").append("{\"r\":").append(i + 1)
                        .append(",\"c\":0,\"v\":{\"v\":\"m").append(i + 1).append("\",\"m\":\"m").append(i + 1).append("\"}}");
                if (values[i] != 0) {
                    cells.append(",{\"r\":").append(i + 1).append(",\"c\":1,\"v\":{\"v\":").append(values[i])
                            .append(",\"m\":\"").append(values[i]).append("\"}}");
                }
            }
            String json = "[{\"name\":\"趋势\",\"config\":{},\"celldata\":[],\"chart\":[" + chart + "]},"
                    + "{\"name\":\"数据\",\"row\":10,\"config\":{},\"celldata\":[" + cells + "]}]";
            return new ArrayList<>(JSON.parseArray(json).toJavaList(JSONObject.class));
        }

        /**
         * chartData 的各行（第 0 行之后）：每格取 v 的文字（数值不区分 Integer、Long），没有为 null
         */
        private static List<List<Object>> points(JSONArray chartData) {
            List<List<Object>> result = new ArrayList<>();
            for (int i = 1; i < chartData.size(); i++) {
                List<Object> line = new ArrayList<>();
                for (Object cell : chartData.getJSONArray(i)) {
                    line.add(cell == null ? null : StrUtil.toStringOrNull(((JSONObject) cell).get("v")));
                }
                result.add(line);
            }
            return result;
        }

        private JSONObject refs(List<JSONObject> sheets) {
            return options(sheets, 0).getJSONObject("seriesRefs");
        }

        @Test
        public void testExpand_refsShiftedLikeFormulas() {
            List<JSONObject> sheets = workbook("echarts|line|smooth");

            // 断言：销售数据的分类、数值随展开延伸到 3 行（工作表名是否加引号按 POI 的公式写法）；没有扩展的系列名、趋势的引用不变
            JSONObject refs = refs(sheets);
            assertEquals("销售数据!$A$2:$A$4", refs.getString("categoryRef").replace("'", ""));
            JSONArray series = refs.getJSONArray("series");
            assertEquals("'销售数据'!$B$1", series.getJSONObject(0).getString("nameRef"));
            assertEquals("销售数据!$B$2:$B$4", series.getJSONObject(0).getString("valueRef").replace("'", ""));
            assertEquals("'趋势'!$B$2:$B$4", series.getJSONObject(1).getString("valueRef"));
            // 断言：数据区域不变（仍为空），图表位置不变
            assertTrue(options(sheets, 0).getJSONArray("rangeArray").isEmpty());
            assertEquals(0, sheets.get(0).getJSONArray("chart").getJSONObject(0).getIntValue("top"));
        }

        @Test
        public void testPreview_chartDataFromRefs() {
            List<JSONObject> sheets = workbook("echarts|line|smooth");
            AjExcelChartUtil.refreshCharts(sheets);

            // 断言：第 0 行系列名（引用的「分数」、字面的「预算」），之后每行 [分类, 分数, 预算]
            JSONObject options = options(sheets, 0);
            JSONArray chartData = options.getJSONArray("chartData");
            assertEquals(4, chartData.size());
            assertNull(chartData.getJSONArray(0).get(0));
            assertEquals("分数", chartData.getJSONArray(0).getJSONObject(1).getString("v"));
            assertEquals("预算", chartData.getJSONArray(0).getJSONObject(2).getString("v"));
            assertEquals("n3", chartData.getJSONArray(3).getJSONObject(0).getString("v"));
            assertEquals(30, chartData.getJSONArray(3).getJSONObject(1).getIntValue("v"));
            assertEquals(32, chartData.getJSONArray(3).getJSONObject(2).getIntValue("v"));
            // 断言：标题行列固定、不转置，区域划分为 normal，内容是 2 列
            assertEquals(JSON.parseObject("{\"exits\":true,\"range\":[0,0]}"), options.getJSONObject("rangeRowCheck"));
            assertEquals(JSON.parseObject("{\"exits\":true,\"range\":[0,0]}"), options.getJSONObject("rangeColCheck"));
            assertFalse(options.getBooleanValue("rangeConfigCheck"));
            JSONObject split = options.getJSONObject("rangeSplitArray");
            assertEquals("normal", split.getString("type"));
            assertEquals(Arrays.asList(1, 2), split.getJSONObject("content").getJSONArray("column").toJavaList(Integer.class));
        }

        @Test
        public void testExpand_singleCellRefs() {
            // 准备参数：分类、数值写成单格（旧的写法、手写的引用），系列名引用一格展开的占位符
            List<JSONObject> sheets = workbook("echarts|line|default", "{\"categoryRef\":\"'销售数据'!$A$2\",\"series\":["
                    + "{\"nameRef\":\"'销售数据'!$B$1\",\"valueRef\":\"'销售数据'!$B$2\"},"
                    + "{\"nameRef\":\"'销售数据'!$A$2\",\"valueRef\":\"'趋势'!$B$2:$B$4\"}]}");

            // 断言：分类、数值按区域延伸到展开后的 3 行；系列名仍是一格（展开出的第一行）
            JSONObject refs = refs(sheets);
            assertEquals("销售数据!$A$2:$A$4", refs.getString("categoryRef").replace("'", ""));
            JSONArray series = refs.getJSONArray("series");
            assertEquals("'销售数据'!$B$1", series.getJSONObject(0).getString("nameRef"));
            assertEquals("销售数据!$B$2:$B$4", series.getJSONObject(0).getString("valueRef").replace("'", ""));
            assertEquals("'销售数据'!$A$2", series.getJSONObject(1).getString("nameRef"));
            // 断言：预览三个点，第二个系列名取展开的第一行
            AjExcelChartUtil.refreshCharts(sheets);
            JSONArray chartData = options(sheets, 0).getJSONArray("chartData");
            assertEquals(Arrays.asList(Arrays.asList("n1", "10", "15"), Arrays.asList("n2", "20", "18"), Arrays.asList("n3", "30", "32")),
                    points(chartData));
            assertEquals("n1", chartData.getJSONArray(0).getJSONObject(2).getString("v"));
        }

        @Test
        public void testPreview_invalidRefsClearStaleData() {
            for (boolean delete : new boolean[]{false, true}) {
                // 准备参数：先按有效的引用生成 chartData（旧缓存）
                List<JSONObject> sheets = workbook("echarts|line|default");
                AjExcelChartUtil.refreshCharts(sheets);
                assertEquals(Arrays.asList("n3", "30", "32"), points(options(sheets, 0).getJSONArray("chartData")).get(2));
                // 引用的工作表改名或删除
                if (delete) {
                    sheets.remove(1);
                } else {
                    sheets.get(1).put("name", "销售数据（旧）");
                }
                AjExcelChartUtil.refreshCharts(sheets);

                // 断言：图表保留，系列名保留，分类、数值清空，不显示旧的数据
                JSONArray chartData = options(sheets, 0).getJSONArray("chartData");
                assertEquals(4, chartData.size());
                assertEquals("分数", chartData.getJSONArray(0).getJSONObject(1).getString("v"));
                for (List<Object> line : points(chartData)) {
                    assertEquals(Arrays.asList(null, null, null), line);
                }
            }
        }

        @Test
        public void testPreview_refBeyondExcelLimitClearsData() {
            List<JSONObject> sheets = blankTailWorkbook();
            AjExcelChartUtil.refreshCharts(sheets);
            JSONObject refs = options(sheets, 0).getJSONObject("seriesRefs");
            refs.getJSONArray("series").getJSONObject(0).put("valueRef", "'数据'!$B$2:$B$1048577");
            AjExcelChartUtil.refreshCharts(sheets);

            // 断言：超出 xlsx 的 1,048,576 行时按引用失效处理，不逐格读取
            for (List<Object> line : points(options(sheets, 0).getJSONArray("chartData"))) {
                assertEquals(Arrays.asList(null, null), line);
            }
        }

        @Test
        public void testPreview_blankTailTrimmedGapKept() {
            List<JSONObject> sheets = blankTailWorkbook();
            AjExcelChartUtil.refreshCharts(sheets);

            // 断言：引用到第 70 行，末尾全空的行去掉，中间 B3 的空位保留；没有系列名时为「系列1」
            JSONArray chartData = options(sheets, 0).getJSONArray("chartData");
            assertEquals(Arrays.asList(Arrays.asList("m1", "1"), Arrays.asList("m2", null), Arrays.asList("m3", "3"),
                    Arrays.asList("m4", "4")), points(chartData));
            assertEquals("系列1", chartData.getJSONArray(0).getJSONObject(1).getString("v"));
        }

        @Test
        public void testXlsx_blankPointsKeepRefsAndNoFakeTitle() throws IOException {
            List<JSONObject> sheets = blankTailWorkbook();

            try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(sheets)))) {
                XSSFChart chart = workbook.getSheetAt(0).getDrawingPatriarch().getCharts().get(0);
                CTLineSer ser = chart.getCTChart().getPlotArea().getLineChartArray(0).getSerArray(0);
                // 断言：分类、数值按设置的区域引用（不截到有数据的行），中间的空格不让数值退化成字面缓存
                assertEquals("数据!$A$2:$A$70", ser.getCat().getStrRef().getF().replace("'", ""));
                assertTrue(ser.getVal().isSetNumRef());
                assertEquals("数据!$B$2:$B$70", ser.getVal().getNumRef().getF().replace("'", ""));
                CTNumData cache = ser.getVal().getNumRef().getNumCache();
                assertEquals(69, cache.getPtCount().getVal());
                List<Long> indexes = new ArrayList<>();
                for (CTNumVal pt : cache.getPtArray()) {
                    indexes.add(pt.getIdx());
                }
                assertEquals(Arrays.asList(0L, 2L, 3L), indexes);
                // 断言：没有系列名时不写 tx（不把「系列1」写成真的标题）
                assertFalse(ser.isSetTx());
                // 断言：图例右上
                assertEquals(STLegendPos.TR, chart.getCTChart().getLegend().getLegendPos().getVal());
            }
        }

        @Test
        public void testXlsx_invalidSeriesSheetLeavesNoChartPart() throws IOException {
            // 分类引用合法，只有某个系列的数值表或系列名所在的表不存在（改名、删除）
            String[][] cases = {{"1", "valueRef", "'不存在'!$B$2:$B$4"}, {"0", "nameRef", "'不存在'!$B$1"}};
            for (String[] item : cases) {
                List<JSONObject> sheets = workbook("echarts|line|default");
                refs(sheets).getJSONArray("series").getJSONObject(Integer.parseInt(item[0])).put(item[1], item[2]);

                try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(sheets)))) {
                    // 断言：整个图表跳过，导出件里没有图表的部件与关系，不残留半成品
                    assertTrue(workbook.getPackage().getPartsByContentType(
                            "application/vnd.openxmlformats-officedocument.drawingml.chart+xml").isEmpty(), item[1]);
                    XSSFDrawing drawing = workbook.getSheetAt(0).getDrawingPatriarch();
                    assertTrue(drawing == null || drawing.getCharts().isEmpty(), item[1]);
                }
            }
        }

        @Test
        public void testXlsx_legendPositions() throws IOException {
            String[][] cases = {{"center-top", "t"}, {"center-bottom", "b"}, {"left-middle", "l"}, {"right-middle", "r"},
                    {"right-top", "tr"}, {"left-top", "t"}};
            for (String[] item : cases) {
                List<JSONObject> sheets = workbook("echarts|line|smooth");
                options(sheets, 0).getJSONObject("defaultOption").put("legend",
                        JSON.parseObject("{\"show\":true,\"position\":{\"value\":\"" + item[0] + "\"}}"));
                try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(sheets)))) {
                    XSSFChart chart = workbook.getSheetAt(0).getDrawingPatriarch().getCharts().get(0);
                    // 断言：五个原生位置一一对应；Excel 没有的左上等在顶部（同旧的导出）
                    assertEquals(item[1], chart.getCTChart().getLegend().getLegendPos().getVal().toString(), item[0]);
                }
            }
        }

        @Test
        public void testXlsx_crossSheetSeries() throws IOException {
            List<JSONObject> sheets = workbook("echarts|line|smooth");

            try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(sheets)))) {
                XSSFChart chart = workbook.getSheetAt(0).getDrawingPatriarch().getCharts().get(0);
                XDDFChartData data = chart.getChartSeries().get(0);
                assertInstanceOf(XDDFLineChartData.class, data);
                assertEquals(2, data.getSeriesCount());
                // 断言：「分数」系列引用销售数据展开后的区域，系列名引用 B1，平滑
                XDDFChartData.Series score = data.getSeries(0);
                assertTrue(score.getValuesData().getDataRangeReference().endsWith("!$B$2:$B$4"));
                assertTrue(score.getValuesData().getDataRangeReference().contains("销售数据"));
                assertTrue(score.getCategoryData().getDataRangeReference().endsWith("!$A$2:$A$4"));
                assertEquals(Arrays.asList("n1", "n2", "n3"), Arrays.asList(score.getCategoryData().getPointAt(0),
                        score.getCategoryData().getPointAt(1), score.getCategoryData().getPointAt(2)));
                assertEquals(30d, score.getValuesData().getPointAt(2).doubleValue(), 0.001);
                CTSerTx tx = chart.getCTChart().getPlotArea().getLineChartArray(0).getSerArray(0).getTx();
                assertTrue(tx.isSetStrRef());
                assertTrue(tx.getStrRef().getF().endsWith("!$B$1"));
                assertTrue(chart.getCTChart().getPlotArea().getLineChartArray(0).getSerArray(0).getSmooth().getVal());
                // 断言：「预算」系列引用趋势的 B2:B4，系列名是字面的
                XDDFChartData.Series budget = data.getSeries(1);
                assertEquals("趋势!$B$2:$B$4", budget.getValuesData().getDataRangeReference().replace("'", ""));
                assertEquals(32d, budget.getValuesData().getPointAt(2).doubleValue(), 0.001);
                CTSerTx budgetTx = chart.getCTChart().getPlotArea().getLineChartArray(0).getSerArray(1).getTx();
                assertFalse(budgetTx.isSetStrRef());
                assertEquals("预算", budgetTx.getV());
                // 断言：图例按设置隐藏
                assertFalse(chart.getCTChart().isSetLegend());
            }
        }

    }

}
