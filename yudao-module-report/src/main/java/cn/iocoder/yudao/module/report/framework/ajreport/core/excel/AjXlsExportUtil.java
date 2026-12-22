package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.NumberToTextConverter;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.util.IOUtils;
import org.apache.poi.util.Units;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFRichTextString;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.openxmlformats.schemas.drawingml.x2006.main.CTRelativeRect;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

import static cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelSheetConstants.*;

/**
 * 用 POI 把（已展开数据集的）工作簿 JSON 写成 xlsx，移植自 AJ-Report 的 XlsUtil.exportXlsFile、XlsSheetUtil、ConstantUtil、ColorUtil
 * （原作 Luckysheet Server）
 *
 * 同源只生成 xlsx（源调用 XlsUtil.exportXlsFile 时固定传 xlsx）；样式、取值的写法与源一致
 *
 * 与源的差异：
 * 1. POI 由 4.1.2 升到 5.5.x，不调用 setCellType，按单元格值格式 ct.t 直接写入对应类型的值
 *    为什么不对齐？宿主用 POI 5.5.x，setCellType 已弃用
 * 2. 单元格样式、字体按内容去重后复用（源每个单元格新建一个样式）；边框叠加在各单元格自己的样式规格上，不改其他单元格共用的样式
 *    为什么不对齐？xlsx 的样式数上限是 64000，源在单元格多时会因样式数超限导出失败
 * 3. 字体颜色、边框颜色、背景色都用精确的 RGB（源近似到 HSSF 调色板，且把 rgb(...) 的十进制分量按十六进制解析）
 *    为什么不对齐？源的颜色会偏色，rgb(...) 写法的颜色解析错误
 * 4. 数值单元格（ct.t 为 n，值是数字或数据集展开出来的数字文本）写成数值（源转成文本）
 *    为什么不对齐？写成文本后，Excel 里的公式无法对其求和
 * 5. 超界的行列、非法的边框样式、重叠或单格的合并区域、非法的工作表名称与重名，跳过或修正
 *    为什么不对齐？源遇到这类数据抛异常，一处脏数据就让整个导出失败
 * 6. 设置强制重算公式，并按展开后的数据重算公式单元格的缓存值（源都不做）；预览、xlsx、PDF 共用这一条计算路径，
 *    无法解析、无法计算的公式统一显示 {@link #FORMULA_FAILED_ERROR}，见 {@link #evaluateFormulas}、{@link #recalculateFormulas}
 *    为什么不对齐？公式引用的是展开后的单元格，不重算时缓存值与数据不一致，不重新计算的读取方会看到错误结果
 * 7. 富文本（ct.s）在 v.v 缺省、为 null 或空白时写入全部段落拼成的文字，各段保留自己的字体；不改写单元格 JSON 的 v.v
 *    （源只在没有 v.v 键时取第一段文字，并写回 v.v）
 *    为什么不对齐？源丢掉后续段落；预览重算公式时会把截断的文字写进返回给前端的 JSON，公式（如 LEN）按截断的文字计算
 * 8. xlsx 写入工作表插入的图片（源不写），位置、大小同预览；PDF 仍不画图片，见 {@link #writeImages}；芋道新增的 Word 导出同样写入，见 {@link #buildDocxWorkbook}
 *    为什么不对齐？预览能看到的图片导出后消失（上游跟进 UP-06）
 * 9. 查看设置选了纸张方向时，各工作表写入 A4 页面设置，PDF 按同一方向画，见 {@link #applyPageSetup}
 *    为什么不对齐？源导出没有页面设置，宽表无法按 A4 横向打印（上游跟进 UP-F03）；没选时同源
 * 10. 纯表格（没有公式、图片、图表、富文本）按行流式写出 xlsx（SXSSF，临时文件压缩），延迟生成的动态单元格逐行生成后即释放，
 *    见 {@link #writeXlsxStreaming}；单元格的值、格式、样式、合并、边框、列宽行高的写法与 {@link #toXlsxBytes} 相同。
 *    其他模板在内存里建工作簿时，延迟生成的动态单元格同样建到哪一行才生成，见 {@link #exportSheet}
 *    为什么不对齐？源用 XSSFWorkbook 在内存里建整个工作簿，十万行级别的导出内存溢出，并拖垮整个服务（上游 I9AKF7）
 * 11. 导出 xlsx 时，config.rowhidden 里的行写成隐藏行：有内容的行设为隐藏；没有内容的行（空白夹行、最后一个单元格之后的行）只建一个空的隐藏行，
 *    流式与非流式写出相同，见 {@link #setHiddenRows}；不隐藏的空白行不建。预览重算公式、PDF 的工作簿不处理隐藏行，同原来
 *    为什么不对齐？源不处理隐藏行，预览里隐藏的行导出后显示出来
 * 12. PDF 的工作簿同样写入 config.rowhidden 的隐藏行（只到最后一行，之后的不建，否则 PDF 多画空白行），{@link AjXlsPdfWriter} 不画隐藏行，
 *    见 {@link #buildPdfWorkbook}
 *    为什么不对齐？Excel 报表按条件隐藏的行（AjExcelSheetExpander 的差异 11）预览、xlsx 里隐藏，PDF 里不应出现（上游跟进 UP-F05）
 * 13. 没有设置换行方式（tb）、文字里带换行（\r\n、\n、\r）的单元格开启自动换行，值原样写入；tb 明确为 0、1 时仍不换行；行高仍按 config.rowlen
 *    为什么不对齐？源不开换行，Excel 里多行文字挤在一行显示，与预览（见 AjExcelPreviewUtil）、PDF 按换行分行不一致（上游 ICC9BM、ICCAAJ）
 * 14. xlsx 写入工作表插入的图表（折线、柱状、条形、面积、饼图），数据引用展开后的数据区域，见 AjExcelChartUtil#writeCharts
 *    为什么不对齐？源不写图表，预览里有的图表导出后消失（上游 IB74GZ）
 *
 * @author 芋道源码
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AjXlsExportUtil {

    /**
     * xlsx 的最大行下标（从 0 开始），超出的单元格忽略
     */
    private static final int MAX_ROW_INDEX = 1_048_575;
    /**
     * xlsx 的最大列下标（从 0 开始），超出的单元格忽略
     */
    private static final int MAX_COLUMN_INDEX = 16_383;
    /**
     * POI 列宽上限：255 个字符
     */
    private static final int MAX_COLUMN_WIDTH = 255 * 256;
    /**
     * Excel 工作表名称的长度上限
     */
    private static final int MAX_SHEET_NAME_LENGTH = 31;
    /**
     * 预览（Luckysheet）的默认列宽、行高，单位：像素；工作表没有 defaultColWidth、defaultRowHeight 时使用，换算图片位置用
     */
    private static final int PREVIEW_DEFAULT_COLUMN_WIDTH = 73;
    /**
     * 预览的默认行高，单位：像素，用法同 {@link #PREVIEW_DEFAULT_COLUMN_WIDTH}
     */
    private static final int PREVIEW_DEFAULT_ROW_HEIGHT = 19;
    /**
     * 画 PDF 时单元格没有指定字号的默认字号；同 AJ-Report PDF 导出的 new Font(baseFont, 10)
     */
    private static final short PDF_IMPLICIT_FONT_SIZE = 10;
    /**
     * 公式无法计算时（POI 不支持的函数、循环引用等）统一的结果：预览、xlsx 缓存值、PDF 都显示 #VALUE!
     */
    public static final FormulaError FORMULA_FAILED_ERROR = FormulaError.VALUE;

    /**
     * 字体 ff 的编号与名称
     */
    private static final Map<Integer, String> FONT_NAMES = new HashMap<>();
    /**
     * 内置数字格式，下标即 POI 的内置格式编号，同源 ConstantUtil
     */
    private static final Map<String, Integer> NUMBER_FORMAT_MAP = new HashMap<>();

    static {
        String[] names = {"微软雅黑", "宋体", "黑体", "楷体", "仿宋", "新宋体", "华文新魏", "华文行楷", "华文隶书",
                "Arial", "Times New Roman", "Tahoma", "Verdana"};
        for (int i = 0; i < names.length; i++) {
            FONT_NAMES.put(i, names[i]);
        }
        String[] formats = {
                "General", "0", "0.00", "#,##0", "#,##0.00", "$#,##0;($#,##0)", "$#,##0;[Red]($#,##0)", "$#,##0.00;($#,##0.00)", "$#,##0.00;[Red]($#,##0.00)",
                "0%", "0.00%", "0.00E+00", "# ?/?", "# ??/??", "m/d/yyyy", "d-mmm-yy", "d-mmm", "mmm-yy",
                "h:mm AM/PM", "h:mm:ss AM/PM", "h:mm", "h:mm:ss", "m/d/yyyy h:mm",
                "", "", "", "", "", "", "", "", "", "", "", "", "", "",
                "#,##0;(#,##0)", "#,##0;[Red](#,##0)", "#,##0.00;(#,##0.00)", "#,##0.00;[Red](#,##0.00)", "_ * #,##0_ ;_ * (#,##0)_ ;_ * \"-\"_ ;_ @_",
                "_ $* #,##0_ ;_ $* (#,##0)_ ;_ $* \"-\"_ ;_ @_", "_ * #,##0.00_ ;_ * (#,##0.00)_ ;_ * \"-\"??_ ;_ @_", "_ $* #,##0.00_ ;_ $* (#,##0.00)_ ;_ $* \"-\"??_ ;_ @_",
                "mm:ss", "[h]:mm:ss", "mm:ss.0", "##0.0E+00", "@"};
        for (int i = 0; i < formats.length; i++) {
            if (!formats[i].isEmpty()) {
                NUMBER_FORMAT_MAP.put(formats[i].toLowerCase(), i);
            }
        }
    }

    /**
     * 把工作簿 JSON 写成 xlsx 字节
     *
     * @param sheets 工作表数组
     * @return xlsx 内容
     */
    public static byte[] toXlsxBytes(List<JSONObject> sheets) throws IOException {
        return toXlsxBytes(sheets, null);
    }

    /**
     * 把工作簿 JSON 写成 xlsx 字节
     *
     * @param sheets      工作表数组
     * @param imageReader 读取图片地址（不是 data: 嵌入的图片）的内容，读不到返回 null；为 null 时只写嵌入的图片，见 {@link #writeImages}
     * @return xlsx 内容
     */
    public static byte[] toXlsxBytes(List<JSONObject> sheets, Function<String, byte[]> imageReader) throws IOException {
        try (XSSFWorkbook workbook = buildWorkbook(sheets);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // 1. 按展开后的数据重算公式的缓存值
            evaluateFormulas(workbook);
            // 2. 写入插入的图片、图表：只有 xlsx 需要，预览重算公式、PDF 不建图片、图表
            writeImages(workbook, sheets, imageReader);
            // 3. 隐藏行：只有 xlsx 需要，放在最后，不影响上面按行计算的内容，见类注释的差异 11
            if (sheets != null) {
                for (int i = 0; i < sheets.size() && i < workbook.getNumberOfSheets(); i++) {
                    setHiddenRows(workbook.getSheetAt(i), hiddenRows(sheets.get(i)));
                }
            }
            // 4. 图表，见类注释的差异 14
            AjExcelChartUtil.writeCharts(workbook, sheets);
            // 5. 写出 xlsx
            workbook.write(out);
            return out.toByteArray();
        }
    }

    // ========== 流式写出 ==========

    /**
     * 流式写出时，每写这么多行刷一次到临时文件
     */
    private static final int STREAM_FLUSH_ROWS = 1000;

    /**
     * 工作簿模板能否流式写出 xlsx，见类注释的差异 10：没有公式（f）、富文本（ct.s）、插入的图片、图表。
     * 有这些内容的仍走 {@link #toXlsxBytes} 在内存里建整本工作簿，流式写出（已刷盘的行读不回来）做不到：
     * 1. 公式：缓存值要按整本工作簿重算，引用可指向任意行、其他工作表，见 {@link #evaluateFormulas}
     * 2. 富文本：流式写出关闭了共享字符串表，内联字符串只能写纯文本，各段的字体会丢失
     * 3. 图片：锚点按各行的行高换算位置，见 {@link #writeImages}
     * 4. 图表：数据取写好的（公式计算后的）单元格，见 AjExcelChartUtil#writeCharts
     * 判断口径与上面各处写出时相同或更宽，有这些内容的模板不会误走流式写出
     *
     * @param sheets 展开前的工作表数组
     */
    public static boolean isStreamable(List<JSONObject> sheets) {
        if (sheets == null) {
            return false;
        }
        for (JSONObject sheetObj : sheets) {
            if (sheetObj == null) {
                continue;
            }
            // 1. 工作表上插入的图片、图表
            JSONObject images = toJson(sheetObj.get(KEY_IMAGES));
            Object chart = sheetObj.get("chart");
            if (CollUtil.isNotEmpty(images) || (chart instanceof Collection && !((Collection<?>) chart).isEmpty())) {
                return false;
            }
            // 2. 逐个单元格：公式、富文本
            Object cellData = sheetObj.get(KEY_CELL_DATA);
            if (!(cellData instanceof List)) {
                continue;
            }
            for (Object item : (List<?>) cellData) {
                JSONObject cellObj = toJson(item);
                JSONObject v = cellObj == null ? null : toJson(cellObj.get(KEY_VALUE));
                if (v == null) {
                    continue;
                }
                JSONObject ct = toJson(v.get(KEY_CELL_TYPE));
                Object inline = ct == null ? null : ct.get(KEY_INLINE_STRINGS);
                if (StrUtil.isNotEmpty(getString(v, "f")) || (inline instanceof Collection && !((Collection<?>) inline).isEmpty())) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * 流式写出 xlsx（见类注释的差异 10），只用于 {@link #isStreamable} 的工作簿：
     * 1. 按行号从小到大逐行建行、写单元格；celldata 里延迟生成的 {@link AjExcelSheetExpander.DeferredCells} 写到哪一行才生成那一行的单元格，
     *    同一位置有多个单元格时按 celldata 的顺序后写的覆盖先写的，同 {@link #toXlsxBytes}
     * 2. 边框（config.borderInfo）的位置是模板里的位置：各条边框按涉及的行范围排队，写到哪一行才把覆盖这一行的边框
     *    （按 borderInfo 的顺序）叠加到这一行的单元格上（只有边框的位置建行、建单元格），随即落样式；不预先建出整个边框范围的单元格，
     *    每 {@link #STREAM_FLUSH_ROWS} 行刷到临时文件。结果同 {@link #toXlsxBytes} 整表叠加边框
     * 3. 行高随建行设置（只设置有内容的行，同 {@link #toXlsxBytes}）；config.rowhidden 里的行（含没有内容、在最后一个单元格之后的行）写成隐藏行，
     *    见类注释的差异 11；列宽、页面设置、工作表名称与显示状态同 {@link #toXlsxBytes}
     *
     * @param sheets 展开后的工作表数组
     * @param out    输出流，调用方负责关闭
     */
    public static void writeXlsxStreaming(List<JSONObject> sheets, OutputStream out) throws IOException {
        // 共享字符串表关闭（字符串内联写入），临时文件压缩
        SXSSFWorkbook workbook = new SXSSFWorkbook(null, -1, true, false);
        try {
            Context ctx = new Context(workbook.getXSSFWorkbook());
            ctx.implicitHorizontal = HorizontalAlignment.LEFT;
            if (sheets != null) {
                for (JSONObject sheet : sheets) {
                    exportSheetStreaming(ctx, workbook, sheet);
                }
            }
            if (workbook.getNumberOfSheets() == 0) {
                workbook.createSheet();
            }
            workbook.setForceFormulaRecalculation(true);
            Boolean landscape = getLandscape(sheets);
            if (landscape != null) {
                for (Sheet sheet : workbook) {
                    applyPageSetup(sheet, landscape);
                }
            }
            workbook.write(out);
        } finally {
            workbook.close(); // 同时删除临时文件
        }
    }

    /**
     * 流式写一个工作表，见 {@link #writeXlsxStreaming}
     */
    private static void exportSheetStreaming(Context ctx, SXSSFWorkbook wb, JSONObject sheetObj) throws IOException {
        // 1. 创建工作表：同 exportSheet
        int sheetIndex = wb.getNumberOfSheets();
        SXSSFSheet sheet = wb.createSheet(uniqueSheetName(wb, sheetObj.get("name"), sheetIndex));
        if (sheetObj.get("hide") != null && FLAG_TRUE.equals(sheetObj.get("hide").toString())) {
            wb.setSheetHidden(sheetIndex, true);
        }
        if (sheetObj.get("status") != null && FLAG_TRUE.equals(sheetObj.get("status").toString())) {
            sheet.setSelected(true);
        }
        JSONObject config = sheetObj.get(KEY_CONFIG) instanceof Map ? sheetObj.getJSONObject(KEY_CONFIG) : null;
        JSONArray borderInfo = config != null && config.get("borderInfo") instanceof List
                ? new JSONArray((List<Object>) config.get("borderInfo")) : null;
        Map<Integer, Integer> rowHeights = rowHeights(config);
        TreeSet<Integer> hiddenRows = hiddenRows(sheetObj);

        // 2. 单元格按行分组：普通单元格按行号登记（带 celldata 里的序号），延迟生成的按起始行排队
        TreeMap<Integer, List<Object[]>> staticRows = new TreeMap<>();
        List<Object[]> deferredList = new ArrayList<>();
        int maxRow = -1;
        if (sheetObj.get(KEY_CELL_DATA) instanceof List) {
            List<?> cellData = (List<?>) sheetObj.get(KEY_CELL_DATA);
            for (int i = 0; i < cellData.size(); i++) {
                Object item = cellData.get(i);
                if (item instanceof AjExcelSheetExpander.DeferredCells) {
                    AjExcelSheetExpander.DeferredCells deferred = (AjExcelSheetExpander.DeferredCells) item;
                    if (deferred.getStartRow() >= 0 && deferred.getStartRow() <= MAX_ROW_INDEX) {
                        deferredList.add(new Object[]{i, deferred});
                        maxRow = Math.max(maxRow, Math.min(deferred.getLastRow(), MAX_ROW_INDEX));
                    }
                    continue;
                }
                JSONObject cellObj = toJson(item);
                Integer r = cellObj == null ? null : toInt(cellObj.get(KEY_ROW));
                if (r != null && r >= 0 && r <= MAX_ROW_INDEX) {
                    staticRows.computeIfAbsent(r, k -> new ArrayList<>()).add(new Object[]{i, cellObj});
                    maxRow = Math.max(maxRow, r);
                }
            }
        }
        deferredList.sort(Comparator.comparingInt(o -> ((AjExcelSheetExpander.DeferredCells) o[1]).getStartRow()));
        // 边框按起始行排队；边框涉及的行在最后一个单元格之后时，同样写到那一行
        List<BorderRows> borderQueue = borderRows(borderInfo);
        for (BorderRows border : borderQueue) {
            maxRow = Math.max(maxRow, border.lastRow);
        }
        // 隐藏行在最后一个单元格、边框之后时，同样写到那一行，见类注释的差异 11
        if (!hiddenRows.isEmpty()) {
            maxRow = Math.max(maxRow, hiddenRows.last());
        }

        // 3. 逐行写：取本行的普通单元格与覆盖本行的延迟单元格，按 celldata 的顺序写；再叠加覆盖本行的边框
        Map<Long, Slot> rowSlots = new HashMap<>();
        List<Object[]> active = new ArrayList<>();
        List<BorderRows> activeBorders = new ArrayList<>();
        int nextDeferred = 0;
        int nextBorder = 0;
        for (int r = 0; r <= maxRow; r++) {
            // 3.1 本行开始的延迟单元格、边框加入，已结束的移出；边框保持 borderInfo 的顺序
            while (nextDeferred < deferredList.size()
                    && ((AjExcelSheetExpander.DeferredCells) deferredList.get(nextDeferred)[1]).getStartRow() <= r) {
                active.add(deferredList.get(nextDeferred++));
            }
            final int rowNum = r;
            active.removeIf(o -> ((AjExcelSheetExpander.DeferredCells) o[1]).getLastRow() < rowNum);
            if (nextBorder < borderQueue.size() && borderQueue.get(nextBorder).firstRow <= r) {
                while (nextBorder < borderQueue.size() && borderQueue.get(nextBorder).firstRow <= r) {
                    activeBorders.add(borderQueue.get(nextBorder++));
                }
                activeBorders.sort(Comparator.comparingInt(o -> o.order));
            }
            activeBorders.removeIf(o -> o.lastRow < rowNum);
            List<Object[]> statics = staticRows.remove(r);
            boolean hidden = hiddenRows.contains(r);
            if (statics == null && active.isEmpty() && activeBorders.isEmpty() && !hidden) {
                continue;
            }
            // 3.2 建行、写单元格
            if (statics != null || !active.isEmpty()) {
                List<Object[]> sources = new ArrayList<>(active.size() + (statics == null ? 0 : statics.size()));
                if (statics != null) {
                    sources.addAll(statics);
                }
                sources.addAll(active);
                if (sources.size() > 1) {
                    sources.sort(Comparator.comparingInt(o -> (Integer) o[0]));
                }
                Row row = sheet.getRow(r) != null ? sheet.getRow(r) : sheet.createRow(r);
                for (Object[] source : sources) {
                    JSONObject cellObj = source[1] instanceof AjExcelSheetExpander.DeferredCells
                            ? ((AjExcelSheetExpander.DeferredCells) source[1]).cell(r - ((AjExcelSheetExpander.DeferredCells) source[1]).getStartRow())
                            : (JSONObject) source[1];
                    createCell(ctx, sheet, row, cellObj, rowSlots);
                }
            }
            // 3.3 叠加覆盖本行的边框（只有边框的位置会建行、建单元格），行高随建行设置，落样式；定期刷盘
            for (BorderRows border : activeBorders) {
                applyBorder(sheet, border.info, rowSlots, r);
            }
            // 3.4 行高只设置有内容的行；隐藏行没有内容时只建一个空的隐藏行，同 toXlsxBytes 的 setHiddenRows
            Row written = sheet.getRow(r);
            setRowHeight(written, rowHeights.get(r));
            if (hidden) {
                (written != null ? written : sheet.createRow(r)).setZeroHeight(true);
            }
            for (Slot slot : rowSlots.values()) {
                slot.cell.setCellStyle(ctx.getStyle(slot.spec));
            }
            rowSlots.clear();
            if (r % STREAM_FLUSH_ROWS == 0) {
                sheet.flushRows(0);
            }
        }
        // 4. 列宽
        if (config != null) {
            setColumnWidths(config, sheet);
        }
    }

    /**
     * 流式写出用：各条边框信息涉及的行范围（只认 cell 的 row_index 与 range 第一个范围的起止行，截到 xlsx 的行范围），按起始行排序；
     * 不合法（range 的首尾行、首尾列取不出整数等，同 {@link #applyRangeBorder} 的取值）、不涉及任何行的边框信息在入队前跳过，
     * 只记一次日志（同 {@link #applyBorders}）
     */
    private static List<BorderRows> borderRows(JSONArray borderInfo) {
        List<BorderRows> rows = new ArrayList<>();
        if (borderInfo == null) {
            return rows;
        }
        for (int i = 0; i < borderInfo.size(); i++) {
            JSONObject info = toJson(borderInfo.get(i));
            if (info == null) {
                continue;
            }
            try {
                int first;
                int last;
                String rangeType = String.valueOf(info.get("rangeType"));
                if ("cell".equals(rangeType)) {
                    JSONObject value = info.getJSONObject("value");
                    Integer rowIndex = value == null ? null : getInt(value, "row_index");
                    if (rowIndex == null) {
                        continue;
                    }
                    first = rowIndex;
                    last = rowIndex;
                } else if ("range".equals(rangeType)) {
                    JSONArray ranges = info.getJSONArray("range");
                    if (info.getString("borderType") == null || CollUtil.isEmpty(ranges)) {
                        continue;
                    }
                    JSONArray rowList = toJson(ranges.get(0)).getJSONArray("row");
                    first = rowList.getIntValue(0);
                    last = rowList.getIntValue(rowList.size() - 1);
                    // 首尾列同 applyRangeBorder 先取一次：不合法时在这里跳过、只记一次日志，不在逐行叠加时每行记一次
                    JSONArray columnList = toJson(ranges.get(0)).getJSONArray("column");
                    columnList.getIntValue(0);
                    columnList.getIntValue(columnList.size() - 1);
                } else {
                    continue;
                }
                first = Math.max(first, 0);
                last = Math.min(last, MAX_ROW_INDEX);
                if (first <= last) {
                    rows.add(new BorderRows(i, info, first, last));
                }
            } catch (RuntimeException ex) { // 边框信息不合法，跳过
                log.warn("[borderRows][边框信息({}) 不合法，已忽略，原因({})]", info, ex.getMessage());
            }
        }
        rows.sort(Comparator.comparingInt(o -> o.firstRow));
        return rows;
    }

    /**
     * 一条边框信息涉及的行范围，见 {@link #borderRows}
     *
     * @author 芋道源码
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class BorderRows {

        /**
         * 在 borderInfo 里的顺序，同一单元格按它依次叠加
         */
        private final int order;
        /**
         * 边框信息：borderInfo 里的一条
         */
        private final JSONObject info;
        /**
         * 涉及的第一行，已截到 xlsx 的行范围
         */
        private final int firstRow;
        /**
         * 涉及的最后一行，已截到 xlsx 的行范围
         */
        private final int lastRow;

    }

    /**
     * 按展开后的数据计算所有公式并写入缓存值，这样不重新计算的读取方（预览、openpyxl、WPS/Quick Look 等）也能看到正确结果；
     * Excel 打开时仍会强制重算。预览、xlsx、PDF 都经这里计算，跨工作表的引用在同一个工作簿内计算。
     * 单个公式无法计算（不支持的函数、循环引用等）只记日志，缓存值写为 {@link #FORMULA_FAILED_ERROR}，不影响导出
     */
    static void evaluateFormulas(Workbook workbook) {
        // 逐个工作表、逐个公式单元格计算；单个失败不中断
        FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
        for (Sheet sheet : workbook) {
            for (Row row : sheet) {
                for (Cell cell : row) {
                    if (cell.getCellType() != CellType.FORMULA) {
                        continue;
                    }
                    try {
                        evaluator.evaluateFormulaCell(cell);
                        // 循环引用、未实现函数是 POI 内部的错误值，不是 Excel 的错误值，按无法计算处理
                        if (cell.getCachedFormulaResultType() == CellType.ERROR
                                && (cell.getErrorCellValue() == FormulaError.CIRCULAR_REF.getCode()
                                || cell.getErrorCellValue() == FormulaError.FUNCTION_NOT_IMPLEMENTED.getCode())) {
                            cell.setCellErrorValue(FORMULA_FAILED_ERROR.getCode());
                        }
                    } catch (RuntimeException ex) {
                        log.warn("[evaluateFormulas][工作表({}) 单元格({}) 公式计算失败，显示为({})，原因({})]",
                                sheet.getSheetName(), cell.getAddress(), FORMULA_FAILED_ERROR.getString(), ex.getMessage());
                        cell.setCellErrorValue(FORMULA_FAILED_ERROR.getCode());
                    }
                }
            }
        }
    }

    /**
     * 显示公式结果的格式化器：只读 {@link #evaluateFormulas} 写入的缓存值，不再计算；预览与 PDF 共用，显示文本一致
     */
    static DataFormatter newFormulaResultFormatter() {
        DataFormatter formatter = new DataFormatter(Locale.CHINA);
        formatter.setUseCachedValuesForFormulaCells(true);
        return formatter;
    }

    /**
     * 预览用：与 xlsx、PDF 走同一条 POI 计算路径重算公式，把结果写回单元格的 v.v（值）、v.m（显示文本），替换设计器保存的旧结果；
     * 公式 f、值格式 ct.fa 保留。没有公式的工作簿不重算
     *
     * @param sheets 已展开数据集的工作表数组，就地修改
     */
    public static void recalculateFormulas(List<JSONObject> sheets) {
        // 1. 没有公式时不建工作簿
        if (!hasFormula(sheets)) {
            return;
        }
        // 2. 建工作簿并计算；第 i 个工作表 JSON 对应工作簿的第 i 个工作表，单元格按 r、c 对应
        //    只为公式单元格设置样式（写回的显示文本按它的值格式），其他单元格只写值、不叠加边框：计算只用到值，
        //    大表预览时不再为每个单元格留着样式规格（上游 I9AKF7）
        XSSFWorkbook workbook = buildWorkbook(sheets, HorizontalAlignment.LEFT, null, true);
        try {
            evaluateFormulas(workbook);
            DataFormatter formatter = newFormulaResultFormatter();
            for (int i = 0; i < sheets.size(); i++) {
                Sheet sheet = workbook.getSheetAt(i);
                Object cellData = sheets.get(i).get(KEY_CELL_DATA);
                if (!(cellData instanceof List)) {
                    continue;
                }
                for (Object item : (List<?>) cellData) {
                    JSONObject cellObj = toJson(item);
                    JSONObject v = cellObj == null ? null : toJson(cellObj.get(KEY_VALUE));
                    Integer r = cellObj == null ? null : toInt(cellObj.get(KEY_ROW));
                    Integer c = cellObj == null ? null : toInt(cellObj.get(KEY_COLUMN));
                    if (v == null || StrUtil.isEmpty(getString(v, "f")) || r == null || c == null
                            || r < 0 || r > MAX_ROW_INDEX || c < 0 || c > MAX_COLUMN_INDEX) {
                        continue;
                    }
                    Row row = sheet.getRow(r);
                    Cell cell = row == null ? null : row.getCell(c);
                    // 公式单元格写回计算结果；无法解析的公式在建工作簿时已写成错误值，同样写回
                    if (cell != null && (cell.getCellType() == CellType.FORMULA || cell.getCellType() == CellType.ERROR)) {
                        writeFormulaResult(v, cell, formatter);
                    }
                }
            }
        } finally {
            IOUtils.closeQuietly(workbook);
        }
    }

    private static boolean hasFormula(List<JSONObject> sheets) {
        if (sheets == null) {
            return false;
        }
        for (JSONObject sheetObj : sheets) {
            Object cellData = sheetObj == null ? null : sheetObj.get(KEY_CELL_DATA);
            if (!(cellData instanceof List)) {
                continue;
            }
            for (Object item : (List<?>) cellData) {
                JSONObject cellObj = toJson(item);
                JSONObject v = cellObj == null ? null : toJson(cellObj.get(KEY_VALUE));
                if (v != null && StrUtil.isNotEmpty(getString(v, "f"))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 错误文本对应的错误值；不是错误文本时返回 #VALUE!
     */
    private static FormulaError toFormulaError(Object value) {
        try {
            return FormulaError.forString(value.toString().trim());
        } catch (IllegalArgumentException ex) {
            return FormulaError.VALUE;
        }
    }

    /**
     * 把公式单元格的缓存结果写回 Luckysheet 的值对象：v 为原始值（数字、日期序列号、布尔、文本、错误值），m 为按值格式显示的文本；
     * 值类型 ct.t 只在结果与错误值之间变化时修正
     *
     * @param cell 公式单元格，或无法解析的公式写成的错误值单元格
     */
    private static void writeFormulaResult(JSONObject v, Cell cell, DataFormatter formatter) {
        String text = formatter.formatCellValue(cell);
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        if (type == CellType.NUMERIC) {
            v.put(KEY_VALUE, cell.getNumericCellValue());
        } else if (type == CellType.BOOLEAN) {
            v.put(KEY_VALUE, cell.getBooleanCellValue());
        } else {
            v.put(KEY_VALUE, text);
        }
        v.put("m", text);
        JSONObject ct = toJson(v.get("ct"));
        if (ct == null) {
            return;
        }
        if (type == CellType.ERROR) {
            ct.put("t", "e");
        } else if ("e".equals(getString(ct, "t"))) {
            ct.put("t", type == CellType.NUMERIC ? (DateUtil.isCellDateFormatted(cell) ? "d" : "n")
                    : type == CellType.BOOLEAN ? "b" : "s");
        }
    }

    /**
     * 构建工作簿；调用方负责关闭
     */
    public static XSSFWorkbook buildWorkbook(List<JSONObject> sheets) {
        return buildWorkbook(sheets, HorizontalAlignment.LEFT, null, false);
    }

    /**
     * 构建给 {@link AjXlsPdfWriter} 画 PDF 的工作簿；调用方负责关闭
     *
     * 与导出 xlsx 的区别只在单元格没有指定的样式：没有 ht 时水平对齐为 GENERAL，由 PDF 写出按 AJ-Report 的 PDF 行为居中；
     * 没有 fs 时字号 10（AJ-Report 的 PDF 导出默认 new Font(baseFont, 10)，xlsx 用 POI 默认字号）
     */
    public static XSSFWorkbook buildPdfWorkbook(List<JSONObject> sheets) {
        return buildPdfWorkbook(sheets, null, false);
    }

    /**
     * 构建给 {@link AjXlsDocxWriter} 写 Word 的工作簿；调用方负责关闭
     *
     * 同 {@link #buildPdfWorkbook}（没有指定的对齐、字号与隐藏行的处理相同），另写入插入的图片（同 xlsx，见 {@link #writeImages}），图表不写
     *
     * @param imageReader 读取图片地址的内容，同 {@link #toXlsxBytes(List, Function)}
     */
    public static XSSFWorkbook buildDocxWorkbook(List<JSONObject> sheets, Function<String, byte[]> imageReader) {
        return buildPdfWorkbook(sheets, imageReader, true);
    }

    /**
     * 构建 PDF、Word 共用的工作簿：对齐、字号按 PDF 的规则，不写图表，隐藏行只设到最后一行
     *
     * @param withImages 是否写入图片：Word 需要，PDF 不需要
     */
    private static XSSFWorkbook buildPdfWorkbook(List<JSONObject> sheets, Function<String, byte[]> imageReader, boolean withImages) {
        XSSFWorkbook workbook = buildWorkbook(sheets, HorizontalAlignment.GENERAL, PDF_IMPLICIT_FONT_SIZE, false);
        // 图片：只有 Word 需要，在隐藏行之前写，同 toXlsxBytes
        if (withImages) {
            writeImages(workbook, sheets, imageReader);
        }
        // 隐藏行：PDF 不画，见类注释的差异 12；只到最后一行（之后的空白隐藏行不建，PDF 按最后一行排版，建出来会多画空白行）；放在最后，同 toXlsxBytes
        if (sheets != null) {
            for (int i = 0; i < sheets.size() && i < workbook.getNumberOfSheets(); i++) {
                Sheet sheet = workbook.getSheetAt(i);
                setHiddenRows(sheet, new TreeSet<>(hiddenRows(sheets.get(i)).headSet(sheet.getLastRowNum(), true)));
            }
        }
        return workbook;
    }

    /**
     * 构建工作簿；调用方负责关闭
     *
     * @param implicitHorizontal 单元格没有指定水平对齐（ht）时使用的对齐方式
     * @param implicitFontSize   单元格没有指定字号（fs）时使用的字号；为空时用 POI 默认字号
     * @param formulaStylesOnly  是否只为公式单元格设置样式，见 {@link Context#formulaStylesOnly}
     */
    private static XSSFWorkbook buildWorkbook(List<JSONObject> sheets, HorizontalAlignment implicitHorizontal,
                                              Short implicitFontSize, boolean formulaStylesOnly) {
        // 1. 逐个写入工作表，样式、字体在整个工作簿内去重
        XSSFWorkbook workbook = new XSSFWorkbook();
        Context ctx = new Context(workbook);
        ctx.implicitHorizontal = implicitHorizontal;
        ctx.implicitFontSize = implicitFontSize;
        ctx.formulaStylesOnly = formulaStylesOnly;
        if (sheets != null) {
            for (JSONObject sheet : sheets) {
                exportSheet(ctx, sheet);
            }
        }
        // 2. Excel 要求至少有一个工作表；打开时强制重算公式
        if (workbook.getNumberOfSheets() == 0) {
            workbook.createSheet();
        }
        workbook.setForceFormulaRecalculation(true);
        // 3. 页面设置：查看设置选了纸张方向时才写，见 applyPageSetup
        Boolean landscape = getLandscape(sheets);
        if (landscape != null) {
            for (Sheet sheet : workbook) {
                applyPageSetup(sheet, landscape);
            }
        }
        return workbook;
    }

    /**
     * 查看设置，见 {@link AjExcelSheetConstants#KEY_VIEW_CONFIG}：取第一个带它的工作表上的
     *
     * @return 查看设置；没有时返回 null
     */
    public static JSONObject getViewConfig(List<JSONObject> sheets) {
        if (sheets == null) {
            return null;
        }
        for (JSONObject sheet : sheets) {
            JSONObject config = sheet == null ? null : toJson(sheet.get(KEY_VIEW_CONFIG));
            if (config != null) {
                return config;
            }
        }
        return null;
    }

    /**
     * @return 查看设置里的纸张方向是否横向；没有设置（或不是 portrait、landscape）时返回 null
     */
    private static Boolean getLandscape(List<JSONObject> sheets) {
        JSONObject viewConfig = getViewConfig(sheets);
        String orientation = viewConfig == null ? null : getString(viewConfig, "pageOrientation");
        return "landscape".equals(orientation) ? Boolean.TRUE : "portrait".equals(orientation) ? Boolean.FALSE : null;
    }

    /**
     * 页面设置（上游跟进 UP-F03）：A4、指定的纸张方向，宽度缩放到一页、高度按内容自动分页，同 PDF 导出占满页宽的版面。
     * 只在查看设置选了纸张方向时调用；没选时不写页面设置，打印按 Excel 的默认值，同源
     */
    private static void applyPageSetup(Sheet sheet, boolean landscape) {
        PrintSetup printSetup = sheet.getPrintSetup();
        printSetup.setPaperSize(PrintSetup.A4_PAPERSIZE);
        printSetup.setLandscape(landscape);
        sheet.setFitToPage(true);
        printSetup.setFitWidth((short) 1);
        printSetup.setFitHeight((short) 0);
    }

    // ========== 工作表 ==========

    /**
     * 写一个工作表：名称与显示状态、单元格（值、格式、样式、合并）、边框、列宽行高
     */
    private static void exportSheet(Context ctx, JSONObject sheetObj) {
        // 1. 创建工作表：名称去重、修正非法字符；hide 为 1 隐藏，status 为 1 是当前选中的工作表
        XSSFWorkbook wb = ctx.wb;
        int sheetIndex = wb.getNumberOfSheets();
        Sheet sheet = wb.createSheet(uniqueSheetName(wb, sheetObj.get("name"), sheetIndex));
        if (sheetObj.get("hide") != null && FLAG_TRUE.equals(sheetObj.get("hide").toString())) {
            wb.setSheetHidden(sheetIndex, true);
        }
        if (sheetObj.get("status") != null && FLAG_TRUE.equals(sheetObj.get("status").toString())) {
            sheet.setSelected(true);
        }

        // 2. 单元格：按行分组后逐行创建，样式规格先记在 slots 里
        Map<Long, Slot> slots = new HashMap<>();
        if (sheetObj.get(KEY_CELL_DATA) instanceof List) {
            // 按行分组，行号升序，同一行内保持 celldata 的顺序（同一位置后写的覆盖先写的）；
            // 延迟生成的单元格（见 AjExcelSheetExpander 的差异 10）登记到覆盖的每一行，写到那一行才生成、写完即释放，
            // 不必在内存里同时留着整份展开后的 JSON 与工作簿，结果同原位展开（AjExcelSheetExpander#materialize）后再写（上游 I9AKF7）
            Map<Integer, List<Object>> rowMap = new TreeMap<>();
            for (Object item : (List<?>) sheetObj.get(KEY_CELL_DATA)) {
                if (item instanceof AjExcelSheetExpander.DeferredCells) {
                    AjExcelSheetExpander.DeferredCells deferred = (AjExcelSheetExpander.DeferredCells) item;
                    for (int r = Math.max(deferred.getStartRow(), 0); r <= Math.min(deferred.getLastRow(), MAX_ROW_INDEX); r++) {
                        rowMap.computeIfAbsent(r, k -> new ArrayList<>()).add(deferred);
                    }
                    continue;
                }
                JSONObject cellObj = toJson(item);
                Integer r = cellObj == null ? null : toInt(cellObj.get(KEY_ROW));
                if (r != null && r >= 0 && r <= MAX_ROW_INDEX) {
                    rowMap.computeIfAbsent(r, k -> new ArrayList<>()).add(cellObj);
                }
            }
            for (Map.Entry<Integer, List<Object>> entry : rowMap.entrySet()) {
                Row row = sheet.createRow(entry.getKey());
                for (Object item : entry.getValue()) {
                    JSONObject cellObj = item instanceof AjExcelSheetExpander.DeferredCells
                            ? ((AjExcelSheetExpander.DeferredCells) item).cell(entry.getKey() - ((AjExcelSheetExpander.DeferredCells) item).getStartRow())
                            : (JSONObject) item;
                    createCell(ctx, sheet, row, cellObj, slots);
                }
            }
        }
        // 3. 边框：叠加到各单元格自己的样式规格上
        JSONObject config = sheetObj.get(KEY_CONFIG) instanceof Map ? sheetObj.getJSONObject(KEY_CONFIG) : null;
        if (config != null && config.get("borderInfo") instanceof List && !ctx.formulaStylesOnly) {
            applyBorders(sheet, new JSONArray((List<Object>) config.get("borderInfo")), slots);
        }
        // 4. 样式在边框处理完之后统一落到单元格上，规格相同的共用一个 POI 样式
        for (Slot slot : slots.values()) {
            slot.cell.setCellStyle(ctx.getStyle(slot.spec));
        }
        // 5. 列宽、行高
        if (config != null) {
            setColumnAndRow(config, sheet);
        }
    }

    /**
     * 工作表 config.rowhidden（「行号 -> 0」）里隐藏的行号，升序；行号不合法、超出 xlsx 行范围的忽略
     */
    private static TreeSet<Integer> hiddenRows(JSONObject sheetObj) {
        // 1. 没有 config.rowhidden 时没有隐藏行
        TreeSet<Integer> rows = new TreeSet<>();
        JSONObject config = sheetObj != null && sheetObj.get(KEY_CONFIG) instanceof Map ? sheetObj.getJSONObject(KEY_CONFIG) : null;
        JSONObject rowHidden = config != null ? toJson(config.get(KEY_ROW_HIDDEN)) : null;
        if (rowHidden == null) {
            return rows;
        }
        // 2. 键是行号（值固定为 0，不看）；不是整数、负数、超出 xlsx 行范围的忽略
        for (String k : rowHidden.keySet()) {
            Integer rowIndex = toInt(k);
            if (rowIndex != null && rowIndex >= 0 && rowIndex <= MAX_ROW_INDEX) {
                rows.add(rowIndex);
            }
        }
        return rows;
    }

    /**
     * 隐藏行（见类注释的差异 11）：已有的行设为隐藏；没有的行建一个空的隐藏行（不设行高、不建单元格），同流式写出
     */
    private static void setHiddenRows(Sheet sheet, TreeSet<Integer> hiddenRows) {
        for (int rowIndex : hiddenRows) {
            Row row = sheet.getRow(rowIndex) != null ? sheet.getRow(rowIndex) : sheet.createRow(rowIndex);
            row.setZeroHeight(true);
        }
    }

    /**
     * 工作表名称：去掉 Excel 不允许的字符；为空时用 sheet{序号}；重名时追加 (1)、(2)，总长不超过 31
     */
    private static String uniqueSheetName(Workbook wb, Object rawName, int sheetIndex) {
        // 1. 修正非法字符，空名称用默认名
        String name = rawName == null ? "sheet" + sheetIndex : rawName.toString();
        name = WorkbookUtil.createSafeSheetName(name);
        if (name.trim().isEmpty()) {
            name = "sheet" + sheetIndex;
        }
        // 2. 与已有工作表重名时追加序号，截断前缀保证不超长
        String candidate = name;
        for (int i = 1; wb.getSheetIndex(candidate) >= 0; i++) {
            String suffix = "(" + i + ")";
            candidate = name.substring(0, Math.min(name.length(), MAX_SHEET_NAME_LENGTH - suffix.length())) + suffix;
        }
        return candidate;
    }

    // ========== 单元格 ==========

    /**
     * 创建单元格：写入值、值格式，并把字体、背景、对齐、旋转、换行记到样式规格；有公式时写公式
     */
    private static void createCell(Context ctx, Sheet sheet, Row row, JSONObject cellObj, Map<Long, Slot> slots) {
        // 1. 列号超界的单元格跳过
        Integer c = toInt(cellObj.get(KEY_COLUMN));
        if (c == null || c < 0 || c > MAX_COLUMN_INDEX) {
            return;
        }
        // 2. v 为空、字符串或其他简单值：直接写值，不带样式
        Cell cell = row.createCell(c);
        Object obj = cellObj.get(KEY_VALUE);
        if (obj == null) {
            return;
        }
        if (obj instanceof String) {
            // v 直接是字符串
            if (!((String) obj).isEmpty()) {
                cell.setCellValue((String) obj);
            }
            return;
        }
        if (!(obj instanceof Map)) {
            writeDefault(cell, obj);
            return;
        }
        // 3. v 是值对象：登记样式规格，再按各字段设置
        JSONObject v = toJson(obj);
        StyleSpec spec = new StyleSpec();
        if (!ctx.formulaStylesOnly || StrUtil.isNotEmpty(getString(v, "f"))) {
            slots.put(slotKey(row.getRowNum(), c), new Slot(cell, spec));
        }

        // mc 合并单元格
        if (v.containsKey(KEY_MERGE_CELL) && v.get(KEY_MERGE_CELL) instanceof Map) {
            JSONObject mc = v.getJSONObject(KEY_MERGE_CELL);
            if (mc.containsKey(KEY_ROW_SPAN) && mc.containsKey(KEY_COLUMN_SPAN)) {
                // 合并的第一个单元格
                if (mc.containsKey(KEY_ROW) && mc.containsKey(KEY_COLUMN)) {
                    addMergedRegion(sheet, getInt(mc, KEY_ROW), getInt(mc, KEY_COLUMN), getInt(mc, KEY_ROW_SPAN),
                            getInt(mc, KEY_COLUMN_SPAN));
                }
            } else {
                // 不是合并的第一个单元格
                return;
            }
        }
        // 值与值格式（ct）
        setValueAndFormat(ctx, cell, spec, v);
        // 字体
        setFont(spec, v);
        // bg 背景颜色
        if (v.containsKey("bg")) {
            int rgb = parseColor(getString(v, "bg"));
            if (rgb >= 0) {
                spec.bg = rgb;
            }
        }
        // vt 垂直对齐（0=居中，1=上，2=下），默认居中
        if (v.containsKey("vt")) {
            Integer vt = getInt(v, "vt");
            if (vt != null && vt >= 0 && vt <= 2) {
                spec.vertical = vt == 1 ? VerticalAlignment.TOP : vt == 2 ? VerticalAlignment.BOTTOM : VerticalAlignment.CENTER;
            }
        } else {
            spec.vertical = VerticalAlignment.CENTER;
        }
        // ht 水平对齐（0=居中，1=左对齐，2=右对齐），默认左对齐
        if (v.containsKey("ht")) {
            Integer ht = getInt(v, "ht");
            if (ht != null && ht >= 0 && ht <= 2) {
                spec.horizontal = ht == 0 ? HorizontalAlignment.CENTER : ht == 1 ? HorizontalAlignment.LEFT : HorizontalAlignment.RIGHT;
            }
        } else {
            spec.horizontal = ctx.implicitHorizontal;
        }
        // tr 文字旋转（0=0，1=45，2=-45，3=竖排文字，4=90，5=-90）
        if (v.containsKey("tr")) {
            Integer tr = getInt(v, "tr");
            if (tr != null) {
                spec.rotation = rotation(tr);
            }
        }
        // tb 文本换行：0 截断、1 溢出、2 自动换行；没有设置 tb、文字里带换行时自动换行，见类注释的差异 13
        if (v.containsKey("tb")) {
            Integer tb = getInt(v, "tb");
            if (tb != null) {
                spec.wrap = tb >= 2;
            }
        } else if (cell.getCellType() == CellType.STRING && AjExcelPreviewUtil.lineBreaks(cell.getStringCellValue()) > 0) {
            spec.wrap = true;
        }
        // f 公式
        String formula = getString(v, "f");
        if (formula != null && !formula.isEmpty()) {
            try {
                // 先清掉前面写入的值：设计器里存的公式结果是对着未展开的占位符算出来的（0、#VALUE!），
                // 不清的话 POI 会把它留作公式的缓存值；缓存值由 toXlsxBytes 展开数据后重新计算
                cell.setBlank();
                cell.setCellFormula(formula.startsWith("=") ? formula.substring(1) : formula);
            } catch (RuntimeException ex) {
                // POI 无法解析的公式：同无法计算的公式显示 FORMULA_FAILED_ERROR，不保留设计器存的旧结果（它是对着未展开的数据算的）
                log.warn("[createCell][公式({}) 无法解析，显示为({})，原因({})]", formula, FORMULA_FAILED_ERROR.getString(), ex.getMessage());
                cell.setCellErrorValue(FORMULA_FAILED_ERROR.getCode());
            }
        }
    }

    /**
     * 添加合并区域：单格、超界的区域跳过；与已有区域重叠时 POI 会报错，记日志后跳过
     */
    private static void addMergedRegion(Sheet sheet, Integer r, Integer c, Integer rs, Integer cs) {
        // 1. 校验区域：取值不全、只有一格、超出 Excel 行列上限都不合并
        if (r == null || c == null || rs == null || cs == null || rs < 1 || cs < 1 || (rs == 1 && cs == 1)) {
            return;
        }
        int lastRow = r + rs - 1;
        int lastCol = c + cs - 1;
        if (r < 0 || c < 0 || lastRow > MAX_ROW_INDEX || lastCol > MAX_COLUMN_INDEX) {
            return;
        }
        // 2. 添加
        try {
            sheet.addMergedRegion(new CellRangeAddress(r, lastRow, c, lastCol));
        } catch (RuntimeException ex) { // 与已有合并区域重叠
            log.warn("[addMergedRegion][合并区域 r({}) c({}) rs({}) cs({}) 无效，已忽略，原因({})]", r, c, rs, cs, ex.getMessage());
        }
    }

    /**
     * 设置单元格的值与值格式（ct.fa、ct.t）：t 取值 s 字符串、d 日期、b 逻辑、n 数值、u/g 常规、e 错误
     */
    private static void setValueAndFormat(Context ctx, Cell cell, StyleSpec spec, JSONObject v) {
        // 1. 没有值的富文本：写入 ct.s 各段拼成的完整文字，并自动换行，见类注释的差异 7
        List<JSONObject> runs = getInlineRuns(v);
        if (!runs.isEmpty()) {
            cell.setCellValue(buildRichText(ctx, v, runs));
            spec.wrap = true;
            return;
        }
        // 2. 没有值格式（ct.fa、ct.t）：按值本身的类型写入
        boolean hasValue = v.containsKey(KEY_VALUE);
        Object value = hasValue && v.get(KEY_VALUE) != null ? v.get(KEY_VALUE) : "";
        JSONObject ct = v.get("ct") instanceof Map ? v.getJSONObject("ct") : null;
        String fa = ct == null ? null : getString(ct, "fa");
        String t = ct == null ? null : getString(ct, "t");
        if (fa == null || t == null) {
            if (hasValue) {
                writeDefault(cell, value);
            }
            return;
        }
        // 3. 按值类型 t 写入值，格式 fa 是内置格式时用内置编号，否则作为自定义格式
        Integer builtin = NUMBER_FORMAT_MAP.get(fa.toLowerCase());
        switch (t) {
            case "s": // 字符串：数字也转成文本
                if (hasValue) {
                    cell.setCellValue(value instanceof Number
                            ? NumberToTextConverter.toText(((Number) value).doubleValue()) : value.toString());
                }
                spec.builtinFormat = builtin != null ? builtin : 0;
                break;
            case "d": { // 日期
                Date date = hasValue ? parseDate(v, value) : null;
                if (date != null) {
                    cell.setCellValue(date);
                    spec.customFormat = fa;
                } else {
                    if (hasValue) {
                        writeDefault(cell, value);
                    }
                    spec.builtinFormat = builtin != null ? builtin : 0;
                }
                break;
            }
            case "b": // 逻辑
                if (hasValue) {
                    cell.setCellValue(toBoolean(value));
                }
                setFormat(spec, builtin, fa);
                break;
            case "e": // 错误：值是错误文本（如 #N/A）时写成对应的错误，认不出的写 #VALUE!
                if (hasValue) {
                    cell.setCellErrorValue(toFormulaError(value).getCode());
                }
                setFormat(spec, builtin, fa);
                break;
            case "n": // 数值：数字、以及数据集展开出来的数字文本写成数值（源写成文本，公式无法对其求和），其他保持文本
                if (hasValue) {
                    Double number = value instanceof String ? toNumber((String) value) : null;
                    if (number != null) {
                        cell.setCellValue(number);
                    } else {
                        writeDefault(cell, value);
                    }
                }
                setFormat(spec, builtin, fa);
                break;
            case "u":
            case "g": // 常规
                if (hasValue) {
                    writeDefault(cell, value);
                }
                setFormat(spec, builtin, fa);
                break;
            default:
                if (hasValue) {
                    writeDefault(cell, value);
                }
                break;
        }
    }

    /**
     * 获取富文本的各段：只在 v.v 缺省、为 null 或空白时取 ct.s（形如 {"ct":{"s":[{"v":"文本","bl":1}],"t":"inlineStr"}}），
     * 跳过不是对象的段
     *
     * @return 各段；有值或不是富文本时为空列表
     */
    private static List<JSONObject> getInlineRuns(JSONObject v) {
        Object ct = v.get(KEY_CELL_TYPE);
        Object inline = ct instanceof Map ? ((Map<?, ?>) ct).get(KEY_INLINE_STRINGS) : null;
        if (!(inline instanceof List) || !AjExcelSheetExpander.isBlank(v.getString(KEY_VALUE))) {
            return Collections.emptyList();
        }
        List<JSONObject> runs = new ArrayList<>();
        for (Object item : (List<?>) inline) {
            JSONObject run = toJson(item);
            if (run != null) {
                runs.add(run);
            }
        }
        return runs;
    }

    /**
     * 富文本各段拼成的文字；各段字体按单元格字体叠加该段的 ff、fc、fs、bl、it、cl、ul，复用样式规格的字体缓存
     */
    private static XSSFRichTextString buildRichText(Context ctx, JSONObject v, List<JSONObject> runs) {
        // 1. 拼接文字，记下各段的起止位置
        StringBuilder text = new StringBuilder();
        int[] ends = new int[runs.size()];
        for (int i = 0; i < runs.size(); i++) {
            Object runValue = runs.get(i).get(KEY_VALUE);
            if (runValue != null) {
                text.append(runValue);
            }
            ends[i] = text.length();
        }
        // 2. 各段设置字体
        XSSFRichTextString richText = new XSSFRichTextString(text.toString());
        int start = 0;
        for (int i = 0; i < runs.size(); i++) {
            if (ends[i] > start) {
                StyleSpec runSpec = new StyleSpec();
                setFont(runSpec, v);
                setFont(runSpec, runs.get(i));
                richText.applyFont(start, ends[i], ctx.getFont(runSpec));
            }
            start = ends[i];
        }
        return richText;
    }

    /**
     * @return 纯十进制数字文本（最多 15 位有效数字，不会丢精度）对应的数值；其他返回 null
     */
    private static Double toNumber(String text) {
        String trimmed = text.trim();
        if (!trimmed.matches("-?\\d+(\\.\\d+)?") || trimmed.replace("-", "").replace(".", "").length() > 15) {
            return null;
        }
        return Double.valueOf(trimmed);
    }

    private static void writeDefault(Cell cell, Object value) {
        if (value instanceof Number) {
            cell.setCellValue(((Number) value).doubleValue());
        } else {
            cell.setCellValue(value.toString());
        }
    }

    private static void setFormat(StyleSpec spec, Integer builtin, String fa) {
        if (builtin != null) {
            spec.builtinFormat = builtin;
        } else {
            spec.customFormat = fa;
        }
    }

    private static boolean toBoolean(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue() != 0;
        }
        return StrUtil.equalsIgnoreCase("true", String.valueOf(value).trim());
    }

    /**
     * 解析日期：优先取显示值 m，其次取 v；含 "-" 按日期时间或日期解析，否则按 Excel 序列值解析，同源
     */
    private static Date parseDate(JSONObject v, Object value) {
        String text = v.get(KEY_DISPLAY) instanceof String ? (String) v.get(KEY_DISPLAY) : "";
        if (text.isEmpty()) {
            text = value.toString();
        }
        if (text.isEmpty()) {
            return null;
        }
        if (text.contains("-")) {
            return text.contains(":") ? parseDate("yyyy-MM-dd HH:mm:ss", text) : parseDate("yyyy-MM-dd", text);
        }
        try {
            double serial = Double.parseDouble(text);
            String formatted = serialToString(serial);
            return text.contains(".") ? parseDate("yyyy-MM-dd", formatted) : parseDate("yyyy-MM-dd HH:mm:ss", formatted);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Date parseDate(String pattern, String text) {
        try {
            return new SimpleDateFormat(pattern).parse(text);
        } catch (ParseException ex) {
            return null;
        }
    }

    private static String serialToString(double serial) {
        int wholeDays = (int) Math.floor(serial);
        int millisInDay = (int) ((serial - wholeDays) * 24 * 60 * 60 * 1000L + 0.5);
        Calendar calendar = new GregorianCalendar();
        // Excel 认为 1900-02-29 存在：3 月 1 日之前要调整
        int dayAdjust = wholeDays < 61 ? 0 : -1;
        calendar.set(1900, 0, wholeDays + dayAdjust, 0, 0, 0);
        calendar.set(Calendar.MILLISECOND, millisInDay);
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(calendar.getTime());
    }

    private static void setFont(StyleSpec spec, JSONObject v) {
        // ff 字体：数字编号或名称
        Object ff = v.get("ff");
        if (ff instanceof Number) {
            spec.fontName = FONT_NAMES.get(((Number) ff).intValue());
        } else if (ff instanceof String && !((String) ff).isEmpty()) {
            Integer index = NumberUtil.isInteger((String) ff) ? Integer.valueOf((String) ff) : null;
            spec.fontName = index != null && FONT_NAMES.containsKey(index) ? FONT_NAMES.get(index) : (String) ff;
        }
        // fc 字体颜色
        if (v.containsKey("fc")) {
            int rgb = parseColor(getString(v, "fc"));
            if (rgb >= 0) {
                spec.fontColor = rgb;
            }
        }
        if (v.containsKey("bl")) {
            Integer bl = getInt(v, "bl");
            spec.bold = bl != null && bl == 1;
        }
        if (v.containsKey("it")) {
            Integer it = getInt(v, "it");
            spec.italic = it != null && it == 1;
        }
        if (v.containsKey("fs")) {
            Integer fs = getInt(v, "fs");
            if (fs != null && fs > 0 && fs <= 409) {
                spec.fontSize = fs.shortValue();
            }
        }
        if (v.containsKey("cl")) {
            Integer cl = getInt(v, "cl");
            spec.strike = cl != null && cl == 1;
        }
        if (v.containsKey("ul")) {
            Integer ul = getInt(v, "ul");
            spec.underline = ul != null && ul == 1;
        }
    }

    private static short rotation(int tr) {
        switch (tr) {
            case 1:
                return 45;
            case 2:
                return -45;
            case 3:
                return 255;
            case 4:
                return 90;
            case 5:
                return -90;
            default:
                return 0;
        }
    }

    // ========== 边框 ==========

    /**
     * 处理 config.borderInfo：rangeType 为 cell 是单个单元格，为 range 是选区
     */
    private static void applyBorders(Sheet sheet, JSONArray borderInfo, Map<Long, Slot> slots) {
        // 单条边框信息不合法时跳过，不影响其他
        for (int i = 0; i < borderInfo.size(); i++) {
            JSONObject info = toJson(borderInfo.get(i));
            if (info != null) {
                applyBorder(sheet, info, slots, -1);
            }
        }
    }

    /**
     * 叠加一条边框信息；不合法时跳过并记日志
     *
     * @param onlyRow 只处理这一行（流式写出逐行叠加）；为 -1 时处理全部行
     */
    private static void applyBorder(Sheet sheet, JSONObject info, Map<Long, Slot> slots, int onlyRow) {
        String rangeType = String.valueOf(info.get("rangeType"));
        try {
            if ("cell".equals(rangeType)) {
                applyCellBorder(sheet, info, slots, onlyRow);
            } else if ("range".equals(rangeType)) {
                applyRangeBorder(sheet, info, slots, onlyRow);
            }
        } catch (RuntimeException ex) { // 边框信息不合法，跳过
            log.warn("[applyBorder][边框信息({}) 不合法，已忽略，原因({})]", info, ex.getMessage());
        }
    }

    /**
     * 单个单元格的边框：value 里分别给出左（l）、右（r）、上（t）、下（b）四条边的样式和颜色
     */
    private static void applyCellBorder(Sheet sheet, JSONObject info, Map<Long, Slot> slots, int onlyRow) {
        // 1. 定位单元格，必要时创建
        JSONObject value = info.getJSONObject("value");
        if (value == null) {
            return;
        }
        Integer rowIndex = getInt(value, "row_index");
        Integer colIndex = getInt(value, "col_index");
        if (onlyRow >= 0 && (rowIndex == null || rowIndex != onlyRow)) {
            return;
        }
        Slot slot = ensureSlot(sheet, rowIndex, colIndex, slots);
        if (slot == null) {
            return;
        }
        // 2. 四条边依次设置；样式编号非法的边跳过
        String[] sides = {"l", "r", "t", "b"};
        for (int side = 0; side < sides.length; side++) {
            JSONObject border = value.get(sides[side]) instanceof Map ? value.getJSONObject(sides[side]) : null;
            if (border == null) {
                continue;
            }
            BorderStyle style = borderStyle(getInt(border, "style"));
            if (style == null) {
                continue;
            }
            slot.spec.borders()[side].style = style;
            int rgb = parseColor(getString(border, "color"));
            if (rgb >= 0) {
                slot.spec.borders()[side].color = rgb;
            }
        }
    }

    /**
     * 选区边框：对选区第一个范围内的每个单元格，按 borderType（全部、外框、内部、左右上下、清除）设置相应的边；
     * 选区不限大小（同源），只截取在 xlsx 行列范围内的部分
     */
    private static void applyRangeBorder(Sheet sheet, JSONObject info, Map<Long, Slot> slots, int onlyRow) {
        // 1. 解析样式、颜色和选区范围
        BorderStyle style = borderStyle(getInt(info, "style"));
        String borderType = info.getString("borderType");
        int color = parseColor(info.getString("color"));
        JSONArray ranges = info.getJSONArray("range");
        if (borderType == null || ranges == null || ranges.isEmpty()) {
            return;
        }
        JSONObject range = toJson(ranges.get(0));
        JSONArray rowList = range.getJSONArray("row");
        JSONArray columnList = range.getJSONArray("column");
        int firstRow = rowList.getIntValue(0);
        int lastRow = rowList.getIntValue(rowList.size() - 1);
        int firstCol = columnList.getIntValue(0);
        int lastCol = columnList.getIntValue(columnList.size() - 1);
        // 2. 逐个单元格设置边：外框只设在选区边缘，内部横竖线只设在非最后一行、一列；超出 xlsx 行列范围的部分不遍历；
        //    只处理一行时只遍历这一行
        int startRow = Math.max(firstRow, 0);
        int endRow = Math.min(lastRow, MAX_ROW_INDEX);
        if (onlyRow >= 0) {
            startRow = Math.max(startRow, onlyRow);
            endRow = Math.min(endRow, onlyRow);
        }
        int endCol = Math.min(lastCol, MAX_COLUMN_INDEX);
        for (int row = startRow; row <= endRow; row++) {
            for (int col = Math.max(firstCol, 0); col <= endCol; col++) {
                Slot slot = ensureSlot(sheet, row, col, slots);
                if (slot == null) {
                    continue;
                }
                Border[] borders = slot.spec.borders(); // 左、右、上、下，同 applyCellBorder 的 l、r、t、b
                if ("border-left".equals(borderType) || "border-all".equals(borderType)) {
                    borders[0].set(style, color);
                }
                if ("border-right".equals(borderType) || "border-all".equals(borderType)) {
                    borders[1].set(style, color);
                }
                if ("border-top".equals(borderType) || "border-all".equals(borderType)) {
                    borders[2].set(style, color);
                }
                if ("border-bottom".equals(borderType) || "border-all".equals(borderType)) {
                    borders[3].set(style, color);
                }
                if ("border-outside".equals(borderType)) {
                    if (row == firstRow) {
                        borders[2].set(style, color);
                    }
                    if (col == firstCol) {
                        borders[0].set(style, color);
                    }
                    if (row == lastRow) {
                        borders[3].set(style, color);
                    }
                    if (col == lastCol) {
                        borders[1].set(style, color);
                    }
                }
                if (("border-horizontal".equals(borderType) || "border-inside".equals(borderType)) && row < lastRow) {
                    borders[3].set(style, color); // 内部横线
                }
                if (("border-vertical".equals(borderType) || "border-inside".equals(borderType)) && col < lastCol) {
                    borders[1].set(style, color); // 内部竖线
                }
                if ("border-none".equals(borderType)) {
                    for (Border border : borders) {
                        border.style = BorderStyle.NONE;
                    }
                }
            }
        }
    }

    /**
     * 取得（必要时创建）指定位置的单元格和样式规格；源会直接改单元格的共用样式，这里改单元格自己的规格
     */
    private static Slot ensureSlot(Sheet sheet, Integer rowIndex, Integer colIndex, Map<Long, Slot> slots) {
        // 1. 超界返回 null；已登记过的直接返回
        if (rowIndex == null || colIndex == null || rowIndex < 0 || rowIndex > MAX_ROW_INDEX
                || colIndex < 0 || colIndex > MAX_COLUMN_INDEX) {
            return null;
        }
        long key = slotKey(rowIndex, colIndex);
        Slot slot = slots.get(key);
        if (slot != null) {
            return slot;
        }
        // 2. 边框落在没有内容的位置：创建行、单元格，登记一个空的样式规格
        Row row = sheet.getRow(rowIndex);
        if (row == null) {
            row = sheet.createRow(rowIndex);
        }
        Cell cell = row.getCell(colIndex);
        if (cell == null) {
            cell = row.createCell(colIndex);
        }
        slot = new Slot(cell, new StyleSpec());
        slots.put(key, slot);
        return slot;
    }

    /**
     * Luckysheet 的边框样式编号与 POI 的 BorderStyle 编号一致，直接转换
     *
     * @return 边框样式；为空或编号非法时返回 null
     */
    private static BorderStyle borderStyle(Integer code) {
        if (code == null) {
            return null;
        }
        try {
            return BorderStyle.valueOf(code.shortValue());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    // ========== 列宽、行高 ==========

    /**
     * 列宽、行高：config.columnlen、config.rowlen 是「列号或行号 -> 像素」
     */
    private static void setColumnAndRow(JSONObject config, Sheet sheet) {
        // 1. 列宽，不超过 POI 上限
        setColumnWidths(config, sheet);
        // 2. 行高，只设置已有的行，不超过 Excel 上限 409 磅
        if (config.get("rowlen") instanceof Map) {
            JSONObject rowLen = config.getJSONObject("rowlen");
            for (String k : rowLen.keySet()) {
                Integer rowIndex = toInt(k);
                Row row = rowIndex == null ? null : sheet.getRow(rowIndex);
                if (row != null) {
                    setRowHeight(row, rowLen.get(k));
                }
            }
        }
    }

    /**
     * 列宽：config.columnlen 是「列号 -> 像素」，同源像素值乘以 32 近似为列宽单位，不超过 POI 上限
     */
    private static void setColumnWidths(JSONObject config, Sheet sheet) {
        if (config.get("columnlen") instanceof Map) {
            JSONObject columnLen = config.getJSONObject("columnlen");
            for (String k : columnLen.keySet()) {
                Integer col = toInt(k);
                Integer len = toInt(columnLen.get(k));
                if (col != null && len != null && col >= 0 && col <= MAX_COLUMN_INDEX) {
                    sheet.setColumnWidth(col, Math.max(0, Math.min(len * 32, MAX_COLUMN_WIDTH)));
                }
            }
        }
    }

    /**
     * 行高：config.rowlen 里这一行的像素值为正数时设置，不超过 Excel 上限 409 磅
     */
    private static void setRowHeight(Row row, Object rawLen) {
        Integer len = toInt(rawLen);
        if (row != null && len != null && len > 0) {
            row.setHeightInPoints(Math.min(len, 409));
        }
    }

    /**
     * 流式写出用：config.rowlen 按行号归一，口径同 {@link #setColumnAndRow}：键按 toInt 解析（兼容 "0.0"、"00"、"4px" 等旧存法），
     * 只收正数的行高；同一行号有多个键时取遍历顺序上最后一个有效值，同内存写出逐个设置、后设的覆盖先设的
     */
    private static Map<Integer, Integer> rowHeights(JSONObject config) {
        Map<Integer, Integer> heights = new HashMap<>();
        JSONObject rowLen = config != null && config.get("rowlen") instanceof Map ? config.getJSONObject("rowlen") : null;
        if (rowLen == null) {
            return heights;
        }
        for (String k : rowLen.keySet()) {
            Integer rowIndex = toInt(k);
            Integer len = toInt(rowLen.get(k));
            if (rowIndex != null && len != null && len > 0) {
                heights.put(rowIndex, len);
            }
        }
        return heights;
    }

    // ========== 图片 ==========

    /**
     * 写入各工作表插入的图片（上游跟进 UP-06；源导出 xlsx、PDF 都不写图片，与预览不一致）。图片在工作表 JSON 的 images 里，
     * 位置、大小是预览里的像素，与单元格的展开无关，预览也按这个像素位置显示
     *
     * 1. 来源：data: 嵌入的 base64（设计器插入、导入 xlsx 时 Luckysheet 的默认存法）直接解码；其他地址只交给 imageReader
     *    （服务端传入宿主文件服务登记过的文件，见 AjDashboardImageUtils），这里不按地址发起任何下载。按文件头只认 PNG、JPEG、GIF
     * 2. 位置：左上角按预览的列宽、行高（每格另加 1 像素网格线，隐藏的行列不占位，同 Luckysheet）换算成所在单元格及格内的比例，
     *    再落到 xlsx 的列宽、行高上；大小按预览的像素原样换算，不随 xlsx 列宽、行高与预览的差别拉伸。
     *    裁剪过的图片（crop 与 default 大小不同）按可见区域摆放，并写入裁剪比例，同 Luckysheet 的显示
     * 3. 单张图片读不到、格式不支持或位置数据有误时跳过并记日志，不中断导出
     *
     * PDF 不画图片，同源与已验收的 PDF 版面
     */
    private static void writeImages(XSSFWorkbook workbook, List<JSONObject> sheets, Function<String, byte[]> imageReader) {
        if (sheets == null) {
            return;
        }
        // 第 i 个工作表 JSON 对应工作簿的第 i 个工作表，见 buildWorkbook
        for (int i = 0; i < sheets.size() && i < workbook.getNumberOfSheets(); i++) {
            JSONObject sheetObj = sheets.get(i);
            JSONObject images = sheetObj == null ? null : toJson(sheetObj.get(KEY_IMAGES));
            if (images == null || images.isEmpty()) {
                continue;
            }
            XSSFSheet sheet = workbook.getSheetAt(i);
            JSONObject config = sheetObj.get(KEY_CONFIG) instanceof Map ? sheetObj.getJSONObject(KEY_CONFIG) : new JSONObject();
            PreviewAxis columns = new PreviewAxis(toJson(config.get("columnlen")), toJson(config.get("colhidden")),
                    ObjectUtil.defaultIfNull(toInt(sheetObj.get("defaultColWidth")), PREVIEW_DEFAULT_COLUMN_WIDTH), MAX_COLUMN_INDEX);
            PreviewAxis rows = new PreviewAxis(toJson(config.get("rowlen")), toJson(config.get("rowhidden")),
                    ObjectUtil.defaultIfNull(toInt(sheetObj.get("defaultRowHeight")), PREVIEW_DEFAULT_ROW_HEIGHT), MAX_ROW_INDEX);
            for (Map.Entry<String, Object> entry : images.entrySet()) {
                try {
                    writeImage(workbook, sheet, columns, rows, toJson(entry.getValue()), imageReader);
                } catch (RuntimeException ex) {
                    log.warn("[writeImages][工作表({}) 图片({}) 写入失败，已跳过，原因({})]", sheet.getSheetName(), entry.getKey(), ex.getMessage());
                }
            }
        }
    }

    /**
     * 写入一张图片，见 {@link #writeImages}；数据不完整、读不到或格式不支持时跳过
     */
    private static void writeImage(XSSFWorkbook workbook, XSSFSheet sheet, PreviewAxis columns, PreviewAxis rows,
                                   JSONObject image, Function<String, byte[]> imageReader) {
        // 1. 位置、大小：默认是整张图片；裁剪过时取可见区域，同 Luckysheet 的 getImgItemParam
        JSONObject box = image == null ? null : toJson(image.get("default"));
        JSONObject crop = image == null ? null : toJson(image.get("crop"));
        Double left = box == null ? null : toDouble(box.get("left"));
        Double top = box == null ? null : toDouble(box.get("top"));
        Double width = box == null ? null : toDouble(box.get("width"));
        Double height = box == null ? null : toDouble(box.get("height"));
        if (left == null || top == null || width == null || height == null || width <= 0 || height <= 0) {
            return;
        }
        double cropLeft = 0;
        double cropTop = 0;
        double visibleWidth = width;
        double visibleHeight = height;
        Double cropWidth = crop == null ? null : toDouble(crop.get("width"));
        Double cropHeight = crop == null ? null : toDouble(crop.get("height"));
        boolean cropped = cropWidth != null && cropHeight != null && cropWidth > 0 && cropHeight > 0
                && (!cropWidth.equals(width) || !cropHeight.equals(height));
        if (cropped) {
            cropLeft = ObjectUtil.defaultIfNull(toDouble(crop.get("offsetLeft")), 0d);
            cropTop = ObjectUtil.defaultIfNull(toDouble(crop.get("offsetTop")), 0d);
            visibleWidth = cropWidth;
            visibleHeight = cropHeight;
        }
        // 2. 图片内容：嵌入的直接解码，其他地址交给 imageReader；按文件头判断格式
        byte[] content = readImage(image.getString("src"), imageReader);
        int pictureType = content == null ? -1 : pictureType(content);
        if (pictureType < 0) {
            log.warn("[writeImage][工作表({}) 的图片读不到或格式不支持（只写 PNG、JPEG、GIF），已跳过]", sheet.getSheetName());
            return;
        }

        // 3. 锚点：左上角落在预览的哪一格、格内比例，换算到 xlsx 的单元格；右下角按像素大小在 xlsx 的列宽、行高上走出
        double x = Math.max(0, left + cropLeft);
        double y = Math.max(0, top + cropTop);
        int col1 = columns.indexOf(x);
        int row1 = rows.indexOf(y);
        long dx1 = Math.round(columns.fraction(x, col1) * columnWidthEmu(sheet, col1));
        long dy1 = Math.round(rows.fraction(y, row1) * rowHeightEmu(sheet, row1));
        long[] colEnd = walkColumns(sheet, col1, dx1 + Math.round(visibleWidth * Units.EMU_PER_PIXEL));
        long[] rowEnd = walkRows(sheet, row1, dy1 + Math.round(visibleHeight * Units.EMU_PER_PIXEL));
        XSSFClientAnchor anchor = new XSSFClientAnchor((int) dx1, (int) dy1, (int) colEnd[1], (int) rowEnd[1],
                col1, row1, (int) colEnd[0], (int) rowEnd[0]);
        XSSFPicture picture = sheet.createDrawingPatriarch().createPicture(anchor, workbook.addPicture(content, pictureType));
        // 4. 裁剪比例：单位是 1/1000 个百分点，分别是左、上、右、下被裁掉的部分占原图的比例
        if (cropped) {
            CTRelativeRect rect = picture.getCTPicture().getBlipFill().addNewSrcRect();
            rect.setL((int) Math.round(cropLeft / width * 100_000));
            rect.setT((int) Math.round(cropTop / height * 100_000));
            rect.setR((int) Math.round((width - cropLeft - visibleWidth) / width * 100_000));
            rect.setB((int) Math.round((height - cropTop - visibleHeight) / height * 100_000));
        }
    }

    /**
     * 图片内容：data:...;base64, 嵌入的直接解码；其他地址交给 imageReader，没有时不读
     *
     * @return 内容；读不到返回 null
     */
    private static byte[] readImage(String src, Function<String, byte[]> imageReader) {
        if (StrUtil.isBlank(src)) {
            return null;
        }
        String text = src.trim();
        if (StrUtil.startWithIgnoreCase(text, "data:")) {
            int comma = text.indexOf(',');
            if (comma < 0 || !StrUtil.endWithIgnoreCase(text.substring(0, comma), ";base64")) {
                return null;
            }
            try {
                return Base64.getMimeDecoder().decode(text.substring(comma + 1));
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
        return imageReader == null ? null : imageReader.apply(text);
    }

    /**
     * @return 按文件头判断的 POI 图片类型；不是 PNG、JPEG、GIF 时返回 -1
     */
    private static int pictureType(byte[] content) {
        if (content.length >= 4 && (content[0] & 0xFF) == 0x89 && content[1] == 'P' && content[2] == 'N' && content[3] == 'G') {
            return Workbook.PICTURE_TYPE_PNG;
        }
        if (content.length >= 3 && (content[0] & 0xFF) == 0xFF && (content[1] & 0xFF) == 0xD8 && (content[2] & 0xFF) == 0xFF) {
            return Workbook.PICTURE_TYPE_JPEG;
        }
        if (content.length >= 4 && content[0] == 'G' && content[1] == 'I' && content[2] == 'F' && content[3] == '8') {
            return XSSFWorkbook.PICTURE_TYPE_GIF;
        }
        return -1;
    }

    /**
     * 预览里的像素位置、大小换算成 xlsx 的锚点，同 {@link #writeImage}：左上角按预览的列宽、行高找到所在单元格及格内比例，
     * 右下角按像素大小在 xlsx 的列宽、行高上走出
     */
    static XSSFClientAnchor previewAnchor(XSSFSheet sheet, JSONObject sheetObj, double left, double top, double width, double height) {
        JSONObject config = sheetObj.get(KEY_CONFIG) instanceof Map ? sheetObj.getJSONObject(KEY_CONFIG) : new JSONObject();
        PreviewAxis columns = new PreviewAxis(toJson(config.get("columnlen")), toJson(config.get("colhidden")),
                ObjectUtil.defaultIfNull(toInt(sheetObj.get("defaultColWidth")), PREVIEW_DEFAULT_COLUMN_WIDTH), MAX_COLUMN_INDEX);
        PreviewAxis rows = new PreviewAxis(toJson(config.get("rowlen")), toJson(config.get("rowhidden")),
                ObjectUtil.defaultIfNull(toInt(sheetObj.get("defaultRowHeight")), PREVIEW_DEFAULT_ROW_HEIGHT), MAX_ROW_INDEX);
        double x = Math.max(0, left);
        double y = Math.max(0, top);
        int col1 = columns.indexOf(x);
        int row1 = rows.indexOf(y);
        long dx1 = Math.round(columns.fraction(x, col1) * columnWidthEmu(sheet, col1));
        long dy1 = Math.round(rows.fraction(y, row1) * rowHeightEmu(sheet, row1));
        long[] colEnd = walkColumns(sheet, col1, dx1 + Math.round(width * Units.EMU_PER_PIXEL));
        long[] rowEnd = walkRows(sheet, row1, dy1 + Math.round(height * Units.EMU_PER_PIXEL));
        return new XSSFClientAnchor((int) dx1, (int) dy1, (int) colEnd[1], (int) rowEnd[1], col1, row1, (int) colEnd[0], (int) rowEnd[0]);
    }

    private static long columnWidthEmu(Sheet sheet, int col) {
        return Math.round(sheet.getColumnWidthInPixels(col) * Units.EMU_PER_PIXEL);
    }

    private static long rowHeightEmu(Sheet sheet, int rowIndex) {
        Row row = sheet.getRow(rowIndex);
        float points = row != null ? row.getHeightInPoints() : sheet.getDefaultRowHeightInPoints();
        return Math.round(points * Units.EMU_PER_POINT);
    }

    /**
     * 从 col 列的起点向右走过 length（EMU），列宽为 0 的列跳过
     *
     * @return {结束列, 结束列内的偏移}
     */
    private static long[] walkColumns(Sheet sheet, int col, long length) {
        while (col < MAX_COLUMN_INDEX && length > columnWidthEmu(sheet, col)) {
            length -= columnWidthEmu(sheet, col);
            col++;
        }
        return new long[]{col, length};
    }

    /**
     * 从 row 行的起点向下走过 length（EMU）
     *
     * @return {结束行, 结束行内的偏移}
     */
    private static long[] walkRows(Sheet sheet, int row, long length) {
        while (row < MAX_ROW_INDEX && length > rowHeightEmu(sheet, row)) {
            length -= rowHeightEmu(sheet, row);
            row++;
        }
        return new long[]{row, length};
    }

    /**
     * 预览（Luckysheet）里一个方向上的格子尺寸：列宽或行高取 columnlen/rowlen，没有时取默认值（不是数字的 auto 等也按默认值），
     * 每格另占 1 像素网格线；隐藏的行列（colhidden/rowhidden）不占位
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class PreviewAxis {

        /**
         * 各格的列宽或行高（columnlen、rowlen），「下标 -> 像素」；为 null 时都取默认值
         */
        private final JSONObject lengths;
        /**
         * 隐藏的列或行（colhidden、rowhidden），「下标 -> 0」；为 null 时没有隐藏
         */
        private final JSONObject hidden;
        /**
         * 没有设置时的列宽或行高，单位：像素，不含网格线
         */
        private final int defaultLength;
        /**
         * 最大下标（xlsx 的最大列、行下标），按位置找格子时不超过它
         */
        private final int maxIndex;

        /**
         * @return 第 index 格占的像素（含网格线），隐藏时为 0
         */
        private int size(int index) {
            String key = String.valueOf(index);
            if (hidden != null && hidden.get(key) != null) {
                return 0;
            }
            Object length = lengths == null ? null : lengths.get(key);
            Integer value = length instanceof Number ? toInt(length) : null;
            return (value != null && value >= 0 ? value : defaultLength) + 1;
        }

        /**
         * @return 像素位置所在的格子
         */
        private int indexOf(double position) {
            int index = 0;
            double start = 0;
            while (index < maxIndex && start + size(index) <= position) {
                start += size(index);
                index++;
            }
            return index;
        }

        /**
         * @return 像素位置在第 index 格里的比例，0 ~ 1
         */
        private double fraction(double position, int index) {
            double start = 0;
            for (int i = 0; i < index; i++) {
                start += size(i);
            }
            int size = size(index);
            return size <= 0 ? 0 : Math.min(1, Math.max(0, (position - start) / size));
        }

    }

    // ========== 取值工具 ==========

    /**
     * 转小数：只认数字，其他返回 null
     */
    private static Double toDouble(Object value) {
        return value instanceof Number ? ((Number) value).doubleValue() : null;
    }

    /**
     * @return 颜色的 RGB 值；无法解析返回 -1。支持 #rgb、#rrggbb、#aarrggbb、rrggbb、rgb(r, g, b)、rgba(r, g, b, a)
     */
    static int parseColor(String text) {
        if (StrUtil.isBlank(text)) {
            return -1;
        }
        String s = text.trim().toLowerCase();
        try {
            // 1. rgb(r, g, b)、rgba(r, g, b, a)：取前三个分量，透明度忽略
            if (s.startsWith("rgb")) {
                String[] parts = s.substring(s.indexOf('(') + 1, s.indexOf(')')).split(",");
                if (parts.length < 3) {
                    return -1;
                }
                int r = Integer.parseInt(parts[0].trim());
                int g = Integer.parseInt(parts[1].trim());
                int b = Integer.parseInt(parts[2].trim());
                if (r < 0 || r > 255 || g < 0 || g > 255 || b < 0 || b > 255) {
                    return -1;
                }
                return (r << 16) | (g << 8) | b;
            }
            // 2. 十六进制：#rgb 展开成 6 位，#aarrggbb 去掉透明度
            if (s.startsWith("#")) {
                s = s.substring(1);
            }
            if (s.length() == 3) {
                s = "" + s.charAt(0) + s.charAt(0) + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2);
            } else if (s.length() == 8) {
                s = s.substring(2);
            }
            return s.length() == 6 ? Integer.parseInt(s, 16) : -1;
        } catch (RuntimeException ex) {
            return -1;
        }
    }

    /**
     * @return JSONObject；是普通 Map 时包装成 JSONObject，其他类型返回 null
     */
    private static JSONObject toJson(Object obj) {
        if (obj instanceof JSONObject) {
            return (JSONObject) obj;
        }
        if (obj instanceof Map) {
            return new JSONObject((Map<String, Object>) obj);
        }
        return null;
    }

    /**
     * @return 值是字符串时返回它，其他类型（含数字）返回 null；不同于 fastjson 的 getString 会把数字转成字符串
     */
    private static String getString(JSONObject object, String key) {
        Object value = object.get(key);
        return value instanceof String ? (String) value : null;
    }

    /**
     * 没有、无法转换返回 null；兼容 "12px"、"12.0"
     */
    private static Integer getInt(JSONObject object, String key) {
        return toInt(object.get(key));
    }

    /**
     * 转整数：数字取整；文本去掉 px 后按小数解析再取整；无法转换返回 null
     */
    private static Integer toInt(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        try {
            return (int) Double.parseDouble(value.toString().replace("px", "").trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 单元格位置的键：行号 * 16384 + 列号，Excel 最多 16384 列，不会冲突
     */
    private static long slotKey(int row, int col) {
        return row * 16384L + col;
    }

    // ========== 样式 ==========

    /**
     * 一个单元格与它的样式规格；规格在边框处理完之后才转成 POI 样式
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class Slot {

        /**
         * 单元格
         */
        private final Cell cell;
        /**
         * 样式规格，边框处理完之后转成 POI 样式
         */
        private final StyleSpec spec;

    }

    /**
     * 一条边：样式为 null 表示未设置，颜色 -1 表示未设置
     */
    private static final class Border {

        /**
         * 边框样式；null 表示未设置
         */
        private BorderStyle style;
        /**
         * 边框颜色（RGB）；-1 表示未设置
         */
        private int color = -1;

        /**
         * 叠加设置：样式、颜色只在给出时覆盖，选区边框多次叠加到同一条边时不会被空值清掉
         */
        private void set(BorderStyle style, int color) {
            if (style != null) {
                this.style = style;
            }
            if (color >= 0) {
                this.color = color;
            }
        }

    }

    /**
     * 一个单元格的样式规格；规格相同的单元格共用一个 POI 样式
     */
    private static final class StyleSpec {

        /**
         * 共用的 4 条未设置的边，见 {@link #bordersOrUnset()}
         */
        private static final Border[] UNSET_BORDERS = {new Border(), new Border(), new Border(), new Border()};

        /**
         * 内置的值格式编号（ct.fa 是内置格式时，0 为常规）；customFormat 有值时以 customFormat 为准
         */
        private Integer builtinFormat;
        /**
         * 自定义的值格式（ct.fa 不是内置格式、日期等）；为 null 时用 builtinFormat
         */
        private String customFormat;
        /**
         * 字体名称（ff）；为 null 时用 POI 默认字体
         */
        private String fontName;
        /**
         * 字体颜色（fc，RGB）；-1 表示未设置
         */
        private int fontColor = -1;
        /**
         * 是否加粗（bl）
         */
        private boolean bold;
        /**
         * 是否斜体（it）
         */
        private boolean italic;
        /**
         * 是否删除线（cl）
         */
        private boolean strike;
        /**
         * 是否下划线（ul）
         */
        private boolean underline;
        /**
         * 字号（fs）；为 null 时用 Context#implicitFontSize，再没有时用 POI 默认字号
         */
        private Short fontSize;
        /**
         * 背景颜色（bg，RGB）；-1 表示未设置
         */
        private int bg = -1;
        /**
         * 垂直对齐（vt），没有 vt 时居中；vt 不合法时为 null
         */
        private VerticalAlignment vertical;
        /**
         * 水平对齐（ht），没有 ht 时为 Context#implicitHorizontal
         */
        private HorizontalAlignment horizontal;
        /**
         * 文字旋转角度（tr，见 rotation）；null 表示未设置
         */
        private Short rotation;
        /**
         * 是否自动换行（tb，或文字里带换行，见类注释的差异 13）；null 表示未设置
         */
        private Boolean wrap;
        /**
         * 四条边：左、右、上、下；没有设置边框时为 null，用到时才创建，见 {@link #borders()}
         *
         * 大表（数十万个单元格）的样式规格在边框处理完之前都留在内存里，多数单元格没有边框，不为每个单元格都建 4 条边（上游 I9AKF7）
         */
        private Border[] borders;

        /**
         * @return 四条边，没有时创建；只读时用 {@link #bordersOrUnset()}
         */
        private Border[] borders() {
            if (borders == null) {
                borders = new Border[]{new Border(), new Border(), new Border(), new Border()};
            }
            return borders;
        }

        /**
         * @return 四条边；没有设置时返回共用的 4 条未设置的边，只读、不能修改
         */
        private Border[] bordersOrUnset() {
            return borders != null ? borders : UNSET_BORDERS;
        }

        /**
         * @return 样式去重的键：值格式、字体、背景、对齐、旋转、换行、四条边
         */
        private String key() {
            StringBuilder sb = new StringBuilder();
            sb.append(builtinFormat).append('|').append(customFormat).append('|');
            sb.append(fontKey()).append('|').append(bg).append('|').append(vertical).append('|').append(horizontal)
                    .append('|').append(rotation).append('|').append(wrap);
            for (Border border : bordersOrUnset()) {
                sb.append('|').append(border.style).append(':').append(border.color);
            }
            return sb.toString();
        }

        /**
         * @return 字体去重的键，只含字体相关的字段
         */
        private String fontKey() {
            return fontName + "," + fontColor + "," + bold + "," + italic + "," + strike + "," + underline + "," + fontSize;
        }

    }

    /**
     * 一次导出的上下文：工作簿，以及按规格去重后的样式、字体缓存
     */
    private static final class Context {

        /**
         * 正在写的工作簿
         */
        private final XSSFWorkbook wb;
        /**
         * 工作簿的值格式表，自定义格式按文本登记
         */
        private final DataFormat dataFormat;
        /**
         * 已创建的字体，key 为 StyleSpec#fontKey
         */
        private final Map<String, XSSFFont> fonts = new HashMap<>();
        /**
         * 已创建的样式，key 为 StyleSpec#key
         */
        private final Map<String, XSSFCellStyle> styles = new HashMap<>();
        /**
         * 单元格没有指定水平对齐时使用的对齐方式
         */
        private HorizontalAlignment implicitHorizontal = HorizontalAlignment.LEFT;
        /**
         * 单元格没有指定字号时使用的字号；为空时用 POI 默认字号
         */
        private Short implicitFontSize;
        /**
         * 是否只为公式单元格设置样式、不叠加边框：预览重算公式用，计算只用到值，写回的显示文本只按公式单元格自己的值格式，
         * 见 {@link #recalculateFormulas}
         */
        private boolean formulaStylesOnly;

        private Context(XSSFWorkbook wb) {
            this.wb = wb;
            this.dataFormat = wb.createDataFormat();
        }

        /**
         * @return 规格对应的 POI 样式，相同规格只创建一次
         */
        private XSSFCellStyle getStyle(StyleSpec spec) {
            return styles.computeIfAbsent(spec.key(), k -> createStyle(spec));
        }

        private XSSFCellStyle createStyle(StyleSpec spec) {
            // 1. 字体、值格式
            XSSFCellStyle style = wb.createCellStyle();
            style.setFont(getFont(spec));
            if (spec.customFormat != null) {
                style.setDataFormat(dataFormat.getFormat(spec.customFormat));
            } else if (spec.builtinFormat != null) {
                style.setDataFormat(spec.builtinFormat.shortValue());
            }
            // 2. 背景、对齐、旋转、换行
            if (spec.bg >= 0) {
                style.setFillForegroundColor(color(spec.bg));
                style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            }
            if (spec.vertical != null) {
                style.setVerticalAlignment(spec.vertical);
            }
            if (spec.horizontal != null) {
                style.setAlignment(spec.horizontal);
            }
            if (spec.rotation != null) {
                style.setRotation(spec.rotation);
            }
            if (spec.wrap != null) {
                style.setWrapText(spec.wrap);
            }
            // 3. 四条边：左、右、上、下
            Border[] borders = spec.bordersOrUnset();
            if (borders[0].style != null) {
                style.setBorderLeft(borders[0].style);
                if (borders[0].color >= 0) {
                    style.setLeftBorderColor(color(borders[0].color));
                }
            }
            if (borders[1].style != null) {
                style.setBorderRight(borders[1].style);
                if (borders[1].color >= 0) {
                    style.setRightBorderColor(color(borders[1].color));
                }
            }
            if (borders[2].style != null) {
                style.setBorderTop(borders[2].style);
                if (borders[2].color >= 0) {
                    style.setTopBorderColor(color(borders[2].color));
                }
            }
            if (borders[3].style != null) {
                style.setBorderBottom(borders[3].style);
                if (borders[3].color >= 0) {
                    style.setBottomBorderColor(color(borders[3].color));
                }
            }
            return style;
        }

        /**
         * @return 规格里字体部分对应的 POI 字体，相同字体只创建一次
         */
        private XSSFFont getFont(StyleSpec spec) {
            return fonts.computeIfAbsent(spec.fontKey(), k -> createFont(spec));
        }

        private XSSFFont createFont(StyleSpec spec) {
            XSSFFont font = wb.createFont();
            if (spec.fontName != null) {
                font.setFontName(spec.fontName);
            }
            if (spec.fontColor >= 0) {
                font.setColor(color(spec.fontColor));
            }
            font.setBold(spec.bold);
            font.setItalic(spec.italic);
            if (spec.fontSize != null) {
                font.setFontHeightInPoints(spec.fontSize);
            } else if (implicitFontSize != null) {
                font.setFontHeightInPoints(implicitFontSize);
            }
            font.setStrikeout(spec.strike);
            if (spec.underline) {
                font.setUnderline(Font.U_SINGLE);
            }
            return font;
        }

        private static XSSFColor color(int rgb) {
            return new XSSFColor(new byte[]{(byte) (rgb >> 16), (byte) (rgb >> 8), (byte) rgb}, null);
        }

    }

}
