package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.apache.pdfbox.util.Matrix;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Color;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFColor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_EXCEL_EXPORT_FAILED;

/**
 * 用 PDFBox 把工作簿的第一个工作表画成 PDF，重写自 AJ-Report ReportExcelServiceImpl 的 convertExcelToPdf（源用 iText 的 PdfPTable）
 *
 * 版面同源：
 * 1. A4 纵向、36pt 页边距；表格占满可用宽度，各列等宽，不看 Excel 列宽、行高。
 *    差异：第一个工作表的页面设置是横向时（查看设置选了横向，见 AjXlsExportUtil#applyPageSetup）画成 A4 横向，其余版面不变（上游跟进 UP-F03）
 * 2. 列数取行的物理列数（getLastCellNum）；不还原合并单元格：合并的起始格按普通单元格画在自己那一列，被覆盖的格子是空白格
 * 3. 单元格内边距 2pt、行距 1 倍字号，文本按列宽自动换行，行高按文本所需高度
 * 4. 每个单元格（含空白格）画 0.5pt 黑色细边框（iText 的单元格默认带边框）；单元格自己设置了边框时再按其样式、颜色叠加
 * 5. 水平对齐：没有指定（GENERAL）或居中时居中（源的样式对象 ht 默认 0，即居中），显式左、右对齐保留；
 *    字体大小、颜色、粗体、斜体、删除线、背景色按单元格样式还原
 * 6. 自动分页：一行放不下剩余高度就换到下一页；不重复表头（源也没有）
 *
 * 与源的差异：
 * 1. 列数取各行物理列数的最大值（源只取第一行，后面的行更宽时多出的列被丢掉，第一行不存在时报错）；第一行最宽时与源相同
 *    为什么不对齐？源会丢数据或报错
 * 2. 没有单元格的空行保留一行默认字号的高度（源只剩内边距）；空表输出一张空白 A4（源报错）
 *    为什么不对齐？源的空行看不出是一行，空表直接导出失败
 * 3. 垂直对齐按单元格的 vt，没有时居中（源按 ht 推断）；模板没有指定时两者都是居中
 *    为什么不对齐？源按 ht 推断是缺陷，显式左、右对齐的单元格会被画成顶部、底部对齐
 * 4. 中文字体由 {@link AjPdfFontLoader} 子集嵌入（源用不嵌入的 STSong-Light）；字体里没有的字符用 ? 代替
 *    为什么不对齐？宿主用 PDFBox，没有 iText 的亚洲字体包；字形宽度不同，个别文本的换行位置可能与源不同
 * 5. 文字里单独的 \r 同 \n、\r\n 换行（源丢掉单独的 \r，前后两行连成一行）；换行方式 tb 为 0、1 的单元格同样按换行与列宽分行（版面 3，同源）
 *    为什么不对齐？预览把单独的 \r 当作换行（见 AjExcelPreviewUtil），PDF 应与之一致（上游 ICC9BM、ICCAAJ）
 *
 * 公式单元格与预览、xlsx 走同一条 POI 计算路径（{@link AjXlsExportUtil#evaluateFormulas}），全部工作表都参与计算，
 * 跨工作表的引用可以算出；无法计算时显示 {@link AjXlsExportUtil#FORMULA_FAILED_ERROR}
 *
 * @author 芋道源码
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AjXlsPdfWriter {

    /**
     * 页边距，单位：磅（36 磅 = 0.5 英寸）
     */
    private static final float MARGIN = 36f;
    /**
     * 单元格内边距，单位：磅；同 iText PdfPCell 的默认值
     */
    private static final float PADDING = 2f;
    /**
     * 行距相对字号的倍数；同 iText Phrase 的默认行距
     */
    private static final float LINE_HEIGHT_FACTOR = 1f;
    /**
     * 单元格没有设置字号时的默认字号，单位：磅
     */
    private static final float DEFAULT_FONT_SIZE = 10f;

    /**
     * 把工作簿的第一个工作表画成 PDF
     *
     * @param workbook       工作簿，只画第一个工作表；公式按全部工作表计算后写入缓存值
     * @param configuredPath 配置的字体文件路径，可为空
     * @param fontFinder     系统字体探测
     * @return PDF 内容
     */
    public static byte[] write(Workbook workbook, String configuredPath, AjPdfSystemFontFinder fontFinder) {
        // 公式先按展开后的数据计算，绘制时只读缓存值
        AjXlsExportUtil.evaluateFormulas(workbook);
        try (PDDocument document = new PDDocument()) {
            // 1. 加载并子集嵌入中文字体；字体资源要在文档保存之后才关闭
            AjPdfFont font = AjPdfFontLoader.load(document, configuredPath, fontFinder);
            try {
                // 2. 排版、分页、绘制，再保存
                new Renderer(workbook, document, font).render();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                document.save(out);
                return out.toByteArray();
            } finally {
                font.close();
            }
        } catch (IOException ex) {
            throw exception(AJ_EXCEL_EXPORT_FAILED, ex.getMessage());
        }
    }

    // ========== 绘制 ==========

    /**
     * 单元格的版面信息
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class CellLayout {

        /**
         * 单元格
         */
        private final Cell cell;
        /**
         * 按宽度换行后的文本行
         */
        private List<String> lines = Collections.emptyList();
        /**
         * 字号
         */
        private float fontSize = DEFAULT_FONT_SIZE;

    }

    /**
     * 一次绘制的排版状态：已用区域、列宽、行高
     */
    private static final class Renderer {

        /**
         * 工作簿
         */
        private final Workbook workbook;
        /**
         * PDF 文档
         */
        private final PDDocument document;
        /**
         * PDF 字体
         */
        private final AjPdfFont font;
        /**
         * 单元格显示文本的格式化器
         */
        private final DataFormatter formatter = AjXlsExportUtil.newFormulaResultFormatter();

        /**
         * 已用区域的行数
         */
        private int rowCount;
        /**
         * 已用区域的列数
         */
        private int colCount;
        /**
         * 列宽
         */
        private float columnWidth;
        /**
         * 各行行高
         */
        private float[] rowHeight;
        /**
         * 当前绘制的工作表
         */
        private Sheet sheet;
        /**
         * 纸张：A4 纵向；页面设置是横向时为 A4 横向
         */
        private PDRectangle pageSize = PDRectangle.A4;

        private Renderer(Workbook workbook, PDDocument document, AjPdfFont font) {
            this.workbook = workbook;
            this.document = document;
            this.font = font;
        }

        /**
         * 绘制第一个工作表：计算已用区域，排版列宽与行高，分页后逐页绘制
         */
        private void render() throws IOException {
            // 1. 已用区域；空表输出一张空白 A4
            sheet = workbook.getNumberOfSheets() > 0 ? workbook.getSheetAt(0) : null;
            if (sheet != null && sheet.getPrintSetup().getLandscape()) {
                pageSize = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
            }
            computeUsedRange();
            if (rowCount == 0 || colCount == 0) {
                document.addPage(new PDPage(pageSize));
                return;
            }
            // 2. 排版：各列等宽（同源 PdfPTable 宽度 100%），再排各单元格的文本行与行高
            columnWidth = (pageSize.getWidth() - 2 * MARGIN) / colCount;
            Map<Long, CellLayout> layouts = layoutCells();
            // 3. 分页并逐页绘制
            List<int[]> pages = paginate();
            for (int[] page : pages) {
                drawPage(page[0], page[1], layouts);
            }
        }

        // ---------- 版面计算 ----------

        /**
         * 计算已用的行数、列数：列数取各行物理列数的最大值，合并区域不额外扩列（同源不还原合并）
         */
        private void computeUsedRange() {
            rowCount = 0;
            colCount = 0;
            if (sheet == null) {
                return;
            }
            for (Row row : sheet) {
                rowCount = Math.max(rowCount, row.getRowNum() + 1);
                if (row.getLastCellNum() > 0) {
                    colCount = Math.max(colCount, row.getLastCellNum());
                }
            }
        }

        /**
         * 排版各单元格的文本，算出行高：取本行各单元格文本所需高度的最大值；没有单元格的行保留一行默认字号的高度；
         * 隐藏的行（xlsx 的隐藏行，如 Excel 报表按条件隐藏的行）高度为 0、不排版，绘制时跳过
         *
         * @return 位置 -> 单元格版面
         */
        private Map<Long, CellLayout> layoutCells() {
            Map<Long, CellLayout> layouts = new HashMap<>();
            rowHeight = new float[rowCount];
            for (int r = 0; r < rowCount; r++) {
                float height = 0;
                Row row = sheet.getRow(r);
                if (row != null && row.getZeroHeight()) {
                    rowHeight[r] = 0;
                    continue;
                }
                if (row != null) {
                    for (Cell cell : row) {
                        CellLayout layout = new CellLayout(cell);
                        prepareText(layout, columnWidth - 2 * PADDING);
                        layouts.put(key(r, cell.getColumnIndex()), layout);
                        height = Math.max(height, layout.lines.size() * layout.fontSize * LINE_HEIGHT_FACTOR + 2 * PADDING);
                    }
                }
                rowHeight[r] = height > 0 ? height : DEFAULT_FONT_SIZE * LINE_HEIGHT_FACTOR + 2 * PADDING;
            }
            return layouts;
        }

        /**
         * 计算单元格的字号和换行后的文本行
         */
        private void prepareText(CellLayout layout, float maxWidth) {
            Cell cell = layout.cell;
            org.apache.poi.ss.usermodel.Font poiFont = workbook.getFontAt(cell.getCellStyle().getFontIndex());
            layout.fontSize = poiFont.getFontHeightInPoints() > 0 ? poiFont.getFontHeightInPoints() : DEFAULT_FONT_SIZE;
            String text = sanitize(displayText(cell));
            layout.lines = wrap(text, layout.fontSize, Math.max(1f, maxWidth));
        }

        /**
         * @return 单元格的显示文本，公式取已计算的缓存值
         */
        private String displayText(Cell cell) {
            try {
                return formatter.formatCellValue(cell);
            } catch (RuntimeException ex) {
                return cell.toString();
            }
        }

        /**
         * 去掉控制字符，字体里没有的字符换成 ?；\r\n、单独的 \r 都按 \n 换行，见类注释的差异 5
         */
        private String sanitize(String text) {
            StringBuilder sb = new StringBuilder(text.length());
            text.replace("\r\n", "\n").replace('\r', '\n').codePoints().forEach(cp -> {
                if (cp == '\n') {
                    sb.append('\n');
                } else if (cp == '\t') {
                    sb.append(' ');
                } else if (Character.isISOControl(cp) || Character.getType(cp) == Character.FORMAT) {
                    // 丢弃
                } else if (font.hasGlyph(cp)) {
                    sb.appendCodePoint(cp);
                } else if (font.hasGlyph('?')) {
                    sb.append('?');
                } else {
                    sb.append(' ');
                }
            });
            return sb.toString();
        }

        /**
         * 按宽度换行：中文逐字，西文尽量在空格处断开
         */
        private List<String> wrap(String text, float fontSize, float maxWidth) {
            List<String> lines = new ArrayList<>();
            for (String paragraph : text.split("\n", -1)) {
                StringBuilder line = new StringBuilder();
                float width = 0;
                int lastSpaceLength = -1; // 最近一个空格之后在 line 里的长度
                int[] codePoints = paragraph.codePoints().toArray();
                for (int cp : codePoints) {
                    float w = font.width(cp) * fontSize;
                    if (width + w > maxWidth && line.length() > 0) {
                        if (lastSpaceLength > 0 && lastSpaceLength < line.length()) {
                            lines.add(line.substring(0, lastSpaceLength).replaceAll("\\s+$", ""));
                            String rest = line.substring(lastSpaceLength);
                            line = new StringBuilder(rest);
                            width = measure(rest, fontSize);
                        } else {
                            lines.add(line.toString());
                            line = new StringBuilder();
                            width = 0;
                        }
                        lastSpaceLength = -1;
                    }
                    line.appendCodePoint(cp);
                    width += w;
                    if (cp == ' ') {
                        lastSpaceLength = line.length();
                    }
                }
                lines.add(line.toString());
            }
            // 去掉末尾的空行，至少保留一行
            while (lines.size() > 1 && lines.get(lines.size() - 1).isEmpty()) {
                lines.remove(lines.size() - 1);
            }
            return lines;
        }

        /**
         * @return 文本在指定字号下的宽度
         */
        private float measure(String text, float fontSize) {
            float width = 0;
            for (int cp : text.codePoints().toArray()) {
                width += font.width(cp) * fontSize;
            }
            return width;
        }

        /**
         * @return 每页的 {起始行, 结束行}
         */
        private List<int[]> paginate() {
            List<int[]> pages = new ArrayList<>();
            float usable = pageSize.getHeight() - 2 * MARGIN;
            int start = 0;
            float used = 0;
            for (int r = 0; r < rowCount; r++) {
                if (used + rowHeight[r] > usable && r > start) {
                    pages.add(new int[]{start, r - 1});
                    start = r;
                    used = 0;
                }
                used += rowHeight[r];
            }
            pages.add(new int[]{start, rowCount - 1});
            return pages;
        }

        // ---------- 绘制 ----------

        /**
         * 绘制一页：本页各行的全部单元格（含空白格）
         */
        private void drawPage(int firstRow, int lastRow, Map<Long, CellLayout> layouts) throws IOException {
            PDPage page = new PDPage(pageSize);
            document.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                float yTop = pageSize.getHeight() - MARGIN;
                for (int r = firstRow; r <= lastRow; r++) {
                    if (rowHeight[r] == 0) {
                        continue;
                    }
                    for (int c = 0; c < colCount; c++) {
                        drawCell(cs, layouts.get(key(r, c)), MARGIN + c * columnWidth, yTop, columnWidth, rowHeight[r]);
                    }
                    yTop -= rowHeight[r];
                }
            }
        }

        /**
         * 画一个单元格：背景、边框、文本
         *
         * @param layout 可为 null：没有单元格对象的空白位置
         */
        private void drawCell(PDPageContentStream cs, CellLayout layout, float x, float yTop, float width, float height)
                throws IOException {
            CellStyle style = layout == null ? null : layout.cell.getCellStyle();
            // 背景
            int[] fill = style == null ? null : fillColor(style);
            if (fill != null) {
                cs.setNonStrokingColor(fill[0] / 255f, fill[1] / 255f, fill[2] / 255f);
                cs.addRect(x, yTop - height, width, height);
                cs.fill();
            }
            // 默认细边框
            cs.setStrokingColor(0f, 0f, 0f);
            cs.setLineWidth(0.5f);
            cs.addRect(x, yTop - height, width, height);
            cs.stroke();
            if (style != null) {
                drawStyleBorders(cs, style, x, yTop, width, height);
            }
            // 文本
            if (layout != null) {
                drawText(cs, layout, style, x, yTop, width, height);
            }
        }

        /**
         * 按单元格样式叠加四条边框
         */
        private void drawStyleBorders(PDPageContentStream cs, CellStyle style, float x, float yTop, float width, float height)
                throws IOException {
            float yBottom = yTop - height;
            XSSFColor left = style instanceof org.apache.poi.xssf.usermodel.XSSFCellStyle
                    ? ((org.apache.poi.xssf.usermodel.XSSFCellStyle) style).getLeftBorderXSSFColor() : null;
            XSSFColor right = style instanceof org.apache.poi.xssf.usermodel.XSSFCellStyle
                    ? ((org.apache.poi.xssf.usermodel.XSSFCellStyle) style).getRightBorderXSSFColor() : null;
            XSSFColor topColor = style instanceof org.apache.poi.xssf.usermodel.XSSFCellStyle
                    ? ((org.apache.poi.xssf.usermodel.XSSFCellStyle) style).getTopBorderXSSFColor() : null;
            XSSFColor bottom = style instanceof org.apache.poi.xssf.usermodel.XSSFCellStyle
                    ? ((org.apache.poi.xssf.usermodel.XSSFCellStyle) style).getBottomBorderXSSFColor() : null;
            drawBorderLine(cs, style.getBorderLeft(), left, x, yTop, x, yBottom);
            drawBorderLine(cs, style.getBorderRight(), right, x + width, yTop, x + width, yBottom);
            drawBorderLine(cs, style.getBorderTop(), topColor, x, yTop, x + width, yTop);
            drawBorderLine(cs, style.getBorderBottom(), bottom, x, yBottom, x + width, yBottom);
        }

        /**
         * 画一条边框：线宽、虚线按 POI 的边框样式近似，没有颜色时用黑色
         */
        private void drawBorderLine(PDPageContentStream cs, BorderStyle style, XSSFColor color, float x1, float y1,
                                    float x2, float y2) throws IOException {
            if (style == null || style == BorderStyle.NONE) {
                return;
            }
            int[] rgb = rgb(color);
            if (rgb == null) {
                rgb = new int[]{0, 0, 0};
            }
            cs.setStrokingColor(rgb[0] / 255f, rgb[1] / 255f, rgb[2] / 255f);
            float lineWidth;
            switch (style) {
                case HAIR:
                    lineWidth = 0.25f;
                    break;
                case MEDIUM:
                case MEDIUM_DASHED:
                case MEDIUM_DASH_DOT:
                case MEDIUM_DASH_DOT_DOT:
                case SLANTED_DASH_DOT:
                    lineWidth = 1f;
                    break;
                case THICK:
                case DOUBLE:
                    lineWidth = 1.5f;
                    break;
                default:
                    lineWidth = 0.5f;
                    break;
            }
            cs.setLineWidth(lineWidth);
            boolean dashed = style == BorderStyle.DASHED || style == BorderStyle.MEDIUM_DASHED || style == BorderStyle.DASH_DOT
                    || style == BorderStyle.MEDIUM_DASH_DOT || style == BorderStyle.DASH_DOT_DOT
                    || style == BorderStyle.MEDIUM_DASH_DOT_DOT || style == BorderStyle.SLANTED_DASH_DOT;
            boolean dotted = style == BorderStyle.DOTTED || style == BorderStyle.HAIR;
            if (dashed) {
                cs.setLineDashPattern(new float[]{3f, 2f}, 0);
            } else if (dotted) {
                cs.setLineDashPattern(new float[]{1f, 1f}, 0);
            }
            cs.moveTo(x1, y1);
            cs.lineTo(x2, y2);
            cs.stroke();
            if (dashed || dotted) {
                cs.setLineDashPattern(new float[]{}, 0);
            }
            cs.setStrokingColor(0f, 0f, 0f);
        }

        /**
         * 画单元格文本：按垂直、水平对齐定位每一行，裁剪在单元格内；粗体用描边模拟，斜体用倾斜矩阵，删除线、下划线单独画线
         */
        private void drawText(PDPageContentStream cs, CellLayout layout, CellStyle style, float x, float yTop, float width,
                              float height) throws IOException {
            if (layout.lines.size() == 1 && layout.lines.get(0).isEmpty()) {
                return;
            }
            org.apache.poi.ss.usermodel.Font poiFont = workbook.getFontAt(style.getFontIndex());
            float size = layout.fontSize;
            float lineHeight = size * LINE_HEIGHT_FACTOR;
            int[] color = poiFont instanceof org.apache.poi.xssf.usermodel.XSSFFont
                    ? rgb(((org.apache.poi.xssf.usermodel.XSSFFont) poiFont).getXSSFColor()) : null;
            if (color == null) {
                color = new int[]{0, 0, 0};
            }
            float textHeight = layout.lines.size() * lineHeight;
            float firstBaseline;
            VerticalAlignment vertical = style.getVerticalAlignment();
            if (vertical == VerticalAlignment.TOP) {
                firstBaseline = yTop - PADDING - size;
            } else if (vertical == VerticalAlignment.CENTER || vertical == VerticalAlignment.JUSTIFY
                    || vertical == VerticalAlignment.DISTRIBUTED) {
                firstBaseline = yTop - (height - textHeight) / 2 - size;
            } else {
                firstBaseline = yTop - height + PADDING + textHeight - size;
            }
            boolean numeric = layout.cell.getCellType() == CellType.NUMERIC
                    || (layout.cell.getCellType() == CellType.FORMULA && layout.cell.getCachedFormulaResultType() == CellType.NUMERIC)
                    || (layout.cell.getCellType() == CellType.FORMULA && !layout.lines.isEmpty() && isNumber(layout.lines.get(0)));
            HorizontalAlignment horizontal = style.getAlignment();
            cs.saveGraphicsState();
            cs.addRect(x, yTop - height, width, height);
            cs.clip();
            cs.setNonStrokingColor(color[0] / 255f, color[1] / 255f, color[2] / 255f);
            boolean bold = poiFont.getBold();
            boolean italic = poiFont.getItalic();
            for (int i = 0; i < layout.lines.size(); i++) {
                String line = layout.lines.get(i);
                if (line.isEmpty()) {
                    continue;
                }
                float lineWidth = measure(line, size);
                float tx;
                // GENERAL 表示单元格没有指定水平对齐：AJ-Report 的 PDF 导出在这种情况下是居中（它的样式对象里 ht 默认值是 0，即居中）
                if (horizontal == HorizontalAlignment.CENTER || horizontal == HorizontalAlignment.CENTER_SELECTION
                        || horizontal == HorizontalAlignment.GENERAL) {
                    tx = x + (width - lineWidth) / 2;
                } else if (horizontal == HorizontalAlignment.RIGHT) {
                    tx = x + width - PADDING - lineWidth;
                } else {
                    tx = x + PADDING;
                }
                float ty = firstBaseline - i * lineHeight;
                cs.beginText();
                cs.setFont(font.getFont(), size);
                if (bold) {
                    // 单一字体：用填充加描边模拟粗体
                    cs.setRenderingMode(RenderingMode.FILL_STROKE);
                    cs.setStrokingColor(color[0] / 255f, color[1] / 255f, color[2] / 255f);
                    cs.setLineWidth(size * 0.03f);
                }
                cs.setTextMatrix(new Matrix(1, 0, italic ? 0.2f : 0, 1, tx, ty));
                cs.showText(line);
                cs.endText();
                if (bold) {
                    cs.setRenderingMode(RenderingMode.FILL);
                }
                if (poiFont.getStrikeout() || poiFont.getUnderline() != org.apache.poi.ss.usermodel.Font.U_NONE) {
                    cs.setStrokingColor(color[0] / 255f, color[1] / 255f, color[2] / 255f);
                    cs.setLineWidth(0.5f);
                    float ly = poiFont.getStrikeout() ? ty + size * 0.3f : ty - size * 0.12f;
                    cs.moveTo(tx, ly);
                    cs.lineTo(tx + lineWidth, ly);
                    cs.stroke();
                }
            }
            cs.restoreGraphicsState();
        }

        private static boolean isNumber(String text) {
            try {
                Double.parseDouble(text.replace(",", ""));
                return true;
            } catch (NumberFormatException ex) {
                return false;
            }
        }

        // ---------- 颜色 ----------

        /**
         * @return 纯色填充的背景色 RGB；没有填充返回 null
         */
        private static int[] fillColor(CellStyle style) {
            if (style.getFillPattern() != FillPatternType.SOLID_FOREGROUND) {
                return null;
            }
            Color color = style.getFillForegroundColorColor();
            return color instanceof XSSFColor ? rgb((XSSFColor) color) : null;
        }

        private static int[] rgb(XSSFColor color) {
            if (color == null) {
                return null;
            }
            byte[] rgb = color.getRGB();
            if (rgb == null || rgb.length < 3) {
                return null;
            }
            return new int[]{rgb[0] & 0xFF, rgb[1] & 0xFF, rgb[2] & 0xFF};
        }

        /**
         * 单元格位置的键：行号 * 16384 + 列号
         */
        private static long key(int row, int col) {
            return row * 16384L + col;
        }

    }

}
