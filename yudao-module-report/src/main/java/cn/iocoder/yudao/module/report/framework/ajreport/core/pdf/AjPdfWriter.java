package cn.iocoder.yudao.module.report.framework.ajreport.core.pdf;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfFont;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfFontLoader;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.util.Matrix;

import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_PDF_EXPORT_FAILED;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_PDF_TEMPLATE_UNSUPPORTED;

/**
 * 用 PDFBox 把 PDF 套打快照（yudao-univer 的 IPdfUnitData，{@link AjPdfSnapshotFiller} 填好数据的预览快照）生成 PDF：
 * 底图页原样保留，其上叠加业务元素
 *
 * 绘制合同同 yudao-univer pdfs 的 exportPdfBytes（pdf-exporter.ts，提交 4b140af），坐标单位 pt、原点在页面左上角：
 * 1. 页面：按 document.pageOrder；页尺寸为 page.pageSize，没有时用 document.pageSize；有 sourcePageNumber 且有底图时取底图的那一页
 *    （底图页尺寸以底图为准）；metadata.excludeBasePdfOnExport 时不画底图，页尺寸没有时取底图对应页的尺寸；
 *    非底图页画 backgroundColor（白色不画）；rotation、cropBox 写进页面
 * 2. 元素：按 editState.elementOrderByPage（没有时按 elementsByPage 的顺序），隐藏的不画；opacity 为透明度
 * 3. 文本：样式同 drawTextBox：字号（默认 12）、粗体、斜体、下划线、颜色、底色、边框、左中右、上中下、行高（默认 1.35）、
 *    内边距（默认 4）；autoFitFontSize 时按 computeAutoFitFontSize 缩小字号；{{page}}、{{totalPages}} 为物理页码（加 startPageNumber）
 * 4. 列表：每项前加 • 、1. 、☑ ，默认字号 10.5、顶端对齐
 * 5. 形状（矩形、直线、椭圆、高亮）、直线、椭圆、多边形：填充、描边、线宽、虚线、箭头，默认值同 yudao-univer
 * 6. 图片：resourceId 对应 resourceBindings 的 dataUri，否则 src（绑定了图片地址时，填数已去掉 resourceId）；data URI 直接解码，地址经 imageLoader 读取；fit 为 contain、cover、fill
 * 7. 表格：表头、数据行（rows）、列宽比例、对齐、数值格式（formatPdfTableCell）、边框、斑马纹、表头表体样式
 * 8. 表格分页：数据行超出元素高度时，同 paginatePdfTableRows 与表格流转（tableFlowPlan）展开成多页，见 {@link TableFlow}
 *
 * 与 yudao-univer 的差异：
 * 1. 文字用服务端的中文字体（{@link AjPdfFontLoader}，同 Excel、Word 导出 PDF）：中文按字、西文按词换行，粗体、斜体为模拟；
 *    字体里没有的字符用 ? 代替；fontFamily 不区分。换行、字宽与浏览器不逐像素一致，套打以本 PDF 为准
 * 2. 底图只接受 data URI（data:application/pdf;base64,...），不按地址下载；底图先经 {@link AjPdfSanitizer} 去掉活动内容。
 *    引用的底图页不存在时报错（yudao-univer 画空白页）。底图页复制成独立的新页：只带用到的资源，注释的外观画进页面内容，
 *    输出文件里不含没引用的底图页（yudao-univer 用 pdf-lib 复制整页，注释保留为注释）；底图页不接受裁掉内容的 cropBox（报错）。
 *    公开输出（匿名分享）时底图页渲染成图片，不带底图的任何原始对象，见 {@link #write(JSONObject, Function, String, AjPdfSystemFontFinder, boolean)}
 * 3. 图片地址只读宿主文件服务登记过的文件（由 imageLoader 决定，不发出站请求）；有来源但读不到、格式不支持时报错（yudao-univer 不画）
 * 4. 支持元素的 transform.angle（绕元素中心顺时针旋转）、底图页 MediaBox 不从 0 开始；图片按 fit 缩放（yudao-univer 拉伸铺满）
 * 5. 不支持的元素、写法统一报错（AJ_PDF_TEMPLATE_UNSUPPORTED，列出页码、元素），不悄悄不画：二维码、条码、SVG、图章、手写、
 *    勾选框、单选组、下拉、批注、涂黑；文本的富文本片段、多栏；链接（linkUrl、linkPageIndex）；水印、书签、贝茨编号、
 *    隐藏底图原生文字；表格的小计、总计；表格分页只支持一页上一个表格的常规写法，其余分页写法报错（见 {@link TableFlow}）
 * 6. 设计辅助不打印：document.margins（页边距参考线，只参与表格分页的排版）、locked、required、requiredVariables（不校验）、borderRadius（按直角画）
 *
 * @author 芋道源码
 */
@Slf4j
public final class AjPdfWriter {

    /**
     * 快照的 schema、schemaVersion，同 yudao-univer 的 UNIVER_PDF_SCHEMA、UNIVER_PDF_SCHEMA_VERSION
     */
    public static final String SCHEMA = "univer-pdf-unit";
    /**
     * 支持的模板结构版本
     */
    public static final int SCHEMA_VERSION = 1;

    /**
     * 支持的元素类型
     */
    private static final Set<String> SUPPORTED_TYPES = new HashSet<>(Arrays.asList(
            "text", "list", "image", "table", "shape", "line", "ellipse", "polygon"));
    /**
     * 不支持的元素类型的名称，报错时用
     */
    private static final Map<String, String> TYPE_NAMES = new HashMap<>();

    static {
        TYPE_NAMES.put("qrcode", "二维码");
        TYPE_NAMES.put("barcode", "条码");
        TYPE_NAMES.put("svg", "SVG");
        TYPE_NAMES.put("stamp", "图章");
        TYPE_NAMES.put("ink", "手写");
        TYPE_NAMES.put("checkbox", "勾选框");
        TYPE_NAMES.put("radioGroup", "单选组");
        TYPE_NAMES.put("select", "下拉");
        TYPE_NAMES.put("annotation", "批注");
        TYPE_NAMES.put("redaction", "涂黑");
    }

    /**
     * 报错时最多列出的问题数
     */
    private static final int MAX_ISSUES = 10;
    /**
     * 页面边长上限，PDF 规范的 14400 磅
     */
    private static final float MAX_PAGE_SIDE = 14400;
    /**
     * A4，同 yudao-univer 的 PDF_PAGE_PRESETS.A4
     */
    private static final float DEFAULT_PAGE_WIDTH = 595.28f;
    /**
     * 默认的页面高度（A4），单位：pt
     */
    private static final float DEFAULT_PAGE_HEIGHT = 841.89f;
    /**
     * 文字默认颜色，同 yudao-univer 的 { r: 0.12, g: 0.14, b: 0.16 }
     */
    private static final float[] DEFAULT_TEXT_COLOR = {0.12f, 0.14f, 0.16f};
    /**
     * 直线默认颜色，同 yudao-univer 的 { r: 0.15, g: 0.39, b: 0.92 }
     */
    private static final float[] DEFAULT_LINE_COLOR = {0.15f, 0.39f, 0.92f};
    /**
     * 高亮默认填充，同 yudao-univer 的 rgb(0.99, 0.88, 0.28)
     */
    private static final float[] DEFAULT_HIGHLIGHT_COLOR = {0.99f, 0.88f, 0.28f};
    /**
     * 椭圆的贝塞尔近似系数
     */
    private static final float KAPPA = 0.5522848f;
    /**
     * 公开输出时底图页渲染的分辨率、JPEG 质量
     */
    private static final float PUBLIC_BASE_DPI = 144;
    /**
     * 匿名分享底图的 JPEG 压缩质量
     */
    private static final float PUBLIC_BASE_JPEG_QUALITY = 0.9f;
    /**
     * 公开输出时底图页位图的像素上限（总数、单边）：超大页面降低分辨率，A4 ~ A1 仍是 {@link #PUBLIC_BASE_DPI}
     */
    static final long PUBLIC_BASE_MAX_PIXELS = 4096L * 4096;
    /**
     * 匿名分享底图的最大边长，单位：像素
     */
    static final int PUBLIC_BASE_MAX_SIDE = 16384;

    /**
     * PDF 的 data URL 格式
     */
    private static final Pattern PDF_DATA_URI = Pattern.compile("^data:application/pdf(;[^,]*)?;base64,(.+)$", Pattern.DOTALL);
    /**
     * 图片的 data URL 格式
     */
    private static final Pattern IMAGE_DATA_URI = Pattern.compile("^data:image/([a-zA-Z0-9+.-]+);base64,(.+)$", Pattern.DOTALL);
    /**
     * 页码占位符
     */
    private static final Pattern PAGE_TOKEN = Pattern.compile("\\{\\{\\s*page\\s*}}", Pattern.CASE_INSENSITIVE);
    /**
     * 总页数占位符
     */
    private static final Pattern TOTAL_PAGES_TOKEN = Pattern.compile("\\{\\{\\s*totalPages\\s*}}", Pattern.CASE_INSENSITIVE);
    /**
     * 表格分页时每页都画的页码文本，同 yudao-univer tableFlowPlan 的 isPageTokenBanner（区分大小写）
     */
    private static final Pattern PAGE_TOKEN_BANNER = Pattern.compile("\\{\\{\\s*(?:page|totalPages)\\s*}}");
    /**
     * 十六进制颜色的格式
     */
    private static final Pattern HEX_COLOR = Pattern.compile("^#?([0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$");
    /**
     * 不能放在行首的标点，同 AjWordPdfWriter
     */
    private static final String NO_LINE_START = "，。、；：？！）」』】》〉〕〗’”…％,.;:?!)]}";

    private final JSONObject snapshot;
    private final Function<String, byte[]> imageLoader;
    private final PDDocument document;
    private final String fontPath;
    private final AjPdfSystemFontFinder fontFinder;
    /**
     * 公开输出（匿名分享）：底图页画成图片，见 {@link #write(JSONObject, Function, String, AjPdfSystemFontFinder, boolean)}
     */
    private final boolean publicOutput;
    /**
     * 表格分页的页面：key 为页面编号，没有分页的页面不在里面，见 {@link #validate(JSONObject)}
     */
    private final Map<String, TableFlow> tableFlows;
    /**
     * 中文字体：第一次画文字时加载，没有文字时不加载
     */
    private AjPdfFont font;
    /**
     * 底图：已去掉活动内容；没有底图或不画底图时为 null
     */
    private PDDocument base;
    /**
     * 本次导出读过的图片：key 为来源
     */
    private final Map<String, PDImageXObject> images = new HashMap<>();
    /**
     * 公开输出时底图页渲染成的图片：key 为底图页码，同一底图页只渲染一次
     */
    private final Map<Integer, PDImageXObject> baseImages = new HashMap<>();

    private AjPdfWriter(JSONObject snapshot, Function<String, byte[]> imageLoader, PDDocument document,
                        String fontPath, AjPdfSystemFontFinder fontFinder, boolean publicOutput,
                        Map<String, TableFlow> tableFlows) {
        this.snapshot = snapshot;
        this.imageLoader = imageLoader;
        this.document = document;
        this.fontPath = fontPath;
        this.fontFinder = fontFinder;
        this.publicOutput = publicOutput;
        this.tableFlows = tableFlows;
    }

    /**
     * 生成 PDF：后台用，底图页复制成独立的新页，底图里的文字保留为文字（可检索），见 {@link #copyBasePage(PDPage, int)}
     *
     * @param snapshot    填好数据的 PDF 快照
     * @param imageLoader 按地址读取图片内容，读不到时返回 null；可为 null（地址图片都读不到）
     * @param fontPath    配置的中文字体文件路径，可为空，见 {@link AjPdfFontLoader}
     * @param fontFinder  系统字体探测
     * @return PDF 文件内容
     */
    public static byte[] write(JSONObject snapshot, Function<String, byte[]> imageLoader, String fontPath,
                               AjPdfSystemFontFinder fontFinder) throws IOException {
        return write(snapshot, imageLoader, fontPath, fontFinder, false);
    }

    /**
     * 生成 PDF
     *
     * 公开输出（publicOutput，匿名分享的预览、导出）：底图页用 PDFBox 渲染成 {@value #PUBLIC_BASE_DPI} DPI（超大页面按像素上限降低）的图片，画在新页上，
     * 不带底图的任何原始对象（内容流、字体、表单对象、外观、关联文件等），底图里的文字不再可检索；业务元素照常画成可检索的文字、矢量。
     * 显示范围与页面内容不一致、无法确认叠加内容可见的写法报错：底图页自带的裁剪框（CropBox）与 MediaBox 不同、底图页带旋转（/Rotate）、
     * 任何页面的快照裁剪框（cropBox）裁掉了内容
     *
     * @param snapshot     填好数据的 PDF 快照
     * @param imageLoader  按地址读取图片内容，读不到时返回 null；可为 null（地址图片都读不到）
     * @param fontPath     配置的中文字体文件路径，可为空，见 {@link AjPdfFontLoader}
     * @param fontFinder   系统字体探测
     * @param publicOutput 是否公开输出
     * @return PDF 文件内容
     */
    public static byte[] write(JSONObject snapshot, Function<String, byte[]> imageLoader, String fontPath,
                               AjPdfSystemFontFinder fontFinder, boolean publicOutput) throws IOException {
        // 1. 先整体校验，不支持的写法一次列出，不生成半份文件；同时算出表格分页
        Map<String, TableFlow> tableFlows = validate(snapshot);
        // 2. 绘制、保存；底图、字体在保存之后关闭
        try (PDDocument document = new PDDocument()) {
            AjPdfWriter writer = new AjPdfWriter(snapshot, imageLoader, document, fontPath, fontFinder, publicOutput, tableFlows);
            try {
                writer.render();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                document.save(out);
                return out.toByteArray();
            } finally {
                writer.close();
            }
        }
    }

    /**
     * 释放字体与底图文档：在输出文档保存之后调用，关闭底图失败只记日志
     */
    private void close() {
        if (font != null) {
            font.close();
        }
        if (base != null) {
            try {
                base.close();
            } catch (IOException ex) {
                log.warn("[close][关闭底图失败]", ex);
            }
        }
    }

    // ========== 校验 ==========

    /**
     * 校验快照能导出：结构完整，没有不支持的元素、写法；问题按页、元素列出，最多 {@value #MAX_ISSUES} 条
     *
     * @return 表格分页的页面，key 为页面编号；没有分页时为空
     */
    static Map<String, TableFlow> validate(JSONObject snapshot) {
        List<String> issues = new ArrayList<>();
        Map<String, TableFlow> tableFlows = new HashMap<>();
        // 1. 快照类型、页面
        String schema = snapshot.getString("schema");
        if (schema != null && !SCHEMA.equals(schema)) {
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "不是 PDF 快照（schema 为 " + schema + "）");
        }
        if (snapshot.getIntValue("schemaVersion", SCHEMA_VERSION) > SCHEMA_VERSION) {
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "快照版本 " + snapshot.get("schemaVersion") + " 高于服务端支持的 " + SCHEMA_VERSION);
        }
        JSONObject doc = snapshot.getJSONObject("document");
        JSONArray pageOrder = doc != null ? doc.getJSONArray("pageOrder") : null;
        if (pageOrder == null || pageOrder.isEmpty()) {
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "快照没有页面");
        }
        // 2. 文档级的功能
        JSONObject metadata = snapshot.getJSONObject("metadata");
        if (metadata != null) {
            if (StrUtil.isNotBlank(metadata.getString("watermarkText"))) {
                issues.add("水印（watermarkText）");
            }
            JSONArray bookmarks = metadata.getJSONArray("bookmarks");
            if (bookmarks != null && !bookmarks.isEmpty()) {
                issues.add("书签（bookmarks）");
            }
            JSONObject bates = metadata.getJSONObject("batesConfig");
            if (bates != null && bates.getBooleanValue("enabled")) {
                issues.add("贝茨编号（batesConfig）");
            }
        }
        JSONObject editState = snapshot.getJSONObject("editState");
        if (editState != null) {
            JSONArray suppressed = editState.getJSONArray("suppressedSourceIds");
            if ((suppressed != null && !suppressed.isEmpty()) || hasSuppressedNativeSpan(editState)
                    || hasSuppressedNativeSpan(metadata)) {
                issues.add("隐藏底图原生文字（suppressedSourceIds）");
            }
        }
        // 3. 各页的元素
        JSONObject pages = doc.getJSONObject("pages");
        for (int p = 0; p < pageOrder.size(); p++) {
            String pageId = pageOrder.getString(p);
            JSONObject page = pages != null && pageId != null ? pages.getJSONObject(pageId) : null;
            if (page == null) {
                issues.add("第 " + (p + 1) + " 页（" + pageId + "）没有页面记录");
                continue;
            }
            JSONObject pageSize = page.getJSONObject("pageSize") != null ? page.getJSONObject("pageSize") : doc.getJSONObject("pageSize");
            if (pageSize != null && !validSize(pageSize)) {
                issues.add("第 " + (p + 1) + " 页的尺寸不合法");
            }
            List<JSONObject> visible = new ArrayList<>();
            for (JSONObject element : pageElements(snapshot, pageId)) {
                if (!element.getBooleanValue("hidden")) {
                    validateElement(element, p + 1, page, doc, issues);
                    visible.add(element);
                }
            }
            // 3.1 超出元素高度的表格：能分页的算出分页，不能的报错
            TableFlow flow = planTableFlow(snapshot, doc, page, p + 1, visible, issues);
            if (flow != null) {
                tableFlows.put(pageId, flow);
            }
        }
        if (!issues.isEmpty()) {
            String message = String.join("；", issues.subList(0, Math.min(MAX_ISSUES, issues.size())))
                    + (issues.size() > MAX_ISSUES ? "等 " + issues.size() + " 处" : "");
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, message);
        }
        return tableFlows;
    }

    /**
     * 是否有被隐藏（suppressed）的底图原生文字：editState、metadata 里都可能带 nativeTextSpansByPage
     */
    private static boolean hasSuppressedNativeSpan(JSONObject holder) {
        JSONObject spansByPage = holder != null ? holder.getJSONObject("nativeTextSpansByPage") : null;
        if (spansByPage == null) {
            return false;
        }
        for (String pageId : spansByPage.keySet()) {
            JSONArray spans = spansByPage.getJSONArray(pageId);
            for (int i = 0; spans != null && i < spans.size(); i++) {
                JSONObject span = spans.getJSONObject(i);
                if (span != null && span.getBooleanValue("suppressed")) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 页面尺寸合法：宽高都有值、大于 0，且不超过 {@link #MAX_PAGE_SIDE}
     */
    private static boolean validSize(JSONObject size) {
        Float width = size.getFloat("width");
        Float height = size.getFloat("height");
        return width != null && height != null && width > 0 && height > 0 && width <= MAX_PAGE_SIDE && height <= MAX_PAGE_SIDE;
    }

    /**
     * 校验一个未隐藏的元素：不支持的类型、缺位置尺寸、链接、文本的富文本与多栏、表格；问题追加到 issues，不抛异常
     */
    private static void validateElement(JSONObject element, int pageNumber, JSONObject page, JSONObject doc, List<String> issues) {
        String type = element.getString("type");
        String where = "第 " + pageNumber + " 页的" + (TYPE_NAMES.containsKey(type) ? "「" + TYPE_NAMES.get(type) + "」" : "")
                + "元素 " + element.getString("id") + "（" + type + "）";
        // 1. 类型
        if (!SUPPORTED_TYPES.contains(type)) {
            issues.add(where);
            return;
        }
        // 2. 位置尺寸
        JSONObject transform = element.getJSONObject("transform");
        if (transform == null || transform.getFloat("left") == null || transform.getFloat("top") == null
                || transform.getFloat("width") == null || transform.getFloat("height") == null) {
            issues.add(where + " 缺少位置尺寸");
            return;
        }
        // 3. 链接：PDF 里的链接属于活动内容
        if (StrUtil.isNotBlank(element.getString("linkUrl")) || element.get("linkPageIndex") instanceof Number) {
            issues.add(where + " 的链接");
        }
        // 4. 类型相关的写法
        if ("text".equals(type)) {
            JSONArray spans = element.getJSONArray("richSpans");
            if (spans != null && !spans.isEmpty()) {
                issues.add(where + " 的富文本片段（richSpans）");
            }
            if (element.getIntValue("columns", 1) > 1) {
                issues.add(where + " 的多栏（columns）");
            }
        } else if ("table".equals(type)) {
            validateTable(element, transform, pageNumber, page, doc, where, issues);
        }
    }

    /**
     * 校验表格：不支持小计、总计行；要有列；元素高度要放得下表头和一行数据。超出元素高度的行数由 {@link #planTableFlow} 分页
     */
    private static void validateTable(JSONObject element, JSONObject transform, int pageNumber, JSONObject page,
                                      JSONObject doc, String where, List<String> issues) {
        if (element.getBooleanValue("showPageSubtotal") || element.getBooleanValue("showGrandTotal")) {
            issues.add(where + " 的小计、总计行");
        }
        JSONArray columns = element.getJSONArray("columns");
        if (columns == null || columns.isEmpty()) {
            issues.add(where + " 没有列");
            return;
        }
        int capacity = tableCapacity(element, transform, (float) pageHeight(page, doc));
        if (rowCount(element) > 0 && capacity == 0) {
            issues.add(where + " 的高度（或到页面底部的空间）放不下表头和一行数据，请加大表格高度或上移表格");
        }
    }

    /**
     * 页面高度：page.pageSize，没有时用 document.pageSize，都没有时为 A4（同 yudao-univer 分页用的 estSize）
     */
    private static double pageHeight(JSONObject page, JSONObject doc) {
        JSONObject pageSize = page.getJSONObject("pageSize") != null ? page.getJSONObject("pageSize") : doc.getJSONObject("pageSize");
        return pageSize != null && pageSize.getDouble("height") != null ? pageSize.getDoubleValue("height") : DEFAULT_PAGE_HEIGHT;
    }

    /**
     * 表格元素的数据行数：rows 为空时为 0
     */
    private static int rowCount(JSONObject table) {
        JSONArray rows = table.getJSONArray("rows");
        return rows != null ? rows.size() : 0;
    }

    /**
     * 表格可容纳的数据行数：元素高度与到页面底部（留 8 磅）的空间取小，扣掉表头后按行高算；放不下表头和一行时为 0（会与下方元素重叠，不画）
     */
    private static int tableCapacity(JSONObject element, JSONObject transform, float pageHeight) {
        float headerHeight = number(element, "headerHeight", 26);
        float rowHeight = number(element, "rowHeight", 24);
        float pageSpan = pageHeight - transform.getFloatValue("top") - 8;
        float height = transform.getFloatValue("height");
        float available = height > 0 ? Math.min(height, pageSpan) : pageSpan;
        return Math.max(0, (int) Math.floor((available - headerHeight) / Math.max(1, rowHeight)));
    }

    // ========== 表格分页 ==========

    /**
     * 一页上数据行超出元素高度的表格：只支持常规写法时分页（见 {@link TableFlow}），其余写法报错，不截断、不改未知模板的排版。
     * 是否超出沿用 {@link #tableCapacity}，没有超出的表格照旧画在一页里
     *
     * @param visible 该页未隐藏的元素，按绘制顺序
     * @return 分页的版面；没有表格超出、分页后仍是一页，或有问题时为 null（问题追加到 issues）
     */
    private static TableFlow planTableFlow(JSONObject snapshot, JSONObject doc, JSONObject page, int pageNumber,
                                           List<JSONObject> visible, List<String> issues) {
        double pageHeight = pageHeight(page, doc);
        // 1. 超出元素高度的表格；同页的表格、列表个数，有没有自动撑高的文本；元素缺位置尺寸时校验已报错，不再分页
        List<JSONObject> overflowing = new ArrayList<>();
        int tableOrListCount = 0;
        boolean expandText = false;
        for (JSONObject element : visible) {
            String type = element.getString("type");
            JSONObject transform = element.getJSONObject("transform");
            if (!hasLayout(transform)) {
                return null;
            }
            if ("table".equals(type) || "list".equals(type)) {
                tableOrListCount++;
            }
            if ("text".equals(type) && "expand".equals(element.getString("overflow"))) {
                expandText = true;
            }
            // 只有表格读 columns：文本的 columns 是栏数
            if (!"table".equals(type)) {
                continue;
            }
            JSONArray columns = element.getJSONArray("columns");
            if (columns != null && !columns.isEmpty()) {
                int capacity = tableCapacity(element, transform, (float) pageHeight);
                if (capacity > 0 && rowCount(element) > capacity) {
                    overflowing.add(element);
                }
            }
        }
        if (overflowing.isEmpty()) {
            return null;
        }
        // 2. 不支持的分页写法：列出行数和原因
        double[] margins = verticalMargins(doc);
        boolean unsupported = false;
        for (JSONObject table : overflowing) {
            String reason = paginationUnsupportedReason(snapshot, table, overflowing.size(), tableOrListCount, expandText,
                    visible, pageHeight, margins);
            if (reason != null) {
                issues.add(overflowIssue(table, pageNumber, pageHeight, reason));
                unsupported = true;
            }
        }
        if (unsupported) {
            return null;
        }
        // 3. 分页：排出来超出页面的版式同样报错
        JSONObject table = overflowing.get(0);
        List<String> reasons = new ArrayList<>();
        TableFlow flow = TableFlow.plan(table, visible, pageHeight, margins[0], margins[1], reasons);
        if (!reasons.isEmpty()) {
            issues.add(overflowIssue(table, pageNumber, pageHeight, reasons.get(0)));
            return null;
        }
        return flow;
    }

    /**
     * 拼装表格超出且不能分页时的提示：页码、元素编号、数据行数与可容纳的行数，以及不能分页的原因
     */
    private static String overflowIssue(JSONObject table, int pageNumber, double pageHeight, String reason) {
        return "第 " + pageNumber + " 页的元素 " + table.getString("id") + "（table） 有 " + rowCount(table)
                + " 行数据，超过元素高度可容纳的 " + tableCapacity(table, table.getJSONObject("transform"), (float) pageHeight)
                + " 行（" + reason + "，请加大表格高度或减少数据）";
    }

    /**
     * 元素的位置、尺寸是否完整：left、top、width、height 都有值
     */
    private static boolean hasLayout(JSONObject transform) {
        return transform != null && transform.getFloat("left") != null && transform.getFloat("top") != null
                && transform.getFloat("width") != null && transform.getFloat("height") != null;
    }

    /**
     * 表格不能分页的原因，能分页时为 null。只移植 yudao-univer 常规的分页：一页一个表格、显示并重复表头、没有小计总计；
     * 它另有处理（或与服务端绘制不一致）的写法都报错
     */
    private static String paginationUnsupportedReason(JSONObject snapshot, JSONObject table, int overflowingCount,
                                                      int tableOrListCount, boolean expandText, List<JSONObject> visible,
                                                      double pageHeight, double[] margins) {
        if ("none".equals(table.getString("pagination"))) {
            // yudao-univer 截断超出的行（只给警告），这里不截断
            return "表格设置了不分页";
        }
        if (overflowingCount > 1 || tableOrListCount > 1) {
            return "同一页还有其他表格或列表，暂不支持表格分页";
        }
        if (Boolean.FALSE.equals(table.getBoolean("showHead")) || Boolean.FALSE.equals(table.getBoolean("repeatHeader"))) {
            return "不显示或不重复表头的表格暂不支持分页";
        }
        if (table.getBooleanValue("showPageSubtotal") || table.getBooleanValue("showGrandTotal")) {
            return "带小计、总计行的表格暂不支持分页";
        }
        if (isNonEmpty(table.get("merges")) || isNonEmpty(table.get("cellStyles"))) {
            // 服务端逐格画、不画合并与单元格样式，跨页后行号对应关系也会变，不能悄悄丢掉
            return "带合并单元格（merges）或单元格样式（cellStyles）的表格暂不支持分页";
        }
        if (number(table, "rowHeight", 24) <= 0 || number(table, "headerHeight", 26) < 0) {
            return "表格的行高、表头高度不合法，无法分页";
        }
        if (table.getJSONObject("transform").getFloatValue("angle") != 0) {
            return "旋转的表格暂不支持分页";
        }
        if (expandText) {
            return "同一页有自动撑高（overflow 为 expand）的文本，暂不支持表格分页";
        }
        if (hasStaticSchemaElements(snapshot)) {
            return "模板带每页固定元素（staticSchemaElements），暂不支持表格分页";
        }
        Set<String> ids = new HashSet<>();
        for (JSONObject element : visible) {
            if (StrUtil.isBlank(element.getString("id")) || !ids.add(element.getString("id"))) {
                return "同一页的元素编号缺失或重复，无法分页";
            }
        }
        if (TableFlow.deferOrphanHeader(table, pageHeight, margins[0], margins[1])) {
            return "表格到页面底部放不下表头和一行数据，需要整体移到下一页，暂不支持";
        }
        return null;
    }

    /**
     * 是否为非空的集合或 Map；其它类型（含 null）都按空处理
     */
    private static boolean isNonEmpty(Object value) {
        return (value instanceof Collection && !((Collection<?>) value).isEmpty())
                || (value instanceof Map && !((Map<?, ?>) value).isEmpty());
    }

    /**
     * 是否有每页都画的固定元素：document.metadata 或 metadata 的 staticSchemaElements（服务端不画）
     */
    private static boolean hasStaticSchemaElements(JSONObject snapshot) {
        JSONObject doc = snapshot.getJSONObject("document");
        for (JSONObject holder : Arrays.asList(doc != null ? doc.getJSONObject("metadata") : null, snapshot.getJSONObject("metadata"))) {
            JSONArray elements = holder != null ? holder.getJSONArray("staticSchemaElements") : null;
            if (elements != null && !elements.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 页边距的上、下（pt），同 yudao-univer 的 marginTopPt、marginBottomPt：document.margins 为 [上, 右, 下, 左]，缺省、负数为 0
     */
    private static double[] verticalMargins(JSONObject doc) {
        JSONArray margins = doc.getJSONArray("margins");
        double top = 0;
        double bottom = 0;
        if (margins != null) {
            top = margins.size() > 0 && margins.get(0) instanceof Number ? Math.max(0, margins.getDoubleValue(0)) : 0;
            bottom = margins.size() > 2 && margins.get(2) instanceof Number ? Math.max(0, margins.getDoubleValue(2)) : 0;
        }
        return new double[]{top, bottom};
    }

    /**
     * 一页上表格分页的版面，移植 yudao-univer exportPdfBytes（pdf-exporter.ts，1.6.216）的 paginatePdfTableRows 与 tableFlowPlan，
     * 只取一页一个表格、显示并重复表头、没有小计总计的情况：
     * 1. 每页的数据行数：元素高度与到页面底部（留出下边距，至少 8 磅）的空间取小，扣掉表头后按行高算，首页与续页相同
     * 2. 一个逻辑页展开成多个物理页，每页都是同一底图页（或空白页）；续页的表格从 continuationTop 开始，重复表头，斑马纹按全局行号
     * 3. 表格上方（top 小于表格）的元素只画在第一页；含 {{page}}、{{totalPages}} 的文本每页原位置都画，
     *    在表格上方时续页表格从原位置开始，否则从上边距（缺省 36，至少 24）开始
     * 4. 其余元素（top 不小于表格）只画一次：末页放得下时接在表格后（与表格保持原间距，表格侧边的至少 12 磅），
     *    否则另起一页，从上边距开始并保持相互位置
     * 5. 与 yudao-univer 的差异：排出来超出页面下边距、实际页面（底图页）高度与快照的页面尺寸不一致时报错，不画出页面
     */
    static final class TableFlow {

        /**
         * 分页的表格编号
         */
        private final String tableId;
        /**
         * 各页的数据行：[起始下标, 行数]
         */
        private final List<int[]> chunks;
        /**
         * 只画在第一页的元素编号
         */
        private final Set<String> aboveOnceIds;
        /**
         * 表后元素的新位置（top）：key 为元素编号，只画在 {@link #trailingPage}
         */
        private final Map<String, Float> trailingTops;
        /**
         * 表后元素所在的页（从 0 开始）
         */
        private final int trailingPage;
        /**
         * 续页表格的 top
         */
        private final float continuationTop;
        /**
         * 展开后的物理页数
         */
        private final int pageCount;
        /**
         * 排版用的页面高度：生成时实际页面（底图页以底图为准）的高度要与它一致
         */
        private final double pageHeight;

        private TableFlow(String tableId, List<int[]> chunks, Set<String> aboveOnceIds, Map<String, Float> trailingTops,
                          int trailingPage, float continuationTop, int pageCount, double pageHeight) {
            this.tableId = tableId;
            this.chunks = chunks;
            this.aboveOnceIds = aboveOnceIds;
            this.trailingTops = trailingTops;
            this.trailingPage = trailingPage;
            this.continuationTop = continuationTop;
            this.pageCount = pageCount;
            this.pageHeight = pageHeight;
        }

        /**
         * 是否要把整个表格移到下一页（yudao-univer 的 shouldDeferOrphanHeader），这种写法不支持
         */
        static boolean deferOrphanHeader(JSONObject table, double pageHeight, double marginTop, double marginBottom) {
            if (table.getBoolean("avoidOrphanHeader") != null && !table.getBooleanValue("avoidOrphanHeader")) {
                return false;
            }
            double headerHeight = number(table, "headerHeight", 26);
            double rowHeight = number(table, "rowHeight", 24);
            double top = table.getJSONObject("transform").getDoubleValue("top");
            double remaining = pageHeight - top - Math.max(4, marginBottom);
            return top > Math.max(36, marginTop) && remaining < headerHeight + rowHeight;
        }

        /**
         * 算出分页的版面；分页后只有一页时为 null（照旧画在一页里，同 yudao-univer 只在多于一页时流转）。
         * 排出来会超出页面下边距（至少 8 磅）的版式不支持（yudao-univer 照画，会画出页面）：首页至少一行、续页从上边距开始、
         * 表后元素另起一页后仍放不下；原因追加到 reasons，返回 null
         */
        static TableFlow plan(JSONObject table, List<JSONObject> visible, double pageHeight, double marginTop, double marginBottom,
                              List<String> reasons) {
            JSONObject transform = table.getJSONObject("transform");
            double headerHeight = number(table, "headerHeight", 26);
            double rowHeight = number(table, "rowHeight", 24);
            double tableTop = transform.getDoubleValue("top");
            double tableHeight = transform.getDoubleValue("height");
            double bottomLimit = pageHeight - Math.max(8, marginBottom);
            // 1. 每页的数据行
            double maxPageSpan = Math.max(headerHeight + rowHeight, pageHeight - tableTop - Math.max(8, marginBottom));
            double available = tableHeight > 0 ? Math.min(tableHeight, maxPageSpan) : maxPageSpan;
            int perPage = (int) Math.max(1, Math.floor((available - headerHeight) / rowHeight));
            int rowCount = rowCount(table);
            List<int[]> chunks = new ArrayList<>();
            for (int start = 0; start < rowCount; start += perPage) {
                chunks.add(new int[]{start, Math.min(perPage, rowCount - start)});
            }
            if (chunks.size() <= 1) {
                return null;
            }
            if (tableTop + headerHeight + chunks.get(0)[1] * rowHeight > bottomLimit) {
                reasons.add("首页表格到页面下边距放不下表头和一行数据，暂不支持");
                return null;
            }
            // 2. 其余元素：表格上方的只画一次；页码文本每页都画；其余为表后元素
            Set<String> aboveOnceIds = new HashSet<>();
            List<JSONObject> trailing = new ArrayList<>();
            boolean repeatingAbove = false;
            for (JSONObject other : visible) {
                if (other == table) {
                    continue;
                }
                double top = other.getJSONObject("transform").getDoubleValue("top");
                if ("text".equals(other.getString("type"))
                        && PAGE_TOKEN_BANNER.matcher(StrUtil.nullToEmpty(other.getString("content"))).find()) {
                    repeatingAbove = repeatingAbove || top < tableTop;
                    continue;
                }
                if (top < tableTop) {
                    aboveOnceIds.add(other.getString("id"));
                } else {
                    trailing.add(other);
                }
            }
            double baseStart = Math.max(24, marginTop > 0 ? marginTop : 36);
            double continuationTop = repeatingAbove ? tableTop : baseStart;
            // 续页的表格从 continuationTop 开始（可能低于首页），每页行数同首页，要放得下
            if (continuationTop + headerHeight + chunks.get(1)[1] * rowHeight > bottomLimit) {
                reasons.add("续页表格从顶部 " + NumberUtil.toStr(continuationTop) + " 磅开始放不下每页 " + perPage + " 行，暂不支持");
                return null;
            }
            int lastIndex = chunks.size() - 1;
            double lastTableBottom = continuationTop + headerHeight + chunks.get(lastIndex)[1] * rowHeight;
            // 3. 表后元素：末页放得下时接在表格后，否则另起一页
            Map<String, Float> trailingTops = new HashMap<>();
            int trailingPage = lastIndex;
            int pageCount = chunks.size();
            if (!trailing.isEmpty()) {
                double tableBottom = tableTop + tableHeight;
                boolean fits = true;
                for (JSONObject other : trailing) {
                    JSONObject otherTransform = other.getJSONObject("transform");
                    double gap = trailingGap(otherTransform.getDoubleValue("top"), tableTop, tableBottom);
                    fits = fits && lastTableBottom + gap + otherTransform.getDoubleValue("height") <= bottomLimit;
                }
                if (fits) {
                    for (JSONObject other : trailing) {
                        double top = other.getJSONObject("transform").getDoubleValue("top");
                        trailingTops.put(other.getString("id"), (float) (lastTableBottom + trailingGap(top, tableTop, tableBottom)));
                    }
                } else {
                    trailingPage = chunks.size();
                    pageCount++;
                    double minTop = Double.MAX_VALUE;
                    for (JSONObject other : trailing) {
                        minTop = Math.min(minTop, other.getJSONObject("transform").getDoubleValue("top"));
                    }
                    for (JSONObject other : trailing) {
                        JSONObject otherTransform = other.getJSONObject("transform");
                        double top = baseStart + (otherTransform.getDoubleValue("top") - minTop);
                        if (top + otherTransform.getDoubleValue("height") > bottomLimit) {
                            reasons.add("表后元素 " + other.getString("id") + " 另起一页后仍超出页面，暂不支持");
                            return null;
                        }
                        trailingTops.put(other.getString("id"), (float) top);
                    }
                }
            }
            return new TableFlow(table.getString("id"), chunks, aboveOnceIds, trailingTops, trailingPage,
                    (float) continuationTop, pageCount, pageHeight);
        }

        /**
         * 表后元素与表格的间距：在表格下方时为到表格底边的距离，在表格侧边时为到表格顶边的距离（至少 12 磅）
         */
        private static double trailingGap(double top, double tableTop, double tableBottom) {
            return top >= tableBottom ? top - tableBottom : Math.max(12, top - tableTop);
        }

    }

    /**
     * 某页按绘制顺序的元素：elementOrderByPage，没有时按 elementsByPage 的顺序；顺序里找不到的编号跳过（同 yudao-univer）
     */
    private static List<JSONObject> pageElements(JSONObject snapshot, String pageId) {
        List<JSONObject> result = new ArrayList<>();
        JSONObject editState = snapshot.getJSONObject("editState");
        JSONObject elementsByPage = editState != null ? editState.getJSONObject("elementsByPage") : null;
        JSONObject elements = elementsByPage != null ? elementsByPage.getJSONObject(pageId) : null;
        if (elements == null) {
            return result;
        }
        JSONObject orderByPage = editState.getJSONObject("elementOrderByPage");
        JSONArray order = orderByPage != null ? orderByPage.getJSONArray(pageId) : null;
        Collection<String> ids = order != null ? order.toJavaList(String.class) : elements.keySet();
        for (String id : ids) {
            if (id != null && elements.get(id) instanceof Map) {
                result.add(elements.getJSONObject(id));
            }
        }
        return result;
    }

    // ========== 页面 ==========

    /**
     * 逐页生成：底图页（或空白页）加上页面设置，再按绘制顺序叠加元素
     */
    private void render() throws IOException {
        JSONObject doc = snapshot.getJSONObject("document");
        JSONObject metadata = snapshot.getJSONObject("metadata") != null ? snapshot.getJSONObject("metadata") : new JSONObject();
        boolean excludeBase = metadata.getBooleanValue("excludeBasePdfOnExport");
        // 1. 底图：只接受 data URI，去掉活动内容
        loadBase(snapshot.getJSONObject("sourceDocumentRef"));
        // 2. 逐页：页码从 startPageNumber 开始，按物理页计（表格分页的页面展开成多页，见 TableFlow）
        JSONArray pageOrder = doc.getJSONArray("pageOrder");
        int start = Math.max(1, metadata.getIntValue("startPageNumber", 1));
        int physicalCount = 0;
        for (int p = 0; p < pageOrder.size(); p++) {
            TableFlow flow = tableFlows.get(pageOrder.getString(p));
            physicalCount += flow != null ? flow.pageCount : 1;
        }
        int totalPages = start + physicalCount - 1;
        int physical = 0;
        for (int p = 0; p < pageOrder.size(); p++) {
            String pageId = pageOrder.getString(p);
            JSONObject pageMeta = doc.getJSONObject("pages").getJSONObject(pageId);
            boolean basePage = pageMeta.get("sourcePageNumber") != null && !excludeBase;
            TableFlow flow = tableFlows.get(pageId);
            int chunkCount = flow != null ? flow.pageCount : 1;
            for (int chunk = 0; chunk < chunkCount; chunk++, physical++) {
                renderPage(pageId, pageMeta, doc, excludeBase, basePage, p + 1, flow, chunk,
                        new int[]{start + physical, totalPages});
            }
        }
    }

    /**
     * 生成一个物理页：底图页（或空白页）、页面设置、元素；表格分页时按 flow 只画该页的数据行与元素
     *
     * @param pageNumber 逻辑页号（从 1 开始），报错时用
     * @param flow       表格分页的版面，没有分页时为 null
     * @param chunk      分页的第几页（从 0 开始），没有分页时为 0
     * @param numbers    [物理页码, 总页数]，替换 {{page}}、{{totalPages}}
     */
    private void renderPage(String pageId, JSONObject pageMeta, JSONObject doc, boolean excludeBase, boolean basePage,
                            int pageNumber, TableFlow flow, int chunk, int[] numbers) throws IOException {
        PDPage page = createPage(pageMeta, doc, excludeBase, pageNumber);
        JSONObject cropBox = pageMeta.getJSONObject("cropBox");
        if (basePage && cropBox != null && !coversPage(cropBox, page.getMediaBox())) {
            // 裁剪只改变显示范围，裁掉的底图内容仍在文件里，不能当作已去掉
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "第 " + pageNumber + " 页裁剪了底图页（cropBox）：裁剪只改变显示范围，"
                    + "裁掉的底图内容仍会留在导出文件里，请去掉裁剪，或把底图裁好后重新导入");
        }
        if (publicOutput && cropBox != null && !coversPage(cropBox, page.getMediaBox())) {
            // 公开输出：空白页的裁剪同样只改变显示范围，裁掉的业务数据仍在文件里
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "第 " + pageNumber + " 页设置了裁剪（cropBox）：匿名分享不支持页面裁剪，"
                    + "裁掉的内容仍会留在文件里，请去掉裁剪");
        }
        if (flow != null && cropBox != null && !coversPage(cropBox, page.getMediaBox())) {
            // 分页新增的各页沿用同一裁剪框，会把各页已有的明细裁掉
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "第 " + pageNumber + " 页的表格需要分页，但页面设置了裁剪（cropBox）："
                    + "新增的各页会裁掉已有明细，请去掉裁剪");
        }
        if (flow != null && Math.abs(page.getMediaBox().getHeight() - flow.pageHeight) > 0.5) {
            // 分页按快照的页面尺寸排版，实际页面（底图页）高度不同时，续页、表后元素的位置无法确认
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "第 " + pageNumber + " 页的表格需要分页，但实际页面高度（"
                    + NumberUtil.toStr(page.getMediaBox().getHeight()) + " 磅）与页面尺寸（" + NumberUtil.toStr(flow.pageHeight)
                    + " 磅）不一致，请重新导入底图或调整页面尺寸");
        }
        try (PDPageContentStream cs = new PDPageContentStream(document, page,
                PDPageContentStream.AppendMode.APPEND, true, true)) {
            PDRectangle mediaBox = page.getMediaBox();
            Frame frame = new Frame(mediaBox.getLowerLeftX(), mediaBox.getLowerLeftY() + mediaBox.getHeight(),
                    numbers[0], numbers[1]);
            // 1. 底图页上可见注释的外观（公开输出时已随底图渲染进图片）
            if (basePage && !publicOutput) {
                drawAnnotationAppearances(cs, base.getPage(pageMeta.getIntValue("sourcePageNumber") - 1));
            }
            // 2. 非底图页的背景色
            if (!excludeBase && !basePage) {
                float[] background = color(pageMeta.getString("backgroundColor"));
                if (background != null && !StrUtil.equalsIgnoreCase("#ffffff", pageMeta.getString("backgroundColor"))) {
                    cs.setNonStrokingColor(background[0], background[1], background[2]);
                    cs.addRect(mediaBox.getLowerLeftX(), mediaBox.getLowerLeftY(), mediaBox.getWidth(), mediaBox.getHeight());
                    cs.fill();
                }
            }
            // 3. 元素：表格分页时，分页的表格只画本页的数据行，其余元素按 flow 决定画不画、画在哪
            for (JSONObject element : pageElements(snapshot, pageId)) {
                if (element.getBooleanValue("hidden")) {
                    continue;
                }
                float top = element.getJSONObject("transform").getFloatValue("top");
                int[] rows = null;
                if (flow != null) {
                    String id = element.getString("id");
                    if (flow.tableId.equals(id)) {
                        if (chunk >= flow.chunks.size()) {
                            continue;
                        }
                        rows = flow.chunks.get(chunk);
                        top = chunk > 0 ? flow.continuationTop : top;
                    } else if (flow.aboveOnceIds.contains(id)) {
                        if (chunk != 0) {
                            continue;
                        }
                    } else if (flow.trailingTops.containsKey(id)) {
                        if (chunk != flow.trailingPage) {
                            continue;
                        }
                        top = flow.trailingTops.get(id);
                    }
                }
                drawElement(cs, element, frame, top, rows);
            }
        }
        // 4. 旋转、裁剪框（底图页只接受不裁内容的裁剪框，见上）
        if (pageMeta.get("rotation") instanceof Number) {
            page.setRotation(pageMeta.getIntValue("rotation"));
        }
        if (cropBox != null && !basePage) {
            PDRectangle mediaBox = page.getMediaBox();
            float top = cropBox.getFloatValue("top");
            float height = cropBox.getFloatValue("height");
            page.setCropBox(new PDRectangle(mediaBox.getLowerLeftX() + cropBox.getFloatValue("left"),
                    mediaBox.getLowerLeftY() + Math.max(0, mediaBox.getHeight() - top - height),
                    cropBox.getFloatValue("width"), height));
        }
    }

    /**
     * 读取底图：data URI 解码后加载，去掉活动内容；没有底图时为 null
     */
    private void loadBase(JSONObject sourceDocumentRef) throws IOException {
        String dataUri = sourceDocumentRef != null ? sourceDocumentRef.getString("dataUri") : null;
        if (StrUtil.isBlank(dataUri)) {
            return;
        }
        Matcher matcher = PDF_DATA_URI.matcher(dataUri.trim());
        if (!matcher.matches()) {
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "底图只支持内嵌的 PDF（data:application/pdf;base64），不读取外部地址");
        }
        byte[] content;
        try {
            content = Base64.decode(matcher.group(2).replaceAll("\\s", ""));
        } catch (RuntimeException ex) {
            throw exception(AJ_PDF_EXPORT_FAILED, "底图不是合法的 base64");
        }
        if (!AjPdfImporter.hasPdfHeader(content)) {
            throw exception(AJ_PDF_EXPORT_FAILED, "底图不是 PDF 文件");
        }
        base = AjPdfImporter.load(content);
        AjPdfSanitizer.sanitize(base);
    }

    /**
     * 新建一页：引用底图的页复制底图那一页（资源字典复制一层，叠加内容不影响底图的其他引用），否则按页尺寸新建空白页
     */
    private PDPage createPage(JSONObject pageMeta, JSONObject doc, boolean excludeBase, int pageNumber) throws IOException {
        Integer sourcePageNumber = pageMeta.getInteger("sourcePageNumber");
        // 1. 底图页
        if (sourcePageNumber != null && !excludeBase) {
            if (base == null) {
                throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "第 " + pageNumber + " 页引用了底图第 " + sourcePageNumber + " 页，但快照里没有底图");
            }
            if (sourcePageNumber < 1 || sourcePageNumber > base.getNumberOfPages()) {
                throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "第 " + pageNumber + " 页引用的底图第 " + sourcePageNumber
                        + " 页不存在（底图共 " + base.getNumberOfPages() + " 页）");
            }
            return publicOutput ? rasterBasePage(base.getPage(sourcePageNumber - 1), sourcePageNumber)
                    : copyBasePage(base.getPage(sourcePageNumber - 1), sourcePageNumber);
        }
        // 2. 空白页：页尺寸；不画底图时，没有页尺寸的取底图对应页的尺寸（同 yudao-univer）
        JSONObject size = pageMeta.getJSONObject("pageSize");
        float width;
        float height;
        if (size == null && excludeBase && sourcePageNumber != null && base != null
                && sourcePageNumber >= 1 && sourcePageNumber <= base.getNumberOfPages()) {
            PDRectangle mediaBox = base.getPage(sourcePageNumber - 1).getMediaBox();
            width = mediaBox.getWidth();
            height = mediaBox.getHeight();
        } else {
            JSONObject effective = size != null ? size : doc.getJSONObject("pageSize");
            width = effective != null ? number(effective, "width", DEFAULT_PAGE_WIDTH) : DEFAULT_PAGE_WIDTH;
            height = effective != null ? number(effective, "height", DEFAULT_PAGE_HEIGHT) : DEFAULT_PAGE_HEIGHT;
        }
        PDPage page = new PDPage(new PDRectangle(width, height));
        document.addPage(page);
        return page;
    }

    /**
     * 复制底图的一页，成为独立的新页：输出文件里不带底图的其他页
     *
     * 不用 PDDocument#importPage：它浅复制页面字典，注释的 /P、/Parent 等引用会把底图的页树、其他页一起写进输出文件。这里只复制：
     * 1. 页面框（MediaBox、CropBox）、旋转、透明组（Group）、UserUnit，及内容流本身
     * 2. 资源：只留内容流里用到名字的（底图常把整份文件的资源放在一个字典里给各页共用），新加的资源写进复制出来的字典
     * 3. 注释不复制：可见注释的外观在绘制时画进页面内容，见 {@link #drawAnnotationAppearances(PDPageContentStream, PDPage)}
     */
    private PDPage copyBasePage(PDPage source, int sourcePageNumber) throws IOException {
        PDRectangle mediaBox = source.getMediaBox();
        PDPage page = new PDPage(copyBox(mediaBox));
        PDRectangle cropBox = source.getCropBox();
        if (cropBox != null && !sameBox(cropBox, mediaBox)) {
            page.setCropBox(copyBox(cropBox));
        }
        page.setRotation(source.getRotation());
        COSDictionary dict = page.getCOSObject();
        for (COSName key : Arrays.asList(COSName.GROUP, COSName.getPDFName("UserUnit"))) {
            if (source.getCOSObject().containsKey(key)) {
                dict.setItem(key, source.getCOSObject().getItem(key));
            }
        }
        // 内容流为数组时复制数组：追加叠加内容会改数组本身，同一底图页用在多页时互不影响
        COSBase contents = source.getCOSObject().getDictionaryObject(COSName.CONTENTS);
        if (contents instanceof COSArray) {
            COSArray copy = new COSArray();
            for (int i = 0; i < ((COSArray) contents).size(); i++) {
                copy.add(((COSArray) contents).get(i));
            }
            dict.setItem(COSName.CONTENTS, copy);
        } else if (contents != null) {
            dict.setItem(COSName.CONTENTS, source.getCOSObject().getItem(COSName.CONTENTS));
        }
        PDResources resources = source.getResources();
        page.setResources(resources != null ? new PDResources(copyResources(resources.getCOSObject(),
                usedResourceNames(source, sourcePageNumber))) : new PDResources());
        document.addPage(page);
        return page;
    }

    /**
     * 公开输出的底图页：底图那一页（含注释外观）渲染成图片，画在新页上，新页不引用底图的任何对象
     *
     * 图片覆盖整个 MediaBox，叠加坐标同后台；底图页自带的裁剪框与 MediaBox 不同、带旋转时，渲染范围、方向与叠加坐标对不上，报错。
     * 旋转、裁剪框的判定同导入（{@link AjPdfImporter#pageRotation(PDPage)}、{@link AjPdfImporter#pageCropMatches(PDPage)}：
     * 原始数字、继承值、0.01pt 误差），导入成功的底图在这里不会因为单精度误差被拒
     */
    private PDPage rasterBasePage(PDPage source, int sourcePageNumber) throws IOException {
        // 1. 校验：渲染范围是 CropBox、方向含 /Rotate，只接受与 MediaBox 一致、不旋转的底图页
        Double rotation = AjPdfImporter.pageRotation(source);
        if (rotation == null || rotation != 0) {
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "底图第 " + sourcePageNumber + " 页带旋转（/Rotate "
                    + (rotation == null ? "格式不正确" : NumberUtil.toStr(rotation)) + "）：匿名分享暂不支持，请把底图转正后重新导入");
        }
        PDRectangle mediaBox = source.getMediaBox();
        if (!Boolean.TRUE.equals(AjPdfImporter.pageCropMatches(source))) {
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "底图第 " + sourcePageNumber + " 页自带裁剪框（CropBox）：裁掉的内容仍在底图里，"
                    + "匿名分享暂不支持，请把底图裁好（或去掉裁剪）后重新导入");
        }
        float dpi = publicBaseDpi(sourcePageNumber, mediaBox.getWidth(), mediaBox.getHeight());
        // 2. 渲染成图片（同一底图页只渲染一次），铺满新页
        PDImageXObject image = baseImages.get(sourcePageNumber);
        if (image == null) {
            BufferedImage rendered;
            try {
                rendered = new PDFRenderer(base).renderImageWithDPI(sourcePageNumber - 1, dpi, ImageType.RGB);
            } catch (IOException | RuntimeException ex) {
                log.warn("[rasterBasePage][底图第({}) 页渲染失败]", sourcePageNumber, ex);
                throw exception(AJ_PDF_EXPORT_FAILED, "底图第 " + sourcePageNumber + " 页无法渲染");
            }
            image = JPEGFactory.createFromImage(document, rendered, PUBLIC_BASE_JPEG_QUALITY);
            baseImages.put(sourcePageNumber, image);
        }
        PDPage page = new PDPage(new PDRectangle(mediaBox.getWidth(), mediaBox.getHeight()));
        document.addPage(page);
        try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
            cs.drawImage(image, 0, 0, mediaBox.getWidth(), mediaBox.getHeight());
        }
        return page;
    }

    /**
     * 公开输出时底图页的渲染分辨率：默认 {@link #PUBLIC_BASE_DPI}，超大页面按像素上限降低（页面尺寸来自底图文件，不受快照控制）
     *
     * PDFBox 位图边长为 floor(页面 pt × dpi / 72)，至少 1 像素；按总像素、单边像素取最小的缩放
     */
    static float publicBaseDpi(int sourcePageNumber, float width, float height) {
        if (!Float.isFinite(width) || !Float.isFinite(height) || width <= 0 || height <= 0) {
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "底图第 " + sourcePageNumber + " 页的页面尺寸（MediaBox）无效");
        }
        double scale = PUBLIC_BASE_DPI / 72d;
        double cap = Math.min(Math.sqrt(PUBLIC_BASE_MAX_PIXELS / ((double) width * height)),
                Math.min(PUBLIC_BASE_MAX_SIDE / (double) width, PUBLIC_BASE_MAX_SIDE / (double) height));
        if (cap < scale) {
            scale = cap * 0.999; // 留出 float 舍入的余量，保证不超上限
        }
        return (float) (scale * 72d);
    }

    /**
     * 裁剪框（快照坐标，左上角原点）是否覆盖整页：覆盖时等于不裁剪
     */
    private static boolean coversPage(JSONObject cropBox, PDRectangle mediaBox) {
        float left = cropBox.getFloatValue("left");
        float top = cropBox.getFloatValue("top");
        return left <= 0.5f && top <= 0.5f && left + cropBox.getFloatValue("width") >= mediaBox.getWidth() - 0.5f
                && top + cropBox.getFloatValue("height") >= mediaBox.getHeight() - 0.5f;
    }

    private static PDRectangle copyBox(PDRectangle box) {
        return new PDRectangle(box.getLowerLeftX(), box.getLowerLeftY(), box.getWidth(), box.getHeight());
    }

    /**
     * 两个页面框是否一致：允许 0.01 pt 的误差
     */
    private static boolean sameBox(PDRectangle a, PDRectangle b) {
        return Math.abs(a.getLowerLeftX() - b.getLowerLeftX()) < 0.01f && Math.abs(a.getLowerLeftY() - b.getLowerLeftY()) < 0.01f
                && Math.abs(a.getWidth() - b.getWidth()) < 0.01f && Math.abs(a.getHeight() - b.getHeight()) < 0.01f;
    }

    /**
     * 内容流里出现的全部名字（Do、Tf、gs、cs、scn、sh、BDC 等操作数）：资源只留这些名字，宁多勿少
     */
    private static Set<COSName> usedResourceNames(PDPage source, int sourcePageNumber) {
        Set<COSName> names = new HashSet<>();
        try {
            PDFStreamParser parser = new PDFStreamParser(source);
            for (Object token = parser.parseNextToken(); token != null; token = parser.parseNextToken()) {
                if (token instanceof COSName) {
                    names.add((COSName) token);
                }
            }
        } catch (IOException | RuntimeException ex) {
            log.warn("[usedResourceNames][底图第({}) 页内容解析失败]", sourcePageNumber, ex);
            throw exception(AJ_PDF_EXPORT_FAILED, "底图第 " + sourcePageNumber + " 页的内容无法解析");
        }
        return names;
    }

    /**
     * 复制资源字典的第一、二层，第二层只留用到的名字（字体、图片等资源对象本身共用）；新加的资源只写进复制出来的字典。
     * 颜色空间的 DefaultGray、DefaultRGB、DefaultCMYK 不按名字引用，保留
     */
    private static COSDictionary copyResources(COSDictionary source, Set<COSName> usedNames) {
        COSDictionary copy = new COSDictionary();
        for (COSName key : source.keySet()) {
            COSBase value = source.getDictionaryObject(key);
            if (!(value instanceof COSDictionary)) {
                copy.setItem(key, source.getItem(key));
                continue;
            }
            COSDictionary category = new COSDictionary();
            for (COSName name : ((COSDictionary) value).keySet()) {
                if (usedNames.contains(name) || (COSName.COLORSPACE.equals(key) && name.getName().startsWith("Default"))) {
                    category.setItem(name, ((COSDictionary) value).getItem(name));
                }
            }
            copy.setItem(key, category);
        }
        return copy;
    }

    /**
     * 注释是否显示：弹出窗口（Popup）默认关闭不显示；隐藏（Hidden）、不显示（NoView）的不显示
     */
    static boolean isVisibleAnnotation(PDAnnotation annotation) {
        return !"Popup".equals(annotation.getSubtype()) && !annotation.isHidden() && !annotation.isNoView();
    }

    /**
     * 把底图页上可见注释的外观（Normal appearance）按 PDF 规范 12.5.5 画进页面内容：外观的 BBox 经其 Matrix 变换后映射到注释的 Rect。
     * 注释已去掉活动内容（见 {@link AjPdfSanitizer}）；没有外观的注释不画（导入时提示）
     */
    private static void drawAnnotationAppearances(PDPageContentStream cs, PDPage source) throws IOException {
        for (PDAnnotation annotation : source.getAnnotations()) {
            PDAppearanceStream appearance = isVisibleAnnotation(annotation) ? annotation.getNormalAppearanceStream() : null;
            PDRectangle rect = annotation.getRectangle();
            PDRectangle bbox = appearance != null ? appearance.getBBox() : null;
            if (bbox == null || rect == null || rect.getWidth() <= 0 || rect.getHeight() <= 0) {
                continue;
            }
            Rectangle2D box = bbox.transform(appearance.getMatrix()).getBounds2D();
            if (box.getWidth() <= 0 || box.getHeight() <= 0) {
                continue;
            }
            Matrix matrix = Matrix.getTranslateInstance(rect.getLowerLeftX(), rect.getLowerLeftY());
            matrix.scale((float) (rect.getWidth() / box.getWidth()), (float) (rect.getHeight() / box.getHeight()));
            matrix.translate((float) -box.getX(), (float) -box.getY());
            cs.saveGraphicsState();
            cs.transform(matrix);
            cs.drawForm(appearance);
            cs.restoreGraphicsState();
        }
    }

    /**
     * 页面坐标：快照的左上角原点换算成 PDF 坐标；当前页的页码
     */
    private static final class Frame {

        /**
         * 页面左边的 PDF 横坐标
         */
        private final float originX;
        /**
         * 页面顶边的 PDF 纵坐标
         */
        private final float originTop;
        /**
         * 当前页码
         */
        private final int pageNumber;
        /**
         * 总页数
         */
        private final int totalPages;

        private Frame(float originX, float originTop, int pageNumber, int totalPages) {
            this.originX = originX;
            this.originTop = originTop;
            this.pageNumber = pageNumber;
            this.totalPages = totalPages;
        }

        private float x(float left) {
            return originX + left;
        }

        /**
         * @return 快照里 top 对应的 PDF 纵坐标（向上为正）
         */
        private float y(float top) {
            return originTop - top;
        }

    }

    // ========== 元素 ==========

    /**
     * 画一个元素
     *
     * @param snapshotTop 元素的 top（快照坐标）：通常为 transform.top，表格分页时为续页、表后的位置
     * @param tableRows   表格分页时本页的数据行 [起始下标, 行数]，否则为 null（画全部数据行）
     */
    private void drawElement(PDPageContentStream cs, JSONObject element, Frame frame, float snapshotTop, int[] tableRows)
            throws IOException {
        JSONObject transform = element.getJSONObject("transform");
        float left = frame.x(transform.getFloatValue("left"));
        float top = frame.y(snapshotTop);
        float width = transform.getFloatValue("width");
        float height = transform.getFloatValue("height");
        String type = element.getString("type");
        cs.saveGraphicsState();
        try {
            // 1. 旋转：绕元素中心顺时针
            float angle = transform.getFloatValue("angle");
            if (angle != 0) {
                float cx = left + width / 2;
                float cy = top - height / 2;
                cs.transform(Matrix.getTranslateInstance(cx, cy));
                cs.transform(Matrix.getRotateInstance(Math.toRadians(-angle), 0, 0));
                cs.transform(Matrix.getTranslateInstance(-cx, -cy));
            }
            // 2. 透明度：高亮默认 0.38，其余默认 1
            Float opacity = element.getFloat("opacity");
            if (opacity == null && "shape".equals(type) && "highlight".equals(element.getString("shapeType"))) {
                opacity = 0.38f;
            }
            if (opacity != null && opacity < 1) {
                PDExtendedGraphicsState state = new PDExtendedGraphicsState();
                state.setNonStrokingAlphaConstant(Math.max(0, opacity));
                state.setStrokingAlphaConstant(Math.max(0, opacity));
                cs.setGraphicsStateParameters(state);
            }
            // 3. 按类型绘制
            switch (type) {
                case "text":
                    drawTextElement(cs, element, left, top, width, height, frame);
                    break;
                case "list":
                    drawListElement(cs, element, left, top, width, height, frame);
                    break;
                case "image":
                    drawImageElement(cs, element, left, top, width, height);
                    break;
                case "table":
                    drawTableElement(cs, element, left, top, width, tableRows);
                    break;
                case "shape":
                    drawShapeElement(cs, element, left, top, width, height);
                    break;
                case "line":
                    drawLine(cs, left, top, width, height, element.getString("strokeColor"),
                            number(element, "strokeWidth", 1.5f), dash(element),
                            element.getBooleanValue("startArrow"), element.getBooleanValue("endArrow"));
                    break;
                case "ellipse":
                    drawEllipseElement(cs, element, left, top, width, height);
                    break;
                case "polygon":
                    drawPolygonElement(cs, element, left, top, width, height);
                    break;
                default:
                    // 校验时已拒绝
                    break;
            }
        } finally {
            cs.restoreGraphicsState();
        }
    }

    private void drawShapeElement(PDPageContentStream cs, JSONObject element, float left, float top, float width, float height)
            throws IOException {
        String shapeType = element.getString("shapeType");
        float[] fill = color(element.getString("fillColor"));
        float[] stroke = color(element.getString("strokeColor"));
        float strokeWidth = number(element, "strokeWidth", 1);
        if ("line".equals(shapeType)) {
            drawLine(cs, left, top, width, height, element.getString("strokeColor"), strokeWidth, dash(element),
                    element.getBooleanValue("startArrow"), element.getBooleanValue("endArrow"));
        } else if ("ellipse".equals(shapeType)) {
            if (hasPaint(fill, stroke, strokeWidth)) {
                addEllipse(cs, left + width / 2, top - height / 2, width / 2, height / 2);
                paint(cs, fill, stroke, strokeWidth, dash(element));
            }
        } else {
            // 矩形、高亮：高亮默认黄色填充、不描边
            boolean highlight = "highlight".equals(shapeType);
            float[] rectFill = fill != null ? fill : highlight ? DEFAULT_HIGHLIGHT_COLOR : null;
            float[] rectStroke = highlight ? null : stroke;
            if (hasPaint(rectFill, rectStroke, strokeWidth)) {
                cs.addRect(left, top - height, width, height);
                paint(cs, rectFill, rectStroke, strokeWidth, dash(element));
            }
        }
    }

    private void drawEllipseElement(PDPageContentStream cs, JSONObject element, float left, float top, float width, float height)
            throws IOException {
        float strokeWidth = number(element, "strokeWidth", 1.5f);
        float[] fill = color(element.getString("fillColor"));
        float[] stroke = color(element.getString("strokeColor"));
        if (hasPaint(fill, stroke, strokeWidth)) {
            addEllipse(cs, left + width / 2, top - height / 2, width / 2, height / 2);
            paint(cs, fill, stroke, strokeWidth, dash(element));
        }
    }

    private void drawPolygonElement(PDPageContentStream cs, JSONObject element, float left, float top, float width, float height)
            throws IOException {
        List<float[]> points = polygonPoints(element.getJSONArray("points"), element.getInteger("sides"),
                element.getFloat("innerRadiusRatio"));
        float strokeWidth = number(element, "strokeWidth", 1.5f);
        float[] fill = color(element.getString("fillColor"));
        float[] stroke = color(element.getString("strokeColor"));
        if (points.size() < 3 || !hasPaint(fill, stroke, strokeWidth)) {
            return;
        }
        for (int i = 0; i < points.size(); i++) {
            float x = left + points.get(i)[0] * width;
            float y = top - points.get(i)[1] * height;
            if (i == 0) {
                cs.moveTo(x, y);
            } else {
                cs.lineTo(x, y);
            }
        }
        cs.closePath();
        paint(cs, fill, stroke, strokeWidth, dash(element));
    }

    /**
     * 多边形的顶点（0..1），同 yudao-univer 的 resolvePolygonNormalizedPoints：有 3 个以上 points 时用它，否则按 sides、innerRadiusRatio 生成正多边形、星形
     */
    static List<float[]> polygonPoints(JSONArray points, Integer sides, Float innerRadiusRatio) {
        List<float[]> result = new ArrayList<>();
        if (points != null && points.size() >= 3) {
            for (int i = 0; i < points.size(); i++) {
                JSONObject point = points.getJSONObject(i);
                result.add(new float[]{clamp01(point.getFloatValue("x")), clamp01(point.getFloatValue("y"))});
            }
            return result;
        }
        int n = Math.max(3, Math.min(24, sides != null ? sides : 6));
        boolean star = innerRadiusRatio != null && innerRadiusRatio > 0 && innerRadiusRatio < 1;
        int total = star ? n * 2 : n;
        for (int i = 0; i < total; i++) {
            double angle = -Math.PI / 2 + (i * 2 * Math.PI) / total;
            double radius = star && i % 2 == 1 ? 0.5 * innerRadiusRatio : 0.5;
            result.add(new float[]{(float) (0.5 + radius * Math.cos(angle)), (float) (0.5 + radius * Math.sin(angle))});
        }
        return result;
    }

    private static float clamp01(float value) {
        return Math.max(0, Math.min(1, value));
    }

    /**
     * 水平直线，画在元素高度的中间，可带箭头，同 yudao-univer 的 drawVectorLineWithArrows
     */
    private void drawLine(PDPageContentStream cs, float left, float top, float width, float height, String strokeColor,
                          float strokeWidth, float[] dash, boolean startArrow, boolean endArrow) throws IOException {
        float[] stroke = color(strokeColor) != null ? color(strokeColor) : DEFAULT_LINE_COLOR;
        float thickness = Math.max(0.5f, strokeWidth);
        float midY = top - height / 2;
        float arrowLength = Math.min(width * 0.35f, Math.max(6, thickness * 3.8f));
        float arrowHalfWidth = arrowLength * 0.56f;
        float startX = startArrow ? left + arrowLength * 0.68f : left;
        float endX = endArrow ? left + width - arrowLength * 0.68f : left + width;
        cs.setStrokingColor(stroke[0], stroke[1], stroke[2]);
        cs.setNonStrokingColor(stroke[0], stroke[1], stroke[2]);
        if (endX > startX) {
            cs.setLineWidth(thickness);
            if (dash != null) {
                cs.setLineDashPattern(dash, 0);
            }
            cs.moveTo(startX, midY);
            cs.lineTo(endX, midY);
            cs.stroke();
            cs.setLineDashPattern(new float[0], 0);
        }
        if (startArrow) {
            cs.moveTo(left, midY);
            cs.lineTo(left + arrowLength, midY + arrowHalfWidth);
            cs.lineTo(left + arrowLength, midY - arrowHalfWidth);
            cs.closePath();
            cs.fill();
        }
        if (endArrow) {
            cs.moveTo(left + width, midY);
            cs.lineTo(left + width - arrowLength, midY + arrowHalfWidth);
            cs.lineTo(left + width - arrowLength, midY - arrowHalfWidth);
            cs.closePath();
            cs.fill();
        }
    }

    private static void addEllipse(PDPageContentStream cs, float cx, float cy, float rx, float ry) throws IOException {
        float ox = rx * KAPPA;
        float oy = ry * KAPPA;
        cs.moveTo(cx - rx, cy);
        cs.curveTo(cx - rx, cy + oy, cx - ox, cy + ry, cx, cy + ry);
        cs.curveTo(cx + ox, cy + ry, cx + rx, cy + oy, cx + rx, cy);
        cs.curveTo(cx + rx, cy - oy, cx + ox, cy - ry, cx, cy - ry);
        cs.curveTo(cx - ox, cy - ry, cx - rx, cy - oy, cx - rx, cy);
        cs.closePath();
    }

    /**
     * 填充、描边当前路径；调用方先用 {@link #hasPaint} 判断有要画的
     */
    private static void paint(PDPageContentStream cs, float[] fill, float[] stroke, float strokeWidth, float[] dash) throws IOException {
        if (fill != null) {
            cs.setNonStrokingColor(fill[0], fill[1], fill[2]);
        }
        if (stroke != null) {
            cs.setStrokingColor(stroke[0], stroke[1], stroke[2]);
            cs.setLineWidth(strokeWidth);
            if (dash != null) {
                cs.setLineDashPattern(dash, 0);
            }
        }
        if (fill != null && stroke != null && strokeWidth > 0) {
            cs.fillAndStroke();
        } else if (fill != null) {
            cs.fill();
        } else {
            cs.stroke();
        }
    }

    /**
     * 有没有要画的填充、描边：都没有时不建路径
     */
    private static boolean hasPaint(float[] fill, float[] stroke, float strokeWidth) {
        return fill != null || (stroke != null && strokeWidth > 0);
    }

    private static float[] dash(JSONObject element) {
        JSONArray dashArray = element.getJSONArray("dashArray");
        if (dashArray == null || dashArray.isEmpty()) {
            return null;
        }
        float[] result = new float[dashArray.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = Math.max(0, dashArray.getFloatValue(i));
        }
        return result;
    }

    // ========== 图片 ==========

    private void drawImageElement(PDPageContentStream cs, JSONObject element, float left, float top, float width, float height)
            throws IOException {
        // 1. 来源：resourceId 对应的资源，否则 src；没有来源时不画（同 yudao-univer，如绑定字段没有值）
        String source = element.getString("src");
        String resourceId = element.getString("resourceId");
        JSONObject bindings = snapshot.getJSONObject("resourceBindings");
        if (StrUtil.isNotEmpty(resourceId) && bindings != null && bindings.getJSONObject(resourceId) != null) {
            source = bindings.getJSONObject(resourceId).getString("dataUri");
        }
        if (StrUtil.isBlank(source)) {
            return;
        }
        PDImageXObject image = image(source.trim(), element.getString("id"));
        // 2. 按 fit 缩放：contain 等比放进、cover 等比铺满后裁掉、fill 拉伸（默认，同 yudao-univer）
        String fit = element.getString("fit");
        float drawWidth = width;
        float drawHeight = height;
        if ("contain".equals(fit) || "cover".equals(fit)) {
            float scaleX = width / image.getWidth();
            float scaleY = height / image.getHeight();
            float scale = "contain".equals(fit) ? Math.min(scaleX, scaleY) : Math.max(scaleX, scaleY);
            drawWidth = image.getWidth() * scale;
            drawHeight = image.getHeight() * scale;
        }
        cs.saveGraphicsState();
        if ("cover".equals(fit)) {
            cs.addRect(left, top - height, width, height);
            cs.clip();
        }
        cs.drawImage(image, left + (width - drawWidth) / 2, top - height + (height - drawHeight) / 2, drawWidth, drawHeight);
        cs.restoreGraphicsState();
        // 3. 边框
        float[] border = color(element.getString("borderColor"));
        float borderWidth = element.getFloatValue("borderWidth");
        if (border != null && borderWidth > 0) {
            cs.addRect(left, top - height, width, height);
            paint(cs, null, border, borderWidth, null);
        }
    }

    /**
     * 读取图片：data URI 直接解码，地址经 imageLoader 读取；同一来源只读一次；读不到、格式不支持时报错
     */
    private PDImageXObject image(String source, String elementId) {
        if (images.containsKey(source)) {
            return images.get(source);
        }
        byte[] content;
        Matcher matcher = IMAGE_DATA_URI.matcher(source);
        if (matcher.matches()) {
            try {
                content = Base64.decode(matcher.group(2).replaceAll("\\s", ""));
            } catch (RuntimeException ex) {
                content = null;
            }
        } else if (StrUtil.startWithIgnoreCase(source, "data:")) {
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "图片元素 " + elementId + " 的 data URI 不是 base64 图片");
        } else {
            content = imageLoader != null ? imageLoader.apply(source) : null;
        }
        if (content == null || content.length == 0) {
            throw exception(AJ_PDF_EXPORT_FAILED, "图片元素 " + elementId + " 的图片读取失败（地址只能是文件服务里的文件）");
        }
        try {
            PDImageXObject image = PDImageXObject.createFromByteArray(document, content, "image");
            images.put(source, image);
            return image;
        } catch (IOException | RuntimeException ex) {
            throw exception(AJ_PDF_EXPORT_FAILED, "图片元素 " + elementId + " 的格式不支持（支持 PNG、JPEG、GIF、BMP）");
        }
    }

    // ========== 表格 ==========

    /**
     * 画表格：表头加数据行，每格按文本框画；行数已在 {@link #validate(JSONObject)} 校验过，超出元素高度的按 {@link TableFlow} 分页
     *
     * @param tableRows 表格分页时本页的数据行 [起始下标, 行数]，斑马纹按全局行号（zebraParity 为 chunk 时按本页行号）；为 null 时画全部数据行
     */
    private void drawTableElement(PDPageContentStream cs, JSONObject element, float left, float top, float width,
                                  int[] tableRows) throws IOException {
        JSONArray columns = element.getJSONArray("columns");
        float headerHeight = number(element, "headerHeight", 26);
        float rowHeight = number(element, "rowHeight", 24);
        String borderColor = StrUtil.blankToDefault(element.getString("borderColor"), "#cbd5e1");
        float borderWidth = number(element, "borderWidth", 0.75f);
        String stripe = element.getString("zebraStripeColor") != null ? element.getString("zebraStripeColor")
                : element.getString("stripedColor");
        // 1. 列宽：按 widthRatio 分配，缺省为 1
        float[] widths = new float[columns.size()];
        float totalRatio = 0;
        for (int c = 0; c < columns.size(); c++) {
            float ratio = columns.getJSONObject(c).getFloatValue("widthRatio");
            totalRatio += ratio > 0 ? ratio : 1;
        }
        for (int c = 0; c < columns.size(); c++) {
            float ratio = columns.getJSONObject(c).getFloatValue("widthRatio");
            widths[c] = (ratio > 0 ? ratio : 1) / (totalRatio > 0 ? totalRatio : 1) * width;
        }
        // 2. 表头
        float x = left;
        for (int c = 0; c < columns.size(); c++) {
            JSONObject column = columns.getJSONObject(c);
            JSONObject style = new JSONObject().fluentPut("fontSize", 10).fluentPut("fontWeight", "bold")
                    .fluentPut("backgroundColor", "#f1f5f9").fluentPut("borderColor", borderColor).fluentPut("borderWidth", borderWidth)
                    .fluentPut("textAlign", StrUtil.blankToDefault(column.getString("align"), "left"))
                    .fluentPut("verticalAlign", "middle").fluentPut("padding", 5);
            mergeStyle(style, element.getJSONObject("headerStyle"));
            drawTextBox(cs, StrUtil.nullToEmpty(column.getString("header")), x, top, widths[c], headerHeight, style, false);
            x += widths[c];
        }
        // 3. 数据行：已按元素高度校验过行数，超出的已分页
        JSONArray rows = element.getJSONArray("rows");
        int from = tableRows != null ? tableRows[0] : 0;
        int to = tableRows != null ? tableRows[0] + tableRows[1] : (rows != null ? rows.size() : 0);
        boolean chunkParity = "chunk".equals(element.getString("zebraParity"));
        for (int r = from; rows != null && r < to && r < rows.size(); r++) {
            JSONArray cells = rows.get(r) instanceof List ? rows.getJSONArray(r) : new JSONArray();
            int index = r - from;
            float rowTop = top - headerHeight - index * rowHeight;
            boolean striped = (chunkParity ? index : r) % 2 == 1;
            x = left;
            for (int c = 0; c < columns.size(); c++) {
                JSONObject column = columns.getJSONObject(c);
                JSONObject style = new JSONObject().fluentPut("fontSize", 9.5)
                        .fluentPut("backgroundColor", striped && stripe != null ? stripe : "#ffffff")
                        .fluentPut("borderColor", borderColor).fluentPut("borderWidth", borderWidth)
                        .fluentPut("textAlign", StrUtil.blankToDefault(column.getString("align"), "left"))
                        .fluentPut("verticalAlign", "middle").fluentPut("padding", 5);
                mergeStyle(style, element.getJSONObject("bodyStyle"));
                Object raw = c < cells.size() ? cells.get(c) : null;
                drawTextBox(cs, formatCell(raw, column), x, rowTop, widths[c], rowHeight, style, false);
                x += widths[c];
            }
        }
    }

    /**
     * 用 source 里非 null 的样式项覆盖 target（默认样式 + 元素样式）
     */
    private static void mergeStyle(JSONObject target, JSONObject source) {
        if (source != null) {
            source.forEach((key, value) -> {
                if (value != null) {
                    target.put(key, value);
                }
            });
        }
    }

    /**
     * 单元格的文字，同 yudao-univer 的 formatPdfTableCell：text 原样；number 千分位；currency 带货币符号（默认 ¥、2 位小数）；
     * percent 乘 100 加 %（已是百分数文字的不乘），默认 2 位小数；不是数值时原样
     */
    static String formatCell(Object raw, JSONObject column) {
        if (raw == null) {
            return "";
        }
        String format = StrUtil.blankToDefault(column.getString("format"), "text");
        String text = raw instanceof BigDecimal ? ((BigDecimal) raw).toPlainString() : String.valueOf(raw);
        if ("text".equals(format) || text.trim().isEmpty()) {
            return "text".equals(format) ? text : "";
        }
        Double parsed = parseNumber(raw);
        if (parsed == null) {
            return text;
        }
        Integer decimals = column.getInteger("decimals");
        switch (format) {
            case "number":
                return formatNumber(parsed, decimals);
            case "currency":
                return (parsed < 0 ? "-" : "") + StrUtil.nullToDefault(column.getString("currencySymbol"), "¥")
                        + formatNumber(Math.abs(parsed), decimals != null ? decimals : 2);
            case "percent":
                double value = raw instanceof String && text.trim().endsWith("%") ? parsed : parsed * 100;
                return BigDecimal.valueOf(value).setScale(clampDecimals(decimals != null ? decimals : 2), RoundingMode.HALF_UP)
                        .toPlainString() + "%";
            default:
                return text;
        }
    }

    /**
     * 单元格值转数字：去掉货币符号、千分位、空白、末尾 %；不是数值时返回 null
     */
    private static Double parseNumber(Object raw) {
        if (raw instanceof Number) {
            double value = ((Number) raw).doubleValue();
            return Double.isFinite(value) ? value : null;
        }
        if (!(raw instanceof String)) {
            return null;
        }
        String trimmed = ((String) raw).trim();
        if (trimmed.endsWith("%")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
        }
        String cleaned = trimmed.replaceAll("[¥$€£,\\s]", "");
        if (!cleaned.matches("^[+-]?(\\d+\\.?\\d*|\\.\\d+)$")) {
            return null;
        }
        double value = Double.parseDouble(cleaned);
        return Double.isFinite(value) ? value : null;
    }

    /**
     * 千分位数字，同 yudao-univer 的 formatNumberWithCommas：有小数位数时四舍五入到该位数，否则整数原样、小数最多 4 位
     */
    private static String formatNumber(double value, Integer decimals) {
        BigDecimal abs = BigDecimal.valueOf(Math.abs(value));
        String fixed = decimals != null ? abs.setScale(clampDecimals(decimals), RoundingMode.HALF_UP).toPlainString()
                : abs.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        String integerPart = StrUtil.subBefore(fixed, '.', false);
        String decimalPart = fixed.contains(".") ? fixed.substring(fixed.indexOf('.')) : "";
        StringBuilder withCommas = new StringBuilder();
        for (int i = 0; i < integerPart.length(); i++) {
            if (i > 0 && (integerPart.length() - i) % 3 == 0) {
                withCommas.append(',');
            }
            withCommas.append(integerPart.charAt(i));
        }
        return (value < 0 ? "-" : "") + withCommas + decimalPart;
    }

    private static int clampDecimals(int decimals) {
        return Math.max(0, Math.min(8, decimals));
    }

    // ========== 文字 ==========

    private void drawTextElement(PDPageContentStream cs, JSONObject element, float left, float top, float width, float height,
                                 Frame frame) throws IOException {
        String text = pageTokens(StrUtil.nullToEmpty(element.getString("content")), frame);
        JSONObject style = element.getJSONObject("style") != null ? element.getJSONObject("style").clone() : new JSONObject();
        // 自动缩小字号，同 yudao-univer 的 computeAutoFitFontSize
        if (element.getBooleanValue("autoFitFontSize")) {
            style.put("fontSize", autoFitFontSize(text, width, height, number(style, "fontSize", 12),
                    number(element, "minFontSize", 6), number(style, "padding", 4), number(style, "lineHeight", 1.4f)));
        }
        // 底图原生文字转成的文本框只有一行时不换行，同 yudao-univer 的 noWrapSingleLine
        JSONObject metadata = element.getJSONObject("metadata");
        boolean noWrap = metadata != null && metadata.get("promotedFromNativeSpanId") != null && !text.contains("\n");
        drawTextBox(cs, text, left, top, width, height, style, noWrap);
    }

    private void drawListElement(PDPageContentStream cs, JSONObject element, float left, float top, float width, float height,
                                 Frame frame) throws IOException {
        JSONArray items = element.getJSONArray("items");
        String listType = element.getString("listType");
        StringBuilder text = new StringBuilder();
        for (int i = 0; items != null && i < items.size(); i++) {
            if (i > 0) {
                text.append('\n');
            }
            String prefix = "ordered".equals(listType) ? (i + 1) + ". " : "check".equals(listType) ? "☑ " : "• ";
            text.append(prefix).append(pageTokens(StrUtil.nullToEmpty(items.getString(i)), frame));
        }
        JSONObject style = new JSONObject().fluentPut("fontSize", 10.5).fluentPut("verticalAlign", "top");
        mergeStyle(style, element.getJSONObject("style"));
        drawTextBox(cs, text.toString(), left, top, width, height, style, false);
    }

    /**
     * 替换 {{page}}、{{totalPages}}：填数不处理它们，按物理页在这里替换（页码加 startPageNumber）
     */
    private static String pageTokens(String text, Frame frame) {
        if (!text.contains("{{")) {
            return text;
        }
        String result = PAGE_TOKEN.matcher(text).replaceAll(String.valueOf(frame.pageNumber));
        return TOTAL_PAGES_TOKEN.matcher(result).replaceAll(String.valueOf(frame.totalPages));
    }

    static float autoFitFontSize(String text, float width, float height, float baseFontSize, float minFontSize,
                                 float padding, float lineHeight) {
        if (text.isEmpty()) {
            return baseFontSize;
        }
        float innerWidth = Math.max(8, width - padding * 2);
        float innerHeight = Math.max(8, height - padding * 2);
        for (float size = baseFontSize; size >= minFontSize; size -= 0.5f) {
            int lines = 0;
            for (String paragraph : text.split("\n", -1)) {
                if (paragraph.isEmpty()) {
                    lines++;
                    continue;
                }
                float estimated = 0;
                for (int i = 0; i < paragraph.length(); i++) {
                    estimated += paragraph.charAt(i) > 127 ? size : size * 0.58f;
                }
                lines += Math.max(1, (int) Math.ceil(estimated / innerWidth));
            }
            if (lines * size * lineHeight <= innerHeight + 1) {
                return Math.round(size * 10) / 10f;
            }
        }
        return minFontSize;
    }

    /**
     * 画一个文本框，同 yudao-univer 的 drawTextBox：底色、边框，再按对齐方式逐行画文字
     *
     * @param top    顶边（PDF 坐标）
     * @param noWrap 不换行
     */
    private void drawTextBox(PDPageContentStream cs, String text, float left, float top, float width, float height,
                             JSONObject style, boolean noWrap) throws IOException {
        // 1. 底色、边框：有底色，或有边框色且边框宽度大于 0 时画
        float[] background = color(style.getString("backgroundColor"));
        float[] border = color(style.getString("borderColor"));
        Float borderWidth = style.getFloat("borderWidth");
        if (background != null || (border != null && borderWidth != null && borderWidth > 0)) {
            cs.addRect(left, top - height, width, height);
            paint(cs, background, border, borderWidth != null ? borderWidth : 1, null);
        }
        if (text.isEmpty()) {
            return;
        }
        // 2. 分行
        AjPdfFont pdfFont = font();
        text = sanitize(text, pdfFont);
        float fontSize = number(style, "fontSize", 12);
        float padding = number(style, "padding", 4);
        float lineAdvance = fontSize * number(style, "lineHeight", 1.35f);
        List<String> lines = noWrap ? Arrays.asList(text.split("\n", -1))
                : wrap(text, Math.max(10, width - padding * 2), fontSize, pdfFont);
        // 3. 首行基线：顶端为内边距下一个字的高度；居中按整段居中（单行同 yudao-univer）；底端为末行基线在内边距之上
        String verticalAlign = style.getString("verticalAlign");
        float blockHeight = fontSize * 0.75f + (lines.size() - 1) * lineAdvance;
        float firstBaseline;
        if ("middle".equals(verticalAlign)) {
            firstBaseline = top - (height - blockHeight) / 2 - fontSize * 0.75f;
        } else if ("bottom".equals(verticalAlign)) {
            firstBaseline = top - height + padding + (lines.size() - 1) * lineAdvance;
        } else {
            firstBaseline = top - padding - fontSize * 0.85f;
        }
        // 4. 逐行画
        float[] color = color(style.getString("color")) != null ? color(style.getString("color")) : DEFAULT_TEXT_COLOR;
        boolean bold = "bold".equals(style.getString("fontWeight"));
        boolean italic = style.getBooleanValue("italic");
        boolean underline = style.getBooleanValue("underline");
        String align = style.getString("textAlign");
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isEmpty()) {
                continue;
            }
            float lineWidth = measure(line, fontSize, pdfFont);
            float x = left + padding;
            if ("center".equals(align)) {
                x = left + Math.max(padding, (width - lineWidth) / 2);
            } else if ("right".equals(align)) {
                x = left + Math.max(padding, width - padding - lineWidth);
            }
            float baseline = firstBaseline - i * lineAdvance;
            cs.setNonStrokingColor(color[0], color[1], color[2]);
            cs.beginText();
            cs.setFont(pdfFont.getFont(), fontSize);
            if (bold) {
                cs.setRenderingMode(RenderingMode.FILL_STROKE);
                cs.setStrokingColor(color[0], color[1], color[2]);
                cs.setLineWidth(fontSize * 0.03f);
            }
            cs.setTextMatrix(new Matrix(1, 0, italic ? 0.2f : 0, 1, x, baseline));
            cs.showText(line);
            cs.endText();
            if (bold) {
                cs.setRenderingMode(RenderingMode.FILL);
            }
            if (underline) {
                cs.setStrokingColor(color[0], color[1], color[2]);
                cs.setLineWidth(Math.max(0.5f, fontSize * 0.05f));
                cs.moveTo(x, baseline - fontSize * 0.12f);
                cs.lineTo(x + lineWidth, baseline - fontSize * 0.12f);
                cs.stroke();
            }
        }
    }

    /**
     * 按宽度分行：先按换行符分段，中文按字、西文按词（空格）断开，单词比整行还宽时按字断开；行首避开标点，同 AjWordPdfWriter
     */
    static List<String> wrap(String text, float maxWidth, float fontSize, AjPdfFont font) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.split("\n", -1)) {
            // 1. 切成不可再分的片：连续的西文字母数字为一片，其余每个字符为一片
            List<String> pieces = new ArrayList<>();
            int i = 0;
            while (i < paragraph.length()) {
                int codePoint = paragraph.codePointAt(i);
                int end = i + Character.charCount(codePoint);
                if (isWordChar(codePoint)) {
                    while (end < paragraph.length() && isWordChar(paragraph.codePointAt(end))) {
                        end += Character.charCount(paragraph.codePointAt(end));
                    }
                }
                pieces.add(paragraph.substring(i, end));
                i = end;
            }
            // 2. 依次放进行，放不下时换行
            StringBuilder line = new StringBuilder();
            float lineWidth = 0;
            for (String piece : pieces) {
                float pieceWidth = measure(piece, fontSize, font);
                boolean noLineStart = piece.length() == 1 && NO_LINE_START.indexOf(piece.charAt(0)) >= 0;
                if (lineWidth + pieceWidth > maxWidth && line.length() > 0 && !noLineStart) {
                    lines.add(StrUtil.trimEnd(line.toString()));
                    line.setLength(0);
                    lineWidth = 0;
                    if (piece.trim().isEmpty()) {
                        continue;
                    }
                }
                // 单词比整行还宽：按字断开
                if (pieceWidth > maxWidth && piece.length() > 1) {
                    for (int k = 0; k < piece.length(); ) {
                        String ch = new String(Character.toChars(piece.codePointAt(k)));
                        float w = measure(ch, fontSize, font);
                        if (lineWidth + w > maxWidth && line.length() > 0) {
                            lines.add(line.toString());
                            line.setLength(0);
                            lineWidth = 0;
                        }
                        line.append(ch);
                        lineWidth += w;
                        k += ch.length();
                    }
                    continue;
                }
                line.append(piece);
                lineWidth += pieceWidth;
            }
            lines.add(StrUtil.trimEnd(line.toString()));
        }
        return lines;
    }

    private static boolean isWordChar(int codePoint) {
        return codePoint < 0x2E80 && Character.isLetterOrDigit(codePoint);
    }

    private static float measure(String text, float fontSize, AjPdfFont font) {
        float width = 0;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            width += font.width(codePoint) * fontSize;
            i += Character.charCount(codePoint);
        }
        return width;
    }

    /**
     * 字体里没有的字符换成 ?（字体也没有 ? 时去掉），换行以外的控制字符去掉，同 AjWordPdfWriter
     */
    private static String sanitize(String text, AjPdfFont font) {
        StringBuilder sb = new StringBuilder(text.length());
        text.codePoints().forEach(codePoint -> {
            if (codePoint == '\n') {
                sb.append('\n');
                return;
            }
            if (codePoint == '\t') {
                sb.append(' ');
                return;
            }
            if (Character.isISOControl(codePoint) || Character.getType(codePoint) == Character.FORMAT) {
                return;
            }
            if (font.hasGlyph(codePoint)) {
                sb.appendCodePoint(codePoint);
            } else if (font.hasGlyph('?')) {
                sb.append('?');
            }
        });
        return sb.toString();
    }

    /**
     * 中文字体：第一次用到时加载并子集嵌入，同 Excel、Word 导出 PDF
     */
    private AjPdfFont font() {
        if (font == null) {
            font = AjPdfFontLoader.load(document, fontPath, fontFinder);
        }
        return font;
    }

    /**
     * 数值属性，没有或不是数值时用默认值，同 AjWordPdfWriter#number
     */
    private static float number(JSONObject object, String key, float defaultValue) {
        Object value = object != null ? object.get(key) : null;
        return value instanceof Number ? ((Number) value).floatValue() : defaultValue;
    }

    // ========== 颜色 ==========

    /**
     * 解析颜色，同 yudao-univer 的 parseHexColor：#rgb、#rrggbb（#rrggbbaa 忽略透明度）；不是十六进制颜色（如 transparent）时返回 null
     */
    static float[] color(String value) {
        if (StrUtil.isBlank(value)) {
            return null;
        }
        Matcher matcher = HEX_COLOR.matcher(value.trim());
        if (!matcher.matches()) {
            return null;
        }
        String hex = matcher.group(1);
        if (hex.length() == 3) {
            hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
        }
        return new float[]{Integer.parseInt(hex.substring(0, 2), 16) / 255f, Integer.parseInt(hex.substring(2, 4), 16) / 255f,
                Integer.parseInt(hex.substring(4, 6), 16) / 255f};
    }

}
