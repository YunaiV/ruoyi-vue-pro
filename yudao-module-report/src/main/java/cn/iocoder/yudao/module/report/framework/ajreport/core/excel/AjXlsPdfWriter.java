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
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFColor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_EXCEL_DATA_TOO_LARGE;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_EXCEL_EXPORT_FAILED;

/**
 * 用 PDFBox 把工作簿的第一个工作表画成 PDF，重写自 AJ-Report ReportExcelServiceImpl 的 convertExcelToPdf（源用 iText）
 *
 * 版面：
 * 1. A4，表格宽度占满页面可用宽度，各列按 Excel 列宽的比例分配；表格比纵向页面宽时用横向
 * 2. 每个单元格（含空白格）画 0.5pt 黑色细边框，同源（iText 的单元格默认带边框）；单元格自己设置了边框时再按其样式、颜色叠加
 * 3. 单元格文本自动换行，行高取 Excel 行高与文本所需高度的较大值；水平、垂直对齐、字体大小、颜色、粗体、斜体、删除线、背景色按单元格样式还原
 * 4. 合并单元格还原为一个大格；跨页时每页画属于本页的部分，文本只画在起始页
 * 5. 自动分页：一行放不下剩余高度就换到下一页；不重复表头（源也没有）
 * 6. 中文字体由 {@link AjPdfFontLoader} 子集嵌入；字体里没有的字符用 ? 代替
 *
 * 公式单元格先用 POI 计算；无法计算时显示公式文本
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
     * 单元格左右内边距，单位：磅
     */
    private static final float PAD_X = 2.5f;
    /**
     * 单元格上下内边距，单位：磅
     */
    private static final float PAD_Y = 2f;
    /**
     * 行高相对字号的倍数
     */
    private static final float LINE_HEIGHT_FACTOR = 1.25f;
    /**
     * 列宽下限，单位：磅
     */
    private static final float MIN_COLUMN_WIDTH_PT = 8f;
    /**
     * 单元格没有设置字号时的默认字号，单位：磅
     */
    private static final float DEFAULT_FONT_SIZE = 10f;
    /**
     * 行数上限，避免极端表格产生海量页面；只在传入单元格数上限（匿名分享）时校验
     */
    private static final int MAX_ROWS = 50_000;
    /**
     * 版面格子数（已用行数 × 列数，含空白格、合并区域覆盖的格子）上限，始终校验：
     * 排版、绘制按格子逐个遍历，合并区域逐格登记，坐标稀疏或合并区域极大时按格子数分配内存，与实际数据量无关
     */
    static final int MAX_LAYOUT_CELLS = 2_000_000;

    /**
     * 把工作簿的第一个工作表画成 PDF
     *
     * @param workbook       工作簿，只画第一个工作表
     * @param configuredPath 配置的字体文件路径，可为空
     * @param fontFinder     系统字体探测
     * @param maxCells       单元格数上限，超过抛 AJ_EXCEL_DATA_TOO_LARGE；小于等于 0 表示不限制行数、单元格数（同源），
     *                       只校验版面格子数 {@link #MAX_LAYOUT_CELLS}
     * @return PDF 内容
     */
    public static byte[] write(Workbook workbook, String configuredPath, AjPdfSystemFontFinder fontFinder, int maxCells) {
        try (PDDocument document = new PDDocument()) {
            // 1. 加载并子集嵌入中文字体；字体资源要在文档保存之后才关闭
            AjPdfFont font = AjPdfFontLoader.load(document, configuredPath, fontFinder);
            try {
                // 2. 排版、分页、绘制，再保存
                new Renderer(workbook, document, font, maxCells).render();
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
     * 单元格区域，行列都含两端；单个单元格时起止相同
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class Region {

        /**
         * 起始行
         */
        private final int r0;
        /**
         * 结束行
         */
        private final int r1;
        /**
         * 起始列
         */
        private final int c0;
        /**
         * 结束列
         */
        private final int c1;

    }

    /**
     * 单元格的版面信息
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class CellLayout {

        /**
         * 单元格；可为 null：没有单元格对象的空白位置
         */
        private final Cell cell;
        /**
         * 合并区域；可为 null：不是合并单元格
         */
        private final Region region;
        /**
         * 按宽度换行后的文本行
         */
        private List<String> lines = Collections.emptyList();
        /**
         * 按页面缩放后的字号
         */
        private float fontSize = DEFAULT_FONT_SIZE;

    }

    /**
     * 一次绘制的排版状态：已用区域、列位置、行高、合并区域
     */
    private static final class Renderer {

        private final Workbook workbook;
        private final PDDocument document;
        private final AjPdfFont font;
        private final int maxCells;
        private final DataFormatter formatter = new DataFormatter(Locale.CHINA);
        private final FormulaEvaluator evaluator;

        private int rowCount;
        private int colCount;
        private float pageWidth;
        private float pageHeight;
        private float fontScale = 1f;
        private float[] colX;
        private float[] rowHeight;
        private Sheet sheet;
        private final Map<Long, Region> originRegions = new HashMap<>();
        private final Set<Long> coveredCells = new HashSet<>();
        private final List<Region> regions = new ArrayList<>();

        private Renderer(Workbook workbook, PDDocument document, AjPdfFont font, int maxCells) {
            this.workbook = workbook;
            this.document = document;
            this.font = font;
            this.maxCells = maxCells;
            this.evaluator = workbook.getCreationHelper().createFormulaEvaluator();
        }

        /**
         * 绘制第一个工作表：计算已用区域，排版列宽与行高，分页后逐页绘制
         */
        private void render() throws IOException {
            // 1. 已用区域；空表输出一张空白 A4
            sheet = workbook.getNumberOfSheets() > 0 ? workbook.getSheetAt(0) : null;
            computeUsedRange();
            if (rowCount == 0 || colCount == 0) {
                document.addPage(new PDPage(PDRectangle.A4));
                return;
            }
            // 2. 排版：列宽、各单元格的文本行与行高
            layoutColumns();
            Map<Long, CellLayout> layouts = layoutCells();
            // 3. 分页并逐页绘制
            List<int[]> pages = paginate();
            for (int[] page : pages) {
                drawPage(page[0], page[1], layouts);
            }
        }

        // ---------- 版面计算 ----------

        /**
         * 计算已用的行数、列数（含合并区域），校验规模上限，并登记合并区域
         */
        private void computeUsedRange() {
            // 1. 行数、列数、单元格数
            rowCount = 0;
            colCount = 0;
            if (sheet == null) {
                return;
            }
            long cells = 0;
            for (Row row : sheet) {
                rowCount = Math.max(rowCount, row.getRowNum() + 1);
                if (row.getLastCellNum() > 0) {
                    colCount = Math.max(colCount, row.getLastCellNum());
                }
                cells += row.getPhysicalNumberOfCells();
            }
            for (CellRangeAddress range : sheet.getMergedRegions()) {
                rowCount = Math.max(rowCount, range.getLastRow() + 1);
                colCount = Math.max(colCount, range.getLastColumn() + 1);
            }
            // 2.1 规模上限（传入上限时）：行数、实际单元格数、版面格子数（含空白格）
            if (maxCells > 0 && (rowCount > MAX_ROWS || cells > maxCells || (long) rowCount * colCount > 4L * maxCells)) {
                throw exception(AJ_EXCEL_DATA_TOO_LARGE, maxCells);
            }
            // 2.2 版面格子数上限：始终校验，防止按格子分配内存
            if ((long) rowCount * colCount > MAX_LAYOUT_CELLS) {
                throw exception(AJ_EXCEL_DATA_TOO_LARGE, MAX_LAYOUT_CELLS);
            }
            // 3. 合并区域：按左上角登记，区域内其他格记为被覆盖，绘制时跳过
            for (CellRangeAddress range : sheet.getMergedRegions()) {
                Region region = new Region(range.getFirstRow(), range.getLastRow(), range.getFirstColumn(), range.getLastColumn());
                regions.add(region);
                originRegions.put(key(region.r0, region.c0), region);
                for (int r = region.r0; r <= region.r1; r++) {
                    for (int c = region.c0; c <= region.c1; c++) {
                        if (r != region.r0 || c != region.c0) {
                            coveredCells.add(key(r, c));
                        }
                    }
                }
            }
        }

        /**
         * 按列宽比例分配列宽；表格比纵向页面宽时用横向
         */
        private void layoutColumns() {
            float[] natural = new float[colCount];
            float total = 0;
            for (int c = 0; c < colCount; c++) {
                // Excel 列宽单位 1/256 字符，1 字符约 7 像素，1 像素 0.75pt
                natural[c] = Math.max(MIN_COLUMN_WIDTH_PT, sheet.getColumnWidth(c) / 256f * 7f * 0.75f);
                total += natural[c];
            }
            PDRectangle size = total > PDRectangle.A4.getWidth() - 2 * MARGIN ? new PDRectangle(PDRectangle.A4.getHeight(),
                    PDRectangle.A4.getWidth()) : PDRectangle.A4;
            pageWidth = size.getWidth();
            pageHeight = size.getHeight();
            float usable = pageWidth - 2 * MARGIN;
            float scale = usable / total;
            fontScale = Math.max(0.6f, Math.min(1f, scale));
            colX = new float[colCount + 1];
            for (int c = 0; c < colCount; c++) {
                colX[c + 1] = colX[c] + natural[c] * scale;
            }
        }

        /**
         * 排版各单元格的文本，算出行高：单行单元格撑高本行，跨行的合并单元格不够时撑高其最后一行
         *
         * @return 位置 -> 单元格版面
         */
        private Map<Long, CellLayout> layoutCells() {
            // 1. 行高取 Excel 行高（按字号缩放），再看各单元格文本需要的高度
            Map<Long, CellLayout> layouts = new HashMap<>();
            rowHeight = new float[rowCount];
            float[] need = new float[rowCount];
            List<float[]> spanNeeds = new ArrayList<>(); // {起始行, 行数, 需要的高度}
            for (int r = 0; r < rowCount; r++) {
                Row row = sheet.getRow(r);
                float min = row == null ? sheet.getDefaultRowHeightInPoints() : row.getHeightInPoints();
                rowHeight[r] = Math.max(8f, min * Math.min(1f, fontScale));
                if (row == null) {
                    continue;
                }
                for (Cell cell : row) {
                    int c = cell.getColumnIndex();
                    if (c >= colCount || coveredCells.contains(key(r, c))) {
                        continue;
                    }
                    Region region = originRegions.get(key(r, c));
                    CellLayout layout = new CellLayout(cell, region);
                    int c1 = region == null ? c : Math.min(region.c1, colCount - 1);
                    float width = colX[c1 + 1] - colX[c];
                    prepareText(layout, width - 2 * PAD_X);
                    layouts.put(key(r, c), layout);
                    float height = layout.lines.size() * layout.fontSize * LINE_HEIGHT_FACTOR + 2 * PAD_Y;
                    int rs = region == null ? 1 : region.r1 - region.r0 + 1;
                    if (rs == 1) {
                        need[r] = Math.max(need[r], height);
                    } else {
                        spanNeeds.add(new float[]{r, rs, height});
                    }
                }
            }
            // 2. 单行单元格：本行取较大值
            for (int r = 0; r < rowCount; r++) {
                rowHeight[r] = Math.max(rowHeight[r], need[r]);
            }
            // 3. 跨行的合并单元格：各行高度之和不够时，差额加到最后一行
            for (float[] span : spanNeeds) {
                int r0 = (int) span[0];
                int r1 = Math.min(rowCount - 1, r0 + (int) span[1] - 1);
                float sum = 0;
                for (int r = r0; r <= r1; r++) {
                    sum += rowHeight[r];
                }
                if (sum < span[2]) {
                    rowHeight[r1] += span[2] - sum;
                }
            }
            return layouts;
        }

        /**
         * 计算单元格的字号（按页面缩放）和换行后的文本行
         */
        private void prepareText(CellLayout layout, float maxWidth) {
            Cell cell = layout.cell;
            org.apache.poi.ss.usermodel.Font poiFont = workbook.getFontAt(cell.getCellStyle().getFontIndex());
            float size = poiFont.getFontHeightInPoints() > 0 ? poiFont.getFontHeightInPoints() : DEFAULT_FONT_SIZE;
            layout.fontSize = Math.max(4f, size * fontScale);
            String text = sanitize(displayText(cell));
            layout.lines = wrap(text, layout.fontSize, Math.max(1f, maxWidth));
        }

        /**
         * @return 单元格的显示文本，公式先计算；计算失败时显示公式本身
         */
        private String displayText(Cell cell) {
            try {
                return formatter.formatCellValue(cell, evaluator);
            } catch (RuntimeException ex) {
                if (cell.getCellType() == CellType.FORMULA) {
                    return "=" + cell.getCellFormula();
                }
                return cell.toString();
            }
        }

        /**
         * 去掉控制字符，字体里没有的字符换成 ?
         */
        private String sanitize(String text) {
            StringBuilder sb = new StringBuilder(text.length());
            text.codePoints().forEach(cp -> {
                if (cp == '\n') {
                    sb.append('\n');
                } else if (cp == '\r') {
                    // 忽略，\r\n 按 \n 处理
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
            float usable = pageHeight - 2 * MARGIN;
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
         * 绘制一页：从上一页延续下来的合并单元格，以及本页各行的单元格
         */
        private void drawPage(int firstRow, int lastRow, Map<Long, CellLayout> layouts) throws IOException {
            PDPage page = new PDPage(new PDRectangle(pageWidth, pageHeight));
            document.addPage(page);
            float[] rowTop = new float[lastRow - firstRow + 2]; // 相对页面上边距的偏移
            for (int r = firstRow; r <= lastRow; r++) {
                rowTop[r - firstRow + 1] = rowTop[r - firstRow] + rowHeight[r];
            }
            float top = pageHeight - MARGIN;
            try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                // 1. 本页起始行之前开始、延续到本页的合并单元格
                for (Region region : regions) {
                    if (region.r0 < firstRow && region.r1 >= firstRow && region.c0 < colCount) {
                        drawCell(cs, layouts.get(key(region.r0, region.c0)), region, firstRow, lastRow, top, rowTop, firstRow, false);
                    }
                }
                // 2. 本页的各行
                for (int r = firstRow; r <= lastRow; r++) {
                    for (int c = 0; c < colCount; c++) {
                        if (coveredCells.contains(key(r, c))) {
                            continue;
                        }
                        Region region = originRegions.get(key(r, c));
                        drawCell(cs, layouts.get(key(r, c)), region != null ? region : new Region(r, r, c, c), firstRow,
                                lastRow, top, rowTop, r, true);
                    }
                }
            }
        }

        /**
         * 画一个单元格（合并单元格在本页的部分）
         *
         * @param layout    可为 null：没有单元格对象的空白位置
         * @param startsHere 合并单元格是否从本页开始（文本只画在起始页）
         */
        private void drawCell(PDPageContentStream cs, CellLayout layout, Region region, int firstRow, int lastRow,
                              float top, float[] rowTop, int originRow, boolean startsHere) throws IOException {
            int partFirst = Math.max(region.r0, firstRow);
            int partLast = Math.min(region.r1, lastRow);
            int c1 = Math.min(region.c1, colCount - 1);
            float x = MARGIN + colX[region.c0];
            float width = colX[c1 + 1] - colX[region.c0];
            float yTop = top - rowTop[partFirst - firstRow];
            float height = rowTop[partLast - firstRow + 1] - rowTop[partFirst - firstRow];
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
            if (layout != null && startsHere) {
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
                firstBaseline = yTop - PAD_Y - size;
            } else if (vertical == VerticalAlignment.CENTER || vertical == VerticalAlignment.JUSTIFY
                    || vertical == VerticalAlignment.DISTRIBUTED) {
                firstBaseline = yTop - (height - textHeight) / 2 - size;
            } else {
                firstBaseline = yTop - height + PAD_Y + textHeight - size;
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
                    tx = x + width - PAD_X - lineWidth;
                } else {
                    tx = x + PAD_X;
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
