package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTAxDataSource;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTNumData;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTNumDataSource;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTNumVal;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTSerTx;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTStrData;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTStrVal;
import org.apache.xmlbeans.XmlObject;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

// TODO @AI：应该AjDataSetService 所爱 的 Test 噢。
/**
 * 图表（上游 IB74GZ）的配对与系列顺序：
 * 1. 只有部分列扩展、各列下移的行数不同时，同一图表里的 x 值、y 值按模板行（及扩展序号）配对，不按展开后的物理行
 * 2. 作者在 chartmix 里拖动的系列顺序（chartDataSeriesOrder）在预览、xlsx 里保留；系列数随展开变化时无法对应，按原顺序
 * 3. 同一模板行左侧的横向扩展使图表的单元格右移时，按模板单元格展开后的列取数（同公式引用的改写）
 *
 * @author 芋道源码
 */
public class AjExcelChartPairingTest {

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
