package cn.iocoder.yudao.module.report.framework.ajreport.core.pdf;

import cn.hutool.core.codec.Base64;
import com.alibaba.fastjson2.JSONObject;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSFloat;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentCatalog;
import org.apache.pdfbox.pdmodel.PDDocumentNameDictionary;
import org.apache.pdfbox.pdmodel.PDJavascriptNameTreeNode;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionJavaScript;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationText;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_PDF_IMPORT_FAILED;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjPdfImporter}、{@link AjPdfSanitizer} 的单元测试：用 PDFBox 现场生成底图 PDF，导入后读回快照与底图
 *
 * @author 芋道源码
 */
public class AjPdfImporterTest {

    /**
     * 生成两页的底图 PDF：第 1 页 A4，写 BASE-1；第 2 页 300 × 200，写 BASE-2
     *
     * @param activeContent 是否带活动内容：打开时执行的脚本、名称树脚本、嵌入附件、页面附加动作、链接、表单域（值 FORM-VALUE）、带动作的批注
     * @return PDF 文件内容
     */
    public static byte[] basePdf(boolean activeContent) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDType1Font helvetica = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDPage first = new PDPage(PDRectangle.A4);
            PDPage second = new PDPage(new PDRectangle(300, 200));
            document.addPage(first);
            document.addPage(second);
            writeText(document, first, helvetica, "BASE-1", 50, 780);
            writeText(document, second, helvetica, "BASE-2", 20, 150);
            if (activeContent) {
                PDDocumentCatalog catalog = document.getDocumentCatalog();
                // 1. 文档级：打开时执行的脚本、名称树脚本、嵌入附件
                catalog.setOpenAction(new PDActionJavaScript("app.alert('open')"));
                PDDocumentNameDictionary names = new PDDocumentNameDictionary(catalog);
                PDJavascriptNameTreeNode javascript = new PDJavascriptNameTreeNode();
                javascript.setNames(Collections.singletonMap("init", new PDActionJavaScript("app.alert('init')")));
                names.setJavascript(javascript);
                names.getCOSObject().setItem(COSName.EMBEDDED_FILES, new COSDictionary());
                catalog.setNames(names);
                // 2. 页面：附加动作、链接、带动作的批注
                first.getCOSObject().setItem(COSName.AA, new COSDictionary());
                PDAnnotationLink link = new PDAnnotationLink();
                link.setRectangle(new PDRectangle(50, 700, 100, 20));
                PDActionURI uri = new PDActionURI();
                uri.setURI("https://example.com");
                link.setAction(uri);
                PDAnnotationText note = new PDAnnotationText();
                note.setRectangle(new PDRectangle(10, 10, 20, 20));
                note.getCOSObject().setItem(COSName.A, new PDActionJavaScript("app.alert('note')"));
                first.getAnnotations().add(link);
                first.getAnnotations().add(note);
                // 3. 表单域：值 FORM-VALUE，拍平后成为页面内容
                PDAcroForm form = new PDAcroForm(document);
                catalog.setAcroForm(form);
                PDResources resources = new PDResources();
                resources.put(COSName.HELV, helvetica);
                form.setDefaultResources(resources);
                form.setDefaultAppearance("/Helv 10 Tf 0 g");
                PDTextField field = new PDTextField(form);
                field.setPartialName("customer");
                form.getFields().add(field);
                PDAnnotationWidget widget = field.getWidgets().get(0);
                widget.setRectangle(new PDRectangle(50, 600, 200, 20));
                widget.setPage(first);
                first.getAnnotations().add(widget);
                field.setValue("FORM-VALUE");
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    private static void writeText(PDDocument document, PDPage page, PDType1Font font, String text, float x, float y) throws IOException {
        try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
            cs.beginText();
            cs.setFont(font, 12);
            cs.newLineAtOffset(x, y);
            cs.showText(text);
            cs.endText();
        }
    }

    /**
     * 快照里底图的 PDF 内容
     */
    public static byte[] baseOf(JSONObject snapshot) {
        String dataUri = snapshot.getJSONObject("sourceDocumentRef").getString("dataUri");
        return Base64.decode(dataUri.substring(dataUri.indexOf(',') + 1));
    }

    @Test
    public void testRead_snapshotSameShapeAsBrowserImport() throws Exception {
        // 调用：导入干净的两页 PDF
        AjPdfImporter.Result result = AjPdfImporter.read(basePdf(false), "发票.pdf");
        // 断言：快照的 schema、名称、底图引用
        JSONObject snapshot = result.getSnapshot();
        assertEquals(2, result.getPageCount());
        assertTrue(result.getWarnings().isEmpty());
        assertEquals("univer-pdf-unit", snapshot.getString("schema"));
        assertEquals(1, snapshot.getIntValue("schemaVersion"));
        assertTrue(snapshot.getString("id").matches("pdf-[A-Za-z0-9]{6}"), snapshot.getString("id"));
        assertEquals(1, snapshot.getIntValue("rev"));
        assertEquals("发票", snapshot.getString("name"));
        JSONObject source = snapshot.getJSONObject("sourceDocumentRef");
        assertTrue(source.getString("id").startsWith("src-"));
        assertEquals("发票.pdf", source.getString("fileName"));
        assertEquals("application/pdf", source.getString("mimeType"));
        assertEquals(2, source.getIntValue("pageCount"));
        assertTrue(source.getString("dataUri").startsWith("data:application/pdf;base64,"));
        // 断言：每页对应底图的一页，尺寸为 MediaBox，顺序同底图；document.pageSize 为第一页
        JSONObject document = snapshot.getJSONObject("document");
        List<String> pageOrder = document.getJSONArray("pageOrder").toJavaList(String.class);
        assertEquals(2, pageOrder.size());
        JSONObject first = document.getJSONObject("pages").getJSONObject(pageOrder.get(0));
        JSONObject second = document.getJSONObject("pages").getJSONObject(pageOrder.get(1));
        assertEquals(pageOrder.get(0), first.getString("id"));
        assertEquals("Page 1", first.getString("title"));
        assertEquals(1, first.getIntValue("sourcePageNumber"));
        assertEquals(595.28, first.getJSONObject("pageSize").getDoubleValue("width"), 0.001);
        assertEquals(841.89, first.getJSONObject("pageSize").getDoubleValue("height"), 0.001);
        assertEquals("CUSTOM", first.getJSONObject("pageSize").getString("preset"));
        assertEquals("#ffffff", first.getString("backgroundColor"));
        assertEquals(2, second.getIntValue("sourcePageNumber"));
        assertEquals(300, second.getJSONObject("pageSize").getDoubleValue("width"), 0.001);
        assertEquals(200, second.getJSONObject("pageSize").getDoubleValue("height"), 0.001);
        assertEquals(595.28, document.getJSONObject("pageSize").getDoubleValue("width"), 0.001);
        // 断言：元素为空；资源、元数据为空对象
        assertTrue(snapshot.getJSONObject("editState").getJSONObject("elementsByPage").getJSONObject(pageOrder.get(0)).isEmpty());
        assertTrue(snapshot.getJSONObject("editState").getJSONObject("elementOrderByPage").getJSONArray(pageOrder.get(1)).isEmpty());
        assertTrue(snapshot.getJSONObject("resourceBindings").isEmpty());
        assertTrue(snapshot.getJSONObject("metadata").isEmpty());
        // 断言：底图读回两页，文字不变
        try (PDDocument base = Loader.loadPDF(baseOf(snapshot))) {
            assertEquals(2, base.getNumberOfPages());
            assertTrue(text(base, 1).contains("BASE-1"));
            assertTrue(text(base, 2).contains("BASE-2"));
        }
    }

    @Test
    public void testRead_activeContentRemovedFormFlattened() throws Exception {
        // 调用：导入带活动内容的 PDF
        AjPdfImporter.Result result = AjPdfImporter.read(basePdf(true), "active.pdf");
        // 断言：每类去掉、改动的内容各一条提示
        Map<String, Integer> warnings = new LinkedHashMap<>();
        result.getWarnings().forEach(warning -> {
            assertNotNull(warning.getMessage());
            warnings.put(warning.getCode(), warning.getCount());
        });
        assertEquals(1, warnings.get("REMOVED_OPEN_ACTION"));
        assertEquals(1, warnings.get("REMOVED_JAVASCRIPT"));
        assertEquals(1, warnings.get("REMOVED_EMBEDDED_FILES"));
        assertEquals(1, warnings.get("REMOVED_ADDITIONAL_ACTIONS"));
        assertEquals(1, warnings.get("FLATTENED_FORM"));
        assertEquals(1, warnings.get("REMOVED_ANNOTATIONS"));
        assertEquals(1, warnings.get("REMOVED_ANNOTATION_ACTIONS"));
        assertEquals(1, warnings.get("ANNOTATIONS_WITHOUT_APPEARANCE")); // 便笺没有外观，导出时不显示
        assertFalse(warnings.containsKey("REMOVED_FORM"));
        // 断言：底图里没有活动内容；表单值拍平成页面文字；批注保留、动作去掉
        try (PDDocument base = Loader.loadPDF(baseOf(result.getSnapshot()))) {
            COSDictionary catalog = base.getDocumentCatalog().getCOSObject();
            assertNull(catalog.getDictionaryObject(COSName.OPEN_ACTION));
            assertNull(catalog.getDictionaryObject(COSName.ACRO_FORM));
            COSDictionary names = (COSDictionary) catalog.getDictionaryObject(COSName.NAMES);
            assertFalse(names.containsKey(COSName.JAVA_SCRIPT));
            assertFalse(names.containsKey(COSName.EMBEDDED_FILES));
            PDPage first = base.getPage(0);
            assertFalse(first.getCOSObject().containsKey(COSName.AA));
            assertEquals(1, first.getAnnotations().size());
            assertEquals("Text", first.getAnnotations().get(0).getSubtype());
            assertFalse(first.getAnnotations().get(0).getCOSObject().containsKey(COSName.A));
            assertTrue(text(base, 1).contains("FORM-VALUE"), text(base, 1));
            assertTrue(text(base, 1).contains("BASE-1"));
        }
    }

    @Test
    public void testRead_associatedFilesMultimediaOutlineActionsRemoved() throws Exception {
        // 准备参数：文档、页面、页面图形对象的关联文件（AF），PDF 包，多媒体名称树；书签：GoTo、子书签上的脚本、外部链接
        byte[] pdf;
        try (PDDocument document = Loader.loadPDF(basePdf(false))) {
            PDDocumentCatalog catalog = document.getDocumentCatalog();
            COSName af = COSName.getPDFName("AF");
            catalog.getCOSObject().setItem(af, new COSArray());
            catalog.getCOSObject().setItem(COSName.getPDFName("Collection"), new COSDictionary());
            PDDocumentNameDictionary names = new PDDocumentNameDictionary(catalog);
            names.getCOSObject().setItem(COSName.getPDFName("Renditions"), new COSDictionary());
            catalog.setNames(names);
            PDPage first = document.getPage(0);
            first.getCOSObject().setItem(af, new COSArray());
            PDFormXObject form = new PDFormXObject(document);
            form.setBBox(new PDRectangle(10, 10));
            form.getCOSObject().setItem(af, new COSArray());
            first.getResources().add(form);
            PDDocumentOutline outline = new PDDocumentOutline();
            PDOutlineItem goTo = new PDOutlineItem();
            goTo.setTitle("第一页");
            PDActionGoTo goToAction = new PDActionGoTo();
            PDPageFitDestination destination = new PDPageFitDestination();
            destination.setPage(first);
            goToAction.setDestination(destination);
            goTo.setAction(goToAction);
            PDOutlineItem script = new PDOutlineItem();
            script.setTitle("脚本");
            script.setAction(new PDActionJavaScript("app.alert('x')"));
            goTo.addLast(script);
            PDOutlineItem uri = new PDOutlineItem();
            uri.setTitle("外链");
            PDActionURI uriAction = new PDActionURI();
            uriAction.setURI("https://example.com");
            uri.setAction(uriAction);
            outline.addLast(goTo);
            outline.addLast(uri);
            catalog.setDocumentOutline(outline);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            pdf = out.toByteArray();
        }

        // 调用
        AjPdfImporter.Result result = AjPdfImporter.read(pdf, "af.pdf");
        // 断言：提示
        Map<String, Integer> warnings = new LinkedHashMap<>();
        result.getWarnings().forEach(warning -> warnings.put(warning.getCode(), warning.getCount()));
        assertEquals(4, warnings.get("REMOVED_EMBEDDED_FILES")); // 文档 AF、PDF 包、页面 AF、图形对象 AF
        assertEquals(1, warnings.get("REMOVED_MULTIMEDIA"));
        assertEquals(2, warnings.get("REMOVED_OUTLINE_ACTIONS"));
        // 断言：底图里没有关联文件、PDF 包、多媒体；书签保留，GoTo 改为目标，其余动作去掉
        try (PDDocument base = Loader.loadPDF(baseOf(result.getSnapshot()))) {
            COSDictionary catalog = base.getDocumentCatalog().getCOSObject();
            assertFalse(catalog.containsKey(COSName.getPDFName("AF")));
            assertFalse(catalog.containsKey(COSName.getPDFName("Collection")));
            assertFalse(((COSDictionary) catalog.getDictionaryObject(COSName.NAMES)).containsKey(COSName.getPDFName("Renditions")));
            PDPage first = base.getPage(0);
            assertFalse(first.getCOSObject().containsKey(COSName.getPDFName("AF")));
            for (COSName name : first.getResources().getXObjectNames()) {
                assertFalse(first.getResources().getXObject(name).getCOSObject().containsKey(COSName.getPDFName("AF")));
            }
            PDOutlineItem goTo = base.getDocumentCatalog().getDocumentOutline().getFirstChild();
            assertEquals("第一页", goTo.getTitle());
            assertNull(goTo.getCOSObject().getDictionaryObject(COSName.A));
            assertNotNull(goTo.getCOSObject().getDictionaryObject(COSName.DEST));
            assertEquals("脚本", goTo.getFirstChild().getTitle());
            assertNull(goTo.getFirstChild().getCOSObject().getDictionaryObject(COSName.A));
            assertEquals("外链", goTo.getNextSibling().getTitle());
            assertNull(goTo.getNextSibling().getCOSObject().getDictionaryObject(COSName.A));
        }
    }

    @Test
    public void testRead_flattenFailed_reportedAsRemovedForm() throws Exception {
        // 准备参数：表单控件有外观、但没有位置（Rect），拍平时算不出外观的位置
        byte[] pdf;
        try (PDDocument document = Loader.loadPDF(basePdf(false))) {
            PDPage first = document.getPage(0);
            PDAcroForm form = new PDAcroForm(document);
            document.getDocumentCatalog().setAcroForm(form);
            PDTextField field = new PDTextField(form);
            field.setPartialName("broken");
            form.getFields().add(field);
            PDAnnotationWidget widget = field.getWidgets().get(0);
            PDAppearanceStream appearance = new PDAppearanceStream(document);
            appearance.setBBox(new PDRectangle(100, 20));
            PDAppearanceDictionary appearances = new PDAppearanceDictionary();
            appearances.setNormalAppearance(appearance);
            widget.setAppearance(appearances);
            widget.getCOSObject().removeItem(COSName.RECT);
            widget.setPage(first);
            first.getAnnotations().add(widget);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            pdf = out.toByteArray();
        }

        // 调用
        AjPdfImporter.Result result = AjPdfImporter.read(pdf, "broken.pdf");
        // 断言：如实提示拍平失败、表单去掉，不说成已拍平；控件注释去掉
        Map<String, Integer> warnings = new LinkedHashMap<>();
        result.getWarnings().forEach(warning -> warnings.put(warning.getCode(), warning.getCount()));
        assertEquals(1, warnings.get("REMOVED_FORM"), warnings.toString());
        assertFalse(warnings.containsKey("FLATTENED_FORM"), warnings.toString());
        try (PDDocument base = Loader.loadPDF(baseOf(result.getSnapshot()))) {
            assertNull(base.getDocumentCatalog().getCOSObject().getDictionaryObject(COSName.ACRO_FORM));
            assertTrue(base.getPage(0).getAnnotations().isEmpty());
        }
    }

    @Test
    public void testRead_ownerPasswordOnly_decrypted() throws Exception {
        // 准备参数：只有权限密码（打开不需要密码）的 PDF
        byte[] encrypted;
        try (PDDocument document = Loader.loadPDF(basePdf(false))) {
            StandardProtectionPolicy policy = new StandardProtectionPolicy("owner", "", new AccessPermission());
            policy.setEncryptionKeyLength(128);
            document.protect(policy);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            encrypted = out.toByteArray();
        }

        // 调用
        AjPdfImporter.Result result = AjPdfImporter.read(encrypted, null);
        // 断言：去掉加密并提示；文件名缺省
        assertEquals("DECRYPTED", result.getWarnings().get(0).getCode());
        assertEquals("imported.pdf", result.getSnapshot().getJSONObject("sourceDocumentRef").getString("fileName"));
        try (PDDocument base = Loader.loadPDF(baseOf(result.getSnapshot()))) {
            assertFalse(base.isEncrypted());
        }
    }

    @Test
    public void testRead_errors() throws Exception {
        // 调用，并断言异常：不是 PDF
        assertServiceException(() -> AjPdfImporter.read("hello".getBytes(StandardCharsets.UTF_8), "a.pdf"),
                AJ_PDF_IMPORT_FAILED, "不是 PDF 文件");

        // 调用，并断言异常：有打开密码
        byte[] encrypted;
        try (PDDocument document = Loader.loadPDF(basePdf(false))) {
            document.protect(new StandardProtectionPolicy("owner", "user", new AccessPermission()));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            encrypted = out.toByteArray();
        }
        assertServiceException(() -> AjPdfImporter.read(encrypted, "a.pdf"), AJ_PDF_IMPORT_FAILED, "PDF 设置了打开密码，请先去掉密码");

        // 调用，并断言异常：PDF 文件头之后内容损坏，由调用方统一提示
        assertThrows(IOException.class, () -> AjPdfImporter.read("%PDF-1.7\nbroken".getBytes(StandardCharsets.UTF_8), "a.pdf"));
    }

    @Test
    public void testRead_rotatedOrCroppedPages_rejectedLikeBrowserImport() throws Exception {
        // 准备参数：第 1 页自带裁剪框，第 2 页旋转 90°（这类底图后台导出可用，匿名分享无法渲染）
        byte[] rotatedCropped;
        try (PDDocument document = Loader.loadPDF(basePdf(false))) {
            document.getPage(0).setCropBox(new PDRectangle(0, 0, 300, 300));
            document.getPage(1).setRotation(90);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            rotatedCropped = out.toByteArray();
        }

        // 调用，并断言异常：同浏览器导入，一次列出全部不支持的页
        assertServiceException(() -> AjPdfImporter.read(rotatedCropped, "a.pdf"), AJ_PDF_IMPORT_FAILED,
                "第 1 页的裁剪框（CropBox）与页面框不一致、第 2 页带旋转（90°），暂不支持这类底图，请先把 PDF 转正、去掉裁剪（或重新打印为 PDF）后再导入");

        // 准备参数：旋转 -270°（等同 90°）；裁剪框与页面框一致、旋转 360° 的照常导入
        byte[] negative;
        byte[] fullCropFullTurn;
        try (PDDocument document = Loader.loadPDF(basePdf(false))) {
            document.getPage(1).setRotation(-270);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            negative = out.toByteArray();
            document.getPage(1).setRotation(360);
            document.getPage(0).setCropBox(new PDRectangle(PDRectangle.A4.getWidth(), PDRectangle.A4.getHeight()));
            out = new ByteArrayOutputStream();
            document.save(out);
            fullCropFullTurn = out.toByteArray();
        }

        // 调用，并断言异常
        assertServiceException(() -> AjPdfImporter.read(negative, "a.pdf"), AJ_PDF_IMPORT_FAILED,
                "第 2 页带旋转（90°），暂不支持这类底图，请先把 PDF 转正、去掉裁剪（或重新打印为 PDF）后再导入");
        // 断言
        assertEquals(2, AjPdfImporter.read(fullCropFullTurn, "a.pdf").getPageCount());
    }

    @Test
    public void testRead_rawPageBoxes_sameAsBrowserImport() throws Exception {
        String suffix = "，暂不支持这类底图，请先把 PDF 转正、去掉裁剪（或重新打印为 PDF）后再导入";
        // 1. 比页面大的裁剪框（PDPage#getCropBox 会裁到页面框而放过）、不是 90 倍数的旋转（PDPage#getRotation 会当 0）：拒绝
        byte[] expanded = edit(document -> {
            document.getPage(0).setCropBox(new PDRectangle(-10, -10, PDRectangle.A4.getWidth() + 20, PDRectangle.A4.getHeight() + 20));
            document.getPage(1).getCOSObject().setInt(COSName.ROTATE, 45);
        });
        assertServiceException(() -> AjPdfImporter.read(expanded, "a.pdf"), AJ_PDF_IMPORT_FAILED,
                "第 1 页的裁剪框（CropBox）与页面框不一致、第 2 页带旋转（45°）" + suffix);

        // 2. 从页面树根节点继承的旋转、裁剪框：按继承值比较；裁剪框与第 2 页的页面框相同，只有第 1 页不一致
        byte[] inherited = edit(document -> {
            COSDictionary root = document.getPages().getCOSObject();
            root.setInt(COSName.ROTATE, 90);
            root.setItem(COSName.CROP_BOX, new PDRectangle(300, 200).getCOSArray());
        });
        assertServiceException(() -> AjPdfImporter.read(inherited, "a.pdf"), AJ_PDF_IMPORT_FAILED,
                "第 1 页带旋转（90°）、第 1 页的裁剪框（CropBox）与页面框不一致、第 2 页带旋转（90°）" + suffix);

        // 3. 旋转不是数字、裁剪框不是 4 个数字：按格式不正确拒绝，不抛其他异常
        byte[] malformed = edit(document -> {
            document.getPage(0).getCOSObject().setItem(COSName.ROTATE, COSName.getPDFName("Ninety"));
            COSArray threeNumbers = new COSArray();
            threeNumbers.add(COSInteger.ZERO);
            threeNumbers.add(COSInteger.ZERO);
            threeNumbers.add(COSInteger.get(300));
            document.getPage(1).getCOSObject().setItem(COSName.CROP_BOX, threeNumbers);
        });
        assertServiceException(() -> AjPdfImporter.read(malformed, "a.pdf"), AJ_PDF_IMPORT_FAILED,
                "第 1 页的旋转（/Rotate）格式不正确、第 2 页的裁剪框（CropBox）格式不正确" + suffix);

        // 4. 照常导入：继承的旋转 360°、与页面框相同的裁剪框（误差小于 0.01pt）；缺失页面框时按缺省页面框，不报空指针
        byte[] accepted = edit(document -> {
            document.getPages().getCOSObject().setInt(COSName.ROTATE, 360);
            document.getPage(1).setCropBox(new PDRectangle(0.005f, 0, 300, 200.004f));
        });
        assertEquals(2, AjPdfImporter.read(accepted, "a.pdf").getPageCount());
        byte[] noMediaBox = edit(document -> document.getPage(1).getCOSObject().removeItem(COSName.MEDIA_BOX));
        assertEquals(2, AjPdfImporter.read(noMediaBox, "a.pdf").getPageCount());

        // 5. 文件里的十进制数字按原始文本取双精度值（同 pdf-lib），不按单精度：差 0.00999 的照常导入（单精度会算成 0.010009…），
        //    差 0.01001 的拒绝；360.0° 有效；带小数的旋转不会被舍成 90°
        byte[] nearEdge = edit(document -> {
            document.getPage(0).getCOSObject().setItem(COSName.MEDIA_BOX, box("0", "0", "600", "800"));
            document.getPage(0).getCOSObject().setItem(COSName.CROP_BOX, box("0", "0", "599.99001", "800"));
            document.getPage(1).getCOSObject().setItem(COSName.ROTATE, new COSFloat("360.0"));
        });
        assertEquals(2, AjPdfImporter.read(nearEdge, "a.pdf").getPageCount());
        byte[] overEdge = edit(document -> {
            document.getPage(0).getCOSObject().setItem(COSName.MEDIA_BOX, box("0", "0", "600", "800"));
            document.getPage(0).getCOSObject().setItem(COSName.CROP_BOX, box("0", "0", "599.98999", "800"));
            document.getPage(1).getCOSObject().setItem(COSName.ROTATE, new COSFloat("90.000001"));
        });
        assertServiceException(() -> AjPdfImporter.read(overEdge, "a.pdf"), AJ_PDF_IMPORT_FAILED,
                "第 1 页的裁剪框（CropBox）与页面框不一致、第 2 页带旋转（90.000001°）" + suffix);
    }

    @Test
    public void testRead_mediaBoxOrigin_sameAsBrowserImport() throws Exception {
        String suffix = "，暂不支持这类底图，请先把 PDF 转正、去掉裁剪（或重新打印为 PDF）后再导入";
        // 1. 页面框原点不是 (0, 0)：第 1 页自带（裁剪框与页面框相同），第 2 页从页面树根节点继承；同浏览器导入拒绝
        byte[] shifted = edit(document -> {
            document.getPage(0).getCOSObject().setItem(COSName.MEDIA_BOX, box("12", "24", "607", "866"));
            document.getPage(0).getCOSObject().setItem(COSName.CROP_BOX, box("12", "24", "607", "866"));
            document.getPage(1).getCOSObject().removeItem(COSName.MEDIA_BOX);
            document.getPages().getCOSObject().setItem(COSName.MEDIA_BOX, box("0", "-10", "300", "190"));
        });
        assertServiceException(() -> AjPdfImporter.read(shifted, "a.pdf"), AJ_PDF_IMPORT_FAILED,
                "第 1 页的页面框（MediaBox）原点不是 (0, 0)、第 2 页的页面框（MediaBox）原点不是 (0, 0)" + suffix);

        // 2. 误差 0.01pt 以内照常导入（同浏览器，等于 0.01 不拒绝），超过的拒绝
        byte[] nearOrigin = edit(document -> document.getPage(0).getCOSObject()
                .setItem(COSName.MEDIA_BOX, box("0.01", "-0.01", "595", "842")));
        assertEquals(2, AjPdfImporter.read(nearOrigin, "a.pdf").getPageCount());
        byte[] overOrigin = edit(document -> document.getPage(0).getCOSObject()
                .setItem(COSName.MEDIA_BOX, box("0.01001", "0", "595", "842")));
        assertServiceException(() -> AjPdfImporter.read(overOrigin, "a.pdf"), AJ_PDF_IMPORT_FAILED,
                "第 1 页的页面框（MediaBox）原点不是 (0, 0)" + suffix);
    }

    /**
     * 按 PDF 里的数字文本组装框：带小数点的为 COSFloat（保留原始文本），其余为 COSInteger
     */
    static COSArray box(String... values) throws IOException {
        COSArray array = new COSArray();
        for (String value : values) {
            array.add(value.contains(".") ? new COSFloat(value) : COSInteger.get(Long.parseLong(value)));
        }
        return array;
    }

    /**
     * 在 {@link #basePdf(boolean)} 上修改后重新保存
     */
    static byte[] edit(PdfEditor editor) throws IOException {
        try (PDDocument document = Loader.loadPDF(basePdf(false))) {
            editor.accept(document);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    interface PdfEditor {

        void accept(PDDocument document) throws IOException;

    }

    static String text(PDDocument document, int page) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(page);
        stripper.setEndPage(page);
        return stripper.getText(document);
    }

}
