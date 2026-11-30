package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// TODO @AI：能都使用 fastjosn2 么？jdk8 也是。。。可以评估下；
/**
 * Excel 报表落库格式（Univer 工作簿快照 IWorkbookData）的公共部分：键名、格式版本标记、结构校验，
 * 以及快照与内部模型之间的 JSON 类型桥接（上游跟进 AF.24）
 *
 * 落库与接口只有快照一种格式；展开、公式重算、图表、xlsx、PDF、Word 的既有算法仍在内部模型（工作表数组）上运行，
 * 由 {@link AjUniverSnapshotReader} 读入、{@link AjUniverSnapshotWriter} 写出，算法本身不改。
 * 新代码用 fastjson2；内部模型是既有算法使用的 com.alibaba.fastjson 类型，只在 {@link #toInternalSheets} 这一处转换
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AjUniverSnapshotUtil {

    /**
     * 快照的 appVersion：前端外置运行时锁定的 Univer 版本
     */
    public static final String APP_VERSION = "1.6.2";
    /**
     * 格式版本号，写在快照的 custom.ajFormat.version；结构不兼容时递增
     */
    public static final int FORMAT_VERSION = 1;
    /**
     * 格式类型，写在快照的 custom.ajFormat.type
     */
    public static final String FORMAT_TYPE = "univer";

    /**
     * 快照 custom 里的格式版本标记：{type: univer, version: 1}
     */
    public static final String KEY_FORMAT = "ajFormat";
    /**
     * 快照 custom 里的查看设置，内容同 {@link AjExcelSheetConstants#KEY_VIEW_CONFIG}
     */
    public static final String KEY_CUSTOM_VIEW_CONFIG = AjExcelSheetConstants.KEY_VIEW_CONFIG;

    /**
     * 内部模型的工作表：读取器暂存的、内部模型用不到的 Univer 工作表键（冻结、缩放、默认样式等），写出器原样写回
     */
    static final String KEY_SHEET_STASH = "ajUniverSheet";
    /**
     * 内部模型的第一个工作表：读取器暂存的 Univer 工作簿键（编号、名称、其他插件的资源等），写出器原样写回
     */
    static final String KEY_WORKBOOK_STASH = "ajUniverWorkbook";
    /**
     * 内部模型的图片：读取器暂存的 Univer 绘图项原文，写出器在它之上改写位置
     */
    static final String KEY_DRAWING_STASH = "ajUniverDrawing";
    /**
     * 单元格 custom：迁移时记下的旧字体编号 {i: 旧编号, n: 迁移时换成的字体名}。
     * 旧预览与旧导出对同一编号用的是两张不同的字体表；读取器在样式里的字体名仍是 n 时还原成编号（导出不变），被改过则以新字体名为准
     */
    static final String KEY_LEGACY_FONT = "ajFf";
    /**
     * 单元格 custom：内部模型的值类型 ct.t（n 数值、s 字符串、d 日期、e 错误、b 逻辑、g 常规）。
     * 值类型决定展开、导出时怎么处理值（如数值类型的模板格，展开出的数字文本才写成数值），而 Univer 的值类型只有数值、文本、逻辑，
     * 所以只在按值与格式推不出原类型（见 {@link #naturalType}）时记下，读取器据此还原
     */
    static final String KEY_CELL_TYPE_MARK = "ajCt";

    /**
     * 工作表暂存里的标记：默认样式 defaultStyle 在快照里写的是样式编号。读取器把编号换成样式对象（写出器会重建样式表，旧编号不能原样写回），
     * 写出器见到这个标记时把样式登记进新的样式表、仍写编号，不重复存一份样式
     */
    static final String KEY_STYLE_REF = "ajStyleRef";

    /**
     * 内部模型里的键：单元格文档里的自定义区间（超链接等，Univer 的 body.customRanges），连同当时的文字 {dataStream, customRanges}。
     * 内部模型没有超链接，区间原样带着，写出器在文字没变时写回，预览里超链接仍可点；导出不带（同旧导出）。放在两处：
     * 1. 只有超链接、没有分段字体的单行文字：按普通文本单元格读（导出时就是普通文本，不变成富文本），键在值对象上
     * 2. 带分段字体或多行的富文本：键在 ct 上
     */
    static final String KEY_CUSTOM_RANGES = "ajRanges";

    /**
     * 预览快照的单元格 custom：公式格的公式文本。预览只下发重算后的值，公式文本放在这里仅供查看，不参与计算
     */
    public static final String KEY_PREVIEW_FORMULA = "ajFormula";

    /**
     * Univer 绘图插件在快照 resources 里的名称：浮动图片、浮动 DOM（图表）都在这里
     */
    static final String RESOURCE_DRAWING = "SHEET_DRAWING_PLUGIN";
    /**
     * 绘图类型：图片
     */
    static final int DRAWING_TYPE_IMAGE = 0;
    /**
     * 绘图类型：浮动 DOM
     */
    static final int DRAWING_TYPE_DOM = 8;
    /**
     * 图表浮动 DOM 的组件键，同前端外置运行时注册的组件
     */
    static final String CHART_COMPONENT_KEY = "AjExcelChart";

    /**
     * 旧设计器（Luckysheet）的字体表：下标即单元格 ff 的编号。取自一期验收用的资源包 luckysheet.umd.js 的 fontarray
     */
    static final String[] LEGACY_PREVIEW_FONTS = {"Times New Roman", "Arial", "Tahoma", "Verdana", "微软雅黑", "宋体", "黑体",
            "楷体", "仿宋", "新宋体", "华文新魏", "华文行楷", "华文隶书"};
    /**
     * 内部模型的默认行高、列宽（像素，不含 1 像素网格线），同 AjXlsExportUtil 的 PREVIEW_DEFAULT_*
     */
    static final int INTERNAL_DEFAULT_ROW_HEIGHT = 19;
    /**
     * 内部模型的默认列宽
     */
    static final int INTERNAL_DEFAULT_COLUMN_WIDTH = 73;
    /**
     * 内部模型没有 row、column 时的默认行数、列数，同 AjExcelSheetExpander
     */
    static final int INTERNAL_DEFAULT_ROW_COUNT = 84;
    /**
     * 内部模型没有 column 时的默认列数
     */
    static final int INTERNAL_DEFAULT_COLUMN_COUNT = 60;
    /**
     * xlsx 的最大行下标、列下标（从 0 开始）
     */
    static final int MAX_ROW_INDEX = 1_048_575;
    /**
     * xlsx 的最大列下标
     */
    static final int MAX_COLUMN_INDEX = 16_383;

    // ========== 校验 ==========

    /**
     * 解析并校验落库内容是本格式的快照：顶层是对象，带格式版本标记，sheetOrder 里的工作表都存在
     *
     * @param content 落库内容
     * @return 快照
     * @throws IllegalArgumentException 不是本格式的快照，信息里是原因
     */
    public static JSONObject parse(String content) {
        Object parsed;
        try {
            parsed = JSON.parse(content);
        } catch (JSONException ex) {
            throw new IllegalArgumentException("不是合法的 JSON");
        }
        if (!(parsed instanceof JSONObject)) {
            throw new IllegalArgumentException("顶层不是 JSON 对象");
        }
        JSONObject snapshot = (JSONObject) parsed;
        validate(snapshot);
        return snapshot;
    }

    /**
     * 校验快照结构，规则见 {@link #parse}
     */
    public static void validate(JSONObject snapshot) {
        // 1. 格式版本标记
        JSONObject custom = object(snapshot.get("custom"));
        JSONObject format = custom == null ? null : object(custom.get(KEY_FORMAT));
        if (format == null || !FORMAT_TYPE.equals(format.get("type"))) {
            throw new IllegalArgumentException("缺少格式版本标记 custom." + KEY_FORMAT);
        }
        Integer version = toInt(format.get("version"));
        if (version == null || version != FORMAT_VERSION) {
            throw new IllegalArgumentException("不支持的格式版本 " + format.get("version"));
        }
        // 2. 工作表：sheetOrder 是非空的字符串数组，每个编号在 sheets 里是对象
        JSONObject sheets = object(snapshot.get("sheets"));
        Object order = snapshot.get("sheetOrder");
        if (sheets == null || !(order instanceof List) || ((List<?>) order).isEmpty()) {
            throw new IllegalArgumentException("缺少工作表（sheets、sheetOrder）");
        }
        for (Object id : (List<?>) order) {
            if (!(id instanceof String) || object(sheets.get(id)) == null) {
                throw new IllegalArgumentException("工作表 " + id + " 不存在");
            }
        }
    }

    /**
     * 写入格式版本标记
     */
    static void markFormat(JSONObject custom) {
        custom.put(KEY_FORMAT, new JSONObject().fluentPut("type", FORMAT_TYPE).fluentPut("version", FORMAT_VERSION));
    }

    /**
     * 快照里的查看设置；没有时返回 null
     */
    public static JSONObject getViewConfig(JSONObject snapshot) {
        JSONObject custom = snapshot == null ? null : object(snapshot.get("custom"));
        return custom == null ? null : object(custom.get(KEY_CUSTOM_VIEW_CONFIG));
    }

    // ========== 与内部模型的类型桥接 ==========

    /**
     * 读取器的结果转成内部模型的类型（com.alibaba.fastjson）：既有算法按该类型判断对象、数组，逐层转换
     */
    public static List<com.alibaba.fastjson.JSONObject> toInternalSheets(List<JSONObject> sheets) {
        List<com.alibaba.fastjson.JSONObject> result = new ArrayList<>(sheets.size());
        for (JSONObject sheet : sheets) {
            result.add((com.alibaba.fastjson.JSONObject) toInternal(sheet));
        }
        return result;
    }

    private static Object toInternal(Object value) {
        if (value instanceof Map) {
            com.alibaba.fastjson.JSONObject object = new com.alibaba.fastjson.JSONObject(true);
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                object.put(String.valueOf(entry.getKey()), toInternal(entry.getValue()));
            }
            return object;
        }
        if (value instanceof List) {
            com.alibaba.fastjson.JSONArray array = new com.alibaba.fastjson.JSONArray();
            for (Object item : (List<?>) value) {
                array.add(toInternal(item));
            }
            return array;
        }
        return value;
    }

    // ========== 值类型 ==========

    /**
     * 按 Univer 单元格的值、值类型与数字格式得出内部模型的值类型 ct.t，同旧设计器的规则：
     * 逻辑值是 b；数值是 n；文本在文本格式（@）或强制文本下是 s，设了日期时间格式是 d，设了其他数字格式是 n（如带格式的占位符），否则是常规 g
     *
     * @param value 单元格的值 v
     * @param type  单元格的值类型 t：1 文本、2 数值、3 逻辑、4 强制文本
     * @param fa    数字格式，没有时为 General
     */
    static String naturalType(Object value, Integer type, String fa) {
        if ((type != null && type == 3) || value instanceof Boolean) {
            return "b";
        }
        if (value instanceof Number && (type == null || type == 2)) {
            return "n";
        }
        if ("@".equals(fa) || (type != null && type == 4)) {
            return "s";
        }
        if (fa == null || fa.isEmpty() || "General".equalsIgnoreCase(fa)) {
            return "g";
        }
        return isDatePattern(fa) ? "d" : "n";
    }

    /**
     * 数字格式是否日期时间格式：去掉引号里的文字、方括号里的颜色与条件后，含年月日时分秒的占位符
     */
    static boolean isDatePattern(String pattern) {
        String stripped = pattern.replaceAll("\"[^\"]*\"", "").replaceAll("\\[[^\\]]*\\]", "").replaceAll("\\\\.", "");
        if (stripped.toUpperCase().contains("AM/PM")) {
            return true;
        }
        for (int i = 0; i < stripped.length(); i++) {
            char ch = Character.toLowerCase(stripped.charAt(i));
            if (ch == 'y' || ch == 'm' || ch == 'd' || ch == 'h' || ch == 's') {
                return true;
            }
        }
        return false;
    }

    // ========== 取值 ==========

    /**
     * @return 是对象时返回 fastjson2 的 JSONObject（其他 Map 浅拷贝一层）；否则返回 null
     */
    @SuppressWarnings("unchecked")
    static JSONObject object(Object value) {
        if (value instanceof JSONObject) {
            return (JSONObject) value;
        }
        return value instanceof Map ? new JSONObject((Map<String, Object>) value) : null;
    }

    /**
     * 深拷贝成 fastjson2 的类型
     */
    static Object copy(Object value) {
        if (value instanceof Map) {
            JSONObject object = new JSONObject();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                object.put(String.valueOf(entry.getKey()), copy(entry.getValue()));
            }
            return object;
        }
        if (value instanceof List) {
            JSONArray array = new JSONArray();
            for (Object item : (List<?>) value) {
                array.add(copy(item));
            }
            return array;
        }
        return value;
    }

    /**
     * @return 整数；小数截断，数字文本按数字解析（兼容 "12"、"12.0"、"12px"），其他返回 null
     */
    static Integer toInt(Object value) {
        Double number = toDouble(value);
        return number == null ? null : (int) Math.floor(number);
    }

    /**
     * @return 有限的数字；数字文本取开头的数字部分，其他返回 null
     */
    static Double toDouble(Object value) {
        if (value instanceof Number) {
            double number = ((Number) value).doubleValue();
            return Double.isNaN(number) || Double.isInfinite(number) ? null : number;
        }
        if (!(value instanceof String)) {
            return null;
        }
        String text = ((String) value).trim();
        int end = 0;
        while (end < text.length() && (Character.isDigit(text.charAt(end)) || text.charAt(end) == '.'
                || (end == 0 && (text.charAt(end) == '-' || text.charAt(end) == '+')))) {
            end++;
        }
        try {
            return end == 0 ? null : Double.valueOf(text.substring(0, end));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 开关类字段的「是」：数字 1、true，或它们的文本
     */
    static boolean isTrue(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue() == 1;
        }
        return value != null && ("1".equals(value.toString().trim()) || "true".equalsIgnoreCase(value.toString().trim()));
    }

    /**
     * 单元格位置的键：行号在高位
     */
    static long cellKey(int row, int column) {
        return ((long) row << 16) | column;
    }

    static int keyRow(long key) {
        return (int) (key >> 16);
    }

    static int keyColumn(long key) {
        return (int) (key & 0xFFFF);
    }

}
