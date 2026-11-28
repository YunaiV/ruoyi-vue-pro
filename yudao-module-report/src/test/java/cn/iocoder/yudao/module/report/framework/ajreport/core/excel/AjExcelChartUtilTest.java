package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.apache.poi.xddf.usermodel.chart.*;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFGraphicFrame;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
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

        // 调用、断言：柱状图引用展开后的区域，带缓存值；雷达图跳过
        byte[] columnBytes = AjXlsExportUtil.toXlsxBytes(column);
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
        // 调用、断言：环形饼图；值是文本格式的数字，只写缓存值不引用单元格
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(pie)))) {
            XSSFChart chart = workbook.getSheetAt(0).getDrawingPatriarch().getCharts().get(0);
            XDDFChartData data = chart.getChartSeries().get(0);
            assertInstanceOf(XDDFDoughnutChartData.class, data);
            XDDFChartData.Series series = data.getSeries(0);
            assertTrue(series.getValuesData().isLiteral());
            assertEquals(3, series.getValuesData().getPointCount());
            assertEquals(2d, series.getValuesData().getPointAt(1).doubleValue(), 0.001);
        }
    }

}
