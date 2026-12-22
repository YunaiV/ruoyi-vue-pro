package cn.iocoder.yudao.module.report.framework.ajreport.core.word;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.apache.poi.common.usermodel.PictureType;
import org.apache.poi.openxml4j.exceptions.InvalidFormatException;
import org.apache.poi.util.Units;
import org.apache.poi.wp.usermodel.HeaderFooterType;
import org.apache.poi.xwpf.usermodel.BodyElementType;
import org.apache.poi.xwpf.usermodel.BreakType;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.LineSpacingRule;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.TableRowHeightRule;
import org.apache.poi.xwpf.usermodel.UnderlinePatterns;
import org.apache.poi.xwpf.usermodel.XWPFAbstractNum;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFHeaderFooter;
import org.apache.poi.xwpf.usermodel.XWPFHyperlinkRun;
import org.apache.poi.xwpf.usermodel.XWPFNumbering;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFPicture;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFStyle;
import org.apache.poi.xwpf.usermodel.XWPFStyles;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.apache.xmlbeans.impl.xb.xmlschema.SpaceAttribute;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.CTInline;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTAbstractNum;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBody;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTDataBinding;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTFonts;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTHyperlink;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTInd;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTLvl;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageMar;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSdtContentRun;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSdtDate;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSdtDropDownList;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSdtListItem;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSdtPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSdtRun;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTShd;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSimpleField;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTStyle;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblBorders;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblGrid;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblWidth;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcBorders;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcMar;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTText;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STFldCharType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STJc;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STJcTable;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STLock;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STMerge;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STNumberFormat;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STPageOrientation;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STShd;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STStyleType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblLayoutType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblWidth;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordDocBody.*;

/**
 * 用 POI XWPF 把 Univer 文档快照（IDocumentData，一般是 {@link AjWordSnapshotFiller} 填好数据的预览快照）写成 docx
 *
 * 芋道新增（D08 服务端生成）：浏览器的 yudao-univer exportDocxBytes 也是把同一份快照编码成 docx，这里按同样的映射写，
 * 两边能对照（W11）。写出的部件：document、styles、numbering（有列表时）、header、footer、media（有图片时）。
 *
 * 映射（见计划「DOCX 往返」对照表）：
 * 1. 段落：对齐、段前段后、行距（倍数、最小值、固定值）、左右缩进、首行缩进、悬挂、段前分页、与下段同页；
 *    namedStyleType 写成 Heading1～5、Title、Subtitle 样式，字号、粗体同 Univer 的 NAMED_STYLE_MAP；列表写成 numbering
 *    （BULLET_LIST 系为项目符号，ORDER_LIST 系为 1. a. i. 的多级编号，每个 listId 单独编号）
 * 2. 文字：字体（w:rFonts 的 ascii、hAnsi 取 ff，eastAsia 取 eastAsiaFontFamily，没有时同 ff）、字号、粗斜体、下划线、删除线、
 *    颜色、底色（w:shd）、上下标；制表符、分页符（w:br w:type="page"）；超链接（customRanges 的 rangeType 0）；
 *    页码域（customRanges 的 rangeType 5、properties.yudaoBlockKind 为 docField，指令为 PAGE、NUMPAGES）写成 Word 域，
 *    区间里的文字为域的缓存结果（同浏览器导出：复合域写 w:fldChar + w:instrText，简单域写 w:fldSimple）
 * 3. 表格：列宽（tblGrid，固定布局）、对齐、行高（最小值、固定值）、跨页重复表头（w:tblHeader）、行不跨页、
 *    跨列（gridSpan，被覆盖的格 columnSpan 为 0 不写）、跨行（vMerge，被覆盖的格 rowSpan 为 0 写 continue）、
 *    背景、垂直对齐、四边边框、内边距；单元格里的多个段落、嵌套表格。整篇都没有边框设置的表格写 0.5 磅细线网格（同浏览器导出）
 * 4. 图片：customBlocks 对应 drawings 的图片，写成嵌入（wp:inline）图片，大小取 docTransform.size；
 *    浮动（非 inline）的图片同样写成嵌入。来源为 data URI 时直接解码，为地址时经 imageLoader 读取（读不到时不写）
 * 5. 页面：documentStyle 的纸张、方向、页边距、页眉页脚距离；默认、首页、偶数页的页眉页脚
 *
 * 不支持（不承诺）：多节（sectionBreaks 里的分节设置只取文档级的）、分栏、脚注尾注、批注修订、文本框、形状、
 * PNG、JPEG、GIF、BMP 以外的图片格式；PAGE、NUMPAGES 以外的域（含带其他开关的页码域）写成当前文字
 *
 * @author 芋道源码
 */
public final class AjWordDocxWriter {

    /**
     * 默认纸张：A4，单位磅（同 yudao-univer）
     */
    private static final double DEFAULT_PAGE_WIDTH = 595.28;
    private static final double DEFAULT_PAGE_HEIGHT = 841.89;
    /**
     * 默认页边距，单位磅（同 yudao-univer 的 exportDocxBytes）
     */
    private static final double DEFAULT_MARGIN_TOP = 56;
    private static final double DEFAULT_MARGIN_BOTTOM = 56;
    private static final double DEFAULT_MARGIN_LEFT = 64;
    private static final double DEFAULT_MARGIN_RIGHT = 64;
    private static final double DEFAULT_MARGIN_HEADER = 36;
    /**
     * 默认字体、字号（半磅），同 yudao-univer 的 exportDocxBytes
     */
    private static final String DEFAULT_ASCII_FONT = "Calibri";
    private static final String DEFAULT_EAST_ASIA_FONT = "Microsoft YaHei";
    private static final int DEFAULT_FONT_HALF_POINTS = 22;
    /**
     * 图片没有大小时的默认值，单位磅（同 yudao-univer）
     */
    private static final double DEFAULT_IMAGE_WIDTH = 140;
    private static final double DEFAULT_IMAGE_HEIGHT = 90;
    /**
     * 没有边框设置的表格用的网格线颜色，同 yudao-univer
     */
    private static final String DEFAULT_BORDER_COLOR = "CBD5E1";

    /**
     * 标题样式：namedStyleType → 样式编号、名称、字号（磅）、粗体、颜色，同 Univer 的 NAMED_STYLE_MAP
     */
    private static final Object[][] NAMED_STYLES = {
            {2, "Title", "Title", 26, true, null},
            {3, "Subtitle", "Subtitle", 15, false, "999999"},
            {4, "Heading1", "heading 1", 20, true, null},
            {5, "Heading2", "heading 2", 18, true, null},
            {6, "Heading3", "heading 3", 16, true, null},
            {7, "Heading4", "heading 4", 14, true, null},
            {8, "Heading5", "heading 5", 12, true, null},
    };

    /**
     * 图片的 data URI：group(1) 为图片格式（如 png），group(2) 为 base64 内容
     */
    private static final Pattern DATA_URI = Pattern.compile("^data:image/([a-zA-Z0-9+.-]+);base64,(.+)$", Pattern.DOTALL);
    /**
     * 日期控件的 date.fullDate：年-月-日开头（可带时间）
     */
    private static final Pattern ISO_DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}.*");
    /**
     * 颜色 rgb(r, g, b) 或 rgba(r, g, b, a)：group(1～3) 为红绿蓝分量
     */
    private static final Pattern RGB = Pattern.compile("^rgba?\\(\\s*(\\d+)\\s*,\\s*(\\d+)\\s*,\\s*(\\d+).*\\)$");
    /**
     * 写成 Word 域的页码指令：group(1) 为 PAGE 或 NUMPAGES，group(2) 为可选的 \* MERGEFORMAT；
     * 写出时按匹配结果用固定的写法，不透传快照里的指令
     */
    private static final Pattern PAGE_FIELD_INSTRUCTION = Pattern.compile("^(PAGE|NUMPAGES)(\\s+\\\\\\*\\s*MERGEFORMAT)?$",
            Pattern.CASE_INSENSITIVE);

    private final JSONObject snapshot;
    private final Function<String, byte[]> imageLoader;
    /**
     * 本次导出读过、解码过的图片：key 为图片地址或 data URI；读不到的地址 value 为 null
     */
    private final Map<String, byte[]> loadedImages = new HashMap<>();
    private final Map<String, byte[]> decodedImages = new HashMap<>();
    private final XWPFDocument document = new XWPFDocument();
    private final JSONObject tableSource;
    private final JSONObject drawings;
    /**
     * listId → 编号（w:num）
     */
    private final Map<String, BigInteger> numIds = new HashMap<>();
    /**
     * 项目符号、多级编号的抽象编号（w:abstractNum）
     */
    private BigInteger bulletAbstractNumId;
    private BigInteger orderAbstractNumId;
    /**
     * 图片的 docPr 编号，文档内唯一
     */
    private long pictureSequence;

    private AjWordDocxWriter(JSONObject snapshot, Function<String, byte[]> imageLoader) {
        this.snapshot = snapshot;
        this.imageLoader = imageLoader;
        this.tableSource = snapshot.getJSONObject("tableSource") != null ? snapshot.getJSONObject("tableSource") : new JSONObject();
        this.drawings = snapshot.getJSONObject("drawings") != null ? snapshot.getJSONObject("drawings") : new JSONObject();
    }

    /**
     * 写 docx
     *
     * @param snapshot    文档快照
     * @param imageLoader 按地址读取图片内容，读不到时返回 null；可为 null（地址图片都不写）
     * @return docx 文件内容
     */
    public static byte[] write(JSONObject snapshot, Function<String, byte[]> imageLoader) throws IOException {
        AjWordDocxWriter writer = new AjWordDocxWriter(snapshot, imageLoader);
        try (XWPFDocument document = writer.document) {
            writer.writeDocument();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.write(out);
            return out.toByteArray();
        }
    }

    /**
     * 按「样式 → 正文 → 页眉页脚 → 页面设置」的顺序写出各部件
     */
    private void writeDocument() {
        JSONObject documentStyle = snapshot.getJSONObject("documentStyle") != null ? snapshot.getJSONObject("documentStyle") : new JSONObject();
        // 1. 样式：默认字体、字号，标题样式
        writeStyles();
        // 2. 正文
        AjWordDocBody body = AjWordDocBody.parse(snapshot.getJSONObject("body"));
        writeBlocks(container(document::createParagraph, () -> {
            XWPFTable table = document.createTable();
            table.removeRow(0);
            return table;
        }, Collections.emptyList()), body, 0, body.length());
        // 3. 页眉页脚：默认、首页、偶数页
        writeHeaderFooter(documentStyle, "defaultHeaderId", "headers", HeaderFooterType.DEFAULT, true);
        writeHeaderFooter(documentStyle, "defaultFooterId", "footers", HeaderFooterType.DEFAULT, false);
        if (documentStyle.getIntValue("useFirstPageHeaderFooter") == 1) {
            writeHeaderFooter(documentStyle, "firstPageHeaderId", "headers", HeaderFooterType.FIRST, true);
            writeHeaderFooter(documentStyle, "firstPageFooterId", "footers", HeaderFooterType.FIRST, false);
        }
        if (documentStyle.getIntValue("evenAndOddHeaders") == 1) {
            writeHeaderFooter(documentStyle, "evenPageHeaderId", "headers", HeaderFooterType.EVEN, true);
            writeHeaderFooter(documentStyle, "evenPageFooterId", "footers", HeaderFooterType.EVEN, false);
            document.setEvenAndOddHeadings(true);
        }
        // 4. 页面设置
        writeSection(documentStyle);
    }

    // ========== 样式 ==========

    private void writeStyles() {
        XWPFStyles styles = document.createStyles();
        CTFonts fonts = CTFonts.Factory.newInstance();
        fonts.setAscii(DEFAULT_ASCII_FONT);
        fonts.setHAnsi(DEFAULT_ASCII_FONT);
        fonts.setEastAsia(DEFAULT_EAST_ASIA_FONT);
        fonts.setCs(DEFAULT_ASCII_FONT);
        styles.setDefaultFonts(fonts);
        CTRPr defaultRPr = styles.getCtStyles().getDocDefaults().getRPrDefault().getRPr();
        defaultRPr.addNewSz().setVal(BigInteger.valueOf(DEFAULT_FONT_HALF_POINTS));
        defaultRPr.addNewSzCs().setVal(BigInteger.valueOf(DEFAULT_FONT_HALF_POINTS));
        // 正文样式，标题样式基于它
        CTStyle normal = CTStyle.Factory.newInstance();
        normal.setType(STStyleType.PARAGRAPH);
        normal.setStyleId("Normal");
        normal.setDefault(true);
        normal.addNewName().setVal("Normal");
        normal.addNewQFormat();
        styles.addStyle(new XWPFStyle(normal, styles));
        for (Object[] named : NAMED_STYLES) {
            CTStyle style = CTStyle.Factory.newInstance();
            style.setType(STStyleType.PARAGRAPH);
            style.setStyleId((String) named[1]);
            style.addNewName().setVal((String) named[2]);
            style.addNewBasedOn().setVal("Normal");
            style.addNewQFormat();
            int namedType = (Integer) named[0];
            if (namedType >= 4) {
                style.addNewPPr().addNewOutlineLvl().setVal(BigInteger.valueOf(namedType - 4));
            }
            CTRPr rPr = style.addNewRPr();
            rPr.addNewSz().setVal(BigInteger.valueOf((Integer) named[3] * 2L));
            rPr.addNewSzCs().setVal(BigInteger.valueOf((Integer) named[3] * 2L));
            if ((Boolean) named[4]) {
                rPr.addNewB();
            }
            if (named[5] != null) {
                rPr.addNewColor().setVal(named[5]);
            }
            styles.addStyle(new XWPFStyle(style, styles));
        }
    }

    private static String namedStyleId(Integer namedStyleType) {
        for (Object[] named : NAMED_STYLES) {
            if (named[0].equals(namedStyleType)) {
                return (String) named[1];
            }
        }
        return null;
    }

    // ========== 段落、表格 ==========

    /**
     * 写入段落、表格的容器：文档、页眉页脚、单元格
     */
    private interface Container {

        XWPFParagraph newParagraph();

        XWPFTable newTable();

    }

    /**
     * @param reusable 容器里已有的空段落（新建的单元格、页眉自带一个），先用它们
     */
    private static Container container(Supplier<XWPFParagraph> paragraphs, Supplier<XWPFTable> tables, List<XWPFParagraph> reusable) {
        Deque<XWPFParagraph> pending = new ArrayDeque<>(reusable);
        return new Container() {

            @Override
            public XWPFParagraph newParagraph() {
                return !pending.isEmpty() ? pending.poll() : paragraphs.get();
            }

            @Override
            public XWPFTable newTable() {
                return tables.get();
            }

        };
    }

    /**
     * 写 [start, end) 里的段落、表格；结尾没有段落结束符的文字也写成一段
     */
    private void writeBlocks(Container container, AjWordDocBody body, int start, int end) {
        int segment = start;
        int i = start;
        while (i < end) {
            char c = body.chars.get(i).c;
            if (c == TABLE_START) {
                // 表格前没有段落结束符的文字先写成一段
                if (hasContent(body, segment, i)) {
                    writeParagraph(container.newParagraph(), body, segment, i, null);
                }
                int tableEnd = findTableEnd(body, i, end);
                writeTable(container.newTable(), body, i, tableEnd);
                i = tableEnd + 1;
                segment = i;
            } else if (c == PARAGRAPH) {
                writeParagraph(container.newParagraph(), body, segment, i, body.chars.get(i).paragraph);
                i++;
                segment = i;
            } else if (c == SECTION_BREAK) {
                i++;
                segment = i;
            } else {
                i++;
            }
        }
        if (hasContent(body, segment, end)) {
            writeParagraph(container.newParagraph(), body, segment, end, null);
        }
    }

    private void writeParagraph(XWPFParagraph paragraph, AjWordDocBody body, int start, int end, JSONObject definition) {
        // 1. 段落格式
        if (definition != null) {
            writeParagraphStyle(paragraph, definition);
        }
        // 2. 文字：样式段、超链接相同的连续字符写成一个 run；内容控件写成 w:sdt，页码域写成 Word 域
        String[] urls = hyperlinks(body, start, end);
        int i = start;
        while (i < end) {
            JSONObject sdt = sdtStartingAt(body, i);
            int sdtEnd = sdt != null ? rangeEnd(body, sdt, i, end) : -1;
            if (sdtEnd >= i) {
                writeSdt(paragraph, body, sdt, i, sdtEnd + 1);
                i = sdtEnd + 1;
                continue;
            }
            int fieldEnd = pageFieldEnd(body, urls, start, i, end);
            if (fieldEnd >= i) {
                writePageField(paragraph, body, pageFieldStartingAt(body, i), i, fieldEnd + 1);
                i = fieldEnd + 1;
                continue;
            }
            AjWordDocBody.Ch ch = body.chars.get(i);
            String url = urls[i - start];
            int j = i + 1;
            while (j < end && body.chars.get(j).run == ch.run && ObjUtil.equals(urls[j - start], url)
                    && !isInlineSpecial(body.chars.get(j).c) && !isInlineSpecial(ch.c) && sdtStartingAt(body, j) == null
                    && pageFieldEnd(body, urls, start, j, end) < 0) {
                j++;
            }
            XWPFRun run = url == null ? paragraph.createRun() : url.startsWith("#") ? createAnchorRun(paragraph, url.substring(1))
                    : paragraph.createHyperlinkRun(url);
            writeRunStyle(run, ch.run != null ? ch.run.getJSONObject("ts") : null);
            writeRunContent(run, body, i, j);
            i = j;
        }
    }

    /**
     * 文档内书签的超链接（w:hyperlink 的 w:anchor），不建外部关系
     */
    private static XWPFRun createAnchorRun(XWPFParagraph paragraph, String anchor) {
        CTHyperlink hyperlink = paragraph.getCTP().addNewHyperlink();
        hyperlink.setAnchor(anchor);
        XWPFHyperlinkRun run = new XWPFHyperlinkRun(hyperlink, hyperlink.addNewR(), paragraph);
        paragraph.addRun(run);
        return run;
    }

    /**
     * 内容控件（customRanges 的 rangeType 2）写成行内 w:sdt：别名、标签、锁定、数据绑定路径、日期格式、下拉选项，
     * 同 yudao-univer 的 exportDocxBytes，导回时能还原控件
     */
    private void writeSdt(XWPFParagraph paragraph, AjWordDocBody body, JSONObject range, int start, int end) {
        JSONObject properties = range.getJSONObject("properties") != null ? range.getJSONObject("properties") : new JSONObject();
        String kind = StrUtil.blankToDefault(properties.getString("yudaoKind"), properties.getString("kind"));
        CTSdtRun sdt = paragraph.getCTP().addNewSdt();
        // 1. 控件属性
        CTSdtPr sdtPr = sdt.addNewSdtPr();
        sdtPr.addNewAlias().setVal(StrUtil.blankToDefault(properties.getString("alias"),
                StrUtil.blankToDefault(properties.getString("tag"), "控件")));
        sdtPr.addNewTag().setVal(StrUtil.blankToDefault(properties.getString("tag"), range.getString("rangeId")));
        STLock.Enum lock = STLock.Enum.forString(StrUtil.nullToEmpty(properties.getString("lock")));
        if (lock != null && lock != STLock.UNLOCKED) {
            sdtPr.addNewLock().setVal(lock);
        }
        String bindingPath = AjWordSnapshotFiller.sdtBindingPath(range);
        if (StrUtil.isNotBlank(bindingPath)) {
            CTDataBinding dataBinding = sdtPr.addNewDataBinding();
            dataBinding.setXpath(bindingPath);
            dataBinding.setStoreItemID("yudao-dataset-store");
        }
        if ("date".equals(kind)) {
            CTSdtDate date = sdtPr.addNewDate();
            JSONObject dateProperties = properties.getJSONObject("date");
            date.addNewDateFormat().setVal(StrUtil.blankToDefault(dateProperties != null ? dateProperties.getString("format") : null, "YYYY-MM-DD"));
            // 当前日期（w:fullDate）：Word 与 yudao-univer 读回时以它为准
            String fullDate = dateProperties != null ? StrUtil.trim(dateProperties.getString("fullDate")) : null;
            if (fullDate != null && ISO_DATE.matcher(fullDate).matches()) {
                try {
                    date.setFullDate(GregorianCalendar.from(LocalDate.parse(fullDate.substring(0, 10)).atStartOfDay(ZoneOffset.UTC)));
                } catch (DateTimeParseException ex) {
                    // 不是有效日期（如 2024-02-30）：省略 w:fullDate，只保留可见文字
                }
            }
        } else if ("dropDownList".equals(kind) || "comboBox".equals(kind)) {
            CTSdtDropDownList dropDown = sdtPr.addNewDropDownList();
            JSONArray items = properties.getJSONArray("listItems");
            for (int k = 0; items != null && k < items.size(); k++) {
                JSONObject item = items.getJSONObject(k);
                String value = StrUtil.nullToEmpty(item.getString("value"));
                CTSdtListItem listItem = dropDown.addNewListItem();
                listItem.setDisplayText(StrUtil.blankToDefault(item.getString("displayText"), value));
                listItem.setValue(value);
            }
        }
        // 2. 内容：按样式段分 run
        CTSdtContentRun content = sdt.addNewSdtContent();
        int i = start;
        while (i < end) {
            AjWordDocBody.Ch ch = body.chars.get(i);
            int j = i + 1;
            while (j < end && body.chars.get(j).run == ch.run && !isInlineSpecial(body.chars.get(j).c) && !isInlineSpecial(ch.c)) {
                j++;
            }
            XWPFRun run = new XWPFRun(content.addNewR(), paragraph);
            writeRunStyle(run, ch.run != null ? ch.run.getJSONObject("ts") : null);
            writeRunContent(run, body, i, j);
            i = j;
        }
    }

    private static JSONObject sdtStartingAt(AjWordDocBody body, int index) {
        List<JSONObject> starts = body.chars.get(index).rangeStarts;
        if (starts != null) {
            for (JSONObject range : starts) {
                if (range.getIntValue("rangeType", -1) == AjWordSnapshotFiller.RANGE_TYPE_SDT) {
                    return range;
                }
            }
        }
        return null;
    }

    /**
     * 区间在 [start, end) 里的结束位置（含）；不在本段内结束时返回 -1
     */
    private static int rangeEnd(AjWordDocBody body, JSONObject range, int start, int end) {
        for (int i = start; i < end; i++) {
            List<JSONObject> ends = body.chars.get(i).rangeEnds;
            if (ends != null) {
                for (JSONObject candidate : ends) {
                    if (candidate == range) {
                        return i;
                    }
                }
            }
        }
        return -1;
    }

    /**
     * 页码域（PAGE、NUMPAGES）写成 Word 域，区间里的文字为域的缓存结果，按样式段分 run（同普通文字），
     * 域标记（w:fldChar、w:instrText）的样式取区间第一个字符的：
     * 复合域（properties.field.sourceKind 为 complex，或 properties.fieldSimple 为 false）写成
     * w:fldChar begin + w:instrText + separate + 缓存结果 + end；其余写成 w:fldSimple。同 yudao-univer 的 exportDocxBytes
     */
    private void writePageField(XWPFParagraph paragraph, AjWordDocBody body, JSONObject range, int start, int end) {
        JSONObject properties = range.getJSONObject("properties");
        JSONObject field = properties.get("field") instanceof JSONObject ? properties.getJSONObject("field") : null;
        String instruction = " " + pageFieldInstruction(range) + " ";
        AjWordDocBody.Ch first = body.chars.get(start);
        JSONObject ts = first.run != null ? first.run.getJSONObject("ts") : null;
        boolean complex = (field != null && "complex".equals(field.getString("sourceKind")))
                || Boolean.FALSE.equals(properties.get("fieldSimple"));
        if (!complex) {
            CTSimpleField simpleField = paragraph.getCTP().addNewFldSimple();
            simpleField.setInstr(instruction);
            writeFieldResult(() -> new XWPFRun(simpleField.addNewR(), paragraph), body, start, end);
            return;
        }
        writeFieldChar(paragraph, ts, STFldCharType.BEGIN);
        XWPFRun instructionRun = paragraph.createRun();
        writeRunStyle(instructionRun, ts);
        CTText instructionText = instructionRun.getCTR().addNewInstrText();
        instructionText.setStringValue(instruction);
        instructionText.setSpace(SpaceAttribute.Space.PRESERVE);
        writeFieldChar(paragraph, ts, STFldCharType.SEPARATE);
        writeFieldResult(paragraph::createRun, body, start, end);
        writeFieldChar(paragraph, ts, STFldCharType.END);
    }

    /**
     * 域的缓存结果：样式段相同的连续字符写成一个 run，保留各段原样式
     */
    private void writeFieldResult(Supplier<XWPFRun> runCreator, AjWordDocBody body, int start, int end) {
        int i = start;
        while (i < end) {
            AjWordDocBody.Ch ch = body.chars.get(i);
            int j = i + 1;
            while (j < end && body.chars.get(j).run == ch.run) {
                j++;
            }
            XWPFRun run = runCreator.get();
            writeRunStyle(run, ch.run != null ? ch.run.getJSONObject("ts") : null);
            writeRunContent(run, body, i, j);
            i = j;
        }
    }

    /**
     * 写出域字符（begin、separate、end）：单独占一个 run，沿用域起点的文字样式
     */
    private void writeFieldChar(XWPFParagraph paragraph, JSONObject ts, STFldCharType.Enum type) {
        XWPFRun run = paragraph.createRun();
        writeRunStyle(run, ts);
        run.getCTR().addNewFldChar().setFldCharType(type);
    }

    /**
     * 从 index 开始的页码域在 [index, end) 里的结束位置（含）；不能写成 Word 域时返回 -1，按普通文字写出缓存的页码。
     * 能写成域的条件：在本段内结束，区间里没有超链接、内容控件的起点和制表符、分页符、图片，缓存结果有可见文字
     */
    private static int pageFieldEnd(AjWordDocBody body, String[] urls, int start, int index, int end) {
        JSONObject range = pageFieldStartingAt(body, index);
        int fieldEnd = range != null ? rangeEnd(body, range, index, end) : -1;
        if (fieldEnd < index) {
            return -1;
        }
        boolean visible = false;
        for (int i = index; i <= fieldEnd; i++) {
            char c = body.chars.get(i).c;
            if (urls[i - start] != null || sdtStartingAt(body, i) != null || c == TAB || c == PAGE_BREAK || c == CUSTOM_BLOCK) {
                return -1;
            }
            visible |= c >= ' ';
        }
        return visible ? fieldEnd : -1;
    }

    /**
     * 从 index 开始的页码域区间：customRanges 里 rangeType 为 5、properties.yudaoBlockKind 为 docField、指令为 PAGE 或 NUMPAGES；
     * 位置以区间自身的 startIndex、endIndex 为准（填数后会重定位），不取 properties.field 里的位置
     */
    private static JSONObject pageFieldStartingAt(AjWordDocBody body, int index) {
        List<JSONObject> starts = body.chars.get(index).rangeStarts;
        if (starts != null) {
            for (JSONObject range : starts) {
                if (pageFieldInstruction(range) != null) {
                    return range;
                }
            }
        }
        return null;
    }

    /**
     * 页码域写出的指令：PAGE 或 NUMPAGES，原指令带 \* MERGEFORMAT 时后接固定的 \* MERGEFORMAT（Word 重算后保留当前结果的格式）；
     * 不是页码域时返回 null。指令按 properties.fieldInstr、properties.field.instrText、properties.field.fieldType 的顺序
     * 取第一个非空的（同浏览器导出）
     */
    private static String pageFieldInstruction(JSONObject range) {
        if (!isDocField(range)) {
            return null;
        }
        JSONObject properties = range.getJSONObject("properties");
        JSONObject field = properties.get("field") instanceof JSONObject ? properties.getJSONObject("field") : null;
        String instruction = StrUtil.trim(properties.getString("fieldInstr"));
        if (StrUtil.isEmpty(instruction) && field != null) {
            instruction = StrUtil.blankToDefault(StrUtil.trim(field.getString("instrText")), StrUtil.trim(field.getString("fieldType")));
        }
        if (StrUtil.isEmpty(instruction)) {
            return null;
        }
        Matcher matcher = PAGE_FIELD_INSTRUCTION.matcher(instruction);
        if (!matcher.matches()) {
            return null;
        }
        String name = matcher.group(1).toUpperCase(Locale.ROOT);
        return matcher.group(2) != null ? name + " \\* MERGEFORMAT" : name;
    }

    private void writeParagraphStyle(XWPFParagraph paragraph, JSONObject definition) {
        JSONObject style = definition.getJSONObject("paragraphStyle") != null ? definition.getJSONObject("paragraphStyle") : new JSONObject();
        // 1. 标题样式、对齐
        String styleId = namedStyleId(style.getInteger("namedStyleType"));
        if (styleId != null) {
            paragraph.setStyle(styleId);
        }
        ParagraphAlignment alignment = alignment(style.getInteger("horizontalAlign"));
        if (alignment != null) {
            paragraph.setAlignment(alignment);
        }
        // 2. 段前段后、行距
        Double spaceAbove = points(style.getJSONObject("spaceAbove"));
        if (spaceAbove != null) {
            paragraph.setSpacingBefore(twips(spaceAbove));
        }
        Double spaceBelow = points(style.getJSONObject("spaceBelow"));
        if (spaceBelow != null) {
            paragraph.setSpacingAfter(twips(spaceBelow));
        }
        Double lineSpacing = style.getDouble("lineSpacing");
        if (lineSpacing != null && lineSpacing > 0) {
            int rule = style.getIntValue("spacingRule");
            paragraph.setSpacingBetween(lineSpacing, rule == 2 ? LineSpacingRule.EXACT : rule == 1 ? LineSpacingRule.AT_LEAST : LineSpacingRule.AUTO);
        }
        // 3. 缩进
        Double indentStart = points(style.getJSONObject("indentStart"));
        if (indentStart != null) {
            paragraph.setIndentationLeft(twips(indentStart));
        }
        Double indentEnd = points(style.getJSONObject("indentEnd"));
        if (indentEnd != null) {
            paragraph.setIndentationRight(twips(indentEnd));
        }
        Double firstLine = points(style.getJSONObject("indentFirstLine"));
        if (firstLine != null && firstLine > 0) {
            paragraph.setIndentationFirstLine(twips(firstLine));
        }
        Double hanging = points(style.getJSONObject("hanging"));
        if (hanging != null && hanging > 0) {
            paragraph.setIndentationHanging(twips(hanging));
        }
        // 4. 分页
        if (style.getIntValue("pageBreakBefore") == 1) {
            paragraph.setPageBreak(true);
        }
        if (style.getIntValue("keepNext") == 1) {
            paragraph.setKeepNext(true);
        }
        // 5. 列表
        JSONObject bullet = definition.getJSONObject("bullet");
        if (bullet != null && StrUtil.isNotEmpty(bullet.getString("listId"))) {
            paragraph.setNumID(numId(bullet.getString("listId"), StrUtil.nullToEmpty(bullet.getString("listType"))));
            paragraph.setNumILvl(BigInteger.valueOf(Math.max(0, Math.min(8, bullet.getIntValue("nestingLevel")))));
        }
    }

    private void writeRunStyle(XWPFRun run, JSONObject ts) {
        if (ts == null) {
            return;
        }
        // 1. 字体：西文、中文分开写
        String fontFamily = ts.getString("ff");
        String eastAsiaFont = StrUtil.blankToDefault(ts.getString("eastAsiaFontFamily"), fontFamily);
        if (StrUtil.isNotBlank(fontFamily)) {
            run.setFontFamily(fontFamily, XWPFRun.FontCharRange.ascii);
            run.setFontFamily(fontFamily, XWPFRun.FontCharRange.hAnsi);
            run.setFontFamily(fontFamily, XWPFRun.FontCharRange.cs);
        }
        if (StrUtil.isNotBlank(eastAsiaFont)) {
            run.setFontFamily(eastAsiaFont, XWPFRun.FontCharRange.eastAsia);
        }
        // 2. 字号、粗斜体、下划线、删除线、上下标
        Double fontSize = ts.getDouble("fs");
        if (fontSize != null && fontSize > 0) {
            run.setFontSize(fontSize);
        }
        if (ts.getIntValue("bl") == 1) {
            run.setBold(true);
        }
        if (ts.getIntValue("it") == 1) {
            run.setItalic(true);
        }
        if (decorated(ts, "ul")) {
            run.setUnderline(UnderlinePatterns.SINGLE);
        }
        if (decorated(ts, "st")) {
            run.setStrikeThrough(true);
        }
        int va = ts.getIntValue("va");
        if (va == 2 || va == 3) {
            run.setVerticalAlignment(va == 2 ? "subscript" : "superscript");
        }
        // 3. 颜色、底色
        String color = hexColor(ts.getJSONObject("cl"));
        if (color != null) {
            run.setColor(color);
        }
        String background = hexColor(ts.getJSONObject("bg"));
        if (background != null) {
            CTRPr rPr = run.getCTR().isSetRPr() ? run.getCTR().getRPr() : run.getCTR().addNewRPr();
            CTShd shd = rPr.addNewShd();
            shd.setVal(STShd.CLEAR);
            shd.setColor("auto");
            shd.setFill(background);
        }
    }

    /**
     * 写 run 的内容：文字、制表符、分页符、图片，按出现顺序；其他结构字符不写
     */
    private void writeRunContent(XWPFRun run, AjWordDocBody body, int start, int end) {
        StringBuilder text = new StringBuilder();
        for (int i = start; i < end; i++) {
            AjWordDocBody.Ch ch = body.chars.get(i);
            if (ch.c >= ' ') {
                text.append(ch.c);
                continue;
            }
            if (ch.c != TAB && ch.c != PAGE_BREAK && ch.c != CUSTOM_BLOCK) {
                continue;
            }
            // 先写之前的文字（w:t），再写制表符、分页符、图片，保持顺序
            flushText(run, text);
            if (ch.c == TAB) {
                run.addTab();
            } else if (ch.c == PAGE_BREAK && ch.softPageBreak) {
                // 排版记录的软分页（renderedPageBreaks）：写成 w:lastRenderedPageBreak，不是用户插入的分页符
                run.getCTR().addNewLastRenderedPageBreak();
            } else if (ch.c == PAGE_BREAK) {
                run.addBreak(BreakType.PAGE);
            } else {
                writePicture(run, ch.customBlock);
            }
        }
        flushText(run, text);
    }

    private static void flushText(XWPFRun run, StringBuilder text) {
        if (text.length() == 0) {
            return;
        }
        run.setText(text.toString(), run.getCTR().sizeOfTArray());
        text.setLength(0);
    }

    private void writeTable(XWPFTable table, AjWordDocBody body, int tableStart, int tableEnd) {
        JSONObject definition = tableSource.getJSONObject(body.chars.get(tableStart).tableId);
        definition = definition != null ? definition : new JSONObject();
        List<int[]> rows = body.rows(tableStart);
        JSONArray rowDefinitions = definition.getJSONArray("tableRows") != null ? definition.getJSONArray("tableRows") : new JSONArray();
        // 1. 列宽：取 tableColumns，没有时按行里最多的单元格数平分 460 磅（同 yudao-univer）
        int columnCount = 0;
        for (int[] row : rows) {
            columnCount = Math.max(columnCount, body.cells(row[0]).size());
        }
        List<JSONObject> columns = objects(definition, "tableColumns");
        columnCount = Math.max(Math.max(1, columnCount), columns.size());
        int[] columnTwips = new int[columnCount];
        for (int c = 0; c < columnCount; c++) {
            Double width = c < columns.size() ? points(columns.get(c).getJSONObject("size") != null
                    ? columns.get(c).getJSONObject("size").getJSONObject("width") : null) : null;
            columnTwips[c] = Math.max(1, twips(width != null ? width : 460.0 / columnCount));
        }
        // 2. 表格属性：总宽、固定布局、对齐、默认边框
        CTTblPr tblPr = table.getCTTbl().getTblPr() != null ? table.getCTTbl().getTblPr() : table.getCTTbl().addNewTblPr();
        CTTblWidth tblWidth = tblPr.isSetTblW() ? tblPr.getTblW() : tblPr.addNewTblW();
        tblWidth.setType(STTblWidth.DXA);
        tblWidth.setW(BigInteger.valueOf(Arrays.stream(columnTwips).asLongStream().sum()));
        (tblPr.isSetTblLayout() ? tblPr.getTblLayout() : tblPr.addNewTblLayout()).setType(STTblLayoutType.FIXED);
        Integer align = definition.getInteger("align");
        if (align != null && align > 0) {
            (tblPr.isSetJc() ? tblPr.getJc() : tblPr.addNewJc()).setVal(align == 1 ? STJcTable.CENTER : STJcTable.END);
        }
        writeTableBorders(tblPr, definition);
        CTTblGrid grid = table.getCTTbl().getTblGrid() != null ? table.getCTTbl().getTblGrid() : table.getCTTbl().addNewTblGrid();
        while (grid.sizeOfGridColArray() > 0) {
            grid.removeGridCol(0);
        }
        for (int width : columnTwips) {
            grid.addNewGridCol().setW(BigInteger.valueOf(width));
        }
        // 3. 逐行写
        for (int r = 0; r < rows.size(); r++) {
            JSONObject rowDefinition = r < rowDefinitions.size() ? rowDefinitions.getJSONObject(r) : new JSONObject();
            writeRow(table.insertNewTableRow(r), body, rows.get(r)[0], rowDefinitions, r, rowDefinition, columnTwips);
        }
        if (rows.isEmpty()) { // 空表格 Word 打不开：补一个空单元格
            table.insertNewTableRow(0).createCell();
        }
    }

    private void writeRow(XWPFTableRow row, AjWordDocBody body, int rowStart, JSONArray rowDefinitions, int rowIndex,
                          JSONObject rowDefinition, int[] columnTwips) {
        // 1. 行属性：行高、跨页重复表头、不跨页
        JSONObject height = rowDefinition.getJSONObject("trHeight");
        Double heightPoints = height != null ? points(height.getJSONObject("val")) : null;
        if (heightPoints != null && heightPoints > 0) {
            row.setHeight(twips(heightPoints));
            row.setHeightRule(height.getIntValue("hRule") == 2 ? TableRowHeightRule.EXACT : TableRowHeightRule.AT_LEAST);
        }
        if (rowDefinition.getIntValue("repeatHeaderRow") == 1) {
            row.setRepeatHeader(true);
        }
        if (rowDefinition.getIntValue("cantSplit") == 1) {
            row.setCantSplitRow(true);
        }
        // 2. 单元格：被左边合并覆盖的不写；被上面合并覆盖的写成 vMerge 续格
        List<int[]> cells = body.cells(rowStart);
        List<JSONObject> cellDefinitions = objects(rowDefinition, "tableCells");
        for (int c = 0; c < cells.size(); c++) {
            JSONObject cellDefinition = c < cellDefinitions.size() ? cellDefinitions.get(c) : new JSONObject();
            int columnSpan = cellDefinition.getInteger("columnSpan") != null ? cellDefinition.getIntValue("columnSpan") : 1;
            int rowSpan = cellDefinition.getInteger("rowSpan") != null ? cellDefinition.getIntValue("rowSpan") : 1;
            if (columnSpan == 0) {
                continue;
            }
            if (rowSpan == 0) { // 续格的跨列数同合并区域
                columnSpan = Math.max(1, masterColumnSpan(rowDefinitions, rowIndex, c));
            }
            XWPFTableCell cell = row.createCell();
            writeCellProperties(cell, cellDefinition, c, columnSpan, rowSpan, columnTwips);
            if (rowSpan != 0) {
                List<XWPFParagraph> reusable = new ArrayList<>(cell.getParagraphs());
                writeBlocks(container(cell::addParagraph, () -> {
                    XWPFTable nested = new XWPFTable(cell.getCTTc().addNewTbl(), cell, false);
                    cell.insertTable(cell.getTables().size(), nested);
                    return nested;
                }, reusable), body, cells.get(c)[0] + 1, cells.get(c)[1]);
            }
            // 单元格的最后必须是段落
            List<IBodyElement> elements = cell.getBodyElements();
            if (elements.isEmpty() || elements.get(elements.size() - 1).getElementType() != BodyElementType.PARAGRAPH) {
                cell.addParagraph();
            }
        }
    }

    private void writeCellProperties(XWPFTableCell cell, JSONObject definition, int column, int columnSpan, int rowSpan,
                                     int[] columnTwips) {
        CTTcPr tcPr = cell.getCTTc().isSetTcPr() ? cell.getCTTc().getTcPr() : cell.getCTTc().addNewTcPr();
        // 1. 宽度、合并
        long width = 0;
        for (int k = column; k < Math.min(columnTwips.length, column + columnSpan); k++) {
            width += columnTwips[k];
        }
        CTTblWidth tcWidth = tcPr.addNewTcW();
        tcWidth.setType(STTblWidth.DXA);
        tcWidth.setW(BigInteger.valueOf(Math.max(1, width)));
        if (columnSpan > 1) {
            tcPr.addNewGridSpan().setVal(BigInteger.valueOf(columnSpan));
        }
        if (rowSpan > 1 || rowSpan == 0) {
            tcPr.addNewVMerge().setVal(rowSpan > 1 ? STMerge.RESTART : STMerge.CONTINUE);
        }
        // 2. 背景、垂直对齐
        String background = hexColor(definition.getJSONObject("backgroundColor"));
        if (background != null) {
            cell.setColor(background);
        }
        int vAlign = definition.getIntValue("vAlign");
        if (vAlign >= 2 && vAlign <= 4) {
            cell.setVerticalAlignment(vAlign == 2 ? XWPFTableCell.XWPFVertAlign.TOP
                    : vAlign == 3 ? XWPFTableCell.XWPFVertAlign.CENTER : XWPFTableCell.XWPFVertAlign.BOTTOM);
        }
        // 3. 边框
        if (definition.containsKey("borderTop") || definition.containsKey("borderBottom")
                || definition.containsKey("borderLeft") || definition.containsKey("borderRight")) {
            // 只写声明了的方向，其余沿用表格默认边框
            CTTcBorders borders = tcPr.addNewTcBorders();
            if (definition.containsKey("borderTop")) {
                writeBorder(borders.addNewTop(), definition.getJSONObject("borderTop"));
            }
            if (definition.containsKey("borderLeft")) {
                writeBorder(borders.addNewLeft(), definition.getJSONObject("borderLeft"));
            }
            if (definition.containsKey("borderBottom")) {
                writeBorder(borders.addNewBottom(), definition.getJSONObject("borderBottom"));
            }
            if (definition.containsKey("borderRight")) {
                writeBorder(borders.addNewRight(), definition.getJSONObject("borderRight"));
            }
        }
        // 4. 内边距
        JSONObject margin = definition.getJSONObject("margin");
        if (margin != null) {
            CTTcMar tcMar = tcPr.addNewTcMar();
            writeMargin(tcMar.addNewTop(), margin.getJSONObject("top"));
            writeMargin(tcMar.addNewBottom(), margin.getJSONObject("bottom"));
            writeMargin(tcMar.addNewLeft(), margin.getJSONObject("start"));
            writeMargin(tcMar.addNewRight(), margin.getJSONObject("end"));
        }
    }

    /**
     * 表格默认边框：有 borderDefaults 时按它写，没有时写细线网格（同 yudao-univer 的 exportDocxBytes）；单元格声明的边框覆盖它。
     * 每边只写一项：先去掉 POI 建表时自带的黑色网格
     */
    private static void writeTableBorders(CTTblPr tblPr, JSONObject definition) {
        JSONObject defaults = definition.getJSONObject("borderDefaults");
        if (tblPr.isSetTblBorders()) {
            tblPr.unsetTblBorders();
        }
        CTTblBorders borders = tblPr.addNewTblBorders();
        JSONObject fallback = defaults != null ? null : new JSONObject().fluentPut("color", new JSONObject().fluentPut("rgb", "#" + DEFAULT_BORDER_COLOR))
                .fluentPut("width", new JSONObject().fluentPut("v", 0.5));
        writeBorder(borders.addNewTop(), defaults != null ? defaults.getJSONObject("top") : fallback);
        writeBorder(borders.addNewLeft(), defaults != null ? defaults.getJSONObject("left") : fallback);
        writeBorder(borders.addNewBottom(), defaults != null ? defaults.getJSONObject("bottom") : fallback);
        writeBorder(borders.addNewRight(), defaults != null ? defaults.getJSONObject("right") : fallback);
        writeBorder(borders.addNewInsideH(), defaults != null ? defaults.getJSONObject("insideHorizontal") : fallback);
        writeBorder(borders.addNewInsideV(), defaults != null ? defaults.getJSONObject("insideVertical") : fallback);
    }

    /**
     * 边框：ITableCellBorder 的颜色、宽度（磅，w:sz 为八分之一磅）、线型（1 实线、2 点线、3 虚线）；为 null 时无边框
     */
    private static void writeBorder(CTBorder border, JSONObject definition) {
        if (definition == null) {
            border.setVal(STBorder.NIL);
            return;
        }
        Double width = points(definition.getJSONObject("width"));
        if (width != null && width <= 0) {
            border.setVal(STBorder.NIL);
            return;
        }
        int dash = definition.getIntValue("dashStyle");
        border.setVal(dash == 2 ? STBorder.DOTTED : dash == 3 ? STBorder.DASHED : STBorder.SINGLE);
        border.setSz(BigInteger.valueOf(Math.max(2, Math.round((width != null ? width : 0.5) * 8))));
        border.setSpace(BigInteger.ZERO);
        String color = hexColor(definition.getJSONObject("color"));
        border.setColor(color != null ? color : "auto");
    }

    private static void writeMargin(CTTblWidth width, JSONObject value) {
        Double points = points(value);
        width.setType(STTblWidth.DXA);
        width.setW(BigInteger.valueOf(points != null ? Math.max(0, twips(points)) : 0));
    }

    /**
     * 续格所在合并区域的跨列数：往上找同一列 rowSpan 大于 1 的起始格
     */
    private static int masterColumnSpan(JSONArray rowDefinitions, int rowIndex, int column) {
        for (int r = rowIndex - 1; r >= 0; r--) {
            List<JSONObject> cells = objects(rowDefinitions.getJSONObject(r), "tableCells");
            if (column < cells.size() && cells.get(column).getIntValue("rowSpan") > 1) {
                Integer span = cells.get(column).getInteger("columnSpan");
                return span != null ? span : 1;
            }
        }
        return 1;
    }

    // ========== 图片 ==========

    private void writePicture(XWPFRun run, JSONObject block) {
        // 1. 图片内容：data URI 直接解码，地址经 imageLoader 读取
        JSONObject drawing = block != null ? drawings.getJSONObject(block.getString("blockId")) : null;
        String source = drawing != null ? StrUtil.blankToDefault(drawing.getString("source"), drawing.getString("imageSource")) : null;
        if (StrUtil.isBlank(source)) {
            return;
        }
        byte[] content;
        PictureType type;
        Matcher matcher = DATA_URI.matcher(source.trim());
        if (matcher.matches()) {
            type = pictureType(matcher.group(1));
            content = type != null ? decodedImages.computeIfAbsent(source, key -> Base64.decode(matcher.group(2).replaceAll("\\s", ""))) : null;
        } else {
            // 同一地址（如明细行里重复的图片）在本次导出内只读一次
            if (!loadedImages.containsKey(source)) {
                loadedImages.put(source, imageLoader != null ? imageLoader.apply(source) : null);
            }
            content = loadedImages.get(source);
            type = content != null ? detectPictureType(content) : null;
        }
        if (content == null || type == null) {
            return;
        }
        // 2. 大小：docTransform.size，单位磅
        JSONObject size = drawing.getJSONObject("docTransform") != null ? drawing.getJSONObject("docTransform").getJSONObject("size") : null;
        double width = size != null && size.getDouble("width") != null ? size.getDouble("width") : DEFAULT_IMAGE_WIDTH;
        double height = size != null && size.getDouble("height") != null ? size.getDouble("height") : DEFAULT_IMAGE_HEIGHT;
        try {
            XWPFPicture picture = run.addPicture(new ByteArrayInputStream(content), type, "image" + (pictureSequence + 1),
                    Units.toEMU(Math.max(1, width)), Units.toEMU(Math.max(1, height)));
            CTInline inline = run.getCTR().getDrawingArray(run.getCTR().sizeOfDrawingArray() - 1).getInlineArray(0);
            inline.getDocPr().setId(++pictureSequence); // 文档内唯一
            if (picture.getCTPicture().getNvPicPr() != null) {
                picture.getCTPicture().getNvPicPr().getCNvPr().setId(pictureSequence);
            }
        } catch (InvalidFormatException | IOException ex) {
            throw new IllegalStateException("写入图片失败：" + ex.getMessage(), ex);
        }
    }

    private static PictureType pictureType(String subtype) {
        switch (subtype.toLowerCase(Locale.ROOT)) {
            case "png":
                return PictureType.PNG;
            case "jpg":
            case "jpeg":
                return PictureType.JPEG;
            case "gif":
                return PictureType.GIF;
            case "bmp":
                return PictureType.BMP;
            default:
                return null;
        }
    }

    /**
     * 按文件头识别地址图片的格式
     */
    private static PictureType detectPictureType(byte[] content) {
        if (content.length >= 8 && (content[0] & 0xFF) == 0x89 && content[1] == 'P' && content[2] == 'N' && content[3] == 'G') {
            return PictureType.PNG;
        }
        if (content.length >= 3 && (content[0] & 0xFF) == 0xFF && (content[1] & 0xFF) == 0xD8) {
            return PictureType.JPEG;
        }
        if (content.length >= 4 && content[0] == 'G' && content[1] == 'I' && content[2] == 'F') {
            return PictureType.GIF;
        }
        if (content.length >= 2 && content[0] == 'B' && content[1] == 'M') {
            return PictureType.BMP;
        }
        return null;
    }

    // ========== 页眉页脚、页面 ==========

    /**
     * @param idKey documentStyle 里的页眉、页脚编号；默认页眉页脚没有编号时取第一个（同浏览器导出）
     */
    private void writeHeaderFooter(JSONObject documentStyle, String idKey, String storiesKey, HeaderFooterType type, boolean header) {
        JSONObject stories = snapshot.getJSONObject(storiesKey);
        if (stories == null || stories.isEmpty()) {
            return;
        }
        String id = documentStyle.getString(idKey);
        Object story = id != null ? stories.get(id) : type == HeaderFooterType.DEFAULT ? stories.values().iterator().next() : null;
        if (!(story instanceof JSONObject) || !(((JSONObject) story).get("body") instanceof JSONObject)) {
            return;
        }
        XWPFHeaderFooter target = header ? document.createHeader(type) : document.createFooter(type);
        AjWordDocBody body = AjWordDocBody.parse(((JSONObject) story).getJSONObject("body"));
        writeBlocks(container(target::createParagraph, () -> {
            XWPFTable table = target.createTable(1, 1);
            table.removeRow(0);
            return table;
        }, new ArrayList<>(target.getParagraphs())), body, 0, body.length());
        if (target.getParagraphs().isEmpty()) {
            target.createParagraph();
        }
    }

    private void writeSection(JSONObject documentStyle) {
        CTBody ctBody = document.getDocument().getBody();
        CTSectPr sectPr = ctBody.isSetSectPr() ? ctBody.getSectPr() : ctBody.addNewSectPr();
        // 1. 纸张、方向：pageOrient 为 1 或宽大于高时横向
        JSONObject pageSize = documentStyle.getJSONObject("pageSize");
        double width = pageSize != null && pageSize.getDouble("width") != null ? pageSize.getDouble("width") : DEFAULT_PAGE_WIDTH;
        double height = pageSize != null && pageSize.getDouble("height") != null ? pageSize.getDouble("height") : DEFAULT_PAGE_HEIGHT;
        boolean landscape = documentStyle.getIntValue("pageOrient") == 1 || width > height;
        CTPageSz pgSz = sectPr.isSetPgSz() ? sectPr.getPgSz() : sectPr.addNewPgSz();
        pgSz.setW(BigInteger.valueOf(twips(landscape ? Math.max(width, height) : Math.min(width, height))));
        pgSz.setH(BigInteger.valueOf(twips(landscape ? Math.min(width, height) : Math.max(width, height))));
        if (landscape) {
            pgSz.setOrient(STPageOrientation.LANDSCAPE);
        }
        // 2. 页边距、页眉页脚距离
        CTPageMar pgMar = sectPr.isSetPgMar() ? sectPr.getPgMar() : sectPr.addNewPgMar();
        pgMar.setTop(BigInteger.valueOf(twips(number(documentStyle, "marginTop", DEFAULT_MARGIN_TOP))));
        pgMar.setBottom(BigInteger.valueOf(twips(number(documentStyle, "marginBottom", DEFAULT_MARGIN_BOTTOM))));
        pgMar.setLeft(BigInteger.valueOf(twips(number(documentStyle, "marginLeft", DEFAULT_MARGIN_LEFT))));
        pgMar.setRight(BigInteger.valueOf(twips(number(documentStyle, "marginRight", DEFAULT_MARGIN_RIGHT))));
        pgMar.setHeader(BigInteger.valueOf(twips(number(documentStyle, "marginHeader", DEFAULT_MARGIN_HEADER))));
        pgMar.setFooter(BigInteger.valueOf(twips(number(documentStyle, "marginFooter", DEFAULT_MARGIN_HEADER))));
        // 3. 首页不同
        if (documentStyle.getIntValue("useFirstPageHeaderFooter") == 1 && !sectPr.isSetTitlePg()) {
            sectPr.addNewTitlePg();
        }
    }

    // ========== 列表 ==========

    /**
     * listId 对应的编号：每个 listId 单独编号（各自从 1 开始）；BULLET_LIST 系为项目符号，其余为多级编号
     */
    private BigInteger numId(String listId, String listType) {
        BigInteger numId = numIds.get(listId);
        if (numId != null) {
            return numId;
        }
        XWPFNumbering numbering = document.getNumbering() != null ? document.getNumbering() : document.createNumbering();
        boolean bullet = listType.startsWith("BULLET") || listType.startsWith("CHECK");
        if (bullet && bulletAbstractNumId == null) {
            bulletAbstractNumId = numbering.addAbstractNum(new XWPFAbstractNum(buildAbstractNum(true), numbering));
        } else if (!bullet && orderAbstractNumId == null) {
            orderAbstractNumId = numbering.addAbstractNum(new XWPFAbstractNum(buildAbstractNum(false), numbering));
        }
        numId = numbering.addNum(bullet ? bulletAbstractNumId : orderAbstractNumId);
        numIds.put(listId, numId);
        return numId;
    }

    /**
     * 九级列表：项目符号 ●○■ 循环，编号 1. a. i. 循环，同 Univer 的 BULLET_LIST、ORDER_LIST 预设
     */
    private static CTAbstractNum buildAbstractNum(boolean bullet) {
        String[] bullets = {"●", "○", "■"};
        STNumberFormat.Enum[] formats = {STNumberFormat.DECIMAL, STNumberFormat.LOWER_LETTER, STNumberFormat.LOWER_ROMAN};
        CTAbstractNum abstractNum = CTAbstractNum.Factory.newInstance();
        abstractNum.setAbstractNumId(BigInteger.ZERO); // addAbstractNum 重新分配
        for (int level = 0; level < 9; level++) {
            CTLvl lvl = abstractNum.addNewLvl();
            lvl.setIlvl(BigInteger.valueOf(level));
            lvl.addNewStart().setVal(BigInteger.ONE);
            lvl.addNewNumFmt().setVal(bullet ? STNumberFormat.BULLET : formats[level % 3]);
            lvl.addNewLvlText().setVal(bullet ? bullets[level % 3] : "%" + (level + 1) + ".");
            lvl.addNewLvlJc().setVal(STJc.LEFT);
            CTInd ind = lvl.addNewPPr().addNewInd();
            ind.setLeft(BigInteger.valueOf(420L * (level + 1)));
            ind.setHanging(BigInteger.valueOf(420));
        }
        return abstractNum;
    }

    // ========== 工具 ==========

    /**
     * [start, end) 里有没有可见内容：文字、制表符、分页符、图片块（只有段落结束符等结构字符时为 false）
     */
    private static boolean hasContent(AjWordDocBody body, int start, int end) {
        for (int i = start; i < end; i++) {
            char c = body.chars.get(i).c;
            if (c >= ' ' || c == TAB || c == PAGE_BREAK || c == CUSTOM_BLOCK) {
                return true;
            }
        }
        return false;
    }

    private static boolean isInlineSpecial(char c) {
        return c == CUSTOM_BLOCK;
    }

    /**
     * 从表格开始符起找配对的表格结束符（嵌套表格按层数配对），找不到时取 end - 1
     */
    private static int findTableEnd(AjWordDocBody body, int tableStart, int end) {
        int depth = 0;
        for (int i = tableStart; i < end; i++) {
            char c = body.chars.get(i).c;
            if (c == TABLE_START) {
                depth++;
            } else if (c == TABLE_END && --depth == 0) {
                return i;
            }
        }
        return end - 1;
    }

    /**
     * 段落里每个字符所在超链接的地址：customRanges 里 rangeType 为 0（HYPERLINK）、properties.url 为安全地址（见 AjWordDocBody#isSafeLink），
     * 嵌套时取最内层；一次扫描
     */
    private static String[] hyperlinks(AjWordDocBody body, int start, int end) {
        String[] urls = new String[Math.max(0, end - start)];
        Deque<JSONObject> open = new ArrayDeque<>();
        for (int i = start; i < end; i++) {
            AjWordDocBody.Ch ch = body.chars.get(i);
            if (ch.rangeStarts != null) {
                for (JSONObject range : ch.rangeStarts) {
                    if (range.getIntValue("rangeType", -1) == 0) {
                        open.push(range);
                    }
                }
            }
            for (JSONObject range : open) {
                JSONObject properties = range.getJSONObject("properties");
                String url = properties != null ? StrUtil.trim(properties.getString("url")) : null;
                if (AjWordDocBody.isSafeLink(url)) {
                    urls[i - start] = url;
                    break;
                }
            }
            if (ch.rangeEnds != null && !open.isEmpty()) {
                for (JSONObject range : ch.rangeEnds) {
                    open.removeIf(item -> item == range);
                }
            }
        }
        return urls;
    }

    /**
     * 文字样式里的下划线、删除线等装饰（key 对应的对象 s 为 1）是否开启
     */
    private static boolean decorated(JSONObject ts, String key) {
        JSONObject decoration = ts.getJSONObject(key);
        return decoration != null && decoration.getIntValue("s") == 1;
    }

    private static ParagraphAlignment alignment(Integer horizontalAlign) {
        if (horizontalAlign == null) {
            return null;
        }
        switch (horizontalAlign) {
            case 1:
                return ParagraphAlignment.LEFT;
            case 2:
                return ParagraphAlignment.CENTER;
            case 3:
                return ParagraphAlignment.RIGHT;
            case 4:
            case 5:
                return ParagraphAlignment.BOTH;
            case 6:
                return ParagraphAlignment.DISTRIBUTE;
            default:
                return null;
        }
    }

    /**
     * IColorStyle 的 rgb 转成 docx 的 RRGGBB：支持 #RRGGBB、#RGB、rgb(r, g, b)
     */
    static String hexColor(JSONObject color) {
        String rgb = color != null ? StrUtil.trim(color.getString("rgb")) : null;
        if (StrUtil.isEmpty(rgb)) {
            return null;
        }
        Matcher matcher = RGB.matcher(rgb);
        if (matcher.matches()) {
            return String.format("%02X%02X%02X", Math.min(255, Integer.parseInt(matcher.group(1))),
                    Math.min(255, Integer.parseInt(matcher.group(2))), Math.min(255, Integer.parseInt(matcher.group(3))));
        }
        String hex = rgb.startsWith("#") ? rgb.substring(1) : rgb;
        if (hex.matches("[0-9a-fA-F]{6}")) {
            return hex.toUpperCase(Locale.ROOT);
        }
        if (hex.matches("[0-9a-fA-F]{3}")) {
            StringBuilder sb = new StringBuilder();
            for (char c : hex.toCharArray()) {
                sb.append(c).append(c);
            }
            return sb.toString().toUpperCase(Locale.ROOT);
        }
        return null;
    }

    /**
     * INumberUnit 换算成磅：u 为 3（像素）时乘 0.75，为 2（字符）时按 11 磅一个字，其余按磅
     */
    static Double points(JSONObject unit) {
        if (unit == null || unit.getDouble("v") == null) {
            return null;
        }
        double v = unit.getDouble("v");
        int u = unit.getIntValue("u");
        return u == 3 ? v * 0.75 : u == 2 ? v * 11 : v;
    }

    static int twips(double points) {
        return (int) Math.round(points * 20);
    }

    private static double number(JSONObject object, String key, double defaultValue) {
        Double value = object.getDouble(key);
        return value != null ? value : defaultValue;
    }

}
