package cn.iocoder.yudao.module.report.framework.ajreport.core.pdf;

import cn.hutool.core.codec.Base64;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordTestFixtures;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSDocument;
import org.apache.pdfbox.cos.COSFloat;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSObjectKey;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDAppearanceContentStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDFormContentStream;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.pdf.AjPdfSnapshotFillerTest.element;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjPdfWriter} 的单元测试：用 PDFBox 读回 PDF，断言页序、页尺寸、底图、叠加的文字、图形、图片，以及不支持的写法报错
 *
 * 画文字的用例要系统里有中文字体，找不到时跳过，见 {@link AjWordTestFixtures#requireSystemFont()}；只画图形、图片的用例不加载字体
 *
 * @author 芋道源码
 */
public class AjPdfWriterTest {

    /**
     * 没有任何字体：只画图形、图片时不应加载字体
     */
    private static final AjPdfSystemFontFinder NO_FONT = Collections::emptyList;

    /**
     * 快照：页面按顺序给出（id、页属性），元素按页给出
     */
    private static JSONObject snapshot(byte[] base, JSONObject[] pages, JSONObject[][] elements) {
        JSONObject pageMap = new JSONObject();
        JSONArray pageOrder = new JSONArray();
        JSONObject elementsByPage = new JSONObject();
        JSONObject elementOrderByPage = new JSONObject();
        for (int p = 0; p < pages.length; p++) {
            String pageId = pages[p].getString("id");
            pageMap.put(pageId, pages[p]);
            pageOrder.add(pageId);
            JSONObject byId = new JSONObject();
            JSONArray order = new JSONArray();
            for (JSONObject element : elements[p]) {
                byId.put(element.getString("id"), element);
                order.add(element.getString("id"));
            }
            elementsByPage.put(pageId, byId);
            elementOrderByPage.put(pageId, order);
        }
        JSONObject snapshot = new JSONObject().fluentPut("schema", "univer-pdf-unit").fluentPut("schemaVersion", 1).fluentPut("id", "pdf-1")
                .fluentPut("document", new JSONObject().fluentPut("pageSize", new JSONObject().fluentPut("width", 595.28).fluentPut("height", 841.89))
                        .fluentPut("pages", pageMap).fluentPut("pageOrder", pageOrder))
                .fluentPut("editState", new JSONObject().fluentPut("elementsByPage", elementsByPage).fluentPut("elementOrderByPage", elementOrderByPage))
                .fluentPut("resourceBindings", new JSONObject()).fluentPut("metadata", new JSONObject());
        if (base != null) {
            snapshot.put("sourceDocumentRef", new JSONObject().fluentPut("id", "src-1").fluentPut("mimeType", "application/pdf")
                    .fluentPut("dataUri", "data:application/pdf;base64," + Base64.encode(base)).fluentPut("pageCount", 2));
        }
        return snapshot;
    }

    private static JSONObject page(String id, Integer sourcePageNumber) {
        return new JSONObject().fluentPut("id", id).fluentPut("sourcePageNumber", sourcePageNumber);
    }

    private static JSONObject text(String id, String content, JSONObject style) {
        return element(id, "text").fluentPut("content", content).fluentPut("style", style);
    }

    private static byte[] png(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static int imageCount(PDPage page) throws IOException {
        int count = 0;
        PDResources resources = page.getResources();
        for (COSName name : resources.getXObjectNames()) {
            if (resources.getXObject(name) instanceof PDImageXObject) {
                count++;
            }
        }
        return count;
    }

    @Test
    public void testWrite_baseReorderedOverlayTextAndPageTokens() throws Exception {
        // 准备参数：底图带活动内容；页序为底图第 2 页、第 1 页、空白页（自定尺寸、红色背景）
        AjPdfSystemFontFinder fontFinder = AjWordTestFixtures.requireSystemFont();
        JSONObject snapshot = snapshot(AjPdfImporterTest.basePdf(true), new JSONObject[]{
                page("p-a", 2), page("p-b", 1),
                page("p-c", null).fluentPut("pageSize", new JSONObject().fluentPut("width", 200).fluentPut("height", 100))
                        .fluentPut("backgroundColor", "#ff0000")}, new JSONObject[][]{
                {text("t1", "客户张三 第{{page}}/{{totalPages}}页", new JSONObject().fluentPut("fontSize", 10))},
                {text("t2", "合计 ¥1,234.50", new JSONObject().fluentPut("fontWeight", "bold").fluentPut("underline", true)
                        .fluentPut("textAlign", "right").fluentPut("verticalAlign", "middle").fluentPut("color", "#1e3a8a"))
                        .fluentPut("transform", new JSONObject().fluentPut("left", 300).fluentPut("top", 100).fluentPut("width", 200)
                                .fluentPut("height", 30).fluentPut("angle", 15)),
                        text("hidden", "不显示", null).fluentPut("hidden", true)},
                {element("l1", "list").fluentPut("listType", "ordered").fluentPut("items", JSONArray.of("第一项", "共 {{totalPages}} 页"))}});
        snapshot.getJSONObject("metadata").put("startPageNumber", 5);

        // 调用
        byte[] pdf = AjPdfWriter.write(snapshot, null, null, fontFinder);
        // 断言：页序、页尺寸（底图页以底图为准）
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertEquals(3, document.getNumberOfPages());
            assertEquals(300, document.getPage(0).getMediaBox().getWidth(), 0.01);
            assertEquals(200, document.getPage(0).getMediaBox().getHeight(), 0.01);
            assertEquals(595.28, document.getPage(1).getMediaBox().getWidth(), 0.01);
            assertEquals(200, document.getPage(2).getMediaBox().getWidth(), 0.01);
            assertEquals(100, document.getPage(2).getMediaBox().getHeight(), 0.01);
            // 断言：底图内容保留（含拍平的表单值），叠加文字在对应页，页码从 startPageNumber 开始
            String first = AjPdfImporterTest.text(document, 1);
            assertTrue(first.contains("BASE-2") && first.contains("客户张三 第5/7页"), first);
            String second = AjPdfImporterTest.text(document, 2);
            assertTrue(second.contains("BASE-1") && second.contains("FORM-VALUE") && second.contains("合计 ¥1,234.50"), second);
            assertFalse(second.contains("不显示"), second);
            String third = AjPdfImporterTest.text(document, 3);
            assertTrue(third.contains("1. 第一项") && third.contains("2. 共 7 页"), third);
            // 断言：没有活动内容；中文字体子集嵌入
            COSDictionary catalog = document.getDocumentCatalog().getCOSObject();
            assertNull(catalog.getDictionaryObject(COSName.OPEN_ACTION));
            assertNull(catalog.getDictionaryObject(COSName.ACRO_FORM));
            assertNull(catalog.getDictionaryObject(COSName.NAMES));
            for (PDPage page : document.getPages()) {
                assertFalse(page.getCOSObject().containsKey(COSName.AA));
                for (int i = 0; i < page.getAnnotations().size(); i++) {
                    assertFalse(page.getAnnotations().get(i).getCOSObject().containsKey(COSName.A));
                    assertNotEquals("Link", page.getAnnotations().get(i).getSubtype());
                }
            }
            PDResources resources = document.getPage(2).getResources();
            assertTrue(resources.getFont(resources.getFontNames().iterator().next()) instanceof PDType0Font);
        }
    }

    @Test
    public void testWrite_shapesAndImages_noFontNeeded() throws Exception {
        // 准备参数：空白页上的形状、直线、椭圆、多边形、内嵌图片、资源图片、文件服务图片；没有文字
        Map<String, byte[]> files = new HashMap<>();
        files.put("https://files.example.com/stamp.png", png(8, 8));
        Function<String, byte[]> loader = files::get;
        JSONObject snapshot = snapshot(null, new JSONObject[]{page("p-1", null)}, new JSONObject[][]{{
                element("rect", "shape").fluentPut("shapeType", "rect").fluentPut("fillColor", "#eef2ff").fluentPut("strokeColor", "#1e3a8a")
                        .fluentPut("dashArray", JSONArray.of(3, 2)),
                element("hl", "shape").fluentPut("shapeType", "highlight"),
                element("sl", "shape").fluentPut("shapeType", "line").fluentPut("endArrow", true),
                element("line", "line").fluentPut("strokeColor", "#000").fluentPut("startArrow", true).fluentPut("opacity", 0.5),
                element("ellipse", "ellipse").fluentPut("fillColor", "#ffcc00"),
                element("star", "polygon").fluentPut("sides", 5).fluentPut("innerRadiusRatio", 0.5).fluentPut("fillColor", "#ff0000"),
                element("img1", "image").fluentPut("src", "data:image/png;base64," + Base64.encode(png(4, 2))).fluentPut("fit", "contain")
                        .fluentPut("borderColor", "#000000").fluentPut("borderWidth", 1),
                element("img2", "image").fluentPut("resourceId", "res-1").fluentPut("fit", "cover"),
                element("img3", "image").fluentPut("src", "https://files.example.com/stamp.png?v=1"),
                element("empty", "image").fluentPut("src", "")}});
        snapshot.getJSONObject("resourceBindings").put("res-1", new JSONObject().fluentPut("id", "res-1").fluentPut("type", "image")
                .fluentPut("mimeType", "image/png").fluentPut("dataUri", "data:image/png;base64," + Base64.encode(png(2, 4))));
        files.put("https://files.example.com/stamp.png?v=1", files.get("https://files.example.com/stamp.png"));

        // 调用：没有可用字体
        byte[] pdf = AjPdfWriter.write(snapshot, loader, null, NO_FONT);
        // 断言：A4 一页，三张图片，没有字体
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertEquals(1, document.getNumberOfPages());
            assertEquals(841.89, document.getPage(0).getMediaBox().getHeight(), 0.01);
            assertEquals(3, imageCount(document.getPage(0)));
            assertFalse(document.getPage(0).getResources().getFontNames().iterator().hasNext());
        }
    }

    @Test
    public void testWrite_tableFormattedRows() throws Exception {
        // 准备参数：表格两行数据，金额、百分比、数字格式
        AjPdfSystemFontFinder fontFinder = AjWordTestFixtures.requireSystemFont();
        JSONObject table = element("tb", "table").fluentPut("columns", JSONArray.of(
                        new JSONObject().fluentPut("header", "品名").fluentPut("field", "name").fluentPut("widthRatio", 2),
                        new JSONObject().fluentPut("header", "金额").fluentPut("field", "amount").fluentPut("format", "currency").fluentPut("align", "right"),
                        new JSONObject().fluentPut("header", "占比").fluentPut("field", "rate").fluentPut("format", "percent")))
                .fluentPut("rows", JSONArray.of(JSONArray.of("钢笔", "1234.5", "0.125"), JSONArray.of("本子", "-20", "50%")))
                .fluentPut("zebraStripeColor", "#f8fafc");
        table.getJSONObject("transform").fluentPut("width", 400).put("height", 100);
        JSONObject snapshot = snapshot(null, new JSONObject[]{page("p-1", null)}, new JSONObject[][]{{table}});

        // 调用
        byte[] pdf = AjPdfWriter.write(snapshot, null, null, fontFinder);
        // 断言：表头、格式化后的单元格
        try (PDDocument document = Loader.loadPDF(pdf)) {
            String text = AjPdfImporterTest.text(document, 1);
            assertTrue(text.contains("品名") && text.contains("金额") && text.contains("占比"), text);
            assertTrue(text.contains("钢笔") && text.contains("¥1,234.50") && text.contains("12.50%"), text);
            assertTrue(text.contains("本子") && text.contains("-¥20.00") && text.contains("50.00%"), text);
        }
    }

    /**
     * 表格：两列（单号、金额），数据行 R-01 ~ R-n，位置尺寸同 yudao-univer 的 S5 样例
     */
    private static JSONObject pagedTable(String id, int rowCount, float top, float height) {
        JSONArray rows = new JSONArray();
        for (int i = 1; i <= rowCount; i++) {
            rows.add(JSONArray.of(String.format("R-%02d", i), i * 10));
        }
        JSONObject table = element(id, "table").fluentPut("columns", JSONArray.of(
                        new JSONObject().fluentPut("header", "订单编号").fluentPut("field", "no"),
                        new JSONObject().fluentPut("header", "金额").fluentPut("field", "amt").fluentPut("format", "number")))
                .fluentPut("rows", rows).fluentPut("zebraStripeColor", "#f1f5f9");
        table.getJSONObject("transform").fluentPut("left", 40).fluentPut("top", top).fluentPut("width", 515.28).put("height", height);
        return table;
    }

    private static JSONObject placed(JSONObject element, float top, float height) {
        element.getJSONObject("transform").fluentPut("left", 40).fluentPut("top", top).fluentPut("width", 515.28).put("height", height);
        return element;
    }

    /**
     * 每页出现的数据行编号
     */
    private static List<String> rowsOnPage(String text, int rowCount) {
        List<String> result = new ArrayList<>();
        for (int i = 1; i <= rowCount; i++) {
            if (text.contains(String.format("R-%02d", i))) {
                result.add(String.format("R-%02d", i));
            }
        }
        return result;
    }

    @Test
    public void testWrite_tablePaginated_sameAsBrowser() throws Exception {
        // 准备参数：同 yudao-univer 1.6.216 的 S5 样例：A4、页边距 40，表格高 362（容纳 14 行）、35 行；
        // 表格上方标题（单栏，columns 为数字），下方签收栏，页面底部页码文本
        AjPdfSystemFontFinder fontFinder = AjWordTestFixtures.requireSystemFont();
        JSONObject snapshot = snapshot(null, new JSONObject[]{page("p-1", null)}, new JSONObject[][]{{
                placed(text("title", "销售明细核验表", null), 42, 26).fluentPut("columns", 1),
                pagedTable("tb", 35, 106, 362),
                placed(text("footer", "表后签收栏", null), 486, 32),
                placed(text("pager", "第{{page}}/{{totalPages}}页", null), 800, 20)}});
        snapshot.getJSONObject("document").put("margins", JSONArray.of(40, 40, 40, 40));

        for (boolean publicOutput : new boolean[]{false, true}) {
            // 调用：后台、公开输出都分页
            byte[] pdf = AjPdfWriter.write(snapshot, null, null, fontFinder, publicOutput);
            // 断言：14 / 14 / 7 行，每页重复表头，没有遗漏、重复；标题只在首页，签收栏只在末页，页码按物理页
            try (PDDocument document = Loader.loadPDF(pdf)) {
                assertEquals(3, document.getNumberOfPages());
                List<String> all = new ArrayList<>();
                int[] expectedCounts = {14, 14, 7};
                for (int p = 1; p <= 3; p++) {
                    String text = AjPdfImporterTest.text(document, p);
                    List<String> rows = rowsOnPage(text, 35);
                    assertEquals(expectedCounts[p - 1], rows.size(), text);
                    all.addAll(rows);
                    assertTrue(text.contains("订单编号") && text.contains("金额"), text);
                    assertEquals(p == 1, text.contains("销售明细核验表"), text);
                    assertEquals(p == 3, text.contains("表后签收栏"), text);
                    assertTrue(text.contains("第" + p + "/3页"), text);
                }
                assertEquals(35, all.size());
                assertEquals(35, new HashSet<>(all).size());
                assertEquals("R-15", rowsOnPage(AjPdfImporterTest.text(document, 2), 35).get(0));
                assertEquals("R-29", rowsOnPage(AjPdfImporterTest.text(document, 3), 35).get(0));
            }
        }
    }

    @Test
    public void testWrite_tablePaginated_basePageRepeatedAndTrailingOnNewPage() throws Exception {
        // 准备参数：底图第 1 页（A4）上的表格高 650（容纳 26 行）、75 行；签收栏放不进末页，另起一页
        AjPdfSystemFontFinder fontFinder = AjWordTestFixtures.requireSystemFont();
        JSONObject snapshot = snapshot(AjPdfImporterTest.basePdf(false), new JSONObject[]{page("p-1", 1)}, new JSONObject[][]{{
                placed(text("title", "明细标题", null), 40, 26),
                pagedTable("tb", 75, 100, 650),
                placed(text("footer", "末页签收栏", null), 760, 230)}});

        // 调用：后台
        byte[] pdf = AjPdfWriter.write(snapshot, null, null, fontFinder);
        // 断言：26 / 26 / 23 行加一页签收栏；每页都是底图第 1 页
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertEquals(4, document.getNumberOfPages());
            int[] expectedCounts = {26, 26, 23, 0};
            for (int p = 1; p <= 4; p++) {
                String text = AjPdfImporterTest.text(document, p);
                assertTrue(text.contains("BASE-1"), text);
                assertEquals(expectedCounts[p - 1], rowsOnPage(text, 75).size(), text);
                assertEquals(p <= 3, text.contains("订单编号"), text);
                assertEquals(p == 1, text.contains("明细标题"), text);
                assertEquals(p == 4, text.contains("末页签收栏"), text);
            }
        }

        // 调用：公开输出
        byte[] publicPdf = AjPdfWriter.write(snapshot, null, null, fontFinder, true);
        // 断言：同样 4 页，每页一张底图图片，底图文字不可检索
        try (PDDocument document = Loader.loadPDF(publicPdf)) {
            assertEquals(4, document.getNumberOfPages());
            for (int p = 1; p <= 4; p++) {
                assertEquals(1, imageCount(document.getPage(p - 1)));
                assertFalse(AjPdfImporterTest.text(document, p).contains("BASE-1"));
            }
        }
    }

    @Test
    public void testWrite_tablePaginated_partialCropBoxRejected() throws Exception {
        // 调用，并断言异常：空白页裁剪框只覆盖局部，表格需要分页（新增各页会裁掉已有明细）
        JSONObject cropped = snapshot(null, new JSONObject[]{page("p-1", null).fluentPut("cropBox", new JSONObject()
                .fluentPut("left", 10).fluentPut("top", 20).fluentPut("width", 300).fluentPut("height", 400))},
                new JSONObject[][]{{pagedTable("tb", 35, 106, 362)}});
        assertServiceException(() -> AjPdfWriter.write(cropped, null, null, NO_FONT), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "第 1 页的表格需要分页，但页面设置了裁剪（cropBox）：新增的各页会裁掉已有明细，请去掉裁剪");

        // 准备参数：裁剪框覆盖整页，等于不裁剪
        AjPdfSystemFontFinder fontFinder = AjWordTestFixtures.requireSystemFont();
        JSONObject whole = snapshot(null, new JSONObject[]{page("p-1", null).fluentPut("cropBox", new JSONObject()
                .fluentPut("left", 0).fluentPut("top", 0).fluentPut("width", 600).fluentPut("height", 850))},
                new JSONObject[][]{{pagedTable("tb", 35, 106, 362)}});
        whole.getJSONObject("document").put("margins", JSONArray.of(40, 40, 40, 40));

        // 调用
        byte[] wholePdf = AjPdfWriter.write(whole, null, null, fontFinder);
        // 断言：正常分页导出 3 页
        try (PDDocument document = Loader.loadPDF(wholePdf)) {
            assertEquals(3, document.getNumberOfPages());
        }
    }

    @Test
    public void testWrite_tablePaginated_unsupportedStillRejected() {
        // 准备参数：各种不支持分页的写法，表格都是 3 行、只容纳 1 行
        JSONObject[][] cases = {
                {pagedTable("tb", 3, 10, 60).fluentPut("pagination", "none")},
                {pagedTable("tb", 3, 10, 60), pagedTable("tb2", 1, 400, 60)},
                {pagedTable("tb", 3, 10, 60).fluentPut("repeatHeader", false)},
                {pagedTable("tb", 3, 10, 60), placed(text("t", "x", null), 300, 20).fluentPut("overflow", "expand")},
                {pagedTable("tb", 3, 10, 60).fluentPut("merges", JSONArray.of(new JSONObject().fluentPut("row", 0)
                        .fluentPut("col", 0).fluentPut("rowSpan", 2).fluentPut("colSpan", 1)))},
                // 表后元素另起一页后仍超出页面
                {pagedTable("tb", 3, 10, 60), placed(text("t", "x", null), 300, 800)}};
        String[] reasons = {"表格设置了不分页", "同一页还有其他表格或列表", "不显示或不重复表头", "自动撑高", "合并单元格",
                "表后元素 t 另起一页后仍超出页面"};
        for (int i = 0; i < cases.length; i++) {
            JSONObject snapshot = snapshot(null, new JSONObject[]{page("p-1", null)}, new JSONObject[][]{cases[i]});

            // 调用，并断言异常：不截断，列出行数与原因
            ServiceException ex = assertThrows(ServiceException.class, () -> AjPdfWriter.write(snapshot, null, null, NO_FONT));
            assertEquals(AJ_PDF_TEMPLATE_UNSUPPORTED.getCode(), ex.getCode());
            assertTrue(ex.getMessage().contains("元素 tb（table） 有 3 行数据，超过元素高度可容纳的 1 行"), ex.getMessage());
            assertTrue(ex.getMessage().contains(reasons[i]), ex.getMessage());
        }

        // 调用，并断言异常：表格顶部高于续页的上边距（36），续页放不下每页 33 行
        JSONObject high = snapshot(null, new JSONObject[]{page("p-1", null)}, new JSONObject[][]{{pagedTable("tb", 70, 10, 820)}});
        ServiceException ex = assertThrows(ServiceException.class, () -> AjPdfWriter.write(high, null, null, NO_FONT));
        // 断言
        assertTrue(ex.getMessage().contains("有 70 行数据，超过元素高度可容纳的 33 行（续页表格从顶部 36 磅开始放不下每页 33 行"),
                ex.getMessage());
    }

    @Test
    public void testWrite_pageRotationCropBoxAndExcludeBase() throws Exception {
        // 准备参数：不画底图；第 1 页没有尺寸，取底图第 2 页的尺寸；旋转 90 度、裁剪框
        JSONObject snapshot = snapshot(AjPdfImporterTest.basePdf(false), new JSONObject[]{
                page("p-1", 2).fluentPut("rotation", 90).fluentPut("cropBox", new JSONObject().fluentPut("left", 10)
                        .fluentPut("top", 20).fluentPut("width", 100).fluentPut("height", 50))}, new JSONObject[][]{{}});
        snapshot.getJSONObject("metadata").put("excludeBasePdfOnExport", true);

        // 调用
        byte[] pdf = AjPdfWriter.write(snapshot, null, null, NO_FONT);
        // 断言：空白页、尺寸同底图第 2 页；旋转、裁剪框（左上角原点换成 PDF 坐标）
        try (PDDocument document = Loader.loadPDF(pdf)) {
            PDPage page = document.getPage(0);
            assertEquals(300, page.getMediaBox().getWidth(), 0.01);
            assertEquals(200, page.getMediaBox().getHeight(), 0.01);
            assertFalse(AjPdfImporterTest.text(document, 1).contains("BASE-2"));
            assertEquals(90, page.getRotation());
            assertEquals(10, page.getCropBox().getLowerLeftX(), 0.01);
            assertEquals(130, page.getCropBox().getLowerLeftY(), 0.01);
            assertEquals(100, page.getCropBox().getWidth(), 0.01);
            assertEquals(50, page.getCropBox().getHeight(), 0.01);
        }
    }

    @Test
    public void testWrite_unsupportedListedNotDropped() throws Exception {
        // 准备参数：二维码、条码、带富文本的文本、带链接的形状、超出高度的表格、带小计的表格；水印；隐藏的不支持元素不算
        JSONObject overflow = element("tb", "table").fluentPut("columns", JSONArray.of(new JSONObject().fluentPut("header", "a")))
                .fluentPut("rows", JSONArray.of(JSONArray.of("1"), JSONArray.of("2"), JSONArray.of("3")));
        overflow.getJSONObject("transform").put("height", 60);
        JSONObject snapshot = snapshot(null, new JSONObject[]{page("p-1", null), page("p-2", null)}, new JSONObject[][]{{
                element("qr", "qrcode").fluentPut("content", "x"),
                element("rich", "text").fluentPut("content", "x").fluentPut("richSpans", JSONArray.of(new JSONObject().fluentPut("text", "x"))),
                element("link", "shape").fluentPut("shapeType", "rect").fluentPut("linkUrl", "https://example.com"),
                element("hiddenQr", "qrcode").fluentPut("hidden", true)}, {
                element("bar", "barcode"), overflow,
                element("sum", "table").fluentPut("columns", JSONArray.of(new JSONObject())).fluentPut("showGrandTotal", true)}});
        snapshot.getJSONObject("metadata").put("watermarkText", "机密");

        // 调用，并断言异常：一次列出全部问题
        ServiceException ex = assertThrows(ServiceException.class, () -> AjPdfWriter.write(snapshot, null, null, NO_FONT));
        // 断言
        assertEquals(AJ_PDF_TEMPLATE_UNSUPPORTED.getCode(), ex.getCode());
        String message = ex.getMessage();
        // 断言
        assertTrue(message.contains("水印"), message);
        assertTrue(message.contains("第 1 页的「二维码」元素 qr（qrcode）"), message);
        assertTrue(message.contains("元素 rich（text） 的富文本片段"), message);
        assertTrue(message.contains("元素 link（shape） 的链接"), message);
        assertTrue(message.contains("第 2 页的「条码」元素 bar（barcode）"), message);
        assertTrue(message.contains("有 3 行数据，超过元素高度可容纳的 1 行"), message);
        assertTrue(message.contains("元素 sum（table） 的小计、总计行"), message);
        assertFalse(message.contains("hiddenQr"), message);
    }

    @Test
    public void testWrite_baseAndImageErrors() throws Exception {
        // 调用，并断言异常：底图是外部地址，不下载
        JSONObject remote = snapshot(null, new JSONObject[]{page("p-1", 1)}, new JSONObject[][]{{}});
        remote.put("sourceDocumentRef", new JSONObject().fluentPut("dataUri", "https://example.com/base.pdf"));
        assertServiceException(() -> AjPdfWriter.write(remote, null, null, NO_FONT), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "底图只支持内嵌的 PDF（data:application/pdf;base64），不读取外部地址");

        // 调用，并断言异常：引用的底图页不存在、没有底图
        JSONObject outOfRange = snapshot(AjPdfImporterTest.basePdf(false), new JSONObject[]{page("p-1", 3)}, new JSONObject[][]{{}});
        assertServiceException(() -> AjPdfWriter.write(outOfRange, null, null, NO_FONT), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "第 1 页引用的底图第 3 页不存在（底图共 2 页）");
        // 断言
        JSONObject noBase = snapshot(null, new JSONObject[]{page("p-1", 1)}, new JSONObject[][]{{}});
        assertServiceException(() -> AjPdfWriter.write(noBase, null, null, NO_FONT), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "第 1 页引用了底图第 1 页，但快照里没有底图");

        // 调用，并断言异常：图片地址读不到（不属于文件服务）、格式不支持
        JSONObject unreadable = snapshot(null, new JSONObject[]{page("p-1", null)}, new JSONObject[][]{{
                element("img", "image").fluentPut("src", "http://10.0.0.1/a.png")}});
        assertServiceException(() -> AjPdfWriter.write(unreadable, url -> null, null, NO_FONT), AJ_PDF_EXPORT_FAILED,
                "图片元素 img 的图片读取失败（地址只能是文件服务里的文件）");
        // 断言
        JSONObject svg = snapshot(null, new JSONObject[]{page("p-1", null)}, new JSONObject[][]{{
                element("img", "image").fluentPut("src", "data:image/svg+xml;base64," + Base64.encode("<svg/>"))}});
        assertServiceException(() -> AjPdfWriter.write(svg, null, null, NO_FONT), AJ_PDF_EXPORT_FAILED,
                "图片元素 img 的格式不支持（支持 PNG、JPEG、GIF、BMP）");

        // 调用，并断言异常：不是 PDF 快照、没有页面、页记录缺失
        assertServiceException(() -> AjPdfWriter.write(new JSONObject().fluentPut("schema", "univer-doc"), null, null, NO_FONT),
                AJ_PDF_TEMPLATE_UNSUPPORTED, "不是 PDF 快照（schema 为 univer-doc）");
        assertServiceException(() -> AjPdfWriter.write(new JSONObject(), null, null, NO_FONT), AJ_PDF_TEMPLATE_UNSUPPORTED, "快照没有页面");
        // 断言
        JSONObject missingPage = snapshot(null, new JSONObject[]{page("p-1", null)}, new JSONObject[][]{{}});
        missingPage.getJSONObject("document").getJSONArray("pageOrder").add("p-x");
        assertServiceException(() -> AjPdfWriter.write(missingPage, null, null, NO_FONT), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "第 2 页（p-x）没有页面记录");

        // 调用，并断言异常：有文字但找不到中文字体，同 Excel、Word 导出 PDF
        JSONObject withText = snapshot(null, new JSONObject[]{page("p-1", null)}, new JSONObject[][]{{text("t", "文字", null)}});
        assertServiceException(() -> AjPdfWriter.write(withText, null, null, NO_FONT), AJ_EXCEL_PDF_FONT_NOT_FOUND);
    }

    @Test
    public void testFormatCell() {
        // 调用，并断言：同 yudao-univer 的 formatPdfTableCell
        JSONObject text = new JSONObject();
        JSONObject number = new JSONObject().fluentPut("format", "number");
        JSONObject fixed = new JSONObject().fluentPut("format", "number").fluentPut("decimals", 1);
        JSONObject currency = new JSONObject().fluentPut("format", "currency").fluentPut("currencySymbol", "$");
        JSONObject percent = new JSONObject().fluentPut("format", "percent").fluentPut("decimals", 0);
        assertEquals("", AjPdfWriter.formatCell(null, text));
        assertEquals("abc", AjPdfWriter.formatCell("abc", number));
        assertEquals("1,234,567", AjPdfWriter.formatCell("1234567", number));
        assertEquals("1,234.5679", AjPdfWriter.formatCell(1234.56789, number));
        assertEquals("-1,234.6", AjPdfWriter.formatCell("¥-1,234.56", fixed));
        assertEquals("-$1,000.00", AjPdfWriter.formatCell(-1000, currency));
        assertEquals("13%", AjPdfWriter.formatCell("0.125", percent));
        assertEquals("50%", AjPdfWriter.formatCell("50%", percent));
        assertEquals("", AjPdfWriter.formatCell("  ", number));
    }

    @Test
    public void testPolygonPointsAndAutoFit() {
        // 调用，并断言：正五角星 10 个顶点，第一个在正上方
        List<float[]> star = AjPdfWriter.polygonPoints(null, 5, 0.5f);
        assertEquals(10, star.size());
        assertEquals(0.5f, star.get(0)[0], 0.0001);
        assertEquals(0f, star.get(0)[1], 0.0001);
        // 断言：显式顶点优先，超出 0..1 的截断
        assertEquals(1f, AjPdfWriter.polygonPoints(JSONArray.of(new JSONObject().fluentPut("x", 2).fluentPut("y", 0),
                new JSONObject().fluentPut("x", 0).fluentPut("y", 1), new JSONObject().fluentPut("x", 0).fluentPut("y", 0)), 6, null).get(0)[0]);
        // 断言：自动缩小字号同 yudao-univer 的 computeAutoFitFontSize
        assertEquals(12f, AjPdfWriter.autoFitFontSize("短", 100, 40, 12, 6, 4, 1.4f));
        assertEquals(6f, AjPdfWriter.autoFitFontSize("很长很长很长很长很长很长很长很长很长很长很长很长", 40, 20, 12, 6, 4, 1.4f));
        assertNull(AjPdfWriter.color("transparent"));
        assertArrayEquals(new float[]{1f, 0f, 0f}, AjPdfWriter.color("#f00"), 0.0001f);
    }

    /**
     * 底图：第 1 页 BASE-1，资源里另有没用到的表单对象（SECRET-FORM，模拟各页共用的资源字典），注释两个：
     * 可见的方框（外观文字 NOTE-AP，/P 指向第 2 页）、隐藏的方框（外观文字 HIDDEN-AP）；第 2 页 BASE-2
     */
    private static byte[] linkedBasePdf() throws IOException {
        try (PDDocument document = Loader.loadPDF(AjPdfImporterTest.basePdf(false))) {
            PDType1Font helvetica = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDPage first = document.getPage(0);
            PDPage second = document.getPage(1);
            PDFormXObject secret = new PDFormXObject(document);
            secret.setBBox(new PDRectangle(200, 20));
            secret.setResources(new PDResources());
            try (PDFormContentStream cs = new PDFormContentStream(secret)) {
                cs.beginText();
                cs.setFont(helvetica, 10);
                cs.showText("SECRET-FORM");
                cs.endText();
            }
            first.getResources().add(secret);
            first.getAnnotations().add(squareAnnotation(document, helvetica, "NOTE-AP", second, false));
            first.getAnnotations().add(squareAnnotation(document, helvetica, "HIDDEN-AP", second, true));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    private static PDAnnotation squareAnnotation(PDDocument document, PDType1Font font, String text, PDPage page, boolean hidden)
            throws IOException {
        COSDictionary dict = new COSDictionary();
        dict.setItem(COSName.TYPE, COSName.ANNOT);
        dict.setName(COSName.SUBTYPE, "Square");
        PDAnnotation annotation = PDAnnotation.createAnnotation(dict);
        annotation.setRectangle(new PDRectangle(50, 500, 200, 40)); // 外观 BBox 100x20，映射时放大一倍
        annotation.setPage(page);
        annotation.setHidden(hidden);
        PDAppearanceStream appearance = new PDAppearanceStream(document);
        appearance.setBBox(new PDRectangle(100, 20));
        appearance.setResources(new PDResources());
        try (PDAppearanceContentStream cs = new PDAppearanceContentStream(appearance)) {
            cs.beginText();
            cs.setFont(font, 8);
            cs.newLineAtOffset(2, 6);
            cs.showText(text);
            cs.endText();
        }
        PDAppearanceDictionary appearances = new PDAppearanceDictionary();
        appearances.setNormalAppearance(appearance);
        annotation.setAppearance(appearances);
        return annotation;
    }

    /**
     * 输出文件里全部对象：解码后的流内容拼在一起；页面对象的个数
     */
    private static String allStreams(PDDocument document, int[] pageObjects) throws IOException {
        StringBuilder sb = new StringBuilder();
        COSDocument cos = document.getDocument();
        for (COSObjectKey key : new ArrayList<>(cos.getXrefTable().keySet())) {
            COSBase object = cos.getObjectFromPool(key).getObject();
            if (object instanceof COSStream && COSName.IMAGE.equals(((COSStream) object).getCOSName(COSName.SUBTYPE))) {
                continue; // 图片的像素不解码
            }
            if (object instanceof COSStream) {
                try (InputStream in = ((COSStream) object).createInputStream()) {
                    sb.append(new String(IOUtils.toByteArray(in), StandardCharsets.ISO_8859_1)).append('\n');
                }
            } else if (object instanceof COSDictionary && COSName.PAGE.equals(((COSDictionary) object).getCOSName(COSName.TYPE))) {
                pageObjects[0]++;
            }
        }
        return sb.toString();
    }

    /**
     * 输出文件里任一对象（含直接嵌套的字典、数组）是否有某个键
     */
    private static boolean anyObjectHasKey(PDDocument document, COSName key) throws IOException {
        COSDocument cos = document.getDocument();
        for (COSObjectKey objectKey : new ArrayList<>(cos.getXrefTable().keySet())) {
            if (hasKey(cos.getObjectFromPool(objectKey).getObject(), key)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasKey(COSBase base, COSName key) {
        if (base instanceof COSDictionary) {
            if (((COSDictionary) base).containsKey(key)) {
                return true;
            }
            for (COSBase value : ((COSDictionary) base).getValues()) {
                if (!(value instanceof COSObject) && hasKey(value, key)) {
                    return true;
                }
            }
        } else if (base instanceof COSArray) {
            for (COSBase value : (COSArray) base) {
                if (!(value instanceof COSObject) && hasKey(value, key)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 在 {@link #linkedBasePdf()} 的基础上，第 1 页内容画一个表单对象，其资源里嵌套的表单对象带关联文件（AF，内容 AF-PAYLOAD）：
     * 导入消毒只看页面直接引用的一层，嵌套的保留
     */
    private static byte[] nestedAssociatedFileBasePdf() throws IOException {
        try (PDDocument document = Loader.loadPDF(linkedBasePdf())) {
            PDPage first = document.getPage(0);
            COSStream payload = document.getDocument().createCOSStream();
            try (java.io.OutputStream out = payload.createOutputStream()) {
                out.write("AF-PAYLOAD".getBytes(StandardCharsets.ISO_8859_1));
            }
            COSDictionary fileSpec = new COSDictionary();
            fileSpec.setItem(COSName.TYPE, COSName.FILESPEC);
            COSDictionary embedded = new COSDictionary();
            embedded.setItem(COSName.F, payload);
            fileSpec.setItem(COSName.EF, embedded);
            COSArray associatedFiles = new COSArray();
            associatedFiles.add(fileSpec);
            PDFormXObject inner = new PDFormXObject(document);
            inner.setBBox(new PDRectangle(10, 10));
            inner.getCOSObject().setItem(COSName.getPDFName("AF"), associatedFiles);
            PDFormXObject outer = new PDFormXObject(document);
            outer.setBBox(new PDRectangle(100, 100));
            outer.setResources(new PDResources());
            try (PDFormContentStream cs = new PDFormContentStream(outer)) {
                cs.drawForm(inner);
            }
            try (PDPageContentStream cs = new PDPageContentStream(document, first, PDPageContentStream.AppendMode.APPEND, true)) {
                cs.drawForm(outer);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    @Test
    public void testWrite_publicOutput_baseRasterizedNoSourceObjects() throws Exception {
        // 准备参数：只用底图第 1 页（注释 /P 指向第 2 页、共用资源里有没用到的对象、用到的表单对象里嵌套带 AF 的对象），叠加文字
        AjPdfSystemFontFinder fontFinder = AjWordTestFixtures.requireSystemFont();
        JSONObject snapshot = snapshot(nestedAssociatedFileBasePdf(), new JSONObject[]{page("p-1", 1)},
                new JSONObject[][]{{text("t", "公开叠加 第{{page}}页", null)}});

        // 调用：公开输出
        byte[] pdf = AjPdfWriter.write(snapshot, null, null, fontFinder, true);
        // 断言：一页，尺寸同底图；底图（含可见注释）为一张 144 DPI 的图片，叠加的文字可检索，底图文字不再是文字
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertEquals(1, document.getNumberOfPages());
            PDPage page = document.getPage(0);
            assertEquals(595.28, page.getMediaBox().getWidth(), 0.01);
            assertEquals(1, imageCount(page));
            PDImageXObject image = (PDImageXObject) page.getResources().getXObject(page.getResources().getXObjectNames().iterator().next());
            assertEquals(Math.round(595.28 * 2), image.getWidth(), 1);
            String text = AjPdfImporterTest.text(document, 1);
            assertTrue(text.contains("公开叠加 第1页"), text);
            assertFalse(text.contains("BASE-1") || text.contains("NOTE-AP"), text);
            assertTrue(page.getAnnotations().isEmpty());
            // 断言：逐个对象检查，没有底图的任何原始内容、表单对象、关联文件
            int[] pageObjects = new int[1];
            String streams = allStreams(document, pageObjects);
            assertEquals(1, pageObjects[0]);
            for (String secret : Arrays.asList("BASE-1", "BASE-2", "SECRET-FORM", "NOTE-AP", "HIDDEN-AP", "AF-PAYLOAD")) {
                assertFalse(streams.contains(secret), secret);
            }
            assertFalse(anyObjectHasKey(document, COSName.getPDFName("AF")));
            assertFalse(anyObjectHasKey(document, COSName.EF));
            for (COSName name : page.getResources().getXObjectNames()) {
                assertFalse(page.getResources().getXObject(name) instanceof PDFormXObject);
            }
        }
    }

    @Test
    public void testWrite_publicOutput_rawBoxesSameAsImport() throws Exception {
        // 准备参数：页面框 [0 0 600 800]、裁剪框 [0 0 599.99001 800]（原始十进制文本，差 0.00999；单精度会算成 0.010009…），
        // 第 2 页旋转 360.0；经服务端导入（去掉活动内容后重新保存）得到快照
        byte[] file = AjPdfImporterTest.edit(document -> {
            document.getPage(0).getCOSObject().setItem(COSName.MEDIA_BOX, AjPdfImporterTest.box("0", "0", "600", "800"));
            document.getPage(0).getCOSObject().setItem(COSName.CROP_BOX, AjPdfImporterTest.box("0", "0", "599.99001", "800"));
            document.getPage(1).getCOSObject().setItem(COSName.ROTATE, new COSFloat("360.0"));
        });
        JSONObject imported = AjPdfImporter.read(file, "a.pdf").getSnapshot();

        // 调用：匿名分享输出（底图栅格化）
        byte[] sharePdf = AjPdfWriter.write(imported, null, null, NO_FONT, true);
        // 断言：同导入接受，不因单精度误差按裁剪拒绝
        try (PDDocument document = Loader.loadPDF(sharePdf)) {
            assertEquals(2, document.getNumberOfPages());
            assertEquals(600, document.getPage(0).getMediaBox().getWidth(), 0.01);
            assertEquals(0, document.getPage(1).getRotation());
        }

        // 准备参数：裁剪框 599.98999（确实裁掉 0.01001pt）、旋转 45°（PDPage#getRotation 会当 0）的底图，
        // 不经导入直接作为快照底图（同导入收紧前保存的快照）
        byte[] stale = AjPdfImporterTest.edit(document -> {
            document.getPage(0).getCOSObject().setItem(COSName.MEDIA_BOX, AjPdfImporterTest.box("0", "0", "600", "800"));
            document.getPage(0).getCOSObject().setItem(COSName.CROP_BOX, AjPdfImporterTest.box("0", "0", "599.98999", "800"));
            document.getPage(1).getCOSObject().setInt(COSName.ROTATE, 45);
        });
        JSONObject cropped = snapshot(stale, new JSONObject[]{page("p-1", 1)}, new JSONObject[][]{{}});
        JSONObject rotated = snapshot(stale, new JSONObject[]{page("p-1", 2)}, new JSONObject[][]{{}});

        // 调用，并断言异常：匿名输出照常拒绝，判定同导入
        assertServiceException(() -> AjPdfWriter.write(cropped, null, null, NO_FONT, true), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "底图第 1 页自带裁剪框（CropBox）：裁掉的内容仍在底图里，匿名分享暂不支持，请把底图裁好（或去掉裁剪）后重新导入");
        assertServiceException(() -> AjPdfWriter.write(rotated, null, null, NO_FONT, true), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "底图第 2 页带旋转（/Rotate 45）：匿名分享暂不支持，请把底图转正后重新导入");

        // 调用：后台输出
        byte[] croppedPdf = AjPdfWriter.write(cropped, null, null, NO_FONT);
        // 断言：照常（底图原样保留裁剪框）
        try (PDDocument document = Loader.loadPDF(croppedPdf)) {
            assertEquals(599.99, document.getPage(0).getCropBox().getWidth(), 0.01);
        }
    }

    @Test
    public void testWrite_savedBaseShiftedMediaBox_exportedAsBefore() throws Exception {
        // 准备参数：底图第 1 页页面框 [12 24 607 866]（原点不是 (0, 0)，导入已拒绝），不经导入直接作为快照底图（同导入收紧前保存的快照）
        byte[] base = AjPdfImporterTest.edit(document -> document.getPage(0).getCOSObject()
                .setItem(COSName.MEDIA_BOX, AjPdfImporterTest.box("12", "24", "607", "866")));
        JSONObject snapshot = snapshot(base, new JSONObject[]{page("p-1", 1)}, new JSONObject[][]{{}});

        // 调用：后台输出
        byte[] adminPdf = AjPdfWriter.write(snapshot, null, null, NO_FONT);
        // 断言：底图页原样保留页面框
        try (PDDocument document = Loader.loadPDF(adminPdf)) {
            PDRectangle mediaBox = document.getPage(0).getMediaBox();
            assertEquals(12, mediaBox.getLowerLeftX(), 0.01);
            assertEquals(24, mediaBox.getLowerLeftY(), 0.01);
            assertEquals(595, mediaBox.getWidth(), 0.01);
        }

        // 调用：匿名分享输出
        byte[] sharePdf = AjPdfWriter.write(snapshot, null, null, NO_FONT, true);
        // 断言：照常栅格化，不因原点报错，新页尺寸同底图页面框
        try (PDDocument document = Loader.loadPDF(sharePdf)) {
            PDPage page = document.getPage(0);
            assertEquals(1, document.getNumberOfPages());
            assertEquals(595, page.getMediaBox().getWidth(), 0.01);
            assertEquals(842, page.getMediaBox().getHeight(), 0.01);
            assertEquals(1, imageCount(page));
        }
    }

    @Test
    public void testWrite_publicOutput_cropAndRotationRejected() throws Exception {
        // 准备参数：底图第 1 页自带裁剪框、第 2 页带旋转
        byte[] base;
        try (PDDocument document = Loader.loadPDF(AjPdfImporterTest.basePdf(false))) {
            document.getPage(0).setCropBox(new PDRectangle(0, 0, 300, 300));
            document.getPage(1).setRotation(90);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            base = out.toByteArray();
        }
        JSONObject cropped = snapshot(base, new JSONObject[]{page("p-1", 1)}, new JSONObject[][]{{}});
        JSONObject rotated = snapshot(base, new JSONObject[]{page("p-1", 2)}, new JSONObject[][]{{}});

        // 调用，并断言异常：公开输出时底图自带裁剪框、旋转报错（裁掉、转走的部分与叠加坐标对不上）
        assertServiceException(() -> AjPdfWriter.write(cropped, null, null, NO_FONT, true), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "底图第 1 页自带裁剪框（CropBox）：裁掉的内容仍在底图里，匿名分享暂不支持，请把底图裁好（或去掉裁剪）后重新导入");
        assertServiceException(() -> AjPdfWriter.write(rotated, null, null, NO_FONT, true), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "底图第 2 页带旋转（/Rotate 90）：匿名分享暂不支持，请把底图转正后重新导入");

        // 调用：后台输出
        byte[] croppedPdf = AjPdfWriter.write(cropped, null, null, NO_FONT);
        byte[] rotatedPdf = AjPdfWriter.write(rotated, null, null, NO_FONT);
        // 断言：照常（底图原样保留裁剪框、旋转）
        try (PDDocument document = Loader.loadPDF(croppedPdf)) {
            assertEquals(300, document.getPage(0).getCropBox().getHeight(), 0.01);
        }
        try (PDDocument document = Loader.loadPDF(rotatedPdf)) {
            assertEquals(90, document.getPage(0).getRotation());
        }

        // 调用，并断言异常：公开输出时空白页的裁剪同样报错（裁掉的业务数据仍在文件里）；后台照常写裁剪框
        JSONObject blank = snapshot(null, new JSONObject[]{page("p-1", null).fluentPut("cropBox", new JSONObject()
                .fluentPut("left", 10).fluentPut("top", 20).fluentPut("width", 100).fluentPut("height", 50))}, new JSONObject[][]{{}});
        assertServiceException(() -> AjPdfWriter.write(blank, null, null, NO_FONT, true), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "第 1 页设置了裁剪（cropBox）：匿名分享不支持页面裁剪，裁掉的内容仍会留在文件里，请去掉裁剪");
        // 断言
        try (PDDocument document = Loader.loadPDF(AjPdfWriter.write(blank, null, null, NO_FONT))) {
            assertEquals(100, document.getPage(0).getCropBox().getWidth(), 0.01);
        }

        // 调用：公开输出没有底图时同后台（不渲染，叠加照常）
        JSONObject plain = snapshot(null, new JSONObject[]{page("p-1", null)}, new JSONObject[][]{{
                element("r", "shape").fluentPut("shapeType", "rect").fluentPut("fillColor", "#ff0000")}});
        try (PDDocument document = Loader.loadPDF(AjPdfWriter.write(plain, null, null, NO_FONT, true))) {
            assertEquals(0, imageCount(document.getPage(0)));
        }
    }

    @Test
    public void testPublicBaseDpi_limitPixels() {
        // 常规页面：144 DPI
        assertEquals(144f, AjPdfWriter.publicBaseDpi(1, 595.28f, 841.89f)); // A4
        assertEquals(144f, AjPdfWriter.publicBaseDpi(1, 1684f, 2384f)); // A1
        // 超大页面：降低分辨率，位图（按 PDFBox 的取整算）不超过像素上限
        float[][] sizes = {{14400, 14400}, {14400, 0.5f}, {0.5f, 14400}, {3e38f, 3e38f}, {3e38f, 1e-30f}, {1e-30f, 1e-30f}};
        for (float[] size : sizes) {
            float dpi = AjPdfWriter.publicBaseDpi(1, size[0], size[1]);
            assertTrue(dpi > 0 && dpi <= 144f, size[0] + "x" + size[1] + " dpi=" + dpi);
            float scale = dpi / 72f;
            long width = (long) Math.max(Math.floor(size[0] * scale), 1);
            long height = (long) Math.max(Math.floor(size[1] * scale), 1);
            assertTrue(width <= AjPdfWriter.PUBLIC_BASE_MAX_SIDE && height <= AjPdfWriter.PUBLIC_BASE_MAX_SIDE
                    && width * height <= AjPdfWriter.PUBLIC_BASE_MAX_PIXELS, size[0] + "x" + size[1] + " -> " + width + "x" + height);
        }
        assertTrue(AjPdfWriter.publicBaseDpi(1, 14400, 14400) > 20f); // 14400pt 见方约 20 DPI，不是降到不可用
        // 无效尺寸：报错
        float[][] invalid = {{0, 100}, {100, -1}, {Float.NaN, 100}, {100, Float.POSITIVE_INFINITY}};
        for (float[] size : invalid) {
            assertServiceException(() -> AjPdfWriter.publicBaseDpi(2, size[0], size[1]), AJ_PDF_TEMPLATE_UNSUPPORTED,
                    "底图第 2 页的页面尺寸（MediaBox）无效");
        }
    }

    @Test
    public void testWrite_basePageIndependent_noUnselectedPageData() throws Exception {
        // 准备参数：只用底图第 1 页（其注释的 /P 指向第 2 页，资源里有没用到的对象）
        JSONObject snapshot = snapshot(linkedBasePdf(), new JSONObject[]{page("p-1", 1)}, new JSONObject[][]{{}});

        // 调用：只画底图、注释外观，不需要字体
        byte[] pdf = AjPdfWriter.write(snapshot, null, null, NO_FONT);
        // 断言：只有一页；底图内容、可见注释的外观画进页面，隐藏注释不画；页面上不再有注释对象
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertEquals(1, document.getNumberOfPages());
            String text = AjPdfImporterTest.text(document, 1);
            assertTrue(text.contains("BASE-1") && text.contains("NOTE-AP"), text);
            assertFalse(text.contains("HIDDEN-AP"), text);
            assertTrue(document.getPage(0).getAnnotations().isEmpty());
            // 断言：文件里没有底图第 2 页、没用到的资源：逐个对象检查
            int[] pageObjects = new int[1];
            String streams = allStreams(document, pageObjects);
            assertEquals(1, pageObjects[0]);
            assertTrue(streams.contains("BASE-1"));
            assertFalse(streams.contains("BASE-2"));
            assertFalse(streams.contains("SECRET-FORM"));
            assertFalse(streams.contains("HIDDEN-AP"));
        }
    }

    @Test
    public void testWrite_sameBasePageTwice_overlaysIndependent() throws Exception {
        // 准备参数：底图第 1 页（拍平表单后内容流为数组）用在两页，各叠加不同的文字
        AjPdfSystemFontFinder fontFinder = AjWordTestFixtures.requireSystemFont();
        JSONObject snapshot = snapshot(AjPdfImporterTest.basePdf(true), new JSONObject[]{page("p-1", 1), page("p-2", 1)},
                new JSONObject[][]{{text("one", "第一份", null)}, {text("two", "第二份", null)}});

        // 调用
        byte[] pdf = AjPdfWriter.write(snapshot, null, null, fontFinder);
        // 断言：两页都有底图，叠加的文字互不串页
        try (PDDocument document = Loader.loadPDF(pdf)) {
            String first = AjPdfImporterTest.text(document, 1);
            String second = AjPdfImporterTest.text(document, 2);
            assertTrue(first.contains("BASE-1") && first.contains("第一份") && !first.contains("第二份"), first);
            assertTrue(second.contains("BASE-1") && second.contains("第二份") && !second.contains("第一份"), second);
        }
    }

    @Test
    public void testWrite_baseCropAndTableFirstRowRejected() throws Exception {
        // 调用，并断言异常：底图页的裁剪框裁掉了内容（裁掉的底图内容仍在文件里）
        JSONObject cropped = snapshot(AjPdfImporterTest.basePdf(false), new JSONObject[]{page("p-1", 2).fluentPut("cropBox",
                new JSONObject().fluentPut("left", 10).fluentPut("top", 20).fluentPut("width", 100).fluentPut("height", 50))},
                new JSONObject[][]{{}});
        assertServiceException(() -> AjPdfWriter.write(cropped, null, null, NO_FONT), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "第 1 页裁剪了底图页（cropBox）：裁剪只改变显示范围，裁掉的底图内容仍会留在导出文件里，请去掉裁剪，或把底图裁好后重新导入");

        // 准备参数：裁剪框覆盖整页，等于不裁剪
        JSONObject whole = snapshot(AjPdfImporterTest.basePdf(false), new JSONObject[]{page("p-1", 2).fluentPut("cropBox",
                new JSONObject().fluentPut("left", 0).fluentPut("top", 0).fluentPut("width", 300).fluentPut("height", 200))},
                new JSONObject[][]{{}});

        // 调用
        byte[] wholePdf = AjPdfWriter.write(whole, null, null, NO_FONT);
        // 断言：正常导出，不写裁剪框
        try (PDDocument document = Loader.loadPDF(wholePdf)) {
            assertEquals(300, document.getPage(0).getCropBox().getWidth(), 0.01);
            assertFalse(document.getPage(0).getCOSObject().containsKey(COSName.CROP_BOX));
        }

        // 调用，并断言异常：表格高度放不下表头和一行（不再按 1 行算而压到下方元素）；贴近页面底部同样
        JSONObject columns = new JSONObject().fluentPut("header", "名称").fluentPut("field", "name");
        JSONObject low = element("tb", "table").fluentPut("columns", JSONArray.of(columns)).fluentPut("rows", JSONArray.of(JSONArray.of("A")));
        low.getJSONObject("transform").put("height", 40);
        JSONObject shortTable = snapshot(null, new JSONObject[]{page("p-1", null)}, new JSONObject[][]{{low}});
        assertServiceException(() -> AjPdfWriter.write(shortTable, null, null, NO_FONT), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "第 1 页的元素 tb（table） 的高度（或到页面底部的空间）放不下表头和一行数据，请加大表格高度或上移表格");
        // 断言
        JSONObject bottom = element("tb", "table").fluentPut("columns", JSONArray.of(columns)).fluentPut("rows", JSONArray.of(JSONArray.of("A")));
        bottom.getJSONObject("transform").fluentPut("top", 800).put("height", 200);
        JSONObject bottomTable = snapshot(null, new JSONObject[]{page("p-1", null)}, new JSONObject[][]{{bottom}});
        assertServiceException(() -> AjPdfWriter.write(bottomTable, null, null, NO_FONT), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "第 1 页的元素 tb（table） 的高度（或到页面底部的空间）放不下表头和一行数据，请加大表格高度或上移表格");
    }

}
