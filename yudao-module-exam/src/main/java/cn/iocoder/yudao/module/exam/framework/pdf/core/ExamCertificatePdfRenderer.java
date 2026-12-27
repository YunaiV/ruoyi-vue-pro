package cn.iocoder.yudao.module.exam.framework.pdf.core;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.resource.ResourceUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateDO;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateBackgroundEnum;
import cn.iocoder.yudao.module.exam.framework.pdf.config.ExamCertificateProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.CERTIFICATE_PDF_FAILED;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.CERTIFICATE_PDF_GLYPH_MISSING;

/**
 * 证书 PDF 渲染器：A4 横版，按底图标识使用内置的固定排版，依次绘制底图、印章与文字
 *
 * 使用颁发时冻结的模板快照，因此修改模板不影响已颁发的证书
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class ExamCertificatePdfRenderer {

    /**
     * 印章文件的大小上限
     */
    public static final int SEAL_MAX_BYTES = 200 * 1024;

    private static final PDRectangle PAGE_SIZE = new PDRectangle(
            PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
    private static final String BACKGROUND_PATH = "exam/certificate/{}.png";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final String ELLIPSIS = "…";
    /**
     * 文字超出最大宽度时，字号逐级缩小的下限；仍然超出时截断
     */
    private static final int MIN_FONT_SIZE = 8;
    private static final float PERCENT = 100f;

    // ========== 固定排版；坐标为左上角原点的百分比 ==========

    /**
     * 每个底图对应的主题色，用于持证人姓名
     */
    private static final Map<String, Color> THEME_COLORS = Map.of(
            ExamCertificateBackgroundEnum.CLASSIC.getKey(), new Color(0x1C427E),
            ExamCertificateBackgroundEnum.ENTERPRISE.getKey(), new Color(0x8C1C1C),
            ExamCertificateBackgroundEnum.TECHNOLOGY.getKey(), new Color(0x0F4C81));
    private static final Color TEXT_COLOR = new Color(0x333333);
    private static final Color SECONDARY_TEXT_COLOR = new Color(0x666666);
    /**
     * 印章的左上角坐标与宽度；位于发证机构、颁发日期的下层
     */
    private static final float SEAL_X = 69.5f;
    private static final float SEAL_Y = 73f;
    private static final float SEAL_WIDTH = 11f;

    /**
     * 预置底图内容缓存，避免批量打包时重复读取磁盘
     */
    private final Map<String, byte[]> backgroundCache = new ConcurrentHashMap<>();

    @Resource
    private ExamCertificateProperties certificateProperties;
    @Resource
    private FileApi fileApi;

    /**
     * 预检字体可用，且包含证书的全部字符；用于打包下载前，提前发现问题
     *
     * @param certificates 证书列表
     */
    public void validate(Collection<ExamCertificateDO> certificates) {
        try (PDDocument document = new PDDocument();
             ExamPdfFont font = loadFont(document)) {
            for (ExamCertificateDO certificate : certificates) {
                validateGlyph(font, buildTextList(certificate));
            }
        } catch (IOException ex) {
            throw buildFailedException(null, ex);
        }
    }

    /**
     * 渲染证书
     *
     * @param certificate 证书
     * @param sealContent 印章的 PNG 内容；为空时不绘制印章
     * @return PDF 内容
     */
    public byte[] render(ExamCertificateDO certificate, byte[] sealContent) {
        String backgroundKey = certificate.getTemplateSnapshot().getBackgroundKey();
        try (PDDocument document = new PDDocument();
             ExamPdfFont font = loadFont(document);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            List<Text> texts = buildTextList(certificate);
            validateGlyph(font, texts);
            PDPage page = new PDPage(PAGE_SIZE);
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                // 1. 底图；标识来自枚举，不接收外部路径
                byte[] backgroundBytes = backgroundCache.computeIfAbsent(backgroundKey,
                        key -> ResourceUtil.readBytes(StrUtil.format(BACKGROUND_PATH, key)));
                PDImageXObject background = PDImageXObject.createFromByteArray(document, backgroundBytes, backgroundKey);
                content.drawImage(background, 0, 0, PAGE_SIZE.getWidth(), PAGE_SIZE.getHeight());
                // 2. 印章；先于文字绘制，避免遮挡发证机构与颁发日期
                drawSeal(document, content, sealContent);
                // 3. 文字
                for (Text text : texts) {
                    drawText(content, font, text);
                }
            }
            document.getDocumentInformation().setTitle(certificate.getCertificateNo());
            // 保存时才写入用到的字形，因此字体需要在保存后关闭
            document.save(output);
            return output.toByteArray();
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw buildFailedException(certificate, ex);
        }
    }

    /**
     * 查询印章内容；只读取系统中已登记的文件，不访问外部地址
     *
     * @param sealUrl 印章地址
     * @return 印章内容；读取失败时返回 null，证书不绘制印章
     */
    public byte[] getSealContent(String sealUrl) {
        if (StrUtil.isBlank(sealUrl)) {
            return null;
        }
        byte[] content = fileApi.getFileContentByUrl(sealUrl, SEAL_MAX_BYTES);
        if (content == null) {
            log.warn("[getSealContent][印章({}) 读取失败，证书不绘制印章]", sealUrl);
        }
        return content;
    }

    private ExamPdfFont loadFont(PDDocument document) {
        return ExamPdfFontLoader.load(document, certificateProperties.getPdfFontPath());
    }

    private List<Text> buildTextList(ExamCertificateDO certificate) {
        ExamCertificateDO.TemplateSnapshot template = certificate.getTemplateSnapshot();
        String score = "成绩：" + certificate.getFinalScore().stripTrailingZeros().toPlainString() + " 分";
        String issueDate = "颁发日期：" + DATE_FORMATTER.format(certificate.getIssueTime());
        if (certificate.getExpireTime() != null) {
            issueDate += "  有效期至：" + DATE_FORMATTER.format(certificate.getExpireTime());
        }
        Color themeColor = THEME_COLORS.getOrDefault(template.getBackgroundKey(), TEXT_COLOR);
        return Arrays.asList(
                new Text(certificate.getUserName(), 50, 45, 36, 70, true, themeColor),
                new Text(certificate.getExamName(), 50, 57, 20, 70, true, TEXT_COLOR),
                new Text(score, 50, 65, 16, 70, true, TEXT_COLOR),
                new Text("证书编号：" + certificate.getCertificateNo(), 12, 86, 11, 38, false, SECONDARY_TEXT_COLOR),
                new Text(template.getOrganizationName(), 75, 79, 15, 34, true, TEXT_COLOR),
                new Text(issueDate, 75, 85, 13, 34, true, TEXT_COLOR));
    }

    private void validateGlyph(ExamPdfFont font, List<Text> texts) {
        Set<String> missing = new LinkedHashSet<>();
        texts.forEach(text -> text.getContent().codePoints().filter(codePoint -> !font.hasGlyph(codePoint))
                .forEach(codePoint -> missing.add(new String(Character.toChars(codePoint)))));
        if (CollUtil.isNotEmpty(missing)) {
            throw exception(CERTIFICATE_PDF_GLYPH_MISSING, CollUtil.join(missing, "、"));
        }
    }

    private void drawText(PDPageContentStream content, ExamPdfFont font, Text text) throws IOException {
        String drawText = text.getContent();
        if (StrUtil.isEmpty(drawText)) {
            return;
        }
        // 1. 超出最大宽度时，先缩小字号，再截断
        float maxWidth = text.getMaxWidth() / PERCENT * PAGE_SIZE.getWidth();
        int fontSize = text.getFontSize();
        while (fontSize > MIN_FONT_SIZE && font.getWidth(drawText, fontSize) > maxWidth) {
            fontSize--;
        }
        String ellipsis = font.hasGlyph(ELLIPSIS.codePointAt(0)) ? ELLIPSIS : "...";
        while (drawText.length() > 1 && font.getWidth(drawText, fontSize) > maxWidth) {
            drawText = StrUtil.removeSuffix(drawText, ellipsis);
            drawText = drawText.substring(0, drawText.offsetByCodePoints(drawText.length(), -1)) + ellipsis;
            if (ellipsis.equals(drawText)) {
                break;
            }
        }
        // 2. 按对齐方式计算起点；y 为文字基线
        float x = text.getX() / PERCENT * PAGE_SIZE.getWidth();
        if (text.isCenter()) {
            x -= font.getWidth(drawText, fontSize) / 2;
        }
        float y = PAGE_SIZE.getHeight() * (1 - text.getY() / PERCENT);
        content.beginText();
        content.setFont(font.getFont(), fontSize);
        content.setNonStrokingColor(text.getColor());
        content.newLineAtOffset(x, y);
        content.showText(drawText);
        content.endText();
    }

    private void drawSeal(PDDocument document, PDPageContentStream content, byte[] sealContent) {
        if (sealContent == null) {
            return;
        }
        try {
            PDImageXObject image = PDImageXObject.createFromByteArray(document, sealContent, "seal");
            float width = SEAL_WIDTH / PERCENT * PAGE_SIZE.getWidth();
            float height = width * image.getHeight() / image.getWidth();
            float x = SEAL_X / PERCENT * PAGE_SIZE.getWidth();
            float y = PAGE_SIZE.getHeight() * (1 - SEAL_Y / PERCENT) - height;
            content.drawImage(image, x, y, width, height);
        } catch (IOException | IllegalArgumentException ex) {
            // 印章只用于装饰，损坏时不影响证书
            log.warn("[drawSeal][印章绘制失败，证书不绘制印章]", ex);
        }
    }

    private ServiceException buildFailedException(ExamCertificateDO certificate, Exception ex) {
        log.error("[buildFailedException][证书({}) 生成 PDF 失败]", certificate != null ? certificate.getId() : null, ex);
        return exception(CERTIFICATE_PDF_FAILED);
    }

    /**
     * 固定排版中的文字
     */
    @Data
    @AllArgsConstructor
    private static class Text {

        private String content;
        /**
         * 坐标；居中时 x 为文字中心，否则为文字左侧
         */
        private float x;
        private float y;
        private int fontSize;
        private float maxWidth;
        private boolean center;
        private Color color;

        /**
         * 去掉换行等控制字符，否则绘制时会报错
         */
        public String getContent() {
            return StrUtil.nullToEmpty(content).replaceAll("\\p{Cntrl}", " ").trim();
        }

    }

}
