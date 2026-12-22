package cn.iocoder.yudao.module.ai.service.knowledge.index.parse;

import cn.hutool.core.img.ImgUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeDocumentParseRespBO;
import cn.iocoder.yudao.module.ai.service.knowledge.index.parse.docling.AiKnowledgeDoclingResultParser;
import cn.iocoder.yudao.module.ai.util.AiFileTypeUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFGroupShape;
import org.apache.poi.xslf.usermodel.XSLFPictureShape;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFPicture;
import org.apache.poi.xwpf.usermodel.XWPFPictureData;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 内置解析器：正文由 Tika 读取；PDF（PDFBox）、DOCX、PPTX（POI）可抽取内嵌图片
 *
 * 命名与解析引擎 {@code BUILTIN} 对应（相对外部服务 Docling 而言），不只用 Tika，所以不叫 Tika 解析器。
 * 做不到的：旧版 .doc / .ppt 的内嵌图、PDF 中嵌套在 Form XObject 里的图、EMF / WMF 矢量图、扫描页 OCR（需要 Docling）。
 * 抽取图片的开销按上限控制：超过 maxCount 的只计数不解码。
 *
 * @author 芋道源码
 */
@Slf4j
public class AiKnowledgeBuiltinParser {

    /**
     * 过小的图片（图标、分隔线、装饰）不提取，也不计入跳过
     */
    static final int MIN_IMAGE_SIZE = 48;

    /**
     * 图片抽取结果
     */
    public static class ExtractedImages {

        /**
         * 提取的图片，按文档中出现的顺序
         */
        public final List<AiKnowledgeDocumentParseRespBO.Image> images = new ArrayList<>();
        /**
         * 因超出张数或大小而跳过的图片数
         */
        public int skipped;
        /**
         * 页数，未知为 null
         */
        public Integer pageCount;

    }

    /**
     * 读取正文：Tika，与现有知识库文档读取一致；内容为空时返回 null，由调用方抛业务异常
     */
    public static String readText(byte[] bytes) {
        // 1. Tika 自动识别格式并抽取正文，不限制长度
        BodyContentHandler handler = new BodyContentHandler(-1);
        try (TikaInputStream stream = TikaInputStream.get(bytes)) {
            new AutoDetectParser().parse(stream, handler, new Metadata(), new ParseContext());
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
        // 2. 只含空格的行视为空行，连续的空行只保留一行
        return collapseBlankLines(handler.toString().replaceAll("(?m)(^ *\n)", "\n"));
    }

    /**
     * 连续的空行只保留第一行；文本末尾的空行保留
     */
    private static String collapseBlankLines(String text) {
        StringBuilder result = new StringBuilder(text.length());
        boolean previousBlank = false;
        int lineStart = 0;
        while (lineStart < text.length()) {
            // 行结束符：\r\n、\n、\r
            int terminatorStart = lineStart;
            while (terminatorStart < text.length() && text.charAt(terminatorStart) != '\n'
                    && text.charAt(terminatorStart) != '\r') {
                terminatorStart++;
            }
            int lineEnd = terminatorStart;
            if (lineEnd < text.length()) {
                lineEnd += text.charAt(lineEnd) == '\r' && lineEnd + 1 < text.length()
                        && text.charAt(lineEnd + 1) == '\n' ? 2 : 1;
            }
            boolean blank = terminatorStart == lineStart;
            if (!blank || lineEnd == text.length() || !previousBlank) {
                result.append(text, lineStart, lineEnd);
            }
            previousBlank = blank;
            lineStart = lineEnd;
        }
        return result.toString();
    }

    /**
     * 抽取内嵌图片：按文件扩展名选择；其它格式返回空
     */
    public static ExtractedImages extractImages(String fileName, byte[] bytes, int maxCount, long maxBytes) {
        // 1. 按扩展名提取
        String extension = StrUtil.blankToDefault(FileUtil.extName(fileName), "").toLowerCase(Locale.ROOT);
        ExtractedImages result = new ExtractedImages();
        try {
            switch (extension) {
                case "pdf":
                    extractFromPdf(bytes, maxCount, maxBytes, result);
                    break;
                case "docx":
                    extractFromDocx(bytes, maxCount, maxBytes, result);
                    break;
                case "pptx":
                    extractFromPptx(bytes, maxCount, maxBytes, result);
                    break;
                default:
                    break;
            }
        } catch (Exception ex) {
            // 提图失败不影响正文入库
            log.warn("[extractImages][fileName({}) 提取图片失败，异常类型({})]", fileName, ex.getClass().getSimpleName());
        }
        // 2. 按出现顺序编号
        for (int i = 0; i < result.images.size(); i++) {
            result.images.get(i).setSort(i + 1);
        }
        return result;
    }

    // ========== PDF ==========

    /**
     * 从 PDF 提取图片：逐页遍历页面资源里的图片对象，统一转为 PNG，记录页码
     */
    private static void extractFromPdf(byte[] bytes, int maxCount, long maxBytes, ExtractedImages result) throws Exception {
        Set<String> seen = new HashSet<>();
        try (PDDocument document = Loader.loadPDF(bytes)) {
            result.pageCount = document.getNumberOfPages();
            int pageNo = 0;
            for (PDPage page : document.getPages()) {
                pageNo++;
                PDResources resources = page.getResources();
                if (resources == null) {
                    continue;
                }
                for (COSName name : resources.getXObjectNames()) {
                    // 1. 只取图片对象，跳过过小的装饰图
                    PDXObject xObject = resources.getXObject(name);
                    if (!(xObject instanceof PDImageXObject)) {
                        continue;
                    }
                    PDImageXObject image = (PDImageXObject) xObject;
                    if (image.getWidth() < MIN_IMAGE_SIZE || image.getHeight() < MIN_IMAGE_SIZE) {
                        continue;
                    }
                    // 2. 超出张数只计数，不解码；解码后超出大小同样跳过
                    if (result.images.size() >= maxCount) {
                        result.skipped++;
                        continue;
                    }
                    byte[] png = ImgUtil.toBytes(image.getImage(), ImgUtil.IMAGE_TYPE_PNG);
                    if (ArrayUtil.isEmpty(png) || png.length > maxBytes) {
                        result.skipped++;
                        continue;
                    }
                    // 3. 按内容去重：同一张图在多页重复出现（页眉 Logo 等）
                    if (!seen.add(SecureUtil.md5(new ByteArrayInputStream(png)))) {
                        continue;
                    }
                    result.images.add(new AiKnowledgeDocumentParseRespBO.Image().setBytes(png).setMimeType("image/png").setPageNo(pageNo));
                }
            }
        }
    }

    // ========== DOCX ==========

    /**
     * 从 DOCX 提取图片：按正文顺序遍历段落，记录所在章节标题与图下方的图注；DOCX 没有页码
     */
    private static void extractFromDocx(byte[] bytes, int maxCount, long maxBytes, ExtractedImages result) throws Exception {
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            List<IBodyElement> elements = document.getBodyElements();
            String section = null;
            for (int i = 0; i < elements.size(); i++) {
                if (!(elements.get(i) instanceof XWPFParagraph)) {
                    continue;
                }
                // 1. 标题段落：更新当前章节，供后续图片使用
                XWPFParagraph paragraph = (XWPFParagraph) elements.get(i);
                if (isHeading(paragraph) && StrUtil.isNotBlank(paragraph.getText())) {
                    section = paragraph.getText().trim();
                    continue;
                }
                // 2. 普通段落：提取其中的内嵌图片，EMF / WMF 等矢量图不提取
                for (XWPFRun run : paragraph.getRuns()) {
                    for (XWPFPicture picture : run.getEmbeddedPictures()) {
                        XWPFPictureData data = picture.getPictureData();
                        if (data == null) {
                            continue;
                        }
                        String mimeType = AiFileTypeUtils.getRasterImageMineType(data.suggestFileExtension());
                        if (mimeType == null) {
                            continue;
                        }
                        if (result.images.size() >= maxCount || data.getData().length > maxBytes) {
                            result.skipped++;
                            continue;
                        }
                        AiKnowledgeDocumentParseRespBO.Image image = new AiKnowledgeDocumentParseRespBO.Image().setBytes(data.getData())
                                .setMimeType(mimeType).setSectionTitle(section);
                        applyCaption(image, nextParagraphText(elements, i));
                        result.images.add(image);
                    }
                }
            }
        }
    }

    /**
     * 是否标题段落：按样式名判断，兼容英文（Heading1、Title）与中文（标题 1）模板
     */
    private static boolean isHeading(XWPFParagraph paragraph) {
        String style = StrUtil.nullToEmpty(paragraph.getStyle()).toLowerCase(Locale.ROOT);
        return style.startsWith("heading") || style.startsWith("标题") || "title".equals(style);
    }

    /**
     * 获得图下方的文字，用于识别图注：图片所在段落（图文混排）或紧随其后的非空段落，最多向后看 2 段
     */
    private static String nextParagraphText(List<IBodyElement> elements, int index) {
        for (int i = index; i < Math.min(elements.size(), index + 3); i++) {
            if (!(elements.get(i) instanceof XWPFParagraph)) {
                continue;
            }
            String text = ((XWPFParagraph) elements.get(i)).getText();
            if (StrUtil.isNotBlank(text)) {
                return text;
            }
        }
        return null;
    }

    /**
     * 设置图注：只有形如「图 N …」的文字才认定为图注，避免把正文误当图注
     */
    private static void applyCaption(AiKnowledgeDocumentParseRespBO.Image image, String text) {
        String[] split = AiKnowledgeDoclingResultParser.splitCaption(text);
        if (split[0] != null) {
            image.setCaption(text.trim()).setFigureNo(split[0]).setFigureTitle(split[1]);
        }
    }

    // ========== PPTX ==========

    /**
     * 从 PPTX 提取图片：逐页收集图片，幻灯片序号作为页码、幻灯片标题作为章节标题
     */
    private static void extractFromPptx(byte[] bytes, int maxCount, long maxBytes, ExtractedImages result) throws Exception {
        try (XMLSlideShow slideShow = new XMLSlideShow(new ByteArrayInputStream(bytes))) {
            List<XSLFSlide> slides = slideShow.getSlides();
            result.pageCount = slides.size();
            for (int i = 0; i < slides.size(); i++) {
                XSLFSlide slide = slides.get(i);
                collectPictures(slide.getShapes(), i + 1, StrUtil.trimToNull(slide.getTitle()), maxCount, maxBytes, result);
            }
        }
    }

    /**
     * 收集一页幻灯片中的图片：组合形状递归展开，矢量图不提取
     */
    private static void collectPictures(List<XSLFShape> shapes, int slideNo, String title, int maxCount,
                                        long maxBytes, ExtractedImages result) {
        for (XSLFShape shape : shapes) {
            // 情况一：组合形状，递归展开
            if (shape instanceof XSLFGroupShape) {
                collectPictures(((XSLFGroupShape) shape).getShapes(), slideNo, title, maxCount, maxBytes, result);
            // 情况二：图片形状，按张数、大小上限提取
            } else if (shape instanceof XSLFPictureShape && ((XSLFPictureShape) shape).getPictureData() != null) {
                XSLFPictureShape picture = (XSLFPictureShape) shape;
                byte[] data = picture.getPictureData().getData();
                String mimeType = AiFileTypeUtils.getRasterImageMineType(picture.getPictureData().suggestFileExtension());
                if (mimeType == null) {
                    continue;
                }
                if (result.images.size() >= maxCount || data.length > maxBytes) {
                    result.skipped++;
                    continue;
                }
                result.images.add(new AiKnowledgeDocumentParseRespBO.Image().setBytes(data).setMimeType(mimeType)
                        .setPageNo(slideNo).setSectionTitle(title));
            }
        }
    }

    /**
     * 构造仅含正文的结果
     */
    public static AiKnowledgeDocumentParseRespBO buildResult(String text, ExtractedImages extracted) {
        return new AiKnowledgeDocumentParseRespBO().setContent(text).setMdContent(null)
                .setPageCount(extracted != null ? extracted.pageCount : null)
                .setImages(extracted != null ? extracted.images : new ArrayList<>());
    }

}
