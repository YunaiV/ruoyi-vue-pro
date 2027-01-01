package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * OpenAI Responses 的单个输出项：一次模型响应按原顺序给出的 reasoning、正文、工具调用
 *
 * 由 {@link OpenAiResponsesDelegateStreamingChatModel} 从完整响应解析，挂在助手消息的属性上；
 * 下一次请求（工具续调、ask_question 续接）按原顺序回放为 Responses 的 input item
 *
 * 加密内容仅服务端使用：不参与 toString，不写日志，不下发前端
 *
 * @author 芋道源码
 */
@Data
@NoArgsConstructor
public class OpenAiResponsesOutputItem {

    /**
     * 类型：reasoning
     */
    public static final String TYPE_REASONING = "reasoning";
    /**
     * 类型：正文（assistant 的 message）
     */
    public static final String TYPE_MESSAGE = "message";
    /**
     * 类型：工具调用（function_call）
     */
    public static final String TYPE_FUNCTION_CALL = "function_call";

    /**
     * 类型，见 TYPE_* 常量
     */
    private String type;
    /**
     * 输出项编号，例如 rs_xxx、msg_xxx、fc_xxx；正文可能没有（例如回放时补在最前的历史正文）
     */
    private String id;
    /**
     * message 的正文
     */
    private String text;
    /**
     * reasoning 的摘要：多段摘要按原顺序拼接
     */
    private String summary;
    /**
     * reasoning 的加密内容（encrypted_content）
     */
    @ToString.Exclude
    private String encryptedContent;
    /**
     * function_call 的调用编号（call_id）
     */
    private String callId;
    /**
     * function_call 的工具名
     */
    private String name;
    /**
     * function_call 的原始入参（JSON 字符串）
     */
    private String arguments;

}
