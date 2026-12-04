package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelSheetConstants.*;

/**
 * Excel 报表预览（含匿名分享）返回给 Luckysheet 之前的换行显示修正，只改返回给查看器的工作簿，不改保存的模板与导出（上游 ICC9BM、ICCAAJ）
 *
 * Luckysheet 只在富文本（ct.t 为 inlineStr）里把 \r\n、\n、\r 当作换行，普通文本里的换行不分行；加载时也不按内容重算行高（rowlen），
 * 多行内容只显示第一行左右。这里：
 * 1. 文字带换行、没有公式、换行方式 tb 未设置或为 2（自动换行）的普通单元格，转成只有一段的富文本：段文字为原文（换行统一为 \r\n），
 *    段字体取单元格的 ff、fc、fs、bl、it、cl、un，字号缺省时取普通单元格的默认字号 10，与转换前显示的字体一致；
 *    v、m 原样保留，格式 ct.fa 改为文本（@），否则 Luckysheet 加载时按值重识别格式、丢掉富文本
 * 2. 带换行的单元格（含原来就是富文本的）按行数撑高所在行：config.rowlen 取原行高与所需行高的较大值；纵向合并的单元格（只转富文本）、隐藏的行不撑高
 * 3. 插入的图片、图表的位置是像素：在撑高的行下方的，按该行增加的高度下移，不遮住撑高的行；固定位置（isFixedPos）的图片不动
 * tb 明确为 0（截断）、1（溢出）的普通单元格保持单行，同 xlsx 里不开自动换行；
 * 合并区里被覆盖的单元格（mc 只有起始格的 r、c，且不是本格）不处理：其 v、m 可能是合并前留下的文字，不显示，不转富文本、不撑高行、不移动图片
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AjExcelPreviewUtil {

    /**
     * Luckysheet 普通单元格的默认字号（磅）
     */
    static final int DEFAULT_FONT_SIZE = 10;
    /**
     * Luckysheet 富文本段没有字号时的字号（磅），见 luckysheet getCellTextInfo
     */
    static final int INLINE_DEFAULT_FONT_SIZE = 11;
    /**
     * 工作表没有 defaultRowHeight 时 Luckysheet 的默认行高（像素）
     */
    static final int DEFAULT_ROW_HEIGHT = 19;
    /**
     * 富文本段里复制的字体键：字体、颜色、字号、粗体、斜体、删除线、下划线
     */
    private static final String[] FONT_KEYS = {"ff", "fc", "fs", "bl", "it", "cl", "un"};

    /**
     * 把单元格里的换行改成 Luckysheet 能显示的富文本，并撑高所在行，规则见类注释
     *
     * @param sheets 展开、重算之后的工作表数组，就地修改
     */
    public static void applyLineBreaks(List<JSONObject> sheets) {
        if (sheets == null) {
            return;
        }
        for (JSONObject sheet : sheets) {
            if (sheet != null && sheet.get(KEY_CELL_DATA) instanceof List) {
                applyLineBreaks(sheet);
            }
        }
    }

    /**
     * 处理单个工作表：换行单元格转富文本，按行数撑高所在行，再让图片、图表随之下移
     *
     * @param sheet 工作表，就地修改
     */
    private static void applyLineBreaks(JSONObject sheet) {
        // 1. 逐个单元格：转成富文本，记下所在行需要的行高
        TreeMap<Integer, Integer> neededHeights = new TreeMap<>();
        for (Object item : (List<?>) sheet.get(KEY_CELL_DATA)) {
            JSONObject cell = item instanceof JSONObject ? (JSONObject) item : null;
            JSONObject v = cell != null && cell.get(KEY_VALUE) instanceof JSONObject ? cell.getJSONObject(KEY_VALUE) : null;
            Integer r = cell == null ? null : cell.getInteger(KEY_ROW);
            if (v == null || r == null) {
                continue;
            }
            // 合并区里被覆盖的单元格：先于 countLines 跳过，不把隐藏的旧文字转成富文本
            if (isMergeCovered(v, r, cell.getInteger(KEY_COLUMN))) {
                continue;
            }
            int[] lines = countLines(v);
            if (lines == null || isVerticalMerge(v)) {
                continue;
            }
            neededHeights.merge(r, lineHeight(lines[1]) * lines[0] + 4, Math::max);
        }
        if (neededHeights.isEmpty()) {
            return;
        }
        // 2. 撑高行：取原行高与所需行高的较大值，隐藏的行不处理；记下各行增加的高度、撑高前的下边缘
        JSONObject config = sheet.get(KEY_CONFIG) instanceof JSONObject ? sheet.getJSONObject(KEY_CONFIG) : null;
        if (config == null) {
            config = new JSONObject();
            sheet.put(KEY_CONFIG, config);
        }
        JSONObject rowHidden = config.get(KEY_ROW_HIDDEN) instanceof JSONObject ? config.getJSONObject(KEY_ROW_HIDDEN) : null;
        JSONObject rowLen = config.get("rowlen") instanceof JSONObject ? config.getJSONObject("rowlen") : null;
        if (rowLen == null) {
            rowLen = new JSONObject();
            config.put("rowlen", rowLen);
        }
        int defaultRowHeight = sheet.getInteger("defaultRowHeight") != null ? sheet.getInteger("defaultRowHeight") : DEFAULT_ROW_HEIGHT;
        TreeMap<Double, Integer> grows = new TreeMap<>(); // 撑高前该行的下边缘（像素）-> 增加的高度
        double bottom = 0;
        int row = 0;
        for (Map.Entry<Integer, Integer> entry : neededHeights.entrySet()) {
            String key = String.valueOf(entry.getKey());
            if (rowHidden != null && rowHidden.containsKey(key)) {
                continue;
            }
            // Luckysheet 每行另占 1 像素网格线，隐藏的行不占位
            for (; row <= entry.getKey(); row++) {
                bottom += rowHidden != null && rowHidden.containsKey(String.valueOf(row)) ? 0 : rowHeight(rowLen, row, defaultRowHeight) + 1;
            }
            int height = rowHeight(rowLen, entry.getKey(), defaultRowHeight);
            if (entry.getValue() > height) {
                rowLen.put(key, entry.getValue());
                grows.put(bottom, entry.getValue() - height);
            }
        }
        // 3. 图片、图表随行下移
        if (!grows.isEmpty()) {
            shiftFloating(sheet, grows);
        }
    }

    /**
     * 取某一行的行高：config.rowlen 里没有（或为负数）时用工作表的默认行高
     */
    private static int rowHeight(JSONObject rowLen, int row, int defaultRowHeight) {
        Object value = rowLen.get(String.valueOf(row));
        return value instanceof Number && ((Number) value).intValue() >= 0 ? ((Number) value).intValue() : defaultRowHeight;
    }

    /**
     * 图表（chart[].top）、图片（images.*.default.top）的上边缘在撑高的行下方（不小于撑高前该行的下边缘）时，下移该行增加的高度
     */
    private static void shiftFloating(JSONObject sheet, TreeMap<Double, Integer> grows) {
        if (sheet.get("chart") instanceof List) {
            for (Object chart : (List<?>) sheet.get("chart")) {
                if (chart instanceof JSONObject) {
                    shiftTop((JSONObject) chart, grows);
                }
            }
        }
        if (sheet.get(KEY_IMAGES) instanceof JSONObject) {
            for (Object image : sheet.getJSONObject(KEY_IMAGES).values()) {
                JSONObject imageObj = image instanceof JSONObject ? (JSONObject) image : null;
                if (imageObj != null && !imageObj.getBooleanValue("isFixedPos") && imageObj.get("default") instanceof JSONObject) {
                    shiftTop(imageObj.getJSONObject("default"), grows);
                }
            }
        }
    }

    /**
     * 累加上边缘以上（含）所有撑高行增加的高度，整体下移 box.top
     *
     * @param box   图表或图片的位置对象
     * @param grows 撑高前该行的下边缘（像素）-> 增加的高度
     */
    private static void shiftTop(JSONObject box, TreeMap<Double, Integer> grows) {
        if (!(box.get("top") instanceof Number)) {
            return;
        }
        double top = ((Number) box.get("top")).doubleValue();
        int delta = 0;
        for (int grow : grows.headMap(top, true).values()) {
            delta += grow;
        }
        if (delta > 0) {
            box.put("top", top + delta);
        }
    }

    /**
     * 统计单元格的行数；普通文本带换行时就地转成富文本
     *
     * @return {行数, 最大字号}；不需要处理（单行、有公式、tb 为 0 或 1 的普通文本等）时返回 null
     */
    private static int[] countLines(JSONObject v) {
        // 1. 原来就是富文本：按各段的换行数统计
        JSONObject ct = v.get(KEY_CELL_TYPE) instanceof JSONObject ? v.getJSONObject(KEY_CELL_TYPE) : null;
        JSONArray runs = ct != null && "inlineStr".equals(ct.getString("t")) && ct.get(KEY_INLINE_STRINGS) instanceof JSONArray
                ? ct.getJSONArray(KEY_INLINE_STRINGS) : null;
        if (runs != null && !runs.isEmpty()) {
            int lines = 1;
            int fontSize = 0;
            for (Object run : runs) {
                JSONObject runObj = run instanceof JSONObject ? (JSONObject) run : null;
                if (runObj == null) {
                    continue;
                }
                lines += lineBreaks(runObj.getString(KEY_VALUE));
                Integer fs = runObj.getInteger("fs");
                fontSize = Math.max(fontSize, fs != null ? fs : INLINE_DEFAULT_FONT_SIZE);
            }
            return lines > 1 ? new int[]{lines, fontSize} : null;
        }
        // 2. 普通文本：有公式、tb 为 0 或 1 时不处理
        if (StrUtil.isNotEmpty(v.getString(KEY_FORMULA))) {
            return null;
        }
        String tb = v.getString("tb");
        if (tb != null && !"2".equals(tb)) {
            return null;
        }
        Object display = v.get(KEY_DISPLAY) instanceof String ? v.get(KEY_DISPLAY) : v.get(KEY_VALUE);
        String text = display instanceof String ? (String) display : null;
        int breaks = lineBreaks(text);
        if (breaks == 0) {
            return null;
        }
        // 3. 转成一段富文本，段字体同单元格
        JSONObject run = new JSONObject();
        for (String key : FONT_KEYS) {
            if (v.get(key) != null) {
                run.put(key, v.get(key));
            }
        }
        if (run.get("fs") == null) {
            run.put("fs", DEFAULT_FONT_SIZE);
        }
        run.put(KEY_VALUE, text.replace("\r\n", "\n").replace('\r', '\n').replace("\n", "\r\n"));
        if (ct == null) {
            ct = new JSONObject();
            v.put(KEY_CELL_TYPE, ct);
        }
        // 格式取文本（@）：Luckysheet 加载时，带 v、格式不是文本的单元格按值重新识别格式，富文本段被丢掉
        ct.put("fa", "@");
        ct.put("t", "inlineStr");
        JSONArray inline = new JSONArray();
        inline.add(run);
        ct.put(KEY_INLINE_STRINGS, inline);
        Integer fs = run.getInteger("fs");
        return new int[]{breaks + 1, fs != null ? fs : DEFAULT_FONT_SIZE};
    }

    /**
     * 文本里的换行数：\r\n、\n、\r 各算一个
     */
    static int lineBreaks(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\n' || (ch == '\r' && (i + 1 >= text.length() || text.charAt(i + 1) != '\n'))) {
                count++;
            }
        }
        return count;
    }

    /**
     * 一行文字占的像素：字号（磅）换算成像素，加上 Luckysheet 每行的上下间距
     */
    static int lineHeight(int fontSize) {
        return Math.round(fontSize * 4f / 3f) + 4;
    }

    /**
     * 是否纵向合并的起始格（rs 大于 1）：行高分摊到多行，不按单行撑高
     */
    private static boolean isVerticalMerge(JSONObject v) {
        JSONObject mc = v.get(KEY_MERGE_CELL) instanceof JSONObject ? v.getJSONObject(KEY_MERGE_CELL) : null;
        Integer rs = mc == null ? null : mc.getInteger(KEY_ROW_SPAN);
        return rs != null && rs > 1;
    }

    /**
     * 是否合并区里被覆盖的单元格：mc 指向的起始格（r、c）不是本格
     */
    private static boolean isMergeCovered(JSONObject v, int row, Integer column) {
        JSONObject mc = v.get(KEY_MERGE_CELL) instanceof JSONObject ? v.getJSONObject(KEY_MERGE_CELL) : null;
        if (mc == null) {
            return false;
        }
        Integer mergeRow = mc.getInteger(KEY_ROW);
        Integer mergeColumn = mc.getInteger(KEY_COLUMN);
        return (mergeRow != null && mergeRow != row) || (mergeColumn != null && column != null && !mergeColumn.equals(column));
    }

}
