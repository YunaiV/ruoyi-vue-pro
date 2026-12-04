package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjXlsPdfWriter}、{@link AjPdfFontLoader} 的单元测试：用 PDFBox 读回 PDF 断言
 *
 * 需要系统里有中文字体；找不到任何可用的中文字体时用 Assumptions 跳过并在日志里说明，不因换机器而失败
 *
 * @author 芋道源码
 */
@Slf4j
public class AjXlsPdfWriterTest {

    /**
     * 系统探测到的、真正能加载的中文字体；找不到时跳过测试
     */
    private static AjPdfSystemFontFinder requireSystemFont() {
        List<File> candidates = AjPdfSystemFontFinder.defaultFinder().find();
        for (File candidate : candidates) {
            try (PDDocument document = new PDDocument();
                 AjPdfFont font = AjPdfFontLoader.load(document, candidate.getPath(), Collections::emptyList)) {
                log.info("[requireSystemFont][测试使用系统字体：{}]", font.getDescription());
                return () -> Collections.singletonList(candidate);
            } catch (ServiceException | IOException ex) {
                log.info("[requireSystemFont][候选字体({}) 不可用：{}]", candidate, ex.getMessage());
            }
        }
        log.warn("[requireSystemFont][本机找不到可用的中文字体（候选 {} 个），跳过 PDF 内容测试；"
                + "如需运行请安装中文字体，或配置 yudao.report.ajreport.excel.pdf-font-path]", candidates.size());
        Assumptions.assumeTrue(false, "本机找不到可用的中文字体，跳过 PDF 内容测试");
        return null;
    }

    /**
     * 同生产的 PDF 导出：{@link AjXlsExportUtil#buildPdfWorkbook}
     */
    private static XSSFWorkbook workbook(String json) {
        return AjXlsExportUtil.buildPdfWorkbook(sheets(json));
    }

    private static List<JSONObject> sheets(String json) {
        return new ArrayList<>(JSON.parseArray(json).toJavaList(JSONObject.class));
    }

    /**
     * 表头、标题合并单元格、rows 行数据（姓名 + 金额）、一个纵向合并 rows 行的“分组”列
     */
    private static String reportJson(int rows, int extraColumns) {
        StringBuilder cells = new StringBuilder();
        cells.append("{\"r\":0,\"c\":0,\"v\":{\"v\":\"销售报表\",\"bl\":1,\"fs\":16,\"ht\":0,\"bg\":\"#d9e1f2\",\"mc\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":3}}},");
        cells.append("{\"r\":1,\"c\":0,\"v\":{\"v\":\"分组\",\"bl\":1,\"ht\":0,\"bg\":\"#f2f2f2\"}},");
        cells.append("{\"r\":1,\"c\":1,\"v\":{\"v\":\"姓名\",\"bl\":1,\"ht\":0,\"bg\":\"#f2f2f2\"}},");
        cells.append("{\"r\":1,\"c\":2,\"v\":{\"v\":\"销售额\",\"bl\":1,\"ht\":0,\"bg\":\"#f2f2f2\"}},");
        cells.append("{\"r\":2,\"c\":0,\"v\":{\"v\":\"华东大区\",\"ht\":0,\"vt\":0,\"mc\":{\"r\":2,\"c\":0,\"rs\":").append(rows).append(",\"cs\":1}}}");
        for (int i = 0; i < rows; i++) {
            cells.append(",{\"r\":").append(2 + i).append(",\"c\":1,\"v\":{\"v\":\"员工").append(i + 1).append("号\"}}");
            cells.append(",{\"r\":").append(2 + i).append(",\"c\":2,\"v\":{\"v\":").append(1234.5 + i)
                    .append(",\"ht\":2,\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"}}}");
        }
        for (int c = 0; c < extraColumns; c++) {
            cells.append(",{\"r\":1,\"c\":").append(3 + c).append(",\"v\":{\"v\":\"扩展列").append(c).append("\"}}");
        }
        return "[{\"name\":\"销售报表\",\"config\":{\"columnlen\":{\"0\":90,\"1\":120,\"2\":100}},\"celldata\":[" + cells + "]},"
                + "{\"name\":\"第二个工作表\",\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"v\":\"不应出现在 PDF\"}}]}]";
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    /**
     * @return 按内容流顺序的全部字形
     */
    private static List<TextPosition> glyphs(PDDocument document) throws IOException {
        List<TextPosition> glyphs = new ArrayList<>();
        PDFTextStripper stripper = new PDFTextStripper() {

            @Override
            protected void processTextPosition(TextPosition text) {
                glyphs.add(text);
            }

        };
        stripper.getText(document);
        return glyphs;
    }

    /**
     * @return 连续组成 text 的字形（换行后的多行也按顺序相连）
     */
    private static List<TextPosition> find(List<TextPosition> glyphs, String text) {
        for (int i = 0; i < glyphs.size(); i++) {
            StringBuilder sb = new StringBuilder();
            int j = i;
            while (j < glyphs.size() && sb.length() < text.length() && text.startsWith(sb + glyphs.get(j).getUnicode())) {
                sb.append(glyphs.get(j).getUnicode());
                j++;
            }
            if (sb.toString().equals(text)) {
                return glyphs.subList(i, j);
            }
        }
        throw new AssertionError("PDF 里找不到文本：" + text);
    }

    /**
     * @return 文本的 {最左, 最右} 横坐标
     */
    private static float[] span(List<TextPosition> glyphs, String text) {
        float[] span = {Float.MAX_VALUE, -Float.MAX_VALUE};
        for (TextPosition g : find(glyphs, text)) {
            span[0] = Math.min(span[0], g.getXDirAdj());
            span[1] = Math.max(span[1], g.getXDirAdj() + g.getWidthDirAdj());
        }
        return span;
    }

    private static void assertA4Portrait(PDPage page) {
        assertEquals(PDRectangle.A4.getWidth(), page.getMediaBox().getWidth(), 0.01);
        assertEquals(PDRectangle.A4.getHeight(), page.getMediaBox().getHeight(), 0.01);
    }

    @Test
    public void testWrite_chineseTextNumbersFontEmbeddedAndFirstSheetOnly() throws IOException {
        // 准备参数：取本机可用的中文字体（没有则跳过）
        AjPdfSystemFontFinder finder = requireSystemFont();
        // 准备参数：5 行数据的报表，另带第二个工作表
        try (XSSFWorkbook wb = workbook(reportJson(5, 0))) {
            // 调用：写出 PDF（不配置字体路径，用系统字体）
            byte[] pdf = AjXlsPdfWriter.write(wb, null, finder);

            // 断言：是 PDF，文本与数字格式正确，只转第一个工作表，字体以子集形式嵌入
            assertTrue(new String(pdf, 0, 5).startsWith("%PDF"));
            try (PDDocument document = Loader.loadPDF(pdf)) {
                assertTrue(document.getNumberOfPages() >= 1);
                String text = new PDFTextStripper().getText(document);
                // 中文与数字
                assertTrue(text.contains("销售报表"), text);
                assertTrue(text.contains("姓名"), text);
                assertTrue(text.contains("员工1号") && text.contains("员工5号"), text);
                assertTrue(text.contains("1,234.50"), text); // 数字格式 #,##0.00
                assertTrue(text.contains("1,238.50"), text);
                assertTrue(text.contains("华东大区"), text);
                // 只转第一个工作表
                assertFalse(text.contains("第二个工作表"), text);
                assertFalse(text.contains("不应出现在 PDF"), text);
                // 字体已嵌入，并且是子集（名称带 6 位标签前缀 ABCDEF+）
                int fonts = 0;
                for (PDPage page : document.getPages()) {
                    for (org.apache.pdfbox.cos.COSName name : page.getResources().getFontNames()) {
                        PDFont font = page.getResources().getFont(name);
                        fonts++;
                        assertTrue(font.isEmbedded(), "字体未嵌入：" + font.getName());
                        assertTrue(font.getName().matches("[A-Z]{6}\\+.*"), "不是子集嵌入：" + font.getName());
                    }
                }
                assertTrue(fonts >= 1);
            }
        }
    }

    @Test
    public void testWrite_manyRows_paginatesAndMergedCellTextAppearsOnce() throws IOException {
        // 准备参数：取本机可用的中文字体（没有则跳过）
        AjPdfSystemFontFinder finder = requireSystemFont();
        // 120 行数据，“分组”列纵向合并 120 行，跨越多页
        try (XSSFWorkbook wb = workbook(reportJson(120, 0))) {
            // 调用：写出 PDF
            byte[] pdf = AjXlsPdfWriter.write(wb, null, finder);

            // 断言：分成多页且均为 A4 纵向，首末行都在，合并单元格的文本只出现一次
            try (PDDocument document = Loader.loadPDF(pdf)) {
                assertTrue(document.getNumberOfPages() >= 3, "页数：" + document.getNumberOfPages());
                document.getPages().forEach(AjXlsPdfWriterTest::assertA4Portrait);
                String text = new PDFTextStripper().getText(document);
                assertTrue(text.contains("员工1号"));
                assertTrue(text.contains("员工120号"), "最后一行应该在最后一页");
                // 合并单元格的文本只画在起始页，一次
                assertEquals(1, text.split("华东大区", -1).length - 1);
            }
        }
    }

    /**
     * 同源：始终 A4 纵向，各列等宽（不看 Excel 列宽），不还原合并（A1:C1 的标题只占 A 列）。
     * 第一行只有 A1（稀疏首行）：源只取第一行的列数，会丢掉后面的列；这里取各行列数的最大值，13 列都保留
     */
    @Test
    public void testWrite_wideTable_a4PortraitEqualColumnsAndMergeNotExpanded() throws IOException {
        // 准备参数：取本机可用的中文字体（没有则跳过）
        AjPdfSystemFontFinder finder = requireSystemFont();
        // 3 + 10 列，列宽合计远大于纵向 A4 的可用宽度
        try (XSSFWorkbook wb = workbook(reportJson(3, 10))) {
            // 断言：源工作簿首行只有 A1 一个单元格（稀疏首行）
            assertEquals(1, wb.getSheetAt(0).getRow(0).getLastCellNum());
            // 调用：写出 PDF
            byte[] pdf = AjXlsPdfWriter.write(wb, null, finder);
            try (PDDocument document = Loader.loadPDF(pdf)) {
                // 断言：单页 A4 纵向，13 列等宽，标题合并未展开
                assertEquals(1, document.getNumberOfPages());
                assertA4Portrait(document.getPage(0));
                List<TextPosition> glyphs = glyphs(document);
                float columnWidth = (PDRectangle.A4.getWidth() - 72) / 13;
                // 标题只在 A 列，字号 16 按单元格样式
                float[] title = span(glyphs, "销售报表");
                assertTrue(title[0] >= 36 && title[1] <= 36 + columnWidth, Arrays.toString(title));
                assertEquals(16f, find(glyphs, "销售报表").get(0).getFontSizeInPt(), 0.01);
                // 等宽列：第 2 列“姓名”、最后一列“扩展列9”都在各自列内
                float[] name = span(glyphs, "姓名");
                assertEquals(36 + columnWidth * 1.5f, (name[0] + name[1]) / 2, 1f);
                float[] last = span(glyphs, "扩展列9");
                assertTrue(last[0] >= 36 + columnWidth * 12 && last[1] <= 36 + columnWidth * 13 + 0.01f, Arrays.toString(last));
            }
        }
    }

    /**
     * 同源：没有 ht 时居中，显式 ht=0/1/2 为居中、左、右；没有 fs 时 10pt。xlsx 的工作簿不受影响（没有 ht 左对齐，POI 默认字号）
     */
    @Test
    public void testWrite_alignmentAndDefaultFontSize_sameAsSource() throws IOException {
        // 准备参数：取本机可用的中文字体（没有则跳过）
        AjPdfSystemFontFinder finder = requireSystemFont();
        // 准备参数：靠左、靠右、未设置对齐、居中且 12 号字的四个单元格
        String json = "[{\"name\":\"s\",\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"靠左\",\"ht\":1}},"
                + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"靠右\",\"ht\":2}},"
                + "{\"r\":0,\"c\":2,\"v\":{\"v\":\"默认\"}},"
                + "{\"r\":0,\"c\":3,\"v\":{\"v\":\"居中\",\"ht\":0,\"fs\":12}}]}]";
        try (XSSFWorkbook wb = workbook(json)) {
            // 调用：写出 PDF
            byte[] pdf = AjXlsPdfWriter.write(wb, null, finder);
            try (PDDocument document = Loader.loadPDF(pdf)) {
                List<TextPosition> glyphs = glyphs(document);
                float w = (PDRectangle.A4.getWidth() - 72) / 4;
                // 断言：各单元格按对齐方式落在对应位置，默认居中
                assertEquals(36 + 2, span(glyphs, "靠左")[0], 0.5f);
                assertEquals(36 + 2 * w - 2, span(glyphs, "靠右")[1], 0.5f);
                float[] center = span(glyphs, "默认");
                assertEquals(36 + 2.5f * w, (center[0] + center[1]) / 2, 0.5f);
                center = span(glyphs, "居中");
                assertEquals(36 + 3.5f * w, (center[0] + center[1]) / 2, 0.5f);
                // 断言：未设置字号为 10pt，设置了 fs 的为 12pt
                assertEquals(10f, find(glyphs, "默认").get(0).getFontSizeInPt(), 0.01);
                assertEquals(12f, find(glyphs, "居中").get(0).getFontSizeInPt(), 0.01);
                // 行高按内容：12pt 一行 + 上下内边距 2pt，垂直居中；10pt 的单元格在 16pt 高的行里居中
                assertEquals(36 + 2 + 12, find(glyphs, "居中").get(0).getYDirAdj(), 0.5f);
                assertEquals(36 + 3 + 10, find(glyphs, "默认").get(0).getYDirAdj(), 0.5f);
            }
        }
        // 断言：同一数据导出的 xlsx 不受影响，默认左对齐、POI 默认字号
        try (XSSFWorkbook xlsx = AjXlsExportUtil.buildWorkbook(sheets(json))) {
            Cell cell = xlsx.getSheetAt(0).getRow(0).getCell(2);
            assertEquals(HorizontalAlignment.LEFT, cell.getCellStyle().getAlignment());
            assertEquals(XSSFFont.DEFAULT_FONT_SIZE, xlsx.getFontAt(cell.getCellStyle().getFontIndex()).getFontHeightInPoints());
        }
    }

    /**
     * 第一行不存在（源会报错）、中间有空行：不报错，空行保留一行默认字号的高度（10 + 2 × 2 = 14pt）
     */
    @Test
    public void testWrite_firstRowMissingAndEmptyRows_keepsRows() throws IOException {
        // 准备参数：取本机可用的中文字体（没有则跳过）
        AjPdfSystemFontFinder finder = requireSystemFont();
        // 准备参数：只有第 3 行 B 列有内容，第一行不存在、中间有空行
        String json = "[{\"name\":\"s\",\"celldata\":[{\"r\":2,\"c\":1,\"v\":{\"v\":\"第三行\"}}]}]";
        try (XSSFWorkbook wb = workbook(json)) {
            // 调用：写出 PDF
            byte[] pdf = AjXlsPdfWriter.write(wb, null, finder);
            try (PDDocument document = Loader.loadPDF(pdf)) {
                // 断言：不报错，单页；空行保留默认高度，文字的纵向与 B 列居中位置正确
                assertEquals(1, document.getNumberOfPages());
                TextPosition first = find(glyphs(document), "第三行").get(0);
                assertEquals(36 + 14 * 2 + 12, first.getYDirAdj(), 0.5f);
                // 2 列等宽，B 列居中
                float[] span = span(glyphs(document), "第三行");
                assertEquals(36 + (PDRectangle.A4.getWidth() - 72) * 0.75f, (span[0] + span[1]) / 2, 0.5f);
            }
        }
    }

    @Test
    public void testWrite_emptyWorkbook_producesOnePage() throws IOException {
        // 准备参数：取本机可用的中文字体（没有则跳过）
        AjPdfSystemFontFinder finder = requireSystemFont();
        // 准备参数：只有名称、没有数据的工作表
        try (XSSFWorkbook wb = workbook("[{\"name\":\"空\"}]")) {
            // 调用：写出 PDF
            byte[] pdf = AjXlsPdfWriter.write(wb, null, finder);
            try (PDDocument document = Loader.loadPDF(pdf)) {
                // 断言：仍生成一页 A4 纵向
                assertEquals(1, document.getNumberOfPages());
                assertA4Portrait(document.getPage(0));
            }
        }
    }

    @Test
    public void testWrite_hiddenRows_skipped() throws IOException {
        // 准备参数：取本机可用的中文字体（没有则跳过）
        AjPdfSystemFontFinder finder = requireSystemFont();
        // 准备参数：三行，第 2 行在 config.rowhidden 里（Excel 报表按条件隐藏的行）
        String json = "[{\"name\":\"s\",\"config\":{\"rowhidden\":{\"1\":0}},\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"第一行\"}},{\"r\":1,\"c\":0,\"v\":{\"v\":\"隐藏行\"}},{\"r\":2,\"c\":0,\"v\":{\"v\":\"第三行\"}}]}]";
        float hiddenRowY;
        try (XSSFWorkbook wb = workbook(json.replace("\"rowhidden\":{\"1\":0}", ""));
             PDDocument document = Loader.loadPDF(AjXlsPdfWriter.write(wb, null, finder))) {
            hiddenRowY = find(glyphs(document), "隐藏行").get(0).getYDirAdj();
        }
        try (XSSFWorkbook wb = workbook(json)) {
            // 调用：写出 PDF
            byte[] pdf = AjXlsPdfWriter.write(wb, null, finder);
            try (PDDocument document = Loader.loadPDF(pdf)) {
                // 断言：隐藏行不输出，第三行占到隐藏行原来的位置（不隐藏时第二行的位置）
                String text = new PDFTextStripper().getText(document);
                assertTrue(text.contains("第一行") && text.contains("第三行"), text);
                assertFalse(text.contains("隐藏行"), text);
                assertEquals(hiddenRowY, find(glyphs(document), "第三行").get(0).getYDirAdj(), 0.5f);
            }
        }
    }

    @Test
    public void testWrite_formulaIsEvaluated_andUnsupportedCharsDoNotFail() throws IOException {
        // 准备参数：取本机可用的中文字体（没有则跳过）
        AjPdfSystemFontFinder finder = requireSystemFont();
        // 准备参数：两个数字加 SUM 公式，另有含控制符、零宽字符、表情的文本
        String json = "[{\"name\":\"s\",\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":10,\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
                + "{\"r\":1,\"c\":0,\"v\":{\"v\":32,\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
                + "{\"r\":2,\"c\":0,\"v\":{\"v\":\"\",\"f\":\"=SUM(A1:A2)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
                + "{\"r\":3,\"c\":0,\"v\":{\"v\":\"含控制符\\u0001和\\u200b零宽，以及表情😀\"}}]}]";
        try (XSSFWorkbook wb = workbook(json)) {
            // 调用：写出 PDF 并提取文本
            String text = text(AjXlsPdfWriter.write(wb, null, finder));
            // 断言：公式被计算，含不支持字符的文本照常输出
            assertTrue(text.contains("42"), text); // 公式 SUM 的计算结果
            assertTrue(text.contains("含控制符"), text);
        }
    }

    @Test
    public void testWrite_formulaSameAsPreview_crossSheetAndFailed() throws IOException {
        // 准备参数：取本机可用的中文字体（没有则跳过）；同一份公式工作簿先按预览重算，得到预览的显示文本
        AjPdfSystemFontFinder finder = requireSystemFont();
        List<JSONObject> preview = sheets(AjXlsExportUtilTest.FORMULA_WORKBOOK);
        AjXlsExportUtil.recalculateFormulas(preview);

        try (XSSFWorkbook wb = workbook(AjXlsExportUtilTest.FORMULA_WORKBOOK)) {
            // 调用：只画第一个工作表，公式引用的第二个工作表也参与计算
            String text = text(AjXlsPdfWriter.write(wb, null, finder));
            // 断言：PDF 显示的公式结果与预览一致：跨工作表、日期、无法计算统一 #VALUE!、Excel 错误值
            for (Object item : preview.get(0).getJSONArray("celldata")) {
                String display = ((JSONObject) item).getJSONObject("v").getString("m");
                assertTrue(text.contains(display), display + " 不在 PDF 中：" + text);
            }
            assertTrue(text.contains("2,469.00") && text.contains("2026-01-02") && text.contains("#VALUE!")
                    && text.contains("#DIV/0!"), text);
            assertFalse(text.contains("NO_SUCH_FUNC"), text); // 无法计算时不再显示公式文本
        }
    }

    @Test
    public void testWrite_noCellLimit_rendersAllRows() throws IOException {
        // 准备参数：取本机可用的中文字体（没有则跳过）
        AjPdfSystemFontFinder finder = requireSystemFont();
        // 同源，不限制行数、单元格数
        try (XSSFWorkbook wb = workbook(reportJson(50, 0))) {
            // 调用：写出 PDF 并提取文本
            String text = text(AjXlsPdfWriter.write(wb, null, finder));
            // 断言：50 行全部渲染
            assertTrue(text.contains("员工1号") && text.contains("员工50号"), text);
        }
    }

    // ========== 字体 ==========

    @Test
    public void testLoad_noFontAnywhere_throwsFontNotFound() throws IOException {
        // 配置的字体文件不存在，系统探测也返回空：明确的错误码（不依赖本机字体）
        try (XSSFWorkbook wb = workbook(reportJson(2, 0))) {
            // 调用，并断言异常：配置路径不存在，以及不配置路径且系统探测为空
            assertServiceException(() -> AjXlsPdfWriter.write(wb, "/no/such/dir/missing-font.ttf", Collections::emptyList),
                    AJ_EXCEL_PDF_FONT_NOT_FOUND);
            assertServiceException(() -> AjXlsPdfWriter.write(wb, null, Collections::emptyList),
                    AJ_EXCEL_PDF_FONT_NOT_FOUND);
        }
        // 断言：错误信息提示配置项名称
        assertTrue(AJ_EXCEL_PDF_FONT_NOT_FOUND.getMsg().contains("yudao.report.ajreport.excel.pdf-font-path"));
    }

    @Test
    public void testLoad_configuredFileIsNotAFont_throwsFontInvalid(@TempDir File dir) throws IOException {
        // 准备参数：内容不是字体的 .ttf 文件
        File fake = new File(dir, "fake.ttf");
        Files.write(fake.toPath(), "this is not a font".getBytes());
        try (PDDocument document = new PDDocument()) {
            // 调用，并断言异常
            ServiceException ex = assertThrows(ServiceException.class,
                    () -> AjPdfFontLoader.load(document, fake.getPath(), Collections::emptyList));
            // 断言：错误码为字体无效，错误信息含文件名
            assertEquals(AJ_EXCEL_PDF_FONT_INVALID.getCode(), ex.getCode());
            assertTrue(ex.getMessage().contains("fake.ttf"), ex.getMessage());
        }
    }

    @Test
    public void testLoad_configuredFontWinsOverSystemFonts() throws IOException {
        // 准备参数：取本机可用的中文字体（没有则跳过）
        AjPdfSystemFontFinder finder = requireSystemFont();
        // 准备参数：取探测到的第一个字体文件作为配置路径
        File font = finder.find().get(0);
        // 系统探测返回空，只靠配置路径
        // 调用：加载字体
        try (PDDocument document = new PDDocument();
             AjPdfFont loaded = AjPdfFontLoader.load(document, font.getPath(), Collections::emptyList)) {
            // 断言：字体描述以配置路径开头，且含中文字形
            assertTrue(loaded.getDescription().startsWith(font.getPath()), loaded.getDescription());
            assertTrue(loaded.hasGlyph('中'));
        }
    }

    @Test
    public void testWrite_landscapePageSetup_a4Landscape() throws IOException {
        // 准备参数：查看设置选了横向（上游跟进 UP-F03），同生产经 buildPdfWorkbook 写入页面设置
        AjPdfSystemFontFinder finder = requireSystemFont();
        String json = reportJson(3, 10).replaceFirst("\\{\"name\":\"销售报表\",", "{\"name\":\"销售报表\",\"ajViewConfig\":{\"pageOrientation\":\"landscape\"},");
        try (XSSFWorkbook workbook = workbook(json)) {
            // 调用
            byte[] pdf = AjXlsPdfWriter.write(workbook, null, finder);
            // 断言：A4 横向，各列按横向的可用宽度等分，内容同纵向
            try (PDDocument document = Loader.loadPDF(pdf)) {
                assertEquals(1, document.getNumberOfPages());
                PDPage page = document.getPage(0);
                assertEquals(PDRectangle.A4.getHeight(), page.getMediaBox().getWidth(), 0.01);
                assertEquals(PDRectangle.A4.getWidth(), page.getMediaBox().getHeight(), 0.01);
            }
            assertTrue(text(pdf).contains("员工3号"));
        }
    }

    @Test
    public void testWrite_lineBreaks_crlfAndLoneCr() throws IOException {
        // 准备参数：取本机可用的中文字体（没有则跳过）
        AjPdfSystemFontFinder finder = requireSystemFont();
        // 准备参数：CRLF、单独 CR 的换行（上游 ICC9BM、ICCAAJ）
        String json = "[{\"name\":\"s\",\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"上行\\r\\n下行\"}},"
                + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"左段\\r右段\"}}]}]";
        try (XSSFWorkbook wb = workbook(json)) {
            // 调用
            byte[] pdf = AjXlsPdfWriter.write(wb, null, finder);
            try (PDDocument document = Loader.loadPDF(pdf)) {
                List<TextPosition> glyphs = glyphs(document);
                // 断言：两种换行都分成两行，第二行低一个行距（10pt）
                assertEquals(10f, find(glyphs, "下行").get(0).getYDirAdj() - find(glyphs, "上行").get(0).getYDirAdj(), 0.5f);
                assertEquals(10f, find(glyphs, "右段").get(0).getYDirAdj() - find(glyphs, "左段").get(0).getYDirAdj(), 0.5f);
            }
        }
    }

}
