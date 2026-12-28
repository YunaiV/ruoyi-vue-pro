package cn.iocoder.yudao.module.exam.framework.pdf.core;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.fontbox.ttf.TrueTypeCollection;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.CERTIFICATE_PDF_FONT_INVALID;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.CERTIFICATE_PDF_FONT_NOT_FOUND;

/**
 * 证书 PDF 的中文字体加载器
 *
 * 按顺序使用第一个存在的字体，加载失败时直接报错：
 * 1. 配置的 yudao.exam.certificate.pdf-font-path
 * 2. classpath 下的 exam/certificate/font.ttf
 * 3. 默认的系统字体：Linux 文泉驿微米黑、macOS 华文黑体
 *
 * 只支持 TrueType 轮廓的 .ttf、.ttc 字体；.ttc 使用其中的第一个字体
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ExamPdfFontLoader {

    private static final String CLASSPATH_FONT = "exam/certificate/font.ttf";

    private static final String[] SYSTEM_FONT_PATHS = {
            "/usr/share/fonts/truetype/wqy/wqy-microhei.ttc",
            "/System/Library/Fonts/STHeiti Light.ttc"};

    /**
     * 加载中文字体，并嵌入到文档
     *
     * @param document PDF 文档
     * @param fontPath 配置的字体文件，允许为空
     * @return 字体；需要在文档保存后关闭
     */
    public static ExamPdfFont load(PDDocument document, String fontPath) {
        try {
            // 1. 配置的字体
            if (StrUtil.isNotBlank(fontPath)) {
                return loadFile(document, new File(fontPath.trim()));
            }
            // 2. classpath 的字体
            try (InputStream input = ExamPdfFontLoader.class.getClassLoader().getResourceAsStream(CLASSPATH_FONT)) {
                if (input != null) {
                    return new ExamPdfFont(PDType0Font.load(document, input), Collections.emptyList());
                }
            }
            // 3. 默认的系统字体
            for (String path : SYSTEM_FONT_PATHS) {
                File file = new File(path);
                if (file.isFile()) {
                    return loadFile(document, file);
                }
            }
        } catch (IOException | RuntimeException ex) {
            throw exception(CERTIFICATE_PDF_FONT_INVALID, ex.getMessage());
        }
        throw exception(CERTIFICATE_PDF_FONT_NOT_FOUND);
    }

    private static ExamPdfFont loadFile(PDDocument document, File file) throws IOException {
        if (!file.getName().toLowerCase().endsWith(".ttc")) {
            return new ExamPdfFont(PDType0Font.load(document, file), Collections.emptyList());
        }
        // 字体集合需要在文档保存后关闭
        TrueTypeCollection collection = new TrueTypeCollection(file);
        try {
            List<TrueTypeFont> fonts = new ArrayList<>(1);
            collection.processAllFonts(font -> {
                if (fonts.isEmpty()) {
                    fonts.add(font);
                }
            });
            return new ExamPdfFont(PDType0Font.load(document, fonts.get(0), true),
                    Collections.singletonList(collection));
        } catch (IOException | RuntimeException ex) {
            IoUtil.close(collection);
            throw ex;
        }
    }

}
