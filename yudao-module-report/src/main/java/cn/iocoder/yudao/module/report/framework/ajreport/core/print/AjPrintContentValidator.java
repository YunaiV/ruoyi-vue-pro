package cn.iocoder.yudao.module.report.framework.ajreport.core.print;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONException;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_PRINT_CONTENT_INVALID;

/**
 * AJ 打印模板（HiPrint）内容的最低安全校验：保存时由后端执行，渲染端另做；纯函数，不访问库
 *
 * 只拦会让模板“执行代码、加载危险资源、撑爆渲染”的写法，允许无害的额外属性（不因未知键拒绝）。
 * 不合法时抛出 {@link cn.iocoder.yudao.framework.common.exception.ServiceException}，错误信息带 JSON 位置，
 * 如 template.panels[0].printElements[3].options.formatter
 *
 * @author 芋道源码
 */
public final class AjPrintContentValidator {

    /**
     * 递归扫描脚本键的深度上限，防止恶意深层嵌套导致栈溢出
     */
    private static final int MAX_DEPTH = 64;

    /**
     * 元素类型白名单：明确不含 html
     */
    private static final Set<String> ELEMENT_TYPES = new HashSet<>(Arrays.asList(
            "text", "longText", "table", "image", "barcode", "qrcode", "hline", "vline", "rect", "oval"));
    /**
     * 文本元素允许的内容类型
     */
    private static final Set<String> TEXT_TYPES = new HashSet<>(Arrays.asList("text", "barcode", "qrcode"));
    /**
     * 表格单元格允许的内容类型
     */
    private static final Set<String> TABLE_TEXT_TYPES = new HashSet<>(Arrays.asList(
            "text", "barcode", "qrcode", "image", "sequence"));

    /**
     * 以 formatter、styler 结尾、可带数字后缀的键（已转小写）
     */
    private static final Pattern SCRIPT_KEY = Pattern.compile("^.*(formatter|styler)\\d*$");
    /**
     * 可执行脚本的配置键，需要拒绝
     */
    private static final Set<String> SCRIPT_KEYS = new HashSet<>(Arrays.asList("stylerheader", "rowscolumnsmerge"));
    /**
     * 字段名的格式
     */
    private static final Pattern FIELD_PATTERN = Pattern.compile("^[A-Za-z0-9_\\u4e00-\\u9fa5.-]+$");
    /**
     * 允许的图片 data URL 格式
     */
    private static final Pattern DATA_IMAGE_PATTERN = Pattern.compile("^data:image/(png|jpeg|gif|webp);base64,.*",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    /**
     * HTTP 地址的格式
     */
    private static final Pattern HTTP_PATTERN = Pattern.compile("^https?://.+", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    /**
     * 页码格式里禁止出现的字符
     */
    private static final String PAPER_NUMBER_FORBIDDEN = "`$\\{}";
    /**
     * 页码格式的占位符：当前页
     */
    private static final String PAPER_NUMBER_NO = "${paperNo}";
    /**
     * 页码格式的占位符：总页数
     */
    private static final String PAPER_NUMBER_COUNT = "${paperCount}";

    private AjPrintContentValidator() {
    }

    /**
     * 校验模板内容，并规范化为只含 paper、template 的 JSON；不合法时抛出业务异常
     *
     * @param content 模板 JSON 字符串
     * @return 规范化后的模板 JSON 字符串，外层其它键丢弃
     */
    public static String validateAndNormalize(String content) {
        // 1. 非空、必须是 JSON 对象
        if (StrUtil.isBlank(content)) {
            throw invalid("content", "不能为空");
        }
        Object root;
        try {
            root = JSON.parse(content);
        } catch (JSONException | IllegalArgumentException ex) {
            throw invalid("content", "不是合法的 JSON");
        }
        if (!(root instanceof Map)) {
            throw invalid("content", "必须是 JSON 对象");
        }
        Map<?, ?> envelope = (Map<?, ?>) root;

        // 2. 外层只认 paper、template，其它键丢弃
        if (envelope.containsKey("paper")) {
            validatePaper(envelope.get("paper"));
        }
        Object template = envelope.get("template");
        if (!(template instanceof Map)) {
            throw invalid("template", "必须是对象");
        }
        Object panels = ((Map<?, ?>) template).get("panels");
        if (!(panels instanceof List) || ((List<?>) panels).isEmpty()) {
            throw invalid("template.panels", "必须是非空数组");
        }
        List<?> panelList = (List<?>) panels;

        // 3. 逐个面板
        int elementCount = 0;
        for (int i = 0; i < panelList.size(); i++) {
            elementCount += validatePanel(panelList.get(i), "template.panels[" + i + "]", elementCount);
        }

        // 4. 规范化：只保留 paper、template
        Map<String, Object> normalized = new LinkedHashMap<>();
        if (envelope.containsKey("paper")) {
            normalized.put("paper", envelope.get("paper"));
        }
        normalized.put("template", template);
        return JSON.toJSONString(normalized);
    }

    /**
     * 校验纸张：宽、高填写时必须是正数（毫米）
     *
     * @param paper 纸张
     */
    private static void validatePaper(Object paper) {
        if (!(paper instanceof Map)) {
            throw invalid("paper", "必须是对象");
        }
        for (String key : new String[]{"width", "height"}) {
            Map<?, ?> map = (Map<?, ?>) paper;
            if (map.containsKey(key) && !isPositiveNumber(map.get(key))) {
                throw invalid("paper." + key, "必须是正数（毫米）");
            }
        }
    }

    /**
     * 校验面板：脚本键、页码格式、元素
     *
     * @param panel  面板
     * @param path   JSON 位置，用于错误信息
     * @param before 之前面板已累计的元素数
     * @return 本面板的元素数
     */
    private static int validatePanel(Object panel, String path, int before) {
        if (!(panel instanceof Map)) {
            throw invalid(path, "必须是对象");
        }
        Map<?, ?> panelMap = (Map<?, ?>) panel;
        // 1. 脚本键：整个面板递归扫描（含元素、options、表格列）
        scanScriptKeys(panelMap, path, 0);
        // 2. paperNumberFormat
        if (panelMap.containsKey("paperNumberFormat")) {
            validatePaperNumberFormat(panelMap.get("paperNumberFormat"), path + ".paperNumberFormat");
        }
        // 3. 元素
        if (!panelMap.containsKey("printElements") || panelMap.get("printElements") == null) {
            return 0;
        }
        Object elements = panelMap.get("printElements");
        if (!(elements instanceof List)) {
            throw invalid(path + ".printElements", "必须是数组");
        }
        List<?> list = (List<?>) elements;
        for (int i = 0; i < list.size(); i++) {
            validateElement(list.get(i), path + ".printElements[" + i + "]");
        }
        return list.size();
    }

    /**
     * 校验页码格式：只允许文字与 ${paperNo}、${paperCount} 占位符
     *
     * @param value 页码格式
     * @param path  JSON 位置
     */
    private static void validatePaperNumberFormat(Object value, String path) {
        if (!(value instanceof String)) {
            throw invalid(path, "必须是字符串");
        }
        String format = (String) value;
        // 引擎把格式串当模板字符串 eval（默认格式就是 ${paperNo}-${paperCount}），只放行这两个占位符
        String rest = format.replace(PAPER_NUMBER_NO, "").replace(PAPER_NUMBER_COUNT, "");
        for (int i = 0; i < rest.length(); i++) {
            if (PAPER_NUMBER_FORBIDDEN.indexOf(rest.charAt(i)) >= 0) {
                throw invalid(path, "只允许文字与 ${paperNo}、${paperCount} 占位符，不能包含其他 ` $ \\ { } 字符");
            }
        }
    }

    /**
     * 校验元素：类型白名单，以及 options 中的文本类型、字段、图片地址、表格列
     *
     * @param element 元素
     * @param path    JSON 位置
     */
    private static void validateElement(Object element, String path) {
        if (!(element instanceof Map)) {
            throw invalid(path, "必须是对象");
        }
        Map<?, ?> elementMap = (Map<?, ?>) element;
        // 1. 类型白名单
        Object typeInfo = elementMap.get("printElementType");
        if (!(typeInfo instanceof Map)) {
            throw invalid(path + ".printElementType", "必须是对象");
        }
        Object type = ((Map<?, ?>) typeInfo).get("type");
        if (!(type instanceof String) || !ELEMENT_TYPES.contains(type)) {
            throw invalid(path + ".printElementType.type", "不支持的元素类型：" + type);
        }
        // 2. options：未填写时不校验
        if (!elementMap.containsKey("options") || elementMap.get("options") == null) {
            return;
        }
        Object options = elementMap.get("options");
        if (!(options instanceof Map)) {
            throw invalid(path + ".options", "必须是对象");
        }
        Map<?, ?> optionsMap = (Map<?, ?>) options;
        String optionsPath = path + ".options";
        // 3. 文本类型、字段
        if (optionsMap.containsKey("textType") && !isIn(optionsMap.get("textType"), TEXT_TYPES)) {
            throw invalid(optionsPath + ".textType", "必须是 text、barcode、qrcode 之一");
        }
        if (optionsMap.containsKey("field")) {
            validateField(optionsMap.get("field"), optionsPath + ".field");
        }
        // 4. 图片地址：与前端一致，任何元素的 src 都按图片地址校验
        if (optionsMap.containsKey("src")) {
            validateImageSrc(optionsMap.get("src"), optionsPath + ".src");
        }
        // 5. 表格列
        if (optionsMap.containsKey("columns") && optionsMap.get("columns") != null) {
            validateColumns(optionsMap.get("columns"), optionsPath + ".columns");
        }
    }

    /**
     * 校验表格列：二维数组（多行表头），每列校验单元格类型与字段
     *
     * @param columns 表格列
     * @param path    JSON 位置
     */
    private static void validateColumns(Object columns, String path) {
        if (!(columns instanceof List)) {
            throw invalid(path, "必须是二维数组");
        }
        // 逐行表头、逐列校验
        List<?> rows = (List<?>) columns;
        for (int r = 0; r < rows.size(); r++) {
            String rowPath = path + "[" + r + "]";
            if (!(rows.get(r) instanceof List)) {
                throw invalid(rowPath, "必须是数组");
            }
            List<?> row = (List<?>) rows.get(r);
            for (int c = 0; c < row.size(); c++) {
                String columnPath = rowPath + "[" + c + "]";
                if (!(row.get(c) instanceof Map)) {
                    throw invalid(columnPath, "必须是对象");
                }
                Map<?, ?> column = (Map<?, ?>) row.get(c);
                if (column.containsKey("tableTextType") && !isIn(column.get("tableTextType"), TABLE_TEXT_TYPES)) {
                    throw invalid(columnPath + ".tableTextType", "必须是 text、barcode、qrcode、image、sequence 之一");
                }
                if (column.containsKey("field")) {
                    validateField(column.get("field"), columnPath + ".field");
                }
            }
        }
    }

    /**
     * 校验字段路径：只允许字母、数字、下划线、中文、点、短横线
     *
     * @param field 字段路径
     * @param path  JSON 位置
     */
    private static void validateField(Object field, String path) {
        if (!(field instanceof String)) {
            throw invalid(path, "必须是字符串");
        }
        if (!FIELD_PATTERN.matcher((String) field).matches()) {
            throw invalid(path, "字段路径只能包含字母、数字、下划线、中文、点、短横线，不能为空");
        }
    }

    /**
     * 校验图片地址：只允许相对路径、http(s) 地址、栅格图片的 base64 data URL
     *
     * @param src  图片地址，空值不校验
     * @param path JSON 位置
     */
    private static void validateImageSrc(Object src, String path) {
        // 1. 空值不校验
        if (src == null) {
            return;
        }
        if (!(src instanceof String)) {
            throw invalid(path, "必须是字符串");
        }
        String value = (String) src;
        if (value.isEmpty()) {
            return;
        }
        // 2. 相对路径
        if (value.startsWith("/")) { // 相对路径；// 与 /\ 会被浏览器当成协议相对地址
            if (value.startsWith("//") || value.startsWith("/\\")) {
                throw invalid(path, "不允许协议相对地址");
            }
            return;
        }
        // 3. http(s) 地址、栅格图片 data URL
        if (HTTP_PATTERN.matcher(value).matches() || DATA_IMAGE_PATTERN.matcher(value).matches()) {
            return;
        }
        throw invalid(path, "图片地址只允许相对路径、http(s) 地址或 png/jpeg/gif/webp 的 base64 data URL");
    }

    /**
     * 递归扫描对象键，发现脚本键且值不为空时拒绝
     *
     * @param node  当前节点
     * @param path  JSON 位置
     * @param depth 当前深度，超过 {@link #MAX_DEPTH} 时拒绝
     */
    private static void scanScriptKeys(Object node, String path, int depth) {
        if (depth > MAX_DEPTH) {
            throw invalid(path, "嵌套层级过深");
        }
        // 情况一：对象，逐个键检查后继续扫描值
        if (node instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) node).entrySet()) {
                String key = String.valueOf(entry.getKey());
                String childPath = path + "." + key;
                Object value = entry.getValue();
                if (isScriptKey(key) && value != null && !"".equals(value)) {
                    throw invalid(childPath, "不允许包含脚本");
                }
                scanScriptKeys(value, childPath, depth + 1);
            }
        } else if (node instanceof List) {
            // 情况二：数组，逐项扫描
            List<?> list = (List<?>) node;
            for (int i = 0; i < list.size(); i++) {
                scanScriptKeys(list.get(i), path + "[" + i + "]", depth + 1);
            }
        }
    }

    private static boolean isScriptKey(String key) {
        String lower = key.toLowerCase();
        return SCRIPT_KEYS.contains(lower) || SCRIPT_KEY.matcher(lower).matches();
    }

    private static boolean isIn(Object value, Set<String> allow) {
        return value instanceof String && allow.contains(value);
    }

    /**
     * 是否为正数：排除无穷大与 NaN
     *
     * @param value 值
     * @return 是否为正数
     */
    private static boolean isPositiveNumber(Object value) {
        // JSON 小数解析为 BigDecimal，直接比较符号
        if (value instanceof BigDecimal) {
            return ((BigDecimal) value).signum() > 0;
        }
        if (value instanceof Number) {
            double d = ((Number) value).doubleValue();
            return d > 0 && !Double.isInfinite(d) && !Double.isNaN(d);
        }
        return false;
    }

    private static ServiceException invalid(String position, String reason) {
        return exception(AJ_PRINT_CONTENT_INVALID, position, reason);
    }

}
