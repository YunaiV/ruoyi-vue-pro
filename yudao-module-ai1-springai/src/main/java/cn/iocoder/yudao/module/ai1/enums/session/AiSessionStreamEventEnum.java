package cn.iocoder.yudao.module.ai1.enums.session;

import cn.hutool.core.util.ObjUtil;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * AI 会话流事件的枚举
 *
 * 事件的 data 统一为 JSON 字符串；事件 id 为结果流条目编号，可用于 lastEventId 续传
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSessionStreamEventEnum {

    STREAM("stream", "结果流标识"), // 连接建立时下发，data 为助手消息编号
    DELTA("delta", "文本增量"), // data 为 {partId, partType, text}，按 partId 追加，未见过则新建
    PART("part", "分块整体替换"), // data 为完整 Part（目前只用于 tool），按 id 替换，未见过则追加
    REFS("refs", "引用来源"), // data 为 {chunks, webSearchPages}，当前完整的去重集合，替换语义
    USAGE("usage", "用量与模型"), // data 为 {modelId, model, inputTokens, outputTokens, totalTokens}
    COMPACTION("compaction", "上下文压缩"), // data 为 {status, summaryMessageId}：status 只有 started、finished；摘要成功落库时 finished 才带 summaryMessageId
    PING("ping", "空闲心跳"),
    SUBAGENT_DONE("subagent_done", "子 Agent 结束"), // 仅根会话的连接使用，可穿插在回复的事件之间，不带事件编号；data 为 {sessionId, status, totalTokens}，即子会话与其终态
    IDLE("idle", "跟随结束"), // 仅根会话的连接使用：没有之后的回复、后台子 Agent 与可能的自动续轮，随即关闭；区别于意外断开，前端不再重连
    DONE("done", "生成结束"), // data 为 {status}
    ERROR("error", "生成失败"); // data 为错误提示

    /**
     * 事件
     */
    private final String event;
    /**
     * 名称
     */
    private final String name;

    public static boolean isTerminal(String event) {
        return ObjUtil.equal(DONE.event, event) || ObjUtil.equal(ERROR.event, event);
    }

}
