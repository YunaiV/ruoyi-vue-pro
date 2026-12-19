package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * OpenAI Responses 流式响应（SSE）夹具：按官方事件格式拼接，供本机 HTTP 服务返回，经 SDK 真实解码
 *
 * 依次调用 reasoning、text、functionCall 追加输出项，最后 completed 生成完整的 SSE 文本（truncated 生成被截断的 SSE 文本）
 *
 * @author 芋道源码
 */
public class OpenAiResponsesSseFixture {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String responseId;
    private final String model;
    private final StringBuilder sse = new StringBuilder();
    private final ArrayNode output = MAPPER.createArrayNode();
    private int sequence;

    private OpenAiResponsesSseFixture(String responseId, String model) {
        this.responseId = responseId;
        this.model = model;
        ObjectNode created = event("response.created");
        created.set("response", response("in_progress", MAPPER.createArrayNode(), null));
        append(created);
    }

    public static OpenAiResponsesSseFixture response(String responseId, String model) {
        return new OpenAiResponsesSseFixture(responseId, model);
    }

    /**
     * 追加 reasoning 输出项：摘要按增量下发，结束时带加密内容
     */
    public OpenAiResponsesSseFixture reasoning(String itemId, String encryptedContent, String... summaryDeltas) {
        int index = output.size();
        StringBuilder summary = new StringBuilder();
        for (String delta : summaryDeltas) {
            ObjectNode event = event("response.reasoning_summary_text.delta");
            event.put("item_id", itemId).put("output_index", index).put("summary_index", 0).put("delta", delta);
            append(event);
            summary.append(delta);
        }
        ObjectNode item = MAPPER.createObjectNode().put("id", itemId).put("type", "reasoning");
        ArrayNode summaryNode = item.putArray("summary");
        if (summary.length() > 0) {
            summaryNode.addObject().put("type", "summary_text").put("text", summary.toString());
        }
        if (encryptedContent != null) {
            item.put("encrypted_content", encryptedContent);
        }
        return done(index, item);
    }

    /**
     * 追加正文输出项：按增量下发
     */
    public OpenAiResponsesSseFixture text(String itemId, String... deltas) {
        int index = output.size();
        StringBuilder text = new StringBuilder();
        for (String delta : deltas) {
            ObjectNode event = event("response.output_text.delta");
            event.put("item_id", itemId).put("output_index", index).put("content_index", 0).put("delta", delta);
            event.putArray("logprobs");
            append(event);
            text.append(delta);
        }
        ObjectNode item = MAPPER.createObjectNode().put("id", itemId).put("type", "message")
                .put("role", "assistant").put("status", "completed");
        ObjectNode content = item.putArray("content").addObject().put("type", "output_text").put("text", text.toString());
        content.putArray("annotations");
        return done(index, item);
    }

    /**
     * 追加工具调用输出项：先下发空入参的调用，再下发入参增量
     */
    public OpenAiResponsesSseFixture functionCall(String itemId, String callId, String name, String arguments) {
        int index = output.size();
        ObjectNode added = event("response.output_item.added");
        added.put("output_index", index);
        added.set("item", MAPPER.createObjectNode().put("id", itemId).put("type", "function_call")
                .put("call_id", callId).put("name", name).put("arguments", "").put("status", "in_progress"));
        append(added);
        ObjectNode delta = event("response.function_call_arguments.delta");
        delta.put("item_id", itemId).put("output_index", index).put("delta", arguments);
        append(delta);
        return done(index, MAPPER.createObjectNode().put("id", itemId).put("type", "function_call")
                .put("call_id", callId).put("name", name).put("arguments", arguments).put("status", "completed"));
    }

    /**
     * 结束响应：带用量
     *
     * @return 完整的 SSE 文本
     */
    public String completed(int inputTokens, int cachedTokens, int outputTokens, int reasoningTokens) {
        ObjectNode usage = MAPPER.createObjectNode().put("input_tokens", inputTokens)
                .put("output_tokens", outputTokens).put("total_tokens", inputTokens + outputTokens);
        usage.putObject("input_tokens_details").put("cached_tokens", cachedTokens);
        usage.putObject("output_tokens_details").put("reasoning_tokens", reasoningTokens);
        ObjectNode completed = event("response.completed");
        completed.set("response", response("completed", output, usage));
        append(completed);
        return sse.toString();
    }

    /**
     * 不结束响应：模拟连接在终态事件（response.completed）之前被截断，之后服务端正常关闭连接
     *
     * @return 截断的 SSE 文本
     */
    public String truncated() {
        return sse.toString();
    }

    private OpenAiResponsesSseFixture done(int index, ObjectNode item) {
        ObjectNode done = event("response.output_item.done");
        done.put("output_index", index);
        done.set("item", item);
        append(done);
        output.add(item);
        return this;
    }

    private ObjectNode response(String status, ArrayNode items, ObjectNode usage) {
        ObjectNode response = MAPPER.createObjectNode().put("id", responseId).put("object", "response")
                .put("created_at", 1).put("status", status).put("model", model)
                .put("parallel_tool_calls", true).put("tool_choice", "auto");
        response.putNull("error");
        response.putNull("incomplete_details");
        response.putNull("instructions");
        response.putObject("metadata");
        response.putNull("temperature");
        response.putNull("top_p");
        response.putArray("tools");
        response.set("output", items.deepCopy());
        if (usage != null) {
            response.set("usage", usage);
        }
        return response;
    }

    private ObjectNode event(String type) {
        return MAPPER.createObjectNode().put("type", type).put("sequence_number", sequence++);
    }

    private void append(ObjectNode event) {
        sse.append("event: ").append(event.get("type").asText()).append('\n')
                .append("data: ").append(event).append("\n\n");
    }

}
