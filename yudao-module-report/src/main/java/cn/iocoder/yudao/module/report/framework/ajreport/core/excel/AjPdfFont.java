package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.hutool.core.io.IoUtil;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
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
@AllArgsConstructor(access = AccessLevel.PACKAGE)
public final class AjPdfFont implements Closeable {

    /**
     * 已嵌入文档的字体，绘制文本时使用
     */
    @Getter
    private final PDType0Font font;
    /**
     * Unicode 到字形的映射，判断字体里有没有某个字符
     */
    private final CmapLookup cmap;
    /**
     * 字体文件等资源，文档保存后才能关闭
     */
    private final List<Closeable> resources;
    /**
     * 字体来源描述：文件路径与字体名
     */
    @Getter
    private final String description;
    /**
     * 字符宽度缓存：码点 -> 字号为 1 时的宽度
     */
    private final Map<Integer, Float> widthCache = new HashMap<>();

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

    @Override
    public void close() {
        resources.forEach(IoUtil::close);
    }

}
