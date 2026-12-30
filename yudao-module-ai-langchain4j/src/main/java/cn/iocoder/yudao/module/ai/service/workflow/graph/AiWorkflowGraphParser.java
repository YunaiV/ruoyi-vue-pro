package cn.iocoder.yudao.module.ai.service.workflow.graph;

import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraph.Edge;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraph.Node;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import lombok.Value;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI 工作流图解析器
 *
 * 1. 画布：把 Vue Flow 图的 JSON 文本解析为节点、边，并识别空图草稿；只做结构解析，拓扑与节点配置由 {@link AiWorkflowRunGraphValidator} 校验
 * 2. 引用：解析、取值、渲染 {{节点编号.字段路径}}
 *    2.1 字段路径可多级（a.b.c），只按对象的键逐级取值，不支持数组下标
 *    2.2 只替换一次：替换进来的内容不再解析，避免把上游数据当模板执行
 *    2.3 取值为 null 或路径不存在时渲染为空串；数字、布尔渲染为文本；对象、数组渲染为紧凑 JSON
 * 3. 节点配置、输出的字段：data.config 的字段名（CONFIG_ 开头）与节点输出的字段名（OUTPUT_ 开头），
 *    校验器与各节点处理器共用，与前端节点表单一致；取值的类型转换（文本、数字）也在这里，见 {@link #formatValue}、{@link #toNumber}
 *
 * @author 芋道源码
 */
public class AiWorkflowGraphParser {

    /**
     * 工作流图不是合法 JSON 对象时的提示
     */
    static final String GRAPH_NOT_JSON_MESSAGE = "工作流模型不是合法的 JSON 对象";

    /**
     * 图 JSON 中的节点数组
     */
    private static final String NODES_KEY = "nodes";
    /**
     * 图 JSON 中的边数组
     */
    private static final String EDGES_KEY = "edges";
    /**
     * 空图草稿允许出现的字段
     */
    private static final Set<String> GRAPH_DRAFT_KEYS = ImmutableSet.of(NODES_KEY, EDGES_KEY);
    /**
     * 图 JSON 中节点所在的容器（循环）：Vue Flow 1.x 序列化为 parentNode
     */
    private static final String PARENT_NODE_KEY = "parentNode";

    /**
     * 节点编号的保留前缀：LangGraph4j 拒绝以此开头的节点编号
     */
    private static final String RESERVED_ID_PREFIX = "__";
    /**
     * 节点编号、分支编号：字母、数字、下划线、中划线；节点编号最长 64（node_key 列长度）
     */
    static final Pattern ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");

    /**
     * 引用占位符：{{...}}
     */
    private static final Pattern REFERENCE_PATTERN = Pattern.compile("\\{\\{([^{}]*)}}");
    /**
     * 引用表达式：节点编号.字段路径
     */
    private static final Pattern EXPRESSION_PATTERN = Pattern.compile(
            "^\\s*([\\w-]+)\\.([\\w-]+(?:\\.[\\w-]+)*)\\s*$");

    /**
     * 顺序链分支编成子图后，在 LangGraph4j 主图中的节点编号前缀，完整编号为 branch(首个节点编号)，见 {@link #getBranchGraphNodeId(List)}
     *
     * 1. 节点编号只能匹配 {@link #ID_PATTERN}，不含括号，不会与之冲突
     * 2. 不能以 {@link #RESERVED_ID_PREFIX} 开头：LangGraph4j 的 Node 校验会拒绝（保留给 __START__、__END__），编译时抛 GraphStateException
     */
    private static final String BRANCH_GRAPH_NODE_PREFIX = "branch";

    // ========== 节点配置的字段（data.config） ==========

    /**
     * 开始：参数列表，元素为 {name, required}
     */
    public static final String CONFIG_PARAMETERS = "parameters";
    /**
     * 开始：参数是否必填
     */
    public static final String CONFIG_REQUIRED = "required";
    /**
     * 结束：输出列表，元素为 {name, value}
     */
    public static final String CONFIG_OUTPUTS = "outputs";
    /**
     * 开始的参数名、结束的输出名
     */
    public static final String CONFIG_NAME = "name";
    /**
     * 结束：输出的值，可以包含引用
     */
    public static final String CONFIG_VALUE = "value";
    /**
     * 内容模板：模板内容
     */
    public static final String CONFIG_TEMPLATE = "template";
    /**
     * 大模型：模型编号
     */
    public static final String CONFIG_MODEL_ID = "modelId";
    /**
     * 大模型：系统提示词
     */
    public static final String CONFIG_SYSTEM_PROMPT = "systemPrompt";
    /**
     * 大模型：用户提示词
     */
    public static final String CONFIG_USER_PROMPT = "userPrompt";
    /**
     * 大模型：温度
     */
    public static final String CONFIG_TEMPERATURE = "temperature";
    /**
     * 大模型：最大 Token 数
     */
    public static final String CONFIG_MAX_TOKENS = "maxTokens";
    /**
     * 知识检索：知识库编号
     */
    public static final String CONFIG_KNOWLEDGE_ID = "knowledgeId";
    /**
     * 知识检索：检索内容
     */
    public static final String CONFIG_QUERY = "query";
    /**
     * 知识检索：Top K
     */
    public static final String CONFIG_TOP_K = "topK";
    /**
     * 知识检索：相似度阈值
     */
    public static final String CONFIG_SIMILARITY_THRESHOLD = "similarityThreshold";
    /**
     * 知识检索：检索模式，见 {@link cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeRetrievalModeEnum}
     */
    public static final String CONFIG_RETRIEVAL_MODE = "retrievalMode";
    /**
     * 大模型、知识检索：超时秒数
     */
    public static final String CONFIG_TIMEOUT_SECONDS = "timeoutSeconds";
    /**
     * 大模型、知识检索：失败后的重试次数
     */
    public static final String CONFIG_MAX_RETRIES = "maxRetries";
    /**
     * 条件分支：分支列表，元素为 {id, logic, conditions}
     */
    public static final String CONFIG_CASES = "cases";
    /**
     * 条件分支：分支编号
     */
    public static final String CONFIG_CASE_ID = "id";
    /**
     * 条件分支：分支内条件的逻辑，{@link #CONDITION_LOGIC_AND} 或 {@link #CONDITION_LOGIC_OR}，缺省为 AND
     */
    public static final String CONFIG_CASE_LOGIC = "logic";
    /**
     * 条件分支：分支内的条件列表，元素为 {left, operator, right}
     */
    public static final String CONFIG_CASE_CONDITIONS = "conditions";
    /**
     * 条件分支：条件的左值，可以包含引用
     */
    public static final String CONFIG_CONDITION_LEFT = "left";
    /**
     * 条件分支：条件的比较方式，见 {@link cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowConditionOperatorEnum}
     */
    public static final String CONFIG_CONDITION_OPERATOR = "operator";
    /**
     * 条件分支：条件的右值，可以包含引用；只比较左值的比较方式不需要
     */
    public static final String CONFIG_CONDITION_RIGHT = "right";
    /**
     * HTTP 请求：请求方法，见 {@link #HTTP_METHODS}
     */
    public static final String CONFIG_METHOD = "method";
    /**
     * HTTP 请求：地址，可以包含引用
     */
    public static final String CONFIG_URL = "url";
    /**
     * HTTP 请求：查询参数列表，元素为 {name, value}，值可以包含引用
     */
    public static final String CONFIG_PARAMS = "params";
    /**
     * HTTP 请求：请求头列表，元素为 {name, value}，值可以包含引用
     */
    public static final String CONFIG_HEADERS = "headers";
    /**
     * HTTP 请求：请求体类型，见 {@link #HTTP_BODY_TYPE_NONE} 等，缺省为 none
     */
    public static final String CONFIG_BODY_TYPE = "bodyType";
    /**
     * HTTP 请求：请求体文本；json 类型时引用按 JSON 值替换（见 {@link #renderJson}），text 类型时按文本替换
     */
    public static final String CONFIG_BODY = "body";
    /**
     * HTTP 请求：表单列表，元素为 {name, value}，bodyType 为 form 时使用
     */
    public static final String CONFIG_FORM = "form";
    /**
     * JS 代码：脚本，须定义 function main(input)
     */
    public static final String CONFIG_CODE = "code";
    /**
     * JS 代码：输入变量列表，元素为 {name, value}，值可以包含引用（整串只是一个引用时保留原始类型）
     */
    public static final String CONFIG_INPUTS = "inputs";
    /**
     * Agent：Agent 编号
     */
    public static final String CONFIG_AGENT_ID = "agentId";
    /**
     * Agent：本次输入的提示，可以包含引用
     */
    public static final String CONFIG_PROMPT = "prompt";
    /**
     * 联网搜索：返回结果条数；循环：COUNT 模式的次数
     */
    public static final String CONFIG_COUNT = "count";
    /**
     * 联网搜索：是否返回文本摘要
     */
    public static final String CONFIG_SUMMARY = "summary";
    /**
     * 循环：模式，{@link #LOOP_MODE_ARRAY} 或 {@link #LOOP_MODE_COUNT}；生图：MJ 的生成方式
     */
    public static final String CONFIG_MODE = "mode";
    /**
     * 循环：ARRAY 模式遍历的数组，通常是一个引用，取到数组或 JSON 数组文本
     */
    public static final String CONFIG_ITEMS = "items";
    /**
     * 循环：最大轮数，超过时运行失败
     */
    public static final String CONFIG_MAX_ITERATIONS = "maxIterations";
    /**
     * 人工确认：提示内容，可以包含引用
     */
    public static final String CONFIG_MESSAGE = "message";
    /**
     * 人工确认：表单字段列表，元素为 {name, label, type, required, options}
     */
    public static final String CONFIG_FIELDS = "fields";
    /**
     * 人工确认：表单字段的显示名称
     */
    public static final String CONFIG_LABEL = "label";
    /**
     * 人工确认：表单字段的类型，见 {@link #CONFIRM_FIELD_TYPES}
     */
    public static final String CONFIG_TYPE = "type";
    /**
     * 人工确认：单选字段的选项，元素为文本
     */
    public static final String CONFIG_OPTIONS = "options";
    /**
     * 人工确认：等待确认的超时小时数
     */
    public static final String CONFIG_TIMEOUT_HOURS = "timeoutHours";
    /**
     * 生图：不希望出现的内容，可以包含引用
     */
    public static final String CONFIG_NEGATIVE_PROMPT = "negativePrompt";
    /**
     * 生图：参考图地址列表，元素为文本，可以包含引用（取到数组时展开）
     */
    public static final String CONFIG_REFERENCE_IMAGE_URLS = "referenceImageUrls";
    /**
     * 生图：MJ 一致性的角色参考图地址，可以包含引用
     */
    public static final String CONFIG_CREF_URL = "crefUrl";
    /**
     * 生图：MJ 一致性的风格参考图地址，可以包含引用
     */
    public static final String CONFIG_SREF_URL = "srefUrl";
    /**
     * 文字识别、语音识别：图片、音频文件地址，可以包含引用
     */
    public static final String CONFIG_FILE_URL = "fileUrl";
    /**
     * 语音合成：朗读文本，可以包含引用
     */
    public static final String CONFIG_INPUT_TEXT = "inputText";
    /**
     * 语音合成：音色
     */
    public static final String CONFIG_VOICE = "voice";
    /**
     * 语音合成：音频格式
     */
    public static final String CONFIG_FORMAT = "format";
    /**
     * 语音合成：语速倍数
     */
    public static final String CONFIG_SPEED = "speed";
    /**
     * 生成视频：输入文件，键为角色，值为地址列表，元素可以包含引用（取到数组时展开）
     */
    public static final String CONFIG_INPUT_URLS = "inputUrls";
    /**
     * 生成音乐：生成模式，1 灵感模式、2 自定义模式
     */
    public static final String CONFIG_GENERATE_MODE = "generateMode";
    /**
     * 生成音乐：歌词，可以包含引用
     */
    public static final String CONFIG_LYRIC = "lyric";
    /**
     * 生成音乐：音乐风格，可以包含引用
     */
    public static final String CONFIG_TAGS = "tags";
    /**
     * 生成音乐：歌曲名称，可以包含引用
     */
    public static final String CONFIG_TITLE = "title";
    /**
     * 生成音乐：是否纯音乐
     */
    public static final String CONFIG_MAKE_INSTRUMENTAL = "makeInstrumental";
    /**
     * MCP 工具：MCP 服务编号，即 ai_mcp.id
     */
    public static final String CONFIG_MCP_ID = "mcpId";
    /**
     * MCP 工具：工具名称（MCP 服务侧的原始名称）
     */
    public static final String CONFIG_TOOL_NAME = "toolName";
    /**
     * MCP 工具、工具：入参 [{name, value}]，value 可以包含引用，整串只是一个引用时保留原始类型
     */
    public static final String CONFIG_ARGUMENTS = "arguments";
    /**
     * 工具：工具编号，即 ai_tool.id
     */
    public static final String CONFIG_TOOL_ID = "toolId";
    /**
     * 消息推送：消息渠道编号，即 ai_channel.id
     */
    public static final String CONFIG_CHANNEL_ID = "channelId";
    /**
     * 消息推送：消息内容，可以包含引用
     */
    public static final String CONFIG_CONTENT = "content";
    /**
     * 意图识别：意图 [{id, name, description}]，每个意图对应一个出口 case:意图编号
     */
    public static final String CONFIG_INTENTS = "intents";
    /**
     * 意图识别：意图的说明，帮助模型区分
     */
    public static final String CONFIG_DESCRIPTION = "description";
    /**
     * 意图识别：补充说明，可以包含引用
     */
    public static final String CONFIG_INSTRUCTION = "instruction";
    /**
     * 大模型、Agent：结构化输出 {enabled, schema}
     */
    public static final String CONFIG_STRUCTURED_OUTPUT = "structuredOutput";
    /**
     * 结构化输出：是否开启
     */
    public static final String CONFIG_ENABLED = "enabled";
    /**
     * 结构化输出：JSON Schema 文本，顶层必须是 object
     */
    public static final String CONFIG_SCHEMA = "schema";

    /**
     * 条件分支的逻辑：全部条件成立
     */
    public static final String CONDITION_LOGIC_AND = "AND";
    /**
     * 条件分支的逻辑：任一条件成立
     */
    public static final String CONDITION_LOGIC_OR = "OR";

    /**
     * 循环模式：遍历数组
     */
    public static final String LOOP_MODE_ARRAY = "ARRAY";
    /**
     * 循环模式：固定次数
     */
    public static final String LOOP_MODE_COUNT = "COUNT";
    /**
     * 人工确认的表单字段类型：单行文本
     */
    public static final String CONFIRM_FIELD_TYPE_TEXT = "text";
    /**
     * 人工确认的表单字段类型：多行文本
     */
    public static final String CONFIRM_FIELD_TYPE_TEXTAREA = "textarea";
    /**
     * 人工确认的表单字段类型：数字
     */
    public static final String CONFIRM_FIELD_TYPE_NUMBER = "number";
    /**
     * 人工确认的表单字段类型：布尔
     */
    public static final String CONFIRM_FIELD_TYPE_BOOLEAN = "boolean";
    /**
     * 人工确认的表单字段类型：单选
     */
    public static final String CONFIRM_FIELD_TYPE_SELECT = "select";
    /**
     * 人工确认的表单字段类型
     */
    public static final List<String> CONFIRM_FIELD_TYPES = Collections.unmodifiableList(Arrays.asList(
            CONFIRM_FIELD_TYPE_TEXT, CONFIRM_FIELD_TYPE_TEXTAREA, CONFIRM_FIELD_TYPE_NUMBER,
            CONFIRM_FIELD_TYPE_BOOLEAN, CONFIRM_FIELD_TYPE_SELECT));

    /**
     * HTTP 请求支持的方法：不含 PATCH，Hutool（HttpURLConnection）在 JDK 17 下不能可靠发送 PATCH
     */
    public static final List<String> HTTP_METHODS = Collections.unmodifiableList(Arrays.asList("GET", "POST", "PUT", "DELETE"));
    /**
     * HTTP 请求体类型：无
     */
    public static final String HTTP_BODY_TYPE_NONE = "none";
    /**
     * HTTP 请求体类型：JSON
     */
    public static final String HTTP_BODY_TYPE_JSON = "json";
    /**
     * HTTP 请求体类型：表单（application/x-www-form-urlencoded）
     */
    public static final String HTTP_BODY_TYPE_FORM = "form";
    /**
     * HTTP 请求体类型：纯文本
     */
    public static final String HTTP_BODY_TYPE_TEXT = "text";
    /**
     * HTTP 请求体类型
     */
    public static final List<String> HTTP_BODY_TYPES = Collections.unmodifiableList(Arrays.asList(HTTP_BODY_TYPE_NONE,
            HTTP_BODY_TYPE_JSON, HTTP_BODY_TYPE_FORM, HTTP_BODY_TYPE_TEXT));

    // ========== 节点输出的字段 ==========

    /**
     * 内容模板：渲染结果
     */
    public static final String OUTPUT_TEMPLATE = "output";
    /**
     * 大模型、Agent：回复；知识检索：命中分段以空行拼接
     */
    public static final String OUTPUT_TEXT = "text";
    /**
     * 大模型、Agent：Token 用量 {promptTokens, completionTokens, totalTokens}
     */
    public static final String OUTPUT_USAGE = "usage";
    /**
     * HTTP 请求：响应状态码；非 2xx 也作为正常输出，便于条件分支处理
     */
    public static final String OUTPUT_STATUS_CODE = "statusCode";
    /**
     * HTTP 请求：响应的 Content-Type；不输出其它响应头
     */
    public static final String OUTPUT_CONTENT_TYPE = "contentType";
    /**
     * HTTP 请求：响应体；JSON 类型时为解析后的对象或数组，否则为文本
     */
    public static final String OUTPUT_BODY = "body";
    /**
     * 知识检索：命中分段 [{chunkId, documentId, documentName, content, score}]
     */
    public static final String OUTPUT_CHUNKS = "chunks";
    /**
     * 知识检索：是否降级
     */
    public static final String OUTPUT_DEGRADED = "degraded";
    /**
     * 联网搜索：匹配的总数
     */
    public static final String OUTPUT_TOTAL = "total";
    /**
     * 联网搜索：结果 [{index, title, url, snippet, summary, siteName, icon}]
     */
    public static final String OUTPUT_RESULTS = "results";
    /**
     * 循环：循环体内可引用的当前元素（COUNT 模式为轮次）
     */
    public static final String OUTPUT_ITEM = "item";
    /**
     * 循环：循环体内可引用的当前轮次，从 0 开始
     */
    public static final String OUTPUT_INDEX = "index";
    /**
     * 循环：执行的轮数；循环之后可引用，另有 outputs 配置的各收集数组
     */
    public static final String OUTPUT_COUNT = "count";
    /**
     * 人工确认：确认人的用户编号；另有表单各字段的值
     */
    public static final String OUTPUT_CONFIRM_USER_ID = "confirmUserId";
    /**
     * 人工确认：确认时间（毫秒时间戳）
     */
    public static final String OUTPUT_CONFIRM_TIME = "confirmTime";
    /**
     * 生图：绘画记录编号，即 ai_image.id
     */
    public static final String OUTPUT_IMAGE_ID = "imageId";
    /**
     * 生图：图片地址（MJ 为四宫格原图）；语音合成：音频地址；生成视频：视频地址；生成音乐：第一首的音频地址
     */
    public static final String OUTPUT_URL = "url";
    /**
     * 生图：图片地址列表，目前只有 1 张；生成音乐：各首的音频地址
     */
    public static final String OUTPUT_URLS = "urls";
    /**
     * 生图：宽度
     */
    public static final String OUTPUT_WIDTH = "width";
    /**
     * 生图：高度
     */
    public static final String OUTPUT_HEIGHT = "height";
    /**
     * 文字识别：识别记录编号，即 ai_ocr.id
     */
    public static final String OUTPUT_OCR_ID = "ocrId";
    /**
     * 语音识别：识别记录编号，即 ai_asr.id
     */
    public static final String OUTPUT_ASR_ID = "asrId";
    /**
     * 语音合成：语音记录编号，即 ai_speech.id
     */
    public static final String OUTPUT_SPEECH_ID = "speechId";
    /**
     * 语音合成：音频格式
     */
    public static final String OUTPUT_FORMAT = "format";
    /**
     * 生成视频：视频记录编号，即 ai_video.id
     */
    public static final String OUTPUT_VIDEO_ID = "videoId";
    /**
     * 生成视频：时长（秒）；生成音乐：第一首的时长（秒）
     */
    public static final String OUTPUT_DURATION = "duration";
    /**
     * 生成音乐：第一首的音乐记录编号，即 ai_music.id
     */
    public static final String OUTPUT_MUSIC_ID = "musicId";
    /**
     * 生成音乐：生成成功的各首的音乐记录编号；中转一次返回多首，每首一条记录
     */
    public static final String OUTPUT_MUSIC_IDS = "musicIds";
    /**
     * 生成音乐：第一首的名称
     */
    public static final String OUTPUT_TITLE = "title";
    /**
     * 生成音乐：第一首的封面地址
     */
    public static final String OUTPUT_COVER_URL = "coverUrl";
    /**
     * 思维导图：思维导图记录编号，即 ai_mind_map.id
     */
    public static final String OUTPUT_MIND_MAP_ID = "mindMapId";
    /**
     * MCP 工具、工具：结果文本能解析为 JSON 时的解析结果，否则为 null
     */
    public static final String OUTPUT_JSON = "json";
    /**
     * 消息推送：是否推送成功
     */
    public static final String OUTPUT_SUCCESS = "success";
    /**
     * 意图识别：命中的意图名称，没有命中时为空串
     */
    public static final String OUTPUT_INTENT = "intent";
    /**
     * 意图识别：模型给出的判断理由
     */
    public static final String OUTPUT_REASON = "reason";
    /**
     * 大模型、Agent：开启结构化输出时，按 JSON Schema 解析出的对象
     */
    public static final String OUTPUT_STRUCTURED = "structured";

    /**
     * 解析后的画布
     */
    @Value
    static class ParsedGraph {

        /**
         * 是否为空图草稿，见 {@link AiWorkflowGraphParser#isEmptyDraft(JSONObject)}
         */
        boolean emptyDraft;
        /**
         * 结构合法的节点，key 为节点编号，按画布顺序
         */
        Map<String, Node> nodeMap;
        /**
         * 两端节点都存在的边，按画布顺序
         */
        List<Edge> edgeList;
        /**
         * 结构错误；不是 JSON 对象时只有一条整图错误
         */
        List<AiWorkflowGraphError> errors;

    }

    /**
     * 引用
     */
    @Value
    static class Reference {

        /**
         * 原文，即 {{...}}
         */
        String text;
        /**
         * 节点编号；格式不正确时为空
         */
        String nodeId;
        /**
         * 字段路径，按 . 拆分；格式不正确时为空
         */
        List<String> path;

        boolean isValid() {
            return nodeId != null;
        }

    }

    // ========== 画布 ==========

    /**
     * 解析画布：结构错误收集到结果中，不抛出异常
     *
     * @param graph 工作流图（JSON 文本），可为空
     * @return 解析结果
     */
    static ParsedGraph parse(String graph) {
        // 1. 必须是 JSON 对象
        JSONObject json = parseJson(graph);
        if (json == null) {
            return new ParsedGraph(false, Collections.emptyMap(), Collections.emptyList(),
                    ImmutableList.of(AiWorkflowGraphError.ofGraph(null, GRAPH_NOT_JSON_MESSAGE)));
        }
        // 2. 解析节点、边
        List<AiWorkflowGraphError> errors = new ArrayList<>();
        Map<String, Node> nodeMap = parseNodeMap(json, errors);
        List<Edge> edgeList = parseEdgeList(json, nodeMap, errors);
        return new ParsedGraph(isEmptyDraft(json), nodeMap, edgeList, errors);
    }

    /**
     * @return JSON 对象；为空或不是 JSON 对象时返回 null
     */
    private static JSONObject parseJson(String graph) {
        try {
            return JSON.parseObject(graph);
        } catch (JSONException ex) {
            return null;
        }
    }

    /**
     * 是否为空图草稿：只允许空对象 {}，或只含 nodes、edges 且二者均为空数组（缺省视为空）
     *
     * 例如 {"nodes":"bad","edges":[]}、{"nodes":[],"edges":[{...}]}、带其它字段的对象，都不是空图草稿
     */
    private static boolean isEmptyDraft(JSONObject json) {
        for (Map.Entry<String, Object> entry : json.entrySet()) {
            if (!GRAPH_DRAFT_KEYS.contains(entry.getKey())
                    || !(entry.getValue() instanceof JSONArray) || !((JSONArray) entry.getValue()).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /**
     * 解析节点：结构不合法的节点记录错误并跳过，类型不受支持、配置不是对象的节点记录错误但保留，便于边的解析继续定位
     *
     * @param graph  图 JSON
     * @param errors 结构错误，解析中追加
     * @return 节点，key 为节点编号，按画布顺序
     */
    private static Map<String, Node> parseNodeMap(JSONObject graph, List<AiWorkflowGraphError> errors) {
        // 1. 节点数组不能为空
        Map<String, Node> nodeMap = new LinkedHashMap<>();
        if (!(graph.get(NODES_KEY) instanceof JSONArray) || ((JSONArray) graph.get(NODES_KEY)).isEmpty()) {
            errors.add(AiWorkflowGraphError.ofGraph(NODES_KEY, "缺少节点"));
            return nodeMap;
        }
        JSONArray nodes = (JSONArray) graph.get(NODES_KEY);
        for (int i = 0; i < nodes.size(); i++) {
            // 2.1 编号：必须有、格式合法、不用保留前缀、不重复
            if (!(nodes.get(i) instanceof JSONObject) || StrUtil.isBlank(((JSONObject) nodes.get(i)).getString("id"))) {
                errors.add(AiWorkflowGraphError.ofGraph("nodes[" + i + "].id", "第 " + (i + 1) + " 个节点缺少编号"));
                continue;
            }
            JSONObject nodeObj = (JSONObject) nodes.get(i);
            String id = nodeObj.getString("id");
            if (!ID_PATTERN.matcher(id).matches()) {
                errors.add(AiWorkflowGraphError.ofNode(id, "id", "节点编号(" + id + ")只能包含字母、数字、下划线、中划线，最长 64 个字符"));
                continue;
            }
            // LangGraph4j 的 Node 校验拒绝 "__" 开头的编号（保留给 __START__、__END__ 等），本系统的 __params__ 也在其中
            if (id.startsWith(RESERVED_ID_PREFIX)) {
                errors.add(AiWorkflowGraphError.ofNode(id, "id", "节点编号(" + id + ")不能以 " + RESERVED_ID_PREFIX + " 开头，该前缀为系统保留"));
                continue;
            }
            if (AiWorkflowRunGraph.STATE_PARAMS_KEY.equals(id) || nodeMap.containsKey(id)) {
                errors.add(AiWorkflowGraphError.ofNode(id, "id", "节点编号(" + id + ")重复或为保留值"));
                continue;
            }
            // 2.2 类型受支持、data.config 为对象（缺省视为空对象）
            Node node = buildNode(id, nodeObj);
            if (AiWorkflowNodeTypeEnum.valueOfType(node.getType()) == null) {
                errors.add(AiWorkflowGraphError.ofNode(id, "type", "节点(" + id + ")的类型(" + node.getType() + ")暂不支持"));
            }
            Object config = nodeObj.get("data") instanceof JSONObject ? ((JSONObject) nodeObj.get("data")).get("config") : null;
            if (config != null && !(config instanceof JSONObject)) {
                errors.add(AiWorkflowGraphError.ofNode(id, "data.config", "节点(" + id + ")的配置必须是对象"));
            }
            nodeMap.put(id, node);
        }
        return nodeMap;
    }

    /**
     * 把图 JSON 中的一个节点转为 {@link Node}，不校验
     *
     * @param id      节点编号
     * @param nodeObj 图 JSON 中的节点
     * @return 节点：名称取 data.name（不是文本时为空）；配置取 data.config（不是对象时为空对象）
     */
    private static Node buildNode(String id, JSONObject nodeObj) {
        JSONObject data = nodeObj.get("data") instanceof JSONObject ? ((JSONObject) nodeObj.get("data")) : null;
        Object config = data != null ? data.get("config") : null;
        String name = data != null && data.get("name") instanceof String ? ((String) data.get("name")) : null;
        return new Node(id, nodeObj.getString("type"), name, config instanceof JSONObject ? (JSONObject) config : new JSONObject(),
                getParentId(nodeObj));
    }

    /**
     * 取节点所在的循环容器：Vue Flow 1.x 的子节点字段 parentNode
     *
     * @param nodeObj 图 JSON 中的节点
     * @return 所在循环节点的编号；不在容器内时为 null
     */
    private static String getParentId(JSONObject nodeObj) {
        Object parentId = nodeObj.get(PARENT_NODE_KEY);
        return parentId instanceof String ? StrUtil.emptyToNull((String) parentId) : null;
    }

    /**
     * 解析边：不是对象、两端节点不存在的边记录错误并跳过
     *
     * @param graph   图 JSON
     * @param nodeMap 已解析的节点
     * @param errors  结构错误，解析中追加
     * @return 边，按画布顺序；缺少 edges 时为空
     */
    private static List<Edge> parseEdgeList(JSONObject graph, Map<String, Node> nodeMap, List<AiWorkflowGraphError> errors) {
        // 1. 边可以缺省（只有节点的草稿），但存在时必须是数组
        Object edgesValue = graph.get(EDGES_KEY);
        if (edgesValue == null) {
            return Collections.emptyList();
        }
        if (!(edgesValue instanceof JSONArray)) {
            errors.add(AiWorkflowGraphError.ofGraph(EDGES_KEY, "边必须是数组"));
            return Collections.emptyList();
        }
        JSONArray edges = (JSONArray) edgesValue;
        // 2. 逐条解析：两端节点必须存在
        List<Edge> edgeList = new ArrayList<>();
        for (int i = 0; i < edges.size(); i++) {
            if (!(edges.get(i) instanceof JSONObject)) {
                errors.add(AiWorkflowGraphError.ofGraph("edges[" + i + "]", "第 " + (i + 1) + " 条边格式不正确"));
                continue;
            }
            JSONObject edgeObj = (JSONObject) edges.get(i);
            String id = edgeObj.getString("id");
            String source = edgeObj.getString("source");
            String target = edgeObj.getString("target");
            if (!nodeMap.containsKey(source) || !nodeMap.containsKey(target)) {
                errors.add(AiWorkflowGraphError.ofEdge(id, nodeMap.containsKey(source) ? "target" : "source",
                        "边(" + source + " -> " + target + ")连接了不存在的节点"));
                continue;
            }
            edgeList.add(new Edge(id, source, target, StrUtil.emptyToNull(edgeObj.getString("sourceHandle"))));
        }
        return edgeList;
    }

    /**
     * 在图中按编号查找节点：只做最小解析、不校验，用于运行详情展示本次运行图中的节点名称、类型
     *
     * @param graph  工作流图（JSON 文本），可为空
     * @param nodeId 节点编号
     * @return 节点；图不是 JSON 对象或找不到时返回 null
     */
    public static Node findNode(String graph, String nodeId) {
        JSONObject json = parseJson(graph);
        if (json == null || !(json.get(NODES_KEY) instanceof JSONArray)) {
            return null;
        }
        JSONArray nodes = (JSONArray) json.get(NODES_KEY);
        for (Object item : nodes) {
            if (item instanceof JSONObject && ObjUtil.equals(nodeId, ((JSONObject) item).getString("id"))) {
                JSONObject nodeObj = (JSONObject) item;
                return buildNode(nodeId, nodeObj);
            }
        }
        return null;
    }

    /**
     * 在图中查找开始节点：只做最小解析、不校验，用于 Agent 挂载工作流时读取调用参数
     *
     * @param graph 工作流图（JSON 文本），可为空
     * @return 开始节点；图不是 JSON 对象或没有开始节点时返回 null
     */
    public static Node findStartNode(String graph) {
        JSONObject json = parseJson(graph);
        if (json == null || !(json.get(NODES_KEY) instanceof JSONArray)) {
            return null;
        }
        JSONArray nodes = (JSONArray) json.get(NODES_KEY);
        for (Object item : nodes) {
            if (item instanceof JSONObject && AiWorkflowNodeTypeEnum.START.getType().equals(((JSONObject) item).getString("type"))) {
                JSONObject nodeObj = (JSONObject) item;
                return buildNode(nodeObj.getString("id"), nodeObj);
            }
        }
        return null;
    }

    /**
     * 列出图中的全部节点：只做最小解析、不校验，用于读取节点配置引用的资源；循环体内的节点同样在 nodes 中
     *
     * @param graph 工作流图（JSON 文本），可为空
     * @return 节点列表，按画布顺序；图不是 JSON 对象或没有节点数组时返回空列表，不是对象的节点跳过
     */
    public static List<Node> findNodeList(String graph) {
        JSONObject json = parseJson(graph);
        if (json == null || !(json.get(NODES_KEY) instanceof JSONArray)) {
            return Collections.emptyList();
        }
        List<Node> nodeList = new ArrayList<>();
        for (Object item : (JSONArray) json.get(NODES_KEY)) {
            if (item instanceof JSONObject) {
                JSONObject nodeObj = (JSONObject) item;
                nodeList.add(buildNode(nodeObj.getString("id"), nodeObj));
            }
        }
        return nodeList;
    }

    /**
     * @param branch 并行分支的节点编号，按执行顺序
     * @return 分支在 LangGraph4j 主图中的节点编号：1 个节点时为该节点，顺序链时为子图节点 branch(首个节点编号)
     */
    public static String getBranchGraphNodeId(List<String> branch) {
        return branch.size() == 1 ? branch.get(0) : BRANCH_GRAPH_NODE_PREFIX + "(" + branch.get(0) + ")";
    }

    // ========== 引用 ==========

    /**
     * 解析文本中的全部引用
     *
     * @param text 文本，可为空
     * @return 引用列表，按出现顺序
     */
    static List<Reference> parseReferences(String text) {
        List<Reference> references = new ArrayList<>();
        if (text == null) {
            return references;
        }
        Matcher matcher = REFERENCE_PATTERN.matcher(text);
        while (matcher.find()) {
            references.add(parseReference(matcher));
        }
        return references;
    }

    /**
     * 解析当前匹配到的一个引用
     *
     * @param matcher 已匹配到 {{...}} 的 Matcher
     * @return 引用；表达式不是「节点编号.字段路径」时，节点编号、字段路径为空
     */
    private static Reference parseReference(Matcher matcher) {
        Matcher expressionMatcher = EXPRESSION_PATTERN.matcher(matcher.group(1));
        if (!expressionMatcher.matches()) {
            return new Reference(matcher.group(), null, null);
        }
        return new Reference(matcher.group(), expressionMatcher.group(1),
                ImmutableList.copyOf(expressionMatcher.group(2).split("\\.")));
    }

    /**
     * 渲染文本：每个引用替换为取到的值的文本（见 {@link #formatValue(Object)}），替换进来的内容不再解析
     *
     * @param text    文本，可为空
     * @param outputs 节点输出，key 为节点编号
     * @return 渲染结果；text 为空时返回空串
     */
    public static String render(String text, Map<String, Object> outputs) {
        if (text == null) {
            return "";
        }
        Matcher matcher = REFERENCE_PATTERN.matcher(text);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            // quoteReplacement：取到的值中的 $、\ 按原文替换
            Object value = resolve(parseReference(matcher), outputs);
            matcher.appendReplacement(result, Matcher.quoteReplacement(formatValue(value)));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /**
     * 渲染 JSON 模板：每个引用替换为取到的值的 JSON 表示（字符串带引号并转义，null 为 null），替换进来的内容不再解析
     *
     * 例如 {"q": {{start.query}}}，用户输入中的引号不会破坏 JSON 结构；结果是否为合法 JSON 由调用方解析判断
     *
     * @param text    JSON 模板，可为空
     * @param outputs 节点输出，key 为节点编号
     * @return 渲染结果；text 为空时返回空串
     */
    public static String renderJson(String text, Map<String, Object> outputs) {
        if (text == null) {
            return "";
        }
        Matcher matcher = REFERENCE_PATTERN.matcher(text);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            Object value = outputs != null ? resolve(parseReference(matcher), outputs) : null;
            matcher.appendReplacement(result, Matcher.quoteReplacement(JSON.toJSONString(value)));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /**
     * 计算值：整串只是一个引用时，保留取到的原始类型；否则按 {@link #render(String, Map)} 渲染为字符串
     *
     * @param text    文本，可为空
     * @param outputs 节点输出，key 为节点编号
     * @return 值；text 为空时返回 null
     */
    public static Object evaluate(String text, Map<String, Object> outputs) {
        if (text == null) {
            return null;
        }
        Matcher matcher = REFERENCE_PATTERN.matcher(text);
        if (matcher.matches()) {
            return resolve(parseReference(matcher), outputs);
        }
        return render(text, outputs);
    }

    /**
     * 取引用的值：从节点输出开始，按字段路径逐级取对象的键
     *
     * @param reference 引用
     * @param outputs   节点输出，key 为节点编号
     * @return 值；中途不是对象或键不存在时为 null；引用格式不正确时为原文
     */
    private static Object resolve(Reference reference, Map<String, Object> outputs) {
        if (!reference.isValid()) {
            // 校验阶段已拒绝格式不正确的引用，这里兜底按原文输出
            return reference.getText();
        }
        Object current = outputs.get(reference.getNodeId());
        for (String key : reference.getPath()) {
            if (!(current instanceof Map<?, ?>)) {
                return null;
            }
            Map<?, ?> map = (Map<?, ?>) current;
            current = map.get(key);
        }
        return current;
    }

    /**
     * 把值格式化为文本
     *
     * @param value 值
     * @return null 为空串；字符串、数字、布尔原样；其它为紧凑 JSON
     */
    public static String formatValue(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof CharSequence || value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        return JSON.toJSONString(value);
    }

    /**
     * 把值转为数字
     *
     * @param value 值
     * @return 数字、数字文本（忽略首尾空白）转为 BigDecimal；其它为 null
     */
    public static BigDecimal toNumber(Object value) {
        if (value instanceof Number) {
            Number number = (Number) value;
            return new BigDecimal(number.toString());
        }
        if (value instanceof String && NumberUtil.isNumber(((String) value).trim())) {
            String text = (String) value;
            try {
                return new BigDecimal(text.trim());
            } catch (NumberFormatException ex) {
                // NumberUtil.isNumber 认可的部分写法（例如说十六进制）BigDecimal 不支持，按不是数字处理
                return null;
            }
        }
        return null;
    }

}
