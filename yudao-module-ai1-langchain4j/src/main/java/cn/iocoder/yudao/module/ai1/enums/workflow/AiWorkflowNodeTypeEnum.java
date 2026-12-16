package cn.iocoder.yudao.module.ai1.enums.workflow;

import cn.hutool.core.util.ArrayUtil;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * AI 工作流节点类型的枚举
 *
 * 取值与 Vue Flow 图中节点的 type 一致，只出现在图 JSON 与接口的派生字段中，不入库
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiWorkflowNodeTypeEnum {

    START("start", "开始"),
    END("end", "结束"),
    TEMPLATE("template", "内容模板"),
    LLM("llm", "大模型"),
    KNOWLEDGE("knowledge", "知识检索"),
    CONDITION("condition", "条件分支"),
    HTTP("http", "HTTP 请求"),
    CODE("code", "JS 代码"),
    AGENT("agent", "Agent"),
    SEARCH("search", "联网搜索"),
    LOOP("loop", "循环"),
    CONFIRM("confirm", "人工确认"),
    IMAGE("image", "生图"),
    OCR("ocr", "文字识别"),
    ASR("asr", "语音识别"),
    SPEECH("speech", "语音合成"),
    VIDEO("video", "生成视频"),
    MUSIC("music", "生成音乐"),
    MIND_MAP("mindmap", "思维导图"),
    MCP("mcp", "MCP 调用"),
    TOOL("tool", "工具执行"),
    INTENT("intent", "意图识别"),
    CHANNEL("channel", "渠道消息");

    /**
     * 类型
     */
    private final String type;
    /**
     * 名称
     */
    private final String name;

    public static AiWorkflowNodeTypeEnum valueOfType(String type) {
        return ArrayUtil.firstMatch(item -> item.getType().equals(type), values());
    }

}
