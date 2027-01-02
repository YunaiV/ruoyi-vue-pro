package cn.iocoder.yudao.module.report.framework.ajreport.core.word;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_WORD_TEMPLATE_UNSUPPORTED;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordDocBody.*;

/**
 * 把数据集数据填进 Word 模板快照（Univer IDocumentData），得到预览快照；导出 docx 写的也是同一份结果（D07、D08）
 *
 * 模板合同同 yudao-univer docs 的 fillDatasetIntoDocSnapshot（doc-sdt-utils.ts），按同样的顺序处理：
 * 1. 明细行：模板元数据（resources 里名为 {@value #TEMPLATE_RESOURCE} 的资源，见 types/doc-sdt.ts 的 IDocTemplateMetadata）
 *    的 tableRowLoops，键为「表格编号:行号」，按 listKey 数据集的每行数据复制该行；
 *    repeatHeaderRow（默认是）把明细行上面的行设为跨页重复的表头（w:tblHeader），为 false 时这些行都不是表头；没有数据时按 emptyStrategy 处理：
 *    keep-blank（默认）留一行、占位符填空，placeholder 留一行、第一格写 emptyPlaceholderText（默认「暂无明细数据」）、其余格清空，
 *    remove 删掉该行（表格只有这一行时按 keep-blank）。同一表格的多个明细行从下往上展开，行号都按模板里的行
 * 2. SDT 控件（customRanges 里 rangeType 为 2）：按 properties.bindingPath、dataBinding.xpath、tag 依次取绑定路径，写入值
 * 3. 行内占位符 #{数据集编码.字段} 或 ${数据集编码.字段}：正文、表格、页眉、页脚
 * 占位符的值：明细行里 listKey 数据集、不带数据集的字段（${name}、#{_index}）取当前行（_index 为从 1 开始的行号），没有数据时整行为空文字；
 * 其他数据集取第一行；数据集没有数据或字段为空时为空文字。
 * 字段路径同 yudao-univer 的 resolvePathValue：先按完整的字段名（列名可以带点号），再按 a.b、a[0].b 逐层取对象属性、数组元素
 *
 * 与 yudao-univer 的差异（服务端按显式配置生成，不做推断）：
 * 1. 只认显式配置的明细行，不按数据是否为数组推断（D07「服务端应只认显式的 listKey」）；明细行里 #{#数据集.字段} 同 #{数据集.字段}，
 *    明细行外不支持段落循环（#{#数据集.字段}）、visibleIf 条件显示、表格公式，这些写法原样保留
 * 2. 明细行整行复制：单元格里的多个段落、各段文字样式、SDT、图片都保留（yudao-univer 只保留每格第一段的样式，丢掉行内的 SDT）
 * 3. 占位符引用的数据集没有取数（不在报表登记的数据集里）时原样保留（明细行没有数据的空行除外）；取了数但没有值时写空文字（yudao-univer 保留占位符）；
 *    明细行外不带数据集的 ${字段} 原样保留（数据都是数据集的数据行，没有 yudao-univer 的根级标量）
 * 4. SDT 只写文本类（text、richText、number、date、dropDownList、comboBox），复选框、单选等原样保留；值同 formatSdtDisplayText：
 *    去掉首尾空白，下拉显示选项文字、sdtValue 为选项值，日期按 date.format 显示、date.fullDate 为值的前 10 位；
 *    值为空时连同控件一起去掉，不显示占位提示
 * 5. 数据里的换行拆成段落（沿用所在段落的格式），其他控制字符去掉
 * 6. 明细行含跨行合并的单元格、或嵌套表格时拒绝（AJ_WORD_TEMPLATE_UNSUPPORTED），不猜测合并怎么延伸
 * 7. 生成结果去掉模板元数据（明细已展开，再填一次会重复展开；示例数据不随结果输出）
 * 8. 数据按数据集取数的结果传入：每个数据集是数据行的列表（为 null 的行跳过），明细行外的占位符取第一行；
 *    yudao-univer 按对象路径取值（数据集为数组时，#{数据集.字段} 取不到值、原样保留）
 *
 * @author 芋道源码
 */
public final class AjWordSnapshotFiller {

    /**
     * 模板元数据的资源名，同 yudao-univer 的 YUDAO_DOCS_TEMPLATE_RESOURCE
     */
    public static final String TEMPLATE_RESOURCE = "YUDAO_DOCS_TEMPLATE_RESOURCE";

    /**
     * 行内占位符，同 yudao-univer 的 INLINE_VALUE_TOKEN_RE：#{路径} 或 ${路径}，路径由字母、数字、_ . [ ] - 组成；
     * 路径前可带 #（#{#数据集.字段}，同 ANY_DATASET_DOT_TOKEN_RE），只在明细行里按同样的路径取值，明细行外原样保留（不支持段落循环）。
     * group(1) 为可选的 #，group(2) 为路径
     */
    static final Pattern TOKEN = Pattern.compile("[$#]\\{(#?)([\\p{L}\\p{N}_.\\[\\]-]+)}");

    /**
     * 日期值的开头，同 yudao-univer 的 formatIsoDateByPattern
     */
    private static final Pattern DATE = Pattern.compile("^(\\d{4})[-/年](\\d{1,2})[-/月](\\d{1,2})");

    /**
     * SDT 的 rangeType，见 CustomRangeType
     */
    static final int RANGE_TYPE_SDT = 2;

    /**
     * 写入值的 SDT 类型；其他类型（复选框、单选、多选、图片等）原样保留
     */
    private static final Set<String> TEXT_SDT_KINDS = new HashSet<>(Arrays.asList("text", "richText", "number", "date",
            "dropDownList", "comboBox"));

    /**
     * 明细行没有数据时的处理（模板元数据 tableRowLoops 的 emptyStrategy）：留一行、占位符填空（默认）
     */
    private static final String EMPTY_KEEP_BLANK = "keep-blank";
    /**
     * 明细行没有数据时删掉该行（表格只有这一行时按 {@link #EMPTY_KEEP_BLANK}）
     */
    private static final String EMPTY_REMOVE = "remove";
    /**
     * 明细行没有数据时留一行，第一格写 emptyPlaceholderText，其余格清空
     */
    private static final String EMPTY_PLACEHOLDER = "placeholder";
    /**
     * emptyPlaceholderText 没配置时的提示文字
     */
    private static final String DEFAULT_PLACEHOLDER = "暂无明细数据";

    /**
     * 数据：key 为数据集编码，value 为数据行；没有取数的数据集不在其中
     */
    private final Map<String, List<JSONObject>> data;
    /**
     * 文档的 drawings：复制明细行里的图片时一并复制
     */
    private JSONObject drawings;
    /**
     * 已写入值的 SDT，避免整篇处理时重复写
     */
    private final Set<JSONObject> filledRanges = Collections.newSetFromMap(new IdentityHashMap<>());
    /**
     * 明细行展开时被替换掉的图片块编号：展开完如果正文里不再引用，删掉对应的图片
     */
    private final Set<String> droppedBlockIds = new HashSet<>();

    private AjWordSnapshotFiller(Map<String, List<JSONObject>> data) {
        this.data = data;
    }

    /**
     * 模板引用的数据集编码：占位符、SDT 绑定路径、明细行的 listKey，按出现顺序
     */
    public static Set<String> collectSetCodes(JSONObject snapshot) {
        Set<String> result = new LinkedHashSet<>();
        Map<String, JSONObject> loops = readLoops(snapshot);
        for (JSONObject body : bodies(snapshot)) {
            // #{#数据集.字段} 只在已配置的明细行里解析；其他位置原样显示，不为它取数
            List<int[]> loopRows = body == snapshot.get("body") ? loopRows(body, loops) : Collections.<int[]>emptyList();
            Matcher matcher = TOKEN.matcher(StrUtil.nullToEmpty(body.getString("dataStream")));
            while (matcher.find()) {
                if (matcher.group(1).isEmpty() || inRows(loopRows, matcher.start())) {
                    addSetCode(result, matcher.group(2));
                }
            }
            for (JSONObject range : objects(body, "customRanges")) {
                if (range.getIntValue("rangeType", -1) == RANGE_TYPE_SDT) {
                    addSetCode(result, sdtBindingPath(range));
                }
            }
        }
        for (JSONObject loop : readLoops(snapshot).values()) {
            if (StrUtil.isNotEmpty(loop.getString("listKey"))) {
                result.add(loop.getString("listKey"));
            }
        }
        return result;
    }

    /**
     * 填数：直接修改并返回传入的快照
     *
     * @param snapshot 模板快照，调用方每次传入新解析的对象
     * @param data     数据，key 为数据集编码；只填其中有的数据集
     * @return 填好数据的快照
     */
    public static JSONObject fill(JSONObject snapshot, Map<String, List<JSONObject>> data) {
        // 为 null 的数据行跳过：不当作「没有数据」，也不让明细行外取第一行时出错
        Map<String, List<JSONObject>> rows = new HashMap<>();
        for (Map.Entry<String, List<JSONObject>> entry : data.entrySet()) {
            List<JSONObject> items = new ArrayList<>();
            if (entry.getValue() != null) {
                for (JSONObject item : entry.getValue()) {
                    if (item != null) {
                        items.add(item);
                    }
                }
            }
            rows.put(entry.getKey(), items);
        }
        return new AjWordSnapshotFiller(rows).doFill(snapshot);
    }

    /**
     * 填数的主流程：正文先展开明细行再写 SDT、占位符，页眉页脚只写 SDT、占位符，最后去掉不再引用的图片和模板元数据
     */
    private JSONObject doFill(JSONObject snapshot) {
        drawings = snapshot.getJSONObject("drawings");
        Map<String, JSONObject> loops = readLoops(snapshot);
        // 1. 正文：先展开明细行，再写 SDT、行内占位符
        AjWordDocBody body = AjWordDocBody.parse(snapshot.getJSONObject("body"));
        expandLoops(body, snapshot.getJSONObject("tableSource"), loops);
        fillRegion(body, 0, body.length(), null);
        if (snapshot.get("body") != null) {
            snapshot.put("body", body.toJSON());
        }
        // 2. 页眉、页脚：写 SDT、行内占位符
        for (String key : Arrays.asList("headers", "footers")) {
            JSONObject stories = snapshot.getJSONObject(key);
            if (stories == null) {
                continue;
            }
            for (Object story : stories.values()) {
                if (story instanceof JSONObject && ((JSONObject) story).get("body") instanceof JSONObject) {
                    AjWordDocBody storyBody = AjWordDocBody.parse(((JSONObject) story).getJSONObject("body"));
                    fillRegion(storyBody, 0, storyBody.length(), null);
                    ((JSONObject) story).put("body", storyBody.toJSON());
                }
            }
        }
        // 3. 收尾：去掉不再引用的图片、模板元数据
        removeDroppedDrawings(snapshot);
        removeTemplateResource(snapshot);
        return snapshot;
    }

    // ========== 明细行 ==========

    /**
     * 按表格分组，同一表格从下往上展开，模板里的行号不受前面展开的影响
     */
    private void expandLoops(AjWordDocBody body, JSONObject tableSource, Map<String, JSONObject> loops) {
        Map<String, TreeMap<Integer, JSONObject>> byTable = new LinkedHashMap<>();
        for (JSONObject loop : loops.values()) {
            String tableId = loop.getString("tableId");
            Integer rowIndex = loop.getInteger("rowIndex");
            if (StrUtil.isNotEmpty(tableId) && rowIndex != null && rowIndex >= 0 && StrUtil.isNotEmpty(loop.getString("listKey"))) {
                byTable.computeIfAbsent(tableId, key -> new TreeMap<>(Comparator.reverseOrder())).put(rowIndex, loop);
            }
        }
        for (Map.Entry<String, TreeMap<Integer, JSONObject>> entry : byTable.entrySet()) {
            JSONObject table = tableSource != null ? tableSource.getJSONObject(entry.getKey()) : null;
            for (JSONObject loop : entry.getValue().values()) {
                expandLoop(body, entry.getKey(), table, loop);
            }
        }
    }

    /**
     * 展开一个明细行
     *
     * @param table tableSource 里的表格定义，可为 null（只改正文）
     */
    private void expandLoop(AjWordDocBody body, String tableId, JSONObject table, JSONObject loop) {
        // 1. 找到模板行；数据集没有取数时原样保留
        int tableStart = body.findTable(tableId);
        List<int[]> rows = tableStart >= 0 ? body.rows(tableStart) : Collections.emptyList();
        int rowIndex = loop.getIntValue("rowIndex");
        String listKey = loop.getString("listKey");
        if (rowIndex >= rows.size() || !data.containsKey(listKey)) {
            return;
        }
        int[] row = rows.get(rowIndex);
        JSONArray tableRows = table != null ? table.getJSONArray("tableRows") : null;
        JSONObject rowDefinition = tableRows != null && rowIndex < tableRows.size() ? tableRows.getJSONObject(rowIndex) : null;
        validateLoopRow(body, row, rowDefinition, rowIndex);

        // 2. 跨页重复表头，同 yudao-univer：明细行上面的行都设为表头（第一行同时为 isFirstRow）；
        //    显式关闭（repeatHeaderRow 为 false）时，上面的行（明细行是第一行时为第一行）都不是表头，导出的 docx 不写 w:tblHeader
        List<JSONObject> items = data.get(listKey) != null ? data.get(listKey) : Collections.emptyList();
        String emptyStrategy = StrUtil.blankToDefault(loop.getString("emptyStrategy"), EMPTY_KEEP_BLANK);
        if (tableRows != null) {
            if (Boolean.FALSE.equals(loop.getBoolean("repeatHeaderRow"))) {
                for (int h = 0; h < Math.max(1, rowIndex) && h < tableRows.size(); h++) {
                    tableRows.getJSONObject(h).put("repeatHeaderRow", 0);
                }
            } else {
                for (int h = 0; h < rowIndex && h < tableRows.size(); h++) {
                    if (h == 0) {
                        tableRows.getJSONObject(h).put("isFirstRow", 1);
                    }
                    tableRows.getJSONObject(h).put("repeatHeaderRow", 1);
                }
            }
        }

        // 3. 没有数据且删除：去掉这一行（表格只剩这一行时按 keep-blank，表格不能没有行）
        collectBlockIds(body, row[0], row[1] + 1);
        if (items.isEmpty() && EMPTY_REMOVE.equals(emptyStrategy) && rows.size() > 1) {
            body.remove(row[0], row[1] + 1);
            if (rowDefinition != null) {
                tableRows.remove(rowIndex);
                if (rowIndex == 0 && !tableRows.isEmpty()) {
                    tableRows.getJSONObject(0).put("isFirstRow", 1);
                }
            }
            return;
        }

        // 4. 按数据行复制模板行：先复制出所有副本，再替换掉模板行，逐个副本写入当前数据行
        List<JSONObject> effective = items.isEmpty() ? Collections.singletonList(null) : items;
        List<List<AjWordDocBody.Ch>> copies = new ArrayList<>(effective.size());
        for (int i = 0; i < effective.size(); i++) {
            copies.add(body.copy(row[0], row[1] + 1, drawings));
        }
        body.remove(row[0], row[1] + 1);
        int position = row[0];
        for (int i = 0; i < effective.size(); i++) {
            List<AjWordDocBody.Ch> copy = copies.get(i);
            body.chars.addAll(position, copy);
            int length = copy.size();
            Scope scope = new Scope(listKey, effective.get(i), i);
            if (effective.get(i) == null && EMPTY_PLACEHOLDER.equals(emptyStrategy)) {
                length += fillPlaceholder(body, position, StrUtil.blankToDefault(loop.getString("emptyPlaceholderText"), DEFAULT_PLACEHOLDER));
            } else {
                length += fillRegion(body, position, position + length, scope);
            }
            position += length;
        }

        // 5. 行定义同样复制：副本都不是表头；明细行是第一行时，第一个副本为 isFirstRow
        if (rowDefinition != null) {
            tableRows.remove(rowIndex);
            for (int i = 0; i < effective.size(); i++) {
                JSONObject copy = JSON.parseObject(rowDefinition.toJSONString());
                copy.put("isFirstRow", rowIndex == 0 && i == 0 ? 1 : 0);
                copy.put("repeatHeaderRow", 0);
                tableRows.add(rowIndex + i, copy);
            }
        }
    }

    /**
     * 明细行不能含跨行合并的单元格（rowSpan 大于 1，或是被上面合并覆盖的 0），也不能含嵌套表格
     */
    private static void validateLoopRow(AjWordDocBody body, int[] row, JSONObject rowDefinition, int rowIndex) {
        for (int i = row[0] + 1; i < row[1]; i++) {
            if (body.chars.get(i).c == TABLE_START) {
                throw exception(AJ_WORD_TEMPLATE_UNSUPPORTED, "明细行（第 " + (rowIndex + 1) + " 行）里不能有嵌套表格");
            }
        }
        for (JSONObject cell : objects(rowDefinition, "tableCells")) {
            Integer rowSpan = cell.getInteger("rowSpan");
            if (rowSpan != null && rowSpan != 1) {
                throw exception(AJ_WORD_TEMPLATE_UNSUPPORTED, "明细行（第 " + (rowIndex + 1) + " 行）里不能有跨行合并的单元格");
            }
        }
    }

    /**
     * 没有数据、按 placeholder 处理：第一格只留占位文字（可多行），其余格清空；每格保留第一段的段落格式。
     * 行里的 SDT 一并去掉：否则区间会落到占位文字上，整篇写 SDT 时又被数据覆盖
     *
     * @param rowStart 行开始字符的位置
     * @return 长度变化
     */
    private static int fillPlaceholder(AjWordDocBody body, int rowStart, String placeholder) {
        int delta = 0;
        List<int[]> cells = body.cells(rowStart);
        if (!cells.isEmpty()) {
            for (int i = rowStart; i <= cells.get(cells.size() - 1)[1]; i++) {
                AjWordDocBody.Ch ch = body.chars.get(i);
                if (ch.rangeStarts != null) {
                    ch.rangeStarts.removeIf(range -> range.getIntValue("rangeType", -1) == RANGE_TYPE_SDT);
                }
                if (ch.rangeEnds != null) {
                    ch.rangeEnds.removeIf(range -> range.getIntValue("rangeType", -1) == RANGE_TYPE_SDT);
                }
            }
        }
        for (int c = cells.size() - 1; c >= 0; c--) {
            int[] cell = cells.get(c);
            // 1. 第一段之后、单元格结尾分节之前的内容（其余段落）删掉
            int firstParagraph = indexOf(body, PARAGRAPH, cell[0] + 1, cell[1]);
            int sectionBreak = cell[1] - 1;
            if (firstParagraph < 0 || body.chars.get(sectionBreak).c != SECTION_BREAK) {
                continue;
            }
            if (sectionBreak > firstParagraph + 1) {
                delta -= sectionBreak - firstParagraph - 1;
                body.remove(firstParagraph + 1, sectionBreak);
            }
            // 2. 第一段的文字换成占位文字（第一格，换行拆成段落）或清空
            delta += replaceWithParagraphs(body, cell[0] + 1, firstParagraph, c == 0 ? placeholder : "");
        }
        return delta;
    }

    // ========== SDT、行内占位符 ==========

    /**
     * 明细行内的数据范围：listKey 数据集取 item（没有数据时为 null），行号 index 从 0 开始
     */
    private static final class Scope {

        /**
         * 明细数据集的键
         */
        private final String listKey;
        /**
         * 当前行的数据，没有数据时为 null
         */
        private final JSONObject item;
        /**
         * 行号，从 0 开始
         */
        private final int index;

        private Scope(String listKey, JSONObject item, int index) {
            this.listKey = listKey;
            this.item = item;
            this.index = index;
        }

    }

    /**
     * 在 [start, end) 里先写 SDT，再替换行内占位符
     *
     * @param scope 明细行的数据范围；整篇处理时为 null
     * @return 长度变化
     */
    private int fillRegion(AjWordDocBody body, int start, int end, Scope scope) {
        int delta = fillSdts(body, start, end, scope);
        return delta + replaceTokens(body, start, end + delta, scope);
    }

    /**
     * 写 SDT：从后往前，前面的位置不受影响
     */
    private int fillSdts(AjWordDocBody body, int start, int end, Scope scope) {
        // 1. 找出范围内的 SDT 起止
        Map<JSONObject, Integer> starts = new IdentityHashMap<>();
        List<int[]> spans = new ArrayList<>();
        List<JSONObject> ranges = new ArrayList<>();
        for (int i = start; i < end; i++) {
            AjWordDocBody.Ch ch = body.chars.get(i);
            if (ch.rangeStarts != null) {
                for (JSONObject range : ch.rangeStarts) {
                    if (range.getIntValue("rangeType", -1) == RANGE_TYPE_SDT && !filledRanges.contains(range)) {
                        starts.put(range, i);
                    }
                }
            }
            if (ch.rangeEnds != null) {
                for (JSONObject range : ch.rangeEnds) {
                    Integer rangeStart = starts.remove(range);
                    if (rangeStart != null) {
                        spans.add(new int[]{rangeStart, i});
                        ranges.add(range);
                    }
                }
            }
        }
        // 2. 从后往前写入值
        int delta = 0;
        for (int k = spans.size() - 1; k >= 0; k--) {
            JSONObject range = ranges.get(k);
            JSONObject properties = range.getJSONObject("properties") != null ? range.getJSONObject("properties") : new JSONObject();
            String kind = StrUtil.blankToDefault(properties.getString("yudaoKind"), StrUtil.blankToDefault(properties.getString("kind"), "text"));
            String value = TEXT_SDT_KINDS.contains(kind) ? resolve(sdtBindingPath(range), scope) : null;
            if (value == null) {
                continue;
            }
            value = value.trim(); // 同 formatSdtDisplayText 的 strVal
            filledRanges.add(range);
            int[] span = spans.get(k);
            String text = displayText(properties, kind, value);
            if (text.isEmpty()) { // 值为空：连同控件去掉
                body.chars.get(span[0]).rangeStarts.remove(range);
                body.chars.get(span[1]).rangeEnds.remove(range);
            } else {
                JSONObject copy = new JSONObject(properties);
                copy.put("showingPlaceholder", false);
                copy.put("sdtValue", normalizedValue(properties, kind, value));
                if ("date".equals(kind)) { // 日期控件读回时取 date.fullDate，需同步更新
                    JSONObject date = properties.getJSONObject("date") != null ? new JSONObject(properties.getJSONObject("date")) : new JSONObject();
                    date.put("fullDate", copy.getString("sdtValue"));
                    date.put("format", dateFormat(properties));
                    copy.put("date", date);
                }
                range.put("properties", copy);
            }
            int replaced = replaceWithParagraphs(body, span[0], span[1] + 1, text);
            delta += replaced;
            // 有值时换成「已填写」的样式，同 yudao-univer 的 computeSdtVisualStyle（不再是占位提示的灰字）
            if (!text.isEmpty()) {
                JSONObject run = new JSONObject();
                run.put("ts", sdtFilledStyle(properties, text, value));
                for (int i = span[0], n = span[0] + replaced + (span[1] + 1 - span[0]); i < n; i++) {
                    body.chars.get(i).run = run;
                }
            }
        }
        return delta;
    }

    /**
     * 已填写的 SDT 的文字样式，同 yudao-univer 的 matchSdtHighlightRule、computeSdtVisualStyle（只写文本类，不是复选框、单选）：
     * 命中 highlightRules 关键字时按规则高亮；否则只读控件为琥珀色，绑定数据的为浅绿底，其余为浅蓝底
     */
    private static JSONObject sdtFilledStyle(JSONObject properties, String text, String value) {
        JSONObject style = new JSONObject();
        // 1. 高亮规则：关键字不区分大小写，按顺序取第一个命中的
        String target = (text + " " + value).trim().toLowerCase();
        for (JSONObject rule : objects(properties, "highlightRules")) {
            String keyword = StrUtil.trimToEmpty(rule.getString("keyword")).toLowerCase();
            if (keyword.isEmpty() || !target.contains(keyword)) {
                continue;
            }
            boolean warning = "warning".equals(rule.getString("level"));
            style.put("bg", rgb(StrUtil.blankToDefault(rule.getString("backgroundColor"), warning ? "#fef3c7" : "#fee2e2")));
            style.put("cl", rgb(StrUtil.blankToDefault(rule.getString("textColor"), warning ? "#b45309" : "#b91c1c")));
            style.put("bl", 1);
            return style;
        }
        // 2. 按锁定、绑定（绑定只看 bindingPath、dataBinding.xpath，不看 tag）
        JSONObject dataBinding = properties.getJSONObject("dataBinding");
        String bindingPath = StrUtil.blankToDefault(properties.getString("bindingPath"),
                dataBinding != null ? dataBinding.getString("xpath") : null);
        String lock = properties.getString("lock");
        boolean readOnly = "contentLocked".equals(lock) || "sdtContentLocked".equals(lock);
        style.put("bg", rgb(readOnly ? "#fef3c7" : StrUtil.isNotEmpty(bindingPath) ? "#ecfdf5" : "#eff6ff"));
        style.put("cl", rgb(readOnly ? "#92400e" : "#0f172a"));
        style.put("bl", 0);
        return style;
    }

    private static JSONObject rgb(String color) {
        JSONObject result = new JSONObject();
        result.put("rgb", color);
        return result;
    }

    /**
     * 替换行内占位符：已是填数生成的文字不再解析；从后往前替换
     */
    private int replaceTokens(AjWordDocBody body, int start, int end, Scope scope) {
        // 1. 找出范围内的占位符
        StringBuilder text = new StringBuilder(end - start);
        for (int i = start; i < end; i++) {
            text.append(body.chars.get(i).c);
        }
        List<int[]> spans = new ArrayList<>();
        List<String> values = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(text);
        while (matcher.find()) {
            String value = matcher.group(1).isEmpty() || scope != null ? resolve(matcher.group(2), scope) : null;
            if (value != null && !containsGenerated(body, start + matcher.start(), start + matcher.end())) {
                spans.add(new int[]{start + matcher.start(), start + matcher.end()});
                values.add(value);
            }
        }
        // 2. 从后往前替换
        int delta = 0;
        for (int k = spans.size() - 1; k >= 0; k--) {
            delta += replaceWithParagraphs(body, spans.get(k)[0], spans.get(k)[1], values.get(k));
        }
        return delta;
    }

    /**
     * 替换文字：换行拆成段落，新段落沿用其后第一个段落的格式；其他控制字符去掉（制表符保留）
     *
     * @return 长度变化
     */
    private static int replaceWithParagraphs(AjWordDocBody body, int start, int end, String value) {
        String text = value.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                sb.append(PARAGRAPH);
            } else if (c >= ' ' || c == TAB) {
                sb.append(c);
            }
        }
        int delta = body.replace(start, end, sb.toString());
        if (sb.indexOf(String.valueOf(PARAGRAPH)) < 0) {
            return delta;
        }
        // 新生成的段落结束符：挂上其后第一个段落的格式（新编号）
        int nextParagraph = indexOf(body, PARAGRAPH, start + sb.length(), body.length());
        JSONObject template = nextParagraph >= 0 ? body.chars.get(nextParagraph).paragraph : null;
        for (int i = start; i < start + sb.length(); i++) {
            AjWordDocBody.Ch ch = body.chars.get(i);
            if (ch.c == PARAGRAPH) {
                ch.paragraph = template != null ? JSON.parseObject(template.toJSONString()) : new JSONObject();
                ch.paragraph.put("paragraphId", newId("p_"));
            }
        }
        return delta;
    }

    /**
     * 取占位符、SDT 绑定路径的值
     *
     * 明细行里同 yudao-univer 显式 listKey 的 replaceRowCellTokens：没有数据时都为空文字；listKey 数据集的字段、
     * 不带数据集的 _index 与字段（${name}、#{_index}）取当前行；其他路径当前行有值时取当前行，否则按下面明细行外的规则。
     * 不带数据集的字段当前行没有时为空文字（yudao-univer 回退到根数据的标量，这里的数据都是数据集的数据行，没有根级标量）
     *
     * @param path  数据集编码.字段；明细行里也可以是当前行的字段
     * @param scope 明细行的数据范围，可为 null
     * @return 值的文字；明细行外不是「数据集编码.字段」、或数据集没有取数时为 null（原样保留）
     */
    private String resolve(String path, Scope scope) {
        if (StrUtil.isEmpty(path)) {
            return null;
        }
        int dot = path.indexOf('.');
        boolean setPath = dot > 0 && dot < path.length() - 1;
        // 1. 明细行：当前行
        if (scope != null) {
            String prefix = scope.listKey + ".";
            boolean listPath = path.startsWith(prefix);
            String field = listPath ? path.substring(prefix.length()) : path;
            if (scope.item == null) {
                return "";
            }
            if ("_index".equals(field)) {
                return String.valueOf(scope.index + 1);
            }
            if (listPath || !setPath || scope.item.containsKey(field) || resolvePath(scope.item, field) != null) {
                return format(resolvePath(scope.item, field));
            }
        }
        if (!setPath) {
            return null;
        }
        String setCode = path.substring(0, dot);
        String field = path.substring(dot + 1);
        // 2. 其他数据集：第一行；没有取数时原样保留
        if (!data.containsKey(setCode)) {
            return null;
        }
        List<JSONObject> rows = data.get(setCode);
        return rows == null || rows.isEmpty() ? "" : format(resolvePath(rows.get(0), field));
    }

    /**
     * 按字段路径取值，同 yudao-univer 的 resolvePathValue：完整的字段名优先（列名可以带点号），
     * 否则把 a[0] 换成 a.0，逐层取对象属性、数组元素；中途不是对象、数组时为 null
     */
    static Object resolvePath(Map<String, Object> source, String path) {
        if (source == null || StrUtil.isEmpty(path)) {
            return null;
        }
        if (source.containsKey(path)) {
            return source.get(path);
        }
        Object current = source;
        for (String key : path.replaceAll("\\[(\\d+)]", ".$1").split("\\.")) {
            if (key.isEmpty()) {
                continue;
            }
            if (current instanceof Map) {
                current = ((Map<?, ?>) current).get(key);
            } else if (current instanceof List && key.chars().allMatch(Character::isDigit) && key.length() < 10) {
                List<?> list = (List<?>) current;
                int index = Integer.parseInt(key);
                current = index < list.size() ? list.get(index) : null;
            } else {
                return null;
            }
        }
        return current;
    }

    /**
     * 值的文字：数值按原精度（BigDecimal 不用科学计数法），对象、数组写成 JSON
     */
    static String format(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal) {
            return ((BigDecimal) value).toPlainString();
        }
        if (value instanceof Map || value instanceof Collection) {
            return JSON.toJSONString(value);
        }
        return String.valueOf(value);
    }

    /**
     * SDT 显示的文字，同 yudao-univer 的 formatSdtDisplayText：下拉按选项的显示文字，日期按格式，其余为值本身
     */
    private static String displayText(JSONObject properties, String kind, String value) {
        if (value.isEmpty()) {
            return value;
        }
        if ("dropDownList".equals(kind) || "comboBox".equals(kind)) {
            JSONObject item = matchListItem(properties, value);
            return item != null ? StrUtil.blankToDefault(item.getString("displayText"), value) : value;
        }
        if ("date".equals(kind)) {
            return formatDate(value, dateFormat(properties));
        }
        return value;
    }

    /**
     * SDT 的 sdtValue，同 formatSdtDisplayText 的 normalizedValue：下拉为选项值，日期为前 10 位，其余为值本身
     */
    private static String normalizedValue(JSONObject properties, String kind, String value) {
        if ("dropDownList".equals(kind) || "comboBox".equals(kind)) {
            JSONObject item = matchListItem(properties, value);
            return item != null && item.getString("value") != null ? item.getString("value") : value;
        }
        if ("date".equals(kind)) {
            return value.substring(0, Math.min(10, value.length()));
        }
        return value;
    }

    /**
     * 下拉、组合框的选项：value 或 displayText 与传入的值相等的第一项，没有时为 null
     */
    private static JSONObject matchListItem(JSONObject properties, String value) {
        for (JSONObject item : objects(properties, "listItems")) {
            if (value.equals(item.getString("value")) || value.equals(item.getString("displayText"))) {
                return item;
            }
        }
        return null;
    }

    /**
     * 日期控件的显示格式（date.format），没配置时为 YYYY-MM-DD
     */
    private static String dateFormat(JSONObject properties) {
        JSONObject date = properties.getJSONObject("date");
        return StrUtil.blankToDefault(date != null ? date.getString("format") : null, "YYYY-MM-DD");
    }

    /**
     * 日期的显示，同 yudao-univer 的 formatIsoDateByPattern：开头是「年-月-日」（- / 年月日分隔）时按格式补零输出，否则原样
     */
    private static String formatDate(String value, String format) {
        Matcher matcher = DATE.matcher(value);
        if (!matcher.find()) {
            return value;
        }
        String yyyy = matcher.group(1);
        String mm = StrUtil.padPre(matcher.group(2), 2, '0');
        String dd = StrUtil.padPre(matcher.group(3), 2, '0');
        if ("YYYY年MM月DD日".equals(format)) {
            return yyyy + "年" + mm + "月" + dd + "日";
        }
        if ("YYYY/MM/DD".equals(format)) {
            return yyyy + "/" + mm + "/" + dd;
        }
        return yyyy + "-" + mm + "-" + dd;
    }

    /**
     * SDT 的绑定路径：同 yudao-univer 的 parseSdtRangeToResolved，bindingPath、dataBinding.xpath、tag 依次取
     */
    static String sdtBindingPath(JSONObject range) {
        JSONObject properties = range.getJSONObject("properties");
        if (properties == null) {
            return null;
        }
        if (StrUtil.isNotEmpty(properties.getString("bindingPath"))) {
            return properties.getString("bindingPath");
        }
        JSONObject dataBinding = properties.getJSONObject("dataBinding");
        if (dataBinding != null && StrUtil.isNotEmpty(dataBinding.getString("xpath"))) {
            return dataBinding.getString("xpath");
        }
        return properties.getString("tag");
    }

    // ========== 模板元数据 ==========

    /**
     * 模板元数据里的明细行配置，key 为「表格编号:行号」
     */
    static Map<String, JSONObject> readLoops(JSONObject snapshot) {
        JSONObject metadata = readTemplateMetadata(snapshot);
        JSONObject loops = metadata != null ? metadata.getJSONObject("tableRowLoops") : null;
        Map<String, JSONObject> result = new LinkedHashMap<>();
        if (loops != null) {
            for (Map.Entry<String, Object> entry : loops.entrySet()) {
                if (entry.getValue() instanceof JSONObject) {
                    result.put(entry.getKey(), (JSONObject) entry.getValue());
                }
            }
        }
        return result;
    }

    /**
     * 模板元数据：resources 里 name 为 {@value #TEMPLATE_RESOURCE} 的 data（JSON 字符串）；解析失败时同 yudao-univer 视为没有
     */
    static JSONObject readTemplateMetadata(JSONObject snapshot) {
        for (JSONObject resource : objects(snapshot, "resources")) {
            if (TEMPLATE_RESOURCE.equals(resource.getString("name")) && resource.get("data") instanceof String) {
                try {
                    return JSON.parseObject(resource.getString("data"));
                } catch (RuntimeException ex) {
                    return null;
                }
            }
        }
        return null;
    }

    /**
     * 去掉结果里的模板元数据：明细行已展开，留着会被再次填数时重复展开
     */
    private static void removeTemplateResource(JSONObject snapshot) {
        JSONArray resources = snapshot.getJSONArray("resources");
        if (resources != null) {
            resources.removeIf(resource -> resource instanceof JSONObject
                    && TEMPLATE_RESOURCE.equals(((JSONObject) resource).getString("name")));
        }
    }

    // ========== 工具 ==========

    /**
     * 正文、页眉、页脚的 body
     */
    static List<JSONObject> bodies(JSONObject snapshot) {
        List<JSONObject> result = new ArrayList<>();
        if (snapshot.get("body") instanceof JSONObject) {
            result.add(snapshot.getJSONObject("body"));
        }
        for (String key : Arrays.asList("headers", "footers")) {
            JSONObject stories = snapshot.getJSONObject(key);
            if (stories == null) {
                continue;
            }
            for (Object story : stories.values()) {
                if (story instanceof JSONObject && ((JSONObject) story).get("body") instanceof JSONObject) {
                    result.add(((JSONObject) story).getJSONObject("body"));
                }
            }
        }
        return result;
    }

    /**
     * 正文里已配置的明细行位置：每项为 [行开始, 行结束]，同 expandLoop 的取行方式
     */
    private static List<int[]> loopRows(JSONObject body, Map<String, JSONObject> loops) {
        if (loops.isEmpty()) {
            return Collections.emptyList();
        }
        AjWordDocBody doc = AjWordDocBody.parse(body);
        List<int[]> result = new ArrayList<>();
        for (JSONObject loop : loops.values()) {
            String tableId = loop.getString("tableId");
            Integer rowIndex = loop.getInteger("rowIndex");
            if (StrUtil.isEmpty(tableId) || rowIndex == null || rowIndex < 0 || StrUtil.isEmpty(loop.getString("listKey"))) {
                continue;
            }
            int tableStart = doc.findTable(tableId);
            List<int[]> rows = tableStart >= 0 ? doc.rows(tableStart) : Collections.<int[]>emptyList();
            if (rowIndex < rows.size()) {
                result.add(rows.get(rowIndex));
            }
        }
        return result;
    }

    private static boolean inRows(List<int[]> rows, int index) {
        for (int[] row : rows) {
            if (index >= row[0] && index <= row[1]) {
                return true;
            }
        }
        return false;
    }

    private static void addSetCode(Set<String> setCodes, String path) {
        int dot = path != null ? path.indexOf('.') : -1;
        if (dot > 0 && dot < path.length() - 1) {
            setCodes.add(path.substring(0, dot));
        }
    }

    private static int indexOf(AjWordDocBody body, char c, int from, int to) {
        for (int i = Math.max(0, from); i < Math.min(to, body.length()); i++) {
            if (body.chars.get(i).c == c) {
                return i;
            }
        }
        return -1;
    }

    private static boolean containsGenerated(AjWordDocBody body, int start, int end) {
        for (int i = start; i < end; i++) {
            if (body.chars.get(i).generated) {
                return true;
            }
        }
        return false;
    }

    private void collectBlockIds(AjWordDocBody body, int start, int end) {
        for (int i = start; i < end; i++) {
            JSONObject block = body.chars.get(i).customBlock;
            if (block != null && block.getString("blockId") != null) {
                droppedBlockIds.add(block.getString("blockId"));
            }
        }
    }

    /**
     * 明细行展开时替换掉的图片块，正文、页眉、页脚都不再引用时删掉对应的图片
     */
    private void removeDroppedDrawings(JSONObject snapshot) {
        if (droppedBlockIds.isEmpty() || drawings == null) {
            return;
        }
        Set<String> referenced = new HashSet<>();
        for (JSONObject body : bodies(snapshot)) {
            for (JSONObject block : objects(body, "customBlocks")) {
                referenced.add(block.getString("blockId"));
            }
        }
        for (String blockId : droppedBlockIds) {
            if (!referenced.contains(blockId)) {
                drawings.remove(blockId);
            }
        }
        // 绘制顺序：去掉已删的，补上复制出的
        JSONArray order = snapshot.getJSONArray("drawingsOrder");
        if (order != null) {
            order.removeIf(id -> !drawings.containsKey(String.valueOf(id)));
            for (String id : drawings.keySet()) {
                if (!order.contains(id)) {
                    order.add(id);
                }
            }
        }
    }

}
