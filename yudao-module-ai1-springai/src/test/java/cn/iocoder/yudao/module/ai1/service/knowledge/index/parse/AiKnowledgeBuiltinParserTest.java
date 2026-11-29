package cn.iocoder.yudao.module.ai1.service.knowledge.index.parse;

import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeDocumentParseRespBO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.poi.sl.usermodel.PictureData;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.util.Units;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiKnowledgeBuiltinParser} 的单元测试：用 PDFBox / POI 现场生成 PDF、DOCX、PPTX 验证内嵌图提取
 *
 * @author 芋道源码
 */
public class AiKnowledgeBuiltinParserTest {

    private static final long MAX_BYTES = 10L * 1024 * 1024;

    /**
     * 生成带噪点的图片（避免被压缩到极小，也避免不同图片内容相同）
     */
    private static byte[] png(int size, int seed) throws Exception {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(seed * 40 % 256, seed * 90 % 256, seed * 150 % 256));
        g.fillRect(0, 0, size, size);
        g.setColor(Color.WHITE);
        g.drawLine(0, 0, size, size * seed % size);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    // ========== PDF ==========

    private static byte[] pdf(int[] sizes) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // 每页放一张图；sizes 里相同的 seed 会放入内容相同的图，用来验证去重
            for (int i = 0; i < sizes.length; i++) {
                PDPage page = new PDPage();
                document.addPage(page);
                int seed = sizes[i] > 0 ? sizes[i] : 1;
                PDImageXObject image = PDImageXObject.createFromByteArray(document, png(Math.max(sizes[i], 10) * 8, seed), "img" + i);
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    stream.drawImage(image, 50, 400, 100, 100);
                }
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    @Test
    public void testExtractImages_pdf_pageNumbersAndPageCount() throws Exception {
        byte[] bytes = pdf(new int[]{10, 11, 12}); // 80、88、96 像素，都大于最小尺寸

        AiKnowledgeBuiltinParser.ExtractedImages result = AiKnowledgeBuiltinParser.extractImages("a.pdf", bytes, 100, MAX_BYTES);

        assertEquals(3, result.pageCount);
        assertEquals(3, result.images.size());
        assertEquals(0, result.skipped);
        for (int i = 0; i < 3; i++) {
            AiKnowledgeDocumentParseRespBO.Image image = result.images.get(i);
            assertEquals(i + 1, image.getPageNo());
            assertEquals(i + 1, image.getSort());
            assertEquals("image/png", image.getMimeType());
            assertNotNull(ImageIO.read(new ByteArrayInputStream(image.getBytes())), "输出应是合法图片");
        }
    }

    @Test
    public void testExtractImages_pdf_countLimitAndSizeLimit() throws Exception {
        byte[] bytes = pdf(new int[]{10, 11, 12});

        AiKnowledgeBuiltinParser.ExtractedImages limited = AiKnowledgeBuiltinParser.extractImages("a.pdf", bytes, 2, MAX_BYTES);
        assertEquals(2, limited.images.size());
        assertEquals(1, limited.skipped);

        AiKnowledgeBuiltinParser.ExtractedImages tooBig = AiKnowledgeBuiltinParser.extractImages("a.pdf", bytes, 100, 10);
        assertTrue(tooBig.images.isEmpty());
        assertEquals(3, tooBig.skipped);
    }

    @Test
    public void testExtractImages_pdf_dedupSameImageAcrossPages() throws Exception {
        byte[] bytes = pdf(new int[]{10, 10, 12}); // 前两页是同一张图（例如页眉 Logo）

        AiKnowledgeBuiltinParser.ExtractedImages result = AiKnowledgeBuiltinParser.extractImages("a.pdf", bytes, 100, MAX_BYTES);

        assertEquals(2, result.images.size());
    }

    // ========== DOCX ==========

    @Test
    public void testExtractImages_docx_sectionAndCaption() throws Exception {
        byte[] bytes;
        try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFParagraph heading = document.createParagraph();
            heading.setStyle("Heading1");
            heading.createRun().setText("2.3 证照管理");
            XWPFParagraph pic1 = document.createParagraph();
            addPicture(pic1.createRun(), png(100, 1));
            document.createParagraph().createRun().setText("图 5 合格证列表");
            XWPFParagraph pic2 = document.createParagraph();
            addPicture(pic2.createRun(), png(100, 2));
            document.createParagraph().createRun().setText("这是一段普通正文，不是图注");
            document.write(out);
            bytes = out.toByteArray();
        }

        AiKnowledgeBuiltinParser.ExtractedImages result = AiKnowledgeBuiltinParser.extractImages("a.docx", bytes, 100, MAX_BYTES);

        assertEquals(2, result.images.size());
        AiKnowledgeDocumentParseRespBO.Image first = result.images.get(0);
        assertEquals("2.3 证照管理", first.getSectionTitle());
        assertEquals("图 5 合格证列表", first.getCaption());
        assertEquals("图 5", first.getFigureNo());
        assertEquals("合格证列表", first.getFigureTitle());
        assertNull(first.getPageNo(), "DOCX 没有可靠分页");
        AiKnowledgeDocumentParseRespBO.Image second = result.images.get(1);
        assertNull(second.getCaption(), "普通正文不能被当成图注");
        assertEquals("2.3 证照管理", second.getSectionTitle());
        assertEquals("image/png", first.getMimeType());
    }

    private static void addPicture(XWPFRun run, byte[] png) throws Exception {
        run.addPicture(new ByteArrayInputStream(png), org.apache.poi.xwpf.usermodel.Document.PICTURE_TYPE_PNG, "p.png",
                Units.toEMU(50), Units.toEMU(50));
    }

    // ========== PPTX ==========

    @Test
    public void testExtractImages_pptx_slideNumbers() throws Exception {
        byte[] bytes;
        try (XMLSlideShow slideShow = new XMLSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            slideShow.createSlide(); // 第 1 页：无图
            XSLFSlide slide = slideShow.createSlide();
            slide.createPicture(slideShow.addPicture(png(100, 3), PictureData.PictureType.PNG));
            slideShow.write(out);
            bytes = out.toByteArray();
        }

        AiKnowledgeBuiltinParser.ExtractedImages result = AiKnowledgeBuiltinParser.extractImages("a.pptx", bytes, 100, MAX_BYTES);

        assertEquals(2, result.pageCount);
        assertEquals(1, result.images.size());
        assertEquals(2, result.images.get(0).getPageNo());
    }

    // ========== 其它 ==========

    @Test
    public void testExtractImages_unsupportedTypeAndBrokenFile_returnEmpty() {
        assertTrue(AiKnowledgeBuiltinParser.extractImages("a.txt", "hello".getBytes(StandardCharsets.UTF_8), 100, MAX_BYTES).images.isEmpty());
        assertTrue(AiKnowledgeBuiltinParser.extractImages("a.doc", new byte[]{1, 2, 3}, 100, MAX_BYTES).images.isEmpty());
        // 损坏的 PDF：提图失败不抛异常，不影响正文入库
        assertTrue(AiKnowledgeBuiltinParser.extractImages("a.pdf", new byte[]{1, 2, 3}, 100, MAX_BYTES).images.isEmpty());
        assertTrue(AiKnowledgeBuiltinParser.extractImages("noext", new byte[]{1}, 100, MAX_BYTES).images.isEmpty());
    }

    @Test
    public void testReadText_tika() {
        String text = AiKnowledgeBuiltinParser.readText("第一行\n第二行".getBytes(StandardCharsets.UTF_8));

        assertTrue(text.contains("第一行") && text.contains("第二行"));
    }

    @Test
    public void testBuildResult() {
        AiKnowledgeBuiltinParser.ExtractedImages extracted = new AiKnowledgeBuiltinParser.ExtractedImages();
        extracted.pageCount = 3;
        extracted.images.add(new AiKnowledgeDocumentParseRespBO.Image());

        assertEquals(3, AiKnowledgeBuiltinParser.buildResult("t", extracted).getPageCount());
        assertEquals(1, AiKnowledgeBuiltinParser.buildResult("t", extracted).getImages().size());
        assertTrue(AiKnowledgeBuiltinParser.buildResult("t", null).getImages().isEmpty());
        assertEquals("t", AiKnowledgeBuiltinParser.buildResult("t", null).getContent());
        List<AiKnowledgeDocumentParseRespBO.Image> images = AiKnowledgeBuiltinParser.buildResult("t", null).getImages();
        assertNotNull(images);
    }

}
