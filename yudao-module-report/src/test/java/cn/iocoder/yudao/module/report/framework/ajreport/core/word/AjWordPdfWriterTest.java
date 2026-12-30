package cn.iocoder.yudao.module.report.framework.ajreport.core.word;

import cn.hutool.core.codec.Base64;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.PDFStreamEngine;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.contentstream.operator.state.Concatenate;
import org.apache.pdfbox.contentstream.operator.state.Restore;
import org.apache.pdfbox.contentstream.operator.state.Save;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNumber;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.apache.pdfbox.util.Matrix;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_EXCEL_PDF_FONT_NOT_FOUND;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjWordPdfWriter} 的单元测试：用 PDFBox 读回 PDF，断言文本层、分页、页眉、表格、图片
 *
 * 需要系统里有中文字体，找不到时跳过，见 {@link AjWordTestFixtures#requireSystemFont()}
 *
 * @author 芋道源码
 */
public class AjWordPdfWriterTest {

    @Test
    public void testWrite_filledTemplate_chineseTextLayerAndHeader() throws Exception {
        // 准备参数：同预览填好数据的模板（明细 3 行）
        AjPdfSystemFontFinder fontFinder = requireSystemFont();
        JSONObject snapshot = AjWordSnapshotFiller.fill(template(), data(salesRows()));

        // 调用
        byte[] pdf = AjWordPdfWriter.write(snapshot, null, null, fontFinder);
        writeSample("print-filled.pdf", pdf);
        // 断言：A4 一页；中文是可提取的文本，字体子集嵌入
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertEquals(1, document.getNumberOfPages());
            PDPage page = document.getPage(0);
            assertEquals(595.28, page.getMediaBox().getWidth(), 0.01);
            assertEquals(841.89, page.getMediaBox().getHeight(), 0.01);
            String text = text(document, 1);
            assertTrue(text.contains("销售报告 2024"), text);
            assertTrue(text.contains("负责人：王经理，地区：华东"), text);
            assertTrue(text.contains("页眉 华东 销售报告"), text);
            assertTrue(text.contains("序号") && text.contains("张三") && text.contains("王五") && text.contains("合计"), text);
            PDFont font = page.getResources().getFont(page.getResources().getFontNames().iterator().next());
            assertTrue(font instanceof PDType0Font, String.valueOf(font));
            assertTrue(font.isEmbedded());
        }
    }

    @Test
    public void testWrite_manyRows_paginatedWithRepeatedTableHeader() throws Exception {
        // 准备参数：明细 200 行，模板的表头行跨页重复（明细行不是第一行，填数时设为重复表头）
        AjPdfSystemFontFinder fontFinder = requireSystemFont();
        List<JSONObject> rows = new ArrayList<>();
        for (int i = 1; i <= 200; i++) {
            rows.add(new JSONObject().fluentPut("name", "员工" + i + "号").fluentPut("amount", i));
        }
        JSONObject snapshot = AjWordSnapshotFiller.fill(template(), data(rows));

        // 调用
        byte[] pdf = AjWordPdfWriter.write(snapshot, null, null, fontFinder);
        writeSample("print-200-rows.pdf", pdf);
        // 断言：分成多页；每页都有页眉，有明细的页都先有表头；所有明细行、合计都在，且只出现一次
        try (PDDocument document = Loader.loadPDF(pdf)) {
            int pages = document.getNumberOfPages();
            assertTrue(pages >= 3, "页数：" + pages);
            StringBuilder all = new StringBuilder();
            for (int p = 1; p <= pages; p++) {
                String text = text(document, p);
                all.append(text);
                assertTrue(text.contains("页眉 华东 销售报告"), "第 " + p + " 页：" + text);
                if (text.contains("员工")) {
                    assertTrue(text.contains("序号") && text.contains("姓名") && text.contains("金额"), "第 " + p + " 页：" + text);
                    assertTrue(text.indexOf("序号") < text.indexOf("员工"), "第 " + p + " 页：" + text);
                }
            }
            for (int i = 1; i <= 200; i++) {
                assertEquals(1, count(all.toString(), "员工" + i + "号"), "员工" + i + "号");
            }
            // 断言：合计行与最后一条明细同页（表格后的段落可以落到下一页）
            assertEquals(1, count(all.toString(), "合计"));
            for (int p = 1; p <= pages; p++) {
                String text = text(document, p);
                assertEquals(text.contains("员工200号"), text.contains("合计"), "第 " + p + " 页：" + text);
            }
        }
    }

    @Test
    public void testWrite_mergedCellsImageBreaksHeadersLandscape() throws Exception {
        // 准备参数：横向纸张、首页不同的页眉；跨列、跨行合并的表格；图片；软分页（不分页）、硬分页；一段很长的文字
        AjPdfSystemFontFinder fontFinder = requireSystemFont();
        Doc doc = new Doc();
        doc.paragraph("标题甲");
        doc.table("t1", new String[][]{{"合并标题", ""}, {"跨行", "B1"}, {"", "B2"}});
        doc.image("img1");
        doc.paragraph("长文" + repeat("排版换行测试，", 60));
        int soft = doc.paragraph("软\f分页") + 1;
        doc.paragraph("\f");
        doc.paragraph("第二页正文");
        JSONObject body = doc.body();
        body.put("renderedPageBreaks", new JSONArray().fluentAdd(soft));
        JSONObject tableSource = new JSONObject().fluentPut("t1", new JSONObject().fluentPut("tableId", "t1")
                .fluentPut("tableColumns", new JSONArray()
                        .fluentAdd(new JSONObject().fluentPut("size", new JSONObject().fluentPut("width", new JSONObject().fluentPut("v", 120))))
                        .fluentAdd(new JSONObject().fluentPut("size", new JSONObject().fluentPut("width", new JSONObject().fluentPut("v", 120)))))
                .fluentPut("tableRows", new JSONArray()
                        .fluentAdd(row(cell(1, 2), cell(1, 0)))
                        .fluentAdd(row(cell(2, 1), cell(1, 1)))
                        .fluentAdd(row(cell(0, 1), cell(1, 1)))));
        JSONObject drawings = new JSONObject().fluentPut("img1", new JSONObject().fluentPut("drawingId", "img1")
                .fluentPut("source", "data:image/png;base64," + Base64.encode(png()))
                .fluentPut("docTransform", new JSONObject().fluentPut("size", new JSONObject().fluentPut("width", 50).fluentPut("height", 40))));
        JSONObject snapshot = new JSONObject().fluentPut("body", body).fluentPut("tableSource", tableSource).fluentPut("drawings", drawings)
                .fluentPut("documentStyle", new JSONObject()
                        .fluentPut("pageSize", new JSONObject().fluentPut("width", 841.89).fluentPut("height", 595.28))
                        .fluentPut("marginLeft", 50).fluentPut("marginRight", 50)
                        .fluentPut("useFirstPageHeaderFooter", 1).fluentPut("firstPageHeaderId", "h_first").fluentPut("defaultHeaderId", "h_default"))
                .fluentPut("headers", new JSONObject()
                        .fluentPut("h_first", story("首页页眉")).fluentPut("h_default", story("默认页眉")));

        // 调用
        byte[] pdf = AjWordPdfWriter.write(snapshot, null, null, fontFinder);
        writeSample("print-edge.pdf", pdf);
        // 断言：软分页不分页，硬分页另起一页；横向纸张
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertEquals(2, document.getNumberOfPages());
            PDPage first = document.getPage(0);
            assertEquals(841.89, first.getMediaBox().getWidth(), 0.01);
            assertEquals(595.28, first.getMediaBox().getHeight(), 0.01);
            // 断言：第一页用首页页眉，第二页用默认页眉
            String page1 = text(document, 1);
            String page2 = text(document, 2);
            assertTrue(page1.contains("首页页眉") && !page1.contains("默认页眉"), page1);
            assertTrue(page2.contains("默认页眉") && !page2.contains("首页页眉"), page2);
            assertTrue(page2.contains("第二页正文") && !page1.contains("第二页正文"), page1);
            // 断言：合并单元格的内容只画一次；软分页前后的文字在同一页
            assertEquals(1, count(page1, "合并标题"));
            assertEquals(1, count(page1, "跨行"));
            assertTrue(page1.contains("B1") && page1.contains("B2"), page1);
            assertTrue(page1.contains("软") && page1.contains("分页"), page1);
            // 断言：图片画在第一页
            int images = 0;
            for (COSName name : first.getResources().getXObjectNames()) {
                if (first.getResources().isImageXObject(name)) {
                    images++;
                }
            }
            assertEquals(1, images);
            // 断言：长段落按宽度换行，行首没有逗号（避头），文字都在左右页边距之内
            for (String line : page1.split("\n")) {
                assertFalse(line.startsWith("，"), line);
            }
            assertTrue(page1.contains("排版换行测试，排版换行测试，"), page1);
            for (TextPosition position : positions(document, 1)) {
                assertTrue(position.getXDirAdj() >= 50 - 0.5, position.getUnicode() + "@" + position.getXDirAdj());
                assertTrue(position.getXDirAdj() + position.getWidthDirAdj() <= 841.89 - 50 + 0.5,
                        position.getUnicode() + "@" + position.getXDirAdj());
            }
        }
    }

    @Test
    public void testWrite_longWord_splitInOnePass() throws Exception {
        // 准备参数：20 万个字母连成的一个词（没有空格）
        AjPdfSystemFontFinder fontFinder = requireSystemFont();
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < 200000; i++) {
            word.append((char) ('a' + i % 10));
        }
        Doc doc = new Doc();
        doc.paragraph(word.toString());
        JSONObject snapshot = new JSONObject().fluentPut("body", doc.body());

        // 调用：按行宽一次拆开，不随长度平方变慢
        byte[] pdf = assertTimeout(Duration.ofSeconds(30), () -> AjWordPdfWriter.write(snapshot, null, null, fontFinder));
        // 断言：字母一个不少；每页的字都在左右页边距之内
        try (PDDocument document = Loader.loadPDF(pdf)) {
            int letters = 0;
            for (int p = 1; p <= document.getNumberOfPages(); p++) {
                for (char c : text(document, p).toCharArray()) {
                    letters += c >= 'a' && c <= 'j' ? 1 : 0;
                }
            }
            assertEquals(200000, letters);
            for (TextPosition position : positions(document, 1)) {
                assertTrue(position.getXDirAdj() >= 64 - 0.5, position.getUnicode() + "@" + position.getXDirAdj());
                assertTrue(position.getXDirAdj() + position.getWidthDirAdj() <= 595.28 - 64 + 0.5,
                        position.getUnicode() + "@" + position.getXDirAdj());
            }
        }
    }

    @Test
    public void testWrite_tableRowsAfterRepeatedHeader_notOverFooter() throws Exception {
        // 准备参数：表头行（重复、固定 100 磅）；一组跨行合并的两行（各固定 330 磅，单独放得下一页，加上表头放不下，
        // 第二行的字靠下）；一行比一页还高（90 段文字）；页脚 3 行
        AjPdfSystemFontFinder fontFinder = requireSystemFont();
        StringBuilder tall = new StringBuilder();
        for (int i = 1; i <= 90; i++) {
            tall.append(i > 1 ? "\r" : "").append("长行").append(i).append("号");
        }
        Doc doc = new Doc();
        doc.table("t1", new String[][]{{"表头甲", "表头乙"}, {"首行", "首行乙"}, {"合并组", "组行1"}, {"", "组行2"},
                {tall.toString(), "高行乙"}, {"末行", "末行乙"}});
        JSONObject tableSource = new JSONObject().fluentPut("t1", new JSONObject().fluentPut("tableId", "t1")
                .fluentPut("tableColumns", columns(200, 200))
                .fluentPut("tableRows", new JSONArray()
                        .fluentAdd(exact(row(cell(1, 1), cell(1, 1)), 100).fluentPut("repeatHeaderRow", 1))
                        .fluentAdd(row(cell(1, 1), cell(1, 1)))
                        .fluentAdd(exact(row(cell(2, 1), cell(1, 1)), 330))
                        .fluentAdd(exact(row(cell(0, 1), cell(1, 1).fluentPut("vAlign", 4)), 330))
                        .fluentAdd(row(cell(1, 1), cell(1, 1)))
                        .fluentAdd(row(cell(1, 1), cell(1, 1)))));
        JSONObject snapshot = new JSONObject().fluentPut("body", doc.body()).fluentPut("tableSource", tableSource)
                .fluentPut("documentStyle", new JSONObject().fluentPut("marginFooter", 20).fluentPut("defaultFooterId", "f1"))
                .fluentPut("footers", new JSONObject().fluentPut("f1", story("页脚一\r页脚二\r页脚三")));

        // 调用
        byte[] pdf = AjWordPdfWriter.write(snapshot, null, null, fontFinder);
        writeSample("print-tall-rows.pdf", pdf);
        // 断言：正文的字都在正文区域内：页脚第一行之上（至少隔开 7 磅，约一行的上升高度），不超出页面
        try (PDDocument document = Loader.loadPDF(pdf)) {
            StringBuilder all = new StringBuilder();
            for (int p = 1; p <= document.getNumberOfPages(); p++) {
                String text = text(document, p);
                all.append(text);
                assertTrue(text.contains("页脚三"), "第 " + p + " 页：" + text);
                float footerBaseline = baselines(document, p, "页脚").get(0);
                for (TextPosition position : positions(document, p)) {
                    if (!"页脚一二三".contains(position.getUnicode())) {
                        assertTrue(position.getYDirAdj() <= footerBaseline - 7 && position.getYDirAdj() >= 56,
                                "第 " + p + " 页 " + position.getUnicode() + "@" + position.getYDirAdj() + " / " + footerBaseline);
                    }
                }
                // 断言：续页先重复表头
                if (p > 1 && (text.contains("组行") || text.contains("长行") || text.contains("末行"))) {
                    assertTrue(text.contains("表头甲") && text.indexOf("表头甲") < text.indexOf(text.contains("组行") ? "组行"
                            : text.contains("长行") ? "长行" : "末行"), "第 " + p + " 页：" + text);
                }
            }
            // 断言：每行内容都在，且只出现一次（超高的行切开续页，不丢、不重复）
            for (int i = 1; i <= 90; i++) {
                assertEquals(1, count(all.toString(), "长行" + i + "号"), "长行" + i + "号");
            }
            for (String part : new String[]{"首行乙", "合并组", "组行1", "组行2", "高行乙", "末行乙"}) {
                assertEquals(1, count(all.toString(), part), part);
            }
        }
    }

    @Test
    public void testWrite_imagesFitLineWidthAndBodyHeight() throws Exception {
        // 准备参数：左右各缩进 100 磅的段落里很宽的图片；很高的图片；页眉、页脚各 3 行占去正文高度
        AjPdfSystemFontFinder fontFinder = requireSystemFont();
        Doc doc = new Doc();
        doc.paragraph("前文");
        doc.image("wide", new JSONObject().fluentPut("indentStart", new JSONObject().fluentPut("v", 100))
                .fluentPut("indentEnd", new JSONObject().fluentPut("v", 100)));
        doc.image("tall", null);
        String source = "data:image/png;base64," + Base64.encode(png());
        JSONObject drawings = new JSONObject()
                .fluentPut("wide", drawing(source, 2000, 200))
                .fluentPut("tall", drawing(source, 300, 3000));
        JSONObject snapshot = new JSONObject().fluentPut("body", doc.body()).fluentPut("drawings", drawings)
                .fluentPut("documentStyle", new JSONObject().fluentPut("marginTop", 30).fluentPut("marginBottom", 30)
                        .fluentPut("marginHeader", 20).fluentPut("marginFooter", 20)
                        .fluentPut("defaultHeaderId", "h1").fluentPut("defaultFooterId", "f1"))
                .fluentPut("headers", new JSONObject().fluentPut("h1", story("页眉一\r页眉二\r页眉三")))
                .fluentPut("footers", new JSONObject().fluentPut("f1", story("页脚一\r页脚二\r页脚三")));

        // 调用
        byte[] pdf = AjWordPdfWriter.write(snapshot, null, null, fontFinder);
        writeSample("print-images-fit.pdf", pdf);
        // 断言：两张图都画了；宽图在缩进之间；每张图都在页眉最后一行之下、页脚第一行之上（按距页面顶边比较）
        try (PDDocument document = Loader.loadPDF(pdf)) {
            List<float[]> images = new ArrayList<>();
            for (int p = 1; p <= document.getNumberOfPages(); p++) {
                List<Float> headers = baselines(document, p, "页眉");
                float headerBaseline = headers.get(headers.size() - 1);
                float footerBaseline = baselines(document, p, "页脚").get(0);
                for (float[] image : imageBounds(document, p)) {
                    float top = 841.89f - image[1] - image[3];
                    float bottom = 841.89f - image[1];
                    assertTrue(top >= headerBaseline && bottom <= footerBaseline,
                            "第 " + p + " 页 " + Arrays.toString(image) + " / " + headerBaseline + " - " + footerBaseline);
                    images.add(image);
                }
            }
            assertEquals(2, images.size());
            float[] wide = images.get(0);
            assertTrue(wide[0] >= 64 + 100 - 0.5 && wide[0] + wide[2] <= 595.28 - 64 - 100 + 0.5, Arrays.toString(wide));
            assertEquals(10, wide[2] / wide[3], 0.01); // 等比
            float[] tallImage = images.get(1);
            assertEquals(0.1, tallImage[2] / tallImage[3], 0.001);
            assertTrue(tallImage[3] > 500, Arrays.toString(tallImage)); // 只缩到正文可用高度，不过度缩小
        }
    }

    @Test
    public void testWrite_mergedCellsLastRowExact_extraHeightToFlexibleRow() throws Exception {
        // 准备参数：第一列跨 3 行、内容 10 段；最后一行固定 20 磅，前两行不固定；表格后一段
        AjPdfSystemFontFinder fontFinder = requireSystemFont();
        StringBuilder merged = new StringBuilder();
        for (int i = 1; i <= 10; i++) {
            merged.append(i > 1 ? "\r" : "").append("合并内容").append(i);
        }
        Doc doc = new Doc();
        doc.table("t1", new String[][]{{merged.toString(), "右1"}, {"", "右2"}, {"", "右3"}});
        doc.paragraph("表后");
        JSONObject tableSource = new JSONObject().fluentPut("t1", new JSONObject().fluentPut("tableId", "t1")
                .fluentPut("tableColumns", columns(150, 150))
                .fluentPut("tableRows", new JSONArray()
                        .fluentAdd(row(cell(3, 1), cell(1, 1)))
                        .fluentAdd(row(cell(0, 1), cell(1, 1)))
                        .fluentAdd(exact(row(cell(0, 1), cell(1, 1)), 20))));
        JSONObject snapshot = new JSONObject().fluentPut("body", doc.body()).fluentPut("tableSource", tableSource);

        // 调用
        byte[] pdf = AjWordPdfWriter.write(snapshot, null, null, fontFinder);
        // 断言：合并单元格的内容都在表格之内（表后的段落之上），没有被固定行高裁掉
        try (PDDocument document = Loader.loadPDF(pdf)) {
            float mergedBottom = 0;
            float after = Float.MAX_VALUE;
            String text = text(document, 1);
            assertTrue(text.contains("合并内容10") && text.contains("右3"), text);
            List<TextPosition> positions = positions(document, 1);
            for (int k = 0; k < positions.size(); k++) {
                TextPosition position = positions.get(k);
                if ("表".equals(position.getUnicode()) && k + 1 < positions.size() && "后".equals(positions.get(k + 1).getUnicode())) {
                    after = Math.min(after, position.getYDirAdj());
                } else if ("合".equals(position.getUnicode())) {
                    mergedBottom = Math.max(mergedBottom, position.getYDirAdj());
                }
            }
            assertTrue(mergedBottom > 0 && mergedBottom < after - 5, mergedBottom + " / " + after);
        }
    }

    @Test
    public void testWrite_sharedBorders_explicitWinsOverNeighbourDefault() throws Exception {
        // 准备参数：没有 borderDefaults（默认细线网格）的三个表格
        // t1：2×2，第二行第一格的上边为虚线；t2：第一格的右边为虚线；t3：第二格的左边声明为无边框
        AjPdfSystemFontFinder fontFinder = requireSystemFont();
        Doc doc = new Doc();
        doc.table("t1", new String[][]{{"A", "B"}, {"C", "D"}});
        doc.paragraph("间隔");
        doc.table("t2", new String[][]{{"E", "F"}});
        doc.paragraph("间隔");
        doc.table("t3", new String[][]{{"G", "H"}});
        JSONObject dashed = new JSONObject().fluentPut("dashStyle", 3).fluentPut("width", new JSONObject().fluentPut("v", 1));
        JSONObject none = new JSONObject().fluentPut("width", new JSONObject().fluentPut("v", 0));
        JSONObject tableSource = new JSONObject()
                .fluentPut("t1", new JSONObject().fluentPut("tableId", "t1").fluentPut("tableColumns", columns(100, 100))
                        .fluentPut("tableRows", new JSONArray().fluentAdd(row(cell(1, 1), cell(1, 1)))
                                .fluentAdd(row(cell(1, 1).fluentPut("borderTop", dashed), cell(1, 1)))))
                .fluentPut("t2", new JSONObject().fluentPut("tableId", "t2").fluentPut("tableColumns", columns(120, 120))
                        .fluentPut("tableRows", new JSONArray().fluentAdd(row(cell(1, 1).fluentPut("borderRight", dashed), cell(1, 1)))))
                .fluentPut("t3", new JSONObject().fluentPut("tableId", "t3").fluentPut("tableColumns", columns(150, 150))
                        .fluentPut("tableRows", new JSONArray().fluentAdd(row(cell(1, 1), cell(1, 1).fluentPut("borderLeft", none)))));
        JSONObject snapshot = new JSONObject().fluentPut("body", doc.body()).fluentPut("tableSource", tableSource);

        // 调用
        byte[] pdf = AjWordPdfWriter.write(snapshot, null, null, fontFinder);
        writeSample("print-borders.pdf", pdf);
        // 断言：t1 两行之间第一格的横线只画一次，为虚线；中间的竖线各段不重叠（每段只画一次）
        try (PDDocument document = Loader.loadPDF(pdf)) {
            List<float[]> strokes = strokes(document, 1);
            List<float[]> t1Dashed = new ArrayList<>();
            for (float[] stroke : strokes) {
                if (stroke[4] == 1 && near(stroke[1], stroke[3]) && near(Math.min(stroke[0], stroke[2]), 64)
                        && near(Math.max(stroke[0], stroke[2]), 164)) {
                    t1Dashed.add(stroke);
                }
            }
            assertEquals(1, t1Dashed.size());
            for (float[] stroke : strokes) {
                if (near(stroke[1], stroke[3]) && near(stroke[1], t1Dashed.get(0)[1]) && stroke[4] == 0) {
                    assertTrue(Math.min(stroke[0], stroke[2]) >= 164 - 0.01, Arrays.toString(stroke)); // 第一格上没有实线
                }
            }
            List<float[]> t1Middle = verticalAt(strokes, 164);
            float length = 0;
            float top = -Float.MAX_VALUE;
            float bottom = Float.MAX_VALUE;
            for (float[] stroke : t1Middle) {
                length += Math.abs(stroke[1] - stroke[3]);
                top = Math.max(top, Math.max(stroke[1], stroke[3]));
                bottom = Math.min(bottom, Math.min(stroke[1], stroke[3]));
            }
            assertFalse(t1Middle.isEmpty());
            assertEquals(top - bottom, length, 0.01);
            // 断言：t2 共用的竖线只有虚线一条，没有被右边格的默认实线盖住
            List<float[]> t2 = verticalAt(strokes, 184);
            assertEquals(1, t2.size());
            assertEquals(1, t2.get(0)[4]);
            // 断言：t3 共用的竖线声明为无边框，左边格的默认边框不画
            assertEquals(0, verticalAt(strokes, 214).size());
            assertFalse(verticalAt(strokes, 364).isEmpty());
        }
    }

    @Test
    public void testWrite_pageBreakParagraphs_noExtraBlankPage() throws Exception {
        AjPdfSystemFontFinder fontFinder = requireSystemFont();
        // 1. 单独一段的分页符放在第 k 行之后（覆盖页面刚好排满的位置）：不多出空白页，后文在分页符后的下一页
        for (int k = 40; k <= 75; k++) {
            Doc doc = new Doc();
            for (int i = 1; i <= k; i++) {
                doc.paragraph("填充" + i);
            }
            doc.paragraph("\f");
            doc.paragraph("后文");
            byte[] pdf = AjWordPdfWriter.write(new JSONObject().fluentPut("body", doc.body()), null, null, fontFinder);
            try (PDDocument document = Loader.loadPDF(pdf)) {
                int pages = document.getNumberOfPages();
                for (int p = 1; p <= pages; p++) {
                    assertFalse(text(document, p).trim().isEmpty(), "k=" + k + " 第 " + p + " 页为空白页");
                }
                assertTrue(text(document, pages).contains("后文") && text(document, pages - 1).contains("填充" + k), "k=" + k);
            }
        }

        // 2. 连续两个分页符：中间留一页空白页（显式分页的语义不变）；段首分页符的列表项，符号随文字到下一页
        Doc doc = new Doc();
        doc.paragraph("前文");
        doc.paragraph("\f\f");
        doc.paragraph("\f列表项");
        doc.last().put("bullet", new JSONObject().fluentPut("listId", "l1").fluentPut("listType", "ORDER_LIST"));
        byte[] pdf = AjWordPdfWriter.write(new JSONObject().fluentPut("body", doc.body()), null, null, fontFinder);
        writeSample("print-page-breaks.pdf", pdf);
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertEquals(4, document.getNumberOfPages());
            assertEquals("前文", text(document, 1).trim());
            assertTrue(text(document, 2).trim().isEmpty());
            assertTrue(text(document, 3).trim().isEmpty()); // 第二段分页符后的段落标记（空行）
            assertTrue(text(document, 4).contains("1.") && text(document, 4).contains("列表项"), text(document, 4));
        }
    }

    @Test
    public void testWrite_headerMergeCrossingHeader_notRepeatedHalf() throws Exception {
        // 准备参数：前两行都设为重复表头，第二行第一格跨到第三行（跨出表头）；之后 120 行数据，分成多页
        AjPdfSystemFontFinder fontFinder = requireSystemFont();
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"表头一", "表头一乙"});
        rows.add(new String[]{"跨表头", "表头二乙"});
        rows.add(new String[]{"", "数据0"});
        JSONArray rowDefinitions = new JSONArray()
                .fluentAdd(row(cell(1, 1), cell(1, 1)).fluentPut("repeatHeaderRow", 1))
                .fluentAdd(row(cell(2, 1), cell(1, 1)).fluentPut("repeatHeaderRow", 1))
                .fluentAdd(row(cell(0, 1), cell(1, 1)));
        for (int i = 1; i <= 120; i++) {
            rows.add(new String[]{"行" + i, "数据" + i});
            rowDefinitions.add(row(cell(1, 1), cell(1, 1)));
        }
        Doc doc = new Doc();
        doc.table("t1", rows.toArray(new String[0][]));
        JSONObject tableSource = new JSONObject().fluentPut("t1", new JSONObject().fluentPut("tableId", "t1")
                .fluentPut("tableColumns", columns(150, 150)).fluentPut("tableRows", rowDefinitions));
        JSONObject snapshot = new JSONObject().fluentPut("body", doc.body()).fluentPut("tableSource", tableSource);

        // 调用
        byte[] pdf = AjWordPdfWriter.write(snapshot, null, null, fontFinder);
        // 断言：多页；续页只重复跨界合并之前的第一行表头，跨表头的合并单元格、第二行只出现一次
        try (PDDocument document = Loader.loadPDF(pdf)) {
            int pages = document.getNumberOfPages();
            assertTrue(pages >= 2, "页数：" + pages);
            StringBuilder all = new StringBuilder();
            for (int p = 1; p <= pages; p++) {
                String text = text(document, p);
                all.append(text);
                assertTrue(text.contains("表头一乙") && text.indexOf("表头一乙") < text.indexOf("数据"), "第 " + p + " 页：" + text);
            }
            assertEquals(1, count(all.toString(), "跨表头"));
            assertEquals(1, count(all.toString(), "表头二乙"));
            assertEquals(pages, count(all.toString(), "表头一乙"));
        }
    }

    @Test
    public void testWrite_longParagraphInTableAcrossPages_eachLineOnce() throws Exception {
        // 准备参数：窄列表格里一个很长的段落（单行比一页还高，切开续页）
        AjPdfSystemFontFinder fontFinder = requireSystemFont();
        Doc doc = new Doc();
        doc.table("t1", new String[][]{{repeat("段落文字", 200)}});
        JSONObject tableSource = new JSONObject().fluentPut("t1", new JSONObject().fluentPut("tableId", "t1")
                .fluentPut("tableColumns", columns(120)).fluentPut("tableRows", new JSONArray().fluentAdd(row(cell(1, 1)))));
        JSONObject snapshot = new JSONObject().fluentPut("body", doc.body()).fluentPut("tableSource", tableSource);

        // 调用
        byte[] pdf = AjWordPdfWriter.write(snapshot, null, null, fontFinder);
        writeSample("print-long-cell-paragraph.pdf", pdf);
        // 断言：跨多页；每页只写本页的行：全文的字数不多不少，且都在正文区域内
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertTrue(document.getNumberOfPages() >= 2, "页数：" + document.getNumberOfPages());
            int total = 0;
            for (int p = 1; p <= document.getNumberOfPages(); p++) {
                total += count(text(document, p), "段");
                for (TextPosition position : positions(document, p)) {
                    assertTrue(position.getYDirAdj() >= 56 && position.getYDirAdj() <= 841.89 - 56,
                            "第 " + p + " 页 " + position.getUnicode() + "@" + position.getYDirAdj());
                }
            }
            assertEquals(200, total);
        }
    }

    @Test
    public void testWrite_imageInExactLineSpacing_scaledToLineHeight() throws Exception {
        // 准备参数：上一行文字；行距固定 20 磅的段落里 100×300 的图片
        AjPdfSystemFontFinder fontFinder = requireSystemFont();
        Doc doc = new Doc();
        doc.paragraph("上一行");
        doc.image("img1", new JSONObject().fluentPut("lineSpacing", 20).fluentPut("spacingRule", 2));
        JSONObject drawings = new JSONObject().fluentPut("img1", drawing("data:image/png;base64," + Base64.encode(png()), 100, 300));
        JSONObject snapshot = new JSONObject().fluentPut("body", doc.body()).fluentPut("drawings", drawings);

        // 调用
        byte[] pdf = AjWordPdfWriter.write(snapshot, null, null, fontFinder);
        // 断言：图片等比缩到行高之内，顶边不高过上一行的基线（不盖住上一行）
        try (PDDocument document = Loader.loadPDF(pdf)) {
            List<float[]> images = imageBounds(document, 1);
            assertEquals(1, images.size());
            float[] image = images.get(0);
            assertTrue(image[3] <= 20 + 0.01, Arrays.toString(image));
            assertEquals(1 / 3f, image[2] / image[3], 0.001);
            float previousBaseline = baselines(document, 1, "上一").get(0);
            assertTrue(841.89f - image[1] - image[3] >= previousBaseline, Arrays.toString(image) + " / " + previousBaseline);
        }
    }

    @Test
    public void testWrite_noChineseFont_rejected() {
        // 调用，并断言异常：没有配置字体、系统也找不到时，同 Excel 导出 PDF 提示安装或配置字体
        assertServiceException(() -> AjWordPdfWriter.write(template(), null, null, Collections::emptyList), AJ_EXCEL_PDF_FONT_NOT_FOUND);
    }

    /**
     * 第 page 页（从 1 开始）抽出的文字，验证文字是真实文本
     */
    private static String text(PDDocument document, int page) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(page);
        stripper.setEndPage(page);
        return stripper.getText(document);
    }

    /**
     * 第 page 页每个字符的位置信息，按绘制顺序
     */
    private static List<TextPosition> positions(PDDocument document, int page) throws IOException {
        List<TextPosition> result = new ArrayList<>();
        PDFTextStripper stripper = new PDFTextStripper() {

            @Override
            protected void writeString(String text, List<TextPosition> textPositions) {
                result.addAll(textPositions);
            }

        };
        stripper.setStartPage(page);
        stripper.setEndPage(page);
        stripper.getText(document);
        return result;
    }

    /**
     * 以 prefix（两个字）开头的文字的基线距页面顶边的距离，从小到大
     */
    private static List<Float> baselines(PDDocument document, int page, String prefix) throws IOException {
        List<TextPosition> positions = positions(document, page);
        List<Float> result = new ArrayList<>();
        for (int k = 0; k + 1 < positions.size(); k++) {
            if (positions.get(k).getUnicode().equals(prefix.substring(0, 1))
                    && positions.get(k + 1).getUnicode().equals(prefix.substring(1, 2))) {
                result.add(positions.get(k).getYDirAdj());
            }
        }
        Collections.sort(result);
        assertFalse(result.isEmpty(), "第 " + page + " 页没有：" + prefix);
        return result;
    }

    /**
     * 页上画的图片：{x, y, 宽, 高}（PDF 坐标，y 为底边）
     */
    private static List<float[]> imageBounds(PDDocument document, int page) throws IOException {
        List<float[]> result = new ArrayList<>();
        PDFStreamEngine engine = new PDFStreamEngine() {

            {
                addOperator(new Concatenate(this));
                addOperator(new Save(this));
                addOperator(new Restore(this));
            }

            @Override
            protected void processOperator(Operator operator, List<COSBase> operands) throws IOException {
                if ("Do".equals(operator.getName())) {
                    Matrix matrix = getGraphicsState().getCurrentTransformationMatrix();
                    result.add(new float[]{matrix.getTranslateX(), matrix.getTranslateY(),
                            matrix.getScalingFactorX(), matrix.getScalingFactorY()});
                }
                super.processOperator(operator, operands);
            }

        };
        engine.processPage(document.getPage(page - 1));
        return result;
    }

    /**
     * 页上画的直线：{x1, y1, x2, y2, 是否虚线（1、0）}
     */
    private static List<float[]> strokes(PDDocument document, int page) throws IOException {
        List<float[]> result = new ArrayList<>();
        PDFStreamEngine engine = new PDFStreamEngine() {

            private boolean dashed;
            private float[] start = new float[2];
            private float[] line;

            @Override
            protected void processOperator(Operator operator, List<COSBase> operands) throws IOException {
                switch (operator.getName()) {
                    case "d":
                        dashed = ((COSArray) operands.get(0)).size() > 0;
                        break;
                    case "m":
                        start = new float[]{number(operands, 0), number(operands, 1)};
                        break;
                    case "l":
                        line = new float[]{start[0], start[1], number(operands, 0), number(operands, 1), 0};
                        break;
                    case "S":
                        if (line != null) {
                            line[4] = dashed ? 1 : 0;
                            result.add(line);
                        }
                        line = null;
                        break;
                    default:
                        break;
                }
                super.processOperator(operator, operands);
            }

        };
        engine.processPage(document.getPage(page - 1));
        return result;
    }

    private static float number(List<COSBase> operands, int index) {
        return ((COSNumber) operands.get(index)).floatValue();
    }

    /**
     * 取 x 位置上的竖线（两端 x 相同、y 不同的线段）
     */
    private static List<float[]> verticalAt(List<float[]> strokes, float x) {
        List<float[]> result = new ArrayList<>();
        for (float[] stroke : strokes) {
            if (near(stroke[0], x) && near(stroke[2], x) && !near(stroke[1], stroke[3])) {
                result.add(stroke);
            }
        }
        return result;
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.01f;
    }

    /**
     * 表格列宽（tableColumns），单位磅
     */
    private static JSONArray columns(int... widths) {
        JSONArray columns = new JSONArray();
        for (int width : widths) {
            columns.add(new JSONObject().fluentPut("size", new JSONObject().fluentPut("width", new JSONObject().fluentPut("v", width))));
        }
        return columns;
    }

    /**
     * 行高设为固定值
     */
    private static JSONObject exact(JSONObject row, int height) {
        return row.fluentPut("trHeight", new JSONObject().fluentPut("val", new JSONObject().fluentPut("v", height)).fluentPut("hRule", 2));
    }

    /**
     * 图片定义（drawings 的一项）：来源为 data URI 或地址，docTransform.size 为宽高
     */
    private static JSONObject drawing(String source, int width, int height) {
        return new JSONObject().fluentPut("source", source)
                .fluentPut("docTransform", new JSONObject().fluentPut("size", new JSONObject().fluentPut("width", width).fluentPut("height", height)));
    }

    private static int count(String text, String part) {
        int count = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) {
            count++;
        }
        return count;
    }

    private static String repeat(String text, int times) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < times; i++) {
            sb.append(text);
        }
        return sb.toString();
    }

    private static JSONObject row(JSONObject... cells) {
        return new JSONObject().fluentPut("tableCells", new JSONArray().fluentAddAll(Arrays.asList(cells)));
    }

    /**
     * 单元格定义：跨行数、跨列数（被合并覆盖的格为 0）
     */
    private static JSONObject cell(int rowSpan, int columnSpan) {
        return new JSONObject().fluentPut("rowSpan", rowSpan).fluentPut("columnSpan", columnSpan);
    }

    /**
     * 只有一个段落的页眉或页脚 body
     */
    private static JSONObject story(String text) {
        return new JSONObject().fluentPut("body", new JSONObject().fluentPut("dataStream", text + "\r\n")
                .fluentPut("paragraphs", new JSONArray().fluentAdd(new JSONObject().fluentPut("startIndex", text.length()))));
    }

    /**
     * 拼正文：段落、表格、图片段落，记下各结构的位置
     */
    private static final class Doc {

        /**
         * 正文字符流（dataStream）
         */
        private final StringBuilder stream = new StringBuilder();
        /**
         * 段落结构，记录各段结束位置
         */
        private final JSONArray paragraphs = new JSONArray();
        /**
         * 文档中的表格
         */
        private final JSONArray tables = new JSONArray();
        /**
         * 文档中的自定义块
         */
        private final JSONArray customBlocks = new JSONArray();

        /**
         * @return 段落开始的位置
         */
        private int paragraph(String text) {
            int start = stream.length();
            stream.append(text);
            paragraphs.add(new JSONObject().fluentPut("startIndex", stream.length()));
            stream.append('\r');
            return start;
        }

        /**
         * @return 最后一个段落的定义，用来补段落格式、列表
         */
        private JSONObject last() {
            return paragraphs.getJSONObject(paragraphs.size() - 1);
        }

        private void table(String tableId, String[][] rows) {
            tables.add(new JSONObject().fluentPut("tableId", tableId).fluentPut("startIndex", stream.length()));
            stream.append(AjWordTestFixtures.table(rows));
        }

        private void image(String blockId) {
            image(blockId, null);
        }

        /**
         * @param paragraphStyle 图片所在段落的格式，可为 null
         */
        private void image(String blockId, JSONObject paragraphStyle) {
            customBlocks.add(new JSONObject().fluentPut("startIndex", stream.length()).fluentPut("blockId", blockId));
            paragraph("\b");
            if (paragraphStyle != null) {
                paragraphs.getJSONObject(paragraphs.size() - 1).put("paragraphStyle", paragraphStyle);
            }
        }

        private JSONObject body() {
            stream.append('\n');
            return new JSONObject().fluentPut("dataStream", stream.toString()).fluentPut("paragraphs", paragraphs)
                    .fluentPut("tables", tables).fluentPut("customBlocks", customBlocks);
        }

    }

}
