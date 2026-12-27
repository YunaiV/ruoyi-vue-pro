package cn.iocoder.yudao.module.exam.framework.pdf.core;

import cn.hutool.core.io.IoUtil;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.apache.fontbox.ttf.CmapLookup;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import java.io.Closeable;
import java.io.IOException;
import java.util.List;

/**
 * 已嵌入 PDF 文档的中文字体；只嵌入用到的字形，因此字体资源需要在文档保存后才能关闭
 *
 * @author 芋道源码
 */
@AllArgsConstructor(access = AccessLevel.PACKAGE)
public final class ExamPdfFont implements Closeable {

    /**
     * 字体，绘制文本时使用
     */
    @Getter
    private final PDType0Font font;
    /**
     * 字符与字形的映射，用于判断字体是否包含某个字符
     */
    private final CmapLookup cmap;
    /**
     * 字体文件等资源
     */
    private final List<Closeable> resources;

    /**
     * 判断字体是否包含某个字符
     *
     * @param codePoint 字符
     * @return 是否包含
     */
    public boolean hasGlyph(int codePoint) {
        return cmap.getGlyphId(codePoint) > 0;
    }

    /**
     * 计算文本的宽度
     *
     * @param text 文本
     * @param fontSize 字号
     * @return 宽度，单位：pt
     * @throws IOException 字体读取失败
     */
    public float getWidth(String text, float fontSize) throws IOException {
        return font.getStringWidth(text) / 1000f * fontSize;
    }

    @Override
    public void close() {
        resources.forEach(IoUtil::close);
    }

}
