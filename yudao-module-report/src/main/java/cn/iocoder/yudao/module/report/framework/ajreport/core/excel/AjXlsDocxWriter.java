package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.hutool.core.util.StrUtil;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.common.usermodel.PictureType;
import org.apache.poi.openxml4j.exceptions.InvalidFormatException;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Color;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.util.Units;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFPictureData;
import org.apache.poi.xssf.usermodel.XSSFRichTextString;
import org.apache.poi.xssf.usermodel.XSSFShape;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.TableRowHeightRule;
import org.apache.poi.xwpf.usermodel.UnderlinePatterns;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFPicture;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.openxmlformats.schemas.drawingml.x2006.main.CTPoint2D;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.CTAnchor;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.CTEffectExtent;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.CTInline;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.STRelFromH;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.STRelFromV;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBody;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTDrawing;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageMar;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblGrid;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblWidth;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcBorders;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STMerge;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STPageOrientation;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblLayoutType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblWidth;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_EXCEL_EXPORT_FAILED;

/**
 * 用 POI XWPF 把工作簿的第一个工作表写成 Word（docx）里可编辑的表格
 *
 * 芋道新增：AJ-Report 只导出 xlsx、PDF；产品行为参考积木报表的「导出 Word」（预览页对同一份报表选 Word，服务端生成 docx），独立实现。
 * 工作簿同 PDF 由 {@link AjXlsExportUtil#buildDocxWorkbook} 按展开后的数据构建，样式、公式结果、图片都取自它
 *
 * 版面：
 * 1. 范围同 PDF（见 {@link AjXlsPdfWriter}）：只写第一个工作表，行数、列数取已用区域（各行物理列数的最大值），另含合并区域、插入的图片覆盖到的单元格；
 *    隐藏的行（Excel 报表按条件隐藏的行）不写
 * 2. 纸张 A4，方向同 PDF：第一个工作表的页面设置是横向时（查看设置选了横向）为 A4 横向；页边距 36 磅同 PDF；超出一页时由 Word 分页，一行不跨页
 * 3. 列宽、行高取工作簿的，同导出的 xlsx（由预览的 columnlen、rowlen 换算，见 AjXlsExportUtil#setColumnAndRow），表格固定布局：
 *    总宽超过可用宽度时各列按比例缩到一页宽（同 xlsx 页面设置的宽度缩放到一页），不超过时保持原宽；
 *    行高是最小值，文字放不下时由 Word 撑高，不截断
 * 4. 单元格：显示文本同 PDF（公式取 POI 计算后的缓存值，按值格式格式化）；字体、字号、颜色、粗体、斜体、下划线、删除线、富文本各段的字体，
 *    背景色、水平与垂直对齐、四边边框、合并（跨列、跨行）按工作簿样式写入；文字里的换行（\r\n、\n、\r）写成换行符；
 *    没有指定水平对齐时数字靠右、布尔值与错误值居中、其他靠左（同 Excel、预览）
 * 5. 图片：插入的图片（读取同 xlsx，见 AjXlsExportUtil#writeImages）放在锚点左上角所在的单元格里，浮于文字上方，格内偏移、大小按锚点换算，
 *    列宽缩放时同比缩放；裁剪比例保留
 *
 * 不支持（能力边界，不与积木报表的 Word 导出完全对齐）：
 * 1. 图表不写：xlsx 里的原生图表引用工作表的数据区域，Word 里需要另建图表与数据，没有实现
 * 2. 只写第一个工作表；文字旋转、不换行文字溢出到相邻空白单元格、条件格式、冻结不还原，Word 里文字总按列宽换行
 * 3. 字体按名称写入，由打开文档的 Word、WPS 取用；本机没有该字体时由其替换
 *
 * @author 芋道源码
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AjXlsDocxWriter {

    /**
     * A4 纸张的宽，单位：twip（1/20 磅）；210 毫米
     */
    private static final int A4_WIDTH = 11906;
    /**
     * A4 纸张的高，单位：twip；297 毫米。横向时与宽互换
     */
    private static final int A4_HEIGHT = 16838;
    /**
     * 页边距，单位：twip；36 磅，同 PDF
     */
    private static final int MARGIN = 720;
    /**
     * 单元格左、右内边距，单位：twip；2 磅，同 PDF
     */
    private static final int CELL_PADDING = 40;
    /**
     * 每像素的 twip 数：96 DPI 下 1 像素 = 0.75 磅 = 15 twip
     */
    private static final int TWIPS_PER_PIXEL = 15;

    /**
     * 把工作簿的第一个工作表写成 docx
     *
     * @param workbook 工作簿，只写第一个工作表；公式按全部工作表计算后写入缓存值
     * @return docx 内容
     */
    public static byte[] write(XSSFWorkbook workbook) {
        // 公式先按展开后的数据计算，写出时只读缓存值，同 PDF
        AjXlsExportUtil.evaluateFormulas(workbook);
        try (XWPFDocument document = new XWPFDocument()) {
            new Renderer(workbook, document).render();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw exception(AJ_EXCEL_EXPORT_FAILED, ex.getMessage());
        }
    }

    /**
     * 一次写出的状态：已用区域、可见的行列、列宽、合并区域
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class Renderer {

        /**
         * 工作簿
         */
        private final XSSFWorkbook workbook;
        /**
         * Word 文档
         */
        private final XWPFDocument document;
        /**
         * 单元格显示文本的格式化器，同 PDF
         */
        private final DataFormatter formatter = AjXlsExportUtil.newFormulaResultFormatter();

        /**
         * 写出的工作表：第一个工作表
         */
        private XSSFSheet sheet;
        /**
         * 可见的行号，升序；隐藏的行不写
         */
        private final List<Integer> rows = new ArrayList<>();
        /**
         * 可见的列号，升序；隐藏的列不写
         */
        private final List<Integer> columns = new ArrayList<>();
        /**
         * 各可见列的宽度，单位：twip，已按页宽缩放；下标同 {@link #columns}
         */
        private int[] columnTwips;
        /**
         * 列宽的缩放比例：总宽超过可用宽度时小于 1
         */
        private double scale = 1;
        /**
         * 单元格位置 -> 所在的合并区域
         */
        private final Map<Long, CellRangeAddress> regions = new HashMap<>();
        /**
         * 单元格位置 -> 写出的 Word 单元格；被合并覆盖的位置指向合并后的单元格。放图片用，没有图片时不记
         */
        private final Map<Long, XWPFTableCell> tableCells = new HashMap<>();
        /**
         * 第一个工作表插入的图片（不含图表）
         */
        private List<XSSFPicture> pictures = Collections.emptyList();

        /**
         * 写第一个工作表：计算已用区域与列宽，逐行写表格、放图片，最后设置纸张
         */
        private void render() {
            // 1. 已用区域；空表输出一张空白 A4
            sheet = workbook.getNumberOfSheets() > 0 ? workbook.getSheetAt(0) : null;
            boolean landscape = sheet != null && sheet.getPrintSetup().getLandscape();
            int pageWidth = landscape ? A4_HEIGHT : A4_WIDTH;
            computeUsedRange();
            if (rows.isEmpty() || columns.isEmpty()) {
                document.createParagraph();
                setPage(landscape);
                return;
            }
            // 2. 列宽：超过可用宽度时按比例缩到一页宽
            computeColumnWidths(pageWidth - 2 * MARGIN);
            // 3. 表格、图片
            writeTable();
            writePictures();
            // 4. 纸张：放在正文之后，sectPr 是 body 的最后一个元素
            setPage(landscape);
        }

        // ---------- 版面计算 ----------

        /**
         * 计算已用区域与其中可见的行列：行数、列数取各行物理列数的最大值（同 PDF），另含合并区域与图片覆盖到的单元格；隐藏的行不写
         */
        private void computeUsedRange() {
            if (sheet == null) {
                return;
            }
            // 1. 单元格
            int rowCount = 0;
            int colCount = 0;
            for (Row row : sheet) {
                rowCount = Math.max(rowCount, row.getRowNum() + 1);
                if (row.getLastCellNum() > 0) {
                    colCount = Math.max(colCount, row.getLastCellNum());
                }
            }
            // 2. 合并区域
            for (CellRangeAddress region : sheet.getMergedRegions()) {
                rowCount = Math.max(rowCount, region.getLastRow() + 1);
                colCount = Math.max(colCount, region.getLastColumn() + 1);
                for (int r = region.getFirstRow(); r <= region.getLastRow(); r++) {
                    for (int c = region.getFirstColumn(); c <= region.getLastColumn(); c++) {
                        regions.put(key(r, c), region);
                    }
                }
            }
            // 3. 图片：右下角落在格子起点（偏移为 0）时不占那一格
            pictures = listPictures();
            for (XSSFPicture picture : pictures) {
                XSSFClientAnchor anchor = picture.getClientAnchor();
                rowCount = Math.max(rowCount, anchor.getDy2() > 0 ? anchor.getRow2() + 1 : anchor.getRow2());
                colCount = Math.max(colCount, anchor.getDx2() > 0 ? anchor.getCol2() + 1 : anchor.getCol2());
            }
            // 4. 可见的行列
            for (int r = 0; r < rowCount; r++) {
                Row row = sheet.getRow(r);
                if (row == null || !row.getZeroHeight()) {
                    rows.add(r);
                }
            }
            for (int c = 0; c < colCount; c++) {
                if (!sheet.isColumnHidden(c)) {
                    columns.add(c);
                }
            }
        }

        /**
         * 各可见列的宽度：取工作簿的列宽（像素），总宽超过可用宽度时按比例缩小
         */
        private void computeColumnWidths(int usableWidth) {
            columnTwips = new int[columns.size()];
            long total = 0;
            for (int i = 0; i < columns.size(); i++) {
                columnTwips[i] = Math.max(1, Math.round(sheet.getColumnWidthInPixels(columns.get(i)) * TWIPS_PER_PIXEL));
                total += columnTwips[i];
            }
            if (total > usableWidth) {
                scale = (double) usableWidth / total;
                for (int i = 0; i < columnTwips.length; i++) {
                    columnTwips[i] = Math.max(1, (int) Math.floor(columnTwips[i] * scale));
                }
            }
        }

        // ---------- 表格 ----------

        /**
         * 写表格：固定列宽、无默认边框（同 Excel 打印不画网格线），逐行写可见的单元格
         */
        private void writeTable() {
            // 1. 表格属性：总宽、固定布局、去掉默认边框、单元格内边距
            XWPFTable table = document.createTable();
            table.removeRow(0);
            table.removeBorders();
            table.setCellMargins(0, CELL_PADDING, 0, CELL_PADDING);
            CTTblPr tblPr = table.getCTTbl().getTblPr();
            CTTblWidth tblWidth = tblPr.isSetTblW() ? tblPr.getTblW() : tblPr.addNewTblW();
            tblWidth.setType(STTblWidth.DXA);
            tblWidth.setW(BigInteger.valueOf(Arrays.stream(columnTwips).asLongStream().sum()));
            (tblPr.isSetTblLayout() ? tblPr.getTblLayout() : tblPr.addNewTblLayout()).setType(STTblLayoutType.FIXED);
            // 2. 列宽
            CTTblGrid grid = table.getCTTbl().getTblGrid() != null ? table.getCTTbl().getTblGrid() : table.getCTTbl().addNewTblGrid();
            while (grid.sizeOfGridColArray() > 0) {
                grid.removeGridCol(0);
            }
            for (int width : columnTwips) {
                grid.addNewGridCol().setW(BigInteger.valueOf(width));
            }
            // 3. 逐行写
            for (int i = 0; i < rows.size(); i++) {
                writeRow(table.insertNewTableRow(i), rows.get(i));
            }
        }

        /**
         * 写一行：行高为最小值、不跨页；合并区域只在左上角写一个跨列单元格，下面的行写跨行的续格
         */
        private void writeRow(XWPFTableRow tableRow, int r) {
            Row row = sheet.getRow(r);
            float points = row != null ? row.getHeightInPoints() : sheet.getDefaultRowHeightInPoints();
            tableRow.setHeight(Math.max(1, Math.round(points * 20)));
            tableRow.setHeightRule(TableRowHeightRule.AT_LEAST);
            tableRow.setCantSplitRow(true);
            for (int i = 0; i < columns.size(); i++) {
                int c = columns.get(i);
                CellRangeAddress region = regions.get(key(r, c));
                // 1. 被合并覆盖、不在左边第一列的格子由跨列单元格占位
                if (region != null && c != firstVisible(columns, region.getFirstColumn(), region.getLastColumn())) {
                    continue;
                }
                // 2. 跨列数、宽度
                int span = 1;
                int width = columnTwips[i];
                while (region != null && i + span < columns.size() && columns.get(i + span) <= region.getLastColumn()) {
                    width += columnTwips[i + span];
                    span++;
                }
                // 3. 写单元格：合并区域的内容、背景取左上角，跨行时下面的行是续格
                boolean restart = region == null || r == firstVisible(rows, region.getFirstRow(), region.getLastRow());
                Cell source = region == null ? cell(r, c) : cell(region.getFirstRow(), region.getFirstColumn());
                int lastColumn = columns.get(i + span - 1);
                XWPFTableCell tableCell = tableRow.createCell();
                writeCellProperties(tableCell, region, restart, span, width, source, r, c, lastColumn);
                if (restart && source != null) {
                    writeText(tableCell.getParagraphs().get(0), source);
                }
                for (int k = 0; k < span && !pictures.isEmpty(); k++) {
                    tableCells.put(key(r, columns.get(i + k)), tableCell);
                }
            }
        }

        /**
         * 单元格属性：宽度、跨列、跨行、背景、垂直对齐、四边边框
         *
         * @param source     提供内容、背景、对齐的单元格（合并区域的左上角）；可为 null
         * @param r          所在行
         * @param c          左边第一列，左、上、下边框取它的样式
         * @param lastColumn 右边最后一列，右边框取它的样式
         */
        private void writeCellProperties(XWPFTableCell tableCell, CellRangeAddress region, boolean restart, int span, int width,
                                         Cell source, int r, int c, int lastColumn) {
            // 1. 宽度：跨列时是各列之和，固定布局下 Word 按它排版
            CTTcPr tcPr = tableCell.getCTTc().isSetTcPr() ? tableCell.getCTTc().getTcPr() : tableCell.getCTTc().addNewTcPr();
            CTTblWidth tcWidth = tcPr.addNewTcW();
            tcWidth.setType(STTblWidth.DXA);
            tcWidth.setW(BigInteger.valueOf(width));
            // 2. 合并：跨列用 gridSpan；跨行用 vMerge，区域第一个可见行 restart，下面的行 continue
            if (span > 1) {
                tcPr.addNewGridSpan().setVal(BigInteger.valueOf(span));
            }
            if (region != null && region.getFirstRow() != region.getLastRow()) {
                tcPr.addNewVMerge().setVal(restart ? STMerge.RESTART : STMerge.CONTINUE);
            }
            // 3. 背景、垂直对齐：取合并区域左上角的样式
            CellStyle sourceStyle = source != null ? source.getCellStyle() : null;
            if (sourceStyle != null) {
                String fill = fillColor(sourceStyle);
                if (fill != null) {
                    tableCell.setColor(fill);
                }
                tableCell.setVerticalAlignment(verticalAlignment(sourceStyle.getVerticalAlignment()));
            }
            // 4. 边框：左、上、下取左边第一格，右取右边最后一格；两格都没有时不写，表格本身已去掉默认边框
            XSSFCellStyle style = styleAt(r, c);
            XSSFCellStyle rightStyle = lastColumn == c ? style : styleAt(r, lastColumn);
            if (style == null && rightStyle == null) {
                return;
            }
            CTTcBorders borders = tcPr.addNewTcBorders();
            if (style != null) {
                setBorder(borders.addNewTop(), style.getBorderTop(), style.getTopBorderXSSFColor());
                setBorder(borders.addNewLeft(), style.getBorderLeft(), style.getLeftBorderXSSFColor());
                setBorder(borders.addNewBottom(), style.getBorderBottom(), style.getBottomBorderXSSFColor());
            }
            if (rightStyle != null) {
                setBorder(borders.addNewRight(), rightStyle.getBorderRight(), rightStyle.getRightBorderXSSFColor());
            }
        }

        /**
         * 写单元格文本：普通文本整段用单元格字体；富文本各段用自己的字体，没有字体的段用单元格字体
         */
        private void writeText(XWPFParagraph paragraph, Cell cell) {
            // 1. 段落：对齐，段前段后不留空
            paragraph.setAlignment(horizontalAlignment(cell));
            paragraph.setSpacingBefore(0);
            paragraph.setSpacingAfter(0);
            XSSFFont cellFont = ((XSSFCellStyle) cell.getCellStyle()).getFont();
            // 2. 富文本：按格式段写
            if (cell.getCellType() == CellType.STRING && cell.getRichStringCellValue() instanceof XSSFRichTextString) {
                XSSFRichTextString rich = (XSSFRichTextString) cell.getRichStringCellValue();
                String text = rich.getString();
                if (rich.numFormattingRuns() > 0 && text != null) {
                    int first = rich.getIndexOfFormattingRun(0);
                    if (first > 0) {
                        writeRuns(paragraph, text.substring(0, first), cellFont);
                    }
                    for (int i = 0; i < rich.numFormattingRuns(); i++) {
                        int start = rich.getIndexOfFormattingRun(i);
                        int end = Math.min(text.length(), start + rich.getLengthOfFormattingRun(i));
                        XSSFFont font = rich.getFontOfFormattingRun(i);
                        writeRuns(paragraph, text.substring(start, end), font != null ? font : cellFont);
                    }
                    return;
                }
            }
            // 3. 普通文本：显示文本同 PDF
            writeRuns(paragraph, displayText(cell), cellFont);
        }

        /**
         * 按换行拆成多段写入，段间写换行符：同一段落里用软换行（w:br），不拆成多个段落，单元格行高与对齐保持一致
         */
        private void writeRuns(XWPFParagraph paragraph, String text, XSSFFont font) {
            if (StrUtil.isEmpty(text)) {
                return;
            }
            // limit 为 -1：保留末尾的空行，"a\n" 写成 a 加一个换行
            String[] lines = sanitize(text).split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                // 空行也建 run 并带字体：换行符的高度按这一行的字号算
                XWPFRun run = paragraph.createRun();
                applyFont(run, font);
                if (!lines[i].isEmpty()) {
                    run.setText(lines[i]);
                }
                if (i < lines.length - 1) {
                    run.addBreak();
                }
            }
        }

        /**
         * 字体：名称（中文字体名同时写入东亚字体，西文字体名只写西文字体，中文由 Word 用默认东亚字体显示）、字号、颜色、粗体、斜体、删除线、下划线
         */
        private void applyFont(XWPFRun run, XSSFFont font) {
            if (font == null) {
                return;
            }
            // 1. 字体名：纯 ASCII 的视为西文字体，只写 ascii、hAnsi、cs；否则 setFontFamily 一并写入东亚字体
            String name = font.getFontName();
            if (StrUtil.isNotBlank(name)) {
                if (name.chars().allMatch(ch -> ch < 128)) {
                    run.setFontFamily(name, XWPFRun.FontCharRange.ascii);
                    run.setFontFamily(name, XWPFRun.FontCharRange.hAnsi);
                    run.setFontFamily(name, XWPFRun.FontCharRange.cs);
                } else {
                    run.setFontFamily(name);
                }
            }
            // 2. 字号：POI 的字高单位是 1/20 磅
            if (font.getFontHeight() > 0) {
                run.setFontSize(font.getFontHeight() / 20d);
            }
            // 3. 颜色、粗体、斜体、删除线：只写「有」的，没有时沿用 Word 默认
            String color = hex(font.getXSSFColor());
            if (color != null) {
                run.setColor(color);
            }
            if (font.getBold()) {
                run.setBold(true);
            }
            if (font.getItalic()) {
                run.setItalic(true);
            }
            if (font.getStrikeout()) {
                run.setStrikeThrough(true);
            }
            // 4. 下划线：双线（含会计用双线）写双线，其他各种下划线都写单线
            byte underline = font.getUnderline();
            if (underline == org.apache.poi.ss.usermodel.Font.U_DOUBLE || underline == org.apache.poi.ss.usermodel.Font.U_DOUBLE_ACCOUNTING) {
                run.setUnderline(UnderlinePatterns.DOUBLE);
            } else if (underline != org.apache.poi.ss.usermodel.Font.U_NONE) {
                run.setUnderline(UnderlinePatterns.SINGLE);
            }
        }

        /**
         * @return 单元格的显示文本，公式取已计算的缓存值，同 PDF
         */
        private String displayText(Cell cell) {
            try {
                return formatter.formatCellValue(cell);
            } catch (RuntimeException ex) {
                return cell.toString();
            }
        }

        // ---------- 图片 ----------

        /**
         * @return 工作表插入的图片，不含图表
         */
        private List<XSSFPicture> listPictures() {
            XSSFDrawing drawing = sheet.getDrawingPatriarch();
            if (drawing == null) {
                return Collections.emptyList();
            }
            List<XSSFPicture> result = new ArrayList<>();
            for (XSSFShape shape : drawing.getShapes()) {
                if (shape instanceof XSSFPicture && ((XSSFPicture) shape).getClientAnchor() != null) {
                    result.add((XSSFPicture) shape);
                }
            }
            return result;
        }

        /**
         * 放图片：单张失败时跳过并记日志，不中断导出
         */
        private void writePictures() {
            int index = 0;
            for (XSSFPicture picture : pictures) {
                index++;
                try {
                    writePicture(picture, index);
                } catch (IOException | InvalidFormatException | RuntimeException ex) {
                    log.warn("[writePictures][工作表({}) 第 {} 张图片写入 Word 失败，已跳过：{}]", sheet.getSheetName(), index, ex.getMessage());
                }
            }
        }

        /**
         * 放一张图片：浮在锚点左上角所在的单元格里，格内偏移、大小按锚点在列宽、行高上换算，列宽缩放时同比缩放
         */
        private void writePicture(XSSFPicture picture, int index) throws IOException, InvalidFormatException {
            // 1. 图片格式：只有 PNG、JPEG、GIF，同 xlsx
            XSSFPictureData data = picture.getPictureData();
            PictureType type = data == null ? null : pictureType(data.getPictureType());
            if (type == null) {
                return;
            }
            // 2. 大小：按锚点在列宽、行高上量出，单位 EMU
            XSSFClientAnchor anchor = picture.getClientAnchor();
            long width = columnsEmu(anchor.getCol1(), anchor.getCol2()) - anchor.getDx1() + anchor.getDx2();
            long height = rowsEmu(anchor.getRow1(), anchor.getRow2()) - anchor.getDy1() + anchor.getDy2();
            if (width <= 0 || height <= 0) {
                return;
            }
            // 3. 所在单元格：左上角在隐藏行时顺延到下一个可见行；在合并区域里时放在合并后的单元格，偏移加上区域内前面的行列
            int row = anchor.getRow1();
            long dy = anchor.getDy1();
            while (row < sheet.getLastRowNum() + 1 && isHidden(row)) {
                row++;
                dy = 0;
            }
            int col = anchor.getCol1();
            long dx = anchor.getDx1();
            CellRangeAddress region = regions.get(key(row, col));
            if (region != null) {
                int firstRow = firstVisible(rows, region.getFirstRow(), region.getLastRow());
                dx += columnsEmu(region.getFirstColumn(), col);
                dy += rowsEmu(firstRow, row);
                row = firstRow;
                col = firstVisible(columns, region.getFirstColumn(), region.getLastColumn());
            }
            XWPFTableCell tableCell = tableCells.get(key(row, col));
            if (tableCell == null) {
                return;
            }
            // 4. 插入图片，再改成浮动：相对单元格定位、不环绕文字
            XWPFRun run = tableCell.getParagraphs().get(0).createRun();
            XWPFPicture docxPicture = run.addPicture(new ByteArrayInputStream(data.getData()), type, "image" + index,
                    (int) Math.round(width * scale), (int) Math.round(height * scale));
            if (picture.getCTPicture().getBlipFill() != null && picture.getCTPicture().getBlipFill().isSetSrcRect()) {
                docxPicture.getCTPicture().getBlipFill().setSrcRect(picture.getCTPicture().getBlipFill().getSrcRect());
            }
            toFloating(run, Math.round(dx * scale), dy, index);
        }

        /**
         * 把 run 里的嵌入图片改成浮动图片：相对单元格（layoutInCell）定位，浮于文字上方
         *
         * @param x 相对单元格左边的偏移，单位 EMU
         * @param y 相对单元格首段顶部的偏移，单位 EMU
         */
        private void toFloating(XWPFRun run, long x, long y, int index) {
            // 1. addPicture 生成的是嵌入（wp:inline）图片，在同一个 drawing 里新建浮动锚点（wp:anchor）
            CTDrawing drawing = run.getCTR().getDrawingArray(0);
            CTInline inline = drawing.getInlineArray(0);
            CTAnchor anchor = drawing.addNewAnchor();
            // 2. 锚点属性：与文字无间距，层叠顺序按图片序号，浮于文字上方，随单元格定位，允许图片互相重叠
            anchor.setDistT(0);
            anchor.setDistB(0);
            anchor.setDistL(0);
            anchor.setDistR(0);
            anchor.setSimplePos2(false);
            anchor.setRelativeHeight(index);
            anchor.setBehindDoc(false);
            anchor.setLocked(false);
            anchor.setLayoutInCell(true);
            anchor.setAllowOverlap(true);
            // 3. 位置：simplePos 是 schema 必填项、不启用；水平相对单元格（layoutInCell 下 column 即单元格），垂直相对所在段落
            CTPoint2D simplePos = anchor.addNewSimplePos();
            simplePos.setX(0L);
            simplePos.setY(0L);
            anchor.addNewPositionH().setRelativeFrom(STRelFromH.COLUMN);
            anchor.getPositionH().setPosOffset((int) x);
            anchor.addNewPositionV().setRelativeFrom(STRelFromV.PARAGRAPH);
            anchor.getPositionV().setPosOffset((int) y);
            // 4. 大小、图形取自嵌入图片；不环绕文字（wrapNone），最后删掉嵌入图片
            anchor.setExtent(inline.getExtent());
            CTEffectExtent effectExtent = anchor.addNewEffectExtent();
            effectExtent.setL(0L);
            effectExtent.setT(0L);
            effectExtent.setR(0L);
            effectExtent.setB(0L);
            anchor.addNewWrapNone();
            anchor.setDocPr(inline.getDocPr());
            anchor.getDocPr().setId(index); // 文档内唯一，不沿用 addPicture 的 0
            anchor.addNewCNvGraphicFramePr();
            anchor.setGraphic(inline.getGraphic());
            drawing.removeInline(0);
        }

        /**
         * @return [from, to) 列的总宽，单位 EMU；隐藏的列不计
         */
        private long columnsEmu(int from, int to) {
            long total = 0;
            for (int c = from; c < to; c++) {
                if (!sheet.isColumnHidden(c)) {
                    total += Math.round(sheet.getColumnWidthInPixels(c) * Units.EMU_PER_PIXEL);
                }
            }
            return total;
        }

        /**
         * @return [from, to) 行的总高，单位 EMU；隐藏的行不计
         */
        private long rowsEmu(int from, int to) {
            long total = 0;
            for (int r = from; r < to; r++) {
                if (isHidden(r)) {
                    continue;
                }
                Row row = sheet.getRow(r);
                float points = row != null ? row.getHeightInPoints() : sheet.getDefaultRowHeightInPoints();
                total += Math.round(points * Units.EMU_PER_POINT);
            }
            return total;
        }

        // ---------- 纸张 ----------

        /**
         * 纸张 A4、方向同 PDF，页边距同 PDF
         */
        private void setPage(boolean landscape) {
            // 1. 纸张：横向时宽高互换，并标记 orient，否则 Word 仍按纵向显示页面方向
            CTBody body = document.getDocument().getBody();
            CTSectPr sectPr = body.isSetSectPr() ? body.getSectPr() : body.addNewSectPr();
            CTPageSz pageSize = sectPr.isSetPgSz() ? sectPr.getPgSz() : sectPr.addNewPgSz();
            pageSize.setW(BigInteger.valueOf(landscape ? A4_HEIGHT : A4_WIDTH));
            pageSize.setH(BigInteger.valueOf(landscape ? A4_WIDTH : A4_HEIGHT));
            if (landscape) {
                pageSize.setOrient(STPageOrientation.LANDSCAPE);
            }
            // 2. 页边距：四边同 PDF；页眉页脚距取一半，装订线为 0
            CTPageMar margin = sectPr.isSetPgMar() ? sectPr.getPgMar() : sectPr.addNewPgMar();
            margin.setTop(BigInteger.valueOf(MARGIN));
            margin.setBottom(BigInteger.valueOf(MARGIN));
            margin.setLeft(BigInteger.valueOf(MARGIN));
            margin.setRight(BigInteger.valueOf(MARGIN));
            margin.setHeader(BigInteger.valueOf(MARGIN / 2));
            margin.setFooter(BigInteger.valueOf(MARGIN / 2));
            margin.setGutter(BigInteger.ZERO);
        }

        // ---------- 工具 ----------

        private Cell cell(int r, int c) {
            Row row = sheet.getRow(r);
            return row == null ? null : row.getCell(c);
        }

        private XSSFCellStyle styleAt(int r, int c) {
            Cell cell = cell(r, c);
            return cell == null ? null : (XSSFCellStyle) cell.getCellStyle();
        }

        private boolean isHidden(int r) {
            Row row = sheet.getRow(r);
            return row != null && row.getZeroHeight();
        }

        /**
         * 去掉 XML 不允许的控制字符；\r\n、单独的 \r 都按 \n 换行，制表符换成空格，同 PDF
         */
        private static String sanitize(String text) {
            StringBuilder sb = new StringBuilder(text.length());
            text.replace("\r\n", "\n").replace('\r', '\n').codePoints().forEach(cp -> {
                if (cp == '\n') {
                    sb.append('\n');
                } else if (cp == '\t') {
                    sb.append(' ');
                } else if (!Character.isISOControl(cp) && cp != 0xFFFE && cp != 0xFFFF) {
                    sb.appendCodePoint(cp);
                }
            });
            return sb.toString();
        }

        /**
         * 水平对齐：没有指定（GENERAL）时数字靠右、布尔值与错误值居中、其他靠左，同 Excel
         */
        private static ParagraphAlignment horizontalAlignment(Cell cell) {
            switch (cell.getCellStyle().getAlignment()) {
                case LEFT:
                case FILL:
                    return ParagraphAlignment.LEFT;
                case CENTER:
                case CENTER_SELECTION:
                    return ParagraphAlignment.CENTER;
                case RIGHT:
                    return ParagraphAlignment.RIGHT;
                case JUSTIFY:
                    return ParagraphAlignment.BOTH;
                case DISTRIBUTED:
                    return ParagraphAlignment.DISTRIBUTE;
                default:
                    break;
            }
            CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
            if (type == CellType.NUMERIC) {
                return ParagraphAlignment.RIGHT;
            }
            return type == CellType.BOOLEAN || type == CellType.ERROR ? ParagraphAlignment.CENTER : ParagraphAlignment.LEFT;
        }

        /**
         * 垂直对齐：靠上、靠下照写；居中、两端、分散及未指定都按居中，Word 单元格没有对应的两端、分散对齐
         */
        private static XWPFTableCell.XWPFVertAlign verticalAlignment(VerticalAlignment alignment) {
            if (alignment == VerticalAlignment.TOP) {
                return XWPFTableCell.XWPFVertAlign.TOP;
            }
            if (alignment == VerticalAlignment.BOTTOM) {
                return XWPFTableCell.XWPFVertAlign.BOTTOM;
            }
            return XWPFTableCell.XWPFVertAlign.CENTER;
        }

        /**
         * 一条边框：线型、粗细按 POI 的边框样式近似（粗细单位 1/8 磅），没有颜色时用黑色；没有边框时写 nil，不继承表格边框
         */
        private static void setBorder(CTBorder border, BorderStyle style, XSSFColor color) {
            if (style == null || style == BorderStyle.NONE) {
                border.setVal(STBorder.NIL);
                return;
            }
            STBorder.Enum val;
            int size;
            switch (style) {
                case HAIR:
                    val = STBorder.DOTTED;
                    size = 2;
                    break;
                case DOTTED:
                    val = STBorder.DOTTED;
                    size = 4;
                    break;
                case DASHED:
                    val = STBorder.DASHED;
                    size = 4;
                    break;
                case DASH_DOT:
                    val = STBorder.DOT_DASH;
                    size = 4;
                    break;
                case DASH_DOT_DOT:
                    val = STBorder.DOT_DOT_DASH;
                    size = 4;
                    break;
                case MEDIUM:
                    val = STBorder.SINGLE;
                    size = 12;
                    break;
                case MEDIUM_DASHED:
                    val = STBorder.DASHED;
                    size = 12;
                    break;
                case MEDIUM_DASH_DOT:
                case SLANTED_DASH_DOT:
                    val = STBorder.DOT_DASH;
                    size = 12;
                    break;
                case MEDIUM_DASH_DOT_DOT:
                    val = STBorder.DOT_DOT_DASH;
                    size = 12;
                    break;
                case THICK:
                    val = STBorder.SINGLE;
                    size = 18;
                    break;
                case DOUBLE:
                    val = STBorder.DOUBLE;
                    size = 4;
                    break;
                default:
                    val = STBorder.SINGLE;
                    size = 4;
                    break;
            }
            border.setVal(val);
            border.setSz(BigInteger.valueOf(size));
            border.setSpace(BigInteger.ZERO);
            String hex = hex(color);
            border.setColor(hex != null ? hex : "000000");
        }

        /**
         * @return 纯色填充的背景色；没有填充返回 null
         */
        private static String fillColor(CellStyle style) {
            if (style.getFillPattern() != FillPatternType.SOLID_FOREGROUND) {
                return null;
            }
            Color color = style.getFillForegroundColorColor();
            return color instanceof XSSFColor ? hex((XSSFColor) color) : null;
        }

        /**
         * @return 颜色的 RRGGBB；没有 RGB 时返回 null
         */
        private static String hex(XSSFColor color) {
            byte[] rgb = color == null ? null : color.getRGB();
            if (rgb == null || rgb.length < 3) {
                return null;
            }
            return String.format("%02X%02X%02X", rgb[0] & 0xFF, rgb[1] & 0xFF, rgb[2] & 0xFF);
        }

        /**
         * 工作簿图片类型 → Word 图片类型
         *
         * @return 只认 PNG、JPEG、GIF（同 xlsx 写入的图片）；其他返回 null，调用方跳过该图片
         */
        private static PictureType pictureType(int type) {
            switch (type) {
                case Workbook.PICTURE_TYPE_PNG:
                    return PictureType.PNG;
                case Workbook.PICTURE_TYPE_JPEG:
                    return PictureType.JPEG;
                case XSSFWorkbook.PICTURE_TYPE_GIF:
                    return PictureType.GIF;
                default:
                    return null;
            }
        }

        /**
         * @return [from, to] 里第一个可见的行号或列号；都不可见时返回 from
         */
        private static int firstVisible(List<Integer> visible, int from, int to) {
            int position = Collections.binarySearch(visible, from);
            position = position >= 0 ? position : -position - 1;
            return position < visible.size() && visible.get(position) <= to ? visible.get(position) : from;
        }

        /**
         * 单元格位置的键：行号 * 16384 + 列号
         */
        private static long key(int row, int col) {
            return row * 16384L + col;
        }

    }

}
