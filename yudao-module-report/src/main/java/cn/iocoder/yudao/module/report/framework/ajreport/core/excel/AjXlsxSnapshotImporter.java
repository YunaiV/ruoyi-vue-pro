package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.iocoder.yudao.framework.common.enums.ContentTypeEnum;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.PaneInformation;
import org.apache.poi.ooxml.util.POIXMLUnits;
import org.apache.poi.util.Units;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFPictureData;
import org.apache.poi.xssf.usermodel.XSSFRichTextString;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFShape;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import org.openxmlformats.schemas.drawingml.x2006.main.CTBlipFillProperties;
import org.openxmlformats.schemas.drawingml.x2006.main.CTRelativeRect;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjUniverSnapshotUtil.*;

/**
 * 导入 xlsx：用 POI 读取文件，直接写成 Univer 工作簿快照（上游跟进 AF.24）。只做转换，不落库；
 * 不依赖 Univer 需另行部署转换服务的官方导入
 *
 * 读取的内容：
 * 1. 工作表：名称、隐藏、冻结窗格
 * 2. 单元格：数值、文本、逻辑、错误、公式（带文件里缓存的结果）、富文本（各段字体）
 * 3. 样式：字体（名称、字号、粗体、斜体、删除线、下划线、颜色）、纯色背景、水平与垂直对齐、自动换行、旋转、数字格式、四条边框
 * 4. 合并区域、行高、列宽、隐藏的行列
 * 5. 插入的图片（PNG、JPEG、GIF），嵌入为 data 地址，位置按锚点换算成像素
 *
 * 换算口径：
 * 1. 行高、列宽取本模块导出时的反方向（导出把像素值直接当磅值写行高、乘 32 写列宽，见 AjXlsExportUtil#setColumnAndRow），
 *    本模块导出的文件再导入后行高列宽不变；只读取文件里显式设置的行高、列宽，其余用默认值
 * 2. 边框线型按含义换成 Univer 的编号（细线、虚线、粗线等一一对应）
 * 3. 垂直对齐：Excel 与 Univer 的缺省都是靠下，靠下不写；居中、靠上写出。换行总是写出（自动换行或溢出）：
 *    导出对没有设置换行、文字里带换行符的单元格会自动换行，不写出的话原本不换行的单元格再导出就变了
 * 4. 图片：起点按锚点在所在格里的比例换算，大小按文件里的列宽行高累计，都是导出时的反方向（AjXlsExportUtil#writeImage）
 *
 * 不读取：图表、条件格式、数据验证、批注、超链接、筛选、分组、页面设置；带图案、渐变的背景只取前景色
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AjXlsxSnapshotImporter {

    /**
     * 1904 日期系统与 1900 日期系统的序列值相差的天数
     */
    private static final int DATE_1904_OFFSET_DAYS = 1462;
    /**
     * 数字格式里累计时长的格式符：方括号里的时、分、秒
     */
    private static final Pattern ELAPSED_TIME = Pattern.compile("\\[(h+|m+|s+)\\]");

    /**
     * POI 的边框线型 → Univer 的线型编号；不在表里的（NONE）不写边框
     */
    private static final Map<BorderStyle, Integer> BORDER_STYLES = new HashMap<>();

    static {
        BORDER_STYLES.put(BorderStyle.THIN, 1);
        BORDER_STYLES.put(BorderStyle.HAIR, 2);
        BORDER_STYLES.put(BorderStyle.DOTTED, 3);
        BORDER_STYLES.put(BorderStyle.DASHED, 4);
        BORDER_STYLES.put(BorderStyle.DASH_DOT, 5);
        BORDER_STYLES.put(BorderStyle.DASH_DOT_DOT, 6);
        BORDER_STYLES.put(BorderStyle.DOUBLE, 7);
        BORDER_STYLES.put(BorderStyle.MEDIUM, 8);
        BORDER_STYLES.put(BorderStyle.MEDIUM_DASHED, 9);
        BORDER_STYLES.put(BorderStyle.MEDIUM_DASH_DOT, 10);
        BORDER_STYLES.put(BorderStyle.MEDIUM_DASH_DOT_DOT, 11);
        BORDER_STYLES.put(BorderStyle.SLANTED_DASH_DOT, 12);
        BORDER_STYLES.put(BorderStyle.THICK, 13);
    }

    /**
     * xlsx 文件内容读成快照
     *
     * @param content xlsx 文件内容
     * @return 快照，带格式版本标记
     * @throws IOException 不是有效的 xlsx 文件
     */
    public static JSONObject importXlsx(byte[] content) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(content))) {
            return read(workbook);
        }
    }

    /**
     * 工作簿读成快照：工作表编号按顺序生成 sheet-1、sheet-2…，样式表、图片在各工作表间共用；
     * 文件里没有工作表时补一个空白的 Sheet1，保证快照能通过 {@link AjUniverSnapshotUtil#validate} 校验
     *
     * @param workbook 已打开的工作簿，由调用方关闭
     * @return 快照，带格式版本标记
     */
    static JSONObject read(XSSFWorkbook workbook) {
        // 1. 工作簿头：编号固定为 aj-excel，绘图项的 unitId 同它；appVersion 同前端锁定的 Univer 版本
        String unitId = "aj-excel";
        JSONObject snapshot = new JSONObject();
        snapshot.put("id", unitId);
        snapshot.put("name", "");
        snapshot.put("appVersion", APP_VERSION);
        snapshot.put("locale", "zh-CN");
        // 2. 逐个工作表：单元格样式登记进共用的样式表，图片按工作表收进 drawings
        Styles styles = new Styles();
        JSONArray sheetOrder = new JSONArray();
        JSONObject sheets = new JSONObject();
        JSONObject drawings = new JSONObject();
        for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
            String sheetId = "sheet-" + (i + 1);
            sheetOrder.add(sheetId);
            sheets.put(sheetId, readSheet(workbook, i, sheetId, unitId, styles, drawings));
        }
        if (sheetOrder.isEmpty()) {
            sheetOrder.add("sheet-1");
            sheets.put("sheet-1", new JSONObject().fluentPut("id", "sheet-1").fluentPut("name", "Sheet1")
                    .fluentPut("rowCount", INTERNAL_DEFAULT_ROW_COUNT).fluentPut("columnCount", INTERNAL_DEFAULT_COLUMN_COUNT)
                    .fluentPut("cellData", new JSONObject()));
        }
        snapshot.put("styles", styles.table);
        snapshot.put("sheetOrder", sheetOrder);
        snapshot.put("sheets", sheets);
        // 3. 资源：绘图插件的数据在快照里是 JSON 文本，不是对象
        JSONArray resources = new JSONArray();
        if (!drawings.isEmpty()) {
            resources.add(new JSONObject().fluentPut("name", RESOURCE_DRAWING).fluentPut("data", JSON.toJSONString(drawings)));
        }
        snapshot.put("resources", resources);
        // 4. 格式版本标记
        JSONObject custom = new JSONObject();
        markFormat(custom);
        snapshot.put("custom", custom);
        return snapshot;
    }

    /**
     * 一个工作表读成快照的工作表：单元格、行高列宽与隐藏、合并、冻结；图片写进 drawings[sheetId]
     *
     * 行数、列数至少是内部模型的默认值（同设计器新建的工作表），有内容、合并、显式行列设置超出时取到最后一行一列
     *
     * @param drawings 绘图插件的数据，按工作表编号收集，由 {@link #read} 写进资源
     */
    private static JSONObject readSheet(XSSFWorkbook workbook, int index, String sheetId, String unitId, Styles styles, JSONObject drawings) {
        XSSFSheet sheet = workbook.getSheetAt(index);
        JSONObject out = new JSONObject();
        out.put("id", sheetId);
        out.put("name", sheet.getSheetName());
        out.put("hidden", workbook.isSheetHidden(index) || workbook.isSheetVeryHidden(index) ? 1 : 0);
        out.put("defaultRowHeight", INTERNAL_DEFAULT_ROW_HEIGHT + 1);
        out.put("defaultColumnWidth", INTERNAL_DEFAULT_COLUMN_WIDTH + 1);

        // 1. 单元格、行高、隐藏行
        JSONObject cellData = new JSONObject();
        JSONObject rowData = new JSONObject();
        TreeMap<Integer, Integer> rowPitches = new TreeMap<>(); // 行 → 整格间距（隐藏为 0）
        int maxRow = -1;
        int maxColumn = -1;
        for (Row row : sheet) {
            int r = row.getRowNum();
            JSONObject rowObject = new JSONObject();
            for (Cell cell : row) {
                JSONObject cellObject = readCell((XSSFCell) cell, styles, workbook.isDate1904());
                if (!cellObject.isEmpty()) {
                    rowObject.put(String.valueOf(cell.getColumnIndex()), cellObject);
                    maxColumn = Math.max(maxColumn, cell.getColumnIndex());
                }
            }
            if (!rowObject.isEmpty()) {
                cellData.put(String.valueOf(r), rowObject);
                maxRow = Math.max(maxRow, r);
            }
            JSONObject rowInfo = new JSONObject();
            if (((XSSFRow) row).getCTRow().isSetHt()) {
                int height = Math.max(0, Math.round(row.getHeightInPoints())) + 1;
                rowInfo.put("h", height);
                rowInfo.put("ia", 0);
                rowPitches.put(r, height);
            }
            if (row.getZeroHeight()) {
                rowInfo.put("hd", 1);
                rowPitches.put(r, 0);
            }
            if (!rowInfo.isEmpty()) {
                rowData.put(String.valueOf(r), rowInfo);
                maxRow = Math.max(maxRow, r);
            }
        }

        // 2. 合并
        JSONArray mergeData = new JSONArray();
        for (CellRangeAddress range : sheet.getMergedRegions()) {
            mergeData.add(new JSONObject().fluentPut("startRow", range.getFirstRow()).fluentPut("endRow", range.getLastRow())
                    .fluentPut("startColumn", range.getFirstColumn()).fluentPut("endColumn", range.getLastColumn()));
            maxRow = Math.max(maxRow, range.getLastRow());
            maxColumn = Math.max(maxColumn, range.getLastColumn());
        }

        // 3. 列宽、隐藏列：只取显式设置的
        JSONObject columnData = new JSONObject();
        TreeMap<Integer, Integer> columnPitches = new TreeMap<>();
        int defaultWidth = sheet.getDefaultColumnWidth() * 256;
        for (int c = 0; c <= Math.max(maxColumn, lastStyledColumn(sheet)); c++) {
            JSONObject columnInfo = new JSONObject();
            int width = sheet.getColumnWidth(c);
            if (width != defaultWidth) {
                int pixels = Math.max(0, Math.round(width / 32f)) + 1;
                columnInfo.put("w", pixels);
                columnPitches.put(c, pixels);
            }
            if (sheet.isColumnHidden(c)) {
                columnInfo.put("hd", 1);
                columnPitches.put(c, 0);
            }
            if (!columnInfo.isEmpty()) {
                columnData.put(String.valueOf(c), columnInfo);
                maxColumn = Math.max(maxColumn, c);
            }
        }

        out.put("rowCount", Math.max(INTERNAL_DEFAULT_ROW_COUNT, maxRow + 1));
        out.put("columnCount", Math.max(INTERNAL_DEFAULT_COLUMN_COUNT, maxColumn + 1));
        out.put("mergeData", mergeData);
        out.put("cellData", cellData);
        out.put("rowData", rowData);
        out.put("columnData", columnData);

        // 4. 冻结窗格
        PaneInformation pane = sheet.getPaneInformation();
        if (pane != null && pane.isFreezePane()) {
            int xSplit = pane.getVerticalSplitPosition();
            int ySplit = pane.getHorizontalSplitPosition();
            if (xSplit > 0 || ySplit > 0) {
                out.put("freeze", new JSONObject().fluentPut("xSplit", xSplit).fluentPut("ySplit", ySplit)
                        .fluentPut("startRow", ySplit > 0 ? ySplit : -1).fluentPut("startColumn", xSplit > 0 ? xSplit : -1));
            }
        }

        // 5. 图片
        JSONObject data = new JSONObject();
        JSONArray order = new JSONArray();
        XSSFDrawing drawing = sheet.getDrawingPatriarch();
        if (drawing != null) {
            int sequence = 0;
            for (XSSFShape shape : drawing.getShapes()) {
                if (!(shape instanceof XSSFPicture)) {
                    continue;
                }
                JSONObject image = readPicture(sheet, (XSSFPicture) shape, unitId, sheetId, "image-" + sheetId + "-" + (++sequence),
                        rowPitches, columnPitches);
                if (image != null) {
                    data.put(image.getString("drawingId"), image);
                    order.add(image.getString("drawingId"));
                }
            }
        }
        if (!data.isEmpty()) {
            drawings.put(sheetId, new JSONObject().fluentPut("data", data).fluentPut("order", order));
        }
        return out;
    }

    /**
     * 文件里设置过宽度、隐藏的最大列号：列信息可能超出有单元格的范围
     */
    private static int lastStyledColumn(XSSFSheet sheet) {
        int last = -1;
        for (org.openxmlformats.schemas.spreadsheetml.x2006.main.CTCols cols : sheet.getCTWorksheet().getColsArray()) {
            for (org.openxmlformats.schemas.spreadsheetml.x2006.main.CTCol col : cols.getColArray()) {
                if (col.isSetWidth() || col.getHidden()) {
                    last = (int) Math.max(last, Math.min(col.getMax() - 1, MAX_COLUMN_INDEX));
                }
            }
        }
        // 整表统一设置的列（到最后一列）不逐列展开，只处理到默认列数
        return last >= MAX_COLUMN_INDEX ? INTERNAL_DEFAULT_COLUMN_COUNT - 1 : last;
    }

    // ========== 单元格 ==========

    /**
     * @return 错误单元格的错误文本，如 #DIV/0!、#N/A；编号不认识时按 #VALUE!
     */
    private static String errorText(XSSFCell cell) {
        try {
            return FormulaError.forInt(cell.getErrorCellValue()).getString();
        } catch (RuntimeException ex) {
            return FormulaError.VALUE.getString(); // 不认识的错误编号
        }
    }

    /**
     * 单元格的数字格式是否带年、月、日的日历日期格式；只有时分秒的时刻、累计时长不算（它们与日期系统无关）
     */
    private static boolean isCalendarFormat(XSSFCell cell) {
        XSSFCellStyle style = cell.getCellStyle();
        String format = style == null ? null : style.getDataFormatString();
        return format != null && DateUtil.isADateFormat(style.getDataFormat(), format) && isCalendarPattern(format);
    }

    /**
     * 按格式符判断日期时间格式是不是日历日期：
     * 1. 引号里的文字、反斜杠转义的字符不是格式符，先去掉
     * 2. 方括号里是时、分、秒的（[h]、[hh]、[m]、[mm]、[s]、[ss]）是累计时长，如 [h]:mm 的 36:00，不是日历日期
     * 3. 其余方括号（颜色、条件、区域）去掉后：有年 y 或日 d 的是日历日期；只有 m 而没有时 h、秒 s 的，m 是月份，也是日历日期；
     *    其余（h:mm、mm:ss 等）是时刻
     */
    static boolean isCalendarPattern(String format) {
        String pattern = format.replaceAll("\"[^\"]*\"", "").replaceAll("\\\\.", "").toLowerCase();
        if (ELAPSED_TIME.matcher(pattern).find()) {
            return false;
        }
        pattern = pattern.replaceAll("\\[[^\\]]*\\]", "");
        if (pattern.indexOf('y') >= 0 || pattern.indexOf('d') >= 0) {
            return true;
        }
        return pattern.indexOf('m') >= 0 && pattern.indexOf('h') < 0 && pattern.indexOf('s') < 0;
    }

    /**
     * 单元格 → 快照的单元格 {v, t, f, p, s, custom}：
     * 1. 公式写 f（带 =），值取文件里缓存的结果，按结果类型写 v、t
     * 2. 值类型 t：2 数值、1 文本、3 逻辑（v 为 1、0）；带分段字体的文本写成文档 p，不写 v
     * 3. 样式写样式表里的编号 s
     *
     * @param date1904 工作簿是否 1904 日期系统，是时日期的序列值换成 1900 系统
     * @return 单元格；空单元格且没有样式时为空对象，调用方不写出
     */
    private static JSONObject readCell(XSSFCell cell, Styles styles, boolean date1904) {
        JSONObject out = new JSONObject();
        // 1. 公式：公式文本与缓存的结果都写出，后面按结果类型取值
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            try {
                out.put("f", "=" + cell.getCellFormula());
            } catch (RuntimeException ex) {
                // 公式文本读不出来（如损坏的共享公式）：只留缓存的结果
            }
            type = cell.getCachedFormulaResultType();
        }
        // 2. 值
        switch (type) {
            case NUMERIC:
                double number = cell.getNumericCellValue();
                if (date1904 && isCalendarFormat(cell)) {
                    // 1904 日期系统的工作簿：日期的序列值比 1900 系统小 1462 天；快照与导出都按 1900 系统，统一换过来
                    number += DATE_1904_OFFSET_DAYS;
                }
                // 整数写成 long，JSON 里不带 .0；超出 double 精确整数范围的仍按小数写
                out.put("v", number == Math.rint(number) && Math.abs(number) < 1e15 ? (Object) (long) number : (Object) number);
                out.put("t", 2);
                break;
            case STRING:
                XSSFRichTextString text = cell.getRichStringCellValue();
                JSONObject document = text == null ? null : richText(text);
                if (document != null) {
                    out.put("p", document);
                } else if (text != null && !text.getString().isEmpty()) {
                    out.put("v", text.getString());
                    out.put("t", 1);
                }
                break;
            case BOOLEAN:
                out.put("v", cell.getBooleanCellValue() ? 1 : 0);
                out.put("t", 3);
                break;
            case ERROR:
                // 错误值：Univer 没有错误这种值类型，值写错误文本，类型记在 custom 里；读取器据此还原成错误单元格，
                // 重算、导出时仍是错误（ISERROR 等为真），不是同样文字的文本
                out.put("v", errorText(cell));
                out.put("t", 1);
                out.put("custom", new JSONObject().fluentPut(KEY_CELL_TYPE_MARK, "e"));
                break;
            default:
                break;
        }
        // 3. 样式：空白但带样式（背景、边框）的单元格也要写出
        String styleId = styles.intern(cell.getCellStyle());
        if (styleId != null) {
            out.put("s", styleId);
        }
        return out;
    }

    /**
     * 带分段字体的文本 → 文档；没有分段字体时返回 null，按普通文本处理
     */
    private static JSONObject richText(XSSFRichTextString text) {
        if (text.numFormattingRuns() <= 1 && !text.hasFormatting()) {
            return null;
        }
        String content = text.getString().replace("\r\n", "\r").replace('\n', '\r');
        if (content.isEmpty()) {
            return null;
        }
        JSONArray textRuns = new JSONArray();
        String raw = text.getString();
        int offset = 0; // \r\n 合并成 \r 后，后面的位置前移
        int rawPosition = 0;
        for (int i = 0; i < text.numFormattingRuns(); i++) {
            int start = text.getIndexOfFormattingRun(i);
            int length = text.getLengthOfFormattingRun(i);
            for (; rawPosition < start && rawPosition < raw.length() - 1; rawPosition++) {
                if (raw.charAt(rawPosition) == '\r' && raw.charAt(rawPosition + 1) == '\n') {
                    offset++;
                }
            }
            int runOffset = 0;
            for (int k = start; k < start + length - 1 && k < raw.length() - 1; k++) {
                if (raw.charAt(k) == '\r' && raw.charAt(k + 1) == '\n') {
                    runOffset++;
                }
            }
            XSSFFont font = text.getFontOfFormattingRun(i);
            JSONObject style = font == null ? new JSONObject() : fontStyle(font);
            if (!style.isEmpty() && length > 0) {
                textRuns.add(new JSONObject().fluentPut("st", start - offset).fluentPut("ed", start - offset + length - runOffset)
                        .fluentPut("ts", style));
            }
        }
        String stream = content + "\r\n";
        JSONArray paragraphs = new JSONArray();
        for (int i = 0; i < stream.length(); i++) {
            if (stream.charAt(i) == '\r') {
                paragraphs.add(new JSONObject().fluentPut("startIndex", i));
            }
        }
        JSONObject body = new JSONObject().fluentPut("dataStream", stream).fluentPut("textRuns", textRuns)
                .fluentPut("paragraphs", paragraphs)
                .fluentPut("sectionBreaks", new JSONArray().fluentAdd(new JSONObject().fluentPut("startIndex", stream.length() - 1)));
        return new JSONObject().fluentPut("id", "d").fluentPut("documentStyle", new JSONObject()).fluentPut("body", body);
    }

    /**
     * 字体 → Univer 的文字样式 {ff, fs, bl, it, st, ul, cl}，单元格样式与富文本的文本段共用
     *
     * @return 样式；只写与缺省不同的项，全是缺省时为空对象
     */
    private static JSONObject fontStyle(XSSFFont font) {
        JSONObject style = new JSONObject();
        // 1. 字体名、字号（磅）
        if (font.getFontName() != null && !font.getFontName().isEmpty()) {
            style.put("ff", font.getFontName());
        }
        if (font.getFontHeightInPoints() > 0) {
            style.put("fs", (int) font.getFontHeightInPoints());
        }
        // 2. 粗体、斜体、删除线、下划线：Univer 用 1 表示开，删除线、下划线是 {s: 1}；下划线不区分单线、双线
        if (font.getBold()) {
            style.put("bl", 1);
        }
        if (font.getItalic()) {
            style.put("it", 1);
        }
        if (font.getStrikeout()) {
            style.put("st", new JSONObject().fluentPut("s", 1));
        }
        if (font.getUnderline() != org.apache.poi.ss.usermodel.Font.U_NONE) {
            style.put("ul", new JSONObject().fluentPut("s", 1));
        }
        // 3. 颜色：黑色是缺省，不写
        String color = rgb(font.getXSSFColor());
        if (color != null && !"#000000".equals(color)) {
            style.put("cl", new JSONObject().fluentPut("rgb", color));
        }
        return style;
    }

    /**
     * @return #RRGGBB；没有颜色、自动色时返回 null
     */
    private static String rgb(XSSFColor color) {
        if (color == null || color.isAuto()) {
            return null;
        }
        // 1. 取 RGB：主题色要按明暗调整（tint）换算；POI 解析不了主题时按没有颜色
        byte[] rgb;
        try {
            rgb = color.getRGBWithTint(); // 主题色带明暗调整
            if (rgb == null) {
                rgb = color.getRGB();
            }
        } catch (RuntimeException ex) {
            return null;
        }
        if (rgb == null || rgb.length < 3) {
            return null;
        }
        // 2. 带透明度时是 ARGB 四个字节，取后三个
        return String.format("#%02x%02x%02x", rgb[rgb.length - 3] & 0xFF, rgb[rgb.length - 2] & 0xFF, rgb[rgb.length - 1] & 0xFF);
    }

    /**
     * 快照的 styles 表：POI 的同一个单元格样式只转换一次，内容相同的共用一个编号
     */
    private static final class Styles {

        /**
         * 样式表：{编号: 样式}，即快照的 styles
         */
        private final JSONObject table = new JSONObject();
        /**
         * POI 单元格样式下标 → 编号；没有内容的样式记 null，不再重复转换
         */
        private final Map<Short, String> byIndex = new HashMap<>();
        /**
         * 样式内容（JSON 文本）→ 编号：POI 里不同下标、内容相同的样式共用一个编号
         */
        private final Map<String, String> byContent = new HashMap<>();

        /**
         * @return 样式编号；样式里没有任何需要写出的内容时返回 null
         */
        private String intern(XSSFCellStyle cellStyle) {
            if (cellStyle == null) {
                return null;
            }
            // 1. 同一个 POI 样式已转换过：直接复用（含 null）
            Short index = cellStyle.getIndex();
            if (byIndex.containsKey(index)) {
                return byIndex.get(index);
            }
            // 2. 转换后按内容去重，新内容按序号分配编号 aj1、aj2…（序号写成 36 进制）
            JSONObject style = convert(cellStyle);
            String id = null;
            if (!style.isEmpty()) {
                String key = JSON.toJSONString(style);
                id = byContent.get(key);
                if (id == null) {
                    id = "aj" + Integer.toString(byContent.size() + 1, 36);
                    byContent.put(key, id);
                    table.put(id, style);
                }
            }
            byIndex.put(index, id);
            return id;
        }

        /**
         * 单元格样式 → Univer 样式：字体、背景、对齐、换行、旋转、数字格式、边框，口径见类注释的「换算口径」
         */
        private static JSONObject convert(XSSFCellStyle cellStyle) {
            JSONObject style = cellStyle.getFont() == null ? new JSONObject() : fontStyle(cellStyle.getFont());
            if (cellStyle.getFillPattern() != FillPatternType.NO_FILL) {
                String bg = rgb(cellStyle.getFillForegroundColorColor());
                if (bg != null) {
                    style.put("bg", new JSONObject().fluentPut("rgb", bg));
                }
            }
            HorizontalAlignment horizontal = cellStyle.getAlignment();
            if (horizontal == HorizontalAlignment.LEFT || horizontal == HorizontalAlignment.CENTER || horizontal == HorizontalAlignment.RIGHT) {
                style.put("ht", horizontal == HorizontalAlignment.LEFT ? 1 : horizontal == HorizontalAlignment.CENTER ? 2 : 3);
            }
            VerticalAlignment vertical = cellStyle.getVerticalAlignment();
            if (vertical == VerticalAlignment.TOP || vertical == VerticalAlignment.CENTER) {
                style.put("vt", vertical == VerticalAlignment.TOP ? 1 : 2);
            }
            style.put("tb", cellStyle.getWrapText() ? 3 : 1);
            // 旋转：0 到 90 是向上的角度，91 到 180 是向下的「值 - 90」度，255 是竖排
            int rotation = cellStyle.getRotation();
            if (rotation == 255) {
                style.put("tr", new JSONObject().fluentPut("a", 0).fluentPut("v", 1));
            } else if (rotation > 0 && rotation <= 180) {
                style.put("tr", new JSONObject().fluentPut("a", rotation <= 90 ? -rotation : rotation - 90));
            }
            String format = cellStyle.getDataFormatString();
            if (format != null && !format.isEmpty() && !"General".equalsIgnoreCase(format)) {
                style.put("n", new JSONObject().fluentPut("pattern", format));
            }
            JSONObject borders = new JSONObject();
            border(borders, "l", cellStyle.getBorderLeft(), cellStyle.getLeftBorderXSSFColor());
            border(borders, "r", cellStyle.getBorderRight(), cellStyle.getRightBorderXSSFColor());
            border(borders, "t", cellStyle.getBorderTop(), cellStyle.getTopBorderXSSFColor());
            border(borders, "b", cellStyle.getBorderBottom(), cellStyle.getBottomBorderXSSFColor());
            if (!borders.isEmpty()) {
                style.put("bd", borders);
            }
            return style;
        }

        /**
         * 一条边框写进 bd：{s 线型编号, cl {rgb}}
         *
         * @param side 边：l 左、r 右、t 上、b 下
         */
        private static void border(JSONObject borders, String side, BorderStyle style, XSSFColor color) {
            // 没有边框（NONE）不写
            Integer code = BORDER_STYLES.get(style);
            if (code == null) {
                return;
            }
            // 没有颜色、自动色时按黑色，同 Excel 的显示
            String rgb = rgb(color);
            borders.put(side, new JSONObject().fluentPut("s", code)
                    .fluentPut("cl", new JSONObject().fluentPut("rgb", rgb == null ? "#000000" : rgb)));
        }

    }

    // ========== 图片 ==========

    /**
     * 图片 → 浮动图片：内容嵌入为 data 地址。位置是导出（AjXlsExportUtil#writeImage）的反方向：
     * 起点取锚点在所在格里的比例，乘以快照里这一格的间距；大小取锚点起止之间在文件的列宽、行高上的实际距离
     *
     * @return 绘图项；格式不支持（只读 PNG、JPEG、GIF）或锚点不完整时返回 null
     */
    private static JSONObject readPicture(XSSFSheet sheet, XSSFPicture picture, String unitId, String sheetId, String id,
                                          TreeMap<Integer, Integer> rowPitches, TreeMap<Integer, Integer> columnPitches) {
        XSSFPictureData data = picture.getPictureData();
        XSSFClientAnchor anchor = picture.getClientAnchor();
        String mime = data == null ? null : data.getMimeType();
        if (anchor == null || mime == null || !(mime.equals(ContentTypeEnum.PNG.getType())
                || mime.equals(ContentTypeEnum.JPEG.getType()) || mime.equals(ContentTypeEnum.GIF.getType()))) {
            return null;
        }
        // 1. 起点：所在格及格内偏移
        int column = anchor.getCol1();
        int row = anchor.getRow1();
        long columnEmu = columnEmu(sheet, column);
        long rowEmu = rowEmu(sheet, row);
        double columnOffset = columnEmu <= 0 ? 0 : Math.min(1, anchor.getDx1() / (double) columnEmu) * pitch(columnPitches, column, INTERNAL_DEFAULT_COLUMN_WIDTH + 1);
        double rowOffset = rowEmu <= 0 ? 0 : Math.min(1, anchor.getDy1() / (double) rowEmu) * pitch(rowPitches, row, INTERNAL_DEFAULT_ROW_HEIGHT + 1);
        double left = offset(columnPitches, column, INTERNAL_DEFAULT_COLUMN_WIDTH + 1) + columnOffset;
        double top = offset(rowPitches, row, INTERNAL_DEFAULT_ROW_HEIGHT + 1) + rowOffset;
        // 2. 大小：起止之间在文件里的实际距离
        long widthEmu = anchor.getDx2() - anchor.getDx1();
        for (int c = column; c < anchor.getCol2(); c++) {
            widthEmu += columnEmu(sheet, c);
        }
        long heightEmu = anchor.getDy2() - anchor.getDy1();
        for (int r = row; r < anchor.getRow2(); r++) {
            heightEmu += rowEmu(sheet, r);
        }
        double width = widthEmu / (double) Units.EMU_PER_PIXEL;
        double height = heightEmu / (double) Units.EMU_PER_PIXEL;
        if (width <= 0 || height <= 0) {
            return null;
        }
        double right = left + width;
        double bottom = top + height;
        // 3. 锚点：终点按像素大小在快照的行列上走出。起点偏移与大小不取整，再导出时锚点才能分毫不差
        double[] toColumn = locate(columnPitches, right, INTERNAL_DEFAULT_COLUMN_WIDTH + 1, MAX_COLUMN_INDEX);
        double[] toRow = locate(rowPitches, bottom, INTERNAL_DEFAULT_ROW_HEIGHT + 1, MAX_ROW_INDEX);
        JSONObject position = new JSONObject()
                .fluentPut("from", new JSONObject().fluentPut("column", column).fluentPut("columnOffset", columnOffset)
                        .fluentPut("row", row).fluentPut("rowOffset", rowOffset))
                .fluentPut("to", new JSONObject().fluentPut("column", (int) toColumn[0]).fluentPut("columnOffset", round(toColumn[1]))
                        .fluentPut("row", (int) toRow[0]).fluentPut("rowOffset", round(toRow[1])));
        JSONObject drawing = new JSONObject().fluentPut("unitId", unitId).fluentPut("subUnitId", sheetId).fluentPut("drawingId", id)
                .fluentPut("drawingType", DRAWING_TYPE_IMAGE).fluentPut("imageSourceType", "BASE64")
                .fluentPut("source", "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(data.getData()))
                .fluentPut("transform", new JSONObject().fluentPut("left", round(left + 46)).fluentPut("top", round(top + 20))
                        .fluentPut("width", width).fluentPut("height", height)
                        .fluentPut("angle", 0).fluentPut("flipX", false).fluentPut("flipY", false).fluentPut("skewX", 0).fluentPut("skewY", 0))
                .fluentPut("sheetTransform", position).fluentPut("axisAlignSheetTransform", copy(position));
        JSONObject srcRect = srcRect(picture, width, height);
        if (srcRect != null) {
            drawing.put("srcRect", srcRect);
        }
        return drawing;
    }

    /**
     * 图片的裁剪：文件里是四边各裁掉整张图的比例（十万分之一），锚点是裁剪后的可见区域；
     * 快照里是整张图在四边各超出可见区域的像素，见 AjUniverSnapshotReader 读图片处。没有裁剪时返回 null
     */
    private static JSONObject srcRect(XSSFPicture picture, double width, double height) {
        CTBlipFillProperties fill = picture.getCTPicture().getBlipFill();
        if (fill == null || !fill.isSetSrcRect()) {
            return null;
        }
        CTRelativeRect rect = fill.getSrcRect();
        double l = rect.isSetL() ? POIXMLUnits.parsePercent(rect.xgetL()) / 100_000d : 0;
        double t = rect.isSetT() ? POIXMLUnits.parsePercent(rect.xgetT()) / 100_000d : 0;
        double r = rect.isSetR() ? POIXMLUnits.parsePercent(rect.xgetR()) / 100_000d : 0;
        double b = rect.isSetB() ? POIXMLUnits.parsePercent(rect.xgetB()) / 100_000d : 0;
        if (l < 0 || t < 0 || r < 0 || b < 0 || l + r >= 1 || t + b >= 1 || (l == 0 && t == 0 && r == 0 && b == 0)) {
            return null;
        }
        double fullWidth = width / (1 - l - r);
        double fullHeight = height / (1 - t - b);
        return new JSONObject().fluentPut("left", round(fullWidth * l)).fluentPut("top", round(fullHeight * t))
                .fluentPut("right", round(fullWidth * r)).fluentPut("bottom", round(fullHeight * b));
    }

    /**
     * 第 index 格左（上）边的像素位置：前面各格的整格间距之和，没有显式长度的按默认
     */
    private static double offset(TreeMap<Integer, Integer> pitches, int index, int defaultPitch) {
        double offset = (double) index * defaultPitch;
        for (Map.Entry<Integer, Integer> entry : pitches.headMap(index, false).entrySet()) {
            offset += entry.getValue() - defaultPitch;
        }
        return offset;
    }

    private static int pitch(TreeMap<Integer, Integer> pitches, int index, int defaultPitch) {
        Integer pitch = pitches.get(index);
        return pitch == null ? defaultPitch : pitch;
    }

    /**
     * 像素位置所在的格及格内偏移：{格下标, 偏移}
     */
    private static double[] locate(TreeMap<Integer, Integer> pitches, double position, int defaultPitch, int maxIndex) {
        double start = 0;
        for (int index = 0; index < maxIndex; index++) {
            int pitch = pitch(pitches, index, defaultPitch);
            if (position < start + pitch) {
                return new double[]{index, Math.max(0, position - start)};
            }
            start += pitch;
        }
        return new double[]{maxIndex, 0};
    }

    /**
     * 文件里一列的宽度（EMU），同 AjXlsExportUtil#columnWidthEmu
     */
    private static long columnEmu(XSSFSheet sheet, int column) {
        return Math.round(sheet.getColumnWidthInPixels(column) * Units.EMU_PER_PIXEL);
    }

    /**
     * 文件里一行的高度（EMU），同 AjXlsExportUtil#rowHeightEmu
     */
    private static long rowEmu(XSSFSheet sheet, int rowIndex) {
        Row row = sheet.getRow(rowIndex);
        float points = row != null ? row.getHeightInPoints() : sheet.getDefaultRowHeightInPoints();
        return Math.round(points * Units.EMU_PER_POINT);
    }

}
