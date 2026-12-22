package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.poi.ss.usermodel.DataFormatter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelSheetConstants.*;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjUniverSnapshotUtil.*;

/**
 * Univer 工作簿快照读成内部模型（工作表数组），供展开、公式重算、图表、xlsx、PDF、Word 的既有算法使用（上游跟进 AF.24），
 * 对应关系见 {@link AjUniverSnapshotWriter} 的类注释，这里是反方向，另有：
 * 1. 样式：单元格样式叠加在所在列、行的样式之上（Univer 的显示规则）；工作表默认样式只影响 Univer 的显示，不带进内部模型，
 *    例外是对齐，两边没有设置时的含义不同，要换算才能让导出与设计器里看到的一致：
 *    垂直：内部模型没有设置是居中，Univer 没有设置是靠下，所以没有设置的单元格按工作表默认（没有则靠下）换算；
 *    水平：内部模型没有设置时导出 xlsx 靠左，Univer 没有设置是「常规」（数值靠右、逻辑值居中、文本靠左）。工作表有默认水平对齐
 *    （迁移来的、设计器新建的工作表都是靠左）时不必换算；没有默认的工作表（设计器里新加的、导入的 xlsx）按值的类型写出
 * 2. 行高：显式行高取 h；没有显式行高、Univer 按内容自动撑高过的行取自动行高 ah，导出与设计器里看到的一致
 * 3. 公式：自动填充出来的共享公式（只有第一格带公式文本，其余只带共享编号 si）按相对位置还原成各自的公式文本；
 *    内部模型需要的计算链 calcChain 按公式格重建
 * 4. 合并区域里被盖住、快照里又有内容的格带上指向左上角的 mc，同内部模型的约定（导出据此跳过被盖住的格）；没有内容的不补单元格
 * 5. 内部模型用不到的 Univer 自有内容（冻结、缩放、行列样式、其他插件的资源等）暂存在工作表上，写出器原样写回
 *
 * 结果供报表展开、预览和导出使用。
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AjUniverSnapshotReader {

    /**
     * 工作表里由读取器解释、不进暂存的键
     */
    private static final String[] SHEET_KEYS = {"id", "name", "hidden", "rowCount", "columnCount", KEY_SHEET_CELL_DATA, KEY_MERGE_DATA,
            "defaultRowHeight", "defaultColumnWidth"};
    /**
     * 工作簿里由读取器解释、不进暂存的键
     */
    private static final String[] WORKBOOK_KEYS = {KEY_STYLES, KEY_SHEET_ORDER, KEY_SHEETS};
    /**
     * 公式里的单元格引用：可带 $ 的列字母加行号；前面不是字母、数字、下划线、点、感叹号之外的引用起点由调用处判断
     */
    private static final Pattern CELL_REFERENCE = Pattern.compile("(\\$?)([A-Za-z]{1,3})(\\$?)(\\d{1,7})");

    /**
     * 快照读成内部模型的工作表数组，顺序同 sheetOrder
     *
     * @param snapshot 已校验的快照，见 AjUniverSnapshotUtil#parse
     */
    public static List<JSONObject> read(JSONObject snapshot) {
        // 1. 工作簿共用的样式表、各工作表的绘图（图片、图表）
        JSONObject styles = object(snapshot.get(KEY_STYLES));
        JSONObject sheetMap = object(snapshot.get(KEY_SHEETS));
        JSONObject drawings = drawings(snapshot);
        // 2. 按 sheetOrder 逐个读工作表；parse 已校验过编号都存在
        List<JSONObject> result = new ArrayList<>();
        List<?> order = (List<?>) snapshot.get(KEY_SHEET_ORDER);
        for (int i = 0; i < order.size(); i++) {
            String sheetId = (String) order.get(i);
            JSONObject sheet = readSheet(object(sheetMap.get(sheetId)), sheetId, i, styles,
                    drawings == null ? null : object(drawings.get(sheetId)));
            result.add(sheet);
        }
        // 3. 工作簿级：查看设置、暂存放在第一个工作表上
        JSONObject first = result.get(0);
        JSONObject viewConfig = getViewConfig(snapshot);
        if (viewConfig != null) {
            first.put(KEY_VIEW_CONFIG, copy(viewConfig));
        }
        first.put(KEY_WORKBOOK_STASH, workbookStash(snapshot, styles));
        return result;
    }

    /**
     * 工作簿的暂存：读取器不解释的键原样留下；custom 去掉格式版本标记与查看设置（写出器重新生成），绘图资源由图片、图表重建
     */
    private static JSONObject workbookStash(JSONObject snapshot, JSONObject styles) {
        // 1. 读取器不解释的键深拷贝一份，与原快照脱钩
        JSONObject stash = new JSONObject();
        for (Map.Entry<String, Object> entry : snapshot.entrySet()) {
            if (!ArrayUtil.contains(WORKBOOK_KEYS, entry.getKey()) && entry.getValue() != null) {
                stash.put(entry.getKey(), copy(entry.getValue()));
            }
        }
        // 2. custom：格式版本标记、查看设置由写出器重新生成
        JSONObject custom = object(stash.get(KEY_CUSTOM));
        if (custom != null) {
            custom.remove(KEY_FORMAT);
            custom.remove(KEY_CUSTOM_VIEW_CONFIG);
        }
        // 3. 默认样式：样式编号换成样式对象，原因见 resolveStyles
        if (stash.get(KEY_DEFAULT_STYLE) instanceof String) {
            JSONObject resolved = style(stash.get(KEY_DEFAULT_STYLE), styles);
            if (resolved == null) {
                stash.remove(KEY_DEFAULT_STYLE);
            } else {
                stash.put(KEY_DEFAULT_STYLE, copy(resolved));
            }
        }
        // 4. 资源：去掉绘图资源（写出器按图片、图表重建），其他插件的原样保留
        if (stash.get(KEY_RESOURCES) instanceof List) {
            JSONArray resources = new JSONArray();
            for (Object item : (List<?>) stash.get(KEY_RESOURCES)) {
                JSONObject resource = object(item);
                if (resource != null && !RESOURCE_DRAWING.equals(resource.get("name"))) {
                    resources.add(resource);
                }
            }
            stash.put(KEY_RESOURCES, resources);
        }
        return stash;
    }

    /**
     * 绘图资源：{工作表编号: {data: {绘图编号: 绘图项}, order: [...]}}；没有或解析失败时返回 null
     */
    private static JSONObject drawings(JSONObject snapshot) {
        if (!(snapshot.get(KEY_RESOURCES) instanceof List)) {
            return null;
        }
        // 找到绘图插件的资源：它的 data 是 JSON 文本，解析一次；解析失败按没有图片、图表处理，不影响单元格
        for (Object item : (List<?>) snapshot.get(KEY_RESOURCES)) {
            JSONObject resource = object(item);
            if (resource == null || !RESOURCE_DRAWING.equals(resource.get("name")) || !(resource.get("data") instanceof String)
                    || ((String) resource.get("data")).isEmpty()) {
                continue;
            }
            try {
                return object(JSON.parse((String) resource.get("data")));
            } catch (RuntimeException ex) {
                return null;
            }
        }
        return null;
    }

    // ========== 工作表 ==========

    /**
     * 一个快照工作表读成内部模型的工作表：基本信息、行列、单元格（含边框、公式、合并）、图片图表，其余键暂存，规则见类注释
     *
     * @param source   快照的工作表
     * @param sheetId  工作表编号，同时作为内部模型的 index
     * @param position 在 sheetOrder 里的位置：第一个是当前工作表（status 为 1），没有名称时按它起名
     * @param styles   工作簿的样式表
     * @param drawing  本表的绘图资源 {data, order}，没有时为 null
     * @return 内部模型的工作表
     */
    private static JSONObject readSheet(JSONObject source, String sheetId, int position, JSONObject styles, JSONObject drawing) {
        JSONObject sheet = new JSONObject();
        sheet.put(KEY_NAME, source.get("name") == null ? "Sheet" + (position + 1) : source.get("name").toString());
        sheet.put("index", sheetId);
        sheet.put("order", position);
        sheet.put("status", position == 0 ? 1 : 0);
        sheet.put("hide", toInt(source.get("hidden")) != null && toInt(source.get("hidden")) != 0 ? 1 : 0);
        Integer rowCount = toInt(source.get("rowCount"));
        Integer columnCount = toInt(source.get("columnCount"));
        if (rowCount != null && rowCount > 0) {
            sheet.put("row", rowCount);
        }
        if (columnCount != null && columnCount > 0) {
            sheet.put("column", columnCount);
        }
        // 默认行高、列宽：快照是整格间距，内部模型不含 1 像素网格线
        Integer defaultRowHeight = toInt(source.get("defaultRowHeight"));
        Integer defaultColumnWidth = toInt(source.get("defaultColumnWidth"));
        sheet.put("defaultRowHeight", defaultRowHeight == null || defaultRowHeight <= 1 ? INTERNAL_DEFAULT_ROW_HEIGHT : defaultRowHeight - 1);
        sheet.put("defaultColWidth", defaultColumnWidth == null || defaultColumnWidth <= 1 ? INTERNAL_DEFAULT_COLUMN_WIDTH : defaultColumnWidth - 1);

        // 1. 行列：长度、隐藏；行、列样式留给单元格叠加
        JSONObject config = new JSONObject();
        JSONObject rowData = object(source.get(KEY_ROW_DATA));
        JSONObject columnData = object(source.get(KEY_COLUMN_DATA));
        readAxis(rowData, "h", true, config, "rowlen", KEY_ROW_HIDDEN);
        readAxis(columnData, "w", false, config, "columnlen", "colhidden");

        // 2. 单元格、边框、公式
        JSONObject defaultStyle = style(source.get(KEY_DEFAULT_STYLE), styles);
        Integer defaultVertical = defaultStyle == null ? null : toInt(defaultStyle.get("vt"));
        Integer defaultHorizontal = defaultStyle == null ? null : toInt(defaultStyle.get("ht"));
        boolean generalAlign = defaultHorizontal == null || defaultHorizontal < 1 || defaultHorizontal > 3;
        JSONArray cellData = new JSONArray();
        JSONArray borderInfo = new JSONArray();
        JSONArray calcChain = new JSONArray();
        TreeMap<Long, JSONObject> values = new TreeMap<>(); // 位置 → 值对象
        JSONObject matrix = object(source.get(KEY_SHEET_CELL_DATA));
        Map<String, Object[]> sharedFormulas = sharedFormulas(matrix);
        if (matrix != null) {
            for (Map.Entry<String, Object> rowEntry : matrix.entrySet()) {
                Integer r = toInt(rowEntry.getKey());
                JSONObject row = object(rowEntry.getValue());
                if (r == null || row == null || r < 0 || r > MAX_ROW_INDEX) {
                    continue;
                }
                JSONObject rowStyle = rowData == null || object(rowData.get(rowEntry.getKey())) == null ? null
                        : style(object(rowData.get(rowEntry.getKey())).get("s"), styles);
                for (Map.Entry<String, Object> cellEntry : row.entrySet()) {
                    Integer c = toInt(cellEntry.getKey());
                    JSONObject cell = object(cellEntry.getValue());
                    if (c == null || cell == null || c < 0 || c > MAX_COLUMN_INDEX) {
                        continue;
                    }
                    JSONObject columnStyle = columnData == null || object(columnData.get(cellEntry.getKey())) == null ? null
                            : style(object(columnData.get(cellEntry.getKey())).get("s"), styles);
                    JSONObject composed = compose(columnStyle, rowStyle, style(cell.get("s"), styles));
                    JSONObject v = readCell(cell, composed, defaultVertical, r, c, sharedFormulas);
                    if (generalAlign && !v.containsKey("ht") && v.get(KEY_VALUE) != null && !v.containsKey(KEY_MERGE_CELL)) {
                        // 没有默认水平对齐的工作表：数值靠右、逻辑值居中，同 Univer 的显示；文本靠左是内部模型的缺省，不写
                        if (v.get(KEY_VALUE) instanceof Number) {
                            v.put("ht", 2);
                        } else if (v.get(KEY_VALUE) instanceof Boolean) {
                            v.put("ht", 0);
                        }
                    }
                    JSONObject border = composed == null ? null : borderValue(object(composed.get("bd")), r, c);
                    if (border != null) {
                        borderInfo.add(new JSONObject().fluentPut("rangeType", "cell").fluentPut("value", border));
                    }
                    if (v.isEmpty()) {
                        continue; // 空单元格（含只有边框的）：内部模型里边框在 borderInfo，不需要单元格
                    }
                    values.put(cellKey(r, c), v);
                }
            }
        }

        // 3. 合并：左上角带 rs、cs；被盖住的格有内容时带上指向左上角的 mc
        JSONObject merge = new JSONObject();
        if (source.get(KEY_MERGE_DATA) instanceof List) {
            for (Object item : (List<?>) source.get(KEY_MERGE_DATA)) {
                JSONObject range = object(item);
                Integer startRow = range == null ? null : toInt(range.get("startRow"));
                Integer endRow = range == null ? null : toInt(range.get("endRow"));
                Integer startColumn = range == null ? null : toInt(range.get("startColumn"));
                Integer endColumn = range == null ? null : toInt(range.get("endColumn"));
                if (startRow == null || endRow == null || startColumn == null || endColumn == null || startRow < 0 || startColumn < 0
                        || endRow < startRow || endColumn < startColumn || endRow > MAX_ROW_INDEX || endColumn > MAX_COLUMN_INDEX
                        || (endRow == startRow && endColumn == startColumn)) {
                    continue;
                }
                JSONObject mc = new JSONObject().fluentPut(KEY_ROW, startRow).fluentPut(KEY_COLUMN, startColumn)
                        .fluentPut(KEY_ROW_SPAN, endRow - startRow + 1).fluentPut(KEY_COLUMN_SPAN, endColumn - startColumn + 1);
                merge.put(startRow + "_" + startColumn, mc);
                for (int r = startRow; r <= endRow; r++) {
                    for (int c = startColumn; c <= endColumn; c++) {
                        boolean main = r == startRow && c == startColumn;
                        JSONObject v = values.get(cellKey(r, c));
                        if (v == null) {
                            if (!main) {
                                continue;
                            }
                            v = new JSONObject();
                            values.put(cellKey(r, c), v);
                        }
                        v.put(KEY_MERGE_CELL, main ? copy(mc)
                                : new JSONObject().fluentPut(KEY_ROW, startRow).fluentPut(KEY_COLUMN, startColumn));
                    }
                }
            }
        }
        for (Map.Entry<Long, JSONObject> entry : values.entrySet()) {
            int r = keyRow(entry.getKey());
            int c = keyColumn(entry.getKey());
            cellData.add(new JSONObject().fluentPut(KEY_ROW, r).fluentPut(KEY_COLUMN, c).fluentPut(KEY_VALUE, entry.getValue()));
            if (entry.getValue().get(KEY_FORMULA) != null) {
                calcChain.add(new JSONObject().fluentPut(KEY_ROW, r).fluentPut(KEY_COLUMN, c).fluentPut("index", sheetId));
            }
        }
        if (!merge.isEmpty()) {
            config.put(KEY_MERGE, merge);
        }
        if (!borderInfo.isEmpty()) {
            config.put("borderInfo", borderInfo);
        }
        sheet.put(KEY_CELL_DATA, cellData);
        sheet.put(KEY_CONFIG, config);
        if (!calcChain.isEmpty()) {
            sheet.put(KEY_CALC_CHAIN, calcChain);
        }

        // 4. 图片、图表
        readDrawings(drawing, sheet, source,
                new AjUniverSnapshotWriter.Axis(object(config.get("rowlen")), object(config.get(KEY_ROW_HIDDEN)),
                        sheet.getIntValue("defaultRowHeight"), MAX_ROW_INDEX),
                new AjUniverSnapshotWriter.Axis(object(config.get("columnlen")), object(config.get("colhidden")),
                        sheet.getIntValue("defaultColWidth"), MAX_COLUMN_INDEX));

        // 5. 暂存：读取器不解释的键
        JSONObject stash = new JSONObject();
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            if (!ArrayUtil.contains(SHEET_KEYS, entry.getKey()) && entry.getValue() != null) {
                stash.put(entry.getKey(), copy(entry.getValue()));
            }
        }
        stash.put("id", sheetId);
        resolveStyles(stash, styles);
        sheet.put(KEY_SHEET_STASH, stash);
        return sheet;
    }

    /**
     * 暂存里的样式编号（工作表默认样式、行样式、列样式）换成样式对象：写出器重建样式表，旧编号原样写回去就查不到了。
     * 写出器再把这些样式登记进新的样式表、写新编号；查不到的编号去掉
     */
    private static void resolveStyles(JSONObject stash, JSONObject styles) {
        // 1. 工作表默认样式：另记标记，写出器据此仍写成编号（见 KEY_STYLE_REF）
        if (stash.get(KEY_DEFAULT_STYLE) instanceof String) {
            JSONObject resolved = style(stash.get(KEY_DEFAULT_STYLE), styles);
            if (resolved == null) {
                stash.remove(KEY_DEFAULT_STYLE);
            } else {
                stash.put(KEY_DEFAULT_STYLE, copy(resolved));
                stash.put(KEY_STYLE_REF, 1);
            }
        }
        // 2. 行、列样式：rowData、columnData 每项的 s；写出器见到样式对象就登记成编号
        for (String key : new String[]{KEY_ROW_DATA, KEY_COLUMN_DATA}) {
            JSONObject data = object(stash.get(key));
            if (data == null) {
                continue;
            }
            for (Object value : data.values()) {
                JSONObject item = object(value);
                if (item == null || !(item.get("s") instanceof String)) {
                    continue;
                }
                JSONObject resolved = style(item.get("s"), styles);
                if (resolved == null) {
                    item.remove("s");
                } else {
                    item.put("s", copy(resolved));
                }
            }
        }
    }

    /**
     * 行高、列宽、隐藏：快照的长度是整格间距，减 1 得内部模型的长度；行另认自动行高，见类注释
     */
    private static void readAxis(JSONObject data, String lengthKey, boolean row, JSONObject config, String lengthsKey, String hiddenKey) {
        if (data == null) {
            return;
        }
        // 1. 按下标排序，下标无效的条目丢弃
        JSONObject lengths = new JSONObject();
        JSONObject hidden = new JSONObject();
        TreeMap<Integer, JSONObject> sorted = new TreeMap<>();
        for (Map.Entry<String, Object> entry : data.entrySet()) {
            Integer index = toInt(entry.getKey());
            if (index != null && index >= 0 && object(entry.getValue()) != null) {
                sorted.put(index, object(entry.getValue()));
            }
        }
        // 2. 长度（减去网格线的 1 像素）、隐藏（内部模型记成 {下标: 0}）
        for (Map.Entry<Integer, JSONObject> entry : sorted.entrySet()) {
            JSONObject item = entry.getValue();
            Double length = toDouble(item.get(lengthKey));
            if (row && (length == null || isTrue(item.get("ia")) || item.get("ia") == null)) {
                // 没有显式行高，或行高交给 Univer 自动撑高：有自动行高时以它为准
                Double auto = toDouble(item.get("ah"));
                if (auto != null && (length == null || auto > length)) {
                    length = auto;
                }
            }
            if (length != null && length >= 1) {
                lengths.put(String.valueOf(entry.getKey()), (int) Math.round(length) - 1);
            }
            if (isTrue(item.get("hd"))) {
                hidden.put(String.valueOf(entry.getKey()), 0);
            }
        }
        // 3. 没有内容时不写，同内部模型的缺省
        if (!lengths.isEmpty()) {
            config.put(lengthsKey, lengths);
        }
        if (!hidden.isEmpty()) {
            config.put(hiddenKey, hidden);
        }
    }

    // ========== 单元格 ==========

    /**
     * @return 样式对象：编号时查 styles 表；没有时返回 null
     */
    private static JSONObject style(Object value, JSONObject styles) {
        if (value instanceof String) {
            return styles == null ? null : object(styles.get(value));
        }
        return object(value);
    }

    /**
     * 列、行、单元格样式依次叠加，后面的覆盖前面的；都没有时返回 null
     */
    private static JSONObject compose(JSONObject columnStyle, JSONObject rowStyle, JSONObject cellStyle) {
        if (columnStyle == null && rowStyle == null) {
            return cellStyle;
        }
        JSONObject composed = new JSONObject();
        for (JSONObject style : new JSONObject[]{columnStyle, rowStyle, cellStyle}) {
            if (style != null) {
                composed.putAll(style);
            }
        }
        return composed;
    }

    /**
     * 单元格读成值对象：值与类型、公式、富文本、样式、扩展属性
     */
    private static JSONObject readCell(JSONObject cell, JSONObject style, Integer defaultVertical, int r, int c,
                                       Map<String, Object[]> sharedFormulas) {
        JSONObject v = new JSONObject();
        JSONObject pattern = style == null ? null : object(style.get("n"));
        String fa = pattern != null && pattern.get("pattern") instanceof String && !((String) pattern.get("pattern")).isEmpty()
                ? (String) pattern.get("pattern") : "General";
        // 1. 值与类型
        JSONObject custom = object(cell.get(KEY_CUSTOM));
        JSONArray runs = richRuns(object(cell.get("p")));
        Object value = cell.get("v");
        Integer type = toInt(cell.get("t"));
        JSONObject body = object(cell.get("p")) == null ? null : object(object(cell.get("p")).get("body"));
        JSONObject customRanges = body != null && body.get("customRanges") instanceof List && !((List<?>) body.get("customRanges")).isEmpty()
                ? new JSONObject().fluentPut("dataStream", body.get("dataStream")).fluentPut("customRanges", copy(body.get("customRanges"))) : null;
        if (runs != null && customRanges != null && runs.size() == 1 && ((JSONObject) runs.get(0)).size() == 1
                && ((JSONObject) runs.get(0)).get(KEY_VALUE) instanceof String && ((String) ((JSONObject) runs.get(0)).get(KEY_VALUE)).indexOf('\n') < 0) {
            // 只有超链接、没有分段字体的单行文字：按普通文本读，见 KEY_CUSTOM_RANGES
            value = ((JSONObject) runs.get(0)).get(KEY_VALUE);
            type = VALUE_TYPE_STRING;
            runs = null;
            v.put(KEY_CUSTOM_RANGES, customRanges);
        }
        if (runs != null) {
            JSONObject ct = new JSONObject().fluentPut("fa", fa).fluentPut("t", "inlineStr").fluentPut(KEY_INLINE_STRINGS, runs);
            if (customRanges != null) {
                ct.put(KEY_CUSTOM_RANGES, customRanges);
            }
            v.put(KEY_CELL_TYPE, ct);
        } else if (value != null) {
            // 值类型：custom 里记了的以它为准，否则按值与格式得出，见 AjUniverSnapshotUtil#naturalType
            Object mark = custom == null ? null : custom.get(KEY_CELL_TYPE_MARK);
            String cellType = mark instanceof String && ((String) mark).length() == 1 && "nsdebg".contains((String) mark)
                    ? (String) mark : naturalType(value, type, fa);
            if ((type != null && type == VALUE_TYPE_BOOLEAN) || value instanceof Boolean) {
                boolean flag = isTrue(value) || StrUtil.equalsIgnoreCase("TRUE", value.toString());
                v.put(KEY_VALUE, flag);
                v.put(KEY_DISPLAY, flag ? "TRUE" : "FALSE");
            } else if (value instanceof Number && (type == null || type == VALUE_TYPE_NUMBER)) {
                v.put(KEY_VALUE, value);
                // 显示文本按数字格式，同 AjExcelSheetExpander 展开数值时的写法
                v.put(KEY_DISPLAY, "General".equals(fa) ? plain((Number) value) : format((Number) value, fa));
            } else {
                String text = value instanceof Number ? plain((Number) value) : value.toString();
                v.put(KEY_VALUE, text);
                v.put(KEY_DISPLAY, text);
            }
            v.put(KEY_CELL_TYPE, new JSONObject().fluentPut("fa", fa).fluentPut("t", cellType));
        } else if (!"General".equals(fa)) {
            v.put(KEY_CELL_TYPE, new JSONObject().fluentPut("fa", fa).fluentPut("t", naturalType("", VALUE_TYPE_STRING, fa)));
        }
        // 2. 公式：共享公式按相对位置还原
        Object formula = cell.get("f");
        if (!(formula instanceof String) || ((String) formula).isEmpty()) {
            Object[] origin = cell.get("si") instanceof String ? sharedFormulas.get(cell.get("si")) : null;
            formula = origin == null ? null : shiftFormula((String) origin[2], r - (Integer) origin[0], c - (Integer) origin[1]);
        }
        if (formula instanceof String && !((String) formula).isEmpty()) {
            v.put(KEY_FORMULA, ((String) formula).startsWith("=") ? formula : "=" + formula);
        }
        // 3. 样式、扩展属性
        readStyle(style, v, defaultVertical);
        if (custom != null) {
            for (String key : new String[]{KEY_AUTO, KEY_EXPAND, KEY_GROUP, KEY_HIDE_IF}) {
                if (custom.get(key) != null) {
                    v.put(key, custom.get(key));
                }
            }
        }
        return v;
    }

    /**
     * 样式读成值对象上的键，枚举换算是写出器的反方向，见 AjUniverSnapshotWriter#toStyle
     *
     * @param defaultVertical 工作表默认的垂直对齐，没有时为 null
     */
    private static void readStyle(JSONObject style, JSONObject v, Integer defaultVertical) {
        if (style != null) {
            // 1. 字体、背景色
            readFont(style, v);
            String bg = rgb(style.get("bg"));
            if (bg != null) {
                v.put("bg", bg);
            }
            // 2. 水平对齐、换行、旋转：枚举值换算，取值不在范围内的不写（按内部模型的缺省）
            Integer ht = toInt(style.get("ht"));
            if (ht != null && ht >= 1 && ht <= 3) {
                v.put("ht", ht == 2 ? 0 : ht == 1 ? 1 : 2);
            }
            Integer tb = toInt(style.get("tb"));
            if (tb != null && tb >= 1 && tb <= 3) {
                v.put("tb", tb == 2 ? 0 : tb == 1 ? 1 : 2);
            }
            JSONObject rotation = object(style.get("tr"));
            if (rotation != null) {
                Integer angle = toInt(rotation.get("a"));
                int tr = isTrue(rotation.get("v")) ? 3 : angle == null ? 0 : angle == -45 ? 1 : angle == 45 ? 2
                        : angle == -90 ? 4 : angle == 90 ? 5 : 0;
                if (tr > 0) {
                    v.put("tr", tr);
                }
            }
        }
        // 3. 垂直对齐：单元格没有设置时按工作表默认，再没有是 Univer 的靠下；居中是内部模型的缺省值，不写
        Integer vt = style == null ? null : toInt(style.get("vt"));
        if (vt == null || vt < 1 || vt > 3) {
            vt = defaultVertical == null || defaultVertical < 1 || defaultVertical > 3 ? 3 : defaultVertical;
            if (vt == 2) {
                return;
            }
        }
        v.put("vt", vt == 2 ? 0 : vt == 1 ? 1 : 2);
    }

    /**
     * 字体样式：单元格与富文本的文本区间共用
     */
    private static void readFont(JSONObject style, JSONObject v) {
        // 字体名、字号（整数读成整数）、粗体、斜体、颜色、删除线、下划线；开关类只在为真时写，键名换成内部模型的
        Object ff = style.get("ff");
        if (ff instanceof String && !((String) ff).isEmpty()) {
            v.put("ff", ff);
        }
        Double fs = toDouble(style.get("fs"));
        if (fs != null && fs > 0) {
            v.put("fs", fs == Math.rint(fs) ? (Object) fs.intValue() : fs);
        }
        if (isTrue(style.get("bl"))) {
            v.put("bl", 1);
        }
        if (isTrue(style.get("it"))) {
            v.put("it", 1);
        }
        String fc = rgb(style.get("cl"));
        if (fc != null) {
            v.put("fc", fc);
        }
        JSONObject strike = object(style.get("st"));
        if (strike != null && isTrue(strike.get("s"))) {
            v.put("cl", 1);
        }
        JSONObject underline = object(style.get("ul"));
        if (underline != null && isTrue(underline.get("s"))) {
            v.put("ul", 1); // 导出读 ul
            v.put("un", 1); // AjExcelPreviewUtil 把换行文本拆成富文本段时复制的是 un
        }
    }

    /**
     * @return 颜色对象 {rgb} 里的颜色文本，如 #FF0000；没有时返回 null；只认 rgb，其他写法（如主题色 th）按没有颜色处理
     */
    private static String rgb(Object color) {
        JSONObject object = object(color);
        Object rgb = object == null ? null : object.get("rgb");
        return rgb instanceof String && !((String) rgb).isEmpty() ? (String) rgb : null;
    }

    /**
     * 数值按数字格式得出显示文本；格式无法应用时退回数值本身的文本
     */
    private static String format(Number number, String fa) {
        try {
            return new DataFormatter().formatRawCellContents(number.doubleValue(), -1, fa);
        } catch (RuntimeException ex) {
            return plain(number);
        }
    }

    /**
     * 数值的常规显示文本：整数（绝对值小于 1e15，double 能精确表示）不带小数点，BigDecimal 去掉小数末尾的 0 且不用科学计数法，
     * 其他同 toString。hutool 的 NumberUtil.toStr 对 1.23456789012E11 这类 double 仍是科学计数法，所以不替换
     */
    private static String plain(Number number) {
        if (number instanceof BigDecimal) {
            return ((BigDecimal) number).stripTrailingZeros().toPlainString();
        }
        double value = number.doubleValue();
        return value == Math.rint(value) && Math.abs(value) < 1e15 ? String.valueOf((long) value) : number.toString();
    }

    /**
     * 富文本文档 → 文本段：按文本区间切开，段落（\r）还原成段内换行；没有内容时返回 null
     */
    private static JSONArray richRuns(JSONObject document) {
        // 1. 数据流去掉文档结尾的 \r\n
        JSONObject body = document == null ? null : object(document.get("body"));
        Object stream = body == null ? null : body.get("dataStream");
        if (!(stream instanceof String)) {
            return null;
        }
        String text = (String) stream;
        if (text.endsWith("\r\n")) {
            text = text.substring(0, text.length() - 2);
        }
        if (text.isEmpty()) {
            return null;
        }
        // 2. 文本区间按起点排序，区间之外的文字是没有样式的段
        TreeMap<Integer, JSONObject> runs = new TreeMap<>();
        if (body.get("textRuns") instanceof List) {
            for (Object item : (List<?>) body.get("textRuns")) {
                JSONObject run = object(item);
                Integer start = run == null ? null : toInt(run.get("st"));
                Integer end = run == null ? null : toInt(run.get("ed"));
                if (start != null && end != null && start >= 0 && end > start) {
                    runs.put(start, run);
                }
            }
        }
        // 3. 依次切段：区间前的空隙是无样式段，区间本身带字体样式；重叠的区间从上一段的终点接着切
        JSONArray result = new JSONArray();
        int position = 0;
        for (Map.Entry<Integer, JSONObject> entry : runs.entrySet()) {
            int start = Math.min(Math.max(entry.getKey(), position), text.length());
            int end = Math.min(toInt(entry.getValue().get("ed")), text.length());
            if (start > position) {
                result.add(new JSONObject().fluentPut(KEY_VALUE, lines(text.substring(position, start))));
            }
            if (end > start) {
                JSONObject run = new JSONObject().fluentPut(KEY_VALUE, lines(text.substring(start, end)));
                JSONObject style = object(entry.getValue().get("ts"));
                if (style != null) {
                    readFont(style, run);
                }
                result.add(run);
                position = end;
            }
        }
        if (position < text.length()) {
            result.add(new JSONObject().fluentPut(KEY_VALUE, lines(text.substring(position))));
        }
        return result.isEmpty() ? null : result;
    }

    /**
     * 段落符 \r 还原成内部模型富文本段里的换行 \r\n
     */
    private static String lines(String text) {
        return text.replace("\r", "\r\n");
    }

    /**
     * 单元格四条边 → borderInfo 的单格条目 {row_index, col_index, l, r, t, b}；没有边时返回 null
     */
    private static JSONObject borderValue(JSONObject bd, int r, int c) {
        if (bd == null) {
            return null;
        }
        // 逐条边：线型编号两边相同（1 ~ 13），无效的边跳过；没有颜色时按黑色
        JSONObject value = new JSONObject().fluentPut("row_index", r).fluentPut("col_index", c);
        boolean any = false;
        for (String side : new String[]{"l", "r", "t", "b"}) {
            JSONObject line = object(bd.get(side));
            Integer style = line == null ? null : toInt(line.get("s"));
            if (style == null || style < 1 || style > 13) {
                continue;
            }
            String color = rgb(line.get("cl"));
            value.put(side, new JSONObject().fluentPut("style", style).fluentPut("color", color == null ? "#000000" : color));
            any = true;
        }
        return any ? value : null;
    }

    // ========== 公式 ==========

    /**
     * 共享公式的起点：共享编号 → {行, 列, 公式文本}，取第一个带公式文本的格
     */
    private static Map<String, Object[]> sharedFormulas(JSONObject matrix) {
        Map<String, Object[]> origins = new HashMap<>();
        if (matrix == null) {
            return origins;
        }
        // 遍历所有带共享编号与公式文本的格；同一编号有多个时取最靠上、再靠左的（矩阵遍历顺序不保证按行列排序）
        for (Map.Entry<String, Object> rowEntry : matrix.entrySet()) {
            Integer r = toInt(rowEntry.getKey());
            JSONObject row = object(rowEntry.getValue());
            if (r == null || row == null) {
                continue;
            }
            for (Map.Entry<String, Object> cellEntry : row.entrySet()) {
                Integer c = toInt(cellEntry.getKey());
                JSONObject cell = object(cellEntry.getValue());
                if (c == null || cell == null || !(cell.get("si") instanceof String) || !(cell.get("f") instanceof String)
                        || ((String) cell.get("f")).isEmpty()) {
                    continue;
                }
                Object[] exists = origins.get(cell.get("si"));
                if (exists == null || r < (Integer) exists[0] || (r.equals(exists[0]) && c < (Integer) exists[1])) {
                    origins.put((String) cell.get("si"), new Object[]{r, c, cell.get("f")});
                }
            }
        }
        return origins;
    }

    /**
     * 公式里的相对引用按行、列偏移平移，绝对引用（带 $ 的部分）不动；字符串、带引号的工作表名里的内容不动。
     * 平移后越界的引用写成 #REF!
     */
    static String shiftFormula(String formula, int rowOffset, int columnOffset) {
        if (rowOffset == 0 && columnOffset == 0) {
            return formula;
        }
        // 从左到右扫描，每次消费一段：引号内容、单元格引用、标识符或单个字符
        StringBuilder result = new StringBuilder();
        int i = 0;
        while (i < formula.length()) {
            char ch = formula.charAt(i);
            if (ch == '"' || ch == '\'') { // 字符串、带引号的工作表名：原样到配对的引号（连写两个是转义）
                int end = i + 1;
                while (end < formula.length()) {
                    if (formula.charAt(end) == ch) {
                        if (end + 1 < formula.length() && formula.charAt(end + 1) == ch) {
                            end += 2;
                            continue;
                        }
                        break;
                    }
                    end++;
                }
                end = Math.min(end + 1, formula.length());
                result.append(formula, i, end);
                i = end;
                continue;
            }
            Matcher matcher = CELL_REFERENCE.matcher(formula);
            matcher.region(i, formula.length());
            // 前面是 [ 的是结构化引用里的列名（如 Table1[Q1]），不是单元格引用
            boolean boundary = i == 0 || !(Character.isLetterOrDigit(formula.charAt(i - 1)) || formula.charAt(i - 1) == '_'
                    || formula.charAt(i - 1) == '.' || formula.charAt(i - 1) == '[');
            if (boundary && matcher.lookingAt()) {
                // 后面紧跟字母数字、下划线、( 或 ! 的不是引用：函数名（如 LOG10(）、工作表名（如 Q1!A1 的 Q1）
                int end = matcher.end();
                boolean followed = end < formula.length() && (Character.isLetterOrDigit(formula.charAt(end))
                        || formula.charAt(end) == '_' || formula.charAt(end) == '(' || formula.charAt(end) == '!');
                if (!followed) {
                    result.append(shiftReference(matcher, rowOffset, columnOffset));
                    i = end;
                    continue;
                }
            }
            // 不是引用：整段标识符（函数名、名称）原样跳过，避免从中间再匹配
            if (Character.isLetter(ch) || ch == '_') {
                int end = i + 1;
                while (end < formula.length() && (Character.isLetterOrDigit(formula.charAt(end)) || formula.charAt(end) == '_'
                        || formula.charAt(end) == '.')) {
                    end++;
                }
                result.append(formula, i, end);
                i = end;
                continue;
            }
            result.append(ch);
            i++;
        }
        return result.toString();
    }

    /**
     * 平移一个单元格引用，如 A1 平移 (1, 1) 得 B2，$A1 只平移行
     *
     * @param matcher 匹配到 {@link #CELL_REFERENCE} 的结果：1 列的 $、2 列字母、3 行的 $、4 行号
     * @return 平移后的引用；越界时为 #REF!
     */
    private static String shiftReference(Matcher matcher, int rowOffset, int columnOffset) {
        // 1. 列字母 → 从 0 开始的列下标（A 为 0，Z 为 25，AA 为 26），相对的部分加上偏移
        boolean absoluteColumn = !matcher.group(1).isEmpty();
        boolean absoluteRow = !matcher.group(3).isEmpty();
        int column = 0;
        for (char letter : matcher.group(2).toUpperCase().toCharArray()) {
            column = column * 26 + (letter - 'A' + 1);
        }
        column = column - 1 + (absoluteColumn ? 0 : columnOffset);
        long row = Long.parseLong(matcher.group(4)) - 1 + (absoluteRow ? 0 : rowOffset);
        if (column < 0 || column > MAX_COLUMN_INDEX || row < 0 || row > MAX_ROW_INDEX) {
            return "#REF!";
        }
        // 2. 列下标转回字母，保留原来的 $
        StringBuilder letters = new StringBuilder();
        for (int index = column; index >= 0; index = index / 26 - 1) {
            letters.insert(0, (char) ('A' + index % 26));
        }
        return matcher.group(1) + letters + matcher.group(3) + (row + 1);
    }

    // ========== 图片、图表 ==========

    /**
     * 绘图项读成图片 images、图表 chart。位置以单元格锚点为准，按行高列宽换算成像素（两边一格占的像素相同，见写出器的类注释）；
     * 没有锚点时取缓存的像素位置，减去行号列标占的宽高
     */
    private static void readDrawings(JSONObject drawing, JSONObject sheet, JSONObject source,
                                     AjUniverSnapshotWriter.Axis rows, AjUniverSnapshotWriter.Axis columns) {
        JSONObject data = drawing == null ? null : object(drawing.get("data"));
        if (data == null) {
            return;
        }
        // 1. 顺序：按 order，order 之外的排在后面
        List<String> ids = new ArrayList<>();
        if (drawing.get("order") instanceof List) {
            for (Object id : (List<?>) drawing.get("order")) {
                if (id instanceof String && data.containsKey(id)) {
                    ids.add((String) id);
                }
            }
        }
        for (String id : data.keySet()) {
            if (!ids.contains(id)) {
                ids.add(id);
            }
        }
        // 2. 逐个绘图项：没有类型或位置大小的跳过
        JSONObject images = new JSONObject();
        JSONArray charts = new JSONArray();
        for (String id : ids) {
            JSONObject item = object(data.get(id));
            JSONObject transform = item == null ? null : object(item.get("transform"));
            Integer type = item == null ? null : toInt(item.get("drawingType"));
            Double left = transform == null ? null : toDouble(transform.get("left"));
            Double top = transform == null ? null : toDouble(transform.get("top"));
            Double width = transform == null ? null : toDouble(transform.get("width"));
            Double height = transform == null ? null : toDouble(transform.get("height"));
            if (type == null || left == null || top == null || width == null || height == null) {
                continue;
            }
            // 2.1 左上角：有锚点按锚点换算；没有时用缓存的像素位置，去掉行号栏、列标栏
            JSONObject anchor = object(item.get("sheetTransform")) != null ? object(item.get("sheetTransform"))
                    : object(item.get("axisAlignSheetTransform"));
            JSONObject from = anchor == null ? null : object(anchor.get("from"));
            Integer fromRow = from == null ? null : toInt(from.get("row"));
            Integer fromColumn = from == null ? null : toInt(from.get("column"));
            if (fromRow != null && fromColumn != null && fromRow >= 0 && fromColumn >= 0) {
                Double rowOffset = toDouble(from.get("rowOffset"));
                Double columnOffset = toDouble(from.get("columnOffset"));
                left = columns.position(fromColumn, columnOffset == null ? 0 : columnOffset);
                top = rows.position(fromRow, rowOffset == null ? 0 : rowOffset);
            } else {
                double[] header = AjUniverSnapshotWriter.headerSize(source);
                left = Math.max(0, left - header[0]);
                top = Math.max(0, top - header[1]);
            }
            // 2.2 图片带上绘图项原文（写出器在它之上改位置）；图表只认本系统注册的组件，其他浮动 DOM 不读
            if (type == DRAWING_TYPE_IMAGE && item.get("source") instanceof String) {
                // 裁剪：绘图项的位置是可见区域，srcRect 是整张图在四边各超出可见区域的像素（与位置同一比例，
                // 见 Univer 图片的 calculateTransformWithSrcRect）；内部模型的 default 是整张图、crop 是其中的可见区域
                JSONObject srcRect = object(item.get("srcRect"));
                double cropLeft = cropEdge(srcRect, "left");
                double cropTop = cropEdge(srcRect, "top");
                JSONObject box = new JSONObject().fluentPut("left", left - cropLeft).fluentPut("top", top - cropTop)
                        .fluentPut("width", width + cropLeft + cropEdge(srcRect, "right"))
                        .fluentPut("height", height + cropTop + cropEdge(srcRect, "bottom"));
                images.put(id, new JSONObject().fluentPut("type", "3").fluentPut("src", item.get("source"))
                        .fluentPut("default", box)
                        .fluentPut("crop", new JSONObject().fluentPut("width", width).fluentPut("height", height)
                                .fluentPut("offsetLeft", cropLeft).fluentPut("offsetTop", cropTop))
                        .fluentPut(KEY_DRAWING_STASH, copy(item)));
            } else if (type == DRAWING_TYPE_DOM && CHART_COMPONENT_KEY.equals(item.get("componentKey"))) {
                JSONObject chart = object(item.get("data")) == null ? new JSONObject() : object(copy(item.get("data")));
                chart.put("chart_id", id);
                chart.put("left", left);
                chart.put("top", top);
                chart.put("width", width);
                chart.put("height", height);
                charts.add(chart);
            }
        }
        if (!images.isEmpty()) {
            sheet.put(KEY_IMAGES, images);
        }
        if (!charts.isEmpty()) {
            sheet.put(AjExcelChartUtil.KEY_CHART, charts);
        }
    }

    /**
     * @return 裁剪框一边的像素数；没有或为负时按 0（负值表示可见区域超出原图，内部模型的 crop 只能取原图之内，按这一边没裁剪处理）
     */
    private static double cropEdge(JSONObject srcRect, String key) {
        Double value = srcRect == null ? null : toDouble(srcRect.get(key));
        return value == null || value < 0 ? 0 : value;
    }

}
