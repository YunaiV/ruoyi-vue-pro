package cn.iocoder.yudao.module.ai.service.knowledge.index.splitter;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 智能分段器：先把正文确定性地切成带序号的句段，模型只返回“从哪个序号开始新段”，正文全部从原文截取
 *
 * 1. 句段按行切分，过长的行再按句末标点切分，各句段首尾相接，拼接即还原全文
 * 2. 约 {@link #WINDOW_CHARS} 字一个窗口调用一次模型，窗口起点一定是新段的开头
 * 3. 模型返回的序号必须在窗口范围内且严格递增，否则判定失败，不静默回退
 *
 * @author 芋道源码
 */
public class SmartChunkSplitter {

    /**
     * 单个窗口的字数上限
     */
    public static final int WINDOW_CHARS = 8000;
    /**
     * 单个句段的字数上限
     */
    private static final int UNIT_MAX_CHARS = 300;

    private static final Pattern SENTENCE_END = Pattern.compile("[。！？；.!?;]+[\\s\"'”’）)】\\]]*");

    private static final String SYSTEM_PROMPT = "你是文档分段助手。用户会给出带序号的句段，请把它们划分成语义完整的段落。"
            + "只返回每个新段起始句段的序号，格式为 JSON 数组，例如 [0,5,9]；也可以返回 [{\"start\":0,\"title\":\"标题\"}]。"
            + "序号必须严格递增，不要输出其它内容，不要改写、遗漏或编造任何文字。";

    /**
     * 模型调用：返回模型的文本回复
     */
    @FunctionalInterface
    public interface BoundaryModel {

        String call(String systemPrompt, String userPrompt);

    }

    /**
     * 句段：原文中的 [start, end) 区间
     */
    // TODO @AI：jdk8 兼容性；
    public record Unit(int start, int end) {
    }

    /**
     * 把正文切成首尾相接的句段
     */
    // TODO @AI：方法内注释；
    public static List<Unit> toUnits(String content) {
        List<Unit> units = new ArrayList<>();
        if (StrUtil.isEmpty(content)) {
            return units;
        }
        int lineStart = 0;
        int length = content.length();
        while (lineStart < length) {
            int newline = content.indexOf('\n', lineStart);
            int lineEnd = newline < 0 ? length : newline + 1; // 换行符归属前一个句段
            splitLine(content, lineStart, lineEnd, units);
            lineStart = lineEnd;
        }
        return units;
    }

    // TODO @AI：方法内注释；方法注释；
    private static void splitLine(String content, int start, int end, List<Unit> units) {
        if (end - start <= UNIT_MAX_CHARS) {
            units.add(new Unit(start, end));
            return;
        }
        Matcher matcher = SENTENCE_END.matcher(content);
        matcher.region(start, end);
        int unitStart = start;
        while (matcher.find()) {
            if (matcher.end() - unitStart >= UNIT_MAX_CHARS / 2) {
                units.add(new Unit(unitStart, matcher.end()));
                unitStart = matcher.end();
            }
        }
        // 剩余部分：仍过长时按固定长度硬切
        while (end - unitStart > UNIT_MAX_CHARS) {
            units.add(new Unit(unitStart, unitStart + UNIT_MAX_CHARS));
            unitStart += UNIT_MAX_CHARS;
        }
        if (unitStart < end) {
            units.add(new Unit(unitStart, end));
        }
    }

    /**
     * 预计需要调用模型的次数
     */
    public static int estimateCalls(String content) {
        return buildWindows(content, toUnits(content)).size();
    }

    /**
     * 调用模型得到边界：每段起始的句段序号，严格递增，第一个一定是 0
     *
     * @throws IllegalStateException 模型返回的内容无法解析或不合法
     */
    // TODO @AI：方法内注释；方法注释；
    public static List<Integer> requestBoundaries(String content, List<Unit> units, BoundaryModel model) {
        List<Integer> boundaries = new ArrayList<>();
        for (int[] window : buildWindows(content, units)) {
            StringBuilder user = new StringBuilder("请对下面的句段分段（序号范围 ")
                    .append(window[0]).append("-").append(window[1]).append("）：\n");
            for (int i = window[0]; i <= window[1]; i++) {
                Unit unit = units.get(i);
                int end = content.charAt(unit.end() - 1) == '\n' ? unit.end() - 1 : unit.end();
                user.append('[').append(i).append("] ").append(content, unit.start(), end).append('\n');
            }
            String reply = model.call(SYSTEM_PROMPT, user.toString());
            List<Integer> starts = parseStarts(reply, window[0], window[1]);
            boundaries.addAll(starts);
        }
        return boundaries;
    }

    /**
     * 解析并校验模型回复：序号在窗口范围内且严格递增；窗口起点补进边界
     */
    // TODO @AI：方法内注释；方法注释；
    static List<Integer> parseStarts(String reply, int first, int last) {
        if (StrUtil.isBlank(reply)) {
            throw new IllegalStateException("模型没有返回内容");
        }
        int left = reply.indexOf('[');
        int right = reply.lastIndexOf(']');
        if (left < 0 || right <= left) {
            throw new IllegalStateException("模型返回的内容不是 JSON 数组");
        }
        JsonNode array;
        try {
            array = JsonUtils.parseTree(reply.substring(left, right + 1));
        } catch (Exception ex) {
            throw new IllegalStateException("模型返回的内容无法解析为 JSON 数组");
        }
        if (array == null || !array.isArray()) {
            throw new IllegalStateException("模型返回的内容不是 JSON 数组");
        }
        List<Integer> starts = new ArrayList<>();
        starts.add(first);
        int previous = first;
        for (JsonNode node : array) {
            JsonNode value = node.isObject() ? node.get("start") : node;
            if (value == null || !value.isInt()) {
                throw new IllegalStateException("模型返回的序号不是整数");
            }
            int index = value.intValue();
            if (index < first || index > last) {
                throw new IllegalStateException("模型返回的序号 " + index + " 超出范围 " + first + "-" + last);
            }
            if (index == first && starts.size() == 1) {
                continue; // 窗口起点重复声明，忽略
            }
            if (index <= previous) {
                throw new IllegalStateException("模型返回的序号 " + index + " 没有严格递增");
            }
            starts.add(index);
            previous = index;
        }
        return starts;
    }

    /**
     * 按边界从原文截取分段，拼接必须还原全文
     *
     * @throws IllegalStateException 边界不合法或拼接无法还原全文
     */
    // TODO @AI：方法内注释；方法注释；
    // TODO @AI：一般是 buildXXXList 把？
    public static List<String> toPieces(String content, List<Unit> units, List<Integer> boundaries) {
        List<String> pieces = new ArrayList<>();
        if (units.isEmpty()) {
            return pieces;
        }
        if (boundaries.isEmpty() || boundaries.get(0) != 0) {
            throw new IllegalStateException("边界必须从 0 开始");
        }
        int previous = -1;
        for (int boundary : boundaries) {
            if (boundary <= previous || boundary >= units.size()) {
                throw new IllegalStateException("边界序号不合法：" + boundary);
            }
            previous = boundary;
        }
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < boundaries.size(); i++) {
            int from = units.get(boundaries.get(i)).start();
            int to = i + 1 < boundaries.size() ? units.get(boundaries.get(i + 1)).start() : units.get(units.size() - 1).end();
            String piece = content.substring(from, to);
            joined.append(piece);
            if (StrUtil.isNotBlank(piece)) {
                pieces.add(piece.strip());
            }
        }
        if (!content.contentEquals(joined)) {
            throw new IllegalStateException("分段拼接后无法还原全文");
        }
        return pieces;
    }

    /**
     * 按字数把句段分成窗口，返回 [首句段序号, 末句段序号]
     */
    // TODO @AI：方法内注释；方法注释；
    private static List<int[]> buildWindows(String content, List<Unit> units) {
        List<int[]> windows = new ArrayList<>();
        int first = 0;
        int chars = 0;
        for (int i = 0; i < units.size(); i++) {
            chars += units.get(i).end() - units.get(i).start();
            if (chars >= WINDOW_CHARS) {
                windows.add(new int[]{first, i});
                first = i + 1;
                chars = 0;
            }
        }
        if (first < units.size()) {
            windows.add(new int[]{first, units.size() - 1});
        }
        return windows;
    }

}
