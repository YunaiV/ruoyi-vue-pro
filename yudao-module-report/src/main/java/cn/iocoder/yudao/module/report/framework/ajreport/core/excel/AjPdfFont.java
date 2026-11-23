package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import org.apache.fontbox.ttf.CmapLookup;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import java.io.Closeable;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 已嵌入 PDF 文档的中文字体（子集嵌入），连同需要保持打开直到文档保存的字体资源
 *
 * @author 芋道源码
 */
// TODO @AI：lombok 简化？
public final class AjPdfFont implements Closeable {

    private final PDType0Font font;
    private final CmapLookup cmap;
    private final List<Closeable> resources;
    private final String description;
    private final Map<Integer, Float> widthCache = new HashMap<>();

    // TODO @AI：lombok 简化？
    AjPdfFont(PDType0Font font, CmapLookup cmap, List<Closeable> resources, String description) {
        this.font = font;
        this.cmap = cmap;
        this.resources = resources;
        this.description = description;
    }

    public PDType0Font getFont() {
        return font;
    }

    /**
     * @return 字体来源描述：文件路径与字体名
     */
    public String getDescription() {
        return description;
    }

    public boolean hasGlyph(int codePoint) {
        return cmap.getGlyphId(codePoint) > 0;
    }

    /**
     * @return 字号为 1 时某个字符的宽度
     */
    public float width(int codePoint) {
        return widthCache.computeIfAbsent(codePoint, cp -> {
            try {
                return font.getStringWidth(new String(Character.toChars(cp))) / 1000f;
            } catch (IOException | RuntimeException ex) {
                return 0.5f;
            }
        });
    }

    // TODO @AI：hutool 简化一些方法？
    @Override
    public void close() {
        for (Closeable resource : resources) {
            try {
                resource.close();
            } catch (IOException ignored) {
            }
        }
    }

}
