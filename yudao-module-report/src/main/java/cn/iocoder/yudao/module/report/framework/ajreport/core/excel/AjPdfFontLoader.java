package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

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
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_EXCEL_PDF_FONT_INVALID;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_EXCEL_PDF_FONT_NOT_FOUND;

/**
 * 为 PDF 文档加载中文字体并子集嵌入
 *
 * 1. 配置了 pdf-font-path 且文件存在：只用它，不能用（不是字体、没有中文字形、不允许嵌入）抛 AJ_EXCEL_PDF_FONT_INVALID
 * 2. 没有配置，或配置的文件不存在：用 {@link AjPdfSystemFontFinder} 探测的候选字体，依次尝试，第一个可用的胜出
 * 3. 都不可用抛 AJ_EXCEL_PDF_FONT_NOT_FOUND
 *
 * .ttc 字体集合取其中第一个含中文字形的字体（TrueTypeCollection）；只支持 TrueType 轮廓（有 glyf 表）的字体，
 * CFF 轮廓的 .otf 不支持子集嵌入，会被跳过
 *
 * @author 芋道源码
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AjPdfFontLoader {

    /**
     * 探测字体是否含中文字形用的字：“中”
     */
    private static final int PROBE_CODE_POINT = 0x4E2D;

    /**
     * 加载中文字体：优先用配置的字体文件，其次依次尝试系统字体，规则见类注释
     *
     * @param document       PDF 文档，字体嵌入到其中
     * @param configuredPath 配置的字体文件路径，可为空
     * @param finder         系统字体探测
     * @return 字体；调用方在文档保存之后关闭
     */
    public static AjPdfFont load(PDDocument document, String configuredPath, AjPdfSystemFontFinder finder) {
        // 1. 配置了字体且文件存在：只用它，不能用直接报错，不再回退到系统字体
        if (StrUtil.isNotBlank(configuredPath)) {
            File file = new File(configuredPath.trim());
            if (file.isFile()) {
                try {
                    return loadFile(document, file);
                } catch (IOException | RuntimeException ex) {
                    throw exception(AJ_EXCEL_PDF_FONT_INVALID, file.getPath() + "（" + ex.getMessage() + "）");
                }
            }
            log.warn("[load][配置的 PDF 字体文件({}) 不存在，改用系统字体]", configuredPath);
        }
        // 2. 依次尝试系统字体，第一个可用的胜出
        List<File> candidates = finder == null ? new ArrayList<>() : finder.find();
        for (File candidate : candidates) {
            try {
                return loadFile(document, candidate);
            } catch (IOException | RuntimeException ex) {
                log.debug("[load][系统字体({}) 不可用，原因({})]", candidate, ex.getMessage());
            }
        }
        // 3. 都不可用
        throw exception(AJ_EXCEL_PDF_FONT_NOT_FOUND);
    }

    /**
     * 从字体文件加载一个含中文字形、TrueType 轮廓的字体，子集嵌入到文档
     *
     * @param document PDF 文档
     * @param file     .ttf 或 .ttc 字体文件
     * @return 字体；失败时已关闭打开的字体资源
     * @throws IOException 不是字体、没有中文字形、是 CFF 轮廓等不可用的情况
     */
    private static AjPdfFont loadFile(PDDocument document, File file) throws IOException {
        List<Closeable> resources = new ArrayList<>();
        try {
            // 1.1 .ttc 字体集合：取其中第一个 TrueType 轮廓且含中文字形的字体
            TrueTypeFont chosen = null;
            if (file.getName().toLowerCase().endsWith(".ttc")) {
                TrueTypeCollection collection = new TrueTypeCollection(file);
                resources.add(collection);
                List<TrueTypeFont> fonts = new ArrayList<>();
                collection.processAllFonts(fonts::add);
                for (TrueTypeFont font : fonts) {
                    if (isTrueTypeOutline(font) && hasChinese(font)) {
                        chosen = font;
                        break;
                    }
                }
            } else {
                // 1.2 单个字体文件：CFF 轮廓直接拒绝，给出明确原因
                TrueTypeFont font = new TTFParser().parse(new RandomAccessReadBufferedFile(file));
                resources.add(font);
                if (!isTrueTypeOutline(font)) {
                    throw new IOException("不支持 CFF 轮廓的 OpenType 字体（如 .otf 的 Noto Sans CJK），请改用 TrueType 轮廓的 .ttf、.ttc");
                }
                if (hasChinese(font)) {
                    chosen = font;
                }
            }
            if (chosen == null) {
                throw new IOException("字体没有中文字形，或是不支持的 CFF 轮廓 OpenType 字体（.ttc 里的字体需为 TrueType 轮廓）");
            }
            // 2. 子集嵌入：只嵌入文档里用到的字形
            PDType0Font pdFont = PDType0Font.load(document, chosen, true);
            CmapLookup cmap = chosen.getUnicodeCmapLookup(false);
            return new AjPdfFont(pdFont, cmap, resources, file.getPath() + " / " + chosen.getName());
        } catch (IOException | RuntimeException ex) {
            // 加载失败：关闭已打开的字体资源，再抛给调用方尝试下一个候选
            resources.forEach(IoUtil::close);
            throw ex;
        }
    }

    /**
     * PDFBox 的子集嵌入只支持 TrueType 轮廓（有 glyf 表）；CFF 轮廓的 OpenType 字体（如 .otf 的 Noto Sans CJK、冬青黑体）
     * 只能整体嵌入，体积过大，不使用
     */
    private static boolean isTrueTypeOutline(TrueTypeFont font) {
        return font.getTableMap().containsKey("glyf");
    }

    private static boolean hasChinese(TrueTypeFont font) throws IOException {
        CmapLookup cmap = font.getUnicodeCmapLookup(false);
        return cmap != null && cmap.getGlyphId(PROBE_CODE_POINT) > 0;
    }

}
