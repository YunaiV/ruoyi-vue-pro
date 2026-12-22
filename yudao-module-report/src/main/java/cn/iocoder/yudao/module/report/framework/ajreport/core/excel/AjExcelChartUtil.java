package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.AreaReference;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xddf.usermodel.chart.AxisCrosses;
import org.apache.poi.xddf.usermodel.chart.AxisPosition;
import org.apache.poi.xddf.usermodel.chart.BarDirection;
import org.apache.poi.xddf.usermodel.chart.BarGrouping;
import org.apache.poi.xddf.usermodel.chart.ChartTypes;
import org.apache.poi.xddf.usermodel.chart.Grouping;
import org.apache.poi.xddf.usermodel.chart.LegendPosition;
import org.apache.poi.xddf.usermodel.chart.XDDFAreaChartData;
import org.apache.poi.xddf.usermodel.chart.XDDFBarChartData;
import org.apache.poi.xddf.usermodel.chart.XDDFCategoryAxis;
import org.apache.poi.xddf.usermodel.chart.XDDFChartData;
import org.apache.poi.xddf.usermodel.chart.XDDFDataSource;
import org.apache.poi.xddf.usermodel.chart.XDDFDataSourcesFactory;
import org.apache.poi.xddf.usermodel.chart.XDDFLineChartData;
import org.apache.poi.xddf.usermodel.chart.XDDFNumericalDataSource;
import org.apache.poi.xddf.usermodel.chart.XDDFValueAxis;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.xmlbeans.XmlCursor;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTBarChart;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTOverlap;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTPlotArea;

import javax.xml.namespace.QName;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.UnaryOperator;

import static cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelSheetConstants.*;

/**
 * Excel 报表里设计器插入的图表（内部模型工作表的 chart 数组，上游 IB74GZ）：
 * 1. 展开数据集后，图表的数据区域按各列扩展的行数改写，图表位于扩展单元格下方时随之下移，见 {@link #expandCharts}；
 *    预览、xlsx、PDF 共用，只改区域与位置，不取单元格的值（PDF 不画图表）
 * 2. 预览在公式重算之后，chartData 取重算后的单元格，标题行列、区域划分按作者的设置或 chartmix 的规则得出，见 {@link #refreshCharts}
 * 3. 导出 xlsx 时按重算后的工作簿写入 Excel 图表（POI XDDF），方向同作者的转置设置，见 {@link #writeCharts}
 *
 * 图表的系列、图例等由查看器在加载后按 chartData 与这里得出的标题行列、转置重新生成（前端 excelChart.ts 的 refreshChartOptions），
 * 这里只保证数据区域、chartData、标题行列、系列顺序与展开后的单元格一致。
 * 各列下移的行数不同（只有部分列扩展）时，chartData 的行按模板行（及扩展序号）配对，不按展开后的物理行（{@link #KEY_LAYOUT}）：
 * 同一模板行里各列取自己展开出的单元格，行数不足本模板行最多的列时补空；rangeArray、rangeTxt 记各列的并集（矩形），只用于显示，
 * 矩形里原来不在图表区域的单元格（如未扩展列下方的其他内容）不取，预览与 xlsx 相同。
 * 同一模板行左侧的横向扩展（AjExcelSheetExpander 的差异 11）使数据区域右移时，模板单元格按所在模板行的右移取展开后的列，
 * 同公式引用的改写（AjExcelSheetExpander#mapColumn）；各行右移不同时同样按模板单元格配对（不报错，公式区域引用才报错），
 * 并集里移来的其他单元格不取。数据区域里本身横向扩展的单元格只取展开后的第一列（不把扩展出的各列加成系列）。
 * 系列顺序（chartDataSeriesOrder，作者在 chartmix 里拖动的）按系列下标保留；系列数随展开变化时无法对应，按原顺序（见 {@link #seriesOrder}）。
 * 大范围（整列等）的数据区域只取到工作表的有效范围；chartData 仍按有效范围的行数逐行列出（没有单元格的行共用一个空行），
 * 不是完全的稀疏表示。
 * 浏览器导入的跨工作表图表带显式系列（{@link #KEY_SERIES_REFS}，前端 xlsxNative.ts）：分类、各系列的数值与名称各是一个带工作表名的引用，
 * 展开时按公式引用的规则改写（{@link #shiftSeriesRefs}），预览按改写后的引用重取 chartData（{@link #refreshSeriesChart}），
 * 导出 xlsx 写成引用这些单元格的系列（{@link #writeSeriesChart}）；没有显式系列的图表照旧按数据区域处理
 *
 * @author 芋道源码
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AjExcelChartUtil {

    /**
     * 工作表：插入的图表数组，每项 {chart_id, left, top, width, height, chartOptions}，位置、大小单位是像素
     */
    static final String KEY_CHART = "chart";
    /**
     * 预览（Luckysheet）的默认列宽、行高，单位：像素，同 AjXlsExportUtil
     */
    private static final int PREVIEW_DEFAULT_COLUMN_WIDTH = 73;
    /**
     * 预览的默认行高，单位：像素
     */
    private static final int PREVIEW_DEFAULT_ROW_HEIGHT = 19;
    /**
     * 工作表没有 row、column 时 Luckysheet 的默认行数、列数（Store.defaultrowNum、defaultcolumnNum），
     * 同 AjExcelSheetExpander 的 LUCKYSHEET_DEFAULT_ROW_COUNT
     */
    private static final int LUCKYSHEET_DEFAULT_ROW_COUNT = 84;
    /**
     * 工作表没有 column 时 Luckysheet 的默认列数
     */
    private static final int LUCKYSHEET_DEFAULT_COLUMN_COUNT = 60;
    /**
     * chartOptions 里暂存的布局：第 i 项是数据区域模板第 i 列的各段 [[chartData 起始行, 工作表起始行, 行数, 工作表列], ...]，
     * 段与段之间的 chartData 行在本列没有单元格（null），见 {@link Layout}。各列展开后不再是同一矩形时由 {@link #expandChart} 写入，
     * 矩形区域不写；预览生成 chartData 后移除，不返回给查看器
     */
    static final String KEY_LAYOUT = "ajLayout";
    /**
     * chartOptions 里 chartmix 的系列顺序 {原系列下标: 显示位置, length: 系列数}，见 {@link #seriesOrder}
     */
    private static final String KEY_SERIES_ORDER = "chartDataSeriesOrder";
    /**
     * chartOptions 里的显式系列（浏览器导入的跨工作表图表，前端 xlsxNative.ts 的 seriesRefs）：
     * {categoryRef, series: [{nameRef | name, valueRef}]}，引用带工作表名，见 {@link SeriesRefs}
     */
    static final String KEY_SERIES_REFS = "seriesRefs";
    /**
     * xlsx 的最大行下标（从 0 开始），同 AjExcelSheetExpander
     */
    private static final int MAX_ROW_INDEX = 1_048_575;

    // ========== 展开 ==========

    /**
     * 展开数据集后改写各工作表的图表，规则见类注释；只改区域与位置，chartData、标题行列不变（由 {@link #refreshCharts}、
     * {@link #writeCharts} 按重算后的单元格得出，PDF 不需要）：
     * 1. 数据区域（rangeArray 只有一个范围时）：起始行取起始格展开后的位置，结束行落在扩展的单元格上时延伸到展开后的最后一行，
     *    跨多列的区域取各列中最早的起始行、最晚的结束行，同公式区域引用的改写（AjExcelSheetExpander#shiftFormulas）；行有变化时同步 rangeTxt。
     *    各列展开后不再是同一矩形（只有部分列扩展）时，另记下按模板行配对的布局（{@link #KEY_LAYOUT}、{@link #layoutRuns}）：
     *    矩形里不属于本列模板单元格的位置（如未扩展的邻列下方原来不在图表区域的内容）不取，扩展列的数据不截断；
     *    列号按所在模板行的横向右移（AjExcelSheetExpander#mapColumn），各行右移相同时整体右移，不同时同样记下布局
     * 2. 位置：左上角所在的行（按预览的行高）在图表横跨的列里被扩展下推时，图表下移到下推后的行（格内偏移不变）
     *
     * @param sheets            展开后的工作表数组
     * @param sheetRowShifts    各工作表各列的扩展记录，见 AjExcelSheetExpander#sheetRowShifts
     * @param sheetColumnShifts 各工作表横向扩展造成的右移，见 AjExcelSheetExpander#sheetColumnShifts
     */
    static void expandCharts(List<JSONObject> sheets, List<Map<Integer, TreeMap<Integer, int[]>>> sheetRowShifts,
                             List<AjExcelSheetExpander.ColumnShifts> sheetColumnShifts) {
        for (int i = 0; i < sheets.size(); i++) {
            JSONObject sheet = sheets.get(i);
            Object charts = sheet == null ? null : sheet.get(KEY_CHART);
            if (!(charts instanceof List) || ((List<?>) charts).isEmpty()) {
                continue;
            }
            Map<Integer, TreeMap<Integer, int[]>> shifts = i < sheetRowShifts.size() ? sheetRowShifts.get(i) : Collections.emptyMap();
            AjExcelSheetExpander.ColumnShifts columns = i < sheetColumnShifts.size() ? sheetColumnShifts.get(i) : null;
            for (Object item : (List<?>) charts) {
                if (!(item instanceof JSONObject)) {
                    continue;
                }
                try {
                    expandChart(sheet, (JSONObject) item, shifts, columns);
                } catch (RuntimeException ex) { // 图表数据不完整：原样保留
                    log.warn("[expandCharts][图表({}) 数据不完整，原样保留，原因({})]", ((JSONObject) item).get("chart_id"), ex.getMessage());
                }
            }
        }
    }

    /**
     * 展开单个图表：改写数据区域（含暂存按模板行配对的布局），并让图表随扩展下移，规则见 {@link #expandCharts}
     */
    private static void expandChart(JSONObject sheet, JSONObject chart, Map<Integer, TreeMap<Integer, int[]>> shifts,
                                    AjExcelSheetExpander.ColumnShifts columns) {
        // 1. 数据区域：只处理一个范围的；显式系列的引用已随公式引用改写（见 shiftSeriesRefs），只随扩展下移
        JSONObject options = chart.get("chartOptions") instanceof JSONObject ? chart.getJSONObject("chartOptions") : null;
        if (options != null && options.get(KEY_SERIES_REFS) instanceof JSONObject) {
            shiftPosition(sheet, chart, shifts);
            return;
        }
        JSONArray rangeArray = options == null ? null : options.getJSONArray("rangeArray");
        if (rangeArray == null || rangeArray.size() != 1) {
            return;
        }
        JSONObject range = rangeArray.getJSONObject(0);
        JSONArray rowRange = range.getJSONArray("row");
        JSONArray columnRange = range.getJSONArray("column");
        int firstRow = rowRange.getIntValue(0);
        int lastRow = rowRange.getIntValue(1);
        int firstColumn = columnRange.getIntValue(0);
        int lastColumn = columnRange.getIntValue(1);
        if (firstRow < 0 || firstRow > lastRow || firstColumn < 0 || firstColumn > lastColumn) {
            return;
        }
        options.remove(KEY_LAYOUT);
        List<List<int[]>> runs = layoutRuns(shifts, columns, firstRow, lastRow, firstColumn, lastColumn);
        int first = Integer.MAX_VALUE;
        int last = Integer.MIN_VALUE;
        int left = Integer.MAX_VALUE;
        int right = Integer.MIN_VALUE;
        for (List<int[]> column : runs) {
            for (int[] run : column) {
                first = Math.min(first, run[RUN_ROW]);
                last = Math.max(last, run[RUN_ROW] + run[RUN_LENGTH] - 1);
                left = Math.min(left, run[RUN_COLUMN]);
                right = Math.max(right, run[RUN_COLUMN]);
            }
        }
        // 1.1 区域：各列的并集（行、列）；全部列都没有单元格（如数据集为空）时不改
        if (first <= last) {
            if (first != firstRow || last != lastRow || left != firstColumn || right != lastColumn) {
                range.put("row", new JSONArray(Arrays.asList(first, last)));
                range.put("column", new JSONArray(Arrays.asList(left, right)));
                options.put("rangeTxt", new CellRangeAddress(first, last, left, right).formatAsString());
            }
            // 1.2 各列不再是同一矩形：记下按模板行配对的布局
            if (!isRectangle(runs, first, last, left)) {
                JSONArray layout = new JSONArray(new ArrayList<>(runs.size()));
                for (List<int[]> column : runs) {
                    JSONArray list = new JSONArray(new ArrayList<>(column.size()));
                    for (int[] run : column) {
                        list.add(new JSONArray(Arrays.asList(run[RUN_INDEX], run[RUN_ROW], run[RUN_LENGTH], run[RUN_COLUMN])));
                    }
                    layout.add(list);
                }
                options.put(KEY_LAYOUT, layout);
            }
        }

        // 2. 位置：随扩展下移
        shiftPosition(sheet, chart, shifts);
    }

    /**
     * 改写工作表上各图表显式系列（{@link #KEY_SERIES_REFS}）的分类、系列名、数值引用：每个引用当作只有这一个引用的公式，
     * 由 AjExcelSheetExpander#shiftFormulas 按公式引用的同一规则改写（含跨工作表的引用、扩展单元格的区域延伸到展开后的最后一行）。
     * 分类、数值是一段数据，单格的（如 '销售数据'!$B$2，引用的是模板里的一行占位符）按 B2:B2 的区域改写，随展开延伸到最后一行；
     * 系列名是一格，按单格引用改写（指向展开后的第一行）
     *
     * @param shift 改写一个引用：返回改写后的公式（带 =），引用没有变化或无法解析时返回 null，原样保留
     */
    static void shiftSeriesRefs(JSONObject sheet, UnaryOperator<String> shift) {
        // 1. 工作表没有图表数组时跳过
        Object charts = sheet == null ? null : sheet.get(KEY_CHART);
        if (!(charts instanceof List)) {
            return;
        }
        for (Object item : (List<?>) charts) {
            // 2. 只处理带显式系列的图表；按数据区域的图表由 expandCharts 改写
            JSONObject options = item instanceof JSONObject && ((JSONObject) item).get("chartOptions") instanceof JSONObject
                    ? ((JSONObject) item).getJSONObject("chartOptions") : null;
            JSONObject refs = options != null && options.get(KEY_SERIES_REFS) instanceof JSONObject
                    ? options.getJSONObject(KEY_SERIES_REFS) : null;
            if (refs == null) {
                continue;
            }
            // 3.1 分类：一段数据，按区域改写
            shiftRef(refs, "categoryRef", true, shift);
            // 3.2 各系列：名称是一格，按单格改写；数值是一段数据，按区域改写
            if (refs.get("series") instanceof List) {
                for (Object series : (List<?>) refs.get("series")) {
                    if (series instanceof JSONObject) {
                        shiftRef((JSONObject) series, "nameRef", false, shift);
                        shiftRef((JSONObject) series, "valueRef", true, shift);
                    }
                }
            }
        }
    }

    /**
     * 改写 holder 里 key 对应的一个引用，见 {@link #shiftSeriesRefs}
     *
     * @param area 是否按区域改写：单格引用写成同起止格的区域再改写
     */
    private static void shiftRef(JSONObject holder, String key, boolean area, UnaryOperator<String> shift) {
        String ref = holder.get(key) instanceof String ? holder.getString(key) : null;
        if (StrUtil.isBlank(ref)) {
            return;
        }
        // 工作表名可能带 !，单元格部分取最后一个 ! 之后
        String cell = ref.substring(ref.lastIndexOf('!') + 1);
        String shifted = shift.apply(area && !cell.contains(":") ? ref + ":" + cell : ref);
        if (shifted != null) {
            holder.put(key, StrUtil.removePrefix(shifted, "="));
        }
    }

    /**
     * 布局里一段的字段下标：{chartData 起始行, 工作表起始行, 行数, 工作表列}
     */
    private static final int RUN_INDEX = 0;
    /**
     * 工作表起始行
     */
    private static final int RUN_ROW = 1;
    /**
     * 行数
     */
    private static final int RUN_LENGTH = 2;
    /**
     * 工作表列
     */
    private static final int RUN_COLUMN = 3;

    /**
     * 模板区域按模板行配对的布局（行号、列号的映射同 AjExcelSheetExpander#mapRow、mapColumn，即公式引用的改写）：
     * 1. 模板第 t 行在第 c 列展开成 [mapRow(c, t, 起), mapRow(c, t, 止)] 这些行（没有扩展时就是一行，数据集为空时没有），
     *    位于第 mapColumn(t, c) 列（同一模板行左侧的横向扩展使它右移）；合并的扩展单元格跨到的后续模板行与它同属一块，只算一次
     * 2. chartData 依次排列各模板行：每个模板行占本行各列中最多的行数，同一模板行里第 k 行配第 k 行（扩展序号），不足的补空；
     *    不同模板行的单元格不会配到一起（只有部分列扩展时，按展开后的物理行配会错位）
     * 只在扩展记录、横向右移的分界行逐行计算，其余连续的模板行整段平移，大范围（整列等）的区域不逐行展开
     *
     * @param columns 横向扩展造成的右移，没有时为 null
     * @return 第 i 项为模板第 firstColumn + i 列的各段 {chartData 起始行, 工作表起始行, 行数, 工作表列}，按 chartData 行号递增
     */
    static List<List<int[]>> layoutRuns(Map<Integer, TreeMap<Integer, int[]>> shifts, AjExcelSheetExpander.ColumnShifts columns,
                                        int firstRow, int lastRow, int firstColumn, int lastColumn) {
        int columnCount = lastColumn - firstColumn + 1;
        // 1. 分界行：区域起始行，各列扩展单元格的起始行及其块之后的一行；有横向右移的模板行及其下一行（段内各行的列号相同）
        TreeSet<Integer> breaks = new TreeSet<>();
        breaks.add(firstRow);
        if (columns != null) {
            for (Integer row : columns.rows()) {
                if (row >= firstRow && row <= lastRow) {
                    breaks.add(row);
                    if (row < lastRow) {
                        breaks.add(row + 1);
                    }
                }
            }
        }
        for (int c = firstColumn; c <= lastColumn; c++) {
            TreeMap<Integer, int[]> columnShifts = shifts.get(c);
            if (columnShifts == null) {
                continue;
            }
            Map.Entry<Integer, int[]> above = columnShifts.lowerEntry(firstRow);
            Collection<Map.Entry<Integer, int[]>> entries = new ArrayList<>(columnShifts.subMap(firstRow, true, lastRow, true).entrySet());
            if (above != null) {
                entries.add(above);
            }
            for (Map.Entry<Integer, int[]> entry : entries) {
                if (entry.getKey() >= firstRow) {
                    breaks.add(entry.getKey());
                }
                long end = (long) entry.getKey() + entry.getValue()[AjExcelSheetExpander.SHIFT_SPAN];
                if (end > firstRow && end <= lastRow) {
                    breaks.add((int) end);
                }
            }
        }
        // 2. 逐段：段内各列都不在扩展块里时整段平移；否则逐个模板行，按本行各列最多的行数排
        List<List<int[]>> runs = new ArrayList<>(columnCount);
        int[] emitted = new int[columnCount];
        for (int i = 0; i < columnCount; i++) {
            runs.add(new ArrayList<>());
            emitted[i] = -1;
        }
        int index = 0;
        for (Integer from = firstRow; from != null; from = breaks.higher(from)) {
            Integer next = breaks.higher(from);
            int to = next == null ? lastRow : next - 1;
            boolean linear = true;
            for (int c = firstColumn; c <= lastColumn && linear; c++) {
                linear = AjExcelSheetExpander.mapRow(shifts, c, from, false) == AjExcelSheetExpander.mapRow(shifts, c, from, true)
                        && (from == to || AjExcelSheetExpander.mapRow(shifts, c, from + 1, false)
                        == AjExcelSheetExpander.mapRow(shifts, c, from, false) + 1);
            }
            if (linear) {
                int length = to - from + 1;
                for (int i = 0; i < columnCount; i++) {
                    int start = AjExcelSheetExpander.mapRow(shifts, firstColumn + i, from, false);
                    emitted[i] = addRun(runs.get(i), index, start, Math.min(length, MAX_ROW_INDEX - start + 1),
                            sheetColumn(columns, from, firstColumn + i));
                }
                index += length;
                continue;
            }
            for (int t = from; t <= to; t++) {
                int height = 0;
                for (int i = 0; i < columnCount; i++) {
                    int start = AjExcelSheetExpander.mapRow(shifts, firstColumn + i, t, false);
                    int end = AjExcelSheetExpander.mapRow(shifts, firstColumn + i, t, true);
                    if (start > end || start <= emitted[i]) { // 数据集为空；或同一扩展块已排过
                        continue;
                    }
                    emitted[i] = addRun(runs.get(i), index, start, end - start + 1, sheetColumn(columns, t, firstColumn + i));
                    height = Math.max(height, end - start + 1);
                }
                index += height;
            }
        }
        return runs;
    }

    /**
     * 模板 (row, column) 展开后所在的列：同一模板行左侧的横向扩展使它右移，同 AjExcelSheetExpander#mapColumn；本身横向扩展时取第一列
     */
    private static int sheetColumn(AjExcelSheetExpander.ColumnShifts columns, int row, int column) {
        return columns == null || columns.isEmpty() ? column : AjExcelSheetExpander.mapColumn(columns, row, column, false);
    }

    /**
     * 追加一段，与上一段首尾相接（chartData 行、工作表行都连续，同一列）时合并
     *
     * @return 这一段在工作表里的最后一行
     */
    private static int addRun(List<int[]> column, int index, int row, int length, int sheetColumn) {
        int[] last = column.isEmpty() ? null : column.get(column.size() - 1);
        if (last != null && last[RUN_COLUMN] == sheetColumn && last[RUN_INDEX] + last[RUN_LENGTH] == index
                && last[RUN_ROW] + last[RUN_LENGTH] == row) {
            last[RUN_LENGTH] += length;
        } else {
            column.add(new int[]{index, row, length, sheetColumn});
        }
        return row + length - 1;
    }

    /**
     * 布局是否就是 [first, last] × 模板列的矩形：每列一段，从 chartData 第 0 行开始，覆盖全部行，列不变
     */
    private static boolean isRectangle(List<List<int[]>> runs, int first, int last, int firstColumn) {
        for (int i = 0; i < runs.size(); i++) {
            List<int[]> column = runs.get(i);
            if (column.size() != 1 || column.get(0)[RUN_INDEX] != 0 || column.get(0)[RUN_ROW] != first
                    || column.get(0)[RUN_LENGTH] != last - first + 1 || column.get(0)[RUN_COLUMN] != firstColumn + i) {
                return false;
            }
        }
        return true;
    }

    /**
     * 图表数据区域的布局：chartData 的第 k 行、第 i 列对应工作表里的哪个单元格，截到工作表的有效范围。
     * 矩形区域（没有暂存 {@link #KEY_LAYOUT}）每列一段；按模板行配对的区域取暂存的各段
     */
    static final class Layout {

        /**
         * chartData 的行数、列数
         */
        private final int rows;
        /**
         * 列数
         */
        private final int columns;
        /**
         * 第 i 列：chartData 起始行 -> 段
         */
        private final List<TreeMap<Integer, int[]>> byIndex;
        /**
         * 工作表列 -> (工作表起始行 -> {段..., 第几列})
         */
        private final Map<Integer, TreeMap<Integer, int[]>> bySheet = new HashMap<>();

        /**
         * @param runs   第 i 列的各段 {chartData 起始行, 工作表起始行, 行数, 工作表列}
         * @param extent 工作表的有效范围 {行数, 列数}，超出的部分截掉
         */
        private Layout(List<List<int[]>> runs, int[] extent) {
            columns = runs.size();
            byIndex = new ArrayList<>(columns);
            int rowCount = 0;
            for (int i = 0; i < columns; i++) {
                TreeMap<Integer, int[]> column = new TreeMap<>();
                for (int[] run : runs.get(i)) {
                    int length = Math.min(run[RUN_LENGTH], extent[0] - run[RUN_ROW]);
                    if (length <= 0 || run[RUN_COLUMN] >= extent[1]) {
                        continue;
                    }
                    int[] clamped = {run[RUN_INDEX], run[RUN_ROW], length, run[RUN_COLUMN]};
                    column.put(clamped[RUN_INDEX], clamped);
                    bySheet.computeIfAbsent(clamped[RUN_COLUMN], k -> new TreeMap<>())
                            .put(clamped[RUN_ROW], new int[]{clamped[RUN_INDEX], clamped[RUN_ROW], length, clamped[RUN_COLUMN], i});
                    rowCount = Math.max(rowCount, clamped[RUN_INDEX] + length);
                }
                byIndex.add(column);
            }
            rows = rowCount;
        }

        /**
         * 图表的布局：数据区域（rangeArray 只有一个范围时）截到工作表的有效范围；列截到有效列数，同矩形区域。
         * 暂存的布局按模板列（横向右移后区域是各列的并集，列数可能多于模板列），取全部模板列，末尾整列在有效列之外的去掉
         *
         * @return 没有、不合法或完全在有效范围外时返回 null
         */
        static Layout of(JSONObject options, int[] extent) {
            JSONArray rangeArray = options.getJSONArray("rangeArray");
            if (rangeArray == null || rangeArray.size() != 1) {
                return null;
            }
            JSONObject range = rangeArray.getJSONObject(0);
            int firstRow = range.getJSONArray("row").getIntValue(0);
            int lastRow = range.getJSONArray("row").getIntValue(1);
            int firstColumn = range.getJSONArray("column").getIntValue(0);
            int lastColumn = Math.min(range.getJSONArray("column").getIntValue(1), extent[1] - 1);
            if (firstRow < 0 || firstRow > lastRow || firstColumn < 0 || firstColumn > lastColumn) {
                return null;
            }
            List<List<int[]>> runs = stored(options);
            if (runs != null) {
                while (runs.size() > 1 && outside(runs.get(runs.size() - 1), extent[1])) {
                    runs.remove(runs.size() - 1);
                }
            } else {
                runs = new ArrayList<>();
                for (int c = firstColumn; c <= lastColumn; c++) {
                    runs.add(Collections.singletonList(new int[]{0, firstRow, lastRow - firstRow + 1, c}));
                }
            }
            Layout layout = new Layout(runs, extent);
            return layout.rows > 0 ? layout : null;
        }

        /**
         * 读取暂存的 {@link #KEY_LAYOUT}：没有暂存或取值不完整时返回 null
         */
        private static List<List<int[]>> stored(JSONObject options) {
            Object value = options.get(KEY_LAYOUT);
            if (!(value instanceof List) || ((List<?>) value).isEmpty()) {
                return null;
            }
            int columnCount = ((List<?>) value).size();
            List<List<int[]>> runs = new ArrayList<>(columnCount);
            for (int i = 0; i < columnCount; i++) {
                Object column = ((List<?>) value).get(i);
                if (!(column instanceof List)) {
                    return null;
                }
                List<int[]> list = new ArrayList<>();
                for (Object run : (List<?>) column) {
                    if (!(run instanceof List) || ((List<?>) run).size() != 4) {
                        return null;
                    }
                    int[] item = new int[4];
                    for (int k = 0; k < 4; k++) {
                        item[k] = Convert.toInt(((List<?>) run).get(k), -1);
                    }
                    if (item[RUN_INDEX] < 0 || item[RUN_ROW] < 0 || item[RUN_LENGTH] <= 0 || item[RUN_COLUMN] < 0) {
                        return null;
                    }
                    list.add(item);
                }
                runs.add(list);
            }
            return runs;
        }

        /**
         * 一列的各段是否都在有效列之外（没有段的列不算）
         */
        private static boolean outside(List<int[]> column, int columnCount) {
            for (int[] run : column) {
                if (run[RUN_COLUMN] < columnCount) {
                    return false;
                }
            }
            return !column.isEmpty();
        }

        /**
         * chartData 的行数
         */
        int rows() {
            return rows;
        }

        /**
         * chartData 的列数
         */
        int columns() {
            return columns;
        }

        /**
         * 工作表里 (r, c) 在 chartData 里的位置 {行, 列}；不属于图表时返回 null
         */
        int[] indexOf(int r, int c) {
            TreeMap<Integer, int[]> column = bySheet.get(c);
            Map.Entry<Integer, int[]> floor = column == null ? null : column.floorEntry(r);
            if (floor == null || r >= floor.getKey() + floor.getValue()[RUN_LENGTH]) {
                return null;
            }
            return new int[]{floor.getValue()[RUN_INDEX] + r - floor.getKey(), floor.getValue()[4]};
        }

        /**
         * chartData 的 (k, i) 在工作表里的位置 {行, 列}；本列这一行没有单元格时返回 null
         */
        int[] cellOf(int k, int i) {
            if (i < 0 || i >= columns) {
                return null;
            }
            Map.Entry<Integer, int[]> floor = byIndex.get(i).floorEntry(k);
            if (floor == null || k >= floor.getKey() + floor.getValue()[RUN_LENGTH]) {
                return null;
            }
            return new int[]{floor.getValue()[RUN_ROW] + k - floor.getKey(), floor.getValue()[RUN_COLUMN]};
        }

    }

    /**
     * 图表左上角所在的行被扩展下推时，图表随之下移，见 {@link #expandCharts} 的规则 2。行高按预览：config.rowlen（模板里的，
     * 展开不改）、没有时 defaultRowHeight，每行另加 1 像素网格线，隐藏的行不占位
     */
    private static void shiftPosition(JSONObject sheet, JSONObject chart, Map<Integer, TreeMap<Integer, int[]>> shifts) {
        Double left = toDouble(chart.get("left"));
        Double top = toDouble(chart.get("top"));
        Double width = toDouble(chart.get("width"));
        if (shifts.isEmpty() || left == null || top == null || width == null) {
            return;
        }
        Axis rows = rowAxis(sheet);
        Axis columns = columnAxis(sheet);
        int anchorRow = rows.indexOf(top);
        int delta = 0;
        for (int c = columns.indexOf(left), end = columns.indexOf(left + width); c <= end; c++) {
            delta = Math.max(delta, AjExcelSheetExpander.mapRow(shifts, c, anchorRow, false) - anchorRow);
        }
        if (delta > 0) {
            chart.put("top", rows.start(anchorRow + delta) + (top - rows.start(anchorRow)));
        }
    }

    // ========== 预览：chartData、标题行列 ==========

    /**
     * 预览用，在公式重算（AjXlsExportUtil#recalculateFormulas）之后调用：各图表的 chartData 取数据区域里重算后的单元格，
     * 标题行列、区域划分按 {@link #resolveChecks} 得出，转置（rangeConfigCheck）原样保留：
     * 1. chartData 的单元格只带 v、m、ct（同 Luckysheet 取选区数据时的形状），没有单元格的位置为 null
     * 2. 数据区域只取到工作表的有效范围（见 {@link #sheetExtent}）：整列等超出工作表的部分不生成；
     *    没有单元格的行共用同一个全是 null 的行，大范围、空的图表不按区域逐格占内存（行数组仍按有效行数生成，不是完全稀疏）
     * 3. 各列下移的行数不同时按模板行配对（见 {@link #KEY_LAYOUT}），本列在这一行没有单元格的位置为 null，用完后移除暂存的布局
     * 4. 系列顺序（chartDataSeriesOrder）系列数没变时原样保留，变了按原顺序，见 {@link #seriesOrder}
     * 5. 显式系列（{@link #KEY_SERIES_REFS}）：按展开时改写过的引用从各工作表取单元格，chartData 第 0 行为系列名、第 0 列为分类，
     *    标题行列固定、不转置，见 {@link #refreshSeriesChart}
     * 单个图表数据不完整时原样保留并记日志
     *
     * @param sheets 展开、重算之后的工作表数组，就地修改
     */
    public static void refreshCharts(List<JSONObject> sheets) {
        if (sheets == null) {
            return;
        }
        SheetCells cells = new SheetCells(sheets);
        for (JSONObject sheet : sheets) {
            Object charts = sheet == null ? null : sheet.get(KEY_CHART);
            if (!(charts instanceof List) || ((List<?>) charts).isEmpty()) {
                continue;
            }
            int[] extent = sheetExtent(sheet);
            for (Object item : (List<?>) charts) {
                if (!(item instanceof JSONObject)) {
                    continue;
                }
                try {
                    refreshChart(sheet, (JSONObject) item, extent, cells);
                } catch (RuntimeException ex) {
                    log.warn("[refreshCharts][图表({}) 数据不完整，原样保留，原因({})]", ((JSONObject) item).get("chart_id"), ex.getMessage());
                }
            }
        }
    }

    /**
     * 刷新单个图表：生成 chartData，得出标题行列、区域划分，并处理系列顺序，规则见 {@link #refreshCharts}
     */
    private static void refreshChart(JSONObject sheet, JSONObject chart, int[] extent, SheetCells cells) {
        // 1. 数据区域：只处理一个范围的，截到工作表的有效范围；显式系列按引用取
        JSONObject options = chart.get("chartOptions") instanceof JSONObject ? chart.getJSONObject("chartOptions") : null;
        if (options != null && options.get(KEY_SERIES_REFS) != null) {
            // 引用失效（工作表删除、改名，引用不完整）时不显示旧的数据：保留系列名，分类、数值清空，同设计器保存时
            try {
                refreshSeriesChart(options, SeriesRefs.of(options), cells);
            } catch (RuntimeException ex) {
                blankChartData(options);
                log.warn("[refreshChart][图表({}) 的系列引用失效，已清空数据，原因({})]", chart.get("chart_id"), ex.getMessage());
            }
            return;
        }
        Layout layout = options == null ? null : Layout.of(options, extent);
        if (layout == null) {
            return;
        }
        // 2. chartData：按布局取单元格（按模板行配对），没有单元格的行共用一个空行
        JSONArray chartData = chartData(sheet, layout);
        // 3. 标题行列、区域划分；转置原样保留
        JSONObject[] checks = resolveChecks(options, new JsonGrid(chartData));
        options.remove(KEY_LAYOUT);
        options.put("chartData", chartData);
        options.put("rangeRowCheck", checks[0]);
        options.put("rangeColCheck", checks[1]);
        options.put("rangeConfigCheck", options.getBooleanValue("rangeConfigCheck"));
        JSONObject split = splitArray(chartData.size(), layout.columns(),
                options.getJSONArray("rangeArray").getJSONObject(0), checks[1], checks[0]);
        options.put("rangeSplitArray", split);
        // 4. 系列顺序
        keepSeriesOrder(options, split);
    }

    /**
     * 显式系列的图表：chartData 按引用从各工作表取，规则见 {@link #refreshCharts} 的 5，同前端 xlsxNative.ts 的 readSeriesChartData：
     * 第 0 行为 [null, 各系列名]，之后每行为 [分类, 各系列的值]，行数取分类与各系列中最长的，短的补 null，
     * 末尾分类、各值都为空的行去掉（中间的空位保留）：引用超出工作表有效范围的部分都是空的，两端按各自的工作表范围截取后结果相同；
     * 系列名取 nameRef 的单元格，没有时用字面的 name，都没有时为「系列N」
     */
    private static void refreshSeriesChart(JSONObject options, SeriesRefs refs, SheetCells cells) {
        // 1. 分类、各系列的值、系列名
        List<JSONObject> categories = cells.line(refs.category);
        List<List<JSONObject>> values = new ArrayList<>(refs.series.size());
        int rowCount = categories.size();
        JSONArray header = new JSONArray(new ArrayList<>(refs.series.size() + 1));
        header.add(null);
        for (int i = 0; i < refs.series.size(); i++) {
            SeriesRef series = refs.series.get(i);
            List<JSONObject> line = cells.line(series.value);
            values.add(line);
            rowCount = Math.max(rowCount, line.size());
            if (series.nameRef != null) {
                List<JSONObject> name = cells.line(series.nameRef);
                header.add(name.isEmpty() || name.get(0) == null ? null : chartCell(name.get(0)));
            } else {
                String name = StrUtil.isEmpty(series.name) ? "系列" + (i + 1) : series.name;
                header.add(new JSONObject(new LinkedHashMap<>()).fluentPut(KEY_VALUE, name).fluentPut(KEY_DISPLAY, name));
            }
        }
        // 2. chartData：[分类, 各系列的值]，末尾全空的行不要
        while (rowCount > 0 && isBlankPoint(categories, values, rowCount - 1)) {
            rowCount--;
        }
        JSONArray chartData = new JSONArray(new ArrayList<>(rowCount + 1));
        chartData.add(header);
        for (int k = 0; k < rowCount; k++) {
            JSONArray line = new JSONArray(new ArrayList<>(values.size() + 1));
            line.add(k < categories.size() && categories.get(k) != null ? chartCell(categories.get(k)) : null);
            for (List<JSONObject> value : values) {
                line.add(k < value.size() && value.get(k) != null ? chartCell(value.get(k)) : null);
            }
            chartData.add(line);
        }
        // 3. 标题行列固定（第 0 行、第 0 列），不转置；系列顺序同数据区域的图表
        JSONObject rowCheck = check(true, 0);
        JSONObject columnCheck = check(true, 0);
        options.remove(KEY_LAYOUT);
        options.put("chartData", chartData);
        options.put("rangeRowCheck", rowCheck);
        options.put("rangeColCheck", columnCheck);
        options.put("rangeConfigCheck", false);
        JSONObject split = splitArray(chartData.size(), refs.series.size() + 1, null, columnCheck, rowCheck);
        options.put("rangeSplitArray", split);
        keepSeriesOrder(options, split);
    }

    /**
     * 第 k 个点的分类、各系列的值是否都为空（没有单元格或值为空）
     */
    private static boolean isBlankPoint(List<JSONObject> categories, List<List<JSONObject>> values, int k) {
        if (k < categories.size() && !isBlankValue(categories.get(k))) {
            return false;
        }
        for (List<JSONObject> value : values) {
            if (k < value.size() && !isBlankValue(value.get(k))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isBlankValue(JSONObject v) {
        return v == null || StrUtil.isEmptyIfStr(v.get(KEY_VALUE));
    }

    /**
     * 显式系列的引用失效时清空 chartData：第 0 行的系列名保留，其余各格为 null（行列数不变，图表照常画、没有数据点）
     */
    private static void blankChartData(JSONObject options) {
        JSONArray chartData = options.get("chartData") instanceof JSONArray ? options.getJSONArray("chartData") : null;
        if (chartData == null) {
            return;
        }
        for (int i = 1; i < chartData.size(); i++) {
            Object line = chartData.get(i);
            if (line instanceof List) {
                chartData.set(i, nullLine(((List<?>) line).size()));
            }
        }
    }

    /**
     * 系列顺序：系列数没变时保留作者的顺序；变了无法对应，按原顺序（不冒充作者的设置）
     */
    private static void keepSeriesOrder(JSONObject options, JSONObject split) {
        if (options.containsKey(KEY_SERIES_ORDER)) {
            int count = seriesCount(split, options.getBooleanValue("rangeConfigCheck"));
            if (seriesOrder(options, count) == null) {
                JSONObject order = new JSONObject(new LinkedHashMap<>());
                for (int i = 0; i < count; i++) {
                    order.put(String.valueOf(i), i);
                }
                options.put(KEY_SERIES_ORDER, order.fluentPut("length", count));
            }
        }
    }

    /**
     * 系列数：没有转置时每个内容列一个系列，转置时每个内容行一个，同 chartmix
     */
    private static int seriesCount(JSONObject split, boolean transpose) {
        JSONArray range = split.getJSONObject("content").getJSONArray(transpose ? "row" : "column");
        return Math.max(range.getIntValue(1) - range.getIntValue(0) + 1, 0);
    }

    /**
     * 作者在 chartmix 里拖动的系列顺序 chartDataSeriesOrder：{原系列下标: 显示位置, length: 系列数}，
     * chartmix 按它排列系列与图例，饼图只画显示位置为 0 的系列
     *
     * @param count 当前的系列数
     * @return 第 p 项为排在第 p 位的原系列下标；没有、取值不完整、系列数不同（随展开变化，无法对应）时返回 null
     */
    static int[] seriesOrder(JSONObject options, int count) {
        Object value = options.get(KEY_SERIES_ORDER);
        if (!(value instanceof Map) || count <= 0 || Convert.toInt(((Map<?, ?>) value).get("length"), -1) != count) {
            return null;
        }
        int[] positions = new int[count];
        Arrays.fill(positions, -1);
        for (int i = 0; i < count; i++) {
            int position = Convert.toInt(((Map<?, ?>) value).get(String.valueOf(i)), -1);
            if (position < 0 || position >= count || positions[position] >= 0) {
                return null;
            }
            positions[position] = i;
        }
        return positions;
    }

    /**
     * 工作表的有效范围：行数取 row（展开后已扩到实际占到的行数，见 AjExcelSheetExpander#expandRowCount）、列数取 column，
     * 没有时按 Luckysheet 的默认值；单元格超出时取到最后一个单元格（含导出时延迟生成的单元格，
     * 按 AjExcelSheetExpander.DeferredCells 实际占到的最后一行、所在的列，同逐格展开时）
     *
     * @return {行数, 列数}
     */
    static int[] sheetExtent(JSONObject sheet) {
        // 1. 起点：工作表声明的行数、列数，负数按 0
        int rows = Math.max(Convert.toInt(sheet.get("row"), LUCKYSHEET_DEFAULT_ROW_COUNT), 0);
        int columns = Math.max(Convert.toInt(sheet.get("column"), LUCKYSHEET_DEFAULT_COLUMN_COUNT), 0);
        // 2. 逐个单元格放大到能容纳它的范围
        if (sheet.get(KEY_CELL_DATA) instanceof List) {
            for (Object item : (List<?>) sheet.get(KEY_CELL_DATA)) {
                // 2.1 导出时延迟生成的一整列单元格：不逐格生成，直接取它的最后一行与所在列
                if (item instanceof AjExcelSheetExpander.DeferredCells) {
                    AjExcelSheetExpander.DeferredCells deferred = (AjExcelSheetExpander.DeferredCells) item;
                    if (deferred.size() > 0) {
                        rows = Math.max(rows, deferred.getLastRow() + 1);
                        columns = Math.max(columns, deferred.getColumn() + 1);
                    }
                    continue;
                }
                // 2.2 普通单元格：行号、列号不全的跳过
                JSONObject cell = item instanceof JSONObject ? (JSONObject) item : null;
                Integer r = cell == null ? null : cell.getInteger(KEY_ROW);
                Integer c = cell == null ? null : cell.getInteger(KEY_COLUMN);
                if (r != null && c != null) {
                    rows = Math.max(rows, r + 1);
                    columns = Math.max(columns, c + 1);
                }
            }
        }
        return new int[]{rows, columns};
    }

    /**
     * 按布局取单元格组成 chartData：只遍历一次 celldata；同一位置有多个单元格时后面的覆盖前面的；
     * 没有单元格的行共用同一个全是 null 的行；不属于布局的单元格（如未扩展列下方原来不在图表区域的内容）不取
     */
    private static JSONArray chartData(JSONObject sheet, Layout layout) {
        int rowCount = layout.rows();
        int columnCount = layout.columns();
        JSONArray[] lines = new JSONArray[rowCount];
        if (sheet.get(KEY_CELL_DATA) instanceof List) {
            for (Object item : (List<?>) sheet.get(KEY_CELL_DATA)) {
                JSONObject cell = item instanceof JSONObject ? (JSONObject) item : null;
                Integer r = cell == null ? null : cell.getInteger(KEY_ROW);
                Integer c = cell == null ? null : cell.getInteger(KEY_COLUMN);
                int[] index = r == null || c == null ? null : layout.indexOf(r, c);
                if (index == null || !(cell.get(KEY_VALUE) instanceof JSONObject)) {
                    continue;
                }
                JSONArray line = lines[index[0]];
                if (line == null) {
                    line = nullLine(columnCount);
                    lines[index[0]] = line;
                }
                line.set(index[1], chartCell(cell.getJSONObject(KEY_VALUE)));
            }
        }
        JSONArray emptyLine = null;
        JSONArray chartData = new JSONArray(new ArrayList<>(rowCount));
        for (JSONArray line : lines) {
            if (line == null) {
                if (emptyLine == null) {
                    emptyLine = nullLine(columnCount);
                }
                line = emptyLine;
            }
            chartData.add(line);
        }
        return chartData;
    }

    /**
     * 一行全是 null 的 chartData 行
     */
    private static JSONArray nullLine(int columnCount) {
        return new JSONArray(new ArrayList<>(Collections.nCopies(columnCount, null)));
    }

    /**
     * chartData 里的单元格：只带 v、m、ct（同 Luckysheet 取选区数据时的形状）
     */
    private static JSONObject chartCell(JSONObject v) {
        JSONObject cell = new JSONObject();
        for (String key : new String[]{KEY_VALUE, KEY_DISPLAY, KEY_CELL_TYPE}) {
            if (v.containsKey(key)) {
                cell.put(key, v.get(key));
            }
        }
        return cell;
    }

    // ========== 显式系列：引用的解析与取值 ==========

    /**
     * 解析后的显式系列（{@link #KEY_SERIES_REFS}）：分类与各系列的引用都带工作表名
     */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    static final class SeriesRefs {

        /**
         * 分类：一行或一列
         */
        private final AreaReference category;
        /**
         * 各系列
         */
        private final List<SeriesRef> series;

        /**
         * 读取图表设置里的显式系列
         *
         * @return 没有时返回 null
         * @throws IllegalArgumentException 有但不完整（引用为空、解析不了、不带工作表名）时
         */
        static SeriesRefs of(JSONObject options) {
            // 1. 没有显式系列：按数据区域处理
            Object value = options.get(KEY_SERIES_REFS);
            if (value == null) {
                return null;
            }
            // 2. 至少有一个系列
            Object list = value instanceof Map ? ((Map<?, ?>) value).get("series") : null;
            if (!(list instanceof List) || ((List<?>) list).isEmpty()) {
                throw new IllegalArgumentException("显式系列没有系列");
            }
            // 3. 逐个解析系列：系列名引用可以没有（用字面的系列名），数值引用必填
            List<SeriesRef> series = new ArrayList<>(((List<?>) list).size());
            for (Object item : (List<?>) list) {
                if (!(item instanceof Map)) {
                    throw new IllegalArgumentException("显式系列的系列不是对象");
                }
                Object nameRef = ((Map<?, ?>) item).get("nameRef");
                series.add(new SeriesRef(StrUtil.isBlankIfStr(nameRef) ? null : area(nameRef),
                        StrUtil.toStringOrNull(((Map<?, ?>) item).get("name")), area(((Map<?, ?>) item).get("valueRef"))));
            }
            // 4. 分类引用必填
            return new SeriesRefs(area(((Map<?, ?>) value).get("categoryRef")), series);
        }

        /**
         * 解析一个带工作表名的引用，如 '销售数据'!$B$2:$B$4、销售数据!$B$1；行列须在 xlsx 的范围内（1,048,576 行、16,384 列）
         */
        private static AreaReference area(Object ref) {
            // 1. 引用不能为空
            if (!(ref instanceof String) || StrUtil.isBlank((String) ref)) {
                throw new IllegalArgumentException("显式系列的引用为空");
            }
            // 2. 解析，须带工作表名（跨工作表取值时按名称找工作表）
            AreaReference area = new AreaReference((String) ref, SpreadsheetVersion.EXCEL2007);
            if (area.getFirstCell().getSheetName() == null) {
                throw new IllegalArgumentException("显式系列的引用(" + ref + ") 没有工作表名");
            }
            // 3. 起止格都在 xlsx 的行列范围内
            for (CellReference cell : new CellReference[]{area.getFirstCell(), area.getLastCell()}) {
                if (cell.getRow() < 0 || cell.getRow() > SpreadsheetVersion.EXCEL2007.getLastRowIndex()
                        || cell.getCol() < 0 || cell.getCol() > SpreadsheetVersion.EXCEL2007.getLastColumnIndex()) {
                    throw new IllegalArgumentException("显式系列的引用(" + ref + ") 超出 Excel 的行列范围");
                }
            }
            return area;
        }

    }

    /**
     * 显式系列里的一个系列：系列名引用（一格）或字面的系列名、数值引用
     */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    static final class SeriesRef {

        /**
         * 系列名引用；没有时为 null
         */
        private final AreaReference nameRef;
        /**
         * 字面的系列名：没有 nameRef 时用；都没有时为「系列N」
         */
        private final String name;
        /**
         * 数值：一行或一列
         */
        private final AreaReference value;

    }

    /**
     * 按工作表名取展开、重算后各工作表的单元格（值对象 v），工作表按需建索引
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class SheetCells {

        /**
         * 工作表数组
         */
        private final List<JSONObject> sheets;
        /**
         * 工作表下标 -> (行 * 列数上限 + 列 -> 值对象)
         */
        private final Map<Integer, Map<Long, JSONObject>> values = new HashMap<>();
        /**
         * 工作表下标 -> 有效范围，见 {@link #sheetExtent}
         */
        private final Map<Integer, int[]> extents = new HashMap<>();

        /**
         * 一行或一列单元格的值对象，按行（一列时）或列（一行时）的顺序，截到工作表的有效范围；没有单元格的位置为 null
         *
         * @throws IllegalArgumentException 工作表不存在、引用不是一行或一列时
         */
        private List<JSONObject> line(AreaReference area) {
            // 1. 只接受一行或一列
            CellReference first = area.getFirstCell();
            CellReference last = area.getLastCell();
            if (first.getRow() != last.getRow() && first.getCol() != last.getCol()) {
                throw new IllegalArgumentException("显式系列的引用(" + area.formatAsString() + ") 不是一行或一列");
            }
            // 2. 找到工作表，按需建有效范围、单元格索引
            int index = indexOf(first.getSheetName());
            int[] extent = extents.computeIfAbsent(index, i -> sheetExtent(sheets.get(i)));
            Map<Long, JSONObject> cells = values.computeIfAbsent(index, i -> index(sheets.get(i)));
            // 3. 截到有效范围后逐格取值；整列等大范围不会逐行列到 xlsx 的最后一行
            int lastRow = Math.min(last.getRow(), extent[0] - 1);
            int lastColumn = Math.min(last.getCol(), extent[1] - 1);
            List<JSONObject> line = new ArrayList<>();
            for (int r = first.getRow(); r <= lastRow; r++) {
                for (int c = first.getCol(); c <= lastColumn; c++) {
                    line.add(cells.get(key(r, c)));
                }
            }
            return line;
        }

        /**
         * 按名称找工作表（不区分大小写，同 Excel、公式引用的改写），同名时取第一个
         */
        private int indexOf(String name) {
            for (int i = 0; i < sheets.size(); i++) {
                JSONObject sheet = sheets.get(i);
                if (sheet != null && name.equalsIgnoreCase(StrUtil.toStringOrNull(sheet.get(KEY_NAME)))) {
                    return i;
                }
            }
            throw new IllegalArgumentException("显式系列引用的工作表(" + name + ") 不存在");
        }

        /**
         * 一个工作表的单元格索引；同一位置有多个单元格时后面的覆盖前面的，同 {@link #chartData}
         */
        private static Map<Long, JSONObject> index(JSONObject sheet) {
            Map<Long, JSONObject> cells = new HashMap<>();
            if (sheet.get(KEY_CELL_DATA) instanceof List) {
                // 逐个 celldata：行、列、值对象都有的才收录，按「行 * 列数上限 + 列」作键
                for (Object item : (List<?>) sheet.get(KEY_CELL_DATA)) {
                    JSONObject cell = item instanceof JSONObject ? (JSONObject) item : null;
                    Integer r = cell == null ? null : cell.getInteger(KEY_ROW);
                    Integer c = cell == null ? null : cell.getInteger(KEY_COLUMN);
                    if (r != null && c != null && cell.get(KEY_VALUE) instanceof JSONObject) {
                        cells.put(key(r, c), cell.getJSONObject(KEY_VALUE));
                    }
                }
            }
            return cells;
        }

        private static long key(int r, int c) {
            return (long) r * (SpreadsheetVersion.EXCEL2007.getLastColumnIndex() + 1) + c;
        }

    }

    // ========== 标题行列：作者的设置或 chartmix 的识别 ==========

    /**
     * 图表的标题行、标题列（rangeRowCheck、rangeColCheck）。chartmix 插入图表、改数据区域时按 {@link #rowColCheck} 识别，
     * 作者可在设置里改标题行列、勾选转置（rangeConfigCheck）：
     * 1. 保存的设置缺失时：按展开后的数据识别
     * 2. 数据区域是动态的（模板缓存的 chartData 里有占位符，或展开后的行列数与它不同），且保存的设置就是 chartmix 对模板缓存的识别结果、
     *    没有转置：按展开后的数据重新识别（模板缓存的是占位符，识别结果没有意义；数据恰好一行、展开前后行列数相同时也一样）
     * 3. 其他（没有占位符的静态图表、作者改过标题或勾选了转置的）：保留作者的设置
     *
     * @param data 数据区域展开、重算后的数据
     * @return {rangeRowCheck, rangeColCheck}
     */
    static JSONObject[] resolveChecks(JSONObject options, Grid data) {
        JSONObject rowCheck = toCheck(options.get("rangeRowCheck"));
        JSONObject columnCheck = toCheck(options.get("rangeColCheck"));
        if (rowCheck == null || columnCheck == null) {
            return rowColCheck(data);
        }
        JSONArray template = options.get("chartData") instanceof JSONArray ? options.getJSONArray("chartData") : null;
        JsonGrid templateGrid = template == null ? null : new JsonGrid(template);
        boolean dynamic = templateGrid != null && (templateGrid.rows() != data.rows() || templateGrid.columns() != data.columns()
                || hasPlaceholder(template));
        if (dynamic && !options.getBooleanValue("rangeConfigCheck")) {
            JSONObject[] auto = rowColCheck(templateGrid);
            if (sameCheck(rowCheck, auto[0]) && sameCheck(columnCheck, auto[1])) {
                return rowColCheck(data);
            }
        }
        return new JSONObject[]{rowCheck, columnCheck};
    }

    /**
     * 模板缓存的 chartData 里是否有占位符：单元格的 v 或 m 同时含 #{ 与 }，同 AjExcelSheetExpander 识别动态单元格
     */
    private static boolean hasPlaceholder(JSONArray template) {
        for (Object line : template) {
            if (!(line instanceof List)) {
                continue;
            }
            for (Object o : (List<?>) line) {
                if (o instanceof Map ? isPlaceholder(((Map<?, ?>) o).get(KEY_VALUE)) || isPlaceholder(((Map<?, ?>) o).get(KEY_DISPLAY))
                        : isPlaceholder(o)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 文本是否带 #{...} 占位符
     */
    private static boolean isPlaceholder(Object text) {
        return text instanceof String && ((String) text).contains("#{") && ((String) text).contains("}");
    }

    /**
     * 保存的标题设置 {exits, range: [0, 结束]}：取值不全时返回 null
     */
    private static JSONObject toCheck(Object value) {
        if (!(value instanceof Map)) {
            return null;
        }
        JSONObject check = value instanceof JSONObject ? (JSONObject) value : new JSONObject((Map<String, Object>) value);
        Object range = check.get("range");
        if (!(check.get("exits") instanceof Boolean) || !(range instanceof List) || ((List<?>) range).size() != 2
                || !(((List<?>) range).get(0) instanceof Number) || !(((List<?>) range).get(1) instanceof Number)) {
            return null;
        }
        return check(check.getBooleanValue("exits"), ((Number) ((List<?>) range).get(1)).intValue());
    }

    /**
     * 两个标题设置是否相同：是否存在、结束下标都一致
     */
    private static boolean sameCheck(JSONObject a, JSONObject b) {
        return a.getBooleanValue("exits") == b.getBooleanValue("exits")
                && a.getJSONArray("range").getIntValue(1) == b.getJSONArray("range").getIntValue(1);
    }

    /**
     * 数据区域的取值，按行列取单元格：值对象（带 v、ct）或 null
     */
    interface Grid {

        int rows();

        int columns();

        Object at(int r, int c);

    }

    /**
     * chartData 数组上的取值：列数取第一行的长度，同 chartmix
     */
    private static final class JsonGrid implements Grid {

        /**
         * chartData 数据
         */
        private final JSONArray data;

        private JsonGrid(JSONArray data) {
            this.data = data;
        }

        @Override
        public int rows() {
            return data.size();
        }

        @Override
        public int columns() {
            return data.isEmpty() || !(data.get(0) instanceof List) ? 0 : ((List<?>) data.get(0)).size();
        }

        @Override
        public Object at(int r, int c) {
            Object line = r >= 0 && r < data.size() ? data.get(r) : null;
            return line instanceof List && c >= 0 && c < ((List<?>) line).size() ? ((List<?>) line).get(c) : null;
        }

    }

    // ========== 标题行列识别：同 chartmix 的 getRowColCheck、getRangeSplitArray ==========

    /**
     * 是否「空或数值」：null、空串、数值或数值文本（同 JS 的 isNaN 判断）、值对象没有 v 或 v 是空串、数值
     */
    static boolean isEmptyOrNumber(Object o) {
        if (o == null) {
            return true;
        }
        if (o instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) o;
            if (!map.containsKey(KEY_VALUE)) {
                return true;
            }
            Object v = map.get(KEY_VALUE);
            return v != null && ("".equals(v) || isNumber(v));
        }
        return "".equals(o) || isNumber(o);
    }

    /**
     * 是否数值：数值、布尔，或可解析成 double 的非空文本
     */
    private static boolean isNumber(Object v) {
        if (v instanceof Number || v instanceof Boolean) {
            return true;
        }
        if (!(v instanceof String) || ((String) v).trim().isEmpty()) {
            return false;
        }
        try {
            Double.parseDouble(((String) v).trim());
            return true;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    /**
     * 单元格的格式是否日期（ct.fa 为 yyyy-MM-dd）：日期的值是数值，但 chartmix 把它当标题
     */
    private static boolean isDateFormat(Object o) {
        Object ct = o instanceof Map ? ((Map<?, ?>) o).get(KEY_CELL_TYPE) : null;
        return ct instanceof Map && "yyyy-MM-dd".equals(((Map<?, ?>) ct).get("fa"));
    }

    static JSONObject[] rowColCheck(JSONArray data) {
        return rowColCheck(new JsonGrid(data));
    }

    /**
     * 识别标题行、标题列，同 chartmix：从右下角沿对角线向左上找到数值区域的左上角，它上方的文字为标题行，左侧的文字为标题列；
     * 标题占满全部行（列）时不算
     *
     * @return {rangeRowCheck, rangeColCheck}，每个为 {exits, range: [0, 结束]}
     */
    static JSONObject[] rowColCheck(Grid data) {
        int rowCount = data.rows();
        int columnCount = rowCount == 0 ? 0 : data.columns();
        int e = 0;
        int n = 0;
        int r = rowCount - 1;
        int i = columnCount - 1;
        while (r >= 0 && i >= 0) {
            Object o = data.at(r, i);
            if (!isEmptyOrNumber(o)) {
                if (r == rowCount - 1 && i == columnCount - 1) {
                    e = r;
                    n = i;
                } else {
                    e = r + 1;
                    n = i + 1;
                }
                break;
            }
            if (isDateFormat(o)) {
                e = r + 1;
                n = i + 1;
                break;
            }
            e = r--;
            n = i--;
        }
        JSONObject rowCheck = check(false, 0);
        if (e > 0) {
            for (int s = e; s >= 0; s--) {
                if (!isEmptyOrNumber(data.at(s, n))) {
                    rowCheck = check(true, s);
                    break;
                }
            }
        }
        JSONObject columnCheck = check(false, 0);
        if (n > 0) {
            for (int s = n; s >= 0; s--) {
                Object o = data.at(e, s);
                if (!isEmptyOrNumber(o) || isDateFormat(o)) {
                    columnCheck = check(true, s);
                    break;
                }
            }
        }
        if (rowCheck.getJSONArray("range").getIntValue(1) + 1 == rowCount) {
            rowCheck = check(false, 0);
        }
        if (columnCheck.getJSONArray("range").getIntValue(1) + 1 == columnCount) {
            columnCheck = check(false, 0);
        }
        return new JSONObject[]{rowCheck, columnCheck};
    }

    /**
     * 构造标题设置 {exits, range: [0, end]}
     */
    private static JSONObject check(boolean exits, int end) {
        return new JSONObject(new LinkedHashMap<>()).fluentPut("exits", exits).fluentPut("range", new JSONArray(Arrays.asList(0, end)));
    }

    static JSONObject splitArray(JSONArray data, JSONObject range, JSONObject columnCheck, JSONObject rowCheck) {
        return splitArray(data.size(), data.isEmpty() ? 0 : data.getJSONArray(0).size(), range, columnCheck, rowCheck);
    }

    /**
     * 按标题行列划分区域，同 chartmix 的 getRangeSplitArray：normal（有标题行和标题列）、leftright（只有标题列）、
     * topbottom（只有标题行）、contentonly（都没有）
     *
     * @param rowCount    数据的行数
     * @param columnCount 数据的列数
     */
    static JSONObject splitArray(int rowCount, int columnCount, JSONObject range, JSONObject columnCheck, JSONObject rowCheck) {
        int lastRow = rowCount - 1;
        int lastColumn = columnCount - 1;
        boolean hasColumnTitle = columnCheck.getBooleanValue("exits");
        boolean hasRowTitle = rowCheck.getBooleanValue("exits");
        int columnTitleEnd = columnCheck.getJSONArray("range").getIntValue(1);
        int rowTitleEnd = rowCheck.getJSONArray("range").getIntValue(1);
        JSONObject split = new JSONObject(new LinkedHashMap<>());
        if (hasColumnTitle && hasRowTitle) {
            split.put("title", area(0, rowTitleEnd, 0, columnTitleEnd));
            split.put("rowtitle", area(0, rowTitleEnd, columnTitleEnd + 1, lastColumn));
            split.put("coltitle", area(rowTitleEnd + 1, lastRow, 0, columnTitleEnd));
            split.put("content", area(rowTitleEnd + 1, lastRow, columnTitleEnd + 1, lastColumn));
            split.put("type", "normal");
        } else if (hasColumnTitle) {
            split.put("title", null);
            split.put("rowtitle", null);
            split.put("coltitle", area(0, lastRow, 0, columnTitleEnd));
            split.put("content", area(0, lastRow, columnTitleEnd + 1, lastColumn));
            split.put("type", "leftright");
        } else if (hasRowTitle) {
            split.put("title", null);
            split.put("rowtitle", area(0, rowTitleEnd, 0, lastColumn));
            split.put("coltitle", null);
            split.put("content", area(rowTitleEnd + 1, lastRow, 0, lastColumn));
            split.put("type", "topbottom");
        } else {
            split.put("title", null);
            split.put("rowtitle", null);
            split.put("coltitle", null);
            split.put("content", area(0, lastRow, 0, lastColumn));
            split.put("type", "contentonly");
        }
        split.put("range", range);
        return split;
    }

    /**
     * 构造区域 {row: [起, 止], column: [起, 止]}
     */
    private static JSONObject area(int firstRow, int lastRow, int firstColumn, int lastColumn) {
        return new JSONObject(new LinkedHashMap<>())
                .fluentPut("row", new JSONArray(Arrays.asList(firstRow, lastRow)))
                .fluentPut("column", new JSONArray(Arrays.asList(firstColumn, lastColumn)));
    }

    // ========== 导出 xlsx ==========

    /**
     * 把各工作表的图表写成 Excel 图表（上游 IB74GZ），位置、大小同预览（同插入的图片），数据取重算后的工作簿：
     * 1. 类型：折线（smooth 为平滑线）、柱状、条形（stack 为堆叠）、面积（stack 为堆叠）、饼图（ring 为环形）；
     *    散点、雷达、漏斗、仪表盘、地图等不写，记日志
     * 2. 数据区域取 {@link #expandCharts} 改写后的区域，截到工作表的有效范围（同预览的 chartData，见 {@link #refreshCharts}）；
     *    值取工作簿里计算后的单元格（公式取 AjXlsExportUtil#evaluateFormulas 写入的缓存值，含跨工作表的引用），不取 JSON 里的旧缓存；
     *    各列下移的行数不同时按模板行配对（同预览，见 {@link #KEY_LAYOUT}），本列这一行没有单元格的位置按空单元格
     * 3. 标题行列同预览（{@link #resolveChecks}）；方向同 chartmix：没有转置时每个内容列一个系列、系列名取标题行、分类取标题列，
     *    转置（rangeConfigCheck）时每个内容行一个系列、系列名取标题列、分类取标题行；没有标题时分类为 1、2、3…，系列名为 系列1、系列2…；
     *    系列按作者的顺序（chartDataSeriesOrder，同预览，见 {@link #seriesOrder}）写入，饼图只取排在第一位的系列（同 chartmix）
     * 4. 系列引用工作表里的单元格区域并带缓存值；值区域里有不是数值的单元格（如文本格式的数字）时只写缓存值，
     *    否则 Excel 打开时按单元格重算会把文本当作 0；分类、系列对应的单元格不是工作表里连续的一行或一列时（按模板行配对后补空、错位），
     *    同样只写缓存值
     * 5. 标题、图例按图表设置的是否显示；单个图表数据不完整时跳过并记日志，不中断导出
     *
     * @param workbook 已按展开后的数据计算公式的工作簿，第 i 个工作表对应 sheets 的第 i 个
     */
    static void writeCharts(XSSFWorkbook workbook, List<JSONObject> sheets) {
        if (sheets == null) {
            return;
        }
        DataFormatter formatter = AjXlsExportUtil.newFormulaResultFormatter();
        for (int i = 0; i < sheets.size() && i < workbook.getNumberOfSheets(); i++) {
            JSONObject sheetObj = sheets.get(i);
            Object charts = sheetObj == null ? null : sheetObj.get(KEY_CHART);
            if (!(charts instanceof List) || ((List<?>) charts).isEmpty()) {
                continue;
            }
            XSSFSheet sheet = workbook.getSheetAt(i);
            int[] extent = sheetExtent(sheetObj);
            for (Object item : (List<?>) charts) {
                if (!(item instanceof JSONObject)) {
                    continue;
                }
                try {
                    writeChart(sheet, sheetObj, (JSONObject) item, extent, formatter);
                } catch (RuntimeException ex) {
                    log.warn("[writeCharts][工作表({}) 图表({}) 写入失败，已跳过，原因({})]", sheet.getSheetName(),
                            ((JSONObject) item).get("chart_id"), ex.getMessage());
                }
            }
        }
    }

    /**
     * 写入单个图表：不支持的类型、没有数据区域、位置大小不合法时直接返回，规则见 {@link #writeCharts}
     */
    private static void writeChart(XSSFSheet sheet, JSONObject sheetObj, JSONObject chartObj, int[] extent, DataFormatter formatter) {
        // 1. 类型、数据区域、标题行列与区域划分
        JSONObject options = chartObj.getJSONObject("chartOptions");
        String[] allType = StrUtil.nullToEmpty(options == null ? null : options.getString("chartAllType")).split("\\|");
        String type = allType.length > 1 ? allType[1] : "";
        String style = allType.length > 2 ? allType[2] : "default";
        SeriesRefs refs = options == null ? null : SeriesRefs.of(options);
        Layout layout = options == null || refs != null ? null : Layout.of(options, extent);
        if (refs == null && layout == null) {
            log.warn("[writeChart][图表({}) 没有数据区域，已跳过]", chartObj.get("chart_id"));
            return;
        }
        ChartTypes chartType = "line".equals(type) ? ChartTypes.LINE : "column".equals(type) || "bar".equals(type) ? ChartTypes.BAR
                : "area".equals(type) ? ChartTypes.AREA : "pie".equals(type) ? ("ring".equals(style) ? ChartTypes.DOUGHNUT : ChartTypes.PIE) : null;
        if (chartType == null) {
            log.warn("[writeChart][图表({}) 的类型({}) 不支持导出，已跳过]", chartObj.get("chart_id"), type);
            return;
        }
        if (refs != null) {
            writeSeriesChart(sheet, sheetObj, chartObj, refs, chartType, type, style, formatter);
            return;
        }
        SheetGrid grid = new SheetGrid(sheet, layout, formatter);
        JSONObject[] checks = resolveChecks(options, grid);
        JSONObject split = splitArray(grid.rows(), grid.columns(), null, checks[1], checks[0]);
        JSONObject content = split.getJSONObject("content");
        int contentFirstRow = content.getJSONArray("row").getIntValue(0);
        int contentLastRow = content.getJSONArray("row").getIntValue(1);
        int contentFirstColumn = content.getJSONArray("column").getIntValue(0);
        int contentLastColumn = content.getJSONArray("column").getIntValue(1);
        if (contentFirstRow > contentLastRow || contentFirstColumn > contentLastColumn) {
            return;
        }
        boolean transpose = options.getBooleanValue("rangeConfigCheck");
        boolean pie = chartType == ChartTypes.PIE || chartType == ChartTypes.DOUGHNUT;
        // 方向：分类沿 axis（不转置是行、转置是列），每个系列占另一个方向上的一条
        Line points = transpose ? new Line(contentFirstColumn, contentLastColumn) : new Line(contentFirstRow, contentLastRow);
        Line lines = transpose ? new Line(contentFirstRow, contentLastRow) : new Line(contentFirstColumn, contentLastColumn);
        // 分类的标题：不转置取标题列（coltitle 的各列），转置取标题行（rowtitle 的各行）；系列名反之
        JSONObject categoryTitle = split.getJSONObject(transpose ? "rowtitle" : "coltitle");
        JSONObject seriesTitle = split.getJSONObject(transpose ? "coltitle" : "rowtitle");

        // 2. 锚点：位置、大小同预览
        XSSFChart chart = createChart(sheet, sheetObj, chartObj);
        if (chart == null) {
            return;
        }
        String sheetName = sheet.getSheetName();

        // 3. 分类：标题只有一条时引用单元格；有多条时拼成文字（同 chartmix），没有时为 1、2、3…
        XDDFDataSource<String> categories;
        String[] labels = new String[points.size()];
        if (categoryTitle != null) {
            Line titles = transpose ? line(categoryTitle, "row") : line(categoryTitle, "column");
            for (int k = 0; k < points.size(); k++) {
                StringBuilder label = new StringBuilder();
                for (int t = titles.first; t <= titles.last; t++) {
                    String text = transpose ? grid.text(t, points.first + k) : grid.text(points.first + k, t);
                    label.append(label.length() > 0 ? " " : "").append(text);
                }
                labels[k] = label.toString();
            }
            String reference = titles.size() == 1 ? grid.reference(!transpose, titles.first, points, sheetName) : null;
            categories = reference != null ? XDDFDataSourcesFactory.fromArray(labels, reference) : XDDFDataSourcesFactory.fromArray(labels);
        } else {
            for (int k = 0; k < points.size(); k++) {
                labels[k] = String.valueOf(k + 1);
            }
            categories = XDDFDataSourcesFactory.fromArray(labels);
        }

        // 4. 系列：每条一个，饼图只取第一条
        XDDFChartData data = createChartData(chart, chartType, type, style);
        // 按作者的系列顺序写入（没有或无法对应时按原顺序）；饼图只取排在第一位的系列，同 chartmix
        int[] order = seriesOrder(options, lines.size());
        for (int position = 0; position < (pie ? Math.min(1, lines.size()) : lines.size()); position++) {
            int index = lines.first + (order != null ? order[position] : position);
            Double[] values = new Double[points.size()];
            boolean allNumeric = true;
            for (int k = 0; k < points.size(); k++) {
                int r = transpose ? index : points.first + k;
                int c = transpose ? points.first + k : index;
                values[k] = grid.number(r, c);
                allNumeric &= grid.isNumeric(r, c);
            }
            String reference = allNumeric ? grid.reference(!transpose, index, points, sheetName) : null;
            XDDFNumericalDataSource<Double> valueSource = reference != null
                    ? XDDFDataSourcesFactory.fromArray(values, reference) : XDDFDataSourcesFactory.fromArray(values);
            XDDFChartData.Series series = data.addSeries(categories, valueSource);
            series.setTitle(seriesTitle != null ? seriesName(grid, seriesTitle, transpose, index)
                    : "系列" + (index - lines.first + 1), null);
            if (series instanceof XDDFLineChartData.Series) {
                ((XDDFLineChartData.Series) series).setSmooth("smooth".equals(style));
            }
        }
        chart.plot(data);
        if ("stack".equals(style) && data instanceof XDDFBarChartData) {
            setFullOverlap(chart);
        }

        // 5. 标题、图例
        writeTitleAndLegend(chart, options);
    }

    /**
     * 写入显式系列（{@link #KEY_SERIES_REFS}）的图表：分类、各系列按引用取工作簿里计算后的单元格，引用带工作表名（可跨工作表），
     * 按图表设置里的区域原样写（含末尾、中间的空白格，同浏览器导出），缓存值的个数同区域，空白格不写缓存（空位）；
     * 值都是数值或空白时引用单元格并带缓存值，有文本等时只写缓存值（同数据区域的图表）；系列名有 nameRef 时引用那一格，
     * 有字面的 name 时写 name，都没有时不写系列名（Excel 显示缺省的「系列N」，不写成真的标题）；
     * 系列顺序、饼图只取第一条、平滑、标题、图例同数据区域的图表
     */
    private static void writeSeriesChart(XSSFSheet sheet, JSONObject sheetObj, JSONObject chartObj, SeriesRefs refs,
                                         ChartTypes chartType, String type, String style, DataFormatter formatter) {
        // 1. 分类：显示文本，引用分类区域
        XSSFWorkbook workbook = sheet.getWorkbook();
        AreaReference categoryArea = workbookArea(workbook, refs.category);
        List<Cell> categoryCells = workbookLine(workbook, categoryArea);
        String[] labels = new String[categoryCells.size()];
        for (int k = 0; k < labels.length; k++) {
            labels[k] = categoryCells.get(k) == null ? null : formatter.formatCellValue(categoryCells.get(k));
        }
        XDDFDataSource<String> categories = XDDFDataSourcesFactory.fromArray(labels, reference(categoryArea));

        // 2. 要写的各系列（按作者的顺序，饼图只取排在第一位的）：先校验数值、系列名引用的工作表，
        // 有失效的整个图表跳过，不先创建锚点（否则导出件会残留半成品的图表部件）
        JSONObject options = chartObj.getJSONObject("chartOptions");
        boolean pie = chartType == ChartTypes.PIE || chartType == ChartTypes.DOUGHNUT;
        int count = refs.series.size();
        int[] order = seriesOrder(options, count);
        for (int position = 0; position < (pie ? 1 : count); position++) {
            SeriesRef ref = refs.series.get(order != null ? order[position] : position);
            workbookArea(workbook, ref.value);
            if (ref.nameRef != null) {
                workbookArea(workbook, ref.nameRef);
            }
        }

        // 3. 锚点、图表数据
        XSSFChart chart = createChart(sheet, sheetObj, chartObj);
        if (chart == null) {
            return;
        }
        XDDFChartData data = createChartData(chart, chartType, type, style);

        // 4. 系列
        for (int position = 0; position < (pie ? 1 : count); position++) {
            int index = order != null ? order[position] : position;
            SeriesRef ref = refs.series.get(index);
            AreaReference valueArea = workbookArea(workbook, ref.value);
            List<Cell> cells = workbookLine(workbook, valueArea);
            Double[] values = new Double[cells.size()];
            boolean allNumeric = true;
            for (int k = 0; k < values.length; k++) {
                Cell cell = cells.get(k);
                values[k] = cell == null ? null : SheetGrid.number(cell);
                allNumeric &= cell == null || SheetGrid.type(cell) == CellType.NUMERIC || SheetGrid.type(cell) == CellType.BLANK;
            }
            XDDFNumericalDataSource<Double> valueSource = allNumeric
                    ? XDDFDataSourcesFactory.fromArray(values, reference(valueArea)) : XDDFDataSourcesFactory.fromArray(values);
            XDDFChartData.Series series = data.addSeries(categories, valueSource);
            if (ref.nameRef != null) {
                AreaReference nameArea = workbookArea(workbook, ref.nameRef);
                List<Cell> name = workbookLine(workbook, nameArea);
                series.setTitle(name.isEmpty() || name.get(0) == null ? "" : formatter.formatCellValue(name.get(0)),
                        nameArea.getFirstCell());
            } else if (StrUtil.isNotEmpty(ref.name)) {
                series.setTitle(ref.name, null);
            }
            if (series instanceof XDDFLineChartData.Series) {
                ((XDDFLineChartData.Series) series).setSmooth("smooth".equals(style));
            }
        }
        chart.plot(data);
        if ("stack".equals(style) && data instanceof XDDFBarChartData) {
            setFullOverlap(chart);
        }

        // 5. 标题、图例
        writeTitleAndLegend(chart, options);
    }

    /**
     * 引用的工作表名换成工作簿里的写法，区域不变（行列已在 {@link SeriesRefs} 解析时限定在 xlsx 的范围内）
     *
     * @throws IllegalArgumentException 工作表不存在、引用不是一行或一列时
     */
    private static AreaReference workbookArea(XSSFWorkbook workbook, AreaReference area) {
        CellReference first = area.getFirstCell();
        CellReference last = area.getLastCell();
        if (first.getRow() != last.getRow() && first.getCol() != last.getCol()) {
            throw new IllegalArgumentException("显式系列的引用(" + area.formatAsString() + ") 不是一行或一列");
        }
        String name = sheetName(workbook, first.getSheetName());
        return new AreaReference(new CellReference(name, first.getRow(), first.getCol(), true, true),
                new CellReference(name, last.getRow(), last.getCol(), true, true), SpreadsheetVersion.EXCEL2007);
    }

    /**
     * 工作簿里（{@link #workbookArea}）一行或一列的单元格，按行或列的顺序；没有单元格的位置为 null，
     * 工作表最后一行之后不再逐行取（都为 null）
     */
    private static List<Cell> workbookLine(XSSFWorkbook workbook, AreaReference area) {
        CellReference first = area.getFirstCell();
        CellReference last = area.getLastCell();
        XSSFSheet sheet = workbook.getSheet(first.getSheetName());
        int size = (last.getRow() - first.getRow() + 1) * (last.getCol() - first.getCol() + 1);
        List<Cell> line = new ArrayList<>(Collections.nCopies(size, (Cell) null));
        int lastRow = Math.min(last.getRow(), sheet.getLastRowNum());
        for (int r = first.getRow(); r <= lastRow; r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            for (int c = first.getCol(); c <= last.getCol(); c++) {
                line.set((r - first.getRow()) * (last.getCol() - first.getCol() + 1) + c - first.getCol(), row.getCell(c));
            }
        }
        return line;
    }

    /**
     * 工作簿里的工作表名（按名称找，不区分大小写，同 Excel）
     *
     * @throws IllegalArgumentException 工作表不存在时
     */
    private static String sheetName(XSSFWorkbook workbook, String name) {
        for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
            if (workbook.getSheetName(i).equalsIgnoreCase(name)) {
                return workbook.getSheetName(i);
            }
        }
        throw new IllegalArgumentException("显式系列引用的工作表(" + name + ") 不存在");
    }

    /**
     * 引用写回原生图表的文本：工作表名按需加引号、绝对引用，如 '销售 数据'!$B$2:$B$4
     */
    private static String reference(AreaReference area) {
        CellReference first = area.getFirstCell();
        CellReference last = area.getLastCell();
        return new CellRangeAddress(first.getRow(), last.getRow(), first.getCol(), last.getCol())
                .formatAsString(first.getSheetName(), true);
    }

    /**
     * 按预览的位置、大小（像素）创建图表
     *
     * @return 位置、大小不完整时返回 null
     */
    private static XSSFChart createChart(XSSFSheet sheet, JSONObject sheetObj, JSONObject chartObj) {
        // 1. 位置、大小须完整，宽高为正
        Double left = toDouble(chartObj.get("left"));
        Double top = toDouble(chartObj.get("top"));
        Double width = toDouble(chartObj.get("width"));
        Double height = toDouble(chartObj.get("height"));
        if (left == null || top == null || width == null || height == null || width <= 0 || height <= 0) {
            return null;
        }
        // 2. 像素换算成锚点（按预览的列宽、行高），在工作表的绘图层上创建
        XSSFClientAnchor anchor = AjXlsExportUtil.previewAnchor(sheet, sheetObj, left, top, width, height);
        return sheet.createDrawingPatriarch().createChart(anchor);
    }

    /**
     * 按类型创建图表数据：饼图没有坐标轴、各块不同色；条形图的分类在左侧；stack 样式为堆叠
     */
    private static XDDFChartData createChartData(XSSFChart chart, ChartTypes chartType, String type, String style) {
        // 1. 饼图、环形图：没有坐标轴，各块不同色
        if (chartType == ChartTypes.PIE || chartType == ChartTypes.DOUGHNUT) {
            XDDFChartData data = chart.createData(chartType, null, null);
            data.setVaryColors(true);
            return data;
        }
        // 2. 其它类型：分类轴、数值轴（条形图的分类在左侧、数值在底部），数值轴在零处相交
        XDDFCategoryAxis categoryAxis = chart.createCategoryAxis("bar".equals(type) ? AxisPosition.LEFT : AxisPosition.BOTTOM);
        XDDFValueAxis valueAxis = chart.createValueAxis("bar".equals(type) ? AxisPosition.BOTTOM : AxisPosition.LEFT);
        valueAxis.setCrosses(AxisCrosses.AUTO_ZERO);
        XDDFChartData data = chart.createData(chartType, categoryAxis, valueAxis);
        data.setVaryColors(false);
        // 3. 柱状、条形图设方向；stack 样式的柱状、条形、面积图为堆叠
        boolean stack = "stack".equals(style);
        if (data instanceof XDDFBarChartData) {
            XDDFBarChartData bar = (XDDFBarChartData) data;
            bar.setBarDirection("bar".equals(type) ? BarDirection.BAR : BarDirection.COL);
            if (stack) {
                bar.setBarGrouping(BarGrouping.STACKED);
            }
        } else if (data instanceof XDDFAreaChartData && stack) {
            ((XDDFAreaChartData) data).setGrouping(Grouping.STACKED);
        }
        return data;
    }

    /**
     * 图例位置 defaultOption.legend.position.value → Excel 的图例位置，同前端 xlsxNative.ts 的 LEGEND_POSITIONS；
     * 其他位置（左上、左下、右下、自定义坐标）Excel 表达不了，在顶部（同旧的导出）
     */
    private static LegendPosition legendPosition(JSONObject legend) {
        JSONObject position = legend == null ? null : legend.getJSONObject("position");
        String value = position == null ? null : position.getString("value");
        if (value == null) { // 没有设置位置：在顶部，同下方的 default
            return LegendPosition.TOP;
        }
        switch (value) {
            case "center-bottom":
                return LegendPosition.BOTTOM;
            case "left-middle":
                return LegendPosition.LEFT;
            case "right-middle":
                return LegendPosition.RIGHT;
            case "right-top":
                return LegendPosition.TOP_RIGHT;
            default:
                return LegendPosition.TOP;
        }
    }

    /**
     * 标题、图例：按图表设置的是否显示；图例位置见 {@link #legendPosition}
     */
    private static void writeTitleAndLegend(XSSFChart chart, JSONObject options) {
        JSONObject defaultOption = options.getJSONObject("defaultOption");
        JSONObject title = defaultOption == null ? null : defaultOption.getJSONObject("title");
        if (title != null && title.getBooleanValue("show") && StrUtil.isNotBlank(title.getString("text"))) {
            chart.setTitleText(title.getString("text"));
            chart.setTitleOverlay(false);
        } else {
            chart.setAutoTitleDeleted(true);
        }
        JSONObject legend = defaultOption == null ? null : defaultOption.getJSONObject("legend");
        if (legend == null || legend.getBooleanValue("show")) {
            chart.getOrAddLegend().setPosition(legendPosition(legend));
        }
    }

    /**
     * 系列名：不转置取标题行（rowtitle 的各行）在本列的文字，转置取标题列（coltitle 的各列）在本行的文字，多条时用空格拼接（同 chartmix）
     */
    private static String seriesName(SheetGrid grid, JSONObject seriesTitle, boolean transpose, int index) {
        Line titles = transpose ? line(seriesTitle, "column") : line(seriesTitle, "row");
        StringBuilder name = new StringBuilder();
        for (int t = titles.first; t <= titles.last; t++) {
            name.append(name.length() > 0 ? " " : "").append(transpose ? grid.text(index, t) : grid.text(t, index));
        }
        return name.toString();
    }

    /**
     * 取区域在某个方向（row 或 column）上的 [起, 止]
     */
    private static Line line(JSONObject area, String key) {
        JSONArray range = area.getJSONArray(key);
        return new Line(range.getIntValue(0), range.getIntValue(1));
    }

    /**
     * 数据区域里一个方向上的连续下标 [first, last]
     */
    private static final class Line {

        /**
         * 起始下标
         */
        private final int first;
        /**
         * 结束下标
         */
        private final int last;

        private Line(int first, int last) {
            this.first = first;
            this.last = last;
        }

        private int size() {
            return Math.max(last - first + 1, 0);
        }

    }

    /**
     * 工作簿里数据区域的取值（下标同 chartData，按布局对应到工作表里的单元格，见 {@link Layout}）：公式取计算后的缓存值，
     * 显示文本按单元格格式（同预览、PDF）；本列这一行没有单元格的位置按空单元格，同预览的 chartData
     */
    private static final class SheetGrid implements Grid {

        /**
         * 工作表
         */
        private final XSSFSheet sheet;
        /**
         * 模板区域的布局
         */
        private final Layout layout;
        /**
         * 单元格显示文本的格式化器
         */
        private final DataFormatter formatter;

        private SheetGrid(XSSFSheet sheet, Layout layout, DataFormatter formatter) {
            this.sheet = sheet;
            this.layout = layout;
            this.formatter = formatter;
        }

        @Override
        public int rows() {
            return layout.rows();
        }

        @Override
        public int columns() {
            return layout.columns();
        }

        /**
         * chartData 的 (r, c) 对应的工作簿单元格；本列这一行没有单元格时返回 null
         */
        private Cell cell(int r, int c) {
            int[] position = r < 0 || r >= layout.rows() ? null : layout.cellOf(r, c);
            if (position == null) {
                return null;
            }
            Row row = sheet.getRow(position[0]);
            return row == null ? null : row.getCell(position[1]);
        }

        /**
         * 单元格的值类型：公式取缓存结果的类型
         */
        private static CellType type(Cell cell) {
            return cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        }

        /**
         * 同 chartData 的单元格：{v, ct: {fa}}；没有值时为 null
         */
        @Override
        public Object at(int r, int c) {
            Cell cell = cell(r, c);
            if (cell == null) {
                return null;
            }
            Object value;
            switch (type(cell)) {
                case NUMERIC:
                    value = cell.getNumericCellValue();
                    break;
                case STRING:
                    value = cell.getStringCellValue();
                    break;
                case BOOLEAN:
                    value = cell.getBooleanCellValue();
                    break;
                case ERROR:
                    value = FormulaError.forInt(cell.getErrorCellValue()).getString();
                    break;
                default:
                    return null;
            }
            Map<String, Object> ct = new HashMap<>();
            ct.put("fa", cell.getCellStyle().getDataFormatString());
            Map<String, Object> v = new HashMap<>();
            v.put(KEY_VALUE, value);
            v.put(KEY_CELL_TYPE, ct);
            return v;
        }

        /**
         * 单元格是否数值类型（数值文本不算）
         */
        private boolean isNumeric(int r, int c) {
            Cell cell = cell(r, c);
            return cell != null && type(cell) == CellType.NUMERIC;
        }

        /**
         * 数值：数值单元格取值，数值文本按数值解析，其他为 null
         */
        private Double number(int r, int c) {
            Cell cell = cell(r, c);
            return cell == null ? null : number(cell);
        }

        /**
         * 一个单元格的数值，规则同 {@link #number(int, int)}
         */
        private static Double number(Cell cell) {
            CellType type = type(cell);
            if (type == CellType.NUMERIC) {
                return cell.getNumericCellValue();
            }
            return type == CellType.STRING ? toNumber(cell.getStringCellValue()) : null;
        }

        /**
         * 单元格按格式显示的文本；没有单元格时为空串
         */
        private String text(int r, int c) {
            Cell cell = cell(r, c);
            return cell == null ? "" : formatter.formatCellValue(cell);
        }

        /**
         * 一条单元格的引用：alongRows 为 true 时是 chartData 第 index 列上 points 各行，否则是第 index 行上 points 各列；
         * 对应的单元格在工作表里不是连续的一列（一行）时返回 null（如按模板行配对后有补空、各列下移不同，
         * 引用会把不在图表里的单元格带进来或错位，调用方只写缓存值）
         */
        private String reference(boolean alongRows, int index, Line points, String sheetName) {
            int[] first = null;
            for (int k = points.first; k <= points.last; k++) {
                int[] position = alongRows ? layout.cellOf(k, index) : layout.cellOf(index, k);
                int offset = k - points.first;
                if (position == null || (first != null && (alongRows
                        ? position[1] != first[1] || position[0] != first[0] + offset
                        : position[0] != first[0] || position[1] != first[1] + offset))) {
                    return null;
                }
                first = first == null ? position : first;
            }
            if (first == null) {
                return null;
            }
            int last = points.last - points.first;
            CellRangeAddress range = alongRows
                    ? new CellRangeAddress(first[0], first[0] + last, first[1], first[1])
                    : new CellRangeAddress(first[0], first[0], first[1], first[1] + last);
            return range.formatAsString(sheetName, true);
        }

    }

    /**
     * 堆叠柱状、条形图的系列重叠 100%（否则 Excel 里同一分类的各段错开）。不用 XDDFBarChartData#setOverlap：
     * poi-ooxml-lite 缺少 overlap 的联合类型，设置时抛异常；这里直接写 val 属性，失败时不写（只影响错开的显示）
     */
    private static void setFullOverlap(XSSFChart chart) {
        try {
            CTPlotArea plotArea = chart.getCTChart().getPlotArea();
            if (plotArea.sizeOfBarChartArray() == 0) {
                return;
            }
            CTBarChart barChart = plotArea.getBarChartArray(0);
            CTOverlap overlap = barChart.isSetOverlap() ? barChart.getOverlap() : barChart.addNewOverlap();
            try (XmlCursor cursor = overlap.newCursor()) {
                cursor.setAttributeText(new QName("val"), "100");
            }
        } catch (RuntimeException ex) {
            log.warn("[setFullOverlap][堆叠图表的系列重叠写入失败，已忽略，原因({})]", ex.getMessage());
        }
    }

    // ========== 工具 ==========

    /**
     * 转成数值：数值或数值文本，其他为 null
     */
    private static Double toNumber(Object v) {
        if (v instanceof Number) {
            return ((Number) v).doubleValue();
        }
        if (v instanceof String && isNumber(v)) {
            return Double.parseDouble(((String) v).trim());
        }
        return null;
    }

    /**
     * 只认 Number，其他（含文本）为 null
     */
    private static Double toDouble(Object value) {
        return value instanceof Number ? ((Number) value).doubleValue() : null;
    }

    /**
     * 预览里行方向的尺寸（行高）
     */
    private static Axis rowAxis(JSONObject sheet) {
        JSONObject config = sheet.get(KEY_CONFIG) instanceof JSONObject ? sheet.getJSONObject(KEY_CONFIG) : new JSONObject();
        return new Axis(config.get("rowlen"), config.get("rowhidden"), sheet.get("defaultRowHeight"), PREVIEW_DEFAULT_ROW_HEIGHT);
    }

    /**
     * 预览里列方向的尺寸（列宽）
     */
    private static Axis columnAxis(JSONObject sheet) {
        JSONObject config = sheet.get(KEY_CONFIG) instanceof JSONObject ? sheet.getJSONObject(KEY_CONFIG) : new JSONObject();
        return new Axis(config.get("columnlen"), config.get("colhidden"), sheet.get("defaultColWidth"), PREVIEW_DEFAULT_COLUMN_WIDTH);
    }

    /**
     * 预览（Luckysheet）里一个方向上的格子尺寸：长度取 rowlen/columnlen，没有时取默认值，每格另占 1 像素网格线，隐藏的不占位
     */
    private static final class Axis {

        /**
         * 各行（列）的长度，key 为下标，没有时取默认值
         */
        private final Map<?, ?> lengths;
        /**
         * 各行（列）是否隐藏，key 为下标
         */
        private final Map<?, ?> hidden;
        /**
         * 默认长度
         */
        private final int defaultLength;

        private Axis(Object lengths, Object hidden, Object defaultLength, int fallback) {
            this.lengths = lengths instanceof Map ? (Map<?, ?>) lengths : null;
            this.hidden = hidden instanceof Map ? (Map<?, ?>) hidden : null;
            this.defaultLength = defaultLength instanceof Number ? ((Number) defaultLength).intValue() : fallback;
        }

        /**
         * 第 index 格占的像素（含网格线）；隐藏的为 0
         */
        private int size(int index) {
            String key = String.valueOf(index);
            if (hidden != null && hidden.get(key) != null) {
                return 0;
            }
            Object length = lengths == null ? null : lengths.get(key);
            return (length instanceof Number && ((Number) length).intValue() >= 0 ? ((Number) length).intValue() : defaultLength) + 1;
        }

        /**
         * 像素位置落在第几格
         */
        private int indexOf(double position) {
            int index = 0;
            double start = 0;
            while (index < 1_048_575 && start + size(index) <= position) {
                start += size(index);
                index++;
            }
            return index;
        }

        /**
         * 第 index 格的起始像素位置
         */
        private double start(int index) {
            double start = 0;
            for (int i = 0; i < index; i++) {
                start += size(i);
            }
            return start;
        }

    }

}
