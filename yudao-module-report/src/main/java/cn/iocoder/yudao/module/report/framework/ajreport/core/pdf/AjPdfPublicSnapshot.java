package cn.iocoder.yudao.module.report.framework.ajreport.core.pdf;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 匿名分享由浏览器生成 PDF 时下发的公开快照：从填好数据的快照（{@link AjPdfSnapshotFiller} 的结果）按渲染白名单重新组装，
 * 只带实际参与绘制的页面、元素、样式、表格列与单元格、图片资源，其余一律不带（附件、图层、元数据、原生文字、名称、绑定字段、
 * 设计时的元素编号、表格列的字段名、隐藏元素、校验与计算表达式、链接、内嵌字体等），同服务端公开输出不给匿名访问者底图原文件：
 * 1. 底图：由调用方按公开输出另生成只有底图、底图页为图片的 PDF 传入（见 {@link #baseOnly(JSONObject)}），与 pageOrder 逐页对应，
 *    引用底图的页面改为引用同序号的页
 * 2. 元素：只认浏览器生成范围内的类型（文本、图片、表格、矩形等图形、直线、椭圆）的绘制字段；其他类型只留编号、类型、位置，
 *    由浏览器端的校验按「不在范围内」报错，不会悄悄画出或漏掉
 * 3. 字段值按渲染时的类型复制：简单字段只认字符串、数值、布尔中对应的一种（对象、数组不带），对象字段只复制已定义的键，
 *    数组字段逐项按同样规则复制
 * 4. 表格：数据行只留可见列数以内的单元格，单元格只留字符串、数值、布尔（其他为空串）；单元格样式只留可见列内的；
 *    文本：固定按字面输出（textFormat 为 plain，同服务端），不按 inline-markdown 生成链接
 * 5. 图片：只留内嵌的 PNG、JPEG（data:image/png、data:image/jpeg 的 base64 data URI）与它引用的同样格式的图片资源；
 *    外部地址、其他格式不下发，浏览器端按没有图片报错
 *
 * 快照里有公开快照表达不了、但会影响输出的写法（{@link #isSupported(JSONObject)} 为 false）时，调用方报错
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AjPdfPublicSnapshot {

    /**
     * 会影响输出、公开快照不带的元数据：同前端 univerPdfs.ts 的 UNSUPPORTED_METADATA
     */
    private static final List<String> UNSUPPORTED_METADATA = Arrays.asList(
            "watermarkText", "excludeBasePdfOnExport", "startPageNumber", "bookmarks", "batesConfig", "nativeTextSpansByPage");

    /**
     * 字段值的类型：只复制类型相符的值
     */
    private enum Kind {
        STRING, NUMBER, BOOLEAN,
        /** 字符串、数值、布尔之一 */
        SCALAR,
        NUMBER_LIST, STRING_LIST
    }

    /**
     * 对象数组的类型：每项按 spec 复制，不是对象的项不带
     */
    private static final class ListOf {

        /**
         * 每项的字段定义，同 {@link #spec(Object...)}
         */
        private final Map<String, Object> spec;

        private ListOf(Map<String, Object> spec) {
            this.spec = spec;
        }

    }

    /**
     * 页面尺寸的字段
     */
    private static final Map<String, Object> PAGE_SIZE = spec("width", Kind.NUMBER, "height", Kind.NUMBER, "preset", Kind.STRING);
    /**
     * 图片裁剪框的字段
     */
    private static final Map<String, Object> CROP_BOX = spec("left", Kind.NUMBER, "top", Kind.NUMBER,
            "width", Kind.NUMBER, "height", Kind.NUMBER);
    /**
     * 文档的字段
     */
    private static final Map<String, Object> DOCUMENT = spec("pageSize", PAGE_SIZE, "margins", Kind.NUMBER_LIST);
    /**
     * 页面的字段
     */
    private static final Map<String, Object> PAGE = spec("id", Kind.STRING, "pageSize", PAGE_SIZE,
            "backgroundColor", Kind.STRING, "rotation", Kind.NUMBER, "cropBox", CROP_BOX);
    /**
     * 元素位置与尺寸的字段
     */
    private static final Map<String, Object> TRANSFORM = spec("left", Kind.NUMBER, "top", Kind.NUMBER, "width", Kind.NUMBER,
            "height", Kind.NUMBER, "angle", Kind.NUMBER, "flipX", Kind.BOOLEAN, "flipY", Kind.BOOLEAN);
    /**
     * 边框宽度的字段
     */
    private static final Map<String, Object> BORDER_WIDTHS = spec("top", Kind.NUMBER, "right", Kind.NUMBER,
            "bottom", Kind.NUMBER, "left", Kind.NUMBER);
    /**
     * 元素样式的字段
     */
    private static final Map<String, Object> STYLE = spec("fontFamily", Kind.STRING, "fontSize", Kind.NUMBER,
            "fontWeight", Kind.STRING, "italic", Kind.BOOLEAN, "underline", Kind.BOOLEAN, "strikethrough", Kind.BOOLEAN,
            "characterSpacing", Kind.NUMBER, "color", Kind.STRING, "backgroundColor", Kind.STRING, "borderColor", Kind.STRING,
            "borderWidth", Kind.NUMBER, "borderRadius", Kind.NUMBER, "textAlign", Kind.STRING, "verticalAlign", Kind.STRING,
            "lineHeight", Kind.NUMBER, "padding", Kind.NUMBER, "borderStyle", Kind.STRING, "borderWidths", BORDER_WIDTHS);
    /**
     * 富文本片段的字段
     */
    private static final Map<String, Object> RICH_SPAN = spec("text", Kind.STRING, "bold", Kind.BOOLEAN, "italic", Kind.BOOLEAN,
            "color", Kind.STRING, "fontSize", Kind.NUMBER, "underline", Kind.BOOLEAN, "strikethrough", Kind.BOOLEAN,
            "code", Kind.BOOLEAN, "backgroundColor", Kind.STRING);
    /**
     * 表格列的字段
     */
    private static final Map<String, Object> COLUMN = spec("header", Kind.STRING, "widthRatio", Kind.NUMBER,
            "align", Kind.STRING, "verticalAlign", Kind.STRING, "format", Kind.STRING, "decimals", Kind.NUMBER,
            "currencySymbol", Kind.STRING, "autoFitFontSize", Kind.BOOLEAN, "minFontSize", Kind.NUMBER);
    /**
     * 合并单元格的字段
     */
    private static final Map<String, Object> MERGE = spec("row", Kind.NUMBER, "col", Kind.NUMBER,
            "rowSpan", Kind.NUMBER, "colSpan", Kind.NUMBER);
    /**
     * 所有元素共有的绘制字段（编号另行生成）
     */
    private static final Map<String, Object> ELEMENT = spec("type", Kind.STRING, "transform", TRANSFORM,
            "opacity", Kind.NUMBER, "valueFormat", Kind.STRING, "decimals", Kind.NUMBER, "flipX", Kind.BOOLEAN,
            "flipY", Kind.BOOLEAN, "colorType", Kind.STRING, "style", STYLE);
    /**
     * 各元素类型的绘制字段；表格的列、数据行、单元格样式与图片地址另行处理
     */
    private static final Map<String, Map<String, Object>> TYPE_SPECS = new HashMap<>();

    static {
        TYPE_SPECS.put("text", spec("content", Kind.STRING, "anchor", Kind.STRING,
                "overflow", Kind.STRING, "autoFitFontSize", Kind.BOOLEAN, "minFontSize", Kind.NUMBER,
                "dynamicFontSize", spec("min", Kind.NUMBER, "max", Kind.NUMBER, "fit", Kind.STRING),
                "columns", Kind.NUMBER, "columnGapPt", Kind.NUMBER, "richSpans", new ListOf(RICH_SPAN)));
        TYPE_SPECS.put("image", spec("fit", Kind.STRING, "objectPosition", Kind.STRING,
                "crop", spec("left", Kind.NUMBER, "top", Kind.NUMBER, "right", Kind.NUMBER, "bottom", Kind.NUMBER),
                "borderColor", Kind.STRING, "borderWidth", Kind.NUMBER, "borderRadius", Kind.NUMBER));
        TYPE_SPECS.put("table", spec("showHead", Kind.BOOLEAN, "headerHeight", Kind.NUMBER, "rowHeight", Kind.NUMBER,
                "borderColor", Kind.STRING, "borderWidth", Kind.NUMBER, "borderStyle", Kind.STRING,
                "borderWidths", BORDER_WIDTHS, "merges", new ListOf(MERGE), "stripedColor", Kind.STRING,
                "zebraStripeColor", Kind.STRING, "avoidOrphanHeader", Kind.BOOLEAN, "showPageSubtotal", Kind.BOOLEAN,
                "pageSubtotalLabel", Kind.STRING, "showGrandTotal", Kind.BOOLEAN, "grandTotalLabel", Kind.STRING,
                "repeatHeader", Kind.BOOLEAN, "pagination", Kind.STRING, "zebraParity", Kind.STRING,
                "autoFitFontSize", Kind.BOOLEAN, "minFontSize", Kind.NUMBER, "headerStyle", STYLE, "bodyStyle", STYLE));
        TYPE_SPECS.put("shape", spec("shapeType", Kind.STRING, "fillColor", Kind.STRING, "strokeColor", Kind.STRING,
                "strokeWidth", Kind.NUMBER, "borderRadius", Kind.NUMBER, "startArrow", Kind.BOOLEAN,
                "endArrow", Kind.BOOLEAN, "dashArray", Kind.NUMBER_LIST));
        TYPE_SPECS.put("line", spec("strokeColor", Kind.STRING, "strokeWidth", Kind.NUMBER, "startArrow", Kind.BOOLEAN,
                "endArrow", Kind.BOOLEAN, "dashArray", Kind.NUMBER_LIST));
        TYPE_SPECS.put("ellipse", spec("strokeColor", Kind.STRING, "strokeWidth", Kind.NUMBER, "fillColor", Kind.STRING,
                "dashArray", Kind.NUMBER_LIST));
    }

    /**
     * 可下发的内嵌图片：PNG、JPEG 的 base64 data URI；分组 1 为格式
     */
    private static final Pattern IMAGE_DATA_URI = Pattern.compile("^data:image/(png|jpeg);base64,", Pattern.CASE_INSENSITIVE);
    /**
     * 单元格样式的键：「行号:列号」
     */
    private static final Pattern CELL_KEY = Pattern.compile("^(\\d+):(\\d+)$");
    /**
     * 底图 PDF 的 data URI 前缀
     */
    private static final String PDF_DATA_URI_PREFIX = "data:application/pdf;base64,";

    /**
     * 快照能否用公开快照表达：没有影响输出、公开快照又不带的元数据和底图原生文字编辑
     *
     * @param snapshot 填好数据的快照
     * @return 能表达时为 true；否则调用方报错，不下发公开快照
     */
    public static boolean isSupported(JSONObject snapshot) {
        // 1. 元数据：水印、起始页码、书签等公开快照不带，带了输出就不一致
        JSONObject metadata = snapshot.getJSONObject("metadata");
        for (String key : UNSUPPORTED_METADATA) {
            if (metadata != null && isPresent(metadata.get(key))) {
                return false;
            }
        }
        // 2. 底图原生文字的编辑、隐藏：公开底图是图片，表达不了
        JSONObject editState = snapshot.getJSONObject("editState");
        return editState == null || (!isPresent(editState.get("nativeTextSpansByPage"))
                && !isPresent(editState.get("suppressedSourceIds")));
    }

    /**
     * 只有底图、没有元素、元数据和资源的快照副本：调用方按公开输出生成底图页为图片的 PDF。
     * 只在 {@link #isSupported(JSONObject)} 时使用，去掉的元数据不影响底图页的输出
     *
     * @param snapshot 填好数据的快照，不会被修改
     * @return 快照副本；快照没有底图时为 null
     */
    public static JSONObject baseOnly(JSONObject snapshot) {
        if (snapshot.getJSONObject("sourceDocumentRef") == null) {
            return null;
        }
        JSONObject copy = JSON.parseObject(snapshot.toJSONString());
        copy.put("editState", new JSONObject().fluentPut("elementsByPage", new JSONObject())
                .fluentPut("elementOrderByPage", new JSONObject()));
        copy.put("metadata", new JSONObject());
        copy.remove("resourceBindings");
        return copy;
    }

    /**
     * 按白名单组装公开快照，不修改传入的快照
     *
     * @param snapshot 填好数据的快照
     * @param basePdf  {@link #baseOnly(JSONObject)} 按公开输出生成的 PDF；快照没有底图时为 null
     * @return 公开快照
     */
    public static JSONObject build(JSONObject snapshot, byte[] basePdf) {
        JSONObject doc = snapshot.getJSONObject("document");
        List<String> pageOrder = strings(doc != null ? doc.get("pageOrder") : null);
        JSONObject result = new JSONObject();
        putIfPresent(result, "schema", project(snapshot.get("schema"), Kind.STRING));
        putIfPresent(result, "schemaVersion", project(snapshot.get("schemaVersion"), Kind.SCALAR));
        // 快照编号、名称换成固定值，不带设计时的
        result.fluentPut("id", "pdf-share").fluentPut("rev", 1).fluentPut("name", "share");
        // 1. 底图：公开输出的 PDF，逐页对应 pageOrder
        boolean hasBase = basePdf != null && snapshot.getJSONObject("sourceDocumentRef") != null;
        if (hasBase) {
            result.put("sourceDocumentRef", new JSONObject().fluentPut("id", "src-share").fluentPut("mimeType", "application/pdf")
                    .fluentPut("dataUri", PDF_DATA_URI_PREFIX + Base64.getEncoder().encodeToString(basePdf))
                    .fluentPut("pageCount", pageOrder.size()));
        }
        // 2. 文档与页面：只留 pageOrder 里的页面；引用底图的页面改为引用公开底图的同序号页
        JSONObject document = pick(doc, DOCUMENT);
        document.put("pageOrder", new JSONArray(pageOrder));
        JSONObject pages = new JSONObject();
        JSONObject sourcePages = doc != null ? doc.getJSONObject("pages") : null;
        for (int i = 0; i < pageOrder.size(); i++) {
            Object page = sourcePages != null ? sourcePages.get(pageOrder.get(i)) : null;
            if (!(page instanceof Map)) {
                continue;
            }
            JSONObject picked = pick(page, PAGE);
            if (hasBase && ((Map<?, ?>) page).get("sourcePageNumber") != null) {
                picked.put("sourcePageNumber", i + 1);
            }
            pages.put(pageOrder.get(i), picked);
        }
        document.put("pages", pages);
        result.put("document", document);
        // 3. 元素与绘制顺序：按绘制顺序（没有时按元素表）逐个复制，跳过隐藏元素；记下图片引用的资源
        JSONObject editState = snapshot.getJSONObject("editState");
        JSONObject elementsByPage = editState != null ? editState.getJSONObject("elementsByPage") : null;
        JSONObject orderByPage = editState != null ? editState.getJSONObject("elementOrderByPage") : null;
        JSONObject resultElements = new JSONObject();
        JSONObject resultOrder = new JSONObject();
        Set<String> resourceIds = new LinkedHashSet<>();
        for (String pageId : pageOrder) {
            JSONObject elements = elementsByPage != null ? elementsByPage.getJSONObject(pageId) : null;
            JSONObject picked = new JSONObject();
            List<String> order = new ArrayList<>();
            Collection<String> ids = orderByPage != null && orderByPage.get(pageId) instanceof List
                    ? strings(orderByPage.get(pageId)) : elements != null ? elements.keySet() : Collections.<String>emptyList();
            for (String id : ids) {
                Object element = elements != null ? elements.get(id) : null;
                if (!(element instanceof Map) || Boolean.TRUE.equals(((Map<?, ?>) element).get("hidden"))) {
                    continue;
                }
                // 元素编号换成中性编号（同页按绘制顺序），不带设计时的编号
                String publicId = "e" + (picked.size() + 1);
                picked.put(publicId, element((Map<?, ?>) element, resourceIds).fluentPut("id", publicId));
                order.add(publicId);
            }
            resultElements.put(pageId, picked);
            resultOrder.put(pageId, order);
        }
        result.put("editState", new JSONObject().fluentPut("elementsByPage", resultElements)
                .fluentPut("elementOrderByPage", resultOrder));
        // 4. 资源：只留被图片引用、内嵌的 PNG、JPEG（字体等其他资源不带）
        JSONObject resources = new JSONObject();
        JSONObject sourceResources = snapshot.getJSONObject("resourceBindings");
        for (String id : resourceIds) {
            Object binding = sourceResources != null ? sourceResources.get(id) : null;
            if (!(binding instanceof Map) || !"image".equals(((Map<?, ?>) binding).get("type"))) {
                continue;
            }
            Object dataUri = ((Map<?, ?>) binding).get("dataUri");
            String format = imageFormat(dataUri);
            if (format != null) {
                resources.put(id, new JSONObject().fluentPut("id", id).fluentPut("type", "image")
                        .fluentPut("mimeType", "image/" + format).fluentPut("dataUri", dataUri));
            }
        }
        result.put("resourceBindings", resources);
        // 5. 元数据：一律不带
        result.put("metadata", new JSONObject());
        return result;
    }

    /**
     * 一个元素的绘制字段；不在浏览器生成范围内的类型只留类型、位置
     *
     * @param element     元素
     * @param resourceIds 图片引用的资源编号，引用到的追加进来
     * @return 公开的元素，不含编号
     */
    private static JSONObject element(Map<?, ?> element, Set<String> resourceIds) {
        // 1. 共有字段；不在范围内的类型只留类型、位置，由浏览器端的校验报错
        JSONObject result = pick(element, ELEMENT);
        String type = result.getString("type");
        Map<String, Object> typeSpec = type != null ? TYPE_SPECS.get(type) : null;
        if (typeSpec == null) {
            JSONObject minimal = new JSONObject();
            putIfPresent(minimal, "type", result.get("type"));
            putIfPresent(minimal, "transform", result.get("transform"));
            return minimal;
        }
        // 2. 各类型的绘制字段，及另行处理的字段
        result.putAll(pick(element, typeSpec));
        switch (type) {
            case "text":
                // 文本固定按字面输出（同服务端）：不带 inline-markdown，content 里的链接写法不会变成可点击的链接标注
                result.put("textFormat", "plain");
                break;
            case "image":
                // 图片地址、资源引用：只留内嵌的 PNG、JPEG；资源是否同样格式在组装资源时再判断
                if (imageFormat(element.get("src")) != null) {
                    result.put("src", element.get("src"));
                }
                Object resourceId = element.get("resourceId");
                if (resourceId instanceof String && !((String) resourceId).isEmpty()) {
                    result.put("resourceId", resourceId);
                    resourceIds.add((String) resourceId);
                }
                break;
            case "table":
                // 列的字段名换成中性编号：数据已填进 rows（按列顺序），不再需要字段名
                JSONArray columns = new JSONArray();
                Object sourceColumns = element.get("columns");
                if (sourceColumns instanceof List) {
                    List<?> list = (List<?>) sourceColumns;
                    for (int i = 0; i < list.size(); i++) {
                        Object column = list.get(i);
                        JSONObject picked = column instanceof Map ? pick(column, COLUMN) : new JSONObject();
                        columns.add(picked.fluentPut("id", "c" + i).fluentPut("field", "c" + i));
                    }
                }
                result.put("columns", columns);
                putIfPresent(result, "rows", rows(element.get("rows"), columns.size()));
                putIfPresent(result, "cellStyles", cellStyles(element.get("cellStyles"), columns.size()));
                break;
            default:
                break;
        }
        return result;
    }

    /**
     * 表格数据行：每行只留可见列数以内的单元格，单元格只留字符串、数值、布尔，其他为空串；不是数组的行为空行（同服务端输出）
     *
     * @param value       数据行
     * @param columnCount 可见列数
     * @return 公开的数据行；不是数组时为 null（不带）
     */
    private static JSONArray rows(Object value, int columnCount) {
        if (!(value instanceof List)) {
            return null;
        }
        JSONArray rows = new JSONArray();
        for (Object row : (List<?>) value) {
            JSONArray cells = new JSONArray();
            if (row instanceof List) {
                List<?> sourceCells = (List<?>) row;
                for (int c = 0; c < Math.min(sourceCells.size(), columnCount); c++) {
                    Object cell = sourceCells.get(c);
                    cells.add(isScalar(cell) ? cell : "");
                }
            }
            rows.add(cells);
        }
        return rows;
    }

    /**
     * 单元格样式：只留「行号:列号」且在可见列内的，样式按白名单复制；行号、列号超出 int 范围的跳过
     *
     * @param value       单元格样式，键为「行号:列号」
     * @param columnCount 可见列数
     * @return 公开的单元格样式；不是对象时为 null（不带）
     */
    private static JSONObject cellStyles(Object value, int columnCount) {
        if (!(value instanceof Map)) {
            return null;
        }
        JSONObject result = new JSONObject();
        ((Map<?, ?>) value).forEach((key, style) -> {
            Matcher matcher = key instanceof String ? CELL_KEY.matcher((String) key) : null;
            if (matcher == null || !matcher.matches() || !(style instanceof Map)) {
                return;
            }
            Integer row = parseIndex(matcher.group(1));
            Integer col = parseIndex(matcher.group(2));
            if (row != null && col != null && col < columnCount) {
                result.put((String) key, pick(style, STYLE));
            }
        });
        return result;
    }

    /**
     * 单元格样式键里的行号、列号（只含数字）
     *
     * @param digits 数字串
     * @return 行号或列号；超出 int 范围时为 null
     */
    private static Integer parseIndex(String digits) {
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 按 spec 复制对象：只复制已定义的键，且值与定义的类型相符
     *
     * @param source 源对象；不是对象时返回空对象
     * @param spec   字段定义，见 {@link #spec(Object...)}
     * @return 复制结果
     */
    private static JSONObject pick(Object source, Map<String, Object> spec) {
        JSONObject result = new JSONObject();
        if (!(source instanceof Map)) {
            return result;
        }
        Map<?, ?> map = (Map<?, ?>) source;
        spec.forEach((key, kind) -> putIfPresent(result, key, project(map.get(key), kind)));
        return result;
    }

    /**
     * 按类型复制一个值
     *
     * @param value 值
     * @param kind  类型：{@link Kind}、{@link ListOf}，或嵌套对象的 spec
     * @return 复制结果；类型不符时为 null（不复制）
     */
    private static Object project(Object value, Object kind) {
        // 1. 简单类型
        if (kind instanceof Kind) {
            switch ((Kind) kind) {
                case STRING:
                    return value instanceof String ? value : null;
                case NUMBER:
                    return value instanceof Number ? value : null;
                case BOOLEAN:
                    return value instanceof Boolean ? value : null;
                case SCALAR:
                    return isScalar(value) ? value : null;
                case NUMBER_LIST:
                    return listOf(value, Number.class);
                case STRING_LIST:
                    return listOf(value, String.class);
                default:
                    return null;
            }
        }
        // 2. 对象数组：逐项按 spec 复制，不是对象的项不带
        if (kind instanceof ListOf) {
            if (!(value instanceof List)) {
                return null;
            }
            JSONArray result = new JSONArray();
            for (Object item : (List<?>) value) {
                if (item instanceof Map) {
                    result.add(pick(item, ((ListOf) kind).spec));
                }
            }
            return result;
        }
        // 3. 嵌套对象
        if (kind instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> spec = (Map<String, Object>) kind;
            return value instanceof Map ? pick(value, spec) : null;
        }
        return null;
    }

    /**
     * 每项都是指定类型的数组
     *
     * @param value    值
     * @param itemType 每项的类型
     * @return 数组副本；不是数组或有一项类型不符时为 null（整个不复制）
     */
    private static JSONArray listOf(Object value, Class<?> itemType) {
        if (!(value instanceof List)) {
            return null;
        }
        List<?> items = (List<?>) value;
        if (!items.stream().allMatch(itemType::isInstance)) {
            return null;
        }
        return new JSONArray(items);
    }

    /**
     * 数组中的字符串项（页面顺序、绘制顺序）
     *
     * @param value 值；不是数组时返回空列表
     * @return 字符串项，其他项跳过
     */
    private static List<String> strings(Object value) {
        List<String> result = new ArrayList<>();
        if (value instanceof List) {
            for (Object item : (List<?>) value) {
                if (item instanceof String) {
                    result.add((String) item);
                }
            }
        }
        return result;
    }

    /**
     * 可下发的内嵌图片的格式
     *
     * @param dataUri 图片地址
     * @return png 或 jpeg；不是 PNG、JPEG 的 base64 data URI 时为 null
     */
    private static String imageFormat(Object dataUri) {
        if (!(dataUri instanceof String)) {
            return null;
        }
        Matcher matcher = IMAGE_DATA_URI.matcher((String) dataUri);
        return matcher.find() ? matcher.group(1).toLowerCase(Locale.ROOT) : null;
    }

    /**
     * 是否为字符串、数值、布尔之一
     */
    private static boolean isScalar(Object value) {
        return value instanceof String || value instanceof Number || value instanceof Boolean;
    }

    /**
     * 值不为 null 时放入
     */
    private static void putIfPresent(JSONObject target, String key, Object value) {
        if (value != null) {
            target.put(key, value);
        }
    }

    /**
     * 按键值对组装 spec（保持顺序）
     *
     * @param keyKinds 依次为字段名、类型（{@link Kind}、{@link ListOf} 或嵌套的 spec）
     * @return 只读的 spec
     */
    private static Map<String, Object> spec(Object... keyKinds) {
        Map<String, Object> spec = new LinkedHashMap<>();
        for (int i = 0; i < keyKinds.length; i += 2) {
            spec.put((String) keyKinds[i], keyKinds[i + 1]);
        }
        return Collections.unmodifiableMap(spec);
    }

    /**
     * 值是否算设置了：同前端 createAjPdfValidator 对元数据的判断（null、false、空串、空对象、空数组为没有设置）
     */
    private static boolean isPresent(Object value) {
        if (value == null || Boolean.FALSE.equals(value) || "".equals(value)) {
            return false;
        }
        if (value instanceof Map) {
            return !((Map<?, ?>) value).isEmpty();
        }
        if (value instanceof Collection) {
            return !((Collection<?>) value).isEmpty();
        }
        return true;
    }

}
