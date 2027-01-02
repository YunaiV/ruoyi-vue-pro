package cn.iocoder.yudao.module.report.framework.ajreport.core.word;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.ContentTypeEnum;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.apache.poi.ooxml.POIXMLDocumentPart;
import org.apache.poi.openxml4j.opc.PackageRelationship;
import org.apache.poi.poifs.filesystem.FileMagic;
import org.apache.poi.xwpf.usermodel.XWPFAbstractNum;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFHeaderFooter;
import org.apache.poi.xwpf.usermodel.XWPFNum;
import org.apache.poi.xwpf.usermodel.XWPFPictureData;
import org.apache.poi.xwpf.usermodel.XWPFStyles;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_WORD_IMPORT_FAILED;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordDocBody.*;

/**
 * 用 POI XWPF 把 docx 解析成 Univer 文档快照（IDocumentData），同时给出不保留、降级的元素清单
 *
 * 芋道新增（D07 服务端导入）：浏览器的 yudao-univer parseDocxBytesWithReport 只取文字、少量样式和表格文字；
 * 服务端按样式继承（文档默认 → 表格样式 → 段落样式链 → 字符样式链 → 直接格式）算出实际格式，尽量保留常见元素。
 * 清单的 code 沿用 yudao-univer 的 IDocImportWarning，另加 NESTED_TABLE_FLATTENED、UNSUPPORTED_IMAGE、UNSUPPORTED_HYPERLINK、
 * UNSUPPORTED_COLUMNS、BLOCK_SDT_FLATTENED。
 *
 * 只做转换：结果（快照 + 清单）原样返回，不保存、不填数；导入得到的快照保存后，预览、导出才走 {@link AjWordSnapshotFiller}。
 * 与 PDF 导入（AjPdfImporter）一样，不能原样还原的内容会以清单提示。
 *
 * 保留：
 * 1. 段落：对齐、段前段后、行距、缩进（磅或字符）、段前分页、与下段同页、段中不分页；标题 1～5、标题、副标题样式；
 *    项目符号、编号列表（按 Univer 预设的 BULLET_LIST、ORDER_LIST 导入，层级保留）；软换行拆成新段落（首行缩进、段前距只在第一段，段后距只在最后一段）
 * 2. 文字：字体（西文、中文）、字号、粗斜体、下划线、删除线、颜色、突出显示和底纹、上下标；制表符、分页符；
 *    超链接（http、https、ftp、mailto 与文档内书签）；行内内容控件（转成 yudao 内容控件区间，保留别名、标签、锁定、数据绑定路径、
 *    日期格式、下拉选项；没有内容时写占位提示）；隐藏文字不导入
 * 3. 表格：列宽、对齐、行高、跨页重复表头、行不跨页、跨列、跨行、单元格背景、垂直对齐、边框（表格样式、表格、单元格三级）、内边距
 * 4. 图片：PNG、JPEG、GIF、BMP 的嵌入图片，大小同原文；浮动图片转成嵌入
 * 5. 页面：纸张、方向、页边距、页眉页脚距离；默认、首页、奇偶页的页眉页脚（含其中的表格、图片）
 *
 * 不保留（进入清单）：形状、文本框、SmartArt、OLE 嵌入对象和图表、脚注尾注、批注与修订（修订按插入后的文字导入）、
 * 多节（取第一节的页面设置、页眉页脚）、嵌套表格（内容展开到外层单元格）、块级内容控件（按内容导入）、域（按当前显示的文字导入）、
 * 超出预设的编号格式、分栏（多栏版式、分栏符）、其他协议的超链接、EMF、WMF、SVG、TIFF 等格式和外部链接的图片。
 * 首字下沉、文字方向、主题字体和主题色不导入，也不进清单；排版记录的软分页（w:lastRenderedPageBreak）不导入
 *
 * @author 芋道源码
 */
public final class AjWordDocxImporter {

    // OOXML 的 XML 命名空间：W 为 WordprocessingML 主体，R 为关系（图片、超链接引用），WP、A 为 DrawingML（图片），
    // W14 为 Word 2010 扩展（复选框内容控件），VML、OFFICE、WPS、DGM、CHART 只用来识别不保留的形状、文本框、SmartArt、图表（进清单）
    private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    /**
     * 关系的命名空间
     */
    private static final String R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    /**
     * 文字处理绘图的命名空间
     */
    private static final String WP = "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing";
    /**
     * DrawingML 主命名空间
     */
    private static final String A = "http://schemas.openxmlformats.org/drawingml/2006/main";
    /**
     * Word 2010 的命名空间
     */
    private static final String W14 = "http://schemas.microsoft.com/office/word/2010/wordml";
    /**
     * VML 的命名空间
     */
    private static final String VML = "urn:schemas-microsoft-com:vml";
    /**
     * Office 的命名空间
     */
    private static final String OFFICE = "urn:schemas-microsoft-com:office:office";
    /**
     * Word 2010 形状的命名空间
     */
    private static final String WPS = "http://schemas.microsoft.com/office/word/2010/wordprocessingShape";
    /**
     * SmartArt 图示的命名空间
     */
    private static final String DGM = "http://schemas.openxmlformats.org/drawingml/2006/diagram";
    /**
     * 图表的命名空间
     */
    private static final String CHART = "http://schemas.openxmlformats.org/drawingml/2006/chart";

    /**
     * Word 单元格默认左右内边距 0.08 英寸（5.4 磅），上下 0
     */
    private static final double DEFAULT_CELL_MARGIN_X = 5.4;
    /**
     * 突出显示颜色名 → RRGGBB
     */
    private static final Map<String, String> HIGHLIGHT_COLORS = new HashMap<>();

    static {
        String[] pairs = {"yellow", "FFFF00", "green", "00FF00", "cyan", "00FFFF", "magenta", "FF00FF", "blue", "0000FF",
                "red", "FF0000", "darkBlue", "000080", "darkCyan", "008080", "darkGreen", "008000", "darkMagenta", "800080",
                "darkRed", "800000", "darkYellow", "808000", "darkGray", "808080", "lightGray", "C0C0C0", "black", "000000",
                "white", "FFFFFF"};
        for (int i = 0; i < pairs.length; i += 2) {
            HIGHLIGHT_COLORS.put(pairs[i], pairs[i + 1]);
        }
    }

    /**
     * 不保留、降级的元素
     */
    @Data
    @AllArgsConstructor
    public static final class Warning {

        /**
         * 类型，同 yudao-univer 的 IDocImportWarning.code
         */
        private String code;
        /**
         * 说明
         */
        private String message;
        /**
         * 个数
         */
        private Integer count;

    }

    /**
     * 解析结果
     */
    @Data
    @AllArgsConstructor
    public static final class Result {

        /**
         * 文档快照
         */
        private JSONObject snapshot;
        /**
         * 不保留、降级的元素；全部保留时为空
         */
        private List<Warning> warnings;

    }

    private final XWPFDocument document;
    private final String unitId = AjWordDocBody.newId("doc-");
    private final JSONObject tableSource = new JSONObject();
    private final JSONObject drawings = new JSONObject();
    /**
     * 样式编号 → w:style
     */
    private final Map<String, Element> styles = new HashMap<>();
    private String defaultParagraphStyleId;
    private Element defaultRPr;
    private Element defaultPPr;
    /**
     * 文字样式（ts 的 JSON）→ 共用的样式段，相同样式合成一个 textRun
     */
    private final Map<String, JSONObject> runs = new HashMap<>();
    /**
     * 已提示过简化的列表（numId）
     */
    private final Set<String> simplifiedLists = new HashSet<>();
    /**
     * 各类清单的个数
     */
    private final Map<String, Integer> counts = new LinkedHashMap<>();

    /**
     * 当前所在表格的样式（嵌套时取最内层）
     */
    private final Deque<String> tableStyles = new ArrayDeque<>();
    /**
     * 域：嵌套深度，以及是否在域代码（begin 到 separate 之间，不显示）里
     */
    private int fieldDepth;
    private final Deque<Boolean> fieldCode = new ArrayDeque<>();

    private AjWordDocxImporter(XWPFDocument document) {
        this.document = document;
    }

    /**
     * 解析 docx
     *
     * @param content docx 文件内容
     * @param title   文档标题，可为 null
     * @throws cn.iocoder.yudao.framework.common.exception.ServiceException 不是 docx 文件（如 .doc、加密文件、其他格式）
     */
    public static Result read(byte[] content, String title) throws IOException {
        // 1. 格式：只认 OOXML 压缩包；.doc 与加密的 docx 都是 OLE2
        FileMagic magic = FileMagic.valueOf(content);
        if (magic == FileMagic.OLE2) {
            throw exception(AJ_WORD_IMPORT_FAILED, "不支持 .doc 或加密的 Word 文件，请在 Word 中另存为未加密的 .docx 后导入");
        }
        if (magic != FileMagic.OOXML) {
            throw exception(AJ_WORD_IMPORT_FAILED, "文件不是 .docx 格式");
        }
        // 2. 解析：POI 自带压缩包大小、压缩比的防护
        try (InputStream in = new ByteArrayInputStream(content); XWPFDocument document = new XWPFDocument(in)) {
            AjWordDocxImporter importer = new AjWordDocxImporter(document);
            JSONObject snapshot = importer.readDocument();
            if (StrUtil.isNotBlank(title)) {
                snapshot.put("title", title);
            }
            return new Result(snapshot, importer.buildWarnings());
        }
    }

    /**
     * 按「样式 → 正文 → 页面、页眉页脚 → 不保留的元素」的顺序组装文档快照
     */
    private JSONObject readDocument() {
        readStyles();
        // 1. 正文
        Element bodyElement = (Element) document.getDocument().getBody().getDomNode();
        AjWordDocBody body = AjWordDocBody.create();
        readBlocks(body, bodyElement, document, 0);
        finishStory(body);
        resetField();
        JSONObject snapshot = new JSONObject();
        snapshot.put("id", unitId);
        snapshot.put("body", body.toJSON());
        // 2. 页面、页眉页脚：Univer 只有一节，取第一节（多节时进清单）
        Element sectPr = firstSectPr(bodyElement);
        JSONObject documentStyle = readDocumentStyle(sectPr);
        readHeadersFooters(snapshot, documentStyle, sectPr);
        snapshot.put("documentStyle", documentStyle);
        if (!tableSource.isEmpty()) {
            snapshot.put("tableSource", tableSource);
        }
        if (!drawings.isEmpty()) {
            snapshot.put("drawings", drawings);
            snapshot.put("drawingsOrder", new JSONArray(new ArrayList<>(drawings.keySet())));
        }
        // 3. 不保留的元素：按元素统计正文和页眉页脚
        scanUnsupported(bodyElement);
        return snapshot;
    }

    // ========== 块：段落、表格、内容控件 ==========

    /**
     * 读取容器（w:body、w:hdr、w:ftr、w:tc、w:sdtContent）里的段落、表格
     *
     * @param tableDepth 所在表格的层数：大于 1 时表格展开成段落
     */
    private void readBlocks(AjWordDocBody body, Element container, POIXMLDocumentPart part, int tableDepth) {
        for (Element element : children(container)) {
            if (!W.equals(element.getNamespaceURI())) {
                continue;
            }
            switch (element.getLocalName()) {
                case "p":
                    readParagraph(body, element, part);
                    break;
                case "tbl":
                    if (tableDepth > 0) { // 嵌套表格：内容展开到外层单元格
                        count("NESTED_TABLE_FLATTENED", 1);
                        flattenTable(body, element, part, tableDepth);
                    } else {
                        readTable(body, element, part);
                    }
                    break;
                case "sdt": // 块级内容控件：Univer 只有行内控件，只取内容，进清单
                case "customXml":
                case "ins":
                    if ("sdt".equals(element.getLocalName())) {
                        count("BLOCK_SDT_FLATTENED", 1);
                    }
                    Element content = "sdt".equals(element.getLocalName()) ? child(element, W, "sdtContent") : element;
                    if (content != null) {
                        readBlocks(body, content, part, tableDepth);
                    }
                    break;
                case "altChunk":
                    count("UNSUPPORTED_EMBED", 1);
                    break;
                default:
                    break;
            }
        }
    }

    /**
     * 嵌套表格展开：按行、列顺序把每个单元格的内容依次读成外层单元格里的段落
     */
    private void flattenTable(AjWordDocBody body, Element table, POIXMLDocumentPart part, int tableDepth) {
        for (Element row : unwrap(table, "tr")) {
            for (Element cell : cells(row)) {
                readBlocks(body, cell, part, tableDepth + 1);
            }
        }
    }

    /**
     * 正文、页眉页脚结尾：最后不是段落（如表格）时补一个空段落，再加分节符
     */
    private static void finishStory(AjWordDocBody body) {
        if (body.length() == 0 || body.chars.get(body.length() - 1).c != PARAGRAPH) {
            body.appendChar(PARAGRAPH, null).paragraph = newParagraph(null, null);
        }
        body.appendChar(SECTION_BREAK, null).sectionBreak = new JSONObject().fluentPut("sectionId", AjWordDocBody.newId("s_"));
    }

    // ========== 段落 ==========

    private void readParagraph(AjWordDocBody body, Element p, POIXMLDocumentPart part) {
        Element pPr = child(p, W, "pPr");
        String styleId = pPr != null ? attr(child(pPr, W, "pStyle"), "val") : null;
        styleId = styleId != null ? styleId : defaultParagraphStyleId;
        // 1. 段落格式、列表
        JSONObject paragraphStyle = readParagraphStyle(styleId, pPr);
        JSONObject bullet = readBullet(styleId, pPr);
        ParagraphContext context = new ParagraphContext(body, part, styleId, paragraphStyle, bullet);
        // 2. 内容
        readInline(context, p);
        // 3. 段落结束符：样式取段落标记的格式，空段落也保留字号
        Element markRPr = pPr != null ? child(pPr, W, "rPr") : null;
        JSONObject markRun = run(resolveRunStyle(styleId, null, markRPr));
        body.appendChar(PARAGRAPH, markRun).paragraph = newParagraph(fragmentStyle(paragraphStyle, context.splitCount > 0, true),
                context.splitCount == 0 ? bullet : null);
    }

    /**
     * 读取段落里的内容时的状态
     */
    private static final class ParagraphContext {

        /**
         * 正在写入的正文
         */
        final AjWordDocBody body;
        /**
         * 段落所在的部件，用于查图片、超链接的关系
         */
        final POIXMLDocumentPart part;
        /**
         * 段落样式编号
         */
        final String styleId;
        /**
         * 段落样式
         */
        final JSONObject paragraphStyle;
        /**
         * 列表：只挂在拆出的第一段上
         */
        final JSONObject bullet;
        /**
         * 软换行拆出的段落数
         */
        int splitCount;

        ParagraphContext(AjWordDocBody body, POIXMLDocumentPart part, String styleId, JSONObject paragraphStyle,
                         JSONObject bullet) {
            this.body = body;
            this.part = part;
            this.styleId = styleId;
            this.paragraphStyle = paragraphStyle;
            this.bullet = bullet;
        }

    }

    /**
     * 读取段落、超链接、内容控件等里面的 run，按出现顺序
     */
    private void readInline(ParagraphContext context, Element parent) {
        for (Element element : children(parent)) {
            if (!W.equals(element.getNamespaceURI())) {
                continue;
            }
            switch (element.getLocalName()) {
                case "r":
                    readRun(context, element);
                    break;
                case "hyperlink":
                    readHyperlink(context, element);
                    break;
                case "sdt":
                    readInlineSdt(context, element);
                    break;
                case "fldSimple": // 简单域：保留显示的文字
                    count("UNSUPPORTED_FIELD", 1);
                    readInline(context, element);
                    break;
                case "ins": // 修订的插入：按插入后的文字
                case "smartTag":
                case "customXml":
                case "dir":
                case "bdo":
                    readInline(context, element);
                    break;
                default: // pPr、del、书签、批注范围等
                    break;
            }
        }
    }

    private void readHyperlink(ParagraphContext context, Element hyperlink) {
        int start = context.body.length();
        readInline(context, hyperlink);
        int end = context.body.length() - 1;
        String url = null;
        String relationId = hyperlink.getAttributeNS(R, "id");
        if (StrUtil.isNotEmpty(relationId)) {
            PackageRelationship relationship = context.part.getPackagePart().getRelationship(relationId);
            url = relationship != null && relationship.getTargetURI() != null ? relationship.getTargetURI().toString() : null;
        }
        if (url == null && StrUtil.isNotEmpty(attr(hyperlink, "anchor"))) {
            url = "#" + attr(hyperlink, "anchor");
        }
        if (url != null && !AjWordDocBody.isSafeLink(url.trim())) { // javascript:、file: 等：按普通文字导入
            count("UNSUPPORTED_HYPERLINK", 1);
            url = null;
        }
        if (url != null && end >= start) {
            context.body.markRange(start, end, new JSONObject().fluentPut("rangeId", AjWordDocBody.newId("link_"))
                    .fluentPut("rangeType", 0).fluentPut("startIndex", start).fluentPut("endIndex", end)
                    .fluentPut("properties", new JSONObject().fluentPut("url", url.trim())));
        }
    }

    /**
     * 行内内容控件：转成 yudao 内容控件区间（customRanges 的 rangeType 2），属性同 yudao-univer 的 buildSdtPropertiesFromSpec
     */
    private void readInlineSdt(ParagraphContext context, Element sdt) {
        Element content = child(sdt, W, "sdtContent");
        Element sdtPr = child(sdt, W, "sdtPr");
        int start = context.body.length();
        readInline(context, content);
        int end = context.body.length() - 1;
        boolean empty = end < start;
        if (empty) { // 没有内容（Univer 的区间至少一个字）：写占位提示，同 yudao-univer 的 formatSdtDisplayText
            context.body.appendText(emptySdtPlaceholder(sdtPr), run(resolveRunStyle(context.styleId, null, null)));
            end = context.body.length() - 1;
        }
        StringBuilder text = new StringBuilder();
        for (int i = start; i <= end; i++) {
            char c = context.body.chars.get(i).c;
            if (c >= ' ') {
                text.append(c);
            }
        }
        String alias = attr(child(sdtPr, W, "alias"), "val");
        String tag = attr(child(sdtPr, W, "tag"), "val");
        String lock = attr(child(sdtPr, W, "lock"), "val");
        Element dataBinding = child(sdtPr, W, "dataBinding");
        String bindingPath = StrUtil.trimToNull(attr(dataBinding, "xpath"));
        Element checkbox = child(sdtPr, W14, "checkbox");
        Element date = child(sdtPr, W, "date");
        Element dropDown = child(sdtPr, W, "dropDownList") != null ? child(sdtPr, W, "dropDownList") : child(sdtPr, W, "comboBox");
        String kind = checkbox != null || text.toString().startsWith("☑") || text.toString().startsWith("☐") ? "checkbox"
                : dropDown != null ? (child(sdtPr, W, "comboBox") != null ? "comboBox" : "dropDownList")
                : date != null ? "date" : "text";
        boolean showingPlaceholder = empty || child(sdtPr, W, "showingPlcHdr") != null && onOff(child(sdtPr, W, "showingPlcHdr"));
        alias = StrUtil.blankToDefault(alias, StrUtil.blankToDefault(tag, "控件"));
        JSONObject properties = new JSONObject();
        properties.put("kind", kind);
        properties.put("yudaoKind", kind);
        properties.put("placement", "inline");
        properties.put("alias", alias);
        properties.put("tag", StrUtil.blankToDefault(tag, "sdt_field"));
        properties.put("lock", StrUtil.blankToDefault(lock, "sdtLocked"));
        properties.put("showingPlaceholder", showingPlaceholder);
        properties.put("placeholder", "【请输入" + alias + "】");
        properties.put("required", false);
        if (bindingPath != null) {
            properties.put("bindingPath", bindingPath);
            properties.put("dataBinding", new JSONObject().fluentPut("storeItemID", attr(dataBinding, "storeItemID"))
                    .fluentPut("xpath", bindingPath));
        }
        if ("checkbox".equals(kind)) {
            Element checked = child(checkbox, W14, "checked");
            boolean on = checked != null ? !"0".equals(checked.getAttributeNS(W14, "val")) : text.toString().startsWith("☑");
            properties.put("checkbox", new JSONObject().fluentPut("checked", on));
            properties.put("sdtValue", on);
        } else {
            properties.put("sdtValue", showingPlaceholder ? "" : text.toString());
        }
        if (date != null) {
            String fullDate = StrUtil.trimToNull(attr(date, "fullDate")); // Word 写成 2024-05-01T00:00:00Z，Univer 取年-月-日
            properties.put("date", new JSONObject().fluentPut("fullDate", fullDate != null && fullDate.length() > 10 ? fullDate.substring(0, 10) : fullDate)
                    .fluentPut("format", StrUtil.blankToDefault(attr(child(date, W, "dateFormat"), "val"), "YYYY-MM-DD")));
        }
        if (dropDown != null) {
            JSONArray items = new JSONArray();
            for (Element item : children(dropDown, W, "listItem")) {
                String value = StrUtil.nullToEmpty(attr(item, "value"));
                items.add(new JSONObject().fluentPut("displayText", StrUtil.blankToDefault(attr(item, "displayText"), value))
                        .fluentPut("value", value));
            }
            properties.put("listItems", items);
        }
        context.body.markRange(start, end, new JSONObject().fluentPut("rangeId", AjWordDocBody.newId("sdt_"))
                .fluentPut("rangeType", AjWordSnapshotFiller.RANGE_TYPE_SDT).fluentPut("startIndex", start)
                .fluentPut("endIndex", end).fluentPut("wholeEntity", "checkbox".equals(kind)).fluentPut("properties", properties));
    }

    /**
     * 空内容控件的占位提示，同 yudao-univer 的 formatSdtDisplayText：下拉「▾ 请选择」、日期「📅 请选择」、其余「【请输入】」加别名
     */
    private static String emptySdtPlaceholder(Element sdtPr) {
        String alias = StrUtil.blankToDefault(attr(child(sdtPr, W, "alias"), "val"),
                StrUtil.blankToDefault(attr(child(sdtPr, W, "tag"), "val"), "控件"));
        if (child(sdtPr, W, "dropDownList") != null || child(sdtPr, W, "comboBox") != null) {
            return "▾ 请选择" + alias;
        }
        if (child(sdtPr, W, "date") != null) {
            return "\uD83D\uDCC5 请选择" + alias;
        }
        return "【请输入" + alias + "】";
    }

    private void readRun(ParagraphContext context, Element r) {
        Element rPr = child(r, W, "rPr");
        String runStyleId = rPr != null ? attr(child(rPr, W, "rStyle"), "val") : null;
        JSONObject ts = resolveRunStyle(context.styleId, runStyleId, rPr);
        boolean hidden = ts.remove("_vanish") != null;
        JSONObject run = run(ts);
        AjWordDocBody body = context.body;
        for (Element element : children(r)) {
            String name = element.getLocalName();
            // 1. 域：begin 到 separate 之间是域代码，不显示
            if ("fldChar".equals(name) && W.equals(element.getNamespaceURI())) {
                String type = attr(element, "fldCharType");
                if ("begin".equals(type)) {
                    fieldDepth++;
                    fieldCode.push(true);
                    count("UNSUPPORTED_FIELD", 1);
                } else if ("separate".equals(type) && !fieldCode.isEmpty()) {
                    fieldCode.pop();
                    fieldCode.push(false);
                } else if ("end".equals(type) && fieldDepth > 0) {
                    fieldDepth--;
                    fieldCode.poll();
                }
                continue;
            }
            if (hidden || (!fieldCode.isEmpty() && fieldCode.peek()) || !W.equals(element.getNamespaceURI()) && !"AlternateContent".equals(name)) {
                continue;
            }
            // 2. 文字、制表符、换行、图片
            switch (name) {
                case "t":
                    body.appendText(text(element).replaceAll("[\\x00-\\x08\\x0B-\\x1F]", ""), run);
                    break;
                case "tab":
                case "ptab":
                    body.appendChar(TAB, run);
                    break;
                case "noBreakHyphen":
                    body.appendText("-", run);
                    break;
                case "br":
                    String type = attr(element, "type");
                    if ("page".equals(type)) {
                        body.appendChar(PAGE_BREAK, run);
                    } else if ("column".equals(type)) { // Univer 没有分栏：不导入，进清单
                        count("UNSUPPORTED_COLUMNS", 1);
                    } else {
                        splitParagraph(context, run);
                    }
                    break;
                case "cr":
                    splitParagraph(context, run);
                    break;
                case "drawing":
                    readDrawing(context, element, run);
                    break;
                case "AlternateContent": // mc:AlternateContent：取 Choice 里的 w:drawing
                    for (Element drawing : descendants(element, W, "drawing")) {
                        readDrawing(context, drawing, run);
                        break;
                    }
                    break;
                default: // pPr、instrText、delText、sym、footnoteReference、pict 等
                    break;
            }
        }
    }

    /**
     * 软换行：Univer 正文没有行内换行，拆成同格式的新段落（列表只留在第一段）
     */
    private void splitParagraph(ParagraphContext context, JSONObject run) {
        context.body.appendChar(PARAGRAPH, run).paragraph = newParagraph(fragmentStyle(context.paragraphStyle,
                context.splitCount > 0, false), context.splitCount == 0 ? context.bullet : null);
        context.splitCount++;
    }

    /**
     * 软换行拆出的段落的格式，按 Word 里同一段的各行：首行缩进、段前距、段前分页只在第一行，段后距只在最后一行
     *
     * @param continued 是否为换行后的行（不是第一行）
     * @param last      是否为最后一行
     */
    private static JSONObject fragmentStyle(JSONObject paragraphStyle, boolean continued, boolean last) {
        if (paragraphStyle == null || (!continued && last)) {
            return paragraphStyle;
        }
        JSONObject style = new JSONObject(paragraphStyle);
        if (continued) {
            style.remove("indentFirstLine");
            style.remove("spaceAbove");
            style.remove("pageBreakBefore");
        }
        if (!last) {
            style.remove("spaceBelow");
        }
        return style;
    }

    private static JSONObject newParagraph(JSONObject paragraphStyle, JSONObject bullet) {
        JSONObject paragraph = new JSONObject();
        paragraph.put("paragraphId", AjWordDocBody.newId("p_"));
        if (paragraphStyle != null && !paragraphStyle.isEmpty()) {
            paragraph.put("paragraphStyle", new JSONObject(paragraphStyle));
        }
        if (bullet != null) {
            paragraph.put("bullet", bullet);
        }
        return paragraph;
    }

    // ========== 图片 ==========

    private void readDrawing(ParagraphContext context, Element drawing, JSONObject run) {
        Element frame = child(drawing, WP, "inline");
        boolean floating = frame == null;
        frame = frame != null ? frame : child(drawing, WP, "anchor");
        if (frame == null) {
            return;
        }
        // 1. 图片：a:blip 的 r:embed；没有时是形状、文本框、图表等，由清单统计
        List<Element> blips = descendants(frame, A, "blip");
        if (blips.isEmpty()) {
            return;
        }
        String embedId = blips.get(0).getAttributeNS(R, "embed");
        POIXMLDocumentPart related = StrUtil.isNotEmpty(embedId) ? context.part.getRelationById(embedId) : null;
        if (!(related instanceof XWPFPictureData)) { // 外部链接的图片
            count("UNSUPPORTED_IMAGE", 1);
            return;
        }
        XWPFPictureData picture = (XWPFPictureData) related;
        String mime = mimeType(picture.suggestFileExtension());
        if (mime == null) {
            count("UNSUPPORTED_IMAGE", 1);
            return;
        }
        if (floating) {
            count("FLOATING_IMAGE_INLINE", 1);
        }
        // 2. 大小：wp:extent，单位 EMU
        Element extent = child(frame, WP, "extent");
        double width = round(parseDouble(attr(extent, "cx", null), 140 * 12700) / 12700);
        double height = round(parseDouble(attr(extent, "cy", null), 90 * 12700) / 12700);
        Element docPr = child(frame, WP, "docPr");
        // 3. 图片对象，同 Univer 插入的嵌入图片
        String drawingId = AjWordDocBody.newId("img_");
        JSONObject size = new JSONObject().fluentPut("width", width).fluentPut("height", height);
        JSONObject item = new JSONObject();
        item.put("unitId", unitId);
        item.put("subUnitId", unitId);
        item.put("drawingId", drawingId);
        item.put("drawingType", 0);
        item.put("imageSourceType", "BASE64");
        item.put("source", "data:" + mime + ";base64," + Base64.encode(picture.getData()));
        item.put("title", docPr != null ? StrUtil.nullToEmpty(docPr.getAttribute("title")) : "");
        item.put("description", docPr != null ? StrUtil.nullToEmpty(docPr.getAttribute("descr")) : "");
        item.put("transform", new JSONObject().fluentPut("left", 0).fluentPut("top", 0).fluentPut("width", width)
                .fluentPut("height", height).fluentPut("angle", 0));
        item.put("docTransform", new JSONObject().fluentPut("size", size)
                .fluentPut("positionH", new JSONObject().fluentPut("relativeFrom", 1).fluentPut("posOffset", 0))
                .fluentPut("positionV", new JSONObject().fluentPut("relativeFrom", 1).fluentPut("posOffset", 0))
                .fluentPut("angle", 0));
        item.put("layoutType", 0);
        item.put("behindDoc", 0);
        item.put("wrapText", 0);
        item.put("distT", 0);
        item.put("distB", 0);
        item.put("distL", 0);
        item.put("distR", 0);
        drawings.put(drawingId, item);
        context.body.appendChar(CUSTOM_BLOCK, run).customBlock = new JSONObject()
                .fluentPut("blockType", 0).fluentPut("blockId", drawingId);
    }

    private static String mimeType(String extension) {
        switch (StrUtil.nullToEmpty(extension).toLowerCase(Locale.ROOT)) {
            case "png":
                return ContentTypeEnum.PNG.getType();
            case "jpg":
            case "jpeg":
                return ContentTypeEnum.JPEG.getType();
            case "gif":
                return ContentTypeEnum.GIF.getType();
            case "bmp":
                return ContentTypeEnum.BMP.getType();
            default:
                return null;
        }
    }

    // ========== 表格 ==========

    /**
     * 单元格在网格里的位置
     */
    private static final class GridCell {

        /**
         * 单元格元素 w:tc
         */
        Element tc;
        /**
         * 起始列，从 0 开始
         */
        int column;
        /**
         * 跨列数
         */
        int span = 1;
        /**
         * vMerge：restart 起始、continue 续格、null 不合并
         */
        String vMerge;
        /**
         * 跨行数
         */
        int rowSpan = 1;

    }

    private void readTable(AjWordDocBody body, Element tbl, POIXMLDocumentPart part) {
        Element tblPr = child(tbl, W, "tblPr");
        String tableStyleId = tblPr != null ? attr(child(tblPr, W, "tblStyle"), "val") : null;
        // 1. 网格：列宽取 w:gridCol；每行的单元格按 gridBefore、gridSpan 落到列上
        List<Double> columns = new ArrayList<>();
        for (Element gridCol : children(child(tbl, W, "tblGrid"), W, "gridCol")) {
            columns.add(round(twipsToPoints(attr(gridCol, "w")) != null ? twipsToPoints(attr(gridCol, "w")) : 0));
        }
        List<Element> rows = unwrap(tbl, "tr");
        List<List<GridCell>> grid = new ArrayList<>();
        int columnCount = columns.size();
        for (Element tr : rows) {
            Element trPr = child(tr, W, "trPr");
            int column = trPr != null ? (int) parseDouble(attr(child(trPr, W, "gridBefore"), "val"), 0) : 0;
            List<GridCell> cells = new ArrayList<>();
            for (Element tc : cells(tr)) {
                Element tcPr = child(tc, W, "tcPr");
                GridCell cell = new GridCell();
                cell.tc = tc;
                cell.column = column;
                cell.span = Math.max(1, tcPr != null ? (int) parseDouble(attr(child(tcPr, W, "gridSpan"), "val"), 1) : 1);
                Element vMerge = tcPr != null ? child(tcPr, W, "vMerge") : null;
                cell.vMerge = vMerge == null ? null : "restart".equals(attr(vMerge, "val")) ? "restart" : "continue";
                cells.add(cell);
                column += cell.span;
            }
            columnCount = Math.max(columnCount, column);
            grid.add(cells);
        }
        columnCount = Math.max(1, columnCount);
        while (columns.size() < columnCount) {
            columns.add(round(460.0 / columnCount));
        }
        // 2. 跨行：起始格往下数同一列的续格
        for (int r = 0; r < grid.size(); r++) {
            for (GridCell cell : grid.get(r)) {
                if (!"restart".equals(cell.vMerge)) {
                    continue;
                }
                int k = r + 1;
                while (k < grid.size() && "continue".equals(vMergeAt(grid.get(k), cell.column))) {
                    k++;
                }
                cell.rowSpan = k - r;
            }
        }
        // 3. 写入：每个网格位置都有单元格，被跨列覆盖的 columnSpan 为 0，跨行续格 rowSpan 为 0
        String tableId = AjWordDocBody.newId("tbl_");
        body.appendChar(TABLE_START, null).tableId = tableId;
        tableStyles.push(StrUtil.nullToEmpty(tableStyleId));
        JSONObject tableBorders = readTableBorders(tableStyleId, tblPr);
        JSONObject cellMargin = readCellMargin(tableStyleId, tblPr);
        JSONArray tableRows = new JSONArray();
        for (int r = 0; r < rows.size(); r++) {
            body.appendChar(TABLE_ROW_START, null);
            JSONArray tableCells = new JSONArray();
            GridCell[] byColumn = new GridCell[columnCount];
            for (GridCell cell : grid.get(r)) {
                if (cell.column < columnCount) {
                    byColumn[cell.column] = cell;
                }
            }
            for (int c = 0; c < columnCount; c++) {
                GridCell cell = byColumn[c];
                if (cell == null) { // gridBefore、gridAfter、行尾缺的格：补空单元格
                    tableCells.add(appendCell(body, null, null, 1, 1, cellMargin, columns.get(c)));
                    continue;
                }
                int span = Math.min(cell.span, columnCount - c);
                boolean covered = "continue".equals(cell.vMerge) && r > 0;
                double width = 0;
                for (int k = c; k < c + span; k++) {
                    width += columns.get(k);
                }
                JSONObject tableCell = appendCell(body, covered ? null : cell.tc, part, span, covered ? 0 : cell.rowSpan,
                        cellMargin, width);
                tableCell.putAll(readCellStyle(cell.tc));
                tableCells.add(tableCell);
                for (int k = 1; k < span; k++) {
                    tableCells.add(appendCell(body, null, null, 0, covered ? 0 : 1, cellMargin, columns.get(c + k)));
                }
                c += span - 1;
            }
            body.appendChar(TABLE_ROW_END, null);
            tableRows.add(readRow(rows.get(r), r, tableCells));
        }
        body.appendChar(TABLE_END, null);
        tableStyles.pop();
        // 4. 表格属性，同 yudao-univer 的 buildStructuredDocData
        JSONArray tableColumns = new JSONArray();
        double totalWidth = 0;
        for (Double width : columns) {
            tableColumns.add(new JSONObject().fluentPut("size", new JSONObject().fluentPut("type", 1)
                    .fluentPut("width", new JSONObject().fluentPut("v", width).fluentPut("u", 0))));
            totalWidth += width;
        }
        String jc = tblPr != null ? attr(child(tblPr, W, "jc"), "val") : null;
        JSONObject table = new JSONObject();
        table.put("tableId", tableId);
        table.put("tableRows", tableRows);
        table.put("tableColumns", tableColumns);
        table.put("align", "center".equals(jc) ? 1 : "right".equals(jc) || "end".equals(jc) ? 2 : 0);
        table.put("indent", new JSONObject().fluentPut("v", 0).fluentPut("u", 0));
        table.put("textWrap", 0);
        table.put("position", new JSONObject().fluentPut("positionH", new JSONObject().fluentPut("relativeFrom", 0).fluentPut("posOffset", 0))
                .fluentPut("positionV", new JSONObject().fluentPut("relativeFrom", 0).fluentPut("posOffset", 0)));
        table.put("dist", new JSONObject().fluentPut("distT", 0).fluentPut("distB", 0).fluentPut("distL", 0).fluentPut("distR", 0));
        table.put("size", new JSONObject().fluentPut("type", 1).fluentPut("width", new JSONObject().fluentPut("v", round(totalWidth)).fluentPut("u", 0)));
        table.put("layout", 1);
        if (tableBorders != null) {
            table.put("borderDefaults", tableBorders);
        }
        tableSource.put(tableId, table);
    }

    /**
     * 写一个单元格：开始符、内容段落（至少一个）、分节符、结束符
     *
     * @param tc 为 null 时写空单元格（被合并覆盖、补齐的格）
     */
    private JSONObject appendCell(AjWordDocBody body, Element tc, POIXMLDocumentPart part, int columnSpan, int rowSpan,
                                  JSONObject cellMargin, double width) {
        body.appendChar(TABLE_CELL_START, null);
        int contentStart = body.length();
        if (tc != null) {
            readBlocks(body, tc, part, 1);
        }
        if (body.length() == contentStart || body.chars.get(body.length() - 1).c != PARAGRAPH) {
            body.appendChar(PARAGRAPH, null).paragraph = newParagraph(null, null);
        }
        body.appendChar(SECTION_BREAK, null).sectionBreak = new JSONObject().fluentPut("sectionId", AjWordDocBody.newId("s_tc_"));
        body.appendChar(TABLE_CELL_END, null);
        JSONObject cell = new JSONObject();
        cell.put("rowSpan", rowSpan);
        cell.put("columnSpan", columnSpan);
        cell.put("margin", new JSONObject(cellMargin));
        cell.put("size", new JSONObject().fluentPut("type", 1).fluentPut("width", new JSONObject().fluentPut("v", round(width)).fluentPut("u", 0)));
        return cell;
    }

    private JSONObject readRow(Element tr, int rowIndex, JSONArray tableCells) {
        Element trPr = child(tr, W, "trPr");
        JSONObject row = new JSONObject();
        row.put("tableCells", tableCells);
        Element height = trPr != null ? child(trPr, W, "trHeight") : null;
        Double heightPoints = height != null ? twipsToPoints(attr(height, "val")) : null;
        String rule = height != null ? attr(height, "hRule") : null;
        row.put("trHeight", new JSONObject().fluentPut("val", new JSONObject().fluentPut("v", heightPoints != null ? round(heightPoints) : 0).fluentPut("u", 0))
                .fluentPut("hRule", heightPoints == null ? 0 : "exact".equals(rule) ? 2 : 1));
        boolean header = trPr != null && child(trPr, W, "tblHeader") != null && onOff(child(trPr, W, "tblHeader"));
        row.put("isFirstRow", rowIndex == 0 ? 1 : 0);
        row.put("repeatHeaderRow", header ? 1 : 0);
        if (trPr != null && child(trPr, W, "cantSplit") != null && onOff(child(trPr, W, "cantSplit"))) {
            row.put("cantSplit", 1);
        }
        return row;
    }

    private static JSONObject readCellStyle(Element tc) {
        JSONObject style = new JSONObject();
        Element tcPr = child(tc, W, "tcPr");
        if (tcPr == null) {
            return style;
        }
        String fill = attr(child(tcPr, W, "shd"), "fill");
        if (isHexColor(fill)) {
            style.put("backgroundColor", new JSONObject().fluentPut("rgb", "#" + fill.toUpperCase(Locale.ROOT)));
        }
        String vAlign = attr(child(tcPr, W, "vAlign"), "val");
        if (vAlign != null) {
            style.put("vAlign", "center".equals(vAlign) ? 3 : "bottom".equals(vAlign) ? 4 : 2);
        }
        Element borders = child(tcPr, W, "tcBorders");
        if (borders != null) {
            putBorder(style, "borderTop", child(borders, W, "top"));
            putBorder(style, "borderBottom", child(borders, W, "bottom"));
            putBorder(style, "borderLeft", firstNonNull(child(borders, W, "left"), child(borders, W, "start")));
            putBorder(style, "borderRight", firstNonNull(child(borders, W, "right"), child(borders, W, "end")));
        }
        Element margin = child(tcPr, W, "tcMar");
        if (margin != null) {
            style.put("margin", readMargin(margin, null));
        }
        return style;
    }

    /**
     * 表格默认边框：表格直接设置优先，没有时取表格样式链
     */
    private JSONObject readTableBorders(String tableStyleId, Element tblPr) {
        Element borders = tblPr != null ? child(tblPr, W, "tblBorders") : null;
        for (Element style : styleChain(tableStyleId)) {
            if (borders == null) {
                borders = child(child(style, W, "tblPr"), W, "tblBorders");
            }
        }
        if (borders == null) {
            return null;
        }
        JSONObject defaults = new JSONObject();
        putBorder(defaults, "top", child(borders, W, "top"));
        putBorder(defaults, "left", firstNonNull(child(borders, W, "left"), child(borders, W, "start")));
        putBorder(defaults, "bottom", child(borders, W, "bottom"));
        putBorder(defaults, "right", firstNonNull(child(borders, W, "right"), child(borders, W, "end")));
        putBorder(defaults, "insideHorizontal", child(borders, W, "insideH"));
        putBorder(defaults, "insideVertical", child(borders, W, "insideV"));
        return defaults;
    }

    private JSONObject readCellMargin(String tableStyleId, Element tblPr) {
        JSONObject fallback = new JSONObject().fluentPut("start", unit(DEFAULT_CELL_MARGIN_X)).fluentPut("end", unit(DEFAULT_CELL_MARGIN_X))
                .fluentPut("top", unit(0)).fluentPut("bottom", unit(0));
        for (Element style : styleChain(tableStyleId)) {
            Element margin = child(child(style, W, "tblPr"), W, "tblCellMar");
            if (margin != null) {
                fallback = readMargin(margin, fallback);
            }
        }
        Element margin = tblPr != null ? child(tblPr, W, "tblCellMar") : null;
        return margin != null ? readMargin(margin, fallback) : fallback;
    }

    private static JSONObject readMargin(Element margin, JSONObject fallback) {
        JSONObject result = fallback != null ? new JSONObject(fallback) : new JSONObject();
        putMargin(result, "top", child(margin, W, "top"));
        putMargin(result, "bottom", child(margin, W, "bottom"));
        putMargin(result, "start", firstNonNull(child(margin, W, "left"), child(margin, W, "start")));
        putMargin(result, "end", firstNonNull(child(margin, W, "right"), child(margin, W, "end")));
        return result;
    }

    private static void putMargin(JSONObject margin, String key, Element element) {
        Double points = element != null && !"pct".equals(attr(element, "type")) ? twipsToPoints(attr(element, "w")) : null;
        if (points != null) {
            margin.put(key, unit(round(points)));
        }
    }

    /**
     * 边框：w:sz 为八分之一磅；none、nil 写成宽度 0
     */
    private static void putBorder(JSONObject target, String key, Element border) {
        if (border == null) {
            return;
        }
        String val = StrUtil.nullToEmpty(attr(border, "val"));
        String color = attr(border, "color");
        JSONObject result = new JSONObject();
        result.put("color", new JSONObject().fluentPut("rgb", isHexColor(color) ? "#" + color.toUpperCase(Locale.ROOT) : "#000000"));
        if ("none".equals(val) || "nil".equals(val)) {
            result.put("width", unit(0));
        } else {
            result.put("width", unit(round(parseDouble(attr(border, "sz"), 4) / 8)));
            result.put("dashStyle", val.startsWith("dot") ? 2 : val.startsWith("dash") ? 3 : 1);
        }
        target.put(key, result);
    }

    private static String vMergeAt(List<GridCell> row, int column) {
        for (GridCell cell : row) {
            if (cell.column == column) {
                return cell.vMerge;
            }
        }
        return null;
    }

    /**
     * 行里的单元格：可能包在 w:sdt、w:customXml 里
     */
    private List<Element> cells(Element tr) {
        return unwrap(tr, "tc");
    }

    /**
     * 表格的行、行的单元格：可能包在 w:sdt（w:sdtContent）、w:customXml 里，逐层展开；
     * 不取更深的后代，单元格里嵌套表格的行、格不会提升到外层表格；展开的 w:sdt 丢掉控件属性，记入 BLOCK_SDT_FLATTENED
     */
    private List<Element> unwrap(Element parent, String localName) {
        List<Element> result = new ArrayList<>();
        for (Element element : children(parent)) {
            if (!W.equals(element.getNamespaceURI())) {
                continue;
            }
            if (localName.equals(element.getLocalName())) {
                result.add(element);
            } else if ("sdt".equals(element.getLocalName())) {
                count("BLOCK_SDT_FLATTENED", 1);
                result.addAll(unwrap(child(element, W, "sdtContent"), localName));
            } else if ("customXml".equals(element.getLocalName())) {
                result.addAll(unwrap(element, localName));
            }
        }
        return result;
    }

    // ========== 页面、页眉页脚 ==========

    private static JSONObject readDocumentStyle(Element sectPr) {
        JSONObject style = new JSONObject();
        Element pgSz = child(sectPr, W, "pgSz");
        Double width = pgSz != null ? twipsToPoints(attr(pgSz, "w")) : null;
        Double height = pgSz != null ? twipsToPoints(attr(pgSz, "h")) : null;
        style.put("pageSize", new JSONObject().fluentPut("width", width != null ? round(width) : 595.28)
                .fluentPut("height", height != null ? round(height) : 841.89));
        if (pgSz != null && "landscape".equals(attr(pgSz, "orient"))) {
            style.put("pageOrient", 1);
        }
        Element pgMar = child(sectPr, W, "pgMar");
        style.put("marginTop", marginPoints(pgMar, "top", 72));
        style.put("marginBottom", marginPoints(pgMar, "bottom", 72));
        style.put("marginLeft", marginPoints(pgMar, "left", 90));
        style.put("marginRight", marginPoints(pgMar, "right", 90));
        style.put("marginHeader", marginPoints(pgMar, "header", 36));
        style.put("marginFooter", marginPoints(pgMar, "footer", 36));
        return style;
    }

    private static double marginPoints(Element pgMar, String key, double defaultValue) {
        Double points = pgMar != null ? twipsToPoints(attr(pgMar, key)) : null;
        return points != null ? round(Math.abs(points)) : defaultValue;
    }

    /**
     * 第一节的 w:sectPr：第一个带 w:sectPr 的正文段落（节在该段结束），没有时为 w:body 下的（只有一节）
     */
    private static Element firstSectPr(Element bodyElement) {
        for (Element p : children(bodyElement, W, "p")) {
            Element sectPr = child(child(p, W, "pPr"), W, "sectPr");
            if (sectPr != null) {
                return sectPr;
            }
        }
        return child(bodyElement, W, "sectPr");
    }

    /**
     * 页眉页脚：按该节 w:headerReference、w:footerReference 的关系编号取（POI 的 XWPFHeaderFooterPolicy 只认最后一节）
     */
    private void readHeadersFooters(JSONObject snapshot, JSONObject documentStyle, Element sectPr) {
        if (sectPr == null) {
            return;
        }
        JSONObject headers = new JSONObject();
        JSONObject footers = new JSONObject();
        putStory(headers, "headerId", documentStyle, "defaultHeaderId", headerFooter(sectPr, "headerReference", "default"));
        putStory(footers, "footerId", documentStyle, "defaultFooterId", headerFooter(sectPr, "footerReference", "default"));
        if (child(sectPr, W, "titlePg") != null && onOff(child(sectPr, W, "titlePg"))) {
            documentStyle.put("useFirstPageHeaderFooter", 1);
            putStory(headers, "headerId", documentStyle, "firstPageHeaderId", headerFooter(sectPr, "headerReference", "first"));
            putStory(footers, "footerId", documentStyle, "firstPageFooterId", headerFooter(sectPr, "footerReference", "first"));
        }
        // 奇偶页不同在 settings.xml：可以没有这个部件（yudao-univer 导出的 docx 就没有）
        if (document.getSettings() != null && document.getEvenAndOddHeadings()) {
            documentStyle.put("evenAndOddHeaders", 1);
            putStory(headers, "headerId", documentStyle, "evenPageHeaderId", headerFooter(sectPr, "headerReference", "even"));
            putStory(footers, "footerId", documentStyle, "evenPageFooterId", headerFooter(sectPr, "footerReference", "even"));
        }
        if (!headers.isEmpty()) {
            snapshot.put("headers", headers);
        }
        if (!footers.isEmpty()) {
            snapshot.put("footers", footers);
        }
    }

    /**
     * 节引用的页眉或页脚；w:type 缺省为 default
     */
    private XWPFHeaderFooter headerFooter(Element sectPr, String referenceName, String type) {
        for (Element reference : children(sectPr, W, referenceName)) {
            if (!type.equals(StrUtil.blankToDefault(attr(reference, "type"), "default"))) {
                continue;
            }
            POIXMLDocumentPart part = document.getRelationById(reference.getAttributeNS(R, "id"));
            return part instanceof XWPFHeaderFooter ? (XWPFHeaderFooter) part : null;
        }
        return null;
    }

    private void putStory(JSONObject stories, String idKey, JSONObject documentStyle, String styleKey, XWPFHeaderFooter story) {
        if (story == null) {
            return;
        }
        Element root = (Element) story._getHdrFtr().getDomNode();
        AjWordDocBody body = AjWordDocBody.create();
        resetField(); // 域不跨正文、页眉、页脚：没结束的域不影响下一处
        readBlocks(body, root, story, 0);
        finishStory(body);
        String id = AjWordDocBody.newId(idKey.startsWith("header") ? "header_" : "footer_");
        stories.put(id, new JSONObject().fluentPut(idKey, id).fluentPut("body", body.toJSON()));
        documentStyle.put(styleKey, id);
        scanUnsupported(root);
    }

    // ========== 样式继承 ==========

    private void readStyles() {
        XWPFStyles xwpfStyles = document.getStyles();
        if (xwpfStyles == null || xwpfStyles.getCtStyles() == null) {
            return;
        }
        Element root = (Element) xwpfStyles.getCtStyles().getDomNode();
        Element docDefaults = child(root, W, "docDefaults");
        defaultRPr = child(child(docDefaults, W, "rPrDefault"), W, "rPr");
        defaultPPr = child(child(docDefaults, W, "pPrDefault"), W, "pPr");
        for (Element style : children(root, W, "style")) {
            String id = attr(style, "styleId");
            if (id == null) {
                continue;
            }
            styles.put(id, style);
            if ("paragraph".equals(attr(style, "type")) && onOff(style, "default") && defaultParagraphStyleId == null) {
                defaultParagraphStyleId = id;
            }
        }
    }

    /**
     * 样式链：从最底层的 basedOn 到当前样式
     */
    private List<Element> styleChain(String styleId) {
        LinkedList<Element> chain = new LinkedList<>();
        Set<String> visited = new HashSet<>();
        String id = styleId;
        while (id != null && visited.add(id) && styles.containsKey(id)) {
            Element style = styles.get(id);
            chain.addFirst(style);
            id = attr(child(style, W, "basedOn"), "val");
        }
        return chain;
    }

    /**
     * 文字的实际样式：文档默认 → 表格样式 → 段落样式链 → 字符样式链 → 直接格式
     */
    private JSONObject resolveRunStyle(String paragraphStyleId, String runStyleId, Element rPr) {
        JSONObject ts = new JSONObject();
        applyRunProperties(ts, defaultRPr);
        if (!tableStyles.isEmpty()) {
            for (Element style : styleChain(tableStyles.peek())) {
                applyRunProperties(ts, child(style, W, "rPr"));
            }
        }
        for (Element style : styleChain(paragraphStyleId)) {
            applyRunProperties(ts, child(style, W, "rPr"));
        }
        for (Element style : styleChain(runStyleId)) {
            applyRunProperties(ts, child(style, W, "rPr"));
        }
        applyRunProperties(ts, rPr);
        return ts;
    }

    /**
     * 把一层 w:rPr 叠加到文字样式上：声明了的属性覆盖前一层，显式关闭的属性移除
     *
     * @param ts  文字样式，按 文档默认 → 样式链 → 直接格式 的顺序逐层叠加
     * @param rPr 该层的 w:rPr；为 null 时不变
     */
    private static void applyRunProperties(JSONObject ts, Element rPr) {
        if (rPr == null) {
            return;
        }
        // 1. 字体、字号
        Element fonts = child(rPr, W, "rFonts");
        if (fonts != null) {
            String ascii = StrUtil.blankToDefault(attr(fonts, "ascii"), attr(fonts, "hAnsi"));
            if (StrUtil.isNotBlank(ascii)) {
                ts.put("ff", ascii);
            }
            if (StrUtil.isNotBlank(attr(fonts, "eastAsia"))) {
                ts.put("eastAsiaFontFamily", attr(fonts, "eastAsia"));
            }
        }
        Double size = parseNumber(attr(child(rPr, W, "sz"), "val"));
        if (size != null && size > 0) {
            ts.put("fs", size / 2);
        }
        // 2. 粗斜体、下划线、删除线、上下标
        putFlag(ts, "bl", child(rPr, W, "b"));
        putFlag(ts, "it", child(rPr, W, "i"));
        Element underline = child(rPr, W, "u");
        if (underline != null) {
            putDecoration(ts, "ul", !"none".equals(attr(underline, "val")));
        }
        Element strike = firstNonNull(child(rPr, W, "strike"), child(rPr, W, "dstrike"));
        if (strike != null) {
            putDecoration(ts, "st", onOff(strike));
        }
        String vertAlign = attr(child(rPr, W, "vertAlign"), "val");
        if (vertAlign != null) {
            if ("superscript".equals(vertAlign) || "subscript".equals(vertAlign)) {
                ts.put("va", "superscript".equals(vertAlign) ? 3 : 2);
            } else {
                ts.remove("va");
            }
        }
        // 3. 颜色、底色（突出显示优先于底纹）
        Element color = child(rPr, W, "color");
        if (color != null) {
            String val = attr(color, "val");
            if (isHexColor(val)) {
                ts.put("cl", new JSONObject().fluentPut("rgb", "#" + val.toUpperCase(Locale.ROOT)));
            } else {
                ts.remove("cl");
            }
        }
        String fill = attr(child(rPr, W, "shd"), "fill");
        if (isHexColor(fill)) {
            ts.put("bg", new JSONObject().fluentPut("rgb", "#" + fill.toUpperCase(Locale.ROOT)));
        }
        Element highlight = child(rPr, W, "highlight");
        if (highlight != null) {
            String rgb = HIGHLIGHT_COLORS.get(attr(highlight, "val"));
            if (rgb != null) {
                ts.put("bg", new JSONObject().fluentPut("rgb", "#" + rgb));
            } else if (!isHexColor(fill)) {
                ts.remove("bg");
            }
        }
        // 4. 隐藏文字：先打标记，生成样式段时（run 方法）去掉标记，标记的文字不导入
        Element vanish = child(rPr, W, "vanish");
        if (vanish != null) {
            if (onOff(vanish)) {
                ts.put("_vanish", 1);
            } else {
                ts.remove("_vanish");
            }
        }
    }

    /**
     * 段落格式：文档默认 → 表格样式 → 段落样式链 → 直接格式
     *
     * @param styleId 段落的 w:pStyle
     * @param pPr     段落的 w:pPr（直接格式）
     * @return Univer 的 paragraphStyle；没有格式时为空对象
     */
    private JSONObject readParagraphStyle(String styleId, Element pPr) {
        // 0.1 逐层叠加成 w:pPr 的原始属性；在表格里时叠加表格样式
        Map<String, String> raw = new HashMap<>();
        applyParagraphProperties(raw, defaultPPr);
        if (!tableStyles.isEmpty()) {
            for (Element style : styleChain(tableStyles.peek())) {
                applyParagraphProperties(raw, child(style, W, "pPr"));
            }
        }
        // 0.2 段落样式链：同时按样式名识别标题，链上靠后（越具体）的优先
        Integer namedStyleType = null;
        for (Element style : styleChain(styleId)) {
            applyParagraphProperties(raw, child(style, W, "pPr"));
            Integer named = namedStyleType(style);
            namedStyleType = named != null ? named : namedStyleType;
        }
        applyParagraphProperties(raw, pPr);
        // 0.3 按原始属性换算成 Univer 的段落格式
        JSONObject style = new JSONObject();
        // 1. 标题：样式名 heading 1～5、Title、Subtitle；或大纲级别 0～4
        if (namedStyleType == null && raw.containsKey("outlineLvl")) {
            double level = parseDouble(raw.get("outlineLvl"), 9);
            namedStyleType = level >= 0 && level <= 4 ? (int) level + 4 : null;
        }
        if (namedStyleType != null) {
            style.put("namedStyleType", namedStyleType);
        }
        // 2. 对齐
        String jc = raw.get("jc");
        if (jc != null) {
            Integer align = "center".equals(jc) ? Integer.valueOf(2) : "right".equals(jc) || "end".equals(jc) ? Integer.valueOf(3)
                    : "both".equals(jc) ? Integer.valueOf(4) : "distribute".equals(jc) ? Integer.valueOf(6)
                    : "left".equals(jc) || "start".equals(jc) ? Integer.valueOf(1) : null;
            if (align != null) {
                style.put("horizontalAlign", align);
            }
        }
        // 3. 段前段后、行距
        putPoints(style, "spaceAbove", raw.get("before"));
        putPoints(style, "spaceBelow", raw.get("after"));
        Double line = parseNumber(raw.get("line"));
        if (line != null && line > 0) {
            String rule = raw.get("lineRule");
            if ("exact".equals(rule) || "atLeast".equals(rule)) {
                style.put("lineSpacing", round(line / 20));
                style.put("spacingRule", "exact".equals(rule) ? 2 : 1);
            } else {
                style.put("lineSpacing", round(line / 240));
                style.put("spacingRule", 0);
            }
        }
        // 4. 缩进：字符单位优先
        putIndent(style, "indentStart", raw.get("startChars"), raw.get("start"));
        putIndent(style, "indentEnd", raw.get("endChars"), raw.get("end"));
        if (raw.containsKey("hanging") || raw.containsKey("hangingChars")) {
            putIndent(style, "hanging", raw.get("hangingChars"), raw.get("hanging"));
        } else {
            putIndent(style, "indentFirstLine", raw.get("firstLineChars"), raw.get("firstLine"));
        }
        // 5. 分页
        for (String key : new String[]{"pageBreakBefore", "keepNext", "keepLines"}) {
            if ("1".equals(raw.get(key))) {
                style.put(key, 1);
            }
        }
        return style;
    }

    /**
     * 把一层 w:pPr 叠加到原始属性上，键为 w:pPr 的属性名，值为原文；后叠加的覆盖前面
     *
     * @param raw 原始属性
     * @param pPr 该层的 w:pPr；为 null 时不变
     */
    private static void applyParagraphProperties(Map<String, String> raw, Element pPr) {
        if (pPr == null) {
            return;
        }
        // 1. 对齐、段前段后、行距
        putAttr(raw, "jc", child(pPr, W, "jc"), "val");
        Element spacing = child(pPr, W, "spacing");
        if (spacing != null) {
            for (String key : new String[]{"before", "after", "line", "lineRule"}) {
                putAttr(raw, key, spacing, key);
            }
        }
        // 2. 缩进：start/end 兼容旧写法 left/right；悬挂与首行缩进互斥，后声明的一层生效
        Element ind = child(pPr, W, "ind");
        if (ind != null) {
            putAttr(raw, "start", ind, ind.hasAttributeNS(W, "start") ? "start" : "left");
            putAttr(raw, "end", ind, ind.hasAttributeNS(W, "end") ? "end" : "right");
            putAttr(raw, "startChars", ind, ind.hasAttributeNS(W, "startChars") ? "startChars" : "leftChars");
            putAttr(raw, "endChars", ind, ind.hasAttributeNS(W, "endChars") ? "endChars" : "rightChars");
            if (ind.hasAttributeNS(W, "hanging") || ind.hasAttributeNS(W, "hangingChars")) {
                raw.remove("firstLine");
                raw.remove("firstLineChars");
                putAttr(raw, "hanging", ind, "hanging");
                putAttr(raw, "hangingChars", ind, "hangingChars");
            } else if (ind.hasAttributeNS(W, "firstLine") || ind.hasAttributeNS(W, "firstLineChars")) {
                raw.remove("hanging");
                raw.remove("hangingChars");
                putAttr(raw, "firstLine", ind, "firstLine");
                putAttr(raw, "firstLineChars", ind, "firstLineChars");
            }
        }
        // 3. 分页控制、大纲级别
        for (String key : new String[]{"pageBreakBefore", "keepNext", "keepLines"}) {
            Element flag = child(pPr, W, key);
            if (flag != null) {
                raw.put(key, onOff(flag) ? "1" : "0");
            }
        }
        putAttr(raw, "outlineLvl", child(pPr, W, "outlineLvl"), "val");
    }

    /**
     * 按样式名识别 Univer 的 namedStyleType：Title 为 2，Subtitle 为 3，heading 1～5 为 4～8
     *
     * @param style w:style 元素
     * @return namedStyleType；不是标题样式时为 null
     */
    private static Integer namedStyleType(Element style) {
        // 样式名不区分大小写、忽略空格（Word 内置名为 heading 1，部分软件写 Heading1）
        String name = StrUtil.nullToEmpty(attr(child(style, W, "name"), "val")).toLowerCase(Locale.ROOT).replace(" ", "");
        if ("title".equals(name)) {
            return 2;
        }
        if ("subtitle".equals(name)) {
            return 3;
        }
        if (name.matches("heading[1-5]")) {
            return name.charAt(7) - '1' + 4;
        }
        return null;
    }

    // ========== 列表 ==========

    /**
     * 列表：项目符号为 BULLET_LIST，其余为 ORDER_LIST；每个 numId 一个 listId。超出预设的格式进清单
     *
     * @param styleId 段落的 w:pStyle
     * @param pPr     段落的 w:pPr
     * @return Univer 的 bullet；不是列表段落时为 null
     */
    private JSONObject readBullet(String styleId, Element pPr) {
        // 1. 编号：直接格式优先，没有时取段落样式链
        String numId = null;
        String level = null;
        for (Element style : styleChain(styleId)) {
            Element numPr = child(child(style, W, "pPr"), W, "numPr");
            numId = numPr != null && attr(child(numPr, W, "numId"), "val") != null ? attr(child(numPr, W, "numId"), "val") : numId;
            level = numPr != null && attr(child(numPr, W, "ilvl"), "val") != null ? attr(child(numPr, W, "ilvl"), "val") : level;
        }
        Element numPr = pPr != null ? child(pPr, W, "numPr") : null;
        if (numPr != null) {
            numId = attr(child(numPr, W, "numId"), "val") != null ? attr(child(numPr, W, "numId"), "val") : numId;
            level = attr(child(numPr, W, "ilvl"), "val") != null ? attr(child(numPr, W, "ilvl"), "val") : level;
        }
        if (numId == null || "0".equals(numId) || document.getNumbering() == null) {
            return null;
        }
        int nestingLevel = (int) Math.max(0, Math.min(8, parseDouble(level, 0)));
        // 2. 级别定义：lvlOverride 优先，其次 abstractNum
        Element lvl = findLevel(numId, nestingLevel);
        if (lvl == null) {
            return null;
        }
        String numFmt = StrUtil.nullToEmpty(attr(child(lvl, W, "numFmt"), "val"));
        if ("none".equals(numFmt)) {
            return null;
        }
        boolean bullet = "bullet".equals(numFmt);
        // 3. 与预设不同的格式：提示一次
        String[] presets = {"decimal", "lowerLetter", "lowerRoman"};
        String lvlText = StrUtil.nullToEmpty(attr(child(lvl, W, "lvlText"), "val"));
        String start = attr(child(lvl, W, "start"), "val");
        boolean simplified = !bullet && (!presets[nestingLevel % 3].equals(numFmt) || !lvlText.equals("%" + (nestingLevel + 1) + ".")
                || (start != null && !"1".equals(start)));
        if (simplified && simplifiedLists.add(numId)) {
            count("COMPLEX_NUMBERING_SIMPLIFIED", 1);
        }
        return new JSONObject().fluentPut("listType", bullet ? "BULLET_LIST" : "ORDER_LIST")
                .fluentPut("listId", "list_" + numId).fluentPut("nestingLevel", nestingLevel);
    }

    /**
     * 查编号级别的定义 w:lvl：w:num 的 lvlOverride 优先，其次它引用的 abstractNum
     *
     * @param numId 编号 w:numId
     * @param level 级别 w:ilvl
     * @return w:lvl；编号或级别不存在时为 null
     */
    private Element findLevel(String numId, int level) {
        // 1. 实例 w:num 里覆盖的级别
        XWPFNum num = document.getNumbering().getNum(new BigInteger(numId));
        if (num == null || num.getCTNum() == null) {
            return null;
        }
        Element numElement = (Element) num.getCTNum().getDomNode();
        for (Element override : children(numElement, W, "lvlOverride")) {
            Element lvl = child(override, W, "lvl");
            if (lvl != null && String.valueOf(level).equals(attr(override, "ilvl"))) {
                return lvl;
            }
        }
        // 2. 抽象编号 w:abstractNum 里的级别
        String abstractNumId = attr(child(numElement, W, "abstractNumId"), "val");
        XWPFAbstractNum abstractNum = abstractNumId != null ? document.getNumbering().getAbstractNum(new BigInteger(abstractNumId)) : null;
        if (abstractNum == null || abstractNum.getCTAbstractNum() == null) {
            return null;
        }
        for (Element lvl : children((Element) abstractNum.getCTAbstractNum().getDomNode(), W, "lvl")) {
            if (String.valueOf(level).equals(attr(lvl, "ilvl"))) {
                return lvl;
            }
        }
        return null;
    }

    // ========== 清单 ==========

    /**
     * 统计不保留的元素，标签同 yudao-univer 的 scanUnsupportedDocxFeatures
     *
     * @param root 正文 w:body，或页眉页脚的根元素
     */
    private void scanUnsupported(Element root) {
        // 1. 形状、文本框、SmartArt、脚注尾注、批注修订、嵌入对象
        count("UNSUPPORTED_SHAPE", descendants(root, VML, "shape").size() + descendants(root, WPS, "wsp").size());
        count("UNSUPPORTED_TEXTBOX", descendants(root, W, "txbxContent").size());
        count("UNSUPPORTED_SMARTART", descendants(root, DGM, "relIds").size());
        count("UNSUPPORTED_NOTE", descendants(root, W, "footnoteReference").size() + descendants(root, W, "endnoteReference").size());
        count("UNSUPPORTED_COMMENT_TRACK", descendants(root, W, "commentRangeStart").size()
                + descendants(root, W, "ins").size() + descendants(root, W, "del").size());
        count("UNSUPPORTED_EMBED", descendants(root, OFFICE, "OLEObject").size() + descendants(root, CHART, "chart").size());
        // 2. 分节、分栏：只在正文里有
        if ("body".equals(root.getLocalName())) {
            List<Element> sections = descendants(root, W, "sectPr");
            if (sections.size() > 1) {
                count("MULTI_SECTION_FLATTENED", sections.size());
            }
            // 分栏版式（w:cols 的栏数大于 1）：按单栏导入；不等宽分栏可以不写 num，栏数为直属 w:col 的个数
            for (Element sectPr : sections) {
                Element cols = child(sectPr, W, "cols");
                if (Math.max(parseDouble(attr(cols, "num"), 1), children(cols, W, "col").size()) > 1) {
                    count("UNSUPPORTED_COLUMNS", 1);
                }
            }
        }
    }

    /**
     * 清空域的状态：每个正文、页眉页脚分开计算，前一个里没闭合的域不影响后一个
     */
    private void resetField() {
        // 域的嵌套层数、域代码都清零
        fieldDepth = 0;
        fieldCode.clear();
    }

    /**
     * 累加清单项的数量
     *
     * @param code  清单编码，如 UNSUPPORTED_SHAPE
     * @param count 本次的数量；不大于 0 时不记
     */
    private void count(String code, int count) {
        // 没有出现的不进清单，避免数量为 0 的提示
        if (count > 0) {
            counts.merge(code, count, Integer::sum);
        }
    }

    /**
     * 按累加的数量生成导入提示清单
     *
     * @return 提示清单，顺序同第一次出现的顺序
     */
    private List<Warning> buildWarnings() {
        // 每个编码一条，附带中文提示和数量
        List<Warning> warnings = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            warnings.add(new Warning(entry.getKey(), message(entry.getKey(), entry.getValue()), entry.getValue()));
        }
        return warnings;
    }

    /**
     * 清单项的中文提示，文案对齐 yudao-univer 的导入提示
     *
     * @param code  清单编码
     * @param count 数量
     * @return 提示文字
     */
    private static String message(String code, int count) {
        // 未知编码：给通用提示
        switch (code) {
            case "UNSUPPORTED_SHAPE":
                return "检测到 " + count + " 处矢量形状 (Shape)，导入不保留该元素";
            case "UNSUPPORTED_TEXTBOX":
                return "检测到 " + count + " 处浮动文本框 (TextBox)，导入不保留该元素";
            case "UNSUPPORTED_SMARTART":
                return "检测到 " + count + " 处SmartArt 图形，导入不保留该元素";
            case "UNSUPPORTED_NOTE":
                return "检测到 " + count + " 处脚注/尾注，导入不保留该元素";
            case "UNSUPPORTED_COMMENT_TRACK":
                return "检测到 " + count + " 处批注或修订痕迹，导入不保留批注与修订标记，修订按接受插入、删除后的文字导入";
            case "UNSUPPORTED_EMBED":
                return "检测到 " + count + " 处 OLE 嵌入对象或图表，导入不保留该元素";
            case "UNSUPPORTED_FIELD":
                return "检测到 " + count + " 处域（页码、目录、引用等），已按当前显示的文字导入，不再自动更新";
            case "MULTI_SECTION_FLATTENED":
                return "文档包含 " + count + " 节，已按第一节的纸张、页边距、页眉页脚导入，其余节的设置不保留";
            case "FLOATING_IMAGE_INLINE":
                return count + " 张浮动锚定图片已自动降级为行内嵌入图片";
            case "COMPLEX_NUMBERING_SIMPLIFIED":
                return count + " 个列表的编号格式超出预设（项目符号；1. a. i. 多级编号），已按预设样式导入";
            case "NESTED_TABLE_FLATTENED":
                return "检测到 " + count + " 个嵌套表格，已把内容展开到外层单元格";
            case "UNSUPPORTED_HYPERLINK":
                return count + " 个超链接的地址类型不支持（只保留 http、https、ftp、mailto 和文档内书签），已按普通文字导入";
            case "UNSUPPORTED_COLUMNS":
                return "检测到 " + count + " 处分栏（多栏版式或分栏符），Univer 文档不支持分栏，已按单栏导入";
            case "BLOCK_SDT_FLATTENED":
                return count + " 个块级内容控件（整段、整表的控件）已按其中的内容导入，控件属性不保留";
            case "UNSUPPORTED_IMAGE":
                return count + " 张图片为外部链接或暂不支持的格式（如 EMF、WMF、SVG、TIFF），未导入";
            default:
                return "检测到 " + count + " 处不支持的元素";
        }
    }

    // ========== 工具 ==========

    /**
     * 文字样式对应的共用样式段：相同样式的相邻文字合成一个 textRun
     */
    private JSONObject run(JSONObject ts) {
        ts.remove("_vanish");
        if (ts.isEmpty()) {
            return null;
        }
        return runs.computeIfAbsent(ts.toJSONString(), key -> new JSONObject().fluentPut("ts", ts));
    }

    /**
     * 开关属性（如 w:b、w:i）叠加到文字样式：开启时为 1，显式关闭时移除前一层的值
     *
     * @param ts   文字样式
     * @param key  Univer 的样式键，如 bl、it
     * @param flag 开关元素；为 null 时沿用前一层
     */
    private static void putFlag(JSONObject ts, String key, Element flag) {
        // 1. 未声明：沿用前一层
        if (flag == null) {
            return;
        }
        // 2. 开启或关闭
        if (onOff(flag)) {
            ts.put(key, 1);
        } else {
            ts.remove(key);
        }
    }

    /**
     * 线条装饰（下划线、删除线）叠加到文字样式：开启时为 {s: 1}，关闭时移除前一层的值
     *
     * @param ts  文字样式
     * @param key Univer 的样式键，如 ul、st
     * @param on  是否开启
     */
    private static void putDecoration(JSONObject ts, String key, boolean on) {
        // 装饰为对象，s 为 1 表示显示
        if (on) {
            ts.put(key, new JSONObject().fluentPut("s", 1));
        } else {
            ts.remove(key);
        }
    }

    /**
     * 缇换算成磅，按 {v: 磅} 写入段落格式
     *
     * @param style 段落格式
     * @param key   Univer 的键，如 spaceAbove
     * @param twips 缇（或带单位的长度）；为空、不是数字时不写
     */
    private static void putPoints(JSONObject style, String key, String twips) {
        // 保留两位小数
        Double points = twipsToPoints(twips);
        if (points != null) {
            style.put(key, new JSONObject().fluentPut("v", round(points)));
        }
    }

    /**
     * 缩进：字符单位（百分之一字符）优先，u 为 2（字符）；否则缇换算成磅
     */
    private static void putIndent(JSONObject style, String key, String chars, String twips) {
        Double charCount = parseNumber(chars);
        if (charCount != null && charCount != 0) {
            style.put(key, new JSONObject().fluentPut("v", round(charCount / 100)).fluentPut("u", 2));
            return;
        }
        putPoints(style, key, twips);
    }

    private static void putAttr(Map<String, String> raw, String key, Element element, String attribute) {
        String value = attr(element, attribute);
        if (value != null) {
            raw.put(key, value);
        }
    }

    private static JSONObject unit(double points) {
        return new JSONObject().fluentPut("v", points).fluentPut("u", 0);
    }

    /**
     * 缇（或带单位的长度，如 12pt）换算成磅
     *
     * @param value 长度：纯数字按缇（1/20 磅），也可带 pt、in、cm、mm、pc、pi 单位
     * @return 磅；为空、不是数字时为 null
     */
    static Double twipsToPoints(String value) {
        if (StrUtil.isBlank(value)) {
            return null;
        }
        // 1. 按单位确定换算系数，默认按缇
        String text = value.trim();
        double factor = 1.0 / 20;
        if (text.endsWith("pt")) {
            factor = 1;
        } else if (text.endsWith("in")) {
            factor = 72;
        } else if (text.endsWith("cm")) {
            factor = 72 / 2.54;
        } else if (text.endsWith("mm")) {
            factor = 72 / 25.4;
        } else if (text.endsWith("pc") || text.endsWith("pi")) {
            factor = 12;
        }
        // 2. 去掉单位后换算
        Double number = parseNumber(text.replaceAll("[a-z]+$", ""));
        return number != null ? number * factor : null;
    }

    /**
     * 解析数字
     *
     * @param value 文字，前后空白忽略
     * @return 数字；为空、不是数字时为 null
     */
    private static Double parseNumber(String value) {
        // 空或格式不对都返回 null，由调用方忽略该属性
        if (StrUtil.isBlank(value)) {
            return null;
        }
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static double parseDouble(String value, double defaultValue) {
        Double number = parseNumber(value);
        return number != null ? number : defaultValue;
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    private static boolean isHexColor(String value) {
        return value != null && value.matches("[0-9a-fA-F]{6}");
    }

    /**
     * 开关属性：没有 w:val，或 w:val 不是 0、false、off 时为开
     */
    private static boolean onOff(Element element) {
        return onOff(element, "val");
    }

    private static boolean onOff(Element element, String attribute) {
        if (element == null || !element.hasAttributeNS(W, attribute)) {
            return element != null && "val".equals(attribute);
        }
        String value = element.getAttributeNS(W, attribute);
        return !"0".equals(value) && !"false".equals(value) && !"off".equals(value);
    }

    private static String attr(Element element, String name) {
        return attr(element, name, W);
    }

    private static String attr(Element element, String name, String namespace) {
        if (element == null) {
            return null;
        }
        if (namespace != null) {
            return element.hasAttributeNS(namespace, name) ? element.getAttributeNS(namespace, name) : null;
        }
        return element.hasAttribute(name) ? element.getAttribute(name) : null;
    }

    /**
     * 元素里的文字：XmlBeans 的 DOM 没有实现 Level 3 的 getTextContent
     */
    private static String text(Element element) {
        StringBuilder sb = new StringBuilder();
        for (Node node = element.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node.getNodeType() == Node.TEXT_NODE || node.getNodeType() == Node.CDATA_SECTION_NODE) {
                sb.append(node.getNodeValue());
            }
        }
        return sb.toString();
    }

    private static Element firstNonNull(Element first, Element second) {
        return first != null ? first : second;
    }

    private static Element child(Element parent, String namespace, String localName) {
        if (parent == null) {
            return null;
        }
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element && localName.equals(node.getLocalName()) && namespace.equals(node.getNamespaceURI())) {
                return (Element) node;
            }
        }
        return null;
    }

    private static List<Element> children(Element parent) {
        List<Element> result = new ArrayList<>();
        if (parent == null) {
            return result;
        }
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element) {
                result.add((Element) node);
            }
        }
        return result;
    }

    private static List<Element> children(Element parent, String namespace, String localName) {
        List<Element> result = new ArrayList<>();
        for (Element element : children(parent)) {
            if (localName.equals(element.getLocalName()) && namespace.equals(element.getNamespaceURI())) {
                result.add(element);
            }
        }
        return result;
    }

    private static List<Element> descendants(Element root, String namespace, String localName) {
        List<Element> result = new ArrayList<>();
        if (root == null) {
            return result;
        }
        NodeList nodes = root.getElementsByTagNameNS(namespace, localName);
        for (int i = 0; i < nodes.getLength(); i++) {
            result.add((Element) nodes.item(i));
        }
        return result;
    }

}
