package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.util.Units;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFRichTextString;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjXlsExportUtil} 的单元测试：生成 xlsx 后用 POI 读回断言
 *
 * @author 芋道源码
 */
public class AjXlsExportUtilTest {

    private static List<JSONObject> parse(String json) {
        return new ArrayList<>(JSON.parseArray(json).toJavaList(JSONObject.class));
    }

    private static XSSFWorkbook roundTrip(List<JSONObject> sheets) throws IOException {
        return new XSSFWorkbook(new ByteArrayInputStream(AjXlsExportUtil.toXlsxBytes(sheets)));
    }

    /**
     * 测试用的工作簿
     */
    private static final String WORKBOOK = "[{\"name\":\"销售报表\",\"status\":1,\"config\":{"
            + "\"columnlen\":{\"0\":100,\"1\":80},\"rowlen\":{\"0\":30},"
            + "\"borderInfo\":["
            + "{\"rangeType\":\"cell\",\"value\":{\"row_index\":1,\"col_index\":0,\"l\":{\"style\":1,\"color\":\"rgb(255, 0, 0)\"},"
            + "\"r\":{\"style\":1,\"color\":\"rgb(255, 0, 0)\"},\"t\":{\"style\":1,\"color\":\"rgb(255, 0, 0)\"},\"b\":{\"style\":1,\"color\":\"rgb(255, 0, 0)\"}}},"
            + "{\"rangeType\":\"range\",\"borderType\":\"border-bottom\",\"style\":\"5\",\"color\":\"#000000\","
            + "\"range\":[{\"row\":[2,2],\"column\":[0,1]}]}]},"
            + "\"celldata\":["
            // 合并单元格（标题）：A1:C1，加粗、16 号、背景色、红色字、居中
            + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"销售报表\",\"m\":\"销售报表\",\"bl\":1,\"fs\":16,\"ht\":0,\"bg\":\"#ffcc00\",\"fc\":\"rgb(255, 0, 0)\","
            + "\"mc\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":3}}},"
            // 被合并覆盖的单元格
            + "{\"r\":0,\"c\":1,\"v\":{\"mc\":{\"r\":0,\"c\":0}}},"
            + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"名称\",\"m\":\"名称\"}},"
            // 数值单元格（ct.t = n）
            + "{\"r\":1,\"c\":1,\"v\":{\"v\":123.5,\"m\":\"123.5\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
            // 字符串（ct.t = s），数字转文本：保留前导零
            + "{\"r\":1,\"c\":2,\"v\":{\"v\":\"007\",\"m\":\"007\",\"ct\":{\"fa\":\"@\",\"t\":\"s\"}}},"
            // 数据集展开出来的数字文本，格式为数值：写成数值
            + "{\"r\":2,\"c\":1,\"v\":{\"v\":\"76.5\",\"m\":\"76.5\",\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"}}},"
            // 公式
            + "{\"r\":3,\"c\":1,\"v\":{\"v\":\"\",\"f\":\"=SUM(B2:B3)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
            // 纵向合并 A5:A6
            + "{\"r\":4,\"c\":0,\"v\":{\"v\":\"合并\",\"m\":\"合并\",\"mc\":{\"r\":4,\"c\":0,\"rs\":2,\"cs\":1}}},"
            // 日期
            + "{\"r\":6,\"c\":0,\"v\":{\"v\":\"2024-03-05\",\"m\":\"2024-03-05\",\"ct\":{\"fa\":\"yyyy-MM-dd\",\"t\":\"d\"}}},"
            // v 直接是字符串
            + "{\"r\":7,\"c\":0,\"v\":\"纯文本\"}"
            + "]}]";

    @Test
    public void testToXlsx_valuesMergesFormulasAndDimensions() throws IOException {
        // 调用，并断言：用样例工作簿 WORKBOOK 生成 xlsx 并用 POI 读回
        try (XSSFWorkbook wb = roundTrip(parse(WORKBOOK))) {
            // 断言：工作表、单元格值与类型、合并区域、行列尺寸（分项见下）
            assertEquals(1, wb.getNumberOfSheets());
            Sheet sheet = wb.getSheetAt(0);
            assertEquals("销售报表", sheet.getSheetName());

            // 中文
            assertEquals("销售报表", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("名称", sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals("纯文本", sheet.getRow(7).getCell(0).getStringCellValue());
            // 数字：ct.t = n 的数值与数字文本都是数值单元格
            Cell number = sheet.getRow(1).getCell(1);
            assertEquals(CellType.NUMERIC, number.getCellType());
            assertEquals(123.5, number.getNumericCellValue(), 0.0001);
            Cell numberText = sheet.getRow(2).getCell(1);
            assertEquals(CellType.NUMERIC, numberText.getCellType());
            assertEquals(76.5, numberText.getNumericCellValue(), 0.0001);
            assertEquals("#,##0.00", numberText.getCellStyle().getDataFormatString());
            // 字符串格式保留前导零
            Cell text = sheet.getRow(1).getCell(2);
            assertEquals(CellType.STRING, text.getCellType());
            assertEquals("007", text.getStringCellValue());
            // 公式：去掉开头的 =，POI 能计算出 123.5 + 76.5 = 200
            Cell formula = sheet.getRow(3).getCell(1);
            assertEquals(CellType.FORMULA, formula.getCellType());
            assertEquals("SUM(B2:B3)", formula.getCellFormula());
            assertEquals(200.0, wb.getCreationHelper().createFormulaEvaluator().evaluate(formula).getNumberValue(), 0.0001);
            // 日期
            Cell date = sheet.getRow(6).getCell(0);
            assertTrue(DateUtil.isCellDateFormatted(date));
            assertEquals(LocalDate.of(2024, 3, 5), date.getLocalDateTimeCellValue().toLocalDate());

            // 合并区域：A1:C1、A5:A6（被覆盖的单元格不产生合并）
            List<String> merged = sheet.getMergedRegions().stream().map(CellRangeAddress::formatAsString)
                    .sorted().collect(Collectors.toList());
            assertEquals(Arrays.asList("A1:C1", "A5:A6"), merged);

            // 行列数：最后一行 7（第 8 行），第 1 行有 3 个单元格
            assertEquals(7, sheet.getLastRowNum());
            assertEquals(3, sheet.getRow(1).getLastCellNum());
            // 列宽 = 像素 × 32；行高 30pt
            assertEquals(100 * 32, sheet.getColumnWidth(0));
            assertEquals(80 * 32, sheet.getColumnWidth(1));
            assertEquals(30f, sheet.getRow(0).getHeightInPoints(), 0.01);
        }
    }

    /**
     * 设计器里保存的公式结果（v）是对着未展开的占位符算出来的（0、#VALUE!）；导出的缓存值必须按展开后的数据重算，
     * 不能保留设计器里的旧结果。不依赖公式计算器读取：直接读缓存值
     */
    @Test
    public void testToXlsx_formulaCachedValuesRecalculatedFromExpandedData() throws IOException {
        // 准备参数：带设计器旧公式结果的工作表（各行含义见下方说明）
        String json = "[{\"name\":\"s\",\"celldata\":["
                // 展开后的数值列（数据集展开出来的数字文本，格式为数值）
                + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"20997.00\",\"ct\":{\"fa\":\"##0.00\",\"t\":\"n\"}}},"
                + "{\"r\":2,\"c\":0,\"v\":{\"v\":\"3990.00\",\"ct\":{\"fa\":\"##0.00\",\"t\":\"n\"}}},"
                + "{\"r\":3,\"c\":0,\"v\":{\"v\":\"4485.00\",\"ct\":{\"fa\":\"##0.00\",\"t\":\"n\"}}},"
                // 静态单价
                + "{\"r\":0,\"c\":2,\"v\":{\"v\":2,\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
                // 带旧结果的公式：求和 0、行内计算 #VALUE!、引用静态单元格、计数、平均值
                + "{\"r\":0,\"c\":1,\"v\":{\"v\":0,\"f\":\"=SUM(A2:A4)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
                + "{\"r\":1,\"c\":1,\"v\":{\"v\":\"#VALUE!\",\"f\":\"=A2*0.1\",\"ct\":{\"fa\":\"General\",\"t\":\"e\"}}},"
                + "{\"r\":2,\"c\":1,\"v\":{\"v\":\"#VALUE!\",\"f\":\"=A3*$C$1\",\"ct\":{\"fa\":\"General\",\"t\":\"e\"}}},"
                + "{\"r\":3,\"c\":1,\"v\":{\"v\":0,\"f\":\"COUNT(A2:A4)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
                + "{\"r\":4,\"c\":1,\"v\":{\"v\":\"#VALUE!\",\"f\":\"=AVERAGE(A2:A4)\",\"ct\":{\"fa\":\"General\",\"t\":\"e\"}}},"
                // 循环引用：导出不失败，缓存值是错误值
                + "{\"r\":5,\"c\":1,\"v\":{\"v\":0,\"f\":\"=B7\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
                + "{\"r\":6,\"c\":1,\"v\":{\"v\":0,\"f\":\"=B6\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
                // 不认识的函数：公式照写，计算失败不影响导出
                + "{\"r\":7,\"c\":1,\"v\":{\"v\":0,\"f\":\"=NO_SUCH_FUNC(A2)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
                // 无法解析的公式：设计器存的旧结果 5 不保留
                + "{\"r\":8,\"c\":1,\"v\":{\"v\":5,\"f\":\"=SUM((\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}}"
                + "]}]";

        // 调用，并断言：生成 xlsx 并读回
        try (XSSFWorkbook wb = roundTrip(parse(json))) {
            Sheet sheet = wb.getSheetAt(0);
            // 断言：公式的缓存值按展开后的数据重算
            assertEquals("SUM(A2:A4)", sheet.getRow(0).getCell(1).getCellFormula());
            assertEquals(29472.0, sheet.getRow(0).getCell(1).getNumericCellValue(), 0.0001);
            assertEquals(2099.7, sheet.getRow(1).getCell(1).getNumericCellValue(), 0.0001);
            assertEquals(7980.0, sheet.getRow(2).getCell(1).getNumericCellValue(), 0.0001);
            assertEquals(3.0, sheet.getRow(3).getCell(1).getNumericCellValue(), 0.0001);
            assertEquals(9824.0, sheet.getRow(4).getCell(1).getNumericCellValue(), 0.0001);
            // 断言：循环引用不使导出失败，缓存值统一为 #VALUE!（不是 POI 内部的 ~CIRCULAR~REF~）
            Cell circular = sheet.getRow(5).getCell(1);
            assertEquals(CellType.FORMULA, circular.getCellType());
            assertEquals(CellType.ERROR, circular.getCachedFormulaResultType());
            assertEquals(FormulaError.VALUE.getCode(), circular.getErrorCellValue());
            // 断言：不认识的函数公式照写，计算失败的缓存值统一为 #VALUE!
            Cell unknownFunc = sheet.getRow(7).getCell(1);
            assertEquals(CellType.FORMULA, unknownFunc.getCellType());
            assertEquals("NO_SUCH_FUNC(A2)", unknownFunc.getCellFormula());
            assertEquals(CellType.ERROR, unknownFunc.getCachedFormulaResultType());
            assertEquals(FormulaError.VALUE.getCode(), unknownFunc.getErrorCellValue());
            // 断言：无法解析的公式同计算失败显示 #VALUE!，不保留旧结果
            Cell unparsable = sheet.getRow(8).getCell(1);
            assertEquals(CellType.ERROR, unparsable.getCellType());
            assertEquals(FormulaError.VALUE.getCode(), unparsable.getErrorCellValue());
        }
    }

    /**
     * 公式工作簿：第一个工作表「汇总」的 B 列都是带设计器旧结果的公式，引用第二个工作表「明细」、日期、无法计算、Excel 错误值、
     * 无法解析各一种；预览、xlsx、PDF 共用（{@link AjXlsPdfWriterTest}）
     */
    static final String FORMULA_WORKBOOK = "[{\"name\":\"汇总\",\"celldata\":["
            + "{\"r\":0,\"c\":0,\"v\":{\"v\":46023,\"m\":\"2026-01-01\",\"ct\":{\"fa\":\"yyyy-MM-dd\",\"t\":\"d\"}}},"
            // 跨工作表：明细!A1 * 2，千分位两位小数
            + "{\"r\":0,\"c\":1,\"v\":{\"v\":0,\"m\":\"0.00\",\"f\":\"=明细!A1*2\",\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"}}},"
            // 跨工作表，旧结果是错误值：算出数值后值类型改回 n
            + "{\"r\":1,\"c\":1,\"v\":{\"v\":\"#VALUE!\",\"m\":\"#VALUE!\",\"f\":\"=明细!A1+明细!A2\",\"ct\":{\"fa\":\"General\",\"t\":\"e\"}}},"
            // 日期：A1 加一天，按日期格式显示
            + "{\"r\":2,\"c\":1,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=A1+1\",\"ct\":{\"fa\":\"yyyy-MM-dd\",\"t\":\"d\"}}},"
            // 无法计算：不认识的函数、循环引用
            + "{\"r\":3,\"c\":1,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=NO_SUCH_FUNC(1)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
            + "{\"r\":4,\"c\":1,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=B5\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
            // Excel 自己的错误值照常显示
            + "{\"r\":5,\"c\":1,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=1/0\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
            // 无法解析：旧结果 5 不保留
            + "{\"r\":6,\"c\":1,\"v\":{\"v\":5,\"m\":\"5\",\"f\":\"=SUM((\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}}"
            + "]},{\"name\":\"明细\",\"celldata\":["
            + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"1234.5\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
            + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"10\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}}"
            + "]}]";

    @Test
    public void testRecalculateFormulas_sameResultAsXlsx() throws IOException {
        // 准备参数：带设计器旧结果的公式工作簿
        List<JSONObject> preview = parse(FORMULA_WORKBOOK);

        // 调用：预览重算
        AjXlsExportUtil.recalculateFormulas(preview);
        // 断言：v.m 按值格式显示重算结果，v.v 是原始值，公式 f 保留
        JSONArray cells = preview.get(0).getJSONArray("celldata");
        JSONObject crossSheet = cells.getJSONObject(1).getJSONObject("v");
        assertEquals(2469.0, crossSheet.getDoubleValue("v"), 0.0001);
        assertEquals("2,469.00", crossSheet.getString("m"));
        assertEquals("=明细!A1*2", crossSheet.getString("f"));
        assertEquals("#,##0.00", crossSheet.getJSONObject("ct").getString("fa")); // 值格式保留
        // 旧结果是错误值、现在算出数值：值类型改回 n
        JSONObject oldError = cells.getJSONObject(2).getJSONObject("v");
        assertEquals("1244.5", oldError.getString("m"));
        assertEquals("n", oldError.getJSONObject("ct").getString("t"));
        // 日期：按日期格式显示，值是日期序列号，值类型仍是 d
        JSONObject date = cells.getJSONObject(3).getJSONObject("v");
        assertEquals("2026-01-02", date.getString("m"));
        assertEquals(46024.0, date.getDoubleValue("v"), 0.0001);
        assertEquals("d", date.getJSONObject("ct").getString("t"));
        // 无法计算：不认识的函数、循环引用统一显示 #VALUE!，值类型 e
        for (int i : new int[]{4, 5}) {
            JSONObject failed = cells.getJSONObject(i).getJSONObject("v");
            assertEquals("#VALUE!", failed.getString("v"));
            assertEquals("#VALUE!", failed.getString("m"));
            assertEquals("e", failed.getJSONObject("ct").getString("t"));
        }
        // Excel 的错误值照常显示
        assertEquals("#DIV/0!", cells.getJSONObject(6).getJSONObject("v").getString("m"));
        // 无法解析的公式同样显示 #VALUE!，公式保留，便于在设计器里修改
        JSONObject unparsable = cells.getJSONObject(7).getJSONObject("v");
        assertEquals("#VALUE!", unparsable.getString("v"));
        assertEquals("#VALUE!", unparsable.getString("m"));
        assertEquals("e", unparsable.getJSONObject("ct").getString("t"));
        assertEquals("=SUM((", unparsable.getString("f"));

        // 断言：与导出的 xlsx 缓存值逐格一致（按同一个格式化器读缓存值）
        try (XSSFWorkbook wb = roundTrip(parse(FORMULA_WORKBOOK))) {
            DataFormatter formatter = AjXlsExportUtil.newFormulaResultFormatter();
            Sheet sheet = wb.getSheetAt(0);
            for (int r = 0; r <= 6; r++) {
                assertEquals(cells.getJSONObject(r + 1).getJSONObject("v").getString("m"),
                        formatter.formatCellValue(sheet.getRow(r).getCell(1)), "B" + (r + 1));
            }
        }
    }

    @Test
    public void testRecalculateFormulas_noFormula_unchanged() {
        // 准备参数：没有公式的工作簿，旧显示文本 m 与值 v 不同，被改写就能看出来
        List<JSONObject> sheets = parse("[{\"name\":\"s\",\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":1234.5,\"m\":\"旧文本\",\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"}}},"
                + "{\"r\":1,\"c\":0,\"v\":\"文本\"}]}]");
        String before = JSON.toJSONString(sheets);

        // 调用
        AjXlsExportUtil.recalculateFormulas(sheets);
        // 断言：内容不变
        assertEquals(before, JSON.toJSONString(sheets));
    }

    @Test
    public void testToXlsx_styles_fontFillAlignmentAndBorders() throws IOException {
        // 调用，并断言：用样例工作簿 WORKBOOK 生成 xlsx 并读回
        try (XSSFWorkbook wb = roundTrip(parse(WORKBOOK))) {
            Sheet sheet = wb.getSheetAt(0);
            // 断言：标题单元格的字体、填充、对齐
            CellStyle title = sheet.getRow(0).getCell(0).getCellStyle();
            XSSFFont font = (XSSFFont) wb.getFontAt(title.getFontIndex());
            assertTrue(font.getBold());
            assertEquals(16, font.getFontHeightInPoints());
            // 精确颜色：fc rgb(255, 0, 0)、背景 #ffcc00（源会近似到调色板）
            assertArrayEquals(new byte[]{(byte) 255, 0, 0}, font.getXSSFColor().getRGB());
            assertEquals(FillPatternType.SOLID_FOREGROUND, title.getFillPattern());
            assertArrayEquals(new byte[]{(byte) 0xff, (byte) 0xcc, 0}, ((XSSFColor) title.getFillForegroundColorColor()).getRGB());
            assertEquals(HorizontalAlignment.CENTER, title.getAlignment());
            assertEquals(VerticalAlignment.CENTER, title.getVerticalAlignment()); // 默认居中

            // 单个单元格边框：四边都有，红色
            CellStyle bordered = sheet.getRow(1).getCell(0).getCellStyle();
            assertEquals(BorderStyle.THIN, bordered.getBorderLeft());
            assertEquals(BorderStyle.THIN, bordered.getBorderTop());
            assertArrayEquals(new byte[]{(byte) 255, 0, 0},
                    ((org.apache.poi.xssf.usermodel.XSSFCellStyle) bordered).getLeftBorderXSSFColor().getRGB());
            // 选区边框 border-bottom（style 5 = THICK）：只改选区内的单元格自己的样式
            assertEquals(BorderStyle.THICK, sheet.getRow(2).getCell(1).getCellStyle().getBorderBottom());
            // 没有边框的单元格不受影响（源会改到共用样式）
            assertEquals(BorderStyle.NONE, sheet.getRow(1).getCell(2).getCellStyle().getBorderLeft());
            assertEquals(BorderStyle.NONE, sheet.getRow(1).getCell(2).getCellStyle().getBorderBottom());
            // 选区里原本不存在的单元格被创建出来
            assertNotNull(sheet.getRow(2).getCell(0));
            assertEquals(BorderStyle.THICK, sheet.getRow(2).getCell(0).getCellStyle().getBorderBottom());
        }
    }

    @Test
    public void testToXlsx_manyCellsShareStyles_noStyleOverflow() throws IOException {
        // 源每个单元格新建一个样式，超过 64000 个会失败；这里 70000 个同样式单元格
        StringBuilder cells = new StringBuilder();
        for (int r = 0; r < 70000; r++) {
            if (r > 0) {
                cells.append(',');
            }
            cells.append("{\"r\":").append(r).append(",\"c\":0,\"v\":{\"v\":\"行").append(r).append("\",\"bl\":1,\"bg\":\"#eeeeee\"}}");
        }
        List<JSONObject> sheets = parse("[{\"name\":\"big\",\"celldata\":[" + cells + "]}]");

        // 调用，并断言：生成 xlsx 并读回
        try (XSSFWorkbook wb = roundTrip(sheets)) {
            // 断言：70000 行全部写出，样式被共用，样式数远小于单元格数
            Sheet sheet = wb.getSheetAt(0);
            assertEquals(69999, sheet.getLastRowNum());
            assertEquals("行69999", sheet.getRow(69999).getCell(0).getStringCellValue());
            assertTrue(wb.getNumCellStyles() < 10, "样式数：" + wb.getNumCellStyles());
        }
    }

    @Test
    public void testToXlsx_expandedStyledCellsWithoutValue_keepFillAndMerge() throws IOException {
        // 准备参数：只有背景色的 A1、左上角为空的合并区域 A2:B3（背景色），经展开器处理后导出（UP-04：源展开时丢弃这两类单元格）
        List<JSONObject> sheets = parse("[{\"name\":\"s\",\"config\":{\"merge\":{\"1_0\":{\"r\":1,\"c\":0,\"rs\":2,\"cs\":2}}},\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"bg\":\"#ff0000\"}},"
                + "{\"r\":1,\"c\":0,\"v\":{\"bg\":\"#00ff00\",\"mc\":{\"r\":1,\"c\":0,\"rs\":2,\"cs\":2}}},"
                + "{\"r\":1,\"c\":1,\"v\":{\"mc\":{\"r\":1,\"c\":0}}}]}]");
        new AjExcelSheetExpander(null, null, null).expand(sheets);

        // 调用，并断言
        try (XSSFWorkbook wb = roundTrip(sheets)) {
            Sheet sheet = wb.getSheetAt(0);
            // 断言：A1 保留红色填充，内容为空
            CellStyle a1 = sheet.getRow(0).getCell(0).getCellStyle();
            assertEquals(FillPatternType.SOLID_FOREGROUND, a1.getFillPattern());
            assertArrayEquals(new byte[]{(byte) 0xff, 0, 0}, ((XSSFColor) a1.getFillForegroundColorColor()).getRGB());
            assertEquals("", sheet.getRow(0).getCell(0).getStringCellValue());
            // 断言：A2:B3 保留合并与绿色填充
            assertEquals(1, sheet.getNumMergedRegions());
            assertEquals("A2:B3", sheet.getMergedRegion(0).formatAsString());
            assertArrayEquals(new byte[]{0, (byte) 0xff, 0},
                    ((XSSFColor) sheet.getRow(1).getCell(0).getCellStyle().getFillForegroundColorColor()).getRGB());
        }
    }

    /**
     * 没有值的富文本：A1:B1 合并（被覆盖的 B1 带隐藏值），A1 没有 v.v 键，A2 的 v.v 为空串，A3 的 v.v 为 null；C 列用 LEN 引用它们
     */
    private static final String RICH_TEXT_JSON = "[{\"name\":\"s\",\"config\":{\"merge\":{\"0_0\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":2}}},"
            + "\"celldata\":["
            + "{\"r\":0,\"c\":0,\"v\":{\"ct\":{\"fa\":\"General\",\"t\":\"inlineStr\",\"s\":[{\"v\":\"AB\",\"bl\":1},"
            + "{\"v\":\"CD\",\"fc\":\"#ff0000\"}]},\"mc\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":2}}},"
            + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"隐藏\",\"m\":\"隐藏\",\"mc\":{\"r\":0,\"c\":0}}},"
            + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"\",\"ct\":{\"fa\":\"General\",\"t\":\"inlineStr\",\"s\":[{\"v\":\"甲\"},{\"v\":\"乙丙\"}]}}},"
            + "{\"r\":2,\"c\":0,\"v\":{\"v\":null,\"ct\":{\"fa\":\"General\",\"t\":\"inlineStr\",\"s\":[{\"v\":\"x\"},{\"v\":\"yz\"}]}}},"
            + "{\"r\":0,\"c\":2,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=LEN(A1)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
            + "{\"r\":1,\"c\":2,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=LEN(A2)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
            + "{\"r\":2,\"c\":2,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=LEN(A3)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}}]}]";

    @Test
    public void testRecalculateAndToXlsx_richTextWithoutValue_fullTextAndJsonUnchanged() throws IOException {
        // 准备参数：经展开器处理（同预览、导出）
        List<JSONObject> sheets = parse(RICH_TEXT_JSON);
        new AjExcelSheetExpander(null, null, null).expand(sheets);
        // 展开时深拷贝会丢掉值为 null 的键，这里补回 A3 显式的 v.v = null
        for (Object item : sheets.get(0).getJSONArray("celldata")) {
            JSONObject cell = (JSONObject) item;
            if (cell.getIntValue("r") == 2 && cell.getIntValue("c") == 0) {
                cell.getJSONObject("v").put("v", null);
            }
        }
        String richCellsBefore = richTextCells(sheets);
        assertTrue(richCellsBefore.contains("\"v\":null"), richCellsBefore);

        // 调用：预览用的公式重算
        AjXlsExportUtil.recalculateFormulas(sheets);
        // 断言：LEN 按全部段落计算；富文本单元格的 JSON 不被改写（不补 v.v，各段原样）
        JSONArray cells = sheets.get(0).getJSONArray("celldata");
        assertEquals(richCellsBefore, richTextCells(sheets));
        assertEquals("4", formulaText(cells, 0));
        assertEquals("3", formulaText(cells, 1));
        assertEquals("3", formulaText(cells, 2));

        // 调用：导出 xlsx
        try (XSSFWorkbook wb = roundTrip(sheets)) {
            Sheet sheet = wb.getSheetAt(0);
            // 断言：完整文字；A1 两段保留各自的字体；合并保留，被覆盖的 B1 不写隐藏值
            XSSFRichTextString a1 = (XSSFRichTextString) sheet.getRow(0).getCell(0).getRichStringCellValue();
            assertEquals("ABCD", a1.getString());
            assertEquals(2, a1.numFormattingRuns());
            assertTrue(a1.getFontOfFormattingRun(0).getBold());
            assertFalse(a1.getFontOfFormattingRun(1).getBold());
            assertArrayEquals(new byte[]{(byte) 0xff, 0, 0}, a1.getFontOfFormattingRun(1).getXSSFColor().getRGB());
            assertTrue(sheet.getRow(0).getCell(0).getCellStyle().getWrapText());
            assertEquals("甲乙丙", sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals("xyz", sheet.getRow(2).getCell(0).getStringCellValue());
            assertEquals("A1:B1", sheet.getMergedRegion(0).formatAsString());
            assertEquals("", sheet.getRow(0).getCell(1).getStringCellValue());
            assertEquals(4, sheet.getRow(0).getCell(2).getNumericCellValue());
        }
    }

    /**
     * 第 0 列（富文本）单元格的 JSON
     */
    private static String richTextCells(List<JSONObject> sheets) {
        return sheets.get(0).getJSONArray("celldata").stream()
                .filter(cell -> ((JSONObject) cell).getIntValue("c") == 0)
                .map(cell -> JSON.toJSONString(cell, com.alibaba.fastjson2.JSONWriter.Feature.WriteNulls))
                .collect(Collectors.joining("\n"));
    }

    /**
     * 第 row 行 C 列公式的显示文本
     */
    private static String formulaText(JSONArray cells, int row) {
        for (Object item : cells) {
            JSONObject cell = (JSONObject) item;
            if (cell.getIntValue("r") == row && cell.getIntValue("c") == 2) {
                return cell.getJSONObject("v").getString("m");
            }
        }
        return fail("没有 (" + row + ",2)");
    }

    @Test
    public void testToXlsx_sheetNamesAreSanitizedAndDeduplicated() throws IOException {
        // 调用，并断言：导出两个非法字符的同名工作表和一个没有名称的工作表
        try (XSSFWorkbook wb = roundTrip(parse("[{\"name\":\"a/b\"},{\"name\":\"a/b\"},{}]"))) {
            // 断言：非法字符被替换，重名自动加序号，没有名称的按位置命名
            assertEquals(3, wb.getNumberOfSheets());
            assertEquals("a b", wb.getSheetName(0)); // POI 把非法字符换成空格
            assertEquals("a b(1)", wb.getSheetName(1));
            assertEquals("sheet2", wb.getSheetName(2));
        }
    }

    @Test
    public void testToXlsx_noSheets_stillProducesAValidWorkbook() throws IOException {
        // 调用，并断言：没有任何工作表
        try (XSSFWorkbook wb = roundTrip(new ArrayList<>())) {
            // 断言：仍生成合法的工作簿
            assertEquals(1, wb.getNumberOfSheets());
        }
    }

    @Test
    public void testToXlsx_invalidInputsAreTolerated() throws IOException {
        // 重叠的合并区域、1x1 合并、超界的行列、非法边框样式、无法解析的颜色和公式：都不能让导出失败
        String json = "[{\"name\":\"s\",\"config\":{\"columnlen\":{\"3\":99999},\"borderInfo\":[{\"rangeType\":\"cell\",\"value\":{\"row_index\":2,\"col_index\":2,\"l\":{\"style\":99}}}]},\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"A\",\"bg\":\"not-a-color\",\"mc\":{\"r\":0,\"c\":0,\"rs\":2,\"cs\":2}}},"
                + "{\"r\":1,\"c\":1,\"v\":{\"v\":\"B\",\"mc\":{\"r\":1,\"c\":1,\"rs\":2,\"cs\":2}}},"
                + "{\"r\":5,\"c\":0,\"v\":{\"v\":\"C\",\"mc\":{\"r\":5,\"c\":0,\"rs\":1,\"cs\":1}}},"
                + "{\"r\":5,\"c\":1,\"v\":{\"v\":\"D\",\"f\":\"=NOT_A_FUNC((\"}},"
                + "{\"r\":2000000,\"c\":0,\"v\":{\"v\":\"越界\"}},"
                + "{\"r\":0,\"c\":99999,\"v\":{\"v\":\"越界\"}}]}]";

        // 调用，并断言：生成 xlsx 并读回
        try (XSSFWorkbook wb = roundTrip(parse(json))) {
            // 断言：导出成功，非法内容被忽略或限制
            Sheet sheet = wb.getSheetAt(0);
            assertEquals(1, sheet.getNumMergedRegions()); // 与已有区域重叠的、1x1 的都被忽略
            assertEquals("A1:B2", sheet.getMergedRegion(0).formatAsString());
            assertEquals(FormulaError.VALUE.getCode(), sheet.getRow(5).getCell(1).getErrorCellValue()); // 无法解析的公式不保留旧值
            assertEquals(255 * 256, sheet.getColumnWidth(3)); // 列宽被限制在上限
        }
    }

    @Test
    public void testToXlsx_rangeBorderBeyondSheet_onlyInsidePartApplied() throws IOException {
        // 选区不限大小（同源），超出 xlsx 行列范围的部分不遍历：右下角超出到 int 上限、左上角为负数
        String json = "[{\"name\":\"s\",\"config\":{\"borderInfo\":["
                + "{\"rangeType\":\"range\",\"borderType\":\"border-all\",\"style\":\"1\",\"color\":\"#000000\","
                + "\"range\":[{\"row\":[1048574,2147483647],\"column\":[16382,2147483647]}]},"
                + "{\"rangeType\":\"range\",\"borderType\":\"border-all\",\"style\":\"5\",\"color\":\"#000000\","
                + "\"range\":[{\"row\":[-3,0],\"column\":[-3,0]}]}]},"
                + "\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"v\":\"A\"}}]}]";

        // 调用，并断言：生成 xlsx 并读回
        try (XSSFWorkbook wb = roundTrip(parse(json))) {
            Sheet sheet = wb.getSheetAt(0);
            // 断言：右下角超界选区中位于工作表范围内的单元格被加上边框
            for (int r = 1048574; r <= 1048575; r++) {
                for (int c = 16382; c <= 16383; c++) {
                    assertEquals(BorderStyle.THIN, sheet.getRow(r).getCell(c).getCellStyle().getBorderBottom());
                }
            }
            // 断言：左上角为负数的选区只作用到范围内的 A1
            assertEquals(BorderStyle.THICK, sheet.getRow(0).getCell(0).getCellStyle().getBorderTop());
            assertEquals("A", sheet.getRow(0).getCell(0).getStringCellValue());
        }
    }

    @Test
    public void testParseColor() {
        // rgb、rgba、3/6/8 位十六进制转成 RGB 整数，非法值返回 -1
        assertEquals(0xff0000, AjXlsExportUtil.parseColor("rgb(255, 0, 0)"));
        assertEquals(0x0a141e, AjXlsExportUtil.parseColor("rgba(10, 20, 30, 0.5)"));
        assertEquals(0xffcc00, AjXlsExportUtil.parseColor("#ffcc00"));
        assertEquals(0x112233, AjXlsExportUtil.parseColor("#123"));
        assertEquals(0x000000, AjXlsExportUtil.parseColor("#000"));
        assertEquals(0x336699, AjXlsExportUtil.parseColor("#ff336699")); // 带透明度的 8 位，同源丢弃前两位
        assertEquals(-1, AjXlsExportUtil.parseColor("rgb(300, 0, 0)"));
        assertEquals(-1, AjXlsExportUtil.parseColor("red"));
        assertEquals(-1, AjXlsExportUtil.parseColor(null));
    }

    // 上游跟进：图片、页面设置

    /**
     * @return 指定大小的 PNG 图片内容
     */
    private static byte[] png(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static String image(String src, int left, int top, int width, int height, String crop) {
        return "{\"type\":\"3\",\"src\":\"" + src + "\",\"default\":{\"left\":" + left + ",\"top\":" + top + ",\"width\":" + width
                + ",\"height\":" + height + "}" + (crop == null ? "" : ",\"crop\":" + crop) + "}";
    }

    private static List<XSSFPicture> pictures(Sheet sheet) {
        XSSFDrawing drawing = ((XSSFSheet) sheet).getDrawingPatriarch();
        if (drawing == null) {
            return new ArrayList<>();
        }
        return drawing.getShapes().stream().filter(shape -> shape instanceof XSSFPicture)
                .map(shape -> (XSSFPicture) shape).collect(Collectors.toList());
    }

    /**
     * @return 锚点覆盖的宽度（EMU），从起始格的偏移量走到结束格的偏移量
     */
    private static long anchorWidth(Sheet sheet, XSSFClientAnchor anchor) {
        long width = 0;
        for (int c = anchor.getCol1(); c < anchor.getCol2(); c++) {
            width += Math.round(sheet.getColumnWidthInPixels(c) * Units.EMU_PER_PIXEL);
        }
        return width - anchor.getDx1() + anchor.getDx2();
    }

    private static long anchorHeight(Sheet sheet, XSSFClientAnchor anchor) {
        long height = 0;
        for (int r = anchor.getRow1(); r < anchor.getRow2(); r++) {
            Row row = sheet.getRow(r);
            height += Math.round((row != null ? row.getHeightInPoints() : sheet.getDefaultRowHeightInPoints()) * Units.EMU_PER_POINT);
        }
        return height - anchor.getDy1() + anchor.getDy2();
    }

    @Test
    public void testToXlsx_images_embeddedAndReaderOnly_atPreviewPosition() throws IOException {
        // 准备参数（上游跟进 UP-06）：预览默认列宽 73、行高 19，每格另加 1 像素网格线
        // 1. 嵌入的 PNG：left 84 落在 B 列（74 起）内 10 像素，top 25 落在第 2 行（20 起）内 5 像素，40×20
        // 2. 宿主文件服务的地址：由 imageReader 读取，放在 C5（left 148、top 80）
        // 3. 裁剪过的嵌入图片：原图 100×50，可见区域为中间 50×50，放在 A8
        // 4. 读不到的外部地址、坏的 base64、不是图片的内容、缺少位置：跳过，不中断导出
        byte[] png = png(40, 20);
        String dataUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString(png);
        String hostUrl = "https://example.com/admin-api/infra/file/4/get/a.png";
        String json = "[{\"name\":\"图片\",\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"v\":\"标题\"}}],\"images\":{"
                + "\"img1\":" + image(dataUrl, 84, 25, 40, 20, "{\"width\":40,\"height\":20,\"offsetLeft\":0,\"offsetTop\":0}") + ","
                + "\"img2\":" + image(hostUrl, 148, 80, 30, 30, null) + ","
                + "\"img3\":" + image(dataUrl, -25, 140, 100, 50, "{\"width\":50,\"height\":50,\"offsetLeft\":25,\"offsetTop\":0}") + ","
                + "\"img4\":" + image("http://10.0.0.1/inner.png", 0, 0, 10, 10, null) + ","
                + "\"img5\":" + image("data:image/png;base64,@@@", 0, 0, 10, 10, null) + ","
                + "\"img6\":" + image("data:text/plain;base64,aGVsbG8=", 0, 0, 10, 10, null) + ","
                + "\"img7\":{\"src\":\"" + dataUrl + "\"}}}]";
        List<String> requested = new ArrayList<>();

        // 调用
        byte[] xlsx = AjXlsExportUtil.toXlsxBytes(parse(json), url -> {
            requested.add(url);
            return url.equals(hostUrl) ? png : null;
        });
        // 断言：只有非嵌入的地址交给 imageReader，工具本身不读地址
        assertEquals(Arrays.asList("http://10.0.0.1/inner.png", hostUrl), requested.stream().sorted().collect(Collectors.toList()));
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            Sheet sheet = wb.getSheetAt(0);
            assertEquals("标题", sheet.getRow(0).getCell(0).getStringCellValue());
            List<XSSFPicture> pictures = pictures(sheet);
            assertEquals(3, pictures.size());
            pictures.sort(Comparator.comparingInt((XSSFPicture p) -> p.getClientAnchor().getRow1())
                    .thenComparingInt(p -> p.getClientAnchor().getCol1()));
            // 嵌入的图片：B2，格内偏移按预览比例，大小 40×20 像素
            XSSFClientAnchor anchor1 = pictures.get(0).getClientAnchor();
            assertEquals(1, anchor1.getCol1());
            assertEquals(1, anchor1.getRow1());
            assertEquals(Math.round(10.0 / 74 * sheet.getColumnWidthInPixels(1) * Units.EMU_PER_PIXEL), anchor1.getDx1(), 1);
            assertEquals(40L * Units.EMU_PER_PIXEL, anchorWidth(sheet, anchor1), 2);
            assertEquals(20L * Units.EMU_PER_PIXEL, anchorHeight(sheet, anchor1), 2);
            assertEquals(Workbook.PICTURE_TYPE_PNG, pictures.get(0).getPictureData().getPictureType());
            assertArrayEquals(png, pictures.get(0).getPictureData().getData());
            // 宿主文件服务的图片：C5 左上角
            XSSFClientAnchor anchor2 = pictures.get(1).getClientAnchor();
            assertEquals(2, anchor2.getCol1());
            assertEquals(4, anchor2.getRow1());
            assertEquals(0, anchor2.getDx1());
            assertEquals(30L * Units.EMU_PER_PIXEL, anchorWidth(sheet, anchor2), 2);
            // 裁剪过的图片：按可见区域摆放（-25 + 25 = 0 → A 列），写入左右各裁掉 25% 的比例
            XSSFPicture cropped = pictures.get(2);
            assertEquals(0, cropped.getClientAnchor().getCol1());
            assertEquals(7, cropped.getClientAnchor().getRow1());
            assertEquals(50L * Units.EMU_PER_PIXEL, anchorWidth(sheet, cropped.getClientAnchor()), 2);
            assertEquals(25_000, cropped.getCTPicture().getBlipFill().getSrcRect().getL());
            assertEquals(25_000, cropped.getCTPicture().getBlipFill().getSrcRect().getR());
            assertEquals(0, cropped.getCTPicture().getBlipFill().getSrcRect().getT());
        }

        // 调用
        try (XSSFWorkbook wb = roundTrip(parse(json))) {
            // 断言：不传 imageReader 时只写嵌入的图片
            assertEquals(2, pictures(wb.getSheetAt(0)).size());
        }
    }

    @Test
    public void testToXlsx_imagesFollowPreviewColumnWidthsAndHiddenRows() throws IOException {
        // 准备参数：A 列预览宽 199（另加 1 像素网格线共 200），第 1 行隐藏、第 2 行高 39；图片 left 200、top 40
        String dataUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString(png(10, 10));
        String json = "[{\"name\":\"s\",\"config\":{\"columnlen\":{\"0\":199},\"rowlen\":{\"1\":39},\"rowhidden\":{\"0\":0}},"
                + "\"celldata\":[],\"images\":{\"img\":" + image(dataUrl, 200, 40, 10, 10, null) + "}}]";

        // 调用，并断言
        try (XSSFWorkbook wb = roundTrip(parse(json))) {
            // 断言：隐藏的第 1 行不占位，第 2 行占 40 像素，图片落在 B3 的左上角
            XSSFClientAnchor anchor = pictures(wb.getSheetAt(0)).get(0).getClientAnchor();
            assertEquals(1, anchor.getCol1());
            assertEquals(2, anchor.getRow1());
            assertEquals(0, anchor.getDx1());
            assertEquals(0, anchor.getDy1());
        }
    }

    @Test
    public void testToXlsx_pageOrientation_onlyWhenConfigured() throws IOException {
        // 准备参数（上游跟进 UP-F03）：查看设置放在第一个工作表上，作用于全部工作表
        String landscape = "[{\"name\":\"a\",\"ajViewConfig\":{\"pageOrientation\":\"landscape\"},\"celldata\":[]},"
                + "{\"name\":\"b\",\"celldata\":[]}]";
        String portrait = "[{\"name\":\"a\",\"ajViewConfig\":{\"pageOrientation\":\"portrait\"},\"celldata\":[]}]";
        String none = "[{\"name\":\"a\",\"ajViewConfig\":{\"hideHeaders\":true},\"celldata\":[]}]";

        assertTrue(AjXlsExportUtil.isStreamable(parse(landscape)));

        // 内存写出、流式写出（纯表格导出时默认走流式）的页面设置相同
        for (boolean streaming : new boolean[]{false, true}) {
            String writer = streaming ? "流式" : "内存";

            // 调用
            try (XSSFWorkbook wb = streaming ? streamingRoundTrip(parse(landscape)) : roundTrip(parse(landscape))) {
                // 断言：横向，A4、宽度缩放到一页、高度自动分页
                for (Sheet sheet : wb) {
                    assertTrue(sheet.getPrintSetup().getLandscape(), writer);
                    assertEquals(PrintSetup.A4_PAPERSIZE, sheet.getPrintSetup().getPaperSize(), writer);
                    assertTrue(sheet.getFitToPage(), writer);
                    assertEquals(1, sheet.getPrintSetup().getFitWidth(), writer);
                    assertEquals(0, sheet.getPrintSetup().getFitHeight(), writer);
                }
            }

            // 调用
            try (XSSFWorkbook wb = streaming ? streamingRoundTrip(parse(portrait)) : roundTrip(parse(portrait))) {
                // 断言：纵向
                assertFalse(wb.getSheetAt(0).getPrintSetup().getLandscape(), writer);
                assertEquals(PrintSetup.A4_PAPERSIZE, wb.getSheetAt(0).getPrintSetup().getPaperSize(), writer);
            }

            // 调用
            try (XSSFWorkbook wb = streaming ? streamingRoundTrip(parse(none)) : roundTrip(parse(none))) {
                // 断言：没有选纸张方向，不写页面设置（同源）
                assertFalse(((XSSFSheet) wb.getSheetAt(0)).getCTWorksheet().isSetPageSetup(), writer);
                assertFalse(wb.getSheetAt(0).getFitToPage(), writer);
            }
        }
    }

    @Test
    public void testToXlsxBytes_lineBreakWrap() throws IOException {
        // 准备参数：CRLF、单独 CR、LF 的未设 tb、tb 为 1（溢出）、0（截断）、2（自动换行），不带换行的（上游 ICC9BM、ICCAAJ）
        List<JSONObject> sheets = parse("[{\"name\":\"s\",\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"甲\\r\\n乙\",\"m\":\"甲\\r\\n乙\"}},"
                + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"甲\\r乙\",\"ct\":{\"fa\":\"@\",\"t\":\"s\"}}},"
                + "{\"r\":0,\"c\":2,\"v\":{\"v\":\"甲\\n乙\",\"tb\":\"1\"}},"
                + "{\"r\":0,\"c\":3,\"v\":{\"v\":\"甲\\n乙\",\"tb\":0}},"
                + "{\"r\":0,\"c\":4,\"v\":{\"v\":\"甲\\n乙\",\"tb\":\"2\"}},"
                + "{\"r\":0,\"c\":5,\"v\":{\"v\":\"甲乙\"}}]}]");
        assertTrue(AjXlsExportUtil.isStreamable(sheets));
        ByteArrayOutputStream streamed = new ByteArrayOutputStream();
        AjXlsExportUtil.writeXlsxStreaming(sheets, streamed);

        // 调用，并断言：内存写出、流式写出
        try (XSSFWorkbook wb = roundTrip(sheets);
             XSSFWorkbook streaming = new XSSFWorkbook(new ByteArrayInputStream(streamed.toByteArray()))) {
            for (XSSFWorkbook workbook : Arrays.asList(wb, streaming)) {
                Row row = workbook.getSheetAt(0).getRow(0);
                // 断言：值原样（CRLF、单独 CR 不改写）
                assertEquals("甲\r\n乙", row.getCell(0).getStringCellValue());
                assertEquals("甲\r乙", row.getCell(1).getStringCellValue());
                // 断言：未设 tb 的带换行文字自动换行；tb 为 1、0 不换行，tb 为 2 换行，不带换行的不变
                assertTrue(row.getCell(0).getCellStyle().getWrapText());
                assertTrue(row.getCell(1).getCellStyle().getWrapText());
                assertFalse(row.getCell(2).getCellStyle().getWrapText());
                assertFalse(row.getCell(3).getCellStyle().getWrapText());
                assertTrue(row.getCell(4).getCellStyle().getWrapText());
                assertFalse(row.getCell(5).getCellStyle().getWrapText());
            }
        }
    }

    // 上游 I9AKF7：流式写出

    private static XSSFWorkbook streamingRoundTrip(List<JSONObject> sheets) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        AjXlsExportUtil.writeXlsxStreaming(sheets, out);
        return new XSSFWorkbook(new ByteArrayInputStream(out.toByteArray()));
    }

    @Test
    public void testIsStreamable() {
        // 纯表格（合并、边框、格式、自动扩展）可以流式写出，见 AjExcelSheetExpanderTest#testExpand_deferred_streamingSameAsInMemory
        // 有公式、富文本、图片、图表的不能流式写出
        for (String extra : Arrays.asList(
                "\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"v\":1,\"f\":\"=SUM(A2:A3)\"}}]",
                "\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"ct\":{\"t\":\"inlineStr\",\"s\":[{\"v\":\"a\"}]}}}]",
                "\"images\":{\"img1\":{\"src\":\"data:image/png;base64,AA==\"}}",
                "\"chart\":[{\"chart_id\":\"c1\"}]")) {
            List<JSONObject> sheets = parse("[{\"name\":\"s\"," + extra + "}]");
            assertFalse(AjXlsExportUtil.isStreamable(sheets), extra);
        }
    }

    @Test
    public void testWriteXlsxStreaming_legacyRowLenKeysSameAsInMemory() throws IOException {
        // 准备参数：rowlen 的旧存法键（"0.0"、"002"、"4px"）；同一行号有多个键时取遍历顺序上最后一个有效值，
        // 0、负数、不是数字的行高不覆盖；没有内容的第 1 行不建；隐藏的空白第 3 行只建空的隐藏行，不设行高
        List<JSONObject> sheets = parse("[{\"name\":\"s\",\"config\":{\"rowhidden\":{\"3\":0}},\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"a\"}},{\"r\":2,\"c\":0,\"v\":{\"v\":\"b\"}},"
                + "{\"r\":4,\"c\":0,\"v\":{\"v\":\"c\"}},{\"r\":5,\"c\":0,\"v\":{\"v\":\"d\"}},"
                + "{\"r\":6,\"c\":0,\"v\":{\"v\":\"e\"}}]}]");
        JSONObject rowLen = new JSONObject();
        rowLen.put("0.0", 36);
        rowLen.put("002", 30);
        rowLen.put("4px", 32);
        rowLen.put("1", 50);
        rowLen.put("3.0", 40);
        rowLen.put("5", 20);
        rowLen.put("5.0", 0);
        rowLen.put("05", 26);
        rowLen.put("5px", "bad");
        rowLen.put("6", 28);
        rowLen.put("6.9", -1);
        sheets.get(0).getJSONObject("config").put("rowlen", rowLen);
        assertTrue(AjXlsExportUtil.isStreamable(sheets));

        // 调用，并断言：内存写出、流式写出
        try (XSSFWorkbook memory = roundTrip(sheets);
             XSSFWorkbook streaming = streamingRoundTrip(sheets)) {
            for (XSSFWorkbook wb : Arrays.asList(memory, streaming)) {
                // 断言：旧存法的键按行号生效，重复行号取最后一个有效值
                Sheet sheet = wb.getSheetAt(0);
                assertEquals(36f, sheet.getRow(0).getHeightInPoints());
                assertEquals(30f, sheet.getRow(2).getHeightInPoints());
                assertEquals(32f, sheet.getRow(4).getHeightInPoints());
                assertEquals(26f, sheet.getRow(5).getHeightInPoints());
                assertEquals(28f, sheet.getRow(6).getHeightInPoints());
                // 断言：没有内容的行不建；隐藏的空白行不设行高
                assertNull(sheet.getRow(1));
                assertTrue(sheet.getRow(3).getZeroHeight());
                assertEquals(sheet.getDefaultRowHeightInPoints(), sheet.getRow(3).getHeightInPoints());
            }
        }
    }

    @Test
    public void testWriteXlsxStreaming_noCells() throws IOException {
        // 没有工作表、空工作表也能写出合法的 xlsx
        try (XSSFWorkbook workbook = streamingRoundTrip(null)) {
            assertEquals(1, workbook.getNumberOfSheets());
        }
        List<JSONObject> sheets = parse("[{\"name\":\"空\",\"celldata\":[]}]");
        try (XSSFWorkbook workbook = streamingRoundTrip(sheets)) {
            assertEquals("空", workbook.getSheetName(0));
        }
    }

}
