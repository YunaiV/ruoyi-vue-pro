package cn.iocoder.yudao.module.ai.service.session.runtime;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessagePartTypeEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionStreamEventEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchResponse;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import lombok.Data;

import java.util.*;

// TODO @AI：让 fable5.2 在看看 ，有没优化的空间；
/**
 * AI 会话消息的内容分块缓冲：一条助手消息一个实例
 *
 * 1. 切段：text、reasoning 与上一个分块同类型时追加，否则新建；工具调用总是新建分块
 * 2. 冻结：停止、结束后不再接受任何修改，仍在执行的工具改为「结果未知」
 * 3. 引用：知识库段落按编号、网页按 URL 去重，顺序按首次登记，每次变化下发完整集合
 * 4. 预算：工具展示合计、思考合计各 32000 字符，超出后不再展示
 *
 * 所有修改与事件下发在同一把锁内完成，保证结果流中的事件顺序与分块顺序一致
 *
 * @author 芋道源码
 */
public class AiSessionMessagePartBuffer implements AiToolContext.RefCollector {

    /**
     * 单条消息的工具展示合计上限（字符）
     */
    static final int TOOL_DISPLAY_MAX_LENGTH = 32000;
    /**
     * 单条消息的思考合计上限（字符）
     */
    static final int REASONING_MAX_LENGTH = 32000;
    /**
     * 思考超出上限时的截断标记
     */
    static final String REASONING_TRUNCATED = "…（思考过长，已截断）";
    /**
     * 工具展示超出上限时的入参占位
     */
    static final String TOOL_DISPLAY_OMITTED = "本条消息工具展示已达上限";

    /**
     * 事件下发
     */
    public interface EventSink {

        /**
         * 下发事件
         *
         * @param event 事件类型，见 {@link AiSessionStreamEventEnum}
         * @param data  事件数据，序列化为 JSON
         */
        void emit(String event, Object data);

    }

    // TODO @AI：类注释；属性注释；
    /**
     * 正文、思考增量事件
     */
    @Data
    public static class Delta {

        private String partId;
        private String partType;
        private String text;

    }

    // TODO @AI：类注释；属性注释；

    /**
     * 引用事件：当前完整的去重集合，替换语义
     */
    @Data
    public static class Refs {

        private List<AiToolContext.ChunkRef> chunks;
        private List<AiWebSearchResponse.WebPage> webSearchPages;

    }

    // TODO @AI：变量注释；
    private final EventSink sink;

    // TODO @AI：变量注释；
    private final List<AiSessionMessageDO.Part> parts = new ArrayList<>();
    private final LinkedHashMap<Long, AiToolContext.ChunkRef> chunks = new LinkedHashMap<>();
    private final LinkedHashMap<String, AiWebSearchResponse.WebPage> webPages = new LinkedHashMap<>();
    private int partSequence;
    private int toolDisplayLength;
    private int reasoningLength;
    private boolean reasoningTruncated;
    private boolean frozen;

    // TODO @AI：lombok？
    public AiSessionMessagePartBuffer(EventSink sink) {
        this.sink = sink;
    }

    // ==================== 修改 ====================

    /**
     * 追加正文、思考增量
     *
     * @param partType 分块类型：text、reasoning
     * @param text     增量
     */
    // TODO @AI：链式调用；
    public synchronized void appendDelta(String partType, String text) {
        if (frozen || StrUtil.isEmpty(text)) {
            return;
        }
        // 1. 思考预算：超出后追加一次截断标记，之后丢弃
        if (AiSessionMessagePartTypeEnum.isReasoning(partType)) {
            if (reasoningTruncated) {
                return;
            }
            int remaining = REASONING_MAX_LENGTH - reasoningLength;
            if (text.length() > remaining) {
                text = text.substring(0, Math.max(remaining, 0)) + REASONING_TRUNCATED;
                reasoningTruncated = true;
            }
            reasoningLength += text.length();
        }
        // 2. 与上一个分块同类型时追加，否则新建
        AiSessionMessageDO.Part last = CollUtil.getLast(parts);
        if (last == null || ObjUtil.notEqual(last.getType(), partType)) {
            last = AiSessionMessageDO.Part.builder().id(nextPartId()).type(partType).text("").build();
            parts.add(last);
        }
        last.setText(last.getText() + text);
        // 3. 下发增量
        Delta delta = new Delta();
        delta.setPartId(last.getId());
        delta.setPartType(partType);
        delta.setText(text);
        emit(AiSessionStreamEventEnum.DELTA.getEvent(), delta);
    }

    /**
     * 登记工具开始执行
     *
     * @param name  工具名
     * @param title 标题，可为空
     * @param input 展示用的入参，已脱敏
     * @return 分块编号；已冻结时返回 null，调用方不应再执行工具
     */
    // TODO @AI：方法注释。
    public synchronized String startTool(String name, String title, Map<String, Object> input) {
        if (frozen) {
            return null;
        }
        // 超出工具展示预算后，只记录名称与状态
        int inputLength = JsonUtils.toJsonString(input).length();
        if (toolDisplayLength + inputLength > TOOL_DISPLAY_MAX_LENGTH) {
            input = new LinkedHashMap<>();
            input.put("_omitted", TOOL_DISPLAY_OMITTED);
            toolDisplayLength = TOOL_DISPLAY_MAX_LENGTH;
        } else {
            toolDisplayLength += inputLength;
        }
        AiSessionMessageDO.ToolCall toolCall = new AiSessionMessageDO.ToolCall()
                .setName(name).setTitle(StrUtil.maxLength(title, AiSessionUtils.TITLE_MAX_LENGTH))
                .setStatus(AiSessionMessageToolStatusEnum.RUNNING.getStatus())
                .setInput(input).setStartTime(System.currentTimeMillis());
        AiSessionMessageDO.Part part = AiSessionMessageDO.Part.builder().id(nextPartId())
                .type(AiSessionMessagePartTypeEnum.TOOL.getType()).toolCall(toolCall).build();
        parts.add(part);
        emit(AiSessionStreamEventEnum.PART.getEvent(), copyPart(part));
        return part.getId();
    }

    /**
     * 登记工具执行结束
     *
     * @param partId  分块编号
     * @param success 是否成功
     * @param output  成功时的结果
     * @param error   失败时的错误
     */
    // TODO @AI：方法注释。
    public synchronized void finishTool(String partId, boolean success, String output, String error) {
        if (frozen || partId == null) {
            return;
        }
        AiSessionMessageDO.Part part = CollUtil.findOne(parts, item -> partId.equals(item.getId()));
        if (part == null || part.getToolCall() == null) {
            return;
        }
        AiSessionMessageDO.ToolCall toolCall = part.getToolCall();
        toolCall.setEndTime(System.currentTimeMillis());
        if (success) {
            toolCall.setStatus(AiSessionMessageToolStatusEnum.SUCCESS.getStatus());
            String display = AiSessionUtils.truncate(output, AiSessionUtils.OUTPUT_MAX_LENGTH);
            int outputLength = StrUtil.length(display);
            if (toolDisplayLength + outputLength > TOOL_DISPLAY_MAX_LENGTH) {
                toolDisplayLength = TOOL_DISPLAY_MAX_LENGTH;
            } else {
                toolDisplayLength += outputLength;
                toolCall.setOutput(display);
            }
        } else {
            toolCall.setStatus(AiSessionMessageToolStatusEnum.FAIL.getStatus());
            toolCall.setError(StrUtil.maxLength(StrUtil.blankToDefault(error, "工具执行失败"),
                    AiSessionUtils.ERROR_MAX_LENGTH));
        }
        emit(AiSessionStreamEventEnum.PART.getEvent(), copyPart(part));
    }

    // TODO @AI：方法注释。
    @Override
    public synchronized void addChunks(List<AiToolContext.ChunkRef> list) {
        if (frozen || CollUtil.isEmpty(list)) {
            return;
        }
        boolean changed = false;
        for (AiToolContext.ChunkRef chunk : list) {
            if (chunk != null && chunk.id() != null && !chunks.containsKey(chunk.id())) {
                chunks.put(chunk.id(), chunk);
                changed = true;
            }
        }
        if (changed) {
            emitRefs();
        }
    }

    // TODO @AI：方法注释。
    @Override
    public synchronized void addWebPages(List<AiWebSearchResponse.WebPage> pages) {
        if (frozen || CollUtil.isEmpty(pages)) {
            return;
        }
        boolean changed = false;
        for (AiWebSearchResponse.WebPage page : pages) {
            if (page != null && StrUtil.isNotBlank(page.getUrl()) && !webPages.containsKey(page.getUrl())) {
                webPages.put(page.getUrl(), page);
                changed = true;
            }
        }
        if (changed) {
            emitRefs();
        }
    }

    /**
     * 冻结：之后的修改全部忽略；仍在执行的工具改为「结果未知」
     *
     * @return 冻结时的分块快照
     */
    // TODO @AI：方法注释。
    public synchronized List<AiSessionMessageDO.Part> freeze() {
        if (!frozen) {
            frozen = true;
            parts.forEach(part -> {
                AiSessionMessageDO.ToolCall toolCall = part.getToolCall();
                if (toolCall != null && AiSessionMessageToolStatusEnum.isRunning(toolCall.getStatus())) {
                    toolCall.setStatus(AiSessionMessageToolStatusEnum.UNKNOWN.getStatus());
                }
            });
        }
        return getParts();
    }

    // ==================== 查询 ====================

    // TODO @AI：方法注释。
    public synchronized boolean isFrozen() {
        return frozen;
    }

    /**
     * 获得分块快照
     *
     * @return 分块列表（深拷贝）
     */
    public synchronized List<AiSessionMessageDO.Part> getParts() {
        List<AiSessionMessageDO.Part> result = new ArrayList<>(parts.size());
        parts.forEach(part -> result.add(copyPart(part)));
        return result;
    }

    // TODO @AI：方法注释。
    public synchronized List<Long> getChunkIds() {
        return new ArrayList<>(chunks.keySet());
    }

    // TODO @AI：方法注释。
    public synchronized List<AiToolContext.ChunkRef> getChunks() {
        return new ArrayList<>(chunks.values());
    }

    // TODO @AI：方法注释。
    public synchronized List<AiWebSearchResponse.WebPage> getWebPages() {
        return new ArrayList<>(webPages.values());
    }

    // ==================== 结果流回放 ====================

    /**
     * 按结果流事件还原分块与引用：用于中断、停止时 worker 不在本节点的收尾
     *
     * @param events 结果流事件（type、data），按条目编号升序
     * @return 还原后的缓冲，已冻结
     */
    // TODO @AI：方法注释。
    public static AiSessionMessagePartBuffer replay(List<Map.Entry<String, String>> events) {
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        for (Map.Entry<String, String> event : events) {
            String type = event.getKey();
            String data = event.getValue();
            if (StrUtil.isEmpty(data)) {
                continue;
            }
            try {
                if (AiSessionStreamEventEnum.DELTA.getEvent().equals(type)) {
                    buffer.replayDelta(JsonUtils.parseObject(data, Delta.class));
                } else if (AiSessionStreamEventEnum.PART.getEvent().equals(type)) {
                    buffer.replayPart(JsonUtils.parseObject(data, AiSessionMessageDO.Part.class));
                } else if (AiSessionStreamEventEnum.REFS.getEvent().equals(type)) {
                    Refs refs = JsonUtils.parseObject(data, Refs.class);
                    if (refs != null) {
                        buffer.addChunks(refs.getChunks());
                        buffer.addWebPages(refs.getWebSearchPages());
                    }
                }
            } catch (Exception ignored) {
                // 单条事件损坏时跳过，尽量保留其余内容
            }
        }
        buffer.freeze();
        return buffer;
    }

    // TODO @AI：方法注释。方法内注释；
    private synchronized void replayDelta(Delta delta) {
        if (delta == null || delta.getPartId() == null) {
            return;
        }
        AiSessionMessageDO.Part part = CollUtil.findOne(parts, item -> delta.getPartId().equals(item.getId()));
        if (part == null) {
            part = AiSessionMessageDO.Part.builder().id(delta.getPartId()).type(delta.getPartType()).text("").build();
            parts.add(part);
        }
        part.setText(StrUtil.nullToEmpty(part.getText()) + StrUtil.nullToEmpty(delta.getText()));
    }

    // TODO @AI：方法注释。方法内注释；
    private synchronized void replayPart(AiSessionMessageDO.Part part) {
        if (part == null || part.getId() == null) {
            return;
        }
        for (int i = 0; i < parts.size(); i++) {
            if (part.getId().equals(parts.get(i).getId())) {
                parts.set(i, part);
                return;
            }
        }
        parts.add(part);
    }

    // ==================== 内部方法 ====================

    // TODO @AI：方法注释。方法内注释；
    private String nextPartId() {
        return AiSessionUtils.PART_ID_PREFIX + (++partSequence);
    }

    // TODO @AI：方法注释。方法内注释；
    private void emitRefs() {
        Refs refs = new Refs();
        refs.setChunks(new ArrayList<>(chunks.values()));
        refs.setWebSearchPages(new ArrayList<>(webPages.values()));
        emit(AiSessionStreamEventEnum.REFS.getEvent(), refs);
    }

    // TODO @AI：方法注释。方法内注释；
    private void emit(String event, Object data) {
        if (sink != null) {
            sink.emit(event, data);
        }
    }

    // TODO @AI：方法注释。方法内注释；
    private static AiSessionMessageDO.Part copyPart(AiSessionMessageDO.Part part) {
        AiSessionMessageDO.Part copy = AiSessionMessageDO.Part.builder().id(part.getId()).type(part.getType())
                .text(part.getText()).build();
        AiSessionMessageDO.ToolCall toolCall = part.getToolCall();
        if (toolCall != null) {
            copy.setToolCall(new AiSessionMessageDO.ToolCall().setName(toolCall.getName()).setTitle(toolCall.getTitle())
                    .setStatus(toolCall.getStatus())
                    .setInput(toolCall.getInput() != null ? new LinkedHashMap<>(toolCall.getInput()) : null)
                    .setOutput(toolCall.getOutput()).setError(toolCall.getError())
                    .setStartTime(toolCall.getStartTime()).setEndTime(toolCall.getEndTime()));
        }
        return copy;
    }

}
