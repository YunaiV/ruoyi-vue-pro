package cn.iocoder.yudao.module.exam.framework.pdf.core;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.resource.ResourceUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateDO;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateBackgroundEnum;
import cn.iocoder.yudao.module.exam.framework.pdf.config.ExamCertificateProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.CERTIFICATE_PDF_FONT_INVALID;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.CERTIFICATE_PDF_FONT_NOT_FOUND;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.CERTIFICATE_PDF_GLYPH_MISSING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link ExamCertificatePdfRenderer} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamCertificatePdfRendererTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ExamCertificatePdfRenderer renderer;

    @Spy
    private ExamCertificateProperties certificateProperties = new ExamCertificateProperties();
    @Mock
    private FileApi fileApi;

    @Test
    public void testBackground() throws IOException {
        // 调用，并断言：底图存在，且为 A4 横版比例、无透明通道、可直接嵌入 PDF
        for (String key : ExamCertificateBackgroundEnum.ARRAYS) {
            byte[] bytes = ResourceUtil.readBytes("exam/certificate/" + key + ".png");
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            assertEquals(3508, image.getWidth());
            assertEquals(2480, image.getHeight());
            assertFalse(image.getColorModel().hasAlpha());
            try (PDDocument document = new PDDocument()) {
                PDImageXObject.createFromByteArray(document, bytes, key);
            }
        }
    }

    @Test
    public void testRender_success() throws IOException {
        assumeSystemFont();
        // 每个底图都使用内置的固定排版
        for (String key : ExamCertificateBackgroundEnum.ARRAYS) {
            // 准备参数
            ExamCertificateDO certificate = buildCertificate();
            certificate.getTemplateSnapshot().setBackgroundKey(key);

            // 调用
            byte[] content = renderer.render(certificate, ResourceUtil.readBytes("exam/certificate/background-1.png"));
            // 断言
            try (PDDocument document = Loader.loadPDF(content)) {
                assertEquals(1, document.getNumberOfPages());
                assertEquals(841.89, document.getPage(0).getMediaBox().getWidth(), 0.1);
                assertEquals(595.28, document.getPage(0).getMediaBox().getHeight(), 0.1);
                String text = new PDFTextStripper().getText(document);
                assertTrue(text.contains("张三"), text);
                assertTrue(text.contains("安全生产考核"), text);
                assertTrue(text.contains("成绩：89.5 分"), text);
                assertTrue(text.contains("证书编号：SAFE20261224000001"), text);
                assertTrue(text.contains("芋道科技"), text);
                assertTrue(text.contains("颁发日期：2026-12-24"), text);
                assertTrue(text.contains("有效期至：2027-12-24"), text);
            }
        }
    }

    @Test
    public void testRender_permanent() throws IOException {
        assumeSystemFont();
        // 准备参数：永久有效
        ExamCertificateDO certificate = buildCertificate().setExpireTime(null);

        // 调用
        byte[] content = renderer.render(certificate, null);
        // 断言
        try (PDDocument document = Loader.loadPDF(content)) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("颁发日期：2026-12-24"), text);
            assertFalse(text.contains("有效期至"), text);
        }
    }

    @Test
    public void testRender_longText() throws IOException {
        assumeSystemFont();
        // 准备参数：考试名称过长，并且包含换行
        ExamCertificateDO certificate = buildCertificate().setExamName(StrUtil.repeat("安全\n考核", 60));

        // 调用
        byte[] content = renderer.render(certificate, null);
        // 断言：缩小到最小字号后仍然超出，使用省略号截断
        try (PDDocument document = Loader.loadPDF(content)) {
            assertTrue(new PDFTextStripper().getText(document).contains("…"));
        }
    }

    @Test
    public void testRender_sealInvalid() throws IOException {
        assumeSystemFont();
        // 调用：印章内容损坏
        byte[] content = renderer.render(buildCertificate(), new byte[]{1, 2, 3});
        // 断言：不影响证书
        try (PDDocument document = Loader.loadPDF(content)) {
            assertEquals(1, document.getNumberOfPages());
        }
    }

    @Test
    public void testRender_glyphMissing() {
        assumeSystemFont();
        // 准备参数：私有区字符，字体中不存在
        ExamCertificateDO certificate = buildCertificate().setUserName("张\uE8A5");

        // 调用，并断言异常
        assertServiceException(() -> renderer.render(certificate, null), CERTIFICATE_PDF_GLYPH_MISSING, "\uE8A5");
        assertServiceException(() -> renderer.validate(Collections.singletonList(certificate)),
                CERTIFICATE_PDF_GLYPH_MISSING, "\uE8A5");
    }

    @Test
    public void testRender_fontInvalid(@TempDir File tempDir) {
        // 准备参数：配置的字体文件存在，但不是字体
        File file = FileUtil.writeUtf8String("不是字体", new File(tempDir, "invalid.ttf"));
        certificateProperties.setPdfFontPath(file.getAbsolutePath());

        // 调用，并断言异常：直接报错，不会改用系统字体
        ServiceException ex = assertThrows(ServiceException.class, () -> renderer.render(buildCertificate(), null));
        // 断言：错误码
        assertEquals(CERTIFICATE_PDF_FONT_INVALID.getCode(), ex.getCode());
    }

    @Test
    public void testRender_fontNotExists() {
        assumeSystemFont();
        // 准备参数：配置的字体文件不存在
        certificateProperties.setPdfFontPath("/not-exists/font.ttf");

        // 调用，并断言：改用系统字体
        assertTrue(renderer.render(buildCertificate(), null).length > 0);
    }

    @Test
    public void testGetSealContent() {
        // mock 方法
        byte[] content = new byte[]{1};
        when(fileApi.getFileContentByUrl(eq("https://127.0.0.1/seal.png"), anyLong())).thenReturn(content);

        // 调用，并断言
        assertEquals(content, renderer.getSealContent("https://127.0.0.1/seal.png"));
        assertNull(renderer.getSealContent(""));
        assertNull(renderer.getSealContent("https://127.0.0.1/other.png"));
    }

    /**
     * 没有安装中文字体的环境，无法渲染，跳过测试
     */
    private void assumeSystemFont() {
        boolean exists = true;
        try (PDDocument document = new PDDocument();
             ExamPdfFont ignored = ExamPdfFontLoader.load(document, null)) {
            assertFalse(document.isEncrypted());
        } catch (ServiceException ex) {
            assertEquals(CERTIFICATE_PDF_FONT_NOT_FOUND.getCode(), ex.getCode());
            exists = false;
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        assumeTrue(exists, "没有可用的系统中文字体");
    }

    private ExamCertificateDO buildCertificate() {
        return new ExamCertificateDO().setId(1L).setCertificateNo("SAFE20261224000001").setUserName("张三")
                .setExamName("安全生产考核").setFinalScore(new BigDecimal("89.50"))
                .setIssueTime(LocalDateTime.of(2026, 12, 24, 10, 0)).setExpireTime(LocalDateTime.of(2027, 12, 24, 23, 59))
                .setTemplateSnapshot(new ExamCertificateDO.TemplateSnapshot().setOrganizationName("芋道科技")
                        .setBackgroundKey(ExamCertificateBackgroundEnum.CLASSIC.getKey()));
    }

}
