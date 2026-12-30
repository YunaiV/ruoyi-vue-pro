package cn.iocoder.yudao.module.report.framework.ajreport.core.word;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.RandomUtil;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Univer 文档快照（IDocumentData）里一个正文（body，或页眉、页脚的 body）的字符模型
 *
 * dataStream 的每个字符带上落在它身上的段落、分节、自定义块（图片）、文字样式、自定义区间（SDT、超链接等）的起止，
 * 填数（复制明细行、替换占位符）和写 docx 都在字符上操作，改完再按位置重建各个数组，位置不会错开。
 *
 * 结构对应 @univerjs/core 1.6.2 的 IDocumentBody：
 * 1. dataStream 里的结构字符见 DataStreamTreeTokenType：\r 段落结束、\n 分节、\b 自定义块、\f 分页、\t 制表、
 *    \u001A、\u000F 表格起止，\u001B、\u000E 行起止，\u001C、\u001D 单元格起止
 * 2. paragraphs、sectionBreaks、customBlocks 的 startIndex 指向对应的结构字符；textRuns 的 [st, ed) 左闭右开；
 *    customRanges、customDecorations 的 [startIndex, endIndex] 两端都含；tables 的 [startIndex, endIndex) 左闭右开
 * 3. renderedPageBreaks 是排版记录的软分页（\f 的位置），标在字符上随字符移动，写 docx 时不当作用户插入的分页符；
 *    其他按位置引用正文的数组（如 docx 原样块）按字符的原位置换算
 *
 * @author 芋道源码
 */
public final class AjWordDocBody {

    /**
     * 段落结束，对应 DataStreamTreeTokenType.PARAGRAPH
     */
    public static final char PARAGRAPH = '\r';
    /**
     * 分节，对应 SECTION_BREAK：正文、单元格的结尾
     */
    public static final char SECTION_BREAK = '\n';
    /**
     * 自定义块，对应 CUSTOM_BLOCK：图片等
     */
    public static final char CUSTOM_BLOCK = '\b';
    /**
     * 分页，对应 PAGE_BREAK；位置在 renderedPageBreaks 里的是软分页
     */
    public static final char PAGE_BREAK = '\f';
    /**
     * 制表符，对应 TAB
     */
    public static final char TAB = '\t';
    /**
     * 表格开始，对应 TABLE_START
     */
    public static final char TABLE_START = '\u001A';
    /**
     * 表格行开始，对应 TABLE_ROW_START
     */
    public static final char TABLE_ROW_START = '\u001B';
    /**
     * 单元格开始，对应 TABLE_CELL_START
     */
    public static final char TABLE_CELL_START = '\u001C';
    /**
     * 单元格结束，对应 TABLE_CELL_END
     */
    public static final char TABLE_CELL_END = '\u001D';
    /**
     * 表格行结束，对应 TABLE_ROW_END
     */
    public static final char TABLE_ROW_END = '\u000E';
    /**
     * 表格结束，对应 TABLE_END
     */
    public static final char TABLE_END = '\u000F';

    /**
     * 按字符重建的数组；其余数组按原位置换算，见 {@link #toJSON()}
     */
    private static final Set<String> REBUILT_KEYS = new HashSet<>(Arrays.asList("dataStream", "textRuns", "paragraphs",
            "sectionBreaks", "customBlocks", "tables", "customRanges", "customDecorations", "renderedPageBreaks"));
    /**
     * 其余数组里表示位置的字段
     */
    private static final List<String> INDEX_KEYS = Arrays.asList("startIndex", "endIndex", "start", "end", "st", "ed");
    /**
     * 页码等文档域的区间：customRanges 的 rangeType（CustomRangeType.CUSTOM）、properties.yudaoBlockKind
     */
    static final int RANGE_TYPE_CUSTOM = 5;
    /**
     * 自定义区间类型：文档域
     */
    static final String DOC_FIELD_KIND = "docField";

    /**
     * 一个字符及落在它身上的结构
     */
    static final class Ch {

        /**
         * 字符本身，含段落、表格等结构控制符
         */
        char c;
        /**
         * 所在的文字样式段（原 textRun 去掉 st、ed），连续的同一段重建为一个 textRun；null 表示没有样式
         */
        JSONObject run;
        /**
         * 段落（c 为 \r）、分节（\n）、自定义块（\b）
         */
        JSONObject paragraph;
        /**
         * 分节符配置
         */
        JSONObject sectionBreak;
        /**
         * 自定义块配置
         */
        JSONObject customBlock;
        /**
         * 表格编号（c 为表格开始）
         */
        String tableId;
        /**
         * 从这个字符开始、到这个字符结束的自定义区间与装饰
         */
        List<JSONObject> rangeStarts;
        /**
         * 在此处结束的自定义区间
         */
        List<JSONObject> rangeEnds;
        /**
         * 在此处开始的装饰
         */
        List<JSONObject> decorationStarts;
        /**
         * 在此处结束的装饰
         */
        List<JSONObject> decorationEnds;
        /**
         * 在原 dataStream 里的位置；新生成的字符为 -1
         */
        int origin = -1;
        /**
         * 是否填数生成的字符：已替换成数据的文字不再当作占位符解析
         */
        boolean generated;
        /**
         * 是否排版记录的软分页（c 为 \f，位置在 body.renderedPageBreaks 里）：导出时不当作用户插入的分页符
         */
        boolean softPageBreak;

        Ch(char c) {
            this.c = c;
        }

    }

    /**
     * 原 body：重建时保留未识别的字段
     */
    private final JSONObject source;
    /**
     * 原 dataStream 的长度
     */
    private final int originLength;
    /**
     * 当前的字符，按 dataStream 的顺序；填数、导入时直接增删
     */
    final List<Ch> chars;

    private AjWordDocBody(JSONObject source, int originLength, List<Ch> chars) {
        this.source = source;
        this.originLength = originLength;
        this.chars = chars;
    }

    /**
     * 新建空正文，供导入 docx 时逐个追加字符
     */
    public static AjWordDocBody create() {
        return new AjWordDocBody(new JSONObject(), 0, new ArrayList<>());
    }

    /**
     * 解析正文
     *
     * @param body IDocumentBody；为 null 时按空正文处理
     */
    public static AjWordDocBody parse(JSONObject body) {
        JSONObject source = body != null ? body : new JSONObject();
        String stream = source.getString("dataStream") != null ? source.getString("dataStream") : "";
        List<Ch> chars = new ArrayList<>(stream.length());
        for (int i = 0; i < stream.length(); i++) {
            Ch ch = new Ch(stream.charAt(i));
            ch.origin = i;
            chars.add(ch);
        }
        AjWordDocBody result = new AjWordDocBody(source, stream.length(), chars);
        // 1. 文字样式：同一段的字符共用一个样式对象
        for (JSONObject run : objects(source, "textRuns")) {
            JSONObject style = new JSONObject(run);
            style.remove("st");
            style.remove("ed");
            int st = Math.max(0, run.getIntValue("st"));
            int ed = Math.min(chars.size(), run.getIntValue("ed"));
            for (int i = st; i < ed; i++) {
                chars.get(i).run = style;
            }
        }
        // 1.1 软分页：IDocumentBody.renderedPageBreaks 记录的 \f 位置，随字符移动
        JSONArray renderedPageBreaks = source.getJSONArray("renderedPageBreaks");
        if (renderedPageBreaks != null) {
            for (Object offset : renderedPageBreaks) {
                Ch ch = offset instanceof Number ? result.at(((Number) offset).intValue()) : null;
                if (ch != null && ch.c == PAGE_BREAK) {
                    ch.softPageBreak = true;
                }
            }
        }
        // 2. 段落、分节、自定义块、表格：挂在 startIndex 指向的字符上
        for (JSONObject paragraph : objects(source, "paragraphs")) {
            Ch ch = result.at(paragraph.getIntValue("startIndex"));
            if (ch != null) {
                ch.paragraph = paragraph;
            }
        }
        for (JSONObject sectionBreak : objects(source, "sectionBreaks")) {
            Ch ch = result.at(sectionBreak.getIntValue("startIndex"));
            if (ch != null) {
                ch.sectionBreak = sectionBreak;
            }
        }
        for (JSONObject block : objects(source, "customBlocks")) {
            Ch ch = result.at(block.getIntValue("startIndex"));
            if (ch != null) {
                ch.customBlock = block;
            }
        }
        for (JSONObject table : objects(source, "tables")) {
            Ch ch = result.at(table.getIntValue("startIndex"));
            if (ch != null && ch.c == TABLE_START) {
                ch.tableId = table.getString("tableId");
            }
        }
        // 3. 自定义区间、装饰：两端都含，起止挂在对应的字符上
        for (JSONObject range : objects(source, "customRanges")) {
            // 文档域（页码等）的起止缺失、不是整数时不挂，区间里的文字按普通文字处理；避免缺失时默认为 0、小数被截断后误认成域
            if (isDocField(range) && !(isIndex(range.get("startIndex")) && isIndex(range.get("endIndex")))) {
                continue;
            }
            Ch start = result.at(range.getIntValue("startIndex"));
            Ch end = result.at(range.getIntValue("endIndex"));
            if (start != null && end != null) {
                start.rangeStarts = add(start.rangeStarts, range);
                end.rangeEnds = add(end.rangeEnds, range);
            }
        }
        for (JSONObject decoration : objects(source, "customDecorations")) {
            Ch start = result.at(decoration.getIntValue("startIndex"));
            Ch end = result.at(decoration.getIntValue("endIndex"));
            if (start != null && end != null) {
                start.decorationStarts = add(start.decorationStarts, decoration);
                end.decorationEnds = add(end.decorationEnds, decoration);
            }
        }
        return result;
    }

    /**
     * 按字符重建 IDocumentBody
     */
    public JSONObject toJSON() {
        // 1. 逐个字符写出 dataStream，同时记下各结构的新位置
        StringBuilder stream = new StringBuilder(chars.size());
        JSONArray textRuns = new JSONArray();
        JSONArray paragraphs = new JSONArray();
        JSONArray sectionBreaks = new JSONArray();
        JSONArray customBlocks = new JSONArray();
        JSONArray tables = new JSONArray();
        Map<JSONObject, Integer> rangeStartIndexes = new IdentityHashMap<>();
        Map<JSONObject, Integer> rangeEndIndexes = new IdentityHashMap<>();
        List<JSONObject> rangeOrder = new ArrayList<>();
        Map<JSONObject, Integer> decorationStartIndexes = new IdentityHashMap<>();
        Map<JSONObject, Integer> decorationEndIndexes = new IdentityHashMap<>();
        List<JSONObject> decorationOrder = new ArrayList<>();
        Deque<Object[]> tableStack = new ArrayDeque<>();
        JSONObject currentRun = null;
        int runStart = 0;
        for (int i = 0; i < chars.size(); i++) {
            Ch ch = chars.get(i);
            stream.append(ch.c);
            // 1.1 文字样式：连续的同一段合成一个 textRun
            if (ch.run != currentRun) {
                addRun(textRuns, currentRun, runStart, i);
                currentRun = ch.run;
                runStart = i;
            }
            // 1.2 段落、分节、自定义块
            if (ch.paragraph != null) {
                ch.paragraph.put("startIndex", i);
                paragraphs.add(ch.paragraph);
            }
            if (ch.sectionBreak != null) {
                ch.sectionBreak.put("startIndex", i);
                sectionBreaks.add(ch.sectionBreak);
            }
            if (ch.customBlock != null) {
                ch.customBlock.put("startIndex", i);
                customBlocks.add(ch.customBlock);
            }
            // 1.3 表格：开始入栈、结束出栈，endIndex 不含
            if (ch.c == TABLE_START) {
                tableStack.push(new Object[]{ch.tableId, i});
            } else if (ch.c == TABLE_END && !tableStack.isEmpty()) {
                Object[] start = tableStack.pop();
                if (start[0] != null) {
                    tables.add(new JSONObject().fluentPut("startIndex", start[1]).fluentPut("endIndex", i + 1)
                            .fluentPut("tableId", start[0]));
                }
            }
            // 1.4 自定义区间、装饰
            collect(ch.rangeStarts, rangeStartIndexes, rangeOrder, i);
            collect(ch.rangeEnds, rangeEndIndexes, null, i);
            collect(ch.decorationStarts, decorationStartIndexes, decorationOrder, i);
            collect(ch.decorationEnds, decorationEndIndexes, null, i);
        }
        addRun(textRuns, currentRun, runStart, chars.size());
        JSONArray renderedPageBreaks = new JSONArray();
        for (int i = 0; i < chars.size(); i++) {
            if (chars.get(i).softPageBreak && chars.get(i).c == PAGE_BREAK) {
                renderedPageBreaks.add(i);
            }
        }
        tables.sort(Comparator.comparingInt(table -> ((JSONObject) table).getIntValue("startIndex")));

        // 2. 组装：保留未识别的字段，按位置引用正文的其他数组换算到新位置
        JSONObject body = new JSONObject();
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            if (!REBUILT_KEYS.contains(entry.getKey())) {
                body.put(entry.getKey(), remapIndexes(entry.getValue()));
            }
        }
        body.put("dataStream", stream.toString());
        body.put("textRuns", textRuns);
        body.put("paragraphs", paragraphs);
        body.put("sectionBreaks", sectionBreaks);
        putIfNotEmpty(body, "customBlocks", customBlocks);
        putIfNotEmpty(body, "tables", tables);
        putIfNotEmpty(body, "customRanges", spans(rangeOrder, rangeStartIndexes, rangeEndIndexes));
        putIfNotEmpty(body, "customDecorations", spans(decorationOrder, decorationStartIndexes, decorationEndIndexes));
        putIfNotEmpty(body, "renderedPageBreaks", renderedPageBreaks);
        return body;
    }

    // ========== 编辑 ==========

    /**
     * 当前正文的文字（含结构字符），位置与 {@link #chars} 一致
     */
    public String text() {
        StringBuilder sb = new StringBuilder(chars.size());
        for (Ch ch : chars) {
            sb.append(ch.c);
        }
        return sb.toString();
    }

    /**
     * 把 [start, end) 的字符换成文字：新字符沿用第一个字符的样式，标记为填数生成；
     * 落在被换掉的字符上的区间起止移到新文字的首尾（换成空文字时移到相邻字符，区间变空时在重建时丢弃）
     *
     * @return 长度变化
     */
    int replace(int start, int end, String text) {
        // 1. 新字符：沿用被换掉的第一个字符的样式，标记为填数生成
        List<Ch> removed = new ArrayList<>(chars.subList(start, end));
        JSONObject run = removed.isEmpty() ? null : removed.get(0).run;
        List<Ch> inserted = new ArrayList<>(text.length());
        for (int i = 0; i < text.length(); i++) {
            Ch ch = new Ch(text.charAt(i));
            ch.run = run;
            ch.generated = true;
            inserted.add(ch);
        }
        // 2. 区间起止：开始移到第一个新字符（没有时为后一个字符），结束移到最后一个新字符（没有时为前一个字符）
        Ch first = !inserted.isEmpty() ? inserted.get(0) : at(end);
        Ch last = !inserted.isEmpty() ? inserted.get(inserted.size() - 1) : at(start - 1);
        for (Ch ch : removed) {
            if (first != null) {
                first.rangeStarts = addAll(first.rangeStarts, ch.rangeStarts);
                first.decorationStarts = addAll(first.decorationStarts, ch.decorationStarts);
            }
            if (last != null) {
                last.rangeEnds = addAll(last.rangeEnds, ch.rangeEnds);
                last.decorationEnds = addAll(last.decorationEnds, ch.decorationEnds);
            }
        }
        // 3. 替换
        chars.subList(start, end).clear();
        chars.addAll(start, inserted);
        return inserted.size() - removed.size();
    }

    /**
     * 删除 [start, end) 的字符及其上的结构（区间整体落在其中的随之删除）
     */
    void remove(int start, int end) {
        // 1. 记下起点在删除范围里的区间
        Set<JSONObject> removedStarts = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Ch ch : chars.subList(start, end)) {
            if (ch.rangeStarts != null) {
                removedStarts.addAll(ch.rangeStarts);
            }
        }
        // 2. 删除字符
        chars.subList(start, end).clear();
        // 3. 起点被删、终点在外面的区间：终点一并去掉，重建时不再输出
        for (Ch ch : chars) {
            if (ch.rangeEnds != null) {
                ch.rangeEnds.removeIf(removedStarts::contains);
            }
        }
    }

    /**
     * 复制 [start, end) 的字符：段落、分节换新编号，自定义区间换新编号（起止仍成对），图片块换新编号并复制图片
     *
     * @param drawings 文档的 drawings：复制图片块时同时复制对应的图片；可为 null
     */
    List<Ch> copy(int start, int end, JSONObject drawings) {
        // 同一个区间的起止共用一个副本，起止仍成对
        Map<JSONObject, JSONObject> rangeCopies = new IdentityHashMap<>();
        List<Ch> result = new ArrayList<>(end - start);
        for (Ch source : chars.subList(start, end)) {
            // 1. 字符本身：样式段共用，原位置、填数标记、软分页照搬
            Ch ch = new Ch(source.c);
            ch.run = source.run;
            ch.origin = source.origin;
            ch.generated = source.generated;
            ch.softPageBreak = source.softPageBreak;
            ch.tableId = source.tableId;
            // 2. 段落、分节：换新编号
            if (source.paragraph != null) {
                ch.paragraph = source.paragraph.clone();
                ch.paragraph.put("paragraphId", newId("p_"));
            }
            if (source.sectionBreak != null) {
                ch.sectionBreak = source.sectionBreak.clone();
                ch.sectionBreak.put("sectionId", newId("s_"));
            }
            // 3. 图片块：换新编号，并复制对应的图片
            if (source.customBlock != null) {
                ch.customBlock = source.customBlock.clone();
                String blockId = newId("img_");
                JSONObject drawing = drawings != null ? drawings.getJSONObject(source.customBlock.getString("blockId")) : null;
                if (drawing != null) {
                    drawings.put(blockId, drawing.clone().fluentPut("drawingId", blockId));
                }
                ch.customBlock.put("blockId", blockId);
            }
            // 4. 自定义区间、装饰：换新编号
            ch.rangeStarts = copyRanges(source.rangeStarts, rangeCopies);
            ch.rangeEnds = copyRanges(source.rangeEnds, rangeCopies);
            ch.decorationStarts = copyRanges(source.decorationStarts, rangeCopies);
            ch.decorationEnds = copyRanges(source.decorationEnds, rangeCopies);
            result.add(ch);
        }
        return result;
    }

    // ========== 追加（导入 docx 用） ==========

    /**
     * 追加文字
     *
     * @param run 文字样式段（IDocumentBody 的 textRun 去掉 st、ed，含 ts）；连续追加同一个对象会合成一个 textRun
     */
    public void appendText(String text, JSONObject run) {
        for (int i = 0; i < text.length(); i++) {
            Ch ch = new Ch(text.charAt(i));
            ch.run = run;
            chars.add(ch);
        }
    }

    /**
     * 追加一个结构字符，返回它，调用方可再挂段落、分节、自定义块等
     */
    public Ch appendChar(char c, JSONObject run) {
        Ch ch = new Ch(c);
        ch.run = run;
        chars.add(ch);
        return ch;
    }

    /**
     * 给 [start, end]（两端都含）挂上自定义区间，如导入的超链接、内容控件
     */
    void markRange(int start, int end, JSONObject range) {
        if (start < 0 || end < start || end >= chars.size()) {
            return;
        }
        chars.get(start).rangeStarts = add(chars.get(start).rangeStarts, range);
        chars.get(end).rangeEnds = add(chars.get(end).rangeEnds, range);
    }

    /**
     * 字符个数，即 dataStream 的长度
     */
    public int length() {
        return chars.size();
    }

    // ========== 表格结构 ==========

    /**
     * 表格开始字符的位置
     *
     * @return 找不到时为 -1
     */
    int findTable(String tableId) {
        for (int i = 0; i < chars.size(); i++) {
            Ch ch = chars.get(i);
            if (ch.c == TABLE_START && ObjUtil.equals(ch.tableId, tableId)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 表格的各行（不含嵌套表格的行），同 yudao-univer 的 parseTableRowsInStream
     *
     * @param tableStart 表格开始字符的位置
     * @return 每行 [行开始字符的位置, 行结束字符的位置]
     */
    List<int[]> rows(int tableStart) {
        return children(tableStart, TABLE_START, TABLE_END, TABLE_ROW_START, TABLE_ROW_END);
    }

    /**
     * 行里的各单元格
     *
     * @param rowStart 行开始字符的位置
     * @return 每个单元格 [单元格开始字符的位置, 单元格结束字符的位置]
     */
    List<int[]> cells(int rowStart) {
        return children(rowStart, TABLE_ROW_START, TABLE_ROW_END, TABLE_CELL_START, TABLE_CELL_END);
    }

    /**
     * 在 open 处开始的容器（表格、行）里，找出直接一层的子项（行、单元格）；更深的嵌套表格跳过
     */
    private List<int[]> children(int open, char openChar, char closeChar, char childStart, char childEnd) {
        List<int[]> result = new ArrayList<>();
        int tableDepth = 0; // 嵌套表格的层数：大于 0 时在嵌套表格里，其中的行、单元格不算
        int start = -1;
        for (int i = open + 1; i < chars.size(); i++) {
            char c = chars.get(i).c;
            // 1. 嵌套表格：进出时计层数；本层表格结束时停止
            if (c == TABLE_START) {
                tableDepth++;
            } else if (c == TABLE_END) {
                if (tableDepth == 0) {
                    break;
                }
                tableDepth--;
            // 2. 找单元格时，本行结束即停止
            } else if (tableDepth == 0 && openChar == TABLE_ROW_START && c == closeChar) {
                break;
            // 3. 本层的子项：记下开始，遇到结束时成对写入
            } else if (tableDepth == 0 && c == childStart && start < 0) {
                start = i;
            } else if (tableDepth == 0 && c == childEnd && start >= 0) {
                result.add(new int[]{start, i});
                start = -1;
            }
        }
        return result;
    }

    // ========== 工具 ==========

    Ch at(int index) {
        return index >= 0 && index < chars.size() ? chars.get(index) : null;
    }

    /**
     * 新的编号：前缀加 8 位随机串（如段落 p_、分节 s_、区间 r_）
     */
    static String newId(String prefix) {
        return prefix + RandomUtil.randomString(8);
    }

    /**
     * 取 JSON 对象里的对象数组，跳过不是对象的元素；不是数组、为 null 时返回空列表
     */
    static List<JSONObject> objects(JSONObject object, String key) {
        // 1. 不是数组：空列表
        Object value = object != null ? object.get(key) : null;
        if (!(value instanceof List)) {
            return Collections.emptyList();
        }
        // 2. 只取对象元素
        List<JSONObject> result = new ArrayList<>();
        for (Object item : (List<?>) value) {
            if (item instanceof JSONObject) {
                result.add((JSONObject) item);
            }
        }
        return result;
    }

    /**
     * 是否页码等文档域的区间：rangeType 为 5，properties.yudaoBlockKind 为 docField
     */
    static boolean isDocField(JSONObject range) {
        if (range.getIntValue("rangeType", -1) != RANGE_TYPE_CUSTOM) {
            return false;
        }
        JSONObject properties = range.get("properties") instanceof JSONObject ? range.getJSONObject("properties") : null;
        return properties != null && DOC_FIELD_KIND.equals(properties.getString("yudaoBlockKind"));
    }

    /**
     * 位置是否为 int 范围内的整数数值；缺失、不是数值、带小数时不是
     */
    private static boolean isIndex(Object value) {
        if (!(value instanceof Number)) {
            return false;
        }
        try {
            new BigDecimal(value.toString()).intValueExact();
            return true;
        } catch (ArithmeticException | NumberFormatException ex) {
            return false;
        }
    }

    private static List<JSONObject> add(List<JSONObject> list, JSONObject item) {
        List<JSONObject> result = list != null ? list : new ArrayList<>(1);
        result.add(item);
        return result;
    }

    private static List<JSONObject> addAll(List<JSONObject> list, List<JSONObject> items) {
        if (items == null || items.isEmpty()) {
            return list;
        }
        List<JSONObject> result = list != null ? list : new ArrayList<>(items.size());
        result.addAll(items);
        return result;
    }

    /**
     * 复制一个字符上的区间（起点或终点），复制一段字符时用；copies 保证同一区间的起点、终点指向同一份副本
     */
    private static List<JSONObject> copyRanges(List<JSONObject> ranges, Map<JSONObject, JSONObject> copies) {
        if (ranges == null) {
            return null;
        }
        List<JSONObject> result = new ArrayList<>(ranges.size());
        for (JSONObject range : ranges) {
            // 同一个区间只复制一次（起点、终点各遇到一次）；区间换 rangeId，装饰换 id
            result.add(copies.computeIfAbsent(range, key -> {
                JSONObject copy = key.clone();
                if (copy.containsKey("rangeId")) {
                    copy.put("rangeId", newId("r_"));
                }
                if (copy.containsKey("id")) {
                    copy.put("id", newId("d_"));
                }
                return copy;
            }));
        }
        return result;
    }

    /**
     * 重建 textRuns 时追加一段 [st, ed)：样式为 null 或区间为空时不写
     */
    private static void addRun(JSONArray textRuns, JSONObject run, int st, int ed) {
        if (run != null && ed > st) {
            textRuns.add(new JSONObject(run).fluentPut("st", st).fluentPut("ed", ed));
        }
    }

    /**
     * 重建时记下区间、装饰的起点或终点位置
     *
     * @param items   落在该字符上的区间（起点或终点）
     * @param indexes 区间 → 位置；同一区间只记第一次
     * @param order   记起点时传入，按第一次出现的顺序收集区间；记终点时为 null
     * @param index   字符的新位置
     */
    private static void collect(List<JSONObject> items, Map<JSONObject, Integer> indexes, List<JSONObject> order, int index) {
        if (items == null) {
            return;
        }
        for (JSONObject item : items) {
            // 起点：第一次出现时按顺序收集；位置只取第一次
            if (!indexes.containsKey(item) && order != null) {
                order.add(item);
            }
            indexes.putIfAbsent(item, index);
        }
    }

    /**
     * 起止都还在、且起点不在终点之后的区间，写入新位置
     */
    private static JSONArray spans(List<JSONObject> order, Map<JSONObject, Integer> starts, Map<JSONObject, Integer> ends) {
        JSONArray result = new JSONArray();
        for (JSONObject item : order) {
            Integer start = starts.get(item);
            Integer end = ends.get(item);
            if (start != null && end != null && start <= end) {
                item.put("startIndex", start);
                item.put("endIndex", end);
                result.add(item);
            }
        }
        return result;
    }

    /**
     * 重建出的数组不为空时才写回 body（空数组不写）
     */
    private static void putIfNotEmpty(JSONObject body, String key, JSONArray array) {
        if (!array.isEmpty()) {
            body.put(key, array);
        }
    }

    /**
     * 超链接地址是否可以保留：协议同宿主 JsoupXssCleaner 的 relaxed 白名单里 a 标签的 href（http、https、ftp、mailto），
     * 以及文档内书签（#名称）；其余（javascript:、file:、相对地址等）按普通文字处理
     */
    static boolean isSafeLink(String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        // 1. 文档内书签：# 后要有名称
        if (url.startsWith("#")) {
            return url.length() > 1;
        }
        // 2. 外部地址：协议不区分大小写
        String lower = url.toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("ftp://") || lower.startsWith("mailto:");
    }

    /**
     * 其他按位置引用正文的数组：原位置换算到新位置；原字符被删除时取其后第一个保留的字符
     */
    private Object remapIndexes(Object value) {
        // 1. 不是数组、或正文本来就空：原样
        if (!(value instanceof List) || chars.isEmpty() && originLength == 0) {
            return value;
        }
        // 2. 逐个元素换算位置字段；不是对象的元素原样；位置映射用到时才建
        int[] mapping = null;
        JSONArray result = new JSONArray();
        for (Object item : (List<?>) value) {
            if (!(item instanceof JSONObject)) {
                result.add(item);
                continue;
            }
            JSONObject copy = new JSONObject((JSONObject) item);
            for (String key : INDEX_KEYS) {
                if (copy.get(key) instanceof Number) {
                    mapping = mapping != null ? mapping : buildOriginMapping();
                    int old = Math.max(0, Math.min(originLength, copy.getIntValue(key)));
                    copy.put(key, mapping[old]);
                }
            }
            result.add(copy);
        }
        return result;
    }

    /**
     * 原位置 → 新位置的映射，下标 0 ~ originLength（originLength 映射到正文末尾）
     */
    private int[] buildOriginMapping() {
        // 1. 还保留的原字符：取它的新位置（复制出的多份取第一份）
        int[] mapping = new int[originLength + 1];
        Arrays.fill(mapping, -1);
        for (int i = 0; i < chars.size(); i++) {
            int origin = chars.get(i).origin;
            if (origin >= 0 && origin < originLength && mapping[origin] < 0) {
                mapping[origin] = i;
            }
        }
        // 2. 被删除的原字符：取其后第一个保留的字符
        mapping[originLength] = chars.size();
        for (int i = originLength - 1; i >= 0; i--) {
            if (mapping[i] < 0) {
                mapping[i] = mapping[i + 1];
            }
        }
        return mapping;
    }

}
