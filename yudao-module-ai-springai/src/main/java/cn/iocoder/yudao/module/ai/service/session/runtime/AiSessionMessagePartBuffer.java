package cn.iocoder.yudao.module.ai.service.session.runtime;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessagePartTypeEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolConfirmStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionStreamEventEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchResponse;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import cn.iocoder.yudao.module.ai.util.AiSubAgentUtils;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 会话消息的内容分块缓冲：一条助手消息一个实例
 *
 * 1. 切段：text、reasoning 与上一个分块同类型时追加，否则新建；工具调用总是新建分块
 * 2. 冻结：停止、结束后不再接受任何修改，仍在执行的工具改为「结果未知」
 * 3. 引用：知识库段落按编号、网页按 URL 去重，顺序按首次登记，每次变化下发完整集合
 * 4. 预算：工具展示合计、思考合计各 32000 字符，超出后不再展示；提问、任务清单等结构化数据由工具按各自的预算校验，不计入工具展示
 *
 * 所有修改与事件下发在同一把锁内完成，保证结果流中的事件顺序与分块顺序一致
 *
 * @author 芋道源码
 */
@RequiredArgsConstructor
public class AiSessionMessagePartBuffer implements AiToolContext.RefCollector, AiToolContext.PartUpdater {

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
     * 等待确认期间生成结束时，工具分块的说明
     */
    static final String TOOL_CONFIRM_CANCELED = "回复已停止，工具没有执行";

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

    // TODO DONE @AI：类注释；属性注释；
    /**
     * 正文、思考增量事件（delta 事件的数据）：前端按分块编号把增量追加到对应分块
     */
    @Data
    @Accessors(chain = true)
    public static class Delta {

        /**
         * 分块编号
         */
        private String partId;
        /**
         * 分块类型：text、reasoning，见 {@link AiSessionMessagePartTypeEnum}
         */
        private String partType;
        /**
         * 本次增量文本
         */
        private String text;

    }

    // TODO DONE @AI：类注释；属性注释；
    /**
     * 引用事件（refs 事件的数据）：每次下发当前完整的去重集合，前端整体替换而不是追加
     */
    @Data
    @Accessors(chain = true)
    public static class Refs {

        /**
         * 引用的知识库段落，按首次登记顺序
         */
        private List<AiToolContext.ChunkRef> chunks;
        /**
         * 引用的网页，按首次登记顺序
         */
        private List<AiWebSearchResponse.WebPage> webSearchPages;

    }

    /**
     * 事件下发；为空时只缓冲、不下发（结果流回放）
     */
    private final EventSink sink;

    /**
     * 内容分块，按生成顺序
     */
    private final List<AiSessionMessageDO.Part> parts = new ArrayList<>();
    /**
     * 引用的知识库段落：段落编号 → 段落，按首次登记顺序
     */
    private final LinkedHashMap<Long, AiToolContext.ChunkRef> chunks = new LinkedHashMap<>();
    /**
     * 引用的网页：URL → 网页，按首次登记顺序
     */
    private final LinkedHashMap<String, AiWebSearchResponse.WebPage> webPages = new LinkedHashMap<>();
    /**
     * 分块序号，用于生成分块编号
     */
    private int partSequence;
    /**
     * 已占用的工具展示预算（入参 + 结果的字符数）
     */
    private int toolDisplayLength;
    /**
     * 已占用的思考预算（字符数）
     */
    private int reasoningLength;
    /**
     * 思考是否已截断；截断后的思考增量全部丢弃
     */
    private boolean reasoningTruncated;
    /**
     * 是否已冻结；冻结后的修改全部忽略
     */
    private boolean frozen;

    // ==================== 修改 ====================

    /**
     * 追加正文、思考增量
     *
     * @param partType 分块类型：text、reasoning
     * @param text     增量
     */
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
        emit(AiSessionStreamEventEnum.DELTA.getEvent(),
                new Delta().setPartId(last.getId()).setPartType(partType).setText(text));
    }

    /**
     * 登记工具开始执行
     *
     * @param name  工具名
     * @param title 标题，可为空
     * @param input 展示用的入参，已脱敏
     * @return 分块编号；已冻结时返回 null，调用方不应再执行工具
     */
    public synchronized String startTool(String name, String title, Map<String, Object> input) {
        return startTool(name, title, input, false);
    }

    /**
     * 登记工具开始执行；调用前需要用户确认的工具先登记为「待确认」，前端据此展示确认卡
     *
     * @param name    工具名
     * @param title   标题，可为空
     * @param input   展示用的入参，已脱敏
     * @param confirm 是否等待用户确认
     * @return 分块编号；已冻结时返回 null，调用方不应再执行工具
     */
    public synchronized String startTool(String name, String title, Map<String, Object> input, boolean confirm) {
        if (frozen) {
            return null;
        }
        // 1. 工具展示预算：超出后入参改为占位，只记录名称与状态
        int inputLength = JsonUtils.toJsonString(input).length();
        if (toolDisplayLength + inputLength > TOOL_DISPLAY_MAX_LENGTH) {
            input = new LinkedHashMap<>();
            input.put("_omitted", TOOL_DISPLAY_OMITTED);
            toolDisplayLength = TOOL_DISPLAY_MAX_LENGTH;
        } else {
            toolDisplayLength += inputLength;
        }
        // 2. 新建「执行中」的工具分块并下发
        AiSessionMessageDO.ToolCall toolCall = new AiSessionMessageDO.ToolCall()
                .setName(name).setTitle(StrUtil.maxLength(title, AiSessionUtils.TITLE_MAX_LENGTH))
                .setStatus(AiSessionMessageToolStatusEnum.RUNNING.getStatus())
                .setInput(input).setStartTime(System.currentTimeMillis())
                .setConfirmStatus(confirm ? AiSessionMessageToolConfirmStatusEnum.WAITING.getStatus() : null);
        AiSessionMessageDO.Part part = AiSessionMessageDO.Part.builder().id(nextPartId())
                .type(AiSessionMessagePartTypeEnum.TOOL.getType()).toolCall(toolCall).build();
        parts.add(part);
        emitPart(part);
        return part.getId();
    }

    /**
     * 登记用户对「待确认」工具的决定并下发；允许时把开始时间改为此刻，耗时不含等待确认的时间
     *
     * @param partId        分块编号
     * @param confirmStatus 确认状态：已允许、已拒绝、确认超时
     */
    public synchronized void updateToolConfirm(String partId, Integer confirmStatus) {
        if (frozen || partId == null) {
            return;
        }
        // 1. 找到「待确认」的 tool 分块：不存在、已有决定时忽略
        AiSessionMessageDO.Part part = CollUtil.findOne(parts, item -> partId.equals(item.getId()));
        if (part == null || part.getToolCall() == null
                || !AiSessionMessageToolConfirmStatusEnum.isWaiting(part.getToolCall().getConfirmStatus())) {
            return;
        }
        // 2. 登记并下发
        part.getToolCall().setConfirmStatus(confirmStatus);
        if (AiSessionMessageToolConfirmStatusEnum.isApproved(confirmStatus)) {
            part.getToolCall().setStartTime(System.currentTimeMillis());
        }
        emitPart(part);
    }

    /**
     * 登记「待确认」工具的确认请求（工具名、入参、续接回放用的输出项）并下发，随分块一起保存
     *
     * @param partId 分块编号
     * @param ask    确认请求，{@link AiSessionMessageDO.Ask#getConfirm()} 为 true
     */
    public synchronized void updateToolConfirmAsk(String partId, AiSessionMessageDO.Ask ask) {
        if (frozen || partId == null || ask == null) {
            return;
        }
        // 1. 找到「待确认」的 tool 分块：不存在、已有决定时忽略
        AiSessionMessageDO.Part part = CollUtil.findOne(parts, item -> partId.equals(item.getId()));
        if (part == null || part.getToolCall() == null
                || !AiSessionMessageToolConfirmStatusEnum.isWaiting(part.getToolCall().getConfirmStatus())) {
            return;
        }
        // 2. 登记副本并下发
        part.getToolCall().setAsk(copyAsk(ask));
        emitPart(part);
    }

    /**
     * 登记工具执行结束：同一分块只结束一次，已结束的分块不再改写
     *
     * @param partId  分块编号
     * @param success 是否成功
     * @param output  成功时的结果
     * @param error   失败时的错误
     */
    public synchronized void finishTool(String partId, boolean success, String output, String error) {
        finishTool(partId, success, output, error, null);
    }

    /**
     * 登记工具执行结束，成功时一并保存工具的结构化数据（提问、任务清单）
     *
     * @param partId  分块编号
     * @param success 是否成功
     * @param output  成功时的结果
     * @param error   失败时的错误
     * @param data    结构化数据，只取 ask、todos；失败时忽略
     */
    public synchronized void finishTool(String partId, boolean success, String output, String error,
                                        AiSessionMessageDO.ToolCall data) {
        if (frozen || partId == null) {
            return;
        }
        AiSessionMessageDO.Part part = CollUtil.findOne(parts, item -> partId.equals(item.getId()));
        if (part == null || part.getToolCall() == null
                || !AiSessionMessageToolStatusEnum.isRunning(part.getToolCall().getStatus())) {
            return;
        }
        AiSessionMessageDO.ToolCall toolCall = part.getToolCall();
        toolCall.setEndTime(System.currentTimeMillis());
        if (success) {
            // 成功：结果先按单次上限截断，再计入工具展示预算，超出预算时不展示结果
            toolCall.setStatus(AiSessionMessageToolStatusEnum.SUCCESS.getStatus());
            if (data != null) {
                toolCall.setAsk(copyAsk(data.getAsk()));
                toolCall.setTodos(copyTodos(data.getTodos()));
            }
            String display = AiSessionUtils.truncate(output, AiSessionUtils.OUTPUT_MAX_LENGTH);
            int outputLength = StrUtil.length(display);
            if (toolDisplayLength + outputLength > TOOL_DISPLAY_MAX_LENGTH) {
                toolDisplayLength = TOOL_DISPLAY_MAX_LENGTH;
            } else {
                toolDisplayLength += outputLength;
                toolCall.setOutput(display);
            }
        } else {
            // 失败：只记录截断后的错误
            toolCall.setStatus(AiSessionMessageToolStatusEnum.FAIL.getStatus());
            toolCall.setError(StrUtil.maxLength(StrUtil.blankToDefault(error, "工具执行失败"),
                    AiSessionUtils.ERROR_MAX_LENGTH));
        }
        emitPart(part);
    }

    /**
     * 登记 call_agent 创建的子会话：写到执行中的 tool 分块并下发，前端据此下钻、停止后台子 Agent
     *
     * @param partId   分块编号
     * @param subAgent 子会话
     */
    @Override
    public synchronized void updateSubAgent(String partId, AiSessionMessageDO.SubAgent subAgent) {
        // 1. 已冻结（终态已回填）、参数为空：不处理
        if (frozen || partId == null || subAgent == null) {
            return;
        }
        // 2. 找到执行中的 tool 分块：不存在、不是工具调用时忽略
        AiSessionMessageDO.Part part = CollUtil.findOne(parts, item -> partId.equals(item.getId()));
        if (part == null || part.getToolCall() == null) {
            return;
        }
        // 3. 写入副本并下发整个分块，避免调用方之后的修改影响缓冲
        part.getToolCall().setSubAgent(copySubAgent(subAgent));
        emitPart(part);
    }

    /**
     * 登记后台子 Agent 的结束通知：新建 notice 分块并下发；分块编号按子会话消息固定，同一条通知只登记一次
     *
     * @param notice 通知
     * @return 是否已登记；已冻结、已登记过时返回 false
     */
    public synchronized boolean addNotice(AiSessionMessageDO.Notice notice) {
        // 1. 已冻结（终态已回填）、参数为空：不登记
        if (frozen || notice == null) {
            return false;
        }
        // 2. 按子会话消息固定的分块编号去重：同一条通知只登记一次
        AiSessionMessageDO.Part part = AiSubAgentUtils.buildNoticePart(copyNotice(notice));
        if (CollUtil.anyMatch(parts, item -> part.getId().equals(item.getId()))) {
            return false;
        }
        // 3. 追加并下发
        parts.add(part);
        emitPart(part);
        return true;
    }

    /**
     * 登记引用的知识库段落：按段落编号去重，有新增时下发完整引用集合
     *
     * @param list 知识库段落
     */
    @Override
    public synchronized void addChunks(List<AiToolContext.ChunkRef> list) {
        if (frozen || CollUtil.isEmpty(list)) {
            return;
        }
        boolean changed = false;
        for (AiToolContext.ChunkRef chunk : list) {
            if (chunk != null && chunk.getId() != null && !chunks.containsKey(chunk.getId())) {
                chunks.put(chunk.getId(), chunk);
                changed = true;
            }
        }
        if (changed) {
            emitRefs();
        }
    }

    /**
     * 登记引用的网页：按 URL 去重，有新增时下发完整引用集合
     *
     * @param pages 网页
     */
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
     * 冻结：之后的修改全部忽略；仍在执行的工具改为「结果未知」，还在等待确认的工具没有执行、改为失败
     *
     * @return 冻结时的分块快照
     */
    public synchronized List<AiSessionMessageDO.Part> freeze() {
        return freeze(false);
    }

    /**
     * 冻结：之后的修改全部忽略；仍在执行的工具改为「结果未知」
     *
     * @param keepPendingConfirm 是否保留已登记确认请求的「待确认」工具：正常结束时保留，等用户确认后续接；
     *                           停止、失败时不保留，工具没有执行、改为失败
     * @return 冻结时的分块快照
     */
    public synchronized List<AiSessionMessageDO.Part> freeze(boolean keepPendingConfirm) {
        if (!frozen) {
            frozen = true;
            parts.forEach(part -> {
                AiSessionMessageDO.ToolCall toolCall = part.getToolCall();
                if (toolCall == null || !AiSessionMessageToolStatusEnum.isRunning(toolCall.getStatus())) {
                    return;
                }
                if (AiSessionMessageToolConfirmStatusEnum.isWaiting(toolCall.getConfirmStatus())) {
                    if (keepPendingConfirm && AiAskQuestionUtils.isConfirm(toolCall.getAsk())) {
                        return;
                    }
                    toolCall.setStatus(AiSessionMessageToolStatusEnum.FAIL.getStatus())
                            .setConfirmStatus(AiSessionMessageToolConfirmStatusEnum.CANCELED.getStatus())
                            .setError(TOOL_CONFIRM_CANCELED).setEndTime(System.currentTimeMillis());
                    return;
                }
                toolCall.setStatus(AiSessionMessageToolStatusEnum.UNKNOWN.getStatus());
            });
        }
        return getParts();
    }

    // ==================== 查询 ====================

    /**
     * 是否已冻结
     *
     * @return 是否已冻结
     */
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

    /**
     * 是否有待回答的提问：ask_question 已登记成功，且仍为待回答
     *
     * @return 是否有待回答的提问
     */
    public synchronized boolean hasPendingAsk() {
        return CollUtil.anyMatch(parts, part -> part.getToolCall() != null && part.getToolCall().getAsk() != null
                && !AiAskQuestionUtils.isAnswered(part.getToolCall().getAsk()));
    }

    /**
     * 获得引用的知识库段落编号
     *
     * @return 段落编号列表，按首次登记顺序
     */
    public synchronized List<Long> getChunkIds() {
        return new ArrayList<>(chunks.keySet());
    }

    /**
     * 获得引用的知识库段落
     *
     * @return 段落列表，按首次登记顺序
     */
    public synchronized List<AiToolContext.ChunkRef> getChunks() {
        return new ArrayList<>(chunks.values());
    }

    /**
     * 获得引用的网页
     *
     * @return 网页列表，按首次登记顺序
     */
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

    /**
     * 回放增量事件：按分块编号追加到已有分块，不存在时新建
     */
    private synchronized void replayDelta(Delta delta) {
        if (delta == null || delta.getPartId() == null) {
            return;
        }
        // 1. 按分块编号定位；保留原分块编号，与结果流中的后续事件保持一致
        AiSessionMessageDO.Part part = CollUtil.findOne(parts, item -> delta.getPartId().equals(item.getId()));
        if (part == null) {
            part = AiSessionMessageDO.Part.builder().id(delta.getPartId()).type(delta.getPartType()).text("").build();
            parts.add(part);
        }
        // 2. 追加增量
        part.setText(StrUtil.nullToEmpty(part.getText()) + StrUtil.nullToEmpty(delta.getText()));
    }

    /**
     * 回放分块事件（工具调用的开始、结束）：同编号的分块整体替换为最新状态，不存在时追加
     */
    private synchronized void replayPart(AiSessionMessageDO.Part part) {
        if (part == null || part.getId() == null) {
            return;
        }
        // 1. 已存在：工具结束事件覆盖开始事件
        for (int i = 0; i < parts.size(); i++) {
            if (part.getId().equals(parts.get(i).getId())) {
                parts.set(i, part);
                return;
            }
        }
        // 2. 不存在：追加
        parts.add(part);
    }

    // ==================== 内部方法 ====================

    /**
     * 生成下一个分块编号：前缀 + 消息内自增序号
     */
    private String nextPartId() {
        return AiSessionUtils.PART_ID_PREFIX + (++partSequence);
    }

    // TODO DONE @AI：方法注释。方法内注释；
    /**
     * 下发引用事件：当前完整的知识库段落与网页集合（拷贝，避免下发后被后续登记修改）
     */
    private void emitRefs() {
        emit(AiSessionStreamEventEnum.REFS.getEvent(), new Refs()
                .setChunks(new ArrayList<>(chunks.values())).setWebSearchPages(new ArrayList<>(webPages.values())));
    }

    /**
     * 下发事件；回放时没有下发方，直接忽略
     */
    private void emit(String event, Object data) {
        if (sink != null) {
            sink.emit(event, data);
        }
    }

    /**
     * 下发分块：使用深拷贝，并去掉仅供服务端续接回放的数据（Responses 输出项、工具确认的原始入参与结果），不进入 SSE 与结果流
     */
    private void emitPart(AiSessionMessageDO.Part part) {
        AiSessionMessageDO.Part copy = copyPart(part);
        AiSessionMessageDO.Ask ask = copy.getToolCall() != null ? copy.getToolCall().getAsk() : null;
        if (ask != null) {
            ask.setResponsesItems(null).setResult(null);
            if (AiAskQuestionUtils.isConfirm(ask)) {
                ask.setArguments(null);
            }
        }
        emit(AiSessionStreamEventEnum.PART.getEvent(), copy);
    }

    /**
     * 深拷贝分块：下发、快照使用拷贝，之后的追加与工具状态变化不影响已交出的对象
     */
    private static AiSessionMessageDO.Part copyPart(AiSessionMessageDO.Part part) {
        // 1. 文本分块：编号、类型、文本
        AiSessionMessageDO.Part copy = AiSessionMessageDO.Part.builder().id(part.getId()).type(part.getType())
                .text(part.getText()).notice(copyNotice(part.getNotice())).build();
        // 2. 工具分块：另拷贝工具调用与入参
        AiSessionMessageDO.ToolCall toolCall = part.getToolCall();
        if (toolCall != null) {
            copy.setToolCall(new AiSessionMessageDO.ToolCall().setName(toolCall.getName()).setTitle(toolCall.getTitle())
                    .setStatus(toolCall.getStatus())
                    .setInput(toolCall.getInput() != null ? new LinkedHashMap<>(toolCall.getInput()) : null)
                    .setOutput(toolCall.getOutput()).setError(toolCall.getError())
                    .setStartTime(toolCall.getStartTime()).setEndTime(toolCall.getEndTime())
                    .setConfirmStatus(toolCall.getConfirmStatus())
                    .setAsk(copyAsk(toolCall.getAsk())).setTodos(copyTodos(toolCall.getTodos()))
                    .setSubAgent(copySubAgent(toolCall.getSubAgent())));
        }
        return copy;
    }

    /**
     * 深拷贝提问：经 JSON 往返，题目、选项、回答都不与原对象共享
     */
    private static AiSessionMessageDO.Ask copyAsk(AiSessionMessageDO.Ask ask) {
        return ask != null ? JsonUtils.parseObject(JsonUtils.toJsonString(ask), AiSessionMessageDO.Ask.class) : null;
    }

    /**
     * 拷贝子 Agent 信息
     */
    private static AiSessionMessageDO.SubAgent copySubAgent(AiSessionMessageDO.SubAgent subAgent) {
        return subAgent != null ? BeanUtils.toBean(subAgent, AiSessionMessageDO.SubAgent.class) : null;
    }

    /**
     * 拷贝子 Agent 通知
     */
    private static AiSessionMessageDO.Notice copyNotice(AiSessionMessageDO.Notice notice) {
        return notice != null ? BeanUtils.toBean(notice, AiSessionMessageDO.Notice.class) : null;
    }

    /**
     * 深拷贝任务清单
     */
    private static List<AiSessionMessageDO.Todo> copyTodos(List<AiSessionMessageDO.Todo> todos) {
        if (todos == null) {
            return null;
        }
        List<AiSessionMessageDO.Todo> result = new ArrayList<>(todos.size());
        todos.forEach(todo -> result.add(new AiSessionMessageDO.Todo(todo.getContent(), todo.getActiveForm(), todo.getStatus())));
        return result;
    }

}
