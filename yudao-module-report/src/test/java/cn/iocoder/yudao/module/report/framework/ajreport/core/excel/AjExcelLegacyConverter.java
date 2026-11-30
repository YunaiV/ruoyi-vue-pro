package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjUniverSnapshotUtil.*;

/**
 * 旧格式（Luckysheet 的工作表数组）→ Univer 工作簿快照的一次性转换（上游跟进 AF.24）。只在测试源码里，不随服务发布：
 * 服务运行时只认快照，旧内容由 {@link AjExcelLegacyMigrationTool} 调用本类迁移；测试里按工作表数组书写的模板也经本类转成快照。
 * 存量迁移完成、验收稳定后，连同迁移工具一起删除。
 *
 * 做法：单元格、样式、合并、图片、图表等与内部模型同形的部分交给 AjUniverSnapshotWriter#write（保留公式），本类在写出的快照上补旧格式特有的内容：
 * 0. 工作表默认样式（字号 10、Times New Roman、垂直居中、水平靠左）：这是旧设计器对没有设置的单元格的显示效果（数字也靠左，已对照改造前的实拍）。
 *    默认样式只影响 Univer 的显示，读取器不把它带进内部模型，导出仍按没有设置处理。另有缩放、网格线、冻结
 *
 * 旧设计器的工具栏里有条件格式、数据验证、筛选、超链接，保存在工作表的键里，旧预览原样带出（位置不随数据展开移动），导出不带；迁移后在设计器、预览里保留，口径不变。
 *
 * 1. 条件格式 luckysheet_conditionformat_save → 资源 SHEET_CONDITIONAL_FORMATTING_PLUGIN：
 *    突出显示（大于、小于、介于、等于、文本包含、重复值与唯一值、前后 N 项与百分比、高于低于平均值、公式）、数据条、色阶
 * 2. 数据验证 dataVerification → 资源 SHEET_DATA_VALIDATION_PLUGIN：下拉列表（单选、多选）、复选框、数值、整数、小数、文本长度、日期
 * 3. 筛选 filter_select → 资源 SHEET_FILTER_PLUGIN 的筛选范围；已被筛掉的行在 config.rowhidden 里，照常保持隐藏
 * 4. 超链接 hyperlink → 单元格文档里的超链接区间，见 {@link #applyHyperlinks}；只有单行文本单元格上的外部链接能这样转
 *
 * 转换不了的（图标集、按发生日期的条件格式、文本内容与身份证手机号的数据验证、筛选条件本身、工作表内的超链接、
 * 数值、公式、富文本、多行文本、空单元格上的外部超链接、隔行变色、数据透视表）
 * 由 {@link #unconverted} 列出，迁移工具据此拒绝在没有确认的情况下丢掉它们
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AjExcelLegacyConverter {

    /**
     * 旧设计器的默认字号（磅）：单元格没有 fs 时的显示字号
     */
    private static final int LEGACY_DEFAULT_FONT_SIZE = 10;

    static final String RESOURCE_CONDITIONAL_FORMATTING = "SHEET_CONDITIONAL_FORMATTING_PLUGIN";
    static final String RESOURCE_DATA_VALIDATION = "SHEET_DATA_VALIDATION_PLUGIN";
    static final String RESOURCE_FILTER = "SHEET_FILTER_PLUGIN";

    private static final String KEY_CONDITION_FORMAT = "luckysheet_conditionformat_save";
    private static final String KEY_DATA_VERIFICATION = "dataVerification";
    private static final String KEY_FILTER_SELECT = "filter_select";
    private static final String KEY_FILTER = "filter";
    private static final String KEY_HYPERLINK = "hyperlink";
    /**
     * 没有对应物、只能列出的旧键
     */
    private static final String[][] UNSUPPORTED_KEYS = {{"luckysheet_alternateformat_save", "隔行变色"}, {"pivotTable", "数据透视表"}};

    /**
     * 数据验证的比较方式：旧 type2 → Univer 的 operator
     */
    private static final Map<String, String> OPERATORS = new LinkedHashMap<>();

    static {
        OPERATORS.put("bw", "between");
        OPERATORS.put("nb", "notBetween");
        OPERATORS.put("eq", "equal");
        OPERATORS.put("ne", "notEqual");
        OPERATORS.put("gt", "greaterThan");
        OPERATORS.put("lt", "lessThan");
        OPERATORS.put("gte", "greaterThanOrEqual");
        OPERATORS.put("lte", "lessThanOrEqual");
        // 日期：早于、不早于、晚于、不晚于
        OPERATORS.put("bf", "lessThan");
        OPERATORS.put("nbf", "greaterThanOrEqual");
        OPERATORS.put("af", "greaterThan");
        OPERATORS.put("naf", "lessThanOrEqual");
    }

    /**
     * 旧格式的工作表数组 → 模板快照（保留公式）。数组里读取器读出来的内部模型（带暂存）原样写出，不当旧格式处理
     *
     * @param sheets 旧格式的工作表数组
     * @return 快照，带格式版本标记
     */
    public static JSONObject toSnapshot(List<? extends Map<String, Object>> sheets) {
        return convert(sheets, false);
    }

    /**
     * 旧格式的工作表数组 → 预览快照（公式格只带值）。测试里把按工作表数组写的期望结果转成预览返回的形状，与真实预览整体比较
     *
     * @param sheets 旧格式的工作表数组
     * @return 快照，带格式版本标记
     */
    public static JSONObject toPreviewSnapshot(List<? extends Map<String, Object>> sheets) {
        return convert(sheets, true);
    }

    private static JSONObject convert(List<? extends Map<String, Object>> sheets, boolean valuesOnly) {
        JSONObject snapshot = AjUniverSnapshotWriter.write(sheets, valuesOnly);
        JSONObject sheetMap = object(snapshot.get("sheets"));
        List<?> order = (List<?>) snapshot.get("sheetOrder");
        Map<String, JSONObject> resources = new LinkedHashMap<>();
        int position = 0;
        for (Map<String, Object> sheet : sheets) {
            if (sheet == null) {
                continue; // 写出器跳过空的工作表，编号按非空的顺序
            }
            String sheetId = (String) order.get(position++);
            if (sheet.get(KEY_SHEET_STASH) != null) {
                continue;
            }
            JSONObject out = object(sheetMap.get(sheetId));
            writeDefaults(sheet, out);
            write(sheet, sheetId, snapshot.getString("id"), resources);
            applyHyperlinks(hyperlinks(sheet), object(out.get("cellData")));
        }
        for (Map.Entry<String, JSONObject> entry : resources.entrySet()) {
            snapshot.getJSONArray("resources").add(new JSONObject().fluentPut("name", entry.getKey())
                    .fluentPut("data", JSON.toJSONString(entry.getValue())));
        }
        return snapshot;
    }

    /**
     * 旧格式工作表的默认外观与视图：默认样式见类注释；缩放、网格线、冻结
     */
    private static void writeDefaults(Map<String, Object> sheet, JSONObject out) {
        out.put("defaultStyle", new JSONObject().fluentPut("ff", LEGACY_PREVIEW_FONTS[0])
                .fluentPut("fs", LEGACY_DEFAULT_FONT_SIZE).fluentPut("vt", 2).fluentPut("ht", 1));
        Object zoom = sheet.get("zoomRatio");
        if (toDouble(zoom) != null && toDouble(zoom) > 0) {
            out.put("zoomRatio", toDouble(zoom));
        }
        if (sheet.get("showGridLines") != null) {
            out.put("showGridlines", isTrue(sheet.get("showGridLines")) ? 1 : 0);
        }
        JSONObject freeze = legacyFreeze(object(sheet.get("frozen")));
        if (freeze != null) {
            out.put("freeze", freeze);
        }
    }

    /**
     * 旧格式的冻结 frozen：{type: row、column、both、rangeRow、rangeColumn、rangeBoth, range: {row_focus, column_focus}}，
     * row_focus、column_focus 是冻结到的最后一行、一列的下标
     *
     * @return 快照的冻结 {xSplit, ySplit, startRow, startColumn}；没有冻结时返回 null
     */
    private static JSONObject legacyFreeze(JSONObject frozen) {
        String type = frozen == null || frozen.get("type") == null ? "" : frozen.get("type").toString();
        JSONObject range = frozen == null ? null : object(frozen.get("range"));
        int rowFocus = range == null ? 0 : positiveOrZero(range.get("row_focus"));
        int columnFocus = range == null ? 0 : positiveOrZero(range.get("column_focus"));
        int ySplit;
        int xSplit;
        switch (type) {
            case "row":
                ySplit = 1;
                xSplit = 0;
                break;
            case "column":
                ySplit = 0;
                xSplit = 1;
                break;
            case "both":
                ySplit = 1;
                xSplit = 1;
                break;
            case "rangeRow":
                ySplit = rowFocus + 1;
                xSplit = 0;
                break;
            case "rangeColumn":
                ySplit = 0;
                xSplit = columnFocus + 1;
                break;
            case "rangeBoth":
                ySplit = rowFocus + 1;
                xSplit = columnFocus + 1;
                break;
            default:
                return null;
        }
        return new JSONObject().fluentPut("xSplit", xSplit).fluentPut("ySplit", ySplit)
                .fluentPut("startRow", ySplit > 0 ? ySplit : -1).fluentPut("startColumn", xSplit > 0 ? xSplit : -1);
    }

    private static int positiveOrZero(Object value) {
        Integer number = toInt(value);
        return number == null || number < 0 ? 0 : number;
    }

    /**
     * 旧格式的超链接：Univer 的超链接是单元格文档里的一个区间（Univer 自己加链接时也是把单元格改成文档）。
     * 单行的文本单元格改写成文档，整段文字是链接，读取器仍按普通文本读，导出不变。
     * 数值、公式、富文本、多行文本、空单元格上的链接不改写：改成文档会把数值、公式变成文本，富文本、多行文本读回后与原来的导出不同。
     * 这些链接迁移后就没有了，位置与原因在返回值里，由 {@link #unconverted} 列进迁移报告、走确认
     *
     * @param cellData 快照里这个工作表的单元格矩阵，就地改写
     * @return 没有改写的链接：{位置: 原因}
     */
    private static Map<Long, String> applyHyperlinks(Map<Long, String> links, JSONObject cellData) {
        Map<Long, String> skipped = new LinkedHashMap<>();
        for (Map.Entry<Long, String> entry : links.entrySet()) {
            JSONObject row = cellData == null ? null : object(cellData.get(String.valueOf(keyRow(entry.getKey()))));
            JSONObject cell = row == null ? null : object(row.get(String.valueOf(keyColumn(entry.getKey()))));
            Object value = cell == null ? null : cell.get("v");
            String reason = cell == null ? "空"
                    : cell.containsKey("f") ? "公式"
                    : cell.containsKey("p") ? "富文本"
                    : value == null || value.toString().isEmpty() ? "空"
                    : !(value instanceof String) ? "数值"
                    : ((String) value).indexOf('\n') >= 0 || ((String) value).indexOf('\r') >= 0 ? "多行文本" : null;
            if (reason != null) {
                skipped.put(entry.getKey(), reason);
                continue;
            }
            // 文档的结构同 AjUniverSnapshotWriter 写富文本：文字后是 \r\n，一个段落、一个分节
            String text = (String) value;
            JSONObject body = new JSONObject().fluentPut("dataStream", text + "\r\n").fluentPut("textRuns", new JSONArray())
                    .fluentPut("paragraphs", new JSONArray().fluentAdd(new JSONObject().fluentPut("startIndex", text.length())))
                    .fluentPut("sectionBreaks", new JSONArray().fluentAdd(new JSONObject().fluentPut("startIndex", text.length() + 1)))
                    .fluentPut("customRanges", new JSONArray().fluentAdd(new JSONObject().fluentPut("startIndex", 0)
                            .fluentPut("endIndex", text.length() - 1).fluentPut("rangeType", 0)
                            .fluentPut("rangeId", "aj-link-" + entry.getKey()).fluentPut("properties", new JSONObject().fluentPut("url", entry.getValue()))));
            cell.remove("v");
            cell.remove("t");
            cell.put("p", new JSONObject().fluentPut("id", "d").fluentPut("documentStyle", new JSONObject()).fluentPut("body", body));
        }
        return skipped;
    }

    /**
     * 旧工作表里改写不了的外部超链接：{位置: 原因}。把这个工作表单独写成快照后用同一段判断得出
     */
    private static Map<Long, String> skippedHyperlinks(Map<String, Object> sheet) {
        Map<Long, String> links = hyperlinks(sheet);
        if (links.isEmpty()) {
            return links;
        }
        JSONObject snapshot = AjUniverSnapshotWriter.write(java.util.Collections.singletonList(sheet), false);
        String sheetId = (String) ((List<?>) snapshot.get("sheetOrder")).get(0);
        return applyHyperlinks(links, object(object(object(snapshot.get("sheets")).get(sheetId)).get("cellData")));
    }

    /**
     * 把一个旧工作表的条件格式、数据验证、筛选写进资源
     *
     * @param sheet     旧格式的工作表
     * @param sheetId   快照里的工作表编号
     * @param unitId    快照的工作簿编号
     * @param resources {资源名: {工作表编号: 内容}}，本方法往里加
     */
    private static void write(Map<String, Object> sheet, String sheetId, String unitId, Map<String, JSONObject> resources) {
        JSONArray rules = new JSONArray();
        if (sheet.get(KEY_CONDITION_FORMAT) instanceof List) {
            int index = 0;
            for (Object item : (List<?>) sheet.get(KEY_CONDITION_FORMAT)) {
                JSONObject rule = conditionRule(object(item));
                JSONArray ranges = rule == null ? null : ranges(object(item).get("cellrange"), unitId, sheetId);
                if (rule != null && ranges != null && !ranges.isEmpty()) {
                    // 旧格式里靠后的规则优先，Univer 里靠前的优先：倒着放
                    rules.add(0, new JSONObject().fluentPut("cfId", "aj-cf-" + (++index)).fluentPut("ranges", ranges)
                            .fluentPut("stopIfTrue", false).fluentPut("rule", rule));
                }
            }
        }
        if (!rules.isEmpty()) {
            resources.computeIfAbsent(RESOURCE_CONDITIONAL_FORMATTING, k -> new JSONObject()).put(sheetId, rules);
        }
        JSONArray validations = validations(object(sheet.get(KEY_DATA_VERIFICATION)), unitId, sheetId);
        if (!validations.isEmpty()) {
            resources.computeIfAbsent(RESOURCE_DATA_VALIDATION, k -> new JSONObject()).put(sheetId, validations);
        }
        JSONObject filter = range(object(sheet.get(KEY_FILTER_SELECT)));
        if (filter != null) {
            resources.computeIfAbsent(RESOURCE_FILTER, k -> new JSONObject()).put(sheetId, new JSONObject()
                    .fluentPut("ref", filter.fluentPut("rangeType", 0)).fluentPut("filterColumns", new JSONArray())
                    .fluentPut("cachedFilteredOut", new JSONArray()));
        }
    }

    /**
     * 旧工作表里的超链接：{位置（见 AjUniverSnapshotUtil#cellKey）: 地址}。外部链接取地址；工作表内的链接没有对应的地址写法，不在这里（见 unconverted）
     */
    private static Map<Long, String> hyperlinks(Map<String, Object> sheet) {
        Map<Long, String> result = new TreeMap<>();
        JSONObject links = object(sheet.get(KEY_HYPERLINK));
        if (links == null) {
            return result;
        }
        for (Map.Entry<String, Object> entry : links.entrySet()) {
            int[] position = position(entry.getKey());
            JSONObject link = object(entry.getValue());
            Object address = link == null ? null : link.get("linkAddress");
            if (position != null && address instanceof String && !((String) address).trim().isEmpty() && isExternal(link)) {
                result.put(cellKey(position[0], position[1]), ((String) address).trim());
            }
        }
        return result;
    }

    /**
     * 旧工作表里转换不了、迁移后会丢掉的内容，逐项说明；都能转换时返回空列表
     */
    public static List<String> unconverted(Map<String, Object> sheet) {
        List<String> result = new ArrayList<>();
        if (sheet.get(KEY_CONDITION_FORMAT) instanceof List) {
            for (Object item : (List<?>) sheet.get(KEY_CONDITION_FORMAT)) {
                JSONObject rule = object(item);
                if (rule != null && (conditionRule(rule) == null || ranges(rule.get("cellrange"), "", "") == null)) {
                    result.add("条件格式（" + rule.get("type") + (rule.get("conditionName") == null ? "" : " " + rule.get("conditionName")) + "）");
                }
            }
        }
        JSONObject verification = object(sheet.get(KEY_DATA_VERIFICATION));
        if (verification != null) {
            for (Map.Entry<String, Object> entry : verification.entrySet()) {
                JSONObject item = object(entry.getValue());
                if (item != null && (position(entry.getKey()) == null || validation(item) == null)) {
                    result.add("数据验证（" + item.get("type") + (item.get("type2") == null ? "" : " " + item.get("type2")) + "，单元格 " + entry.getKey() + "）");
                }
            }
        }
        JSONObject filter = object(sheet.get(KEY_FILTER));
        if (filter != null && !filter.isEmpty()) {
            result.add("筛选条件（筛选范围保留，已筛掉的行保持隐藏，条件本身不保留）");
        }
        JSONObject links = object(sheet.get(KEY_HYPERLINK));
        if (links != null) {
            for (Map.Entry<String, Object> entry : links.entrySet()) {
                JSONObject link = object(entry.getValue());
                if (link != null && (position(entry.getKey()) == null || !isExternal(link))) {
                    result.add("超链接（工作表内的链接，单元格 " + entry.getKey() + "）");
                }
            }
            // 外部链接：所在的单元格不是单行文本的不改写（见 applyHyperlinks），链接迁移后就没有了
            for (Map.Entry<Long, String> entry : skippedHyperlinks(sheet).entrySet()) {
                result.add("超链接（" + entry.getValue() + "单元格上的外部链接，单元格 " + keyRow(entry.getKey()) + "_" + keyColumn(entry.getKey()) + "）");
            }
        }
        for (String[] key : UNSUPPORTED_KEYS) {
            Object value = sheet.get(key[0]);
            if (value instanceof Map ? !((Map<?, ?>) value).isEmpty() : value instanceof List && !((List<?>) value).isEmpty()) {
                result.add(key[1]);
            }
        }
        return result;
    }

    // ========== 条件格式 ==========

    /**
     * @return Univer 的规则内容；转换不了时返回 null
     */
    private static JSONObject conditionRule(JSONObject item) {
        if (item == null) {
            return null;
        }
        String type = String.valueOf(item.get("type"));
        Object format = item.get("format");
        if ("dataBar".equals(type) && format instanceof List && !((List<?>) format).isEmpty()) {
            String color = String.valueOf(((List<?>) format).get(0));
            return new JSONObject().fluentPut("type", "dataBar").fluentPut("isShowValue", true)
                    .fluentPut("config", new JSONObject().fluentPut("min", new JSONObject().fluentPut("type", "min"))
                            .fluentPut("max", new JSONObject().fluentPut("type", "max"))
                            .fluentPut("positiveColor", color).fluentPut("nativeColor", color)
                            .fluentPut("isGradient", ((List<?>) format).size() > 1));
        }
        if ("colorGradation".equals(type) && format instanceof List && ((List<?>) format).size() >= 2) {
            // 旧格式的颜色从最大值到最小值排；Univer 从最小值到最大值
            List<?> colors = (List<?>) format;
            JSONArray config = new JSONArray();
            config.add(new JSONObject().fluentPut("index", 0).fluentPut("color", String.valueOf(colors.get(colors.size() - 1)))
                    .fluentPut("value", new JSONObject().fluentPut("type", "min")));
            if (colors.size() >= 3) {
                config.add(new JSONObject().fluentPut("index", 1).fluentPut("color", String.valueOf(colors.get(1)))
                        .fluentPut("value", new JSONObject().fluentPut("type", "percentile").fluentPut("value", 50)));
            }
            config.add(new JSONObject().fluentPut("index", config.size()).fluentPut("color", String.valueOf(colors.get(0)))
                    .fluentPut("value", new JSONObject().fluentPut("type", "max")));
            return new JSONObject().fluentPut("type", "colorScale").fluentPut("config", config);
        }
        if (!"default".equals(type) || object(format) == null) {
            return null;
        }
        JSONObject style = new JSONObject();
        if (object(format).get("textColor") instanceof String) {
            style.put("cl", new JSONObject().fluentPut("rgb", object(format).get("textColor")));
        }
        if (object(format).get("cellColor") instanceof String) {
            style.put("bg", new JSONObject().fluentPut("rgb", object(format).get("cellColor")));
        }
        List<?> values = item.get("conditionValue") instanceof List ? (List<?>) item.get("conditionValue") : new ArrayList<>();
        Object first = values.isEmpty() ? null : values.get(0);
        Double number = first == null ? null : number(first);
        JSONObject rule = new JSONObject().fluentPut("type", "highlightCell").fluentPut("style", style);
        switch (String.valueOf(item.get("conditionName"))) {
            case "greaterThan":
            case "lessThan":
                return number == null ? null : rule.fluentPut("subType", "number").fluentPut("operator", item.get("conditionName")).fluentPut("value", number);
            case "betweenness": {
                Double second = values.size() < 2 ? null : number(values.get(1));
                return number == null || second == null ? null : rule.fluentPut("subType", "number").fluentPut("operator", "between")
                        .fluentPut("value", new JSONArray().fluentAdd(Math.min(number, second)).fluentAdd(Math.max(number, second)));
            }
            case "equal":
                if (first == null) {
                    return null;
                }
                return number != null ? rule.fluentPut("subType", "number").fluentPut("operator", "equal").fluentPut("value", number)
                        : rule.fluentPut("subType", "text").fluentPut("operator", "equal").fluentPut("value", first.toString());
            case "textContains":
                return first == null ? null : rule.fluentPut("subType", "text").fluentPut("operator", "containsText").fluentPut("value", first.toString());
            case "duplicateValue": // 0 重复值，1 唯一值
                return rule.fluentPut("subType", first != null && "1".equals(first.toString()) ? "uniqueValues" : "duplicateValues");
            case "top10":
            case "top10%":
            case "last10":
            case "last10%": {
                String name = String.valueOf(item.get("conditionName"));
                return number == null ? null : rule.fluentPut("subType", "rank").fluentPut("isBottom", name.startsWith("last"))
                        .fluentPut("isPercent", name.endsWith("%")).fluentPut("value", number.intValue());
            }
            case "AboveAverage":
                return rule.fluentPut("subType", "average").fluentPut("operator", "greaterThan");
            case "SubAverage":
                return rule.fluentPut("subType", "average").fluentPut("operator", "lessThan");
            case "formula":
                return first == null || first.toString().trim().isEmpty() ? null : rule.fluentPut("subType", "formula")
                        .fluentPut("value", first.toString().trim().startsWith("=") ? first.toString().trim() : "=" + first.toString().trim());
            default:
                return null;
        }
    }

    // ========== 数据验证 ==========

    /**
     * 旧格式按单元格记；设置相同的单元格归成一条规则，同一列里连续的行并成一个区域
     */
    private static JSONArray validations(JSONObject verification, String unitId, String sheetId) {
        JSONArray result = new JSONArray();
        if (verification == null) {
            return result;
        }
        Map<String, JSONObject> rules = new LinkedHashMap<>(); // 规则内容 → 规则
        Map<String, TreeMap<Long, int[]>> cells = new LinkedHashMap<>(); // 规则内容 → 单元格（按列、行排）
        for (Map.Entry<String, Object> entry : verification.entrySet()) {
            int[] position = position(entry.getKey());
            JSONObject rule = position == null ? null : validation(object(entry.getValue()));
            if (rule == null) {
                continue;
            }
            String key = rule.toJSONString();
            rules.putIfAbsent(key, rule);
            cells.computeIfAbsent(key, k -> new TreeMap<>()).put(cellKey(position[1], position[0]), position);
        }
        int index = 0;
        for (Map.Entry<String, JSONObject> entry : rules.entrySet()) {
            JSONArray ranges = new JSONArray();
            JSONObject current = null;
            for (int[] position : cells.get(entry.getKey()).values()) {
                if (current != null && current.getIntValue("startColumn") == position[1] && current.getIntValue("endRow") + 1 == position[0]) {
                    current.put("endRow", position[0]);
                    continue;
                }
                current = rangeOf(position[0], position[0], position[1], position[1], unitId, sheetId);
                ranges.add(current);
            }
            result.add(entry.getValue().fluentPut("uid", "aj-dv-" + (++index)).fluentPut("ranges", ranges));
        }
        return result;
    }

    /**
     * @return Univer 的数据验证规则（不含编号与区域）；转换不了时返回 null
     */
    private static JSONObject validation(JSONObject item) {
        if (item == null) {
            return null;
        }
        String type = String.valueOf(item.get("type"));
        String type2 = item.get("type2") == null ? "" : item.get("type2").toString();
        String value1 = item.get("value1") == null ? "" : item.get("value1").toString();
        String value2 = item.get("value2") == null ? "" : item.get("value2").toString();
        JSONObject rule = new JSONObject();
        switch (type) {
            case "dropdown":
                if (value1.trim().isEmpty()) {
                    return null;
                }
                // 选项：逗号分隔的文本原样；单元格区域写成公式
                rule.fluentPut("type", isTrue(item.get("type2")) || "true".equals(type2) ? "listMultiple" : "list")
                        .fluentPut("formula1", value1.matches("^(?:[^!,]+!)?\\$?[A-Za-z]{1,3}\\$?\\d+(?::\\$?[A-Za-z]{1,3}\\$?\\d+)?$") ? "=" + value1 : value1)
                        .fluentPut("showDropDown", true);
                break;
            case "checkbox":
                rule.fluentPut("type", "checkbox");
                if (!value1.isEmpty() || !value2.isEmpty()) {
                    rule.fluentPut("formula1", value1).fluentPut("formula2", value2);
                }
                break;
            case "number":
            case "number_decimal":
            case "number_integer":
            case "text_length":
            case "date": {
                String operator = OPERATORS.get(type2);
                boolean two = "between".equals(operator) || "notBetween".equals(operator);
                if (operator == null || value1.trim().isEmpty() || (two && value2.trim().isEmpty())) {
                    return null;
                }
                rule.fluentPut("type", "number_integer".equals(type) ? "whole" : "text_length".equals(type) ? "textLength"
                        : "date".equals(type) ? "date" : "decimal").fluentPut("operator", operator).fluentPut("formula1", value1.trim());
                if (two) {
                    rule.fluentPut("formula2", value2.trim());
                }
                break;
            }
            default:
                return null;
        }
        // 输入无效时：禁止输入，或只提示
        rule.fluentPut("errorStyle", isTrue(item.get("prohibitInput")) ? 1 : 2);
        if (isTrue(item.get("hintShow")) && item.get("hintText") != null && !item.get("hintText").toString().isEmpty()) {
            rule.fluentPut("showInputMessage", true).fluentPut("prompt", item.get("hintText").toString());
        }
        return rule;
    }

    // ========== 区域、位置 ==========

    /**
     * 旧格式的区域数组 [{row: [起, 止], column: [起, 止]}] → Univer 的区域数组；有一个区域不合法时返回 null
     */
    private static JSONArray ranges(Object cellRange, String unitId, String sheetId) {
        if (!(cellRange instanceof List)) {
            return null;
        }
        JSONArray result = new JSONArray();
        for (Object item : (List<?>) cellRange) {
            JSONObject range = range(object(item));
            if (range == null) {
                return null;
            }
            result.add(range.fluentPut("startAbsoluteRefType", 0).fluentPut("endAbsoluteRefType", 0).fluentPut("rangeType", 0)
                    .fluentPut("unitId", unitId).fluentPut("sheetId", sheetId));
        }
        return result;
    }

    private static JSONObject range(JSONObject item) {
        List<?> row = item != null && item.get("row") instanceof List ? (List<?>) item.get("row") : null;
        List<?> column = item != null && item.get("column") instanceof List ? (List<?>) item.get("column") : null;
        if (row == null || column == null || row.size() < 2 || column.size() < 2) {
            return null;
        }
        Integer startRow = toInt(row.get(0));
        Integer endRow = toInt(row.get(1));
        Integer startColumn = toInt(column.get(0));
        Integer endColumn = toInt(column.get(1));
        if (startRow == null || endRow == null || startColumn == null || endColumn == null || startRow < 0 || startColumn < 0
                || endRow < startRow || endColumn < startColumn) {
            return null;
        }
        return new JSONObject().fluentPut("startRow", startRow).fluentPut("startColumn", startColumn)
                .fluentPut("endRow", endRow).fluentPut("endColumn", endColumn);
    }

    private static JSONObject rangeOf(int startRow, int endRow, int startColumn, int endColumn, String unitId, String sheetId) {
        return new JSONObject().fluentPut("startRow", startRow).fluentPut("startColumn", startColumn).fluentPut("endRow", endRow)
                .fluentPut("endColumn", endColumn).fluentPut("startAbsoluteRefType", 0).fluentPut("endAbsoluteRefType", 0)
                .fluentPut("rangeType", 0).fluentPut("unitId", unitId).fluentPut("sheetId", sheetId);
    }

    /**
     * 旧格式的单元格键「行_列」→ {行, 列}；不合法时返回 null
     */
    private static int[] position(String key) {
        String[] parts = key == null ? new String[0] : key.split("_");
        Integer row = parts.length == 2 ? toInt(parts[0]) : null;
        Integer column = parts.length == 2 ? toInt(parts[1]) : null;
        return row == null || column == null || row < 0 || column < 0 ? null : new int[]{row, column};
    }

    private static boolean isExternal(JSONObject link) {
        return link.get("linkType") == null || "external".equals(link.get("linkType"));
    }

    private static Double number(Object value) {
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        try {
            return Double.valueOf(value.toString().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

}
