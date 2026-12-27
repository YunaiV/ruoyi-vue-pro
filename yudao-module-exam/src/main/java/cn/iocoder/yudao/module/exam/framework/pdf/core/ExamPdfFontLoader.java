package cn.iocoder.yudao.module.exam.framework.pdf.core;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fontbox.ttf.CmapLookup;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeCollection;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.io.RandomAccessReadBufferedFile;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.CERTIFICATE_PDF_FONT_INVALID;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.CERTIFICATE_PDF_FONT_NOT_FOUND;

/**
 * 证书 PDF 的中文字体加载器
 *
 * 1. 已配置字体，且文件存在：只使用它，不可用时直接报错
 * 2. 没有配置，或文件不存在：依次尝试固定路径的系统中文字体，并缓存第一个可用的路径
 *
 * 只支持 TrueType 轮廓的字体；CFF 轮廓的字体（例如 Noto Sans CJK）无法只嵌入用到的字形，因此跳过
 *
 * @author 芋道源码
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ExamPdfFontLoader {

    /**
     * 用于判断字体是否包含中文的字符：“中”
     */
    private static final int CHINESE_CODE_POINT = 0x4E2D;

    /**
     * 系统中文字体的候选路径，按优先级排序
     */
    private static final String[] SYSTEM_FONT_PATHS = {
            // Linux：例如 apt install fonts-wqy-microhei、yum install wqy-microhei-fonts
            "/usr/share/fonts/truetype/wqy/wqy-microhei.ttc",
            "/usr/share/fonts/wqy-microhei/wqy-microhei.ttc",
            "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc",
            "/usr/share/fonts/wqy-zenhei/wqy-zenhei.ttc",
            // macOS
            "/System/Library/Fonts/STHeiti Light.ttc",
            "/System/Library/Fonts/Supplemental/Arial Unicode.ttf",
            // Windows
            "C:/Windows/Fonts/msyh.ttc",
            "C:/Windows/Fonts/simsun.ttc"};

    /**
     * 上次可用的系统字体路径，避免每次渲染都重新查找
     */
    private static volatile String cachedSystemFontPath;

    /**
     * 加载中文字体，并嵌入到文档
     *
     * @param document PDF 文档
     * @param fontPath 配置的字体文件，允许为空
     * @return 字体；需要在文档保存后关闭
     */
    public static ExamPdfFont load(PDDocument document, String fontPath) {
        // 1. 使用配置的字体
        if (StrUtil.isNotBlank(fontPath)) {
            File file = new File(fontPath.trim());
            if (file.isFile()) {
                try {
                    return loadFile(document, file);
                } catch (IOException | RuntimeException ex) {
                    throw exception(CERTIFICATE_PDF_FONT_INVALID, ex.getMessage());
                }
            }
            log.warn("[load][配置的字体文件({}) 不存在，改用系统字体]", fontPath);
        }
        // 2.1 使用缓存的系统字体
        String cachedPath = cachedSystemFontPath;
        ExamPdfFont font = cachedPath != null ? loadSystemFont(document, cachedPath) : null;
        if (font != null) {
            return font;
        }
        // 2.2 依次尝试系统字体
        for (String path : SYSTEM_FONT_PATHS) {
            font = loadSystemFont(document, path);
            if (font != null) {
                cachedSystemFontPath = path;
                return font;
            }
        }
        throw exception(CERTIFICATE_PDF_FONT_NOT_FOUND);
    }

    /**
     * 加载系统字体；文件不存在或不可用时，返回 null
     */
    private static ExamPdfFont loadSystemFont(PDDocument document, String path) {
        File file = new File(path);
        if (!file.isFile()) {
            return null;
        }
        try {
            return loadFile(document, file);
        } catch (IOException | RuntimeException ex) {
            log.debug("[loadSystemFont][系统字体({}) 不可用，原因({})]", path, ex.getMessage());
            return null;
        }
    }

    private static ExamPdfFont loadFile(PDDocument document, File file) throws IOException {
        List<Closeable> resources = new ArrayList<>();
        try {
            // 1. 查找 TrueType 轮廓，且包含中文的字体；字体集合使用第一个符合的
            List<TrueTypeFont> fonts = new ArrayList<>();
            if (file.getName().toLowerCase().endsWith(".ttc")) {
                TrueTypeCollection collection = new TrueTypeCollection(file);
                resources.add(collection);
                collection.processAllFonts(fonts::add);
            } else {
                TrueTypeFont font = new TTFParser().parse(new RandomAccessReadBufferedFile(file));
                resources.add(font);
                fonts.add(font);
            }
            TrueTypeFont usableFont = null;
            for (TrueTypeFont font : fonts) {
                if (isUsable(font)) {
                    usableFont = font;
                    break;
                }
            }
            if (usableFont == null) {
                throw new IOException("字体不包含中文，或不是 TrueType 轮廓的 .ttf、.ttc 字体");
            }
            // 2. 嵌入到文档；不允许嵌入的字体，会在这里抛出异常
            return new ExamPdfFont(PDType0Font.load(document, usableFont, true),
                    usableFont.getUnicodeCmapLookup(false), resources);
        } catch (IOException | RuntimeException ex) {
            resources.forEach(IoUtil::close);
            throw ex;
        }
    }

    /**
     * 判断字体是否可用于证书：必须是 TrueType 轮廓（包含 glyf 表），且 Unicode 字符映射中包含中文字形
     *
     * @param font 字体
     * @return 是否可用
     * @throws IOException 读取字体表失败
     */
    private static boolean isUsable(TrueTypeFont font) throws IOException {
        if (!font.getTableMap().containsKey("glyf")) {
            return false;
        }
        CmapLookup cmap = font.getUnicodeCmapLookup(false);
        return cmap != null && cmap.getGlyphId(CHINESE_CODE_POINT) > 0;
    }

}
