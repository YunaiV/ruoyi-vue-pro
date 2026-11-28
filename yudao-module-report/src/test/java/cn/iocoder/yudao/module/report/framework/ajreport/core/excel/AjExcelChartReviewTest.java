package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.apache.poi.xddf.usermodel.chart.XDDFChartData;
import org.apache.poi.xddf.usermodel.chart.XDDFPieChartData;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTNumData;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTNumDataSource;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTNumVal;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

// TODO @AI：应该AjDataSetService 所爱 的 Test 噢。
/**
 * 图表（上游 IB74GZ）的评审场景：公式重算后的 chartData 与 xlsx 缓存、作者显式的转置与标题设置、
 * 不需要图表的路径与大范围图表的 chartData、只有部分列扩展的数据区域、数据恰好一行（展开前后行列数相同）时的标题识别
 *
 * @author 芋道源码
 */
public class AjExcelChartReviewTest {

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
