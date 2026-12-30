package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONWriter;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelSheetConstants.*;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjUniverSnapshotUtil.*;

/**
 * 内部模型（工作表数组）写成 Univer 工作簿快照（上游跟进 AF.24），与 {@link AjUniverSnapshotReader} 成对：
 * 1. 预览（含匿名分享）：展开、重算之后的工作表写成快照返回给查看器，见 {@link #writePreview}。
 *    公式格只下发重算后的值，不下发公式：查看器不在浏览器里重算，显示的值与 xlsx、PDF、Word 同出自服务端的 POI；
 *    公式文本另放在单元格 custom.ajFormula，仅供查看
 *    设计器保存的模板不经过这里（前端提交的快照原样落库），所以只有预览这一种写法
 *
 * 对应关系（内部模型 → 快照）：
 * 1. 行高、列宽：内部模型的 rowlen、columnlen 不含 1 像素网格线，旧预览里一格实际占「值 + 1」像素；快照的 h、w 是整格间距，
 *    所以写出时加 1、读入时减 1。这样屏幕上的格子大小、图片与图表的像素位置都和旧预览相同，导出用的数值也不变
 * 2. 样式：集中到快照的 styles 表按编号引用；垂直、水平对齐、换行、旋转的枚举值两边不同，逐项换算，见 {@link #toStyle}
 * 3. 边框：config.borderInfo（单格、选区两种）按 AjXlsExportUtil 的规则摊到每个单元格的四条边；线型编号两边相同，原样传递
 * 4. 合并：config.merge → mergeData
 * 5. 富文本（ct.s 文本段）→ 单元格的 p 文档；段内换行成为段落
 * 6. 图片 images、图表 chart → 绘图资源里的浮动图片、浮动 DOM。位置以单元格锚点（所在的格与格内偏移）为准，按行高列宽由像素位置换算：
 *    Univer 载入时按锚点摆放，绘图项里的像素位置只是缓存，而且含行号列标占的宽高（随是否隐藏行号列标变化）
 * 7. 单元格的扩展属性 auto、expand、group、hideIf → 单元格 custom 的同名键；按值与格式推不出来的值类型另记在 custom，
 *    见 AjUniverSnapshotUtil#KEY_CELL_TYPE_MARK
 * 8. 查看设置 ajViewConfig → 工作簿 custom.ajViewConfig
 * 9. 读取器暂存的 Univer 自有内容（默认样式、冻结、缩放、其他插件的资源等）原样写回
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AjUniverSnapshotWriter {

    /**
     * 预览用：公式格只写重算后的值
     *
     * @param sheets 展开、重算后的工作表（内部模型）
     * @return 快照
     */
    public static JSONObject writePreview(List<? extends Map<String, Object>> sheets) {
        // 1. 工作簿：读取器暂存的键原样写回，没有时用默认值
        JSONObject stash = sheets.isEmpty() || sheets.get(0) == null ? null : object(sheets.get(0).get(KEY_WORKBOOK_STASH));
        JSONObject snapshot = new JSONObject();
        String unitId = stash != null && stash.get("id") instanceof String ? stash.getString("id") : "aj-excel";
        snapshot.put("id", unitId);
        snapshot.put("name", stash != null && stash.get("name") instanceof String ? stash.getString("name") : "");
        snapshot.put("appVersion", stash != null && stash.get("appVersion") instanceof String ? stash.getString("appVersion") : APP_VERSION);
        snapshot.put("locale", stash != null && stash.get("locale") instanceof String ? stash.getString("locale") : "zh-CN");
        if (stash != null) {
            for (String key : new String[]{KEY_DEFAULT_STYLE, "calculationSettings", "dateSystem"}) {
                if (stash.get(key) != null) {
                    snapshot.put(key, copy(stash.get(key)));
                }
            }
        }

        // 2. 工作表
        StyleTable styles = new StyleTable();
        JSONArray sheetOrder = new JSONArray();
        JSONObject sheetMap = new JSONObject();
        JSONObject drawings = new JSONObject();
        Set<String> usedIds = new HashSet<>();
        for (int i = 0; i < sheets.size(); i++) {
            Map<String, Object> sheet = sheets.get(i);
            if (sheet == null) {
                continue;
            }
            String sheetId = sheetId(sheet, i, usedIds);
            sheetOrder.add(sheetId);
            sheetMap.put(sheetId, writeSheet(sheet, sheetId, unitId, styles, drawings));
        }
        if (sheetOrder.isEmpty()) { // 至少一个工作表
            sheetOrder.add("sheet-1");
            sheetMap.put("sheet-1", new JSONObject().fluentPut("id", "sheet-1").fluentPut("name", "Sheet1")
                    .fluentPut("rowCount", INTERNAL_DEFAULT_ROW_COUNT).fluentPut("columnCount", INTERNAL_DEFAULT_COLUMN_COUNT)
                    .fluentPut(KEY_SHEET_CELL_DATA, new JSONObject()));
        }
        snapshot.put(KEY_STYLES, styles.toJson());
        snapshot.put(KEY_SHEET_ORDER, sheetOrder);
        snapshot.put(KEY_SHEETS, sheetMap);

        // 3. 资源：其他插件的原样写回；绘图资源按图片、图表重建
        JSONArray resources = new JSONArray();
        if (stash != null && stash.get(KEY_RESOURCES) instanceof List) {
            for (Object item : (List<?>) stash.get(KEY_RESOURCES)) {
                JSONObject resource = object(item);
                if (resource != null && !RESOURCE_DRAWING.equals(resource.get("name"))) {
                    resources.add(copy(resource));
                }
            }
        }
        if (!drawings.isEmpty()) {
            resources.add(new JSONObject().fluentPut("name", RESOURCE_DRAWING).fluentPut("data", JSON.toJSONString(drawings)));
        }
        snapshot.put(KEY_RESOURCES, resources);

        // 4. custom：格式版本标记、查看设置
        JSONObject custom = stash != null && object(stash.get(KEY_CUSTOM)) != null ? (JSONObject) copy(stash.get(KEY_CUSTOM)) : new JSONObject();
        markFormat(custom);
        Object viewConfig = viewConfig(sheets);
        if (viewConfig != null) {
            custom.put(KEY_CUSTOM_VIEW_CONFIG, copy(viewConfig));
        } else {
            custom.remove(KEY_CUSTOM_VIEW_CONFIG);
        }
        snapshot.put(KEY_CUSTOM, custom);
        return snapshot;
    }

    /**
     * 第一个带查看设置的工作表上的设置，同 AjXlsExportUtil#getViewConfig
     */
    private static Object viewConfig(List<? extends Map<String, Object>> sheets) {
        for (Map<String, Object> sheet : sheets) {
            if (sheet != null && sheet.get(KEY_VIEW_CONFIG) instanceof Map) {
                return sheet.get(KEY_VIEW_CONFIG);
            }
        }
        return null;
    }

    /**
     * 工作表编号：读取器暂存的编号优先，其次工作表的 index，都没有或重复时按序号生成
     */
    private static String sheetId(Map<String, Object> sheet, int position, Set<String> usedIds) {
        JSONObject stash = object(sheet.get(KEY_SHEET_STASH));
        Object id = stash != null && stash.get("id") != null ? stash.get("id") : sheet.get("index");
        String text = id == null ? "" : id.toString().trim();
        if (text.isEmpty() || usedIds.contains(text)) {
            text = "sheet-" + (position + 1);
            while (usedIds.contains(text)) {
                text = text + "-1";
            }
        }
        usedIds.add(text);
        return text;
    }

    // ========== 工作表 ==========

    /**
     * 一个工作表（内部模型）写成快照的工作表，对应关系见类注释
     *
     * @param sheetId  工作表编号，见 {@link #sheetId}
     * @param unitId   工作簿编号，写进绘图项
     * @param styles   工作簿的样式表，本表用到的样式登记进去
     * @param drawings 工作簿的绘图资源，本表有图片、图表时放入 {工作表编号: {data, order}}
     * @return 快照的工作表
     */
    private static JSONObject writeSheet(Map<String, Object> sheet, String sheetId, String unitId, StyleTable styles,
                                         JSONObject drawings) {
        // 1. 基本信息：读取器暂存的 Univer 自有键先写回，再写内部模型管的键
        JSONObject stash = object(sheet.get(KEY_SHEET_STASH));
        JSONObject out = stash == null ? new JSONObject() : (JSONObject) copy(stash);
        // 默认样式在快照里原是样式编号的：登记进新的样式表，仍写编号
        if (out.remove(KEY_STYLE_REF) != null && object(out.get(KEY_DEFAULT_STYLE)) != null) {
            out.put(KEY_DEFAULT_STYLE, styles.intern(object(out.get(KEY_DEFAULT_STYLE))));
        }
        out.put("id", sheetId);
        Object name = sheet.get(KEY_NAME);
        out.put("name", name == null || name.toString().isEmpty() ? "Sheet" + sheetId : name.toString());
        out.put("hidden", isTrue(sheet.get("hide")) ? 1 : 0);
        JSONObject config = object(sheet.get(KEY_CONFIG));
        if (config == null) {
            config = new JSONObject();
        }
        Axis rows = new Axis(object(config.get("rowlen")), object(config.get(KEY_ROW_HIDDEN)),
                positive(sheet.get("defaultRowHeight"), INTERNAL_DEFAULT_ROW_HEIGHT), MAX_ROW_INDEX);
        Axis columns = new Axis(object(config.get("columnlen")), object(config.get("colhidden")),
                positive(sheet.get("defaultColWidth"), INTERNAL_DEFAULT_COLUMN_WIDTH), MAX_COLUMN_INDEX);
        out.put("defaultRowHeight", rows.defaultLength + 1);
        out.put("defaultColumnWidth", columns.defaultLength + 1);

        // 2. 单元格、边框、合并
        Map<Long, CellDraft> cells = new LinkedHashMap<>();
        int[] used = {-1, -1}; // 用到的最大行号、列号
        readCells(sheet, cells, used);
        applyBorders(config.get("borderInfo"), cells, used);
        JSONArray mergeData = mergeData(sheet, config, cells, used);
        out.put(KEY_MERGE_DATA, mergeData);

        // 3. 行列数：不小于用到的范围
        int rowCount = Math.max(positive(sheet.get("row"), INTERNAL_DEFAULT_ROW_COUNT), used[0] + 1);
        int columnCount = Math.max(positive(sheet.get("column"), INTERNAL_DEFAULT_COLUMN_COUNT), used[1] + 1);
        out.put("rowCount", Math.min(rowCount, MAX_ROW_INDEX + 1));
        out.put("columnCount", Math.min(columnCount, MAX_COLUMN_INDEX + 1));

        // 4. 单元格矩阵：样式落到 styles 表
        TreeMap<Integer, TreeMap<Integer, JSONObject>> matrix = new TreeMap<>();
        for (Map.Entry<Long, CellDraft> entry : cells.entrySet()) {
            CellDraft draft = entry.getValue();
            if (draft.style != null && !draft.style.isEmpty()) {
                draft.cell.put("s", styles.intern(draft.style));
            }
            if (draft.cell.isEmpty()) {
                continue;
            }
            matrix.computeIfAbsent(keyRow(entry.getKey()), k -> new TreeMap<>()).put(keyColumn(entry.getKey()), draft.cell);
        }
        JSONObject cellData = new JSONObject();
        for (Map.Entry<Integer, TreeMap<Integer, JSONObject>> row : matrix.entrySet()) {
            JSONObject rowObject = new JSONObject();
            for (Map.Entry<Integer, JSONObject> cell : row.getValue().entrySet()) {
                rowObject.put(String.valueOf(cell.getKey()), cell.getValue());
            }
            cellData.put(String.valueOf(row.getKey()), rowObject);
        }
        out.put(KEY_SHEET_CELL_DATA, cellData);

        // 5. 行高、列宽、隐藏：显式的行高不让 Univer 自动撑高（ia 为 0），同旧预览
        out.put(KEY_ROW_DATA, rows.toData("h", true, stash == null ? null : object(stash.get(KEY_ROW_DATA)), styles));
        out.put(KEY_COLUMN_DATA, columns.toData("w", false, stash == null ? null : object(stash.get(KEY_COLUMN_DATA)), styles));

        // 6. 图片、图表
        JSONObject data = new JSONObject();
        JSONArray order = new JSONArray();
        double[] header = headerSize(stash);
        writeImages(sheet.get(KEY_IMAGES), unitId, sheetId, rows, columns, header, data, order);
        writeCharts(sheet.get(AjExcelChartUtil.KEY_CHART), unitId, sheetId, rows, columns, header, data, order);
        if (!data.isEmpty()) {
            drawings.put(sheetId, new JSONObject().fluentPut("data", data).fluentPut("order", order));
        }
        return out;
    }

    /**
     * 行号栏的宽、列标栏的高（像素），隐藏时为 0：Univer 绘图项里缓存的像素位置从画布左上角算起，含这两段
     *
     * @return {行号栏的宽, 列标栏的高}
     */
    static double[] headerSize(JSONObject sheet) {
        JSONObject rowHeader = sheet == null ? null : object(sheet.get("rowHeader"));
        JSONObject columnHeader = sheet == null ? null : object(sheet.get("columnHeader"));
        Double width = rowHeader == null ? null : toDouble(rowHeader.get("width"));
        Double height = columnHeader == null ? null : toDouble(columnHeader.get("height"));
        return new double[]{rowHeader != null && isTrue(rowHeader.get("hidden")) ? 0 : width == null ? 46 : width,
                columnHeader != null && isTrue(columnHeader.get("hidden")) ? 0 : height == null ? 20 : height};
    }

    // ========== 单元格 ==========

    /**
     * 组装中的单元格：样式先单独放着，边框叠加完再落到 styles 表
     */
    private static final class CellDraft {

        /**
         * 快照的单元格：值、类型、文档、扩展属性
         */
        private final JSONObject cell = new JSONObject();
        /**
         * 单元格样式，边框叠加完再登记到 styles 表；没有样式时为 null
         */
        private JSONObject style;

        private JSONObject style() {
            if (style == null) {
                style = new JSONObject();
            }
            return style;
        }

    }

    /**
     * 读入工作表的单元格 celldata（同一位置后写的覆盖先写的）
     */
    private static void readCells(Map<String, Object> sheet, Map<Long, CellDraft> cells, int[] used) {
        Object cellData = sheet.get(KEY_CELL_DATA);
        if (!(cellData instanceof List)) {
            return;
        }
        // 逐个 {r, c, v} 转成单元格草稿；缺行号或列号的项跳过
        for (Object item : (List<?>) cellData) {
            JSONObject cell = object(item);
            Integer r = cell == null ? null : toInt(cell.get(KEY_ROW));
            Integer c = cell == null ? null : toInt(cell.get(KEY_COLUMN));
            if (r != null && c != null) {
                putCell(cells, used, r, c, cell.get(KEY_VALUE));
            }
        }
    }

    /**
     * 一个值对象转成单元格草稿：值、样式、扩展属性，并更新用到的最大行号、列号。超出 xlsx 范围、没有值对象的跳过
     *
     * @param rawValue 内部模型单元格的 v（值对象）
     */
    private static void putCell(Map<Long, CellDraft> cells, int[] used, int r, int c, Object rawValue) {
        if (r < 0 || c < 0 || r > MAX_ROW_INDEX || c > MAX_COLUMN_INDEX || rawValue == null) {
            return;
        }
        // 1. 值对象；不是对象时当作只有值
        CellDraft draft = new CellDraft();
        JSONObject v = rawValue instanceof Map ? object(rawValue) : new JSONObject().fluentPut(KEY_VALUE, rawValue);
        // 2. 值、样式（边框之后才叠加，先放在草稿上）、扩展属性
        writeValue(v, draft);
        JSONObject style = toStyle(v);
        if (!style.isEmpty()) {
            draft.style = style;
        }
        writeCustom(v, draft);
        // 3. 同一位置后写的覆盖先写的
        cells.put(cellKey(r, c), draft);
        used[0] = Math.max(used[0], r);
        used[1] = Math.max(used[1], c);
    }

    /**
     * 值、类型、公式、富文本。值类型 ct.t：n 数值、s 字符串、b 逻辑、d 日期、g/u 常规、e 错误、inlineStr 富文本
     */
    private static void writeValue(JSONObject v, CellDraft draft) {
        JSONObject ct = object(v.get(KEY_CELL_TYPE));
        // 1. 富文本：有文本段时写成文档。没有值的（同导出，AjXlsExportUtil#getInlineRuns），
        //    以及值类型是富文本的（AjExcelPreviewUtil#applyLineBreaks 把带换行的文本转成富文本时保留了值）
        Object raw = v.get(KEY_VALUE);
        if (ct != null && ct.get(KEY_INLINE_STRINGS) instanceof List && (raw == null || raw.toString().trim().isEmpty()
                || "inlineStr".equals(ct.get("t")))) {
            JSONObject document = richText((List<?>) ct.get(KEY_INLINE_STRINGS));
            if (document != null) {
                // 超链接等自定义区间：文字与读入时相同才写回（展开、换行处理改过文字的，区间的位置已对不上）
                JSONObject ranges = object(ct.get(KEY_CUSTOM_RANGES));
                JSONObject body = object(document.get("body"));
                if (ranges != null && body.get("dataStream").equals(ranges.get("dataStream"))) {
                    body.put("customRanges", copy(ranges.get("customRanges")));
                }
                draft.cell.put("p", document);
                return;
            }
        }
        // 1.1 带超链接的普通文本：文字与读入时相同才写成带链接区间的文档，否则按普通文本写
        JSONObject linked = object(v.get(KEY_CUSTOM_RANGES));
        if (linked != null && raw instanceof String && v.get(KEY_FORMULA) == null && (raw + "\r\n").equals(linked.get("dataStream"))) {
            JSONObject document = richText(Collections.singletonList(new JSONObject().fluentPut(KEY_VALUE, raw)));
            if (document != null) {
                object(document.get("body")).put("customRanges", copy(linked.get("customRanges")));
                draft.cell.put("p", document);
                return;
            }
        }
        // 2. 公式：预览只下发重算后的值，公式文本放在 custom 里供查看
        Object formula = v.get(KEY_FORMULA);
        if (formula instanceof String && !((String) formula).trim().isEmpty()) {
            String text = ((String) formula).trim();
            text = text.startsWith("=") ? text : "=" + text;
            custom(draft).put(KEY_PREVIEW_FORMULA, text);
        }
        // 3. 值：只认 v，同导出（AjXlsExportUtil#setValueAndFormat）；只有显示文本 m、没有 v 的单元格按没有值处理
        if (raw == null) {
            return;
        }
        String type = ct == null || ct.get("t") == null ? "" : ct.get("t").toString();
        if (raw instanceof Boolean || "b".equals(type)) {
            draft.cell.put("v", isTrue(raw) || StrUtil.equalsIgnoreCase("TRUE", raw.toString()) ? 1 : 0);
            draft.cell.put("t", VALUE_TYPE_BOOLEAN);
        } else if ("s".equals(type)) { // 字符串：数字也是文本，像数字的记成强制文本
            String text = raw instanceof Number ? plain((Number) raw) : raw.toString();
            draft.cell.put("v", text);
            draft.cell.put("t", toNumber(text) != null ? VALUE_TYPE_FORCE_STRING : VALUE_TYPE_STRING);
        } else if (raw instanceof Number) {
            draft.cell.put("v", raw);
            draft.cell.put("t", VALUE_TYPE_NUMBER);
        } else {
            // 数值类型的数字文本（数据集展开出来的）写成数值，同 AjXlsExportUtil 的 n；其他保持文本
            BigDecimal number = "n".equals(type) ? toNumber(raw.toString()) : null;
            draft.cell.put("v", number != null ? number : raw.toString());
            draft.cell.put("t", number != null ? VALUE_TYPE_NUMBER : VALUE_TYPE_STRING);
        }
        // 4. 值类型：按写出的值与格式推不出原类型时记在 custom
        if (!type.isEmpty() && "nsdebg".contains(type) && type.length() == 1) {
            Object fa = ct.get("fa");
            String natural = naturalType(draft.cell.get("v"), (Integer) draft.cell.get("t"),
                    fa instanceof String && !((String) fa).isEmpty() ? (String) fa : "General");
            if (!type.equals(natural)) {
                custom(draft).put(KEY_CELL_TYPE_MARK, type);
            }
        }
    }

    /**
     * @return 纯十进制数字文本（最多 15 位有效数字，不会丢精度）对应的数值；其他返回 null
     */
    private static BigDecimal toNumber(String text) {
        String value = text.trim();
        if (value.isEmpty() || value.length() > 17 || !value.matches("-?\\d+(\\.\\d+)?")) {
            return null;
        }
        return value.replace("-", "").replace(".", "").length() > 15 ? null : new BigDecimal(value);
    }

    /**
     * 字符串类型单元格里的数字转成文本：BigDecimal 用 toPlainString，不出现科学计数法；其他数字同 toString。
     * 不去小数末尾的 0（文本要与原值一致，如 1.50），所以不用 hutool 的 NumberUtil.toStr；只有这里用，不放到全局工具
     */
    private static String plain(Number number) {
        return number instanceof BigDecimal ? ((BigDecimal) number).toPlainString() : number.toString();
    }

    /**
     * 富文本的文本段 → 文档：各段文字连成数据流，段内换行成为段落（\r），结尾是 \r\n；有字体样式的段记成文本区间
     */
    private static JSONObject richText(List<?> runs) {
        // 1. 文本段连成数据流：换行统一成段落符 \r，空段跳过；有字体样式的段按 [起点, 终点) 记成文本区间
        StringBuilder stream = new StringBuilder();
        JSONArray textRuns = new JSONArray();
        for (Object item : runs) {
            JSONObject run = object(item);
            Object value = run == null ? null : run.get(KEY_VALUE);
            if (value == null) {
                continue;
            }
            String text = value.toString().replace("\r\n", "\r").replace('\n', '\r');
            if (text.isEmpty()) {
                continue;
            }
            int start = stream.length();
            stream.append(text);
            JSONObject style = toFontStyle(run);
            if (!style.isEmpty()) {
                textRuns.add(new JSONObject().fluentPut("st", start).fluentPut("ed", stream.length()).fluentPut("ts", style));
            }
        }
        if (stream.length() == 0) {
            return null;
        }
        // 2. Univer 文档的结构：数据流以 \r\n 结尾，每个 \r 是一个段落的结尾，最后的 \n 是节的结尾
        stream.append("\r\n");
        JSONArray paragraphs = new JSONArray();
        for (int i = 0; i < stream.length(); i++) {
            if (stream.charAt(i) == '\r') {
                paragraphs.add(new JSONObject().fluentPut("startIndex", i));
            }
        }
        JSONObject body = new JSONObject().fluentPut("dataStream", stream.toString()).fluentPut("textRuns", textRuns)
                .fluentPut("paragraphs", paragraphs)
                .fluentPut("sectionBreaks", new JSONArray().fluentAdd(new JSONObject().fluentPut("startIndex", stream.length() - 1)));
        return new JSONObject().fluentPut("id", "d").fluentPut("documentStyle", new JSONObject()).fluentPut("body", body);
    }

    /**
     * 单元格样式。枚举换算（内部模型 → 快照）：
     * 垂直 vt：0 居中 → 2，1 上 → 1，2 下 → 3；水平 ht：0 居中 → 2，1 左 → 1，2 右 → 3；
     * 换行 tb：0 截断 → 2，1 溢出 → 1，2 换行 → 3；旋转 tr：1 向上 45° → -45，2 向下 45° → 45，3 竖排，4 向上 90° → -90，5 向下 90° → 90
     */
    private static JSONObject toStyle(JSONObject v) {
        // 1. 字体、背景色
        JSONObject style = toFontStyle(v);
        Object bg = v.get("bg");
        if (bg instanceof String && !((String) bg).trim().isEmpty()) {
            style.put("bg", new JSONObject().fluentPut("rgb", ((String) bg).trim()));
        }
        // 2. 对齐、换行、旋转：枚举值逐项换算，取值不在范围内的不写（Univer 按自己的缺省显示）
        Integer ht = toInt(v.get("ht"));
        if (ht != null && ht >= 0 && ht <= 2) {
            style.put("ht", ht == 0 ? 2 : ht == 1 ? 1 : 3);
        }
        Integer vt = toInt(v.get("vt"));
        if (vt != null && vt >= 0 && vt <= 2) {
            style.put("vt", vt == 0 ? 2 : vt == 1 ? 1 : 3);
        }
        Integer tb = toInt(v.get("tb"));
        if (tb != null && tb >= 0 && tb <= 2) {
            style.put("tb", tb == 0 ? 2 : tb == 1 ? 1 : 3);
        }
        Integer tr = toInt(v.get("tr"));
        if (tr != null && tr >= 1 && tr <= 5) {
            JSONObject rotation = new JSONObject();
            rotation.put("a", tr == 1 ? -45 : tr == 2 ? 45 : tr == 4 ? -90 : tr == 5 ? 90 : 0);
            if (tr == 3) {
                rotation.put("v", 1);
            }
            style.put("tr", rotation);
        }
        // 3. 数字格式：常规不写
        JSONObject ct = object(v.get(KEY_CELL_TYPE));
        Object fa = ct == null ? null : ct.get("fa");
        if (fa instanceof String && !((String) fa).isEmpty() && !StrUtil.equalsIgnoreCase("General", (String) fa)) {
            style.put("n", new JSONObject().fluentPut("pattern", fa));
        }
        return style;
    }

    /**
     * 字体样式：单元格与富文本的文本段共用。字体 ff 是字体名，原样读写
     */
    private static JSONObject toFontStyle(JSONObject v) {
        // 字体名、字号（整数写整数）、粗体、斜体、颜色；开关类只在为真时写
        JSONObject style = new JSONObject();
        Object ff = v.get("ff");
        if (ff instanceof String && !((String) ff).trim().isEmpty()) {
            style.put("ff", ((String) ff).trim());
        }
        Double fs = toDouble(v.get("fs"));
        if (fs != null && fs > 0) {
            style.put("fs", fs == Math.rint(fs) ? (Object) fs.intValue() : fs);
        }
        if (isTrue(v.get("bl"))) {
            style.put("bl", 1);
        }
        if (isTrue(v.get("it"))) {
            style.put("it", 1);
        }
        Object fc = v.get("fc");
        if (fc instanceof String && !((String) fc).trim().isEmpty()) {
            style.put("cl", new JSONObject().fluentPut("rgb", ((String) fc).trim()));
        }
        if (isTrue(v.get("cl"))) { // 删除线
            style.put("st", new JSONObject().fluentPut("s", 1));
        }
        if (isTrue(v.get("ul")) || isTrue(v.get("un"))) { // 下划线：导出读 ul，AjExcelPreviewUtil 拆出的富文本段只带 un，两个都认
            style.put("ul", new JSONObject().fluentPut("s", 1));
        }
        return style;
    }

    /**
     * 扩展属性 auto、expand、group、hideIf 写入单元格 custom
     */
    private static void writeCustom(JSONObject v, CellDraft draft) {
        for (String key : new String[]{KEY_AUTO, KEY_EXPAND, KEY_GROUP, KEY_HIDE_IF}) {
            Object value = v.get(key);
            // 空值不写：没有扩展属性的单元格不带 custom
            if (value == null || value.toString().isEmpty()) {
                continue;
            }
            custom(draft).put(key, value);
        }
    }

    /**
     * 单元格的 custom，没有时新建并挂到单元格上：只在真有内容要写时才调用，避免空的 custom
     */
    private static JSONObject custom(CellDraft draft) {
        JSONObject custom = (JSONObject) draft.cell.get(KEY_CUSTOM);
        if (custom == null) {
            custom = new JSONObject();
            draft.cell.put(KEY_CUSTOM, custom);
        }
        return custom;
    }

    // ========== 合并 ==========

    /**
     * 合并区域：config.merge（旧预览据此显示）与单元格 mc 里带 rs、cs 的（导出据此合并，见 AjXlsExportUtil#createCell）取并集，
     * 两处通常一致；单格的、左上角重复的跳过
     */
    private static JSONArray mergeData(Map<String, Object> sheet, JSONObject config, Map<Long, CellDraft> cells, int[] used) {
        // 1. 收集：先 config.merge，再单元格 mc；同一左上角以先收到的为准
        List<JSONObject> merges = new ArrayList<>();
        JSONObject merge = object(config.get(KEY_MERGE));
        if (merge != null) {
            for (Object item : merge.values()) {
                if (object(item) != null) {
                    merges.add(object(item));
                }
            }
        }
        if (sheet.get(KEY_CELL_DATA) instanceof List) {
            for (Object item : (List<?>) sheet.get(KEY_CELL_DATA)) {
                JSONObject cell = object(item);
                JSONObject v = cell == null ? null : object(cell.get(KEY_VALUE));
                JSONObject mc = v == null ? null : object(v.get(KEY_MERGE_CELL));
                if (mc != null && mc.get(KEY_ROW_SPAN) != null && mc.get(KEY_COLUMN_SPAN) != null) {
                    merges.add(mc);
                }
            }
        }
        // 2. 转成 {startRow, endRow, startColumn, endColumn}：无效、单格、超出 xlsx 范围、左上角重复的跳过；合并区域计入用到的范围
        JSONArray result = new JSONArray();
        Set<Long> seen = new HashSet<>();
        for (JSONObject mc : merges) {
            Integer r = toInt(mc.get(KEY_ROW));
            Integer c = toInt(mc.get(KEY_COLUMN));
            Integer rs = toInt(mc.get(KEY_ROW_SPAN));
            Integer cs = toInt(mc.get(KEY_COLUMN_SPAN));
            if (r == null || c == null || rs == null || cs == null || r < 0 || c < 0 || rs < 1 || cs < 1 || (rs == 1 && cs == 1)
                    || r + rs - 1 > MAX_ROW_INDEX || c + cs - 1 > MAX_COLUMN_INDEX || !seen.add(cellKey(r, c))) {
                continue;
            }
            result.add(new JSONObject().fluentPut("startRow", r).fluentPut("endRow", r + rs - 1)
                    .fluentPut("startColumn", c).fluentPut("endColumn", c + cs - 1));
            used[0] = Math.max(used[0], r + rs - 1);
            used[1] = Math.max(used[1], c + cs - 1);
        }
        return result;
    }

    // ========== 边框 ==========

    /**
     * config.borderInfo 摊到单元格的四条边，规则同 AjXlsExportUtil#applyBorders：按数组顺序叠加，后面的覆盖前面的。
     * 选区边框对每个范围都处理（旧预览如此）；整行、整列这类大选区只处理到已用到的行列之外各留一格的范围，避免生成海量空单元格
     */
    private static void applyBorders(Object borderInfo, Map<Long, CellDraft> cells, int[] used) {
        if (!(borderInfo instanceof List)) {
            return;
        }
        // 1. 按数组顺序叠加到每格的四条边；选区只处理到已用范围（不小于默认行列数）外一格
        Map<Long, JSONObject[]> borders = new LinkedHashMap<>(); // 左、右、上、下
        int rowLimit = Math.max(used[0], INTERNAL_DEFAULT_ROW_COUNT - 1) + 1;
        int columnLimit = Math.max(used[1], INTERNAL_DEFAULT_COLUMN_COUNT - 1) + 1;
        for (Object item : (List<?>) borderInfo) {
            JSONObject info = object(item);
            if (info == null) {
                continue;
            }
            if ("cell".equals(info.get("rangeType"))) {
                applyCellBorder(object(info.get("value")), borders);
            } else if (info.get("range") instanceof List) {
                for (Object range : (List<?>) info.get("range")) {
                    applyRangeBorder(info, object(range), borders, rowLimit, columnLimit);
                }
            }
        }
        // 2. 叠加结果写进单元格样式的 bd：只有边框的格也要建单元格；被 border-none 清空的格跳过
        for (Map.Entry<Long, JSONObject[]> entry : borders.entrySet()) {
            JSONObject bd = new JSONObject();
            String[] sides = {"l", "r", "t", "b"};
            for (int side = 0; side < sides.length; side++) {
                if (entry.getValue()[side] != null) {
                    bd.put(sides[side], entry.getValue()[side]);
                }
            }
            if (bd.isEmpty()) {
                continue;
            }
            CellDraft draft = cells.get(entry.getKey());
            if (draft == null) {
                draft = new CellDraft();
                cells.put(entry.getKey(), draft);
            }
            draft.style().put("bd", bd);
            used[0] = Math.max(used[0], keyRow(entry.getKey()));
            used[1] = Math.max(used[1], keyColumn(entry.getKey()));
        }
    }

    /**
     * 单格边框 {row_index, col_index, l, r, t, b}：有效的边覆盖该格对应的边，没写或线型无效的边保持原样
     */
    private static void applyCellBorder(JSONObject value, Map<Long, JSONObject[]> borders) {
        Integer r = value == null ? null : toInt(value.get("row_index"));
        Integer c = value == null ? null : toInt(value.get("col_index"));
        if (r == null || c == null || r < 0 || c < 0 || r > MAX_ROW_INDEX || c > MAX_COLUMN_INDEX) {
            return;
        }
        // 下标顺序同 borders 的值：左、右、上、下
        String[] sides = {"l", "r", "t", "b"};
        for (int side = 0; side < sides.length; side++) {
            JSONObject border = object(value.get(sides[side]));
            JSONObject line = border == null ? null : line(toInt(border.get("style")), border.get("color"));
            if (line != null) {
                sides(borders, r, c)[side] = line;
            }
        }
    }

    /**
     * 选区边框：按 borderType 给选区里的格设边。border-all 全部、border-outside 外框、border-inside 内部、
     * border-left/right/top/bottom 选区里每格的该边、border-horizontal/vertical 内部横线、竖线、border-none 清除；
     * 内部线记成左边格的右边、上边格的下边，同 AjXlsExportUtil#applyBorders
     *
     * @param info        边框项：borderType、style 线型、color 颜色
     * @param range       选区 {row: [起, 止], column: [起, 止]}
     * @param rowLimit    最多处理到的行号，避免整列选区生成海量单元格
     * @param columnLimit 最多处理到的列号
     */
    private static void applyRangeBorder(JSONObject info, JSONObject range, Map<Long, JSONObject[]> borders, int rowLimit, int columnLimit) {
        // 1. 选区与线条：选区不完整、线型无效（border-none 除外）时不处理
        String type = info.get("borderType") == null ? null : info.get("borderType").toString();
        List<?> rowList = range != null && range.get("row") instanceof List ? (List<?>) range.get("row") : null;
        List<?> columnList = range != null && range.get("column") instanceof List ? (List<?>) range.get("column") : null;
        if (type == null || rowList == null || columnList == null || rowList.isEmpty() || columnList.isEmpty()) {
            return;
        }
        Integer firstRow = toInt(rowList.get(0));
        Integer lastRow = toInt(rowList.get(rowList.size() - 1));
        Integer firstColumn = toInt(columnList.get(0));
        Integer lastColumn = toInt(columnList.get(columnList.size() - 1));
        if (firstRow == null || lastRow == null || firstColumn == null || lastColumn == null) {
            return;
        }
        boolean none = "border-none".equals(type);
        JSONObject line = none ? null : line(toInt(info.get("style")), info.get("color"));
        if (!none && line == null) {
            return;
        }
        // 2. 逐格按类型设边，后设的覆盖先设的
        boolean all = "border-all".equals(type);
        boolean inside = "border-inside".equals(type);
        for (int r = Math.max(firstRow, 0); r <= Math.min(lastRow, rowLimit); r++) {
            for (int c = Math.max(firstColumn, 0); c <= Math.min(lastColumn, columnLimit); c++) {
                JSONObject[] cell = sides(borders, r, c);
                if (none) {
                    cell[0] = cell[1] = cell[2] = cell[3] = null;
                    continue;
                }
                boolean outside = "border-outside".equals(type);
                if (all || "border-left".equals(type) || (outside && c == firstColumn)) {
                    cell[0] = line;
                }
                if (all || "border-right".equals(type) || (outside && c == lastColumn)
                        || ((inside || "border-vertical".equals(type)) && c < lastColumn)) {
                    cell[1] = line;
                }
                if (all || "border-top".equals(type) || (outside && r == firstRow)) {
                    cell[2] = line;
                }
                if (all || "border-bottom".equals(type) || (outside && r == lastRow)
                        || ((inside || "border-horizontal".equals(type)) && r < lastRow)) {
                    cell[3] = line;
                }
            }
        }
    }

    /**
     * @return 该格的四条边 {左, 右, 上, 下}，没有时新建（都是 null）
     */
    private static JSONObject[] sides(Map<Long, JSONObject[]> borders, int r, int c) {
        return borders.computeIfAbsent(cellKey(r, c), k -> new JSONObject[4]);
    }

    /**
     * 一条边：线型编号两边相同（1 细线 … 13 粗线），原样传递；编号不在范围内时没有这条边
     */
    private static JSONObject line(Integer style, Object color) {
        if (style == null || style < 1 || style > 13) {
            return null;
        }
        String rgb = color instanceof String && !((String) color).trim().isEmpty() ? ((String) color).trim() : "#000000";
        return new JSONObject().fluentPut("s", style).fluentPut("cl", new JSONObject().fluentPut("rgb", rgb));
    }

    // ========== 行列 ==========

    /**
     * 一个方向（行或列）的长度：内部模型的显式长度、隐藏、默认值；一格在屏幕上占「长度 + 1」像素（网格线），隐藏的占 0
     */
    static final class Axis {

        /**
         * 显式长度：下标 → 长度（像素，不含网格线），按下标排序，供 {@link #position} 累加前面的差值
         */
        private final TreeMap<Integer, Integer> lengths = new TreeMap<>();
        /**
         * 隐藏的下标
         */
        private final Set<Integer> hidden = new HashSet<>();
        /**
         * 默认长度（像素，不含网格线）
         */
        private final int defaultLength;
        /**
         * 最大下标：行同 xlsx 的最大行下标，列同最大列下标
         */
        private final int maxIndex;

        /**
         * @param lengths 内部模型 config 的 rowlen 或 columnlen，{下标: 长度}
         * @param hidden  内部模型 config 的 rowhidden 或 colhidden，{下标: 0}
         */
        Axis(JSONObject lengths, JSONObject hidden, int defaultLength, int maxIndex) {
            this.defaultLength = defaultLength;
            this.maxIndex = maxIndex;
            // 下标、长度无效或超出范围的条目丢弃
            if (lengths != null) {
                for (Map.Entry<String, Object> entry : lengths.entrySet()) {
                    Integer index = toInt(entry.getKey());
                    Integer length = toInt(entry.getValue());
                    if (index != null && length != null && index >= 0 && index <= maxIndex && length >= 0) {
                        this.lengths.put(index, length);
                    }
                }
            }
            if (hidden != null) {
                for (Map.Entry<String, Object> entry : hidden.entrySet()) {
                    Integer index = toInt(entry.getKey());
                    if (index != null && index >= 0 && index <= maxIndex && entry.getValue() != null) {
                        this.hidden.add(index);
                    }
                }
            }
        }

        /**
         * 第 index 格在屏幕上占的像素
         */
        int pitch(int index) {
            if (hidden.contains(index)) {
                return 0;
            }
            Integer length = lengths.get(index);
            return (length == null ? defaultLength : length) + 1;
        }

        /**
         * 第 index 格起点的像素位置，加上格内偏移
         */
        double position(int index, double offset) {
            // 前面的格都按默认长度算，再补上显式长度与默认的差值、扣掉隐藏格原本占的像素；不逐格累加，大下标也快
            double position = (double) index * (defaultLength + 1) + offset;
            for (Map.Entry<Integer, Integer> entry : lengths.headMap(index, false).entrySet()) {
                position += entry.getValue() - defaultLength;
            }
            for (Integer hiddenIndex : hidden) {
                if (hiddenIndex < index) {
                    Integer length = lengths.get(hiddenIndex);
                    position -= (length == null ? defaultLength : length) + 1;
                }
            }
            return position;
        }

        /**
         * 像素位置所在的格及格内偏移：{格下标, 偏移}
         */
        double[] locate(double px) {
            // 从第 0 格逐格累加，落在哪一格的范围里就是哪一格；超出最大下标时停在最后一格
            double start = 0;
            for (int index = 0; index < maxIndex; index++) {
                int pitch = pitch(index);
                if (px < start + pitch) {
                    return new double[]{index, Math.max(0, px - start)};
                }
                start += pitch;
            }
            return new double[]{maxIndex, 0};
        }

        /**
         * 快照的 rowData、columnData：读取器暂存的条目（行、列样式等）先写回，再写长度、隐藏
         *
         * @param lengthKey  长度的键：行是 h，列是 w
         * @param fixedHeight 是否写 ia 为 0（显式行高不自动撑高），只有行需要
         * @param styles      样式表：行、列样式（读取器已换成样式对象）登记进去，写编号
         */
        JSONObject toData(String lengthKey, boolean fixedHeight, JSONObject stash, StyleTable styles) {
            // 1. 暂存的条目：去掉长度、隐藏，样式对象登记成编号
            TreeMap<Integer, JSONObject> items = new TreeMap<>();
            if (stash != null) {
                for (Map.Entry<String, Object> entry : stash.entrySet()) {
                    Integer index = toInt(entry.getKey());
                    JSONObject item = object(entry.getValue());
                    if (index == null || item == null) {
                        continue;
                    }
                    // 长度、隐藏以内部模型为准（展开会改行号），暂存的只留样式等其他键
                    JSONObject kept = (JSONObject) copy(item);
                    for (String key : new String[]{"h", "w", "hd", "ia", "ah"}) {
                        kept.remove(key);
                    }
                    if (object(kept.get("s")) != null) {
                        kept.put("s", styles.intern(object(kept.get("s"))));
                    }
                    if (!kept.isEmpty()) {
                        items.put(index, kept);
                    }
                }
            }
            // 2. 内部模型的长度（加回网格线的 1 像素）、隐藏
            for (Map.Entry<Integer, Integer> entry : lengths.entrySet()) {
                JSONObject item = items.computeIfAbsent(entry.getKey(), k -> new JSONObject());
                item.put(lengthKey, entry.getValue() + 1);
                if (fixedHeight) {
                    item.put("ia", 0);
                }
            }
            for (Integer index : hidden) {
                items.computeIfAbsent(index, k -> new JSONObject()).put("hd", 1);
            }
            // 3. 按下标顺序写成 {下标: 条目}
            JSONObject data = new JSONObject();
            for (Map.Entry<Integer, JSONObject> entry : items.entrySet()) {
                data.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return data;
        }

    }

    // ========== 图片、图表 ==========

    /**
     * 图片 images：{编号: {src, default: {left, top, width, height}, crop: {width, height, offsetLeft, offsetTop}}} → 浮动图片。
     * 裁剪过的图片位置取可见区域，同 AjXlsExportUtil#writeImage；裁掉的部分按原图像素写入 srcRect
     */
    private static void writeImages(Object images, String unitId, String sheetId, Axis rows, Axis columns, double[] header,
                                    JSONObject data, JSONArray order) {
        JSONObject map = object(images);
        if (map == null) {
            return;
        }
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            JSONObject image = object(entry.getValue());
            JSONObject box = image == null ? null : object(image.get("default"));
            Double left = box == null ? null : toDouble(box.get("left"));
            Double top = box == null ? null : toDouble(box.get("top"));
            Double width = box == null ? null : toDouble(box.get("width"));
            Double height = box == null ? null : toDouble(box.get("height"));
            Object src = image == null ? null : image.get("src");
            if (left == null || top == null || width == null || height == null || width <= 0 || height <= 0
                    || !(src instanceof String) || ((String) src).isEmpty()) {
                continue;
            }
            // 1. 可见区域
            JSONObject crop = object(image.get("crop"));
            Double cropWidth = crop == null ? null : toDouble(crop.get("width"));
            Double cropHeight = crop == null ? null : toDouble(crop.get("height"));
            boolean cropped = cropWidth != null && cropHeight != null && cropWidth > 0 && cropHeight > 0
                    && (!cropWidth.equals(width) || !cropHeight.equals(height));
            double cropLeft = cropped && toDouble(crop.get("offsetLeft")) != null ? toDouble(crop.get("offsetLeft")) : 0;
            double cropTop = cropped && toDouble(crop.get("offsetTop")) != null ? toDouble(crop.get("offsetTop")) : 0;
            double visibleWidth = cropped ? cropWidth : width;
            double visibleHeight = cropped ? cropHeight : height;
            // 2. 绘图项：读取器暂存的原文之上改写位置
            JSONObject drawing = object(image.get(KEY_DRAWING_STASH)) == null ? new JSONObject() : (JSONObject) copy(image.get(KEY_DRAWING_STASH));
            String id = entry.getKey();
            drawing.put("unitId", unitId);
            drawing.put("subUnitId", sheetId);
            drawing.put("drawingId", id);
            drawing.put("drawingType", DRAWING_TYPE_IMAGE);
            drawing.put("imageSourceType", ((String) src).startsWith("data:") ? "BASE64" : "URL");
            drawing.put("source", src);
            JSONObject transform = object(drawing.get("transform")) == null ? new JSONObject()
                    .fluentPut("angle", 0).fluentPut("flipX", false).fluentPut("flipY", false).fluentPut("skewX", 0).fluentPut("skewY", 0)
                    : object(drawing.get("transform"));
            drawing.put("transform", transform);
            place(drawing, transform, rows, columns, header, Math.max(0, left + cropLeft), Math.max(0, top + cropTop), visibleWidth, visibleHeight);
            if (cropped) {
                // 裁剪框：整张图在四边各超出可见区域的像素，与位置同一比例，读取器按它还原 default 与 crop
                drawing.put("srcRect", new JSONObject().fluentPut("left", round(cropLeft)).fluentPut("top", round(cropTop))
                        .fluentPut("right", round(Math.max(0, width - cropLeft - visibleWidth)))
                        .fluentPut("bottom", round(Math.max(0, height - cropTop - visibleHeight))));
            } else {
                drawing.remove("srcRect");
            }
            data.put(id, drawing);
            order.add(id);
        }
    }

    /**
     * 图表 chart：[{chart_id, left, top, width, height, chartOptions, ...}] → 浮动 DOM，位置之外的键整体放进 data
     */
    private static void writeCharts(Object charts, String unitId, String sheetId, Axis rows, Axis columns, double[] header,
                                    JSONObject data, JSONArray order) {
        if (!(charts instanceof List)) {
            return;
        }
        int sequence = 0;
        for (Object item : (List<?>) charts) {
            JSONObject chart = object(item);
            sequence++;
            if (chart == null) {
                continue;
            }
            Double left = toDouble(chart.get("left"));
            Double top = toDouble(chart.get("top"));
            Double width = toDouble(chart.get("width"));
            Double height = toDouble(chart.get("height"));
            String id = chart.get("chart_id") == null ? "chart_" + sequence : chart.get("chart_id").toString();
            if (data.containsKey(id)) { // 编号与已写的图片、图表重复时跳过，绘图项编号在工作表内唯一
                continue;
            }
            // 位置、大小由绘图项的 transform 表达，其余（图表类型、数据、配置）整体放进 data，读取器原样取回
            JSONObject payload = (JSONObject) copy(chart);
            for (String key : new String[]{"left", "top", "width", "height", KEY_DRAWING_STASH}) {
                payload.remove(key);
            }
            JSONObject drawing = new JSONObject();
            drawing.put("unitId", unitId);
            drawing.put("subUnitId", sheetId);
            drawing.put("drawingId", id);
            drawing.put("drawingType", DRAWING_TYPE_DOM);
            drawing.put("componentKey", CHART_COMPONENT_KEY);
            drawing.put("allowTransform", true);
            JSONObject transform = new JSONObject();
            drawing.put("transform", transform);
            // 没有位置时放在 A1，没有大小时按 400 × 250
            place(drawing, transform, rows, columns, header, left == null ? 0 : Math.max(0, left), top == null ? 0 : Math.max(0, top),
                    width == null || width <= 0 ? 400 : width, height == null || height <= 0 ? 250 : height);
            drawing.put("data", payload);
            data.put(id, drawing);
            order.add(id);
        }
    }

    /**
     * 写入位置：按行高列宽换算出的单元格锚点（起点、终点各自所在的格与格内偏移），以及缓存的像素位置（含行号列标）、大小
     *
     * @param left 内部模型的像素位置：从 A1 的左上角算起，不含行号列标
     */
    private static void place(JSONObject drawing, JSONObject transform, Axis rows, Axis columns, double[] header,
                              double left, double top, double width, double height) {
        // 1. 缓存的像素位置：加上行号栏、列标栏
        transform.put("left", round(left + header[0]));
        transform.put("top", round(top + header[1]));
        transform.put("width", round(width));
        transform.put("height", round(height));
        // 2. 锚点：左上角、右下角各自所在的格与格内偏移；两份相同，Univer 载入时按它摆放
        double[] fromColumn = columns.locate(left);
        double[] fromRow = rows.locate(top);
        double[] toColumn = columns.locate(left + width);
        double[] toRow = rows.locate(top + height);
        JSONObject anchor = new JSONObject()
                .fluentPut("from", new JSONObject().fluentPut("column", (int) fromColumn[0]).fluentPut("columnOffset", round(fromColumn[1]))
                        .fluentPut("row", (int) fromRow[0]).fluentPut("rowOffset", round(fromRow[1])))
                .fluentPut("to", new JSONObject().fluentPut("column", (int) toColumn[0]).fluentPut("columnOffset", round(toColumn[1]))
                        .fluentPut("row", (int) toRow[0]).fluentPut("rowOffset", round(toRow[1])));
        drawing.put("sheetTransform", anchor);
        drawing.put("axisAlignSheetTransform", copy(anchor));
    }

    // ========== 样式表 ==========

    /**
     * 快照的 styles 表：内容相同的样式共用一个编号
     */
    private static final class StyleTable {

        /**
         * 样式内容（键排序后的 JSON 文本）→ 样式编号
         */
        private final Map<String, String> ids = new HashMap<>();
        /**
         * 样式表：{编号: 样式}，即快照的 styles
         */
        private final JSONObject styles = new JSONObject();

        private String intern(JSONObject style) {
            // 键按名称排序后比较：内容相同、键的先后不同的样式（如行列样式与单元格样式）也共用一个编号
            String key = JSON.toJSONString(style, JSONWriter.Feature.MapSortField);
            String id = ids.get(key);
            if (id == null) {
                id = "aj" + Integer.toString(ids.size() + 1, 36);
                ids.put(key, id);
                styles.put(id, style);
            }
            return id;
        }

        private JSONObject toJson() {
            return styles;
        }

    }

    /**
     * 内部模型里的正整数设置（行列数、默认行高列宽）：没有、不是数字或不大于 0 时取默认值。
     * 取数规则同 {@link AjUniverSnapshotUtil#toInt}（数字文本、小数截断都认）；只有本类用，不放到全局工具
     */
    private static int positive(Object value, int defaultValue) {
        Integer number = toInt(value);
        return number == null || number <= 0 ? defaultValue : number;
    }

}
