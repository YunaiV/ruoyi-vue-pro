package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xddf.usermodel.chart.*;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.xmlbeans.XmlCursor;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTBarChart;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTOverlap;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTPlotArea;

import javax.xml.namespace.QName;

import java.util.*;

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
 * 不是完全的稀疏表示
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
                    log.warn("[expandCharts][图表({}) 数据不完整，原样保留：{}]", ((JSONObject) item).get("chart_id"), ex.getMessage());
                }
            }
        }
    }

    /**
     * 展开单个图表：改写数据区域（含暂存按模板行配对的布局），并让图表随扩展下移，规则见 {@link #expandCharts}
     */
    private static void expandChart(JSONObject sheet, JSONObject chart, Map<Integer, TreeMap<Integer, int[]>> shifts,
                                    AjExcelSheetExpander.ColumnShifts columns) {
        // 1. 数据区域：只处理一个范围的
        JSONObject options = chart.get("chartOptions") instanceof JSONObject ? chart.getJSONObject("chartOptions") : null;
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
     * 单个图表数据不完整时原样保留并记日志
     *
     * @param sheets 展开、重算之后的工作表数组，就地修改
     */
    public static void refreshCharts(List<JSONObject> sheets) {
        if (sheets == null) {
            return;
        }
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
                    refreshChart(sheet, (JSONObject) item, extent);
                } catch (RuntimeException ex) {
                    log.warn("[refreshCharts][图表({}) 数据不完整，原样保留：{}]", ((JSONObject) item).get("chart_id"), ex.getMessage());
                }
            }
        }
    }

    /**
     * 刷新单个图表：生成 chartData，得出标题行列、区域划分，并处理系列顺序，规则见 {@link #refreshCharts}
     */
    private static void refreshChart(JSONObject sheet, JSONObject chart, int[] extent) {
        // 1. 数据区域：只处理一个范围的，截到工作表的有效范围
        JSONObject options = chart.get("chartOptions") instanceof JSONObject ? chart.getJSONObject("chartOptions") : null;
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
        // 4. 系列顺序：系列数没变时保留作者的顺序；变了无法对应，按原顺序（不冒充作者的设置）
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
                    log.warn("[writeCharts][工作表({}) 图表({}) 写入失败，已跳过：{}]", sheet.getSheetName(),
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
        Layout layout = options == null ? null : Layout.of(options, extent);
        if (layout == null) {
            log.warn("[writeChart][图表({}) 没有数据区域，已跳过]", chartObj.get("chart_id"));
            return;
        }
        ChartTypes chartType = "line".equals(type) ? ChartTypes.LINE : "column".equals(type) || "bar".equals(type) ? ChartTypes.BAR
                : "area".equals(type) ? ChartTypes.AREA : "pie".equals(type) ? ("ring".equals(style) ? ChartTypes.DOUGHNUT : ChartTypes.PIE) : null;
        if (chartType == null) {
            log.warn("[writeChart][图表({}) 的类型({}) 不支持导出，已跳过]", chartObj.get("chart_id"), type);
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
        Double left = toDouble(chartObj.get("left"));
        Double top = toDouble(chartObj.get("top"));
        Double width = toDouble(chartObj.get("width"));
        Double height = toDouble(chartObj.get("height"));
        if (left == null || top == null || width == null || height == null || width <= 0 || height <= 0) {
            return;
        }
        XSSFClientAnchor anchor = AjXlsExportUtil.previewAnchor(sheet, sheetObj, left, top, width, height);
        XSSFChart chart = sheet.createDrawingPatriarch().createChart(anchor);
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
        XDDFChartData data;
        if (pie) {
            data = chart.createData(chartType, null, null);
            data.setVaryColors(true);
        } else {
            XDDFCategoryAxis categoryAxis = chart.createCategoryAxis("bar".equals(type) ? AxisPosition.LEFT : AxisPosition.BOTTOM);
            XDDFValueAxis valueAxis = chart.createValueAxis("bar".equals(type) ? AxisPosition.BOTTOM : AxisPosition.LEFT);
            valueAxis.setCrosses(AxisCrosses.AUTO_ZERO);
            data = chart.createData(chartType, categoryAxis, valueAxis);
            data.setVaryColors(false);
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
        }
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
            chart.getOrAddLegend().setPosition(LegendPosition.TOP);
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
            if (cell == null) {
                return null;
            }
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
            log.warn("[setFullOverlap][堆叠图表的系列重叠写入失败，已忽略：{}]", ex.getMessage());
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
