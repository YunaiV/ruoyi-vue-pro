package cn.iocoder.yudao.module.report.framework.ajreport.core.pdf;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 把数据集数据填进 PDF 套打快照（yudao-univer 的 IPdfUnitData），得到预览快照；导出 PDF 画的也是同一份结果
 *
 * 绑定合同同 yudao-univer pdfs 的 resolveTemplateString、resolveDynamicTableRawRows（pdf-exporter.ts，提交 4b140af）：
 * 1. 路径：「数据集编码」为该数据集的全部行（表格用），「数据集编码.字段」为第一行的字段值；字段名先按完整的名字（列名可以带点号），
 *    再按 a.b 逐层取对象属性。数据集编码不能带点号
 * 2. 文本、二维码、条码：绑定键为 fieldKey 或 bindingField（有 fieldKey 时用它，同 yudao-univer）。绑定到有值的标量时，
 *    content 为空或含占位符则替换其中的占位符，否则 content 换成绑定的值；没有绑定值时替换 content 里的占位符
 * 3. 占位符：${路径}、#{路径}、{路径}（单花括号只认字母、_ 开头的路径，且前后不是花括号）；{{page}}、{{totalPages}} 不在这里替换，
 *    导出时按物理页替换（见 {@link AjPdfWriter}）
 * 4. 列表的每一项、富文本片段只替换占位符；表格的 bindingField 绑定到数据集时，按 columns 的 field 取每行的值写进 rows；
 *    图片的 bindingField 绑定到非空文字时写进 src，并去掉 resourceId（绑定的图片优先于设计时的图片资源）；勾选框的绑定值为 true、"true"、"1" 时勾选；单选组、下拉写进 value
 *
 * 与 yudao-univer 的差异（同 {@link cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordSnapshotFiller}）：
 * 1. 占位符引用的数据集没有取数（不在报表登记的数据集里）时原样保留；取了数但没有值时，${}、#{} 写空文字，{} 原样保留（同 yudao-univer）
 * 2. 值的文字：数值按原精度（BigDecimal 不用科学计数法），对象、数组写成 JSON（yudao-univer 为 JavaScript 的 String()）
 * 3. 生成结果去掉 metadata 的 sampleData、datasets（设计期的示例数据、字段结构）：查看器没有数据时会用示例数据回填，预览须与导出一致
 * 4. 取数、填数前先 {@link #project(JSONObject)}：只处理实际输出的页面、元素
 *
 * @author 芋道源码
 */
public final class AjPdfSnapshotFiller {

    /**
     * ${路径}、#{路径}，同 yudao-univer：花括号里不含右花括号的任意文字
     */
    private static final Pattern DOLLAR_TOKEN = Pattern.compile("[$#]\\{([^}]+)}");
    /**
     * {路径}，同 yudao-univer：前面不是 { $ #，后面不是 }，路径由字母、_ 开头
     */
    private static final Pattern BRACE_TOKEN = Pattern.compile("(?<![{$#])\\{\\s*([a-zA-Z_][\\w.]*)\\s*}(?!})");

    /**
     * 路径引用的数据集没有取数
     */
    private static final Object MISSING = new Object();

    private final Map<String, List<JSONObject>> data;

    private AjPdfSnapshotFiller(Map<String, List<JSONObject>> data) {
        this.data = data;
    }

    /**
     * 只保留实际输出的页面、元素（原地修改），取数、填数、生成 PDF 都只看投影后的快照：隐藏、不在绘制顺序里的元素不取数、不随预览返回
     *
     * 1. 页面：document.pageOrder 里的页面；pages、各页元素、原生文字（nativeTextSpansByPage）去掉不在顺序里的页面
     * 2. 元素：各页按 elementOrderByPage（没有时按 elementsByPage 的顺序），去掉隐藏的、不在顺序里的；顺序改写为保留的元素
     * 3. 资源（resourceBindings）：去掉保留的元素没有引用（resourceId）的图片、PDF 资源；字体资源由样式引用，保留
     *
     * @param snapshot PDF 快照
     */
    public static void project(JSONObject snapshot) {
        // 1. 页面顺序
        JSONObject doc = snapshot.getJSONObject("document");
        JSONArray pageOrder = doc != null ? doc.getJSONArray("pageOrder") : null;
        Set<String> pageIds = new LinkedHashSet<>();
        for (int i = 0; pageOrder != null && i < pageOrder.size(); i++) {
            if (pageOrder.get(i) instanceof String) {
                pageIds.add(pageOrder.getString(i));
            }
        }
        if (doc != null && doc.get("pages") instanceof Map) {
            doc.getJSONObject("pages").keySet().retainAll(pageIds);
        }
        // 2. 各页的元素：按绘制顺序，去掉隐藏的
        JSONObject editState = snapshot.getJSONObject("editState");
        Set<String> resourceIds = new HashSet<>();
        if (editState != null) {
            JSONObject elementsByPage = editState.getJSONObject("elementsByPage");
            JSONObject orderByPage = editState.getJSONObject("elementOrderByPage");
            JSONObject projectedElements = new JSONObject();
            JSONObject projectedOrder = new JSONObject();
            for (String pageId : pageIds) {
                JSONObject elements = elementsByPage != null ? elementsByPage.getJSONObject(pageId) : null;
                if (elements == null) {
                    continue;
                }
                JSONArray order = orderByPage != null ? orderByPage.getJSONArray(pageId) : null;
                Collection<?> ids = order != null ? order : new ArrayList<>(elements.keySet());
                JSONObject kept = new JSONObject();
                for (Object id : ids) {
                    if (!(id instanceof String) || kept.containsKey(id) || !(elements.get(id) instanceof Map)) {
                        continue;
                    }
                    JSONObject element = elements.getJSONObject((String) id);
                    if (element.getBooleanValue("hidden")) {
                        continue;
                    }
                    kept.put((String) id, element);
                    if (StrUtil.isNotEmpty(element.getString("resourceId"))) {
                        resourceIds.add(element.getString("resourceId"));
                    }
                }
                projectedElements.put(pageId, kept);
                projectedOrder.put(pageId, new JSONArray(new ArrayList<>(kept.keySet())));
            }
            editState.put("elementsByPage", projectedElements);
            editState.put("elementOrderByPage", projectedOrder);
            retainPages(editState.getJSONObject("nativeTextSpansByPage"), pageIds);
        }
        JSONObject metadata = snapshot.getJSONObject("metadata");
        if (metadata != null) {
            retainPages(metadata.getJSONObject("nativeTextSpansByPage"), pageIds);
        }
        // 3. 资源：只留保留的元素引用的，字体除外
        JSONObject bindings = snapshot.getJSONObject("resourceBindings");
        if (bindings != null) {
            bindings.entrySet().removeIf(entry -> !resourceIds.contains(entry.getKey())
                    && !(entry.getValue() instanceof Map && "font".equals(((Map<?, ?>) entry.getValue()).get("type"))));
        }
    }

    private static void retainPages(JSONObject byPage, Set<String> pageIds) {
        if (byPage != null) {
            byPage.keySet().retainAll(pageIds);
        }
    }

    /**
     * 收集快照里引用的数据集编码：各元素的 fieldKey、bindingField，文本、列表、富文本片段、二维码、条码里占位符路径的第一段
     *
     * 调用方先 {@link #project(JSONObject)}，只收集实际输出的元素
     *
     * @param snapshot PDF 快照
     * @return 数据集编码，按出现顺序
     */
    public static Set<String> collectSetCodes(JSONObject snapshot) {
        Set<String> setCodes = new LinkedHashSet<>();
        for (JSONObject element : elements(snapshot)) {
            addSetCode(setCodes, element.getString("fieldKey"));
            addSetCode(setCodes, element.getString("bindingField"));
            for (String text : templateTexts(element)) {
                Matcher matcher = DOLLAR_TOKEN.matcher(text);
                while (matcher.find()) {
                    addSetCode(setCodes, matcher.group(1));
                }
                matcher = BRACE_TOKEN.matcher(text);
                while (matcher.find()) {
                    addSetCode(setCodes, matcher.group(1));
                }
            }
        }
        return setCodes;
    }

    private static void addSetCode(Set<String> setCodes, String path) {
        if (StrUtil.isBlank(path)) {
            return;
        }
        String setCode = StrUtil.subBefore(path.trim(), '.', false);
        if (StrUtil.isNotEmpty(setCode)) {
            setCodes.add(setCode);
        }
    }

    /**
     * 元素里可写占位符的文字：文本的 content、富文本片段，列表的每一项，二维码、条码的 content
     */
    private static List<String> templateTexts(JSONObject element) {
        List<String> texts = new ArrayList<>();
        String type = element.getString("type");
        if ("text".equals(type) || "qrcode".equals(type) || "barcode".equals(type)) {
            addText(texts, element.getString("content"));
        }
        JSONArray spans = element.getJSONArray("richSpans");
        if ("text".equals(type) && spans != null) {
            for (int i = 0; i < spans.size(); i++) {
                JSONObject span = spans.getJSONObject(i);
                addText(texts, span != null ? span.getString("text") : null);
            }
        }
        JSONArray items = element.getJSONArray("items");
        if ("list".equals(type) && items != null) {
            for (int i = 0; i < items.size(); i++) {
                addText(texts, items.getString(i));
            }
        }
        return texts;
    }

    private static void addText(List<String> texts, String text) {
        if (text != null) {
            texts.add(text);
        }
    }

    /**
     * 把数据填进快照（原地修改）
     *
     * @param snapshot PDF 快照
     * @param data     数据：数据集编码 -> 数据行；只放取过数的数据集
     */
    public static void fill(JSONObject snapshot, Map<String, List<JSONObject>> data) {
        AjPdfSnapshotFiller filler = new AjPdfSnapshotFiller(data);
        for (JSONObject element : elements(snapshot)) {
            filler.fillElement(element);
        }
        // 去掉设计期的示例数据、字段结构，见类注释的差异 3
        JSONObject metadata = snapshot.getJSONObject("metadata");
        if (metadata != null) {
            metadata.remove("sampleData");
            metadata.remove("datasets");
        }
    }

    private void fillElement(JSONObject element) {
        String type = element.getString("type");
        String bindingField = element.getString("bindingField");
        String key = StrUtil.isNotEmpty(element.getString("fieldKey")) ? element.getString("fieldKey") : bindingField;
        if ("text".equals(type) || "qrcode".equals(type) || "barcode".equals(type)) {
            // 二维码、条码同 yudao-univer 只认 bindingField
            String bindKey = "text".equals(type) ? key : bindingField;
            if (element.get("content") != null || bindKey != null) {
                element.put("content", resolveTemplate(StrUtil.nullToEmpty(element.getString("content")), bindKey));
            }
            JSONArray spans = element.getJSONArray("richSpans");
            if ("text".equals(type) && spans != null) {
                for (int i = 0; i < spans.size(); i++) {
                    JSONObject span = spans.getJSONObject(i);
                    if (span != null && span.getString("text") != null) {
                        span.put("text", replacePlaceholders(span.getString("text"), false));
                    }
                }
            }
        } else if ("list".equals(type)) {
            JSONArray items = element.getJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.size(); i++) {
                    if (items.get(i) != null) {
                        items.set(i, replacePlaceholders(items.getString(i), false));
                    }
                }
            }
        } else if ("table".equals(type)) {
            fillTable(element, bindingField);
        } else if ("image".equals(type)) {
            // 绑定到图片地址时去掉设计时的图片资源：导出、浏览器都优先用 resourceId，不去掉会画成设计时的旧图
            Object bound = resolve(bindingField);
            if (bound instanceof String && !((String) bound).isEmpty()) {
                element.put("src", bound);
                element.remove("resourceId");
            }
        } else if ("checkbox".equals(type)) {
            Object bound = resolve(key);
            if (bound != MISSING && bound != null) {
                element.put("checked", Boolean.TRUE.equals(bound) || "true".equals(bound) || "1".equals(bound));
            }
        } else if ("radioGroup".equals(type) || "select".equals(type)) {
            Object bound = resolve(key);
            if (bound != MISSING && bound != null) {
                element.put("value", format(bound));
            }
        }
    }

    /**
     * 表格：bindingField 绑定到数据行时，按列的 field 取值写进 rows（没有绑定数据时保留模板里的静态行）
     */
    private void fillTable(JSONObject element, String bindingField) {
        Object bound = resolve(bindingField);
        if (!(bound instanceof List)) {
            return;
        }
        JSONArray columns = element.getJSONArray("columns");
        JSONArray rows = new JSONArray();
        for (Object row : (List<?>) bound) {
            JSONArray cells = new JSONArray();
            if (row instanceof List) {
                ((List<?>) row).forEach(cell -> cells.add(format(cell)));
            } else if (row instanceof Map) {
                for (int c = 0; columns != null && c < columns.size(); c++) {
                    JSONObject column = columns.getJSONObject(c);
                    String field = column != null ? column.getString("field") : null;
                    cells.add(field == null ? "" : format(((Map<?, ?>) row).get(field)));
                }
            } else {
                cells.add(format(row));
            }
            rows.add(cells);
        }
        element.put("rows", rows);
    }

    /**
     * 同 yudao-univer 的 resolveTemplateString（不含页码），见类注释的 2、3
     */
    String resolveTemplate(String raw, String bindKey) {
        if (bindKey != null) {
            Object bound = resolve(bindKey);
            if (bound != MISSING && bound != null && !(bound instanceof Map) && !(bound instanceof Collection)) {
                if (raw.isEmpty()) {
                    return format(bound);
                }
                return hasPlaceholder(raw) ? replacePlaceholders(raw, true) : format(bound);
            }
        }
        return replacePlaceholders(raw, false);
    }

    private static boolean hasPlaceholder(String text) {
        return text.contains("${") || text.contains("#{") || text.contains("{");
    }

    /**
     * 替换占位符
     *
     * @param preserveMissingDollar 有绑定值时为 true：${}、#{} 取不到值也原样保留（同 yudao-univer）
     */
    private String replacePlaceholders(String input, boolean preserveMissingDollar) {
        // 1. ${路径}、#{路径}：数据集没有取数时原样保留，取了数但没有值时写空文字
        StringBuffer sb = new StringBuffer();
        Matcher matcher = DOLLAR_TOKEN.matcher(input);
        while (matcher.find()) {
            Object value = resolve(matcher.group(1).trim());
            String replacement = value == MISSING || (value == null && preserveMissingDollar) ? matcher.group()
                    : format(value);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        // 2. {路径}：有值时才替换
        String result = sb.toString();
        sb = new StringBuffer();
        matcher = BRACE_TOKEN.matcher(result);
        while (matcher.find()) {
            Object value = resolve(matcher.group(1).trim());
            String replacement = value == MISSING || value == null ? matcher.group() : format(value);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    /**
     * 按路径取值，见类注释的 1
     *
     * @return 值；数据集没有取数时返回 {@link #MISSING}，取了数但没有值时返回 null
     */
    Object resolve(String path) {
        if (StrUtil.isBlank(path)) {
            return MISSING;
        }
        path = path.trim();
        // 1. 数据集本身：全部行
        if (data.containsKey(path)) {
            return data.get(path);
        }
        // 2. 数据集编码.字段：第一行的字段值
        int dot = path.indexOf('.');
        if (dot <= 0 || !data.containsKey(path.substring(0, dot))) {
            return MISSING;
        }
        List<JSONObject> rows = data.get(path.substring(0, dot));
        JSONObject row = rows == null ? null : rows.stream().filter(Objects::nonNull).findFirst().orElse(null);
        if (row == null) {
            return null;
        }
        String field = path.substring(dot + 1);
        if (row.containsKey(field)) {
            return row.get(field);
        }
        Object current = row;
        for (String part : field.split("\\.")) {
            if (!(current instanceof Map)) {
                return null;
            }
            current = ((Map<?, ?>) current).get(part);
        }
        return current;
    }

    /**
     * 值的文字，同 AjWordSnapshotFiller#format：数值按原精度（BigDecimal 不用科学计数法），对象、数组写成 JSON
     */
    static String format(Object value) {
        if (value == null || value == MISSING) {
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
     * 快照里的全部元素：editState.elementsByPage 各页的元素（不论是否隐藏、是否在绘制顺序里）
     */
    static List<JSONObject> elements(JSONObject snapshot) {
        List<JSONObject> elements = new ArrayList<>();
        JSONObject editState = snapshot.getJSONObject("editState");
        JSONObject elementsByPage = editState != null ? editState.getJSONObject("elementsByPage") : null;
        if (elementsByPage == null) {
            return elements;
        }
        for (String pageId : elementsByPage.keySet()) {
            JSONObject pageElements = elementsByPage.getJSONObject(pageId);
            if (pageElements == null) {
                continue;
            }
            for (String elementId : pageElements.keySet()) {
                if (pageElements.get(elementId) instanceof Map) {
                    elements.add(pageElements.getJSONObject(elementId));
                }
            }
        }
        return elements;
    }

}
