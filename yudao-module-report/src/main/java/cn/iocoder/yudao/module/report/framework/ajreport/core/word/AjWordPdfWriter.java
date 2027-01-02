package cn.iocoder.yudao.module.report.framework.ajreport.core.word;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfFont;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfFontLoader;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFontDescriptor;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.apache.pdfbox.util.Matrix;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordDocBody.*;

/**
 * 用 PDFBox 把 Univer 文档快照（IDocumentData，{@link AjWordSnapshotFiller} 填好数据的预览快照）排版成 PDF，供打印
 *
 * 芋道新增（D09 打印载体）：与 docx 导出用同一份快照，字体由服务端控制（{@link AjPdfFontLoader}，同 Excel 导出 PDF），
 * 打印结果不依赖浏览器字体。只做打印载体，不做套打设计。支持项同计划「DOCX 往返」对照表的「支持」行：
 * 1. 段落：对齐（左、中、右、两端）、段前段后、行距（倍数、最小值、固定值）、左右缩进、首行缩进、悬挂、段前分页；
 *    标题样式（namedStyleType）的字号、粗体、颜色同 {@link AjWordDocxWriter}；列表的项目符号 ●○■、编号 1. a. i.（每个 listId 单独计数）
 * 2. 文字：字号、粗体（描边模拟）、斜体（倾斜模拟）、下划线、删除线、颜色、底色、上下标；制表符按 36 磅的默认制表位；
 *    中文按字、西文按词换行；文字是真实文本（可选中、可搜索）
 * 3. 分页：按页面可用高度自动分页；硬分页符另起一页（分页符前面没有内容时不留空行，连续的分页符之间留空白页）；
 *    排版记录的软分页（renderedPageBreaks）不分页，由本类重新分页
 * 4. 表格：列宽（tableColumns，超出可用宽度时等比缩小）、对齐、行高（最小值、固定值）、跨列、跨行、背景、垂直对齐、四边边框、内边距；
 *    没有边框设置的表格画 0.5 磅细线网格（同 docx 导出）；相邻两格共用的边只画一次，单元格声明的边框优先于表格默认，
 *    两边都声明时取宽的。按行分页，跨行合并的几行尽量放在同一页，放不下一页时按行拆开；单行放不下一页时切成几段续到下一页，
 *    尽量切在单元格里的两行文字之间；跨页时重复表头行（repeatHeaderRow，从第一行起连续的几行）；单元格里的多个段落、嵌套表格
 * 5. 图片：customBlocks 对应 drawings 的图片，按行内图片排版，大小取 docTransform.size，超出所在行的可用宽度、
 *    正文可用高度（扣除页眉页脚）时等比缩小；来源为 data URI 时直接解码，为地址时经 imageLoader 读取，读不到或格式不支持时不画
 * 6. 页面：documentStyle 的纸张、方向、页边距、页眉页脚距离；默认、首页、偶数页的页眉页脚；页眉页脚过高时正文顺延
 *
 * 限制（不承诺）：
 * 1. 只用一种中文字体（AjPdfFontLoader 加载的），不区分宋体、黑体等字体名；粗体、斜体为模拟；字体里没有的字符用 ? 代替
 * 2. 页码等域没有（快照里只有当前文字）；超链接画成文字，不可点击；与下段同页、段中不分页不处理
 * 3. 表格行切开续页时，跨在切口上的嵌套表格、图片会被切成两半分在两页；行高为固定值、最小值且超过正文可用高度时按可用高度算，
 *    跨行合并的几行都是固定行高时放不下的内容被裁掉；表头行超过半页时不重复；表头行里的跨行合并跨出表头时，只重复合并之前的
 *    表头行（都跨出时不重复）；正文里比一页还高的单行（如很大的固定行距）超出页面；固定行距的行里，图片缩小到行高之内
 * 4. 分页位置与浏览器预览、Word 不一定相同（三处字体、排版各不相同），打印以本 PDF 为准
 * 5. 多节、分栏、脚注尾注、批注修订、文本框、形状等不支持项同 docx 导出
 *
 * @author 芋道源码
 */
@Slf4j
public final class AjWordPdfWriter {

    /**
     * 默认纸张、页边距，单位磅：同 {@link AjWordDocxWriter}
     */
    private static final float DEFAULT_PAGE_WIDTH = 595.28f;
    /**
     * 默认的页面高度，单位：pt
     */
    private static final float DEFAULT_PAGE_HEIGHT = 841.89f;
    /**
     * 默认的上边距，单位：pt
     */
    private static final float DEFAULT_MARGIN_TOP = 56;
    /**
     * 默认的下边距，单位：pt
     */
    private static final float DEFAULT_MARGIN_BOTTOM = 56;
    /**
     * 默认的左边距，单位：pt
     */
    private static final float DEFAULT_MARGIN_LEFT = 64;
    /**
     * 默认的右边距，单位：pt
     */
    private static final float DEFAULT_MARGIN_RIGHT = 64;
    /**
     * 默认的页眉边距，单位：pt
     */
    private static final float DEFAULT_MARGIN_HEADER = 36;
    /**
     * 默认字号，单位磅：同 docx 导出的默认样式（22 半磅）
     */
    private static final float DEFAULT_FONT_SIZE = 11;
    /**
     * 默认制表位间距，单位磅（Word 默认 0.5 英寸）
     */
    private static final float TAB_STOP = 36;
    /**
     * 列表每级的缩进、悬挂，单位磅：同 docx 导出的 numbering（420 缇）
     */
    private static final float LIST_INDENT = 21;
    /**
     * 单元格没有设置内边距时的默认值，单位磅：左右同 Word 默认（0.08 英寸），上下留 1 磅
     */
    private static final float CELL_PADDING_HORIZONTAL = 5.4f;
    /**
     * 单元格的默认上下内边距，单位：pt
     */
    private static final float CELL_PADDING_VERTICAL = 1f;
    /**
     * 没有列宽时整表的宽度，单位磅：同 docx 导出
     */
    private static final float DEFAULT_TABLE_WIDTH = 460;
    /**
     * 图片没有大小时的默认值，单位磅：同 docx 导出
     */
    private static final float DEFAULT_IMAGE_WIDTH = 140;
    /**
     * 默认的图片高度，单位：pt
     */
    private static final float DEFAULT_IMAGE_HEIGHT = 90;
    /**
     * 没有边框设置的表格用的网格线：颜色 CBD5E1、0.5 磅，同 docx 导出
     */
    private static final Border DEFAULT_BORDER = new Border(new int[]{0xCB, 0xD5, 0xE1}, 0.5f, 1);

    /**
     * 标题样式：namedStyleType → 字号（磅）、粗体、颜色，同 {@link AjWordDocxWriter} 的 NAMED_STYLES
     */
    private static final Object[][] NAMED_STYLES = {
            {2, 26f, true, null},
            {3, 15f, false, "999999"},
            {4, 20f, true, null},
            {5, 18f, true, null},
            {6, 16f, true, null},
            {7, 14f, true, null},
            {8, 12f, true, null},
    };
    /**
     * 项目符号列表各级的符号，超过三级时循环使用
     */
    private static final String[] BULLETS = {"●", "○", "■"};
    /**
     * 不能放在行首的标点（避头）
     */
    private static final String NO_LINE_START = "，。、；：？！）」』】》〉〕〗’”…％,.;:?!)]}";

    /**
     * 图片的 data URI：group(1) 为图片格式（如 png），group(2) 为 base64 内容
     */
    private static final Pattern DATA_URI = Pattern.compile("^data:image/([a-zA-Z0-9+.-]+);base64,(.+)$", Pattern.DOTALL);

    private final JSONObject snapshot;
    private final Function<String, byte[]> imageLoader;
    private final PDDocument document;
    private final AjPdfFont font;
    private final JSONObject tableSource;
    private final JSONObject drawings;
    private final JSONObject documentStyle;
    /**
     * 字号为 1 时的上升、下降高度
     */
    private final float ascent;
    private final float descent;
    /**
     * 纸张、页边距
     */
    private float pageWidth;
    private float pageHeight;
    private float marginTop;
    private float marginBottom;
    private float marginLeft;
    private float marginRight;
    private float marginHeader;
    private float marginFooter;
    /**
     * 正文可用高度：各种页（首页、偶数页、其余）里扣除页眉页脚后最小的；图片、表格行高不超过它
     */
    private float bodyHeight;
    /**
     * 本次导出读过的图片：key 为图片地址或 data URI；读不到、格式不支持的 value 为 null
     */
    private final Map<String, PDImageXObject> images = new HashMap<>();
    /**
     * 列表编号：listId → 各级当前的序号
     */
    private final Map<String, int[]> listCounters = new HashMap<>();
    /**
     * 页眉页脚的版面：key 为 headers、footers 里的编号
     */
    private final Map<String, List<Box>> stories = new HashMap<>();

    private AjWordPdfWriter(JSONObject snapshot, Function<String, byte[]> imageLoader, PDDocument document, AjPdfFont font) {
        this.snapshot = snapshot;
        this.imageLoader = imageLoader;
        this.document = document;
        this.font = font;
        this.tableSource = snapshot.getJSONObject("tableSource") != null ? snapshot.getJSONObject("tableSource") : new JSONObject();
        this.drawings = snapshot.getJSONObject("drawings") != null ? snapshot.getJSONObject("drawings") : new JSONObject();
        this.documentStyle = snapshot.getJSONObject("documentStyle") != null ? snapshot.getJSONObject("documentStyle") : new JSONObject();
        PDFontDescriptor descriptor = font.getFont().getFontDescriptor();
        float fontAscent = descriptor != null ? descriptor.getAscent() / 1000 : 0;
        float fontDescent = descriptor != null ? -descriptor.getDescent() / 1000 : 0;
        this.ascent = fontAscent > 0.5f && fontAscent < 1.5f ? fontAscent : 0.88f;
        this.descent = fontDescent > 0 && fontDescent < 0.6f ? fontDescent : 0.12f;
    }

    /**
     * 排版成 PDF
     *
     * @param snapshot       文档快照
     * @param imageLoader    按地址读取图片内容，读不到时返回 null；可为 null（地址图片都不画）
     * @param configuredPath 配置的中文字体文件路径，可为空，见 {@link AjPdfFontLoader}
     * @param fontFinder     系统字体探测
     * @return PDF 文件内容
     */
    public static byte[] write(JSONObject snapshot, Function<String, byte[]> imageLoader, String configuredPath,
                               AjPdfSystemFontFinder fontFinder) throws IOException {
        try (PDDocument document = new PDDocument()) {
            // 1. 加载并子集嵌入中文字体；字体资源要在文档保存之后才关闭
            AjPdfFont font = AjPdfFontLoader.load(document, configuredPath, fontFinder);
            try {
                // 2. 排版、分页、绘制，再保存
                new AjWordPdfWriter(snapshot, imageLoader, document, font).render();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                document.save(out);
                return out.toByteArray();
            } finally {
                font.close();
            }
        }
    }

    /**
     * 排版并绘制：先定页面和正文可用高度，再把正文排成行、表格，最后分页、逐页画
     */
    private void render() throws IOException {
        // 1. 页面：纸张、方向、页边距
        readPage();
        float contentWidth = Math.max(1, pageWidth - marginLeft - marginRight);
        // 页眉页脚先排版（其中的图片按页边距之间的高度缩小），再算正文可用高度
        bodyHeight = Math.max(1, pageHeight - marginTop - marginBottom);
        float minHeight = Float.MAX_VALUE;
        for (int pageNumber = 1; pageNumber <= 3; pageNumber++) {
            minHeight = Math.min(minHeight, bodyTop(pageNumber) - bodyBottom(pageNumber));
        }
        bodyHeight = Math.max(1, minHeight);
        // 2. 正文排版成可分页的行、表格
        AjWordDocBody body = AjWordDocBody.parse(snapshot.getJSONObject("body"));
        List<Item> items = new ArrayList<>();
        visitBlocks(body, 0, body.length(), new BlockVisitor() {

            @Override
            public void paragraph(int start, int end, JSONObject definition) {
                ParagraphLayout layout = layoutParagraph(body, start, end, definition, contentWidth, true);
                if (layout.pageBreakBefore) {
                    items.add(new BreakItem(false));
                }
                for (int k = 0; k < layout.lines.size(); k++) {
                    Line line = layout.lines.get(k);
                    for (int b = 0; b < line.breaksBefore; b++) {
                        items.add(new BreakItem(true));
                    }
                    items.add(new LineItem(line, k == 0 ? layout.spaceAbove : 0, k == layout.lines.size() - 1 ? layout.spaceBelow : 0));
                    if (line.breakAfter) {
                        items.add(new BreakItem(true));
                    }
                }
            }

            @Override
            public void table(int tableStart, int tableEnd) {
                items.add(new TableItem(layoutTable(body, tableStart, contentWidth)));
            }

        });
        // 3. 分页，再逐页画页眉、页脚、正文
        List<List<Placed>> pages = paginate(items);
        for (int p = 0; p < pages.size(); p++) {
            drawPage(p + 1, pages.get(p), contentWidth);
        }
    }

    /**
     * 读取 documentStyle 的纸张、方向、页边距、页眉页脚距离，缺省值同 docx 导出
     */
    private void readPage() {
        JSONObject pageSize = documentStyle.getJSONObject("pageSize");
        float width = pageSize != null && pageSize.getFloat("width") != null && pageSize.getFloat("width") > 0
                ? pageSize.getFloat("width") : DEFAULT_PAGE_WIDTH;
        float height = pageSize != null && pageSize.getFloat("height") != null && pageSize.getFloat("height") > 0
                ? pageSize.getFloat("height") : DEFAULT_PAGE_HEIGHT;
        // pageOrient 为 1 或宽大于高时横向，同 docx 导出
        boolean landscape = documentStyle.getIntValue("pageOrient") == 1 || width > height;
        pageWidth = landscape ? Math.max(width, height) : Math.min(width, height);
        pageHeight = landscape ? Math.min(width, height) : Math.max(width, height);
        marginTop = number(documentStyle, "marginTop", DEFAULT_MARGIN_TOP);
        marginBottom = number(documentStyle, "marginBottom", DEFAULT_MARGIN_BOTTOM);
        marginLeft = number(documentStyle, "marginLeft", DEFAULT_MARGIN_LEFT);
        marginRight = number(documentStyle, "marginRight", DEFAULT_MARGIN_RIGHT);
        marginHeader = number(documentStyle, "marginHeader", DEFAULT_MARGIN_HEADER);
        marginFooter = number(documentStyle, "marginFooter", DEFAULT_MARGIN_HEADER);
    }

    // ========== 分页 ==========

    /**
     * 按页面可用高度把行、表格放到各页：放不下另起一页（页上已有内容时）；表格按行组放，跨页时先重复表头行
     */
    private List<List<Placed>> paginate(List<Item> items) {
        Paginator paginator = new Paginator();
        boolean pendingBreak = false;
        for (Item item : items) {
            // 1. 分页符：段前分页在页首时不再另起；分页符之后的内容另起一页，连续的硬分页符之间各留一页空白页
            if (item instanceof BreakItem) {
                boolean hard = ((BreakItem) item).hard;
                if (hard && pendingBreak) {
                    paginator.newPage();
                }
                if (hard || !paginator.empty()) {
                    pendingBreak = true;
                }
                continue;
            }
            if (pendingBreak) {
                paginator.newPage();
                pendingBreak = false;
            }
            // 2. 段落的一行
            if (item instanceof LineItem) {
                paginator.place((LineItem) item);
                continue;
            }
            // 3. 表格：按行组放，换页时重复表头
            placeTable(paginator, ((TableItem) item).table);
        }
        return paginator.pages;
    }

    /**
     * 放一个表格：行组（跨行合并的几行）放不下当前页时另起一页并重复表头；新页（含重复的表头）也放不下时按行拆开续页
     */
    private void placeTable(Paginator paginator, TableBox table) {
        for (int[] unit : table.units()) {
            float height = table.height(unit[0], unit[1]);
            if (paginator.overflow(height) && !paginator.empty()) {
                tablePage(paginator, table, unit[0]);
            }
            if (!paginator.overflow(height)) {
                paginator.place(new RowsBox(table, unit[0], unit[1]), table.offset);
                continue;
            }
            // 新页也放不下：能放几行放几行，其余续到下一页；新页上单行也放不下时切开
            boolean fresh = true;
            int row = unit[0];
            while (row <= unit[1]) {
                int end = row - 1;
                while (end < unit[1] && !paginator.overflow(table.height(row, end + 1))) {
                    end++;
                }
                if (end >= row) {
                    paginator.place(new RowsBox(table, row, end), table.offset);
                    row = end + 1;
                    fresh = false;
                } else if (!fresh) {
                    tablePage(paginator, table, row);
                    fresh = true;
                } else {
                    sliceRow(paginator, table, row);
                    row++;
                    fresh = false;
                }
            }
        }
    }

    /**
     * 表格续到新页：要放的行在表头之后时先重复表头；表头超过半页时不重复，避免续页只剩很小的空间
     */
    private void tablePage(Paginator paginator, TableBox table, int row) {
        paginator.newPage();
        if (table.headerRows > 0 && row >= table.headerRows
                && table.height(0, table.headerRows - 1) <= (paginator.y - paginator.bottom) / 2) {
            paginator.place(new RowsBox(table, 0, table.headerRows - 1), table.offset);
        }
    }

    /**
     * 比一页还高的一行：切成几段，每段放满当前页剩余的高度（尽量切在文字行之间），其余续到下一页
     */
    private void sliceRow(Paginator paginator, TableBox table, int row) {
        float total = table.rowHeights[row];
        float skip = 0;
        while (true) {
            float available = paginator.y - paginator.bottom;
            if (total - skip <= available + 0.01f) {
                paginator.place(new RowsBox(table, row, row, skip, total - skip), table.offset);
                return;
            }
            float slice = table.cut(row, skip, Math.max(1, available));
            paginator.place(new RowsBox(table, row, row, skip, slice), table.offset);
            skip += slice;
            tablePage(paginator, table, row);
        }
    }

    /**
     * 第几页正文区域的顶部、底部：页眉页脚超出页边距时，正文顺延（同 Word）
     */
    private float bodyTop(int pageNumber) {
        return pageHeight - Math.max(marginTop, marginHeader + height(story(pageNumber, true)));
    }

    private float bodyBottom(int pageNumber) {
        return Math.max(marginBottom, marginFooter + height(story(pageNumber, false)));
    }

    /**
     * 分页状态
     */
    private final class Paginator {

        /**
         * 已排版的页面，每页为定位后的内容
         */
        private final List<List<Placed>> pages = new ArrayList<>();
        /**
         * 当前页剩余区域的顶部、正文区域的底部
         */
        private float y;
        /**
         * 当前页可用区域的下边界
         */
        private float bottom;

        private Paginator() {
            newPage();
        }

        private void newPage() {
            pages.add(new ArrayList<>());
            int pageNumber = pages.size();
            y = bodyTop(pageNumber);
            bottom = bodyBottom(pageNumber);
        }

        private boolean empty() {
            return pages.get(pages.size() - 1).isEmpty();
        }

        private boolean overflow(float height) {
            return y - height < bottom - 0.01f;
        }

        private void place(LineItem item) {
            if (overflow(item.height()) && !empty()) {
                newPage();
            }
            place(item, 0);
        }

        private void place(Box box, float x) {
            List<Placed> page = pages.get(pages.size() - 1);
            // 同一表格紧接着的几行：共用的横线只由下面的画（按上下两格定），上面的不画底边
            if (box instanceof RowsBox && !page.isEmpty() && page.get(page.size() - 1).box instanceof RowsBox) {
                RowsBox previous = (RowsBox) page.get(page.size() - 1).box;
                RowsBox current = (RowsBox) box;
                if (previous.table == current.table && current.skip == 0 && previous.reachesEnd()) {
                    previous.bottomEdge = false;
                    current.aboveRow = previous.toRow;
                }
            }
            page.add(new Placed(box, x, y));
            y -= box.height();
        }

    }

    // ========== 绘制页面 ==========

    private void drawPage(int pageNumber, List<Placed> placements, float contentWidth) throws IOException {
        PDPage page = new PDPage(new PDRectangle(pageWidth, pageHeight));
        document.addPage(page);
        try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
            // 1. 页眉：从页眉距离往下排
            float y = pageHeight - marginHeader;
            for (Box box : story(pageNumber, true)) {
                box.draw(cs, marginLeft, y);
                y -= box.height();
            }
            // 2. 页脚：底部在页脚距离处
            List<Box> footer = story(pageNumber, false);
            y = marginFooter + height(footer);
            for (Box box : footer) {
                box.draw(cs, marginLeft, y);
                y -= box.height();
            }
            // 3. 正文
            for (Placed placed : placements) {
                placed.box.draw(cs, marginLeft + placed.x, placed.yTop);
            }
        }
    }

    /**
     * 第几页用的页眉、页脚：首页不同时第一页用首页的，奇偶页不同时偶数页用偶数页的，其余用默认的；
     * 默认的没有编号时取第一个（同 docx 导出）
     */
    private List<Box> story(int pageNumber, boolean header) {
        String storiesKey = header ? "headers" : "footers";
        String type = header ? "Header" : "Footer";
        String idKey;
        if (documentStyle.getIntValue("useFirstPageHeaderFooter") == 1 && pageNumber == 1) {
            idKey = "firstPage" + type + "Id";
        } else if (documentStyle.getIntValue("evenAndOddHeaders") == 1 && pageNumber % 2 == 0) {
            idKey = "evenPage" + type + "Id";
        } else {
            idKey = "default" + type + "Id";
        }
        JSONObject storyMap = snapshot.getJSONObject(storiesKey);
        if (storyMap == null || storyMap.isEmpty()) {
            return Collections.emptyList();
        }
        String id = documentStyle.getString(idKey);
        Object story = id != null ? storyMap.get(id) : idKey.startsWith("default") ? storyMap.values().iterator().next() : null;
        if (!(story instanceof JSONObject) || !(((JSONObject) story).get("body") instanceof JSONObject)) {
            return Collections.emptyList();
        }
        String cacheKey = storiesKey + ":" + (id != null ? id : "");
        List<Box> boxes = stories.get(cacheKey);
        if (boxes == null) {
            AjWordDocBody body = AjWordDocBody.parse(((JSONObject) story).getJSONObject("body"));
            boxes = layoutBlocks(body, 0, body.length(), Math.max(1, pageWidth - marginLeft - marginRight));
            stories.put(cacheKey, boxes);
        }
        return boxes;
    }

    // ========== 块：段落、表格 ==========

    private interface BlockVisitor {

        void paragraph(int start, int end, JSONObject definition);

        void table(int tableStart, int tableEnd);

    }

    /**
     * 按段落、表格遍历 [start, end)，同 {@link AjWordDocxWriter} 的 writeBlocks；结尾没有段落结束符的文字也算一段
     */
    private static void visitBlocks(AjWordDocBody body, int start, int end, BlockVisitor visitor) {
        int segment = start;
        int i = start;
        while (i < end) {
            char c = body.chars.get(i).c;
            if (c == TABLE_START) {
                if (hasContent(body, segment, i)) {
                    visitor.paragraph(segment, i, null);
                }
                int tableEnd = findTableEnd(body, i, end);
                visitor.table(i, tableEnd);
                i = tableEnd + 1;
                segment = i;
            } else if (c == PARAGRAPH) {
                visitor.paragraph(segment, i, body.chars.get(i).paragraph);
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
            visitor.paragraph(segment, end, null);
        }
    }

    /**
     * 不分页的块（单元格、页眉页脚里）：每个段落一个块，表格整体一个块
     */
    private List<Box> layoutBlocks(AjWordDocBody body, int start, int end, float width) {
        List<Box> boxes = new ArrayList<>();
        visitBlocks(body, start, end, new BlockVisitor() {

            @Override
            public void paragraph(int start, int end, JSONObject definition) {
                ParagraphLayout layout = layoutParagraph(body, start, end, definition, width, false);
                List<LineItem> lines = new ArrayList<>();
                for (int k = 0; k < layout.lines.size(); k++) {
                    lines.add(new LineItem(layout.lines.get(k), k == 0 ? layout.spaceAbove : 0,
                            k == layout.lines.size() - 1 ? layout.spaceBelow : 0));
                }
                boxes.add(new StackBox(lines));
            }

            @Override
            public void table(int tableStart, int tableEnd) {
                TableBox table = layoutTable(body, tableStart, width);
                boxes.add(new OffsetBox(new RowsBox(table, 0, table.rowHeights.length - 1), table.offset));
            }

        });
        return boxes;
    }

    private static float height(List<? extends Box> boxes) {
        float height = 0;
        for (Box box : boxes) {
            height += box.height();
        }
        return height;
    }

    /**
     * 从 yTop 起依次画几个块里与 [visibleBottom, visibleTop] 相交的部分：段落（StackBox）逐行判断，
     * 嵌套表格逐行判断，其余整块判断；完全不可见的不写进页面
     */
    private static void drawVisible(PDPageContentStream cs, List<? extends Box> boxes, float x, float yTop,
                                    float visibleTop, float visibleBottom) throws IOException {
        float y = yTop;
        for (Box box : boxes) {
            float height = box.height();
            if (y > visibleBottom && y - height < visibleTop) {
                if (box instanceof StackBox) {
                    drawVisible(cs, ((StackBox) box).boxes, x, y, visibleTop, visibleBottom);
                } else if (box instanceof OffsetBox && ((OffsetBox) box).box instanceof RowsBox) {
                    RowsBox rows = (RowsBox) ((OffsetBox) box).box;
                    rows.table.drawVisibleRows(cs, x + ((OffsetBox) box).offset, y, rows, visibleTop, visibleBottom);
                } else {
                    box.draw(cs, x, y);
                }
            }
            y -= height;
        }
    }

    // ========== 段落 ==========

    /**
     * 段落排版结果
     */
    private static final class ParagraphLayout {

        /**
         * 断好的各行
         */
        private final List<Line> lines = new ArrayList<>();
        /**
         * 段前距，单位磅
         */
        private float spaceAbove;
        /**
         * 段后间距
         */
        private float spaceBelow;
        /**
         * 是否段前分页
         */
        private boolean pageBreakBefore;

    }

    /**
     * 排版一个段落：样式、列表符号，按宽度断行
     *
     * @param definition 段落定义（paragraphs 里的一项），可为 null
     * @param topLevel   是否正文顶层：只有顶层的分页符、段前分页生效，单元格、页眉页脚里的分页符按换行处理
     */
    private ParagraphLayout layoutParagraph(AjWordDocBody body, int start, int end, JSONObject definition, float width,
                                            boolean topLevel) {
        JSONObject style = definition != null && definition.getJSONObject("paragraphStyle") != null
                ? definition.getJSONObject("paragraphStyle") : new JSONObject();
        ParagraphLayout layout = new ParagraphLayout();
        // 1. 段落格式：段前段后、缩进、段前分页
        layout.spaceAbove = positive(AjWordDocxWriter.points(style.getJSONObject("spaceAbove")));
        layout.spaceBelow = positive(AjWordDocxWriter.points(style.getJSONObject("spaceBelow")));
        layout.pageBreakBefore = topLevel && style.getIntValue("pageBreakBefore") == 1;
        Integer namedStyleType = style.getInteger("namedStyleType");
        Map<JSONObject, Style> styles = new IdentityHashMap<>();
        Style markStyle = style(end < body.length() ? body.chars.get(end).run : null, namedStyleType, styles);
        float left = positive(AjWordDocxWriter.points(style.getJSONObject("indentStart")));
        float right = positive(AjWordDocxWriter.points(style.getJSONObject("indentEnd")));
        float firstLine = positive(AjWordDocxWriter.points(style.getJSONObject("indentFirstLine")));
        float hanging = positive(AjWordDocxWriter.points(style.getJSONObject("hanging")));
        // 2. 列表：没有缩进时按级别缩进，符号画在悬挂区
        JSONObject bullet = definition != null ? definition.getJSONObject("bullet") : null;
        Piece marker = null;
        if (bullet != null && StrUtil.isNotEmpty(bullet.getString("listId"))) {
            int level = Math.max(0, Math.min(8, bullet.getIntValue("nestingLevel")));
            if (!style.containsKey("indentStart")) {
                left = LIST_INDENT * (level + 1);
            }
            if (!style.containsKey("hanging")) {
                hanging = LIST_INDENT;
            }
            Style first = start < end ? style(body.chars.get(start).run, namedStyleType, styles) : markStyle;
            marker = textPiece(sanitize(listMarker(bullet, level)), first);
        }
        float firstOffset = marker != null ? left + firstLine : Math.max(0, left + firstLine - hanging);
        // 3. 文字切成片，再按宽度断行
        List<Piece> pieces = pieces(body, start, end, namedStyleType, styles, topLevel);
        breakLines(layout, pieces, style, width, left, right, firstOffset, markStyle);
        if (marker != null && !layout.lines.isEmpty()) {
            Line line = layout.lines.get(0);
            line.marker = marker;
            line.markerX = Math.max(0, left - hanging);
            line.ascent = Math.max(line.ascent, marker.style.size * ascent);
        }
        return layout;
    }

    /**
     * 列表符号：项目符号 ●○■ 按级别循环；编号按级别为 1. a. i.，同一 listId 连续计数，进入上级时下级重新计数
     */
    private String listMarker(JSONObject bullet, int level) {
        String listType = StrUtil.nullToEmpty(bullet.getString("listType"));
        if (listType.startsWith("BULLET") || listType.startsWith("CHECK")) {
            return BULLETS[level % BULLETS.length];
        }
        int[] counters = listCounters.computeIfAbsent(bullet.getString("listId"), key -> new int[9]);
        counters[level]++;
        for (int k = level + 1; k < counters.length; k++) {
            counters[k] = 0;
        }
        int number = counters[level];
        switch (level % 3) {
            case 1:
                return letters(number) + ".";
            case 2:
                return roman(number) + ".";
            default:
                return number + ".";
        }
    }

    /**
     * 把段落里的字符切成排版用的片：中文、全角字符每字一片，西文连续的非空白字符一片，空格、制表符、图片各一片
     */
    private List<Piece> pieces(AjWordDocBody body, int start, int end, Integer namedStyleType, Map<JSONObject, Style> styles,
                               boolean topLevel) {
        List<Piece> pieces = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        Style wordStyle = null;
        for (int i = start; i < end; i++) {
            AjWordDocBody.Ch ch = body.chars.get(i);
            char c = ch.c;
            // 1. 结构字符：图片、制表符、分页符；其余控制字符不画
            if (c < ' ') {
                if (c != CUSTOM_BLOCK && c != TAB && c != PAGE_BREAK) {
                    continue;
                }
                if (c == PAGE_BREAK && ch.softPageBreak) { // 排版记录的软分页：重新分页，不当作分页符
                    continue;
                }
                flushWord(pieces, word, wordStyle);
                Style style = style(ch.run, namedStyleType, styles);
                if (c == TAB) {
                    pieces.add(new Piece(PieceType.TAB, "", style, 0));
                } else if (c == PAGE_BREAK) {
                    pieces.add(new Piece(topLevel ? PieceType.PAGE_BREAK : PieceType.LINE_BREAK, "", style, 0));
                } else {
                    Piece image = imagePiece(ch.customBlock, style);
                    if (image != null) {
                        pieces.add(image);
                    }
                }
                continue;
            }
            // 2. 文字：代理对合成一个字符，字体里没有的字符换成 ?
            int codePoint = c;
            if (Character.isHighSurrogate(c) && i + 1 < end && Character.isLowSurrogate(body.chars.get(i + 1).c)) {
                codePoint = Character.toCodePoint(c, body.chars.get(i + 1).c);
                i++;
            }
            String text = sanitize(new String(Character.toChars(codePoint)));
            if (text.isEmpty()) {
                continue;
            }
            Style style = style(ch.run, namedStyleType, styles);
            if (codePoint == ' ' || codePoint == 0x3000) {
                flushWord(pieces, word, wordStyle);
                pieces.add(textPiece(text, style).type(PieceType.SPACE));
            } else if (codePoint >= 0x2E80) {
                flushWord(pieces, word, wordStyle);
                pieces.add(textPiece(text, style));
            } else {
                if (wordStyle != style) {
                    flushWord(pieces, word, wordStyle);
                }
                wordStyle = style;
                word.append(text);
            }
        }
        flushWord(pieces, word, wordStyle);
        return pieces;
    }

    private void flushWord(List<Piece> pieces, StringBuilder word, Style style) {
        if (word.length() > 0) {
            pieces.add(textPiece(word.toString(), style));
            word.setLength(0);
        }
    }

    /**
     * 断行：放不下时换行（行尾空格不计宽度）；一个词比整行还宽时按字拆开；制表符跳到下一个制表位；
     * 图片超出正文可用高度时等比缩小，在行首仍放不下时按所在行的剩余宽度等比缩小
     */
    private void breakLines(ParagraphLayout layout, List<Piece> pieces, JSONObject style, float width, float left, float right,
                            float firstOffset, Style markStyle) {
        Line line = new Line(firstOffset, Math.max(1, width - firstOffset - right));
        float lineWidth = Math.max(1, width - left - right);
        float imageHeight = imageMaxHeight(layout, style, markStyle);
        Deque<Piece> queue = new ArrayDeque<>(pieces);
        while (!queue.isEmpty()) {
            Piece piece = queue.poll();
            // 1. 换行、分页、拆词的软换行：结束当前行；分页符前面的行是空的时不留这个空行，分页记在下一行之前
            //    （单独一段的分页符、段首的分页符不在上一页多出一个空行，列表符号随文字到下一页）
            if (piece.type == PieceType.PAGE_BREAK && line.pieces.isEmpty()) {
                line.breaksBefore++;
                continue;
            }
            if (piece.type == PieceType.LINE_BREAK || piece.type == PieceType.PAGE_BREAK || piece.type == PieceType.LINE_BREAK_SOFT) {
                line.breakAfter = piece.type == PieceType.PAGE_BREAK;
                finishLine(layout, line, style, markStyle, false);
                line = new Line(left, lineWidth);
                continue;
            }
            // 2. 制表符：宽度为到下一个制表位的距离；图片：不超过正文可用高度
            if (piece.type == PieceType.TAB) {
                float position = line.offset + line.contentWidth;
                float stop = (float) (Math.floor(position / TAB_STOP) + 1) * TAB_STOP;
                piece = new Piece(PieceType.TAB, "", piece.style, stop - position);
            } else if (piece.type == PieceType.IMAGE) {
                piece = scaleImage(piece, piece.width, imageHeight);
            }
            // 3. 放得下，或行尾的空格：放入当前行
            if (line.contentWidth + piece.width <= line.available + 0.01f || piece.type == PieceType.SPACE) {
                line.add(piece);
                continue;
            }
            // 4. 放不下：一行都放不下的词按字拆开，图片按本行剩余宽度缩小，其余换到下一行
            if (line.pieces.isEmpty() || onlySpaces(line)) {
                if (piece.type == PieceType.TEXT && piece.text.codePointCount(0, piece.text.length()) > 1) {
                    splitWord(piece, line.available - line.contentWidth, lineWidth, queue);
                    continue;
                }
                if (piece.type == PieceType.IMAGE) {
                    piece = scaleImage(piece, Math.max(1, line.available - line.contentWidth), imageHeight);
                }
                line.add(piece); // 单个字比整行宽：独占一行
                continue;
            }
            // 5. 避头：闭合标点不放在行首，连同上一个字一起换到下一行
            Piece previous = line.pieces.get(line.pieces.size() - 1);
            if (isNoLineStart(piece) && previous.type == PieceType.TEXT && line.pieces.size() > 1) {
                line.pieces.remove(line.pieces.size() - 1);
                line.contentWidth -= previous.width;
                queue.push(piece);
                piece = previous;
            }
            finishLine(layout, line, style, markStyle, false);
            line = new Line(left, lineWidth);
            queue.push(piece);
        }
        finishLine(layout, line, style, markStyle, true);
    }

    /**
     * 图片能占的高度：正文可用高度扣除段前段后、段落标记的下降高度；行距为倍数时再按倍数折算，使整行不超过正文可用高度
     */
    private float imageMaxHeight(ParagraphLayout layout, JSONObject style, Style markStyle) {
        float height = bodyHeight - layout.spaceAbove - layout.spaceBelow - markStyle.size * descent;
        Double lineSpacing = style.getDouble("lineSpacing");
        if (lineSpacing != null && lineSpacing > 1 && style.getIntValue("spacingRule") == 0) {
            height /= lineSpacing.floatValue();
        }
        return Math.max(1, height);
    }

    /**
     * 不能放在行首的标点：中文的逗号、句号、顿号、分号、冒号、问号、叹号、右括号、右引号等
     */
    private static boolean isNoLineStart(Piece piece) {
        return piece.type == PieceType.TEXT && !piece.text.isEmpty() && NO_LINE_START.indexOf(piece.text.charAt(0)) >= 0;
    }

    private static boolean onlySpaces(Line line) {
        for (Piece piece : line.pieces) {
            if (piece.type != PieceType.SPACE) {
                return false;
            }
        }
        return true;
    }

    /**
     * 把比整行还宽的词一次按字拆成几段放回队首：第一段放满当前行剩余的宽度，其余每段放满一整行，段与段之间软换行；
     * 最后一段之后不换行，后面的片可以接着放
     *
     * @param available 当前行剩余的宽度
     * @param lineWidth 后续行的可用宽度
     */
    private void splitWord(Piece piece, float available, float lineWidth, Deque<Piece> queue) {
        float size = renderSize(piece.style);
        List<Piece> parts = new ArrayList<>();
        StringBuilder part = new StringBuilder();
        float width = 0;
        float limit = available;
        for (int k = 0; k < piece.text.length(); ) {
            int codePoint = piece.text.codePointAt(k);
            k += Character.charCount(codePoint);
            float w = font.width(codePoint) * size;
            if (width + w > limit + 0.01f && part.length() > 0) {
                parts.add(new Piece(PieceType.TEXT, part.toString(), piece.style, width));
                part.setLength(0);
                width = 0;
                limit = lineWidth;
            }
            part.appendCodePoint(codePoint);
            width += w;
        }
        parts.add(new Piece(PieceType.TEXT, part.toString(), piece.style, width));
        for (int k = parts.size() - 1; k >= 0; k--) {
            queue.push(parts.get(k));
            if (k > 0) {
                queue.push(new Piece(PieceType.LINE_BREAK_SOFT, "", piece.style, 0));
            }
        }
    }

    /**
     * 结束一行：去掉行尾空格，算行高、基线，按对齐方式定位每一片
     */
    private void finishLine(ParagraphLayout layout, Line line, JSONObject style, Style markStyle, boolean lastLine) {
        // 1. 去掉行尾空格
        while (!line.pieces.isEmpty() && line.pieces.get(line.pieces.size() - 1).type == PieceType.SPACE) {
            Piece removed = line.pieces.remove(line.pieces.size() - 1);
            line.contentWidth -= removed.width;
        }
        // 2. 行高：文字取上升、下降的最大值，图片底部在基线上；空行取段落标记的字号
        float maxAscent = 0;
        float maxDescent = 0;
        for (Piece piece : line.pieces) {
            if (piece.type == PieceType.IMAGE) {
                maxAscent = Math.max(maxAscent, piece.height);
            } else {
                maxAscent = Math.max(maxAscent, piece.style.size * ascent);
                maxDescent = Math.max(maxDescent, piece.style.size * descent);
            }
        }
        if (maxAscent == 0 && maxDescent == 0) {
            maxAscent = markStyle.size * ascent;
            maxDescent = markStyle.size * descent;
        }
        float natural = maxAscent + maxDescent;
        Double lineSpacing = style.getDouble("lineSpacing");
        int rule = style.getIntValue("spacingRule");
        float height = natural;
        if (lineSpacing != null && lineSpacing > 0) {
            if (rule == 2) { // 固定值：图片从基线往上不超过行顶，超出时等比缩小，不盖住上一行、页眉
                height = lineSpacing.floatValue();
                float room = Math.max(1, height - maxDescent);
                for (int k = 0; k < line.pieces.size(); k++) {
                    Piece piece = line.pieces.get(k);
                    if (piece.type == PieceType.IMAGE && piece.height > room) {
                        Piece scaled = scaleImage(piece, piece.width, room);
                        line.pieces.set(k, scaled);
                        line.contentWidth -= piece.width - scaled.width;
                    }
                }
            } else if (rule == 1) { // 最小值
                height = Math.max(natural, lineSpacing.floatValue());
            } else { // 倍数
                height = natural * lineSpacing.floatValue();
            }
        }
        line.ascent = maxAscent;
        line.descent = maxDescent;
        line.height = height;
        // 3. 对齐：左、中、右；两端对齐（最后一行左对齐）把剩余宽度分到片之间
        int align = style.getIntValue("horizontalAlign");
        float free = Math.max(0, line.available - line.contentWidth);
        float x = line.offset;
        float gap = 0;
        if (align == 2) {
            x += free / 2;
        } else if (align == 3) {
            x += free;
        } else if ((align == 4 || align == 5 || align == 6) && !lastLine && !line.breakAfter && line.pieces.size() > 1) {
            gap = free / (line.pieces.size() - 1);
        }
        line.xs = new float[line.pieces.size()];
        for (int k = 0; k < line.pieces.size(); k++) {
            line.xs[k] = x;
            x += line.pieces.get(k).width + gap;
        }
        layout.lines.add(line);
    }

    // ========== 表格 ==========

    /**
     * 排版表格：列宽、各单元格的内容、行高
     */
    private TableBox layoutTable(AjWordDocBody body, int tableStart, float availableWidth) {
        JSONObject definition = tableSource.getJSONObject(body.chars.get(tableStart).tableId);
        definition = definition != null ? definition : new JSONObject();
        List<int[]> rows = body.rows(tableStart);
        JSONArray rowDefinitions = definition.getJSONArray("tableRows") != null ? definition.getJSONArray("tableRows") : new JSONArray();
        // 1. 列宽：取 tableColumns，没有时按最多的单元格数平分；超出可用宽度时等比缩小
        int columnCount = 0;
        for (int[] row : rows) {
            columnCount = Math.max(columnCount, body.cells(row[0]).size());
        }
        List<JSONObject> columns = objects(definition, "tableColumns");
        columnCount = Math.max(Math.max(1, columnCount), columns.size());
        float[] widths = new float[columnCount];
        float total = 0;
        for (int c = 0; c < columnCount; c++) {
            Double width = c < columns.size() ? AjWordDocxWriter.points(columns.get(c).getJSONObject("size") != null
                    ? columns.get(c).getJSONObject("size").getJSONObject("width") : null) : null;
            widths[c] = width != null && width > 0 ? width.floatValue() : DEFAULT_TABLE_WIDTH / columnCount;
            total += widths[c];
        }
        if (total > availableWidth) {
            for (int c = 0; c < columnCount; c++) {
                widths[c] = widths[c] * availableWidth / total;
            }
            total = availableWidth;
        }
        TableBox table = new TableBox(widths, rows.size());
        int align = definition.getIntValue("align");
        table.offset = align == 1 ? (availableWidth - total) / 2 : align == 2 ? availableWidth - total : 0;
        table.borderDefaults = definition.getJSONObject("borderDefaults");
        // 2. 单元格：被合并覆盖的不排版；内容按单元格内宽排版
        float[] minHeights = new float[rows.size()];
        boolean[] exact = new boolean[rows.size()];
        for (int r = 0; r < rows.size(); r++) {
            JSONObject rowDefinition = r < rowDefinitions.size() && rowDefinitions.get(r) instanceof JSONObject
                    ? rowDefinitions.getJSONObject(r) : new JSONObject();
            if (r == table.headerRows && rowDefinition.getIntValue("repeatHeaderRow") == 1) {
                table.headerRows++;
            }
            JSONObject trHeight = rowDefinition.getJSONObject("trHeight");
            Double rowHeight = trHeight != null ? AjWordDocxWriter.points(trHeight.getJSONObject("val")) : null;
            if (rowHeight != null && rowHeight > 0) {
                // 超过正文可用高度时按可用高度算，避免切出空白页
                minHeights[r] = Math.min(rowHeight.floatValue(), bodyHeight);
                exact[r] = trHeight.getIntValue("hRule") == 2;
            }
            List<int[]> cells = body.cells(rows.get(r)[0]);
            List<JSONObject> cellDefinitions = objects(rowDefinition, "tableCells");
            for (int c = 0; c < cells.size() && c < columnCount; c++) {
                JSONObject cellDefinition = c < cellDefinitions.size() ? cellDefinitions.get(c) : new JSONObject();
                int columnSpan = cellDefinition.getInteger("columnSpan") != null ? cellDefinition.getIntValue("columnSpan") : 1;
                int rowSpan = cellDefinition.getInteger("rowSpan") != null ? cellDefinition.getIntValue("rowSpan") : 1;
                if (columnSpan == 0 || rowSpan == 0) {
                    continue;
                }
                Cell cell = new Cell(r, c, Math.max(1, Math.min(rowSpan, rows.size() - r)),
                        Math.max(1, Math.min(columnSpan, columnCount - c)), cellDefinition);
                JSONObject margin = cellDefinition.getJSONObject("margin");
                cell.paddingLeft = padding(margin, "start", CELL_PADDING_HORIZONTAL);
                cell.paddingRight = padding(margin, "end", CELL_PADDING_HORIZONTAL);
                cell.paddingTop = padding(margin, "top", CELL_PADDING_VERTICAL);
                cell.paddingBottom = padding(margin, "bottom", CELL_PADDING_VERTICAL);
                float innerWidth = Math.max(1, table.width(c, cell.columnSpan) - cell.paddingLeft - cell.paddingRight);
                cell.content = layoutBlocks(body, cells.get(c)[0] + 1, cells.get(c)[1], innerWidth);
                cell.contentHeight = height(cell.content);
                table.addCell(cell);
            }
        }
        // 3. 行高：固定值按设置；否则取单行单元格所需高度与最小值的较大者；
        //    跨行的单元格不够高时加到其中最靠下的非固定行高的行，都是固定值时内容被裁掉
        for (int r = 0; r < rows.size(); r++) {
            table.rowHeights[r] = minHeights[r];
        }
        for (Cell cell : table.cells) {
            if (cell.rowSpan == 1 && !exact[cell.row]) {
                table.rowHeights[cell.row] = Math.max(table.rowHeights[cell.row], cell.needHeight());
            }
        }
        for (int r = 0; r < rows.size(); r++) {
            if (table.rowHeights[r] <= 0) {
                table.rowHeights[r] = DEFAULT_FONT_SIZE * (ascent + descent) + 2 * CELL_PADDING_VERTICAL;
            }
        }
        for (Cell cell : table.cells) {
            int last = cell.row + cell.rowSpan - 1;
            float lack = cell.needHeight() - table.height(cell.row, last);
            if (cell.rowSpan == 1 || lack <= 0) {
                continue;
            }
            for (int r = last; r >= cell.row; r--) {
                if (!exact[r]) {
                    table.rowHeights[r] += lack;
                    break;
                }
            }
        }
        // 4. 表头行里有跨行合并跨出表头时，续页只重复合并之前的表头行（都跨出时不重复），不重复半个合并单元格
        boolean crossed = true;
        while (crossed && table.headerRows > 0) {
            crossed = false;
            for (Cell cell : table.cells) {
                if (cell.row < table.headerRows && cell.row + cell.rowSpan > table.headerRows) {
                    table.headerRows = cell.row;
                    crossed = true;
                }
            }
        }
        table.finish();
        return table;
    }

    private static float padding(JSONObject margin, String key, float defaultValue) {
        Double value = margin != null ? AjWordDocxWriter.points(margin.getJSONObject(key)) : null;
        return value != null && value >= 0 ? value.floatValue() : defaultValue;
    }

    /**
     * 表格的版面
     */
    private final class TableBox {

        /**
         * 各列宽度
         */
        private final float[] columnWidths;
        /**
         * 各行高度
         */
        private final float[] rowHeights;
        /**
         * 单元格列表
         */
        private final List<Cell> cells = new ArrayList<>();
        /**
         * 从第一行起连续的表头行数（跨页重复）
         */
        private int headerRows;
        /**
         * 相对可用区域左边的偏移：表格居中、右对齐
         */
        private float offset;
        /**
         * 默认的边框配置
         */
        private JSONObject borderDefaults;

        /**
         * 按起始行分组的单元格、最大跨行数：画某几行时只看相关的单元格
         */
        private final List<List<Cell>> cellsByRow = new ArrayList<>();
        /**
         * 最大的跨行数
         */
        private int maxRowSpan = 1;
        /**
         * 行高确定后（{@link #finish}）算出：每个格子所属的单元格（没有单元格的为 null）、各行顶边到表格顶边的距离
         */
        private Cell[][] grid;
        /**
         * 各行的顶部位置
         */
        private float[] rowTops;

        private TableBox(float[] columnWidths, int rowCount) {
            this.columnWidths = columnWidths;
            this.rowHeights = new float[rowCount];
            for (int r = 0; r < rowCount; r++) {
                cellsByRow.add(new ArrayList<>());
            }
        }

        private void addCell(Cell cell) {
            cells.add(cell);
            cellsByRow.get(cell.row).add(cell);
            maxRowSpan = Math.max(maxRowSpan, cell.rowSpan);
        }

        private float width(int column, int span) {
            float width = 0;
            for (int c = column; c < Math.min(columnWidths.length, column + span); c++) {
                width += columnWidths[c];
            }
            return width;
        }

        private void finish() {
            grid = new Cell[rowHeights.length][columnWidths.length];
            for (Cell cell : cells) {
                for (int r = cell.row; r < cell.row + cell.rowSpan; r++) {
                    for (int c = cell.column; c < cell.column + cell.columnSpan; c++) {
                        if (grid[r][c] == null) {
                            grid[r][c] = cell;
                        }
                    }
                }
            }
            rowTops = new float[rowHeights.length + 1];
            for (int r = 0; r < rowHeights.length; r++) {
                rowTops[r + 1] = rowTops[r] + rowHeights[r];
            }
        }

        private float height(int fromRow, int toRow) {
            int from = Math.max(0, fromRow);
            int to = Math.min(rowHeights.length - 1, toRow);
            if (to < from) {
                return 0;
            }
            if (rowTops != null) {
                return rowTops[to + 1] - rowTops[from];
            }
            float height = 0;
            for (int r = from; r <= to; r++) {
                height += rowHeights[r];
            }
            return height;
        }

        private float x(int column) {
            return width(0, column);
        }

        /**
         * 分页的行组：跨行合并的几行为一组；表头行与其后的第一组合在一起，不单独留在页尾
         *
         * @return 每组 {起始行, 结束行}
         */
        private List<int[]> units() {
            // 1. 每行起始的单元格最远跨到哪一行
            int[] spanEnds = new int[rowHeights.length];
            for (int r = 0; r < rowHeights.length; r++) {
                spanEnds[r] = r;
            }
            for (Cell cell : cells) {
                spanEnds[cell.row] = Math.max(spanEnds[cell.row], cell.row + cell.rowSpan - 1);
            }
            // 2. 连续的行只要有跨过来的合并，就并成一组
            List<int[]> units = new ArrayList<>();
            int r = 0;
            while (r < rowHeights.length) {
                int end = spanEnds[r];
                for (int k = r + 1; k <= end; k++) {
                    end = Math.max(end, spanEnds[k]);
                }
                units.add(new int[]{r, end});
                r = end + 1;
            }
            if (headerRows > 0 && units.size() > 1 && units.get(0)[1] < headerRows) {
                int[] first = units.remove(0);
                int[] second = units.remove(0);
                units.add(0, new int[]{first[0], second[1]});
                // 表头行跨多组时继续合并
                while (units.size() > 1 && units.get(0)[1] < headerRows) {
                    int[] merged = units.remove(0);
                    int[] next = units.remove(0);
                    units.add(0, new int[]{merged[0], next[1]});
                }
            }
            return units;
        }

        /**
         * 画一段行：rows 的 [fromRow, toRow]，从 fromRow 顶边往下 skip 处起、高 height 的部分（切开的超高行只画其中一段）。
         * 先画各单元格的背景、内容（按在整个单元格里的位置画，裁剪在本段可见的部分里，跨页的合并单元格、切开的行续画），
         * 再画边框：每条边只画一次，按两侧的单元格定（{@link #edge}）
         */
        private void drawRows(PDPageContentStream cs, float x, float yTop, RowsBox box) throws IOException {
            float rowsTop = yTop + box.skip;
            float sliceBottom = yTop - box.height;
            // 只看可能落在本段里的单元格：起始行在 [fromRow - 最大跨行数 + 1, toRow] 之间
            for (int r = Math.max(0, box.fromRow - maxRowSpan + 1); r <= Math.min(box.toRow, rowHeights.length - 1); r++) {
                for (Cell cell : cellsByRow.get(r)) {
                    drawCell(cs, cell, x, rowsTop, yTop, sliceBottom, box.fromRow, box.toRow);
                }
            }
            drawHorizontalEdges(cs, x, rowsTop, yTop, sliceBottom, box);
            drawVerticalEdges(cs, x, rowsTop, yTop, sliceBottom, box);
        }

        private void drawCell(PDPageContentStream cs, Cell cell, float x, float rowsTop, float yTop, float sliceBottom,
                              int fromRow, int toRow) throws IOException {
            // 0. 本段里可见的部分；不在本段里的单元格不画
            int last = cell.row + cell.rowSpan - 1;
            if (last < fromRow || cell.row > toRow) {
                return;
            }
            float cellTop = rowsTop - height(fromRow, cell.row - 1) + height(cell.row, fromRow - 1);
            float visibleTop = Math.min(yTop, rowsTop - height(fromRow, Math.max(cell.row, fromRow) - 1));
            float visibleBottom = Math.max(sliceBottom, rowsTop - height(fromRow, Math.min(last, toRow)));
            if (visibleTop - visibleBottom <= 0.01f) {
                return;
            }
            float cellX = x + x(cell.column);
            float cellWidth = width(cell.column, cell.columnSpan);
            // 1. 背景
            int[] background = rgb(AjWordDocxWriter.hexColor(cell.definition.getJSONObject("backgroundColor")));
            if (background != null) {
                cs.setNonStrokingColor(background[0] / 255f, background[1] / 255f, background[2] / 255f);
                cs.addRect(cellX, visibleBottom, cellWidth, visibleTop - visibleBottom);
                cs.fill();
            }
            // 2. 内容：按垂直对齐定位，只画与可见部分相交的行（段落逐行、嵌套表格逐行判断，跨多页的单元格每页只写本页的行）
            if (cell.content.isEmpty()) {
                return;
            }
            cs.saveGraphicsState();
            cs.addRect(cellX, visibleBottom, cellWidth, visibleTop - visibleBottom);
            cs.clip();
            drawVisible(cs, cell.content, cellX + cell.paddingLeft, cellTop - contentTop(cell), visibleTop, visibleBottom);
            cs.restoreGraphicsState();
        }

        /**
         * 画嵌套表格 rows 里与 [visibleBottom, visibleTop] 相交的行
         */
        private void drawVisibleRows(PDPageContentStream cs, float x, float yTop, RowsBox rows, float visibleTop,
                                     float visibleBottom) throws IOException {
            int from = rows.fromRow;
            while (from < rows.toRow && yTop - height(rows.fromRow, from) >= visibleTop) {
                from++;
            }
            int to = from;
            while (to < rows.toRow && yTop - height(rows.fromRow, to) > visibleBottom) {
                to++;
            }
            if (from == rows.fromRow && to == rows.toRow) {
                rows.draw(cs, x, yTop);
                return;
            }
            RowsBox visible = new RowsBox(this, from, to);
            visible.aboveRow = from > rows.fromRow ? from - 1 : rows.aboveRow;
            visible.draw(cs, x, yTop - height(rows.fromRow, from - 1));
        }

        /**
         * 单元格内容顶边到单元格顶边的距离：上内边距，加上垂直居中、靠下时的偏移
         */
        private float contentTop(Cell cell) {
            float available = height(cell.row, cell.row + cell.rowSpan - 1) - cell.paddingTop - cell.paddingBottom;
            int vAlign = cell.definition.getIntValue("vAlign");
            float shift = vAlign == 3 ? Math.max(0, (available - cell.contentHeight) / 2)
                    : vAlign == 4 ? Math.max(0, available - cell.contentHeight) : 0;
            return cell.paddingTop + shift;
        }

        /**
         * 横线：本段的顶边、行与行之间、底边（下面紧接着同一表格的行时由下一段画）；同一单元格跨过的行之间不画。
         * 顶边、底边是切口（上、下面的行不在本页）时，只按本段这一侧的单元格定
         */
        private void drawHorizontalEdges(PDPageContentStream cs, float x, float rowsTop, float yTop, float sliceBottom,
                                         RowsBox box) throws IOException {
            int rows = rowHeights.length;
            boolean slicedBottom = box.skip + box.height < height(box.fromRow, box.toRow) - 0.01f;
            for (int b = box.fromRow; b <= box.toRow + 1; b++) {
                boolean top = b == box.fromRow;
                boolean bottom = b == box.toRow + 1;
                if (bottom && !box.bottomEdge) {
                    continue;
                }
                float y = top ? yTop : bottom ? sliceBottom : rowsTop - height(box.fromRow, b - 1);
                int aboveRow = top ? box.aboveRow : b - 1;
                int belowRow = bottom ? -1 : b;
                String defaultKey = b == 0 && box.skip == 0 ? "top"
                        : b == rows && !slicedBottom ? "bottom" : "insideHorizontal";
                Border run = null;
                float runStart = 0;
                for (int c = 0; c <= columnWidths.length; c++) {
                    Border border = null;
                    boolean draw = false;
                    if (c < columnWidths.length) {
                        Cell above = aboveRow >= 0 ? grid[aboveRow][c] : null;
                        Cell below = belowRow >= 0 ? grid[belowRow][c] : null;
                        if (above != below) {
                            border = edge(above, "borderBottom", below, "borderTop", defaultKey);
                            draw = border != null;
                        }
                    }
                    if (run != null && (!draw || !same(run, border))) {
                        drawBorder(cs, run, x + runStart, y, x + x(c), y);
                        run = null;
                    }
                    if (draw && run == null) {
                        run = border;
                        runStart = x(c);
                    }
                }
            }
        }

        /**
         * 竖线：各行的列与列之间、左右两边；同一单元格跨过的列之间不画；上下相连、样式相同的连成一条画
         */
        private void drawVerticalEdges(PDPageContentStream cs, float x, float rowsTop, float yTop, float sliceBottom,
                                       RowsBox box) throws IOException {
            int columns = columnWidths.length;
            for (int c = 0; c <= columns; c++) {
                String defaultKey = c == 0 ? "left" : c == columns ? "right" : "insideVertical";
                float edgeX = x + x(c);
                Border run = null;
                float runTop = 0;
                float rowTop = rowsTop;
                float runBottom = 0;
                for (int r = box.fromRow; r <= box.toRow; r++) {
                    Cell left = c > 0 ? grid[r][c - 1] : null;
                    Cell right = c < columns ? grid[r][c] : null;
                    Border border = left != right ? edge(left, "borderRight", right, "borderLeft", defaultKey) : null;
                    float top = Math.min(yTop, rowTop);
                    float bottom = Math.max(sliceBottom, rowTop - rowHeights[r]);
                    rowTop -= rowHeights[r];
                    if (run != null && (border == null || !same(run, border))) {
                        drawBorder(cs, run, edgeX, runTop, edgeX, runBottom);
                        run = null;
                    }
                    if (border != null && top > bottom) {
                        if (run == null) {
                            run = border;
                            runTop = top;
                        }
                        runBottom = bottom;
                    }
                }
                if (run != null) {
                    drawBorder(cs, run, edgeX, runTop, edgeX, runBottom);
                }
            }
        }

        /**
         * 两格之间的一条边：两格都声明了这条边时取宽的（无边框算 0，一样宽时取下面、右边的），只有一格声明时用它；
         * 都没有声明时用表格的 borderDefaults，没有 borderDefaults 时为细线网格。邻格的默认边框不会盖住声明的虚线、无边框
         *
         * @param first  上面、左边的单元格，可为 null
         * @param second 下面、右边的单元格，可为 null
         * @return 无边框时为 null
         */
        private Border edge(Cell first, String firstKey, Cell second, String secondKey, String defaultKey) {
            boolean firstDeclared = first != null && first.definition.containsKey(firstKey);
            boolean secondDeclared = second != null && second.definition.containsKey(secondKey);
            if (firstDeclared && secondDeclared) {
                Border a = Border.of(first.definition.getJSONObject(firstKey));
                Border b = Border.of(second.definition.getJSONObject(secondKey));
                return (a != null ? a.width : 0) > (b != null ? b.width : 0) ? a : b;
            }
            if (secondDeclared) {
                return Border.of(second.definition.getJSONObject(secondKey));
            }
            if (firstDeclared) {
                return Border.of(first.definition.getJSONObject(firstKey));
            }
            if (borderDefaults == null) {
                return DEFAULT_BORDER;
            }
            return Border.of(borderDefaults.getJSONObject(defaultKey));
        }

        /**
         * 第 row 行从顶边往下 skip 处起、最多 max 高的一段在哪里切开：尽量不切开单元格里的一行文字（或一个嵌套表格），
         * 找不到这样的位置时按 max 切
         *
         * @return 本段的高度
         */
        private float cut(int row, float skip, float max) {
            float limit = skip + max;
            // 1. 与本段相交的不可切开的块：相对本行顶边的 {上边, 下边}
            List<float[]> blocks = new ArrayList<>();
            for (int r = Math.max(0, row - maxRowSpan + 1); r <= row; r++) {
                for (Cell cell : cellsByRow.get(r)) {
                    if (cell.row + cell.rowSpan - 1 < row) {
                        continue;
                    }
                    float y = contentTop(cell) - height(cell.row, row - 1);
                    for (Box content : cell.content) {
                        List<? extends Box> parts = content instanceof StackBox ? ((StackBox) content).boxes
                                : Collections.singletonList(content);
                        for (Box part : parts) {
                            float partHeight = part.height();
                            if (y < limit && y + partHeight > skip) {
                                blocks.add(new float[]{y, y + partHeight});
                            }
                            y += partHeight;
                        }
                    }
                }
            }
            // 2. 切口落在某块中间时上移到该块的上边，直到不切开任何块
            float position = limit;
            boolean moved = true;
            while (moved) {
                moved = false;
                for (float[] block : blocks) {
                    if (block[0] < position - 0.01f && position < block[1] - 0.01f) {
                        position = block[0];
                        moved = true;
                    }
                }
            }
            return position > skip + 0.01f ? position - skip : max;
        }

    }

    /**
     * 两条边框样式是否相同（相连时连成一条画）
     */
    private static boolean same(Border a, Border b) {
        return a == b || (a != null && b != null && a.width == b.width && a.dash == b.dash && Arrays.equals(a.color, b.color));
    }

    /**
     * 表格的一个单元格（合并区域的起始格）
     */
    private static final class Cell {

        /**
         * 起始行
         */
        private final int row;
        /**
         * 起始列
         */
        private final int column;
        /**
         * 跨行数
         */
        private final int rowSpan;
        /**
         * 跨列数
         */
        private final int columnSpan;
        /**
         * 单元格配置
         */
        private final JSONObject definition;
        /**
         * 左内边距
         */
        private float paddingLeft;
        /**
         * 右内边距
         */
        private float paddingRight;
        /**
         * 上内边距
         */
        private float paddingTop;
        /**
         * 下内边距
         */
        private float paddingBottom;
        /**
         * 单元格内容
         */
        private List<Box> content = Collections.emptyList();
        /**
         * 内容高度
         */
        private float contentHeight;

        private Cell(int row, int column, int rowSpan, int columnSpan, JSONObject definition) {
            this.row = row;
            this.column = column;
            this.rowSpan = rowSpan;
            this.columnSpan = columnSpan;
            this.definition = definition;
        }

        private float needHeight() {
            return contentHeight + paddingTop + paddingBottom;
        }

    }

    /**
     * 边框：颜色、宽度（磅）、线型（1 实线、2 点线、3 虚线）
     */
    private static final class Border {

        /**
         * 边框颜色，RGB
         */
        private final int[] color;
        /**
         * 边框宽度
         */
        private final float width;
        /**
         * 虚线类型
         */
        private final int dash;

        private Border(int[] color, float width, int dash) {
            this.color = color;
            this.width = width;
            this.dash = dash;
        }

        /**
         * @return 无边框（null、宽度不大于 0）时为 null
         */
        private static Border of(JSONObject definition) {
            if (definition == null) {
                return null;
            }
            Double width = AjWordDocxWriter.points(definition.getJSONObject("width"));
            if (width != null && width <= 0) {
                return null;
            }
            int[] color = rgb(AjWordDocxWriter.hexColor(definition.getJSONObject("color")));
            return new Border(color != null ? color : new int[]{0, 0, 0}, width != null ? width.floatValue() : 0.5f,
                    definition.getIntValue("dashStyle"));
        }

    }

    private static void drawBorder(PDPageContentStream cs, Border border, float x1, float y1, float x2, float y2) throws IOException {
        if (border == null) {
            return;
        }
        cs.setStrokingColor(border.color[0] / 255f, border.color[1] / 255f, border.color[2] / 255f);
        cs.setLineWidth(border.width);
        if (border.dash == 2) {
            cs.setLineDashPattern(new float[]{1f, 1f}, 0);
        } else if (border.dash == 3) {
            cs.setLineDashPattern(new float[]{3f, 2f}, 0);
        }
        cs.moveTo(x1, y1);
        cs.lineTo(x2, y2);
        cs.stroke();
        if (border.dash == 2 || border.dash == 3) {
            cs.setLineDashPattern(new float[]{}, 0);
        }
    }

    // ========== 图片 ==========

    /**
     * 图片片：大小取 docTransform.size，断行时再按所在行的宽度、正文可用高度缩小（{@link #scaleImage}）；读不到、格式不支持时返回 null
     */
    private Piece imagePiece(JSONObject block, Style style) {
        JSONObject drawing = block != null ? drawings.getJSONObject(block.getString("blockId")) : null;
        String source = drawing != null ? StrUtil.blankToDefault(drawing.getString("source"), drawing.getString("imageSource")) : null;
        PDImageXObject image = StrUtil.isBlank(source) ? null : image(source.trim());
        if (image == null) {
            return null;
        }
        JSONObject size = drawing.getJSONObject("docTransform") != null ? drawing.getJSONObject("docTransform").getJSONObject("size") : null;
        float width = size != null && size.getFloat("width") != null && size.getFloat("width") > 0 ? size.getFloat("width") : DEFAULT_IMAGE_WIDTH;
        float height = size != null && size.getFloat("height") != null && size.getFloat("height") > 0 ? size.getFloat("height") : DEFAULT_IMAGE_HEIGHT;
        Piece piece = new Piece(PieceType.IMAGE, "", style, width);
        piece.height = height;
        piece.image = image;
        return piece;
    }

    /**
     * 图片超出给定的宽、高时等比缩小，否则原样返回
     */
    private static Piece scaleImage(Piece piece, float maxWidth, float maxHeight) {
        float scale = Math.min(1, Math.min(maxWidth / piece.width, maxHeight / piece.height));
        if (scale >= 1) {
            return piece;
        }
        Piece scaled = new Piece(PieceType.IMAGE, "", piece.style, piece.width * scale);
        scaled.height = piece.height * scale;
        scaled.image = piece.image;
        return scaled;
    }

    /**
     * 读取图片：data URI 直接解码，地址经 imageLoader 读取；同一来源在本次导出内只读一次
     */
    private PDImageXObject image(String source) {
        if (images.containsKey(source)) {
            return images.get(source);
        }
        PDImageXObject image = null;
        try {
            Matcher matcher = DATA_URI.matcher(source);
            byte[] content = matcher.matches() ? Base64.decode(matcher.group(2).replaceAll("\\s", ""))
                    : imageLoader != null ? imageLoader.apply(source) : null;
            if (content != null && content.length > 0) {
                image = PDImageXObject.createFromByteArray(document, content, "image");
            }
        } catch (IOException | RuntimeException ex) {
            log.warn("[image][图片无法读取或格式不支持，不画，原因({})]", ex.getMessage());
        }
        images.put(source, image);
        return image;
    }

    // ========== 文字 ==========

    /**
     * 文字样式
     */
    private static final class Style {

        /**
         * 字号
         */
        private float size = DEFAULT_FONT_SIZE;
        /**
         * 是否加粗
         */
        private boolean bold;
        /**
         * 是否斜体
         */
        private boolean italic;
        /**
         * 是否有下划线
         */
        private boolean underline;
        /**
         * 是否有删除线
         */
        private boolean strike;
        /**
         * 文字颜色，RGB
         */
        private int[] color;
        /**
         * 背景颜色，RGB
         */
        private int[] background;
        /**
         * 上下标：2 下标、3 上标
         */
        private int verticalAlign;

    }

    /**
     * 字符的样式：标题样式的字号、粗体、颜色打底，文字样式段（ts）覆盖
     */
    private Style style(JSONObject run, Integer namedStyleType, Map<JSONObject, Style> cache) {
        JSONObject key = run != null ? run : NO_RUN;
        Style cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        Style style = new Style();
        for (Object[] named : NAMED_STYLES) {
            if (named[0].equals(namedStyleType)) {
                style.size = (Float) named[1];
                style.bold = (Boolean) named[2];
                style.color = rgb((String) named[3]);
            }
        }
        JSONObject ts = run != null ? run.getJSONObject("ts") : null;
        if (ts != null) {
            Double size = ts.getDouble("fs");
            if (size != null && size > 0) {
                style.size = size.floatValue();
            }
            if (ts.containsKey("bl")) {
                style.bold = ts.getIntValue("bl") == 1;
            }
            style.italic = ts.getIntValue("it") == 1;
            style.underline = decorated(ts, "ul");
            style.strike = decorated(ts, "st");
            int[] color = rgb(AjWordDocxWriter.hexColor(ts.getJSONObject("cl")));
            style.color = color != null ? color : style.color;
            style.background = rgb(AjWordDocxWriter.hexColor(ts.getJSONObject("bg")));
            style.verticalAlign = ts.getIntValue("va");
        }
        cache.put(key, style);
        return style;
    }

    /**
     * 没有文字样式段时的缓存键
     */
    private static final JSONObject NO_RUN = new JSONObject();

    private Piece textPiece(String text, Style style) {
        return new Piece(PieceType.TEXT, text, style, measure(text, style));
    }

    private float measure(String text, Style style) {
        float width = 0;
        for (int codePoint : text.codePoints().toArray()) {
            width += font.width(codePoint);
        }
        return width * renderSize(style);
    }

    private static float renderSize(Style style) {
        return style.verticalAlign == 2 || style.verticalAlign == 3 ? style.size * 0.6f : style.size;
    }

    /**
     * 字体里没有的字符换成 ?（字体也没有 ? 时去掉），控制字符去掉
     */
    private String sanitize(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        text.codePoints().forEach(codePoint -> {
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
     * 画一行：列表符号、各片；相邻且样式相同的文字合成一段画
     */
    private void drawLine(PDPageContentStream cs, Line line, float x, float yTop) throws IOException {
        float baseline = yTop - line.height + line.descent;
        if (line.marker != null) {
            drawText(cs, line.marker.text, line.marker.style, x + line.markerX, baseline, line.marker.width);
        }
        int k = 0;
        while (k < line.pieces.size()) {
            Piece piece = line.pieces.get(k);
            if (piece.type == PieceType.IMAGE) {
                cs.drawImage(piece.image, x + line.xs[k], baseline, piece.width, piece.height);
                k++;
                continue;
            }
            if (piece.type == PieceType.TAB) {
                k++;
                continue;
            }
            // 合并相邻、同样式、紧挨着的文字片
            StringBuilder text = new StringBuilder(piece.text);
            float width = piece.width;
            int j = k + 1;
            while (j < line.pieces.size()) {
                Piece next = line.pieces.get(j);
                if ((next.type != PieceType.TEXT && next.type != PieceType.SPACE) || next.style != piece.style
                        || Math.abs(line.xs[j] - (line.xs[k] + width)) > 0.01f) {
                    break;
                }
                text.append(next.text);
                width += next.width;
                j++;
            }
            drawText(cs, text.toString(), piece.style, x + line.xs[k], baseline, width);
            k = j;
        }
    }

    /**
     * 画一段文字：底色、文字（粗体用描边模拟，斜体用倾斜矩阵）、下划线、删除线
     */
    private void drawText(PDPageContentStream cs, String text, Style style, float x, float baseline, float width) throws IOException {
        if (text.isEmpty()) {
            return;
        }
        float size = renderSize(style);
        float shift = style.verticalAlign == 3 ? style.size * 0.33f : style.verticalAlign == 2 ? -style.size * 0.12f : 0;
        // 1. 底色
        if (style.background != null) {
            cs.setNonStrokingColor(style.background[0] / 255f, style.background[1] / 255f, style.background[2] / 255f);
            cs.addRect(x, baseline - style.size * descent, width, style.size * (ascent + descent));
            cs.fill();
        }
        // 2. 文字
        int[] color = style.color != null ? style.color : new int[]{0, 0, 0};
        cs.setNonStrokingColor(color[0] / 255f, color[1] / 255f, color[2] / 255f);
        cs.beginText();
        cs.setFont(font.getFont(), size);
        if (style.bold) {
            cs.setRenderingMode(RenderingMode.FILL_STROKE);
            cs.setStrokingColor(color[0] / 255f, color[1] / 255f, color[2] / 255f);
            cs.setLineWidth(size * 0.03f);
        }
        cs.setTextMatrix(new Matrix(1, 0, style.italic ? 0.2f : 0, 1, x, baseline + shift));
        cs.showText(text);
        cs.endText();
        if (style.bold) {
            cs.setRenderingMode(RenderingMode.FILL);
        }
        // 3. 下划线、删除线
        if (style.underline || style.strike) {
            cs.setStrokingColor(color[0] / 255f, color[1] / 255f, color[2] / 255f);
            cs.setLineWidth(Math.max(0.5f, size * 0.05f));
            if (style.underline) {
                float y = baseline + shift - size * 0.12f;
                cs.moveTo(x, y);
                cs.lineTo(x + width, y);
                cs.stroke();
            }
            if (style.strike) {
                float y = baseline + shift + size * 0.3f;
                cs.moveTo(x, y);
                cs.lineTo(x + width, y);
                cs.stroke();
            }
        }
    }

    // ========== 版面对象 ==========

    /**
     * 可绘制、高度固定的块
     */
    private interface Box {

        float height();

        /**
         * @param x    左边
         * @param yTop 顶边（PDF 坐标，向上为正）
         */
        void draw(PDPageContentStream cs, float x, float yTop) throws IOException;

    }

    /**
     * 正文里待分页的项：一行、分页符、表格
     */
    private interface Item {
    }

    /**
     * 分页符
     */
    private static final class BreakItem implements Item {

        /**
         * 是否硬分页符：是时总是另起一页；否（段前分页）时在页首不再另起
         */
        private final boolean hard;

        private BreakItem(boolean hard) {
            this.hard = hard;
        }

    }

    /**
     * 表格：分页时按行组放
     */
    private static final class TableItem implements Item {

        /**
         * 表格
         */
        private final TableBox table;

        private TableItem(TableBox table) {
            this.table = table;
        }

    }

    /**
     * 段落的一行，连同段前（第一行）、段后（最后一行）的间距
     */
    private final class LineItem implements Item, Box {

        /**
         * 文本行
         */
        private final Line line;
        /**
         * 行上方的间距
         */
        private final float spaceAbove;
        /**
         * 行下方的间距
         */
        private final float spaceBelow;

        private LineItem(Line line, float spaceAbove, float spaceBelow) {
            this.line = line;
            this.spaceAbove = spaceAbove;
            this.spaceBelow = spaceBelow;
        }

        @Override
        public float height() {
            return spaceAbove + line.height + spaceBelow;
        }

        @Override
        public void draw(PDPageContentStream cs, float x, float yTop) throws IOException {
            drawLine(cs, line, x, yTop - spaceAbove);
        }

    }

    /**
     * 依次排列的几行（单元格、页眉页脚里的一个段落）
     */
    private static final class StackBox implements Box {

        /**
         * 纵向排列的内容
         */
        private final List<? extends Box> boxes;

        private StackBox(List<? extends Box> boxes) {
            this.boxes = boxes;
        }

        @Override
        public float height() {
            return AjWordPdfWriter.height(boxes);
        }

        @Override
        public void draw(PDPageContentStream cs, float x, float yTop) throws IOException {
            float y = yTop;
            for (Box box : boxes) {
                box.draw(cs, x, y);
                y -= box.height();
            }
        }

    }

    /**
     * 水平偏移后的块（居中、右对齐的表格）
     */
    private static final class OffsetBox implements Box {

        /**
         * 被偏移的内容
         */
        private final Box box;
        /**
         * 水平偏移量
         */
        private final float offset;

        private OffsetBox(Box box, float offset) {
            this.box = box;
            this.offset = offset;
        }

        @Override
        public float height() {
            return box.height();
        }

        @Override
        public void draw(PDPageContentStream cs, float x, float yTop) throws IOException {
            box.draw(cs, x + offset, yTop);
        }

    }

    /**
     * 表格的几行；切开的超高行为其中一段
     */
    private static final class RowsBox implements Box {

        /**
         * 所属的表格
         */
        private final TableBox table;
        /**
         * 起始行，包含
         */
        private final int fromRow;
        /**
         * 结束行，不包含
         */
        private final int toRow;
        /**
         * 本段从 fromRow 顶边往下多少开始、本段的高度：不切开时为 0、几行的总高
         */
        private final float skip;
        /**
         * 高度
         */
        private final float height;
        /**
         * 顶边上面紧接着的行（同一页上前一段的最后一行），没有时为 -1（表格顶边或续页的切口）
         */
        private int aboveRow = -1;
        /**
         * 是否画底边：下面紧接着同一表格的行时，共用的横线由下一段画
         */
        private boolean bottomEdge = true;

        private RowsBox(TableBox table, int fromRow, int toRow) {
            this(table, fromRow, toRow, 0, table.height(fromRow, toRow));
        }

        private RowsBox(TableBox table, int fromRow, int toRow, float skip, float height) {
            this.table = table;
            this.fromRow = fromRow;
            this.toRow = toRow;
            this.skip = skip;
            this.height = height;
        }

        /**
         * 是否画到 toRow 的底边（没有在行中间切开）
         */
        private boolean reachesEnd() {
            return skip + height >= table.height(fromRow, toRow) - 0.01f;
        }

        @Override
        public float height() {
            return height;
        }

        @Override
        public void draw(PDPageContentStream cs, float x, float yTop) throws IOException {
            table.drawRows(cs, x, yTop, this);
        }

    }

    /**
     * 放在页上的块：x 相对正文区域左边，yTop 为顶边
     */
    private static final class Placed {

        /**
         * 已定位的内容
         */
        private final Box box;
        /**
         * 左侧位置
         */
        private final float x;
        /**
         * 顶部位置
         */
        private final float yTop;

        private Placed(Box box, float x, float yTop) {
            this.box = box;
            this.x = x;
            this.yTop = yTop;
        }

    }

    /**
     * 一行
     */
    private static final class Line {

        /**
         * 行的起点（相对段落左边）、可用宽度
         */
        private final float offset;
        /**
         * 可用宽度
         */
        private final float available;
        /**
         * 行内的片段
         */
        private final List<Piece> pieces = new ArrayList<>();
        /**
         * 内容宽度
         */
        private float contentWidth;
        /**
         * 各片的位置（相对段落左边），结束一行时算出
         */
        private float[] xs = new float[0];
        /**
         * 基线以上的高度
         */
        private float ascent;
        /**
         * 基线以下的高度
         */
        private float descent;
        /**
         * 行高
         */
        private float height;
        /**
         * 本行之后是否分页（硬分页符）
         */
        private boolean breakAfter;
        /**
         * 本行之前的硬分页符个数：分页符前面没有内容时记在这里，不另排一个空行
         */
        private int breaksBefore;
        /**
         * 列表符号及其位置
         */
        private Piece marker;
        /**
         * 列表标记的水平位置
         */
        private float markerX;

        private Line(float offset, float available) {
            this.offset = offset;
            this.available = available;
        }

        private void add(Piece piece) {
            pieces.add(piece);
            contentWidth += piece.width;
        }

    }

    private enum PieceType {
        TEXT, SPACE, TAB, IMAGE, PAGE_BREAK, LINE_BREAK,
        /**
         * 拆开过宽的词时插入：只用来换行，结束一行时去掉
         */
        LINE_BREAK_SOFT
    }

    /**
     * 排版的最小单位：一个中文字、一个西文词、一个空格、制表符、图片、分页符
     */
    private static final class Piece {

        /**
         * 片段类型
         */
        private PieceType type;
        /**
         * 文本内容
         */
        private final String text;
        /**
         * 文字样式
         */
        private final Style style;
        /**
         * 宽度
         */
        private final float width;
        /**
         * 高度
         */
        private float height;
        /**
         * 图片
         */
        private PDImageXObject image;

        private Piece(PieceType type, String text, Style style, float width) {
            this.type = type;
            this.text = text;
            this.style = style;
            this.width = width;
        }

        private Piece type(PieceType type) {
            this.type = type;
            return this;
        }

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
     * 文字样式里的下划线、删除线等装饰（key 对应的对象 s 为 1）是否开启
     */
    private static boolean decorated(JSONObject ts, String key) {
        JSONObject decoration = ts.getJSONObject(key);
        return decoration != null && decoration.getIntValue("s") == 1;
    }

    /**
     * RRGGBB 转成 RGB；为 null 时返回 null
     */
    private static int[] rgb(String hex) {
        if (hex == null || hex.length() != 6) {
            return null;
        }
        int value = Integer.parseInt(hex, 16);
        return new int[]{(value >> 16) & 0xFF, (value >> 8) & 0xFF, value & 0xFF};
    }

    private static float positive(Double value) {
        return value != null && value > 0 ? value.floatValue() : 0;
    }

    private static float number(JSONObject object, String key, float defaultValue) {
        Float value = object.getFloat(key);
        return value != null && value >= 0 ? value : defaultValue;
    }

    /**
     * 编号 a、b … z、aa、ab …
     */
    private static String letters(int number) {
        StringBuilder sb = new StringBuilder();
        int n = Math.max(1, number);
        while (n > 0) {
            n--;
            sb.insert(0, (char) ('a' + n % 26));
            n /= 26;
        }
        return sb.toString();
    }

    /**
     * 小写罗马数字 i、ii … ；超过 3999 时用阿拉伯数字
     */
    private static String roman(int number) {
        if (number <= 0 || number >= 4000) {
            return String.valueOf(number);
        }
        int[] values = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] symbols = {"m", "cm", "d", "cd", "c", "xc", "l", "xl", "x", "ix", "v", "iv", "i"};
        StringBuilder sb = new StringBuilder();
        int n = number;
        for (int k = 0; k < values.length; k++) {
            while (n >= values[k]) {
                sb.append(symbols[k]);
                n -= values[k];
            }
        }
        return sb.toString();
    }

}
