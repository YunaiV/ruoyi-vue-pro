package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFShape;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 测试用：逐格比较两份 xlsx（AF.24 的往返判据）。比较工作表名称与隐藏、合并区域、每个单元格的类型、值、公式、缓存结果与样式
 * （字体、背景、对齐、换行、旋转、数字格式、四条边框）、行高与隐藏行、列宽与隐藏列、图片（内容、锚点、裁剪）、图表（数量与图表 XML）
 *
 * @author 芋道源码
 */
final class AjXlsxAssert {

    private AjXlsxAssert() {
    }

    static void assertSameWorkbook(byte[] expected, byte[] actual, String message) throws IOException {
        try (XSSFWorkbook left = new XSSFWorkbook(new ByteArrayInputStream(expected));
             XSSFWorkbook right = new XSSFWorkbook(new ByteArrayInputStream(actual))) {
            assertEquals(describe(left), describe(right), message);
        }
    }

    /**
     * 工作簿的可比较描述：每行一项，便于失败时看出差在哪里
     */
    static String describe(XSSFWorkbook workbook) {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
            XSSFSheet sheet = workbook.getSheetAt(i);
            String prefix = "[" + sheet.getSheetName() + "] ";
            lines.add(prefix + "hidden=" + workbook.isSheetHidden(i) + " landscape=" + sheet.getPrintSetup().getLandscape());
            TreeSet<String> merges = new TreeSet<>();
            for (CellRangeAddress range : sheet.getMergedRegions()) {
                merges.add(range.formatAsString());
            }
            lines.add(prefix + "merge=" + merges);
            int maxColumn = -1;
            for (Row row : sheet) {
                if (row.getHeight() != sheet.getDefaultRowHeight() || row.getZeroHeight()) { // 默认行高的行不列出：行是否存在取决于有没有空单元格
                    lines.add(prefix + "row " + row.getRowNum() + " height=" + row.getHeightInPoints() + " hidden=" + row.getZeroHeight());
                }
                for (Cell cell : row) {
                    maxColumn = Math.max(maxColumn, cell.getColumnIndex());
                    XSSFCellStyle cellStyle = (XSSFCellStyle) cell.getCellStyle();
                    // 空字符串与空白单元格显示相同，一律按空白比较
                    boolean blank = cell.getCellType() == CellType.BLANK
                            || (cell.getCellType() == CellType.STRING && cell.getStringCellValue().isEmpty());
                    if (blank && isInvisible(cellStyle)) {
                        continue; // 没有值、背景、边框的空单元格：有没有这个单元格看不出区别（如合并区域里被盖住的格）
                    }
                    // 空白单元格只有背景、边框看得见，只比较这两项
                    String style = style(cellStyle);
                    lines.add(prefix + cell.getAddress().formatAsString() + " " + (blank
                            ? "BLANK | " + style.substring(style.indexOf(" fill="), style.indexOf(" align=")) + style.substring(style.indexOf(" border="))
                            : value(cell) + " | " + style));
                }
            }
            for (int c = 0; c <= Math.max(maxColumn, 255); c++) {
                if (sheet.getColumnWidth(c) != sheet.getDefaultColumnWidth() * 256 || sheet.isColumnHidden(c)) {
                    lines.add(prefix + "column " + c + " width=" + sheet.getColumnWidth(c) + " hidden=" + sheet.isColumnHidden(c));
                }
            }
            XSSFDrawing drawing = sheet.getDrawingPatriarch();
            if (drawing != null) {
                for (XSSFShape shape : drawing.getShapes()) {
                    if (shape instanceof XSSFPicture) {
                        XSSFPicture picture = (XSSFPicture) shape;
                        XSSFClientAnchor anchor = picture.getClientAnchor();
                        // 位置按锚点在本表列宽、行高上的绝对像素比较：同一条边既可以写成这一格的终点，也可以写成下一格的起点
                        lines.add(prefix + "picture " + Arrays.hashCode(picture.getPictureData().getData()) + " box="
                                + pixels(columnOffset(sheet, anchor.getCol1()) + anchor.getDx1()) + "," + pixels(rowOffset(sheet, anchor.getRow1()) + anchor.getDy1())
                                + "-" + pixels(columnOffset(sheet, anchor.getCol2()) + anchor.getDx2()) + "," + pixels(rowOffset(sheet, anchor.getRow2()) + anchor.getDy2())
                                + " crop=" + picture.getCTPicture().getBlipFill().getSrcRect());
                    }
                }
                for (XSSFChart chart : drawing.getCharts()) {
                    lines.add(prefix + "chart " + chart.getCTChartSpace().xmlText());
                }
            }
        }
        return String.join("\n", lines);
    }

    private static String value(Cell cell) {
        CellType type = cell.getCellType();
        String text = type.name();
        if (type == CellType.FORMULA) {
            text += " =" + cell.getCellFormula();
            type = cell.getCachedFormulaResultType();
            text += " -> " + type.name();
        }
        switch (type) {
            case NUMERIC:
                return text + " " + cell.getNumericCellValue();
            case STRING:
                return text + " " + cell.getRichStringCellValue().getString() + " runs=" + cell.getRichStringCellValue().numFormattingRuns();
            case BOOLEAN:
                return text + " " + cell.getBooleanCellValue();
            case ERROR:
                return text + " " + cell.getErrorCellValue();
            default:
                return text;
        }
    }

    private static String style(XSSFCellStyle style) {
        XSSFFont font = style.getFont();
        return "font=" + font.getFontName() + "," + font.getFontHeightInPoints() + "," + font.getBold() + "," + font.getItalic() + ","
                + font.getStrikeout() + "," + font.getUnderline() + "," + color(font.getXSSFColor())
                + " fill=" + style.getFillPattern() + "," + color(style.getFillForegroundColorColor())
                + " align=" + style.getAlignment() + "," + style.getVerticalAlignment() + " wrap=" + style.getWrapText()
                + " rotation=" + style.getRotation() + " format=" + style.getDataFormatString()
                + " border=" + style.getBorderLeft() + "/" + color(style.getLeftBorderXSSFColor())
                + "," + style.getBorderRight() + "/" + color(style.getRightBorderXSSFColor())
                + "," + style.getBorderTop() + "/" + color(style.getTopBorderXSSFColor())
                + "," + style.getBorderBottom() + "/" + color(style.getBottomBorderXSSFColor());
    }

    private static long columnOffset(XSSFSheet sheet, int column) {
        long offset = 0;
        for (int c = 0; c < column; c++) {
            offset += Math.round(sheet.getColumnWidthInPixels(c) * org.apache.poi.util.Units.EMU_PER_PIXEL);
        }
        return offset;
    }

    private static long rowOffset(XSSFSheet sheet, int rowIndex) {
        long offset = 0;
        for (int r = 0; r < rowIndex; r++) {
            Row row = sheet.getRow(r);
            offset += Math.round((row != null ? row.getHeightInPoints() : sheet.getDefaultRowHeightInPoints()) * org.apache.poi.util.Units.EMU_PER_POINT);
        }
        return offset;
    }

    /**
     * EMU 换成像素，保留一位小数
     */
    private static String pixels(long emu) {
        return String.valueOf(Math.round(emu / (double) org.apache.poi.util.Units.EMU_PER_PIXEL * 10) / 10d);
    }

    private static boolean isInvisible(XSSFCellStyle style) {
        return style.getFillPattern() == org.apache.poi.ss.usermodel.FillPatternType.NO_FILL
                && style.getBorderLeft() == org.apache.poi.ss.usermodel.BorderStyle.NONE
                && style.getBorderRight() == org.apache.poi.ss.usermodel.BorderStyle.NONE
                && style.getBorderTop() == org.apache.poi.ss.usermodel.BorderStyle.NONE
                && style.getBorderBottom() == org.apache.poi.ss.usermodel.BorderStyle.NONE;
    }

    private static String color(XSSFColor color) {
        return color == null ? "-" : color.getARGBHex();
    }

}
