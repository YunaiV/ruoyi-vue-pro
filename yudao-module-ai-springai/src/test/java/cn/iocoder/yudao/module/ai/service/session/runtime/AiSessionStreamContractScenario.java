package cn.iocoder.yudao.module.ai.service.session.runtime;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.resource.ResourceUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import com.google.common.collect.ImmutableList;
import lombok.Data;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 会话流式回复的契约场景：一份「模型脚本 + 工具」的输入，加上期望的「模型请求、SSE 事件、落库消息、请求日志」
 *
 * 1. 场景文件在 src/test/resources/contract/session/ 下，三个制品（Spring AI、LangChain4j、AgentScope）使用同一份文件，
 *    各制品只换自己的脚本化假模型，期望值逐条相同
 * 2. 本类与引擎无关：只负责读取场景、把实际结果规整成稳定的 JSON（去掉随机的分块编号、时间），以及录制
 * 3. 期望值由 Spring AI 实现录制（系统属性 ai.contract.record=true），其它制品只比对、不录制
 *
 * @author 芋道源码
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AiSessionStreamContractScenario {

    /**
     * 场景目录（classpath）
     */
    public static final String RESOURCE_DIR = "contract/session/";
    /**
     * 录制开关：为 true 时把实际结果写回场景文件的 expect，不做比对
     */
    public static final String RECORD_PROPERTY = "ai.contract.record";

    /**
     * 期望值按字段的声明顺序录制、逐字比对；Jackson 3 默认按字母排序属性，这里关闭
     */
    private static final ObjectMapper MAPPER = JsonMapper.builder().disable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
            .enable(SerializationFeature.INDENT_OUTPUT).build();

    /**
     * 场景名，同文件名
     */
    private String name;
    /**
     * 场景说明
     */
    private String description;
    /**
     * 本轮可用的普通工具
     */
    private List<Tool> tools = new ArrayList<>();
    /**
     * 是否提供 ask_question 工具
     */
    private Boolean askQuestion;
    /**
     * 每条回复的工具调用上限；为空时使用默认配置
     */
    private Integer maxToolCalls;
    /**
     * 模型脚本：按模型请求的次序，每次请求返回一轮
     */
    private List<Round> rounds = new ArrayList<>();
    /**
     * 期望值
     */
    private JsonNode expect;

    /**
     * 工具
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Tool {

        /**
         * 工具名称
         */
        private String name;
        /**
         * 工具描述
         */
        private String description;
        /**
         * 入参的 JSON Schema
         */
        private String inputSchema;
        /**
         * 执行结果；与 error 二选一
         */
        private String result;
        /**
         * 执行时抛出的异常信息
         */
        private String error;

    }

    /**
     * 一轮模型输出
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Round {

        /**
         * 思考增量
         */
        private List<String> reasoning = new ArrayList<>();
        /**
         * 正文增量
         */
        private List<String> text = new ArrayList<>();
        /**
         * 工具调用：在正文之后给出
         */
        private List<ToolCall> toolCalls = new ArrayList<>();
        /**
         * 输入 Token 数
         */
        private Long inputTokens;
        /**
         * 输出 Token 数
         */
        private Long outputTokens;
        /**
         * 增量发完后抛出的异常信息；为空时正常结束
         */
        private String error;

    }

    /**
     * 模型给出的工具调用
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ToolCall {

        /**
         * 工具调用编号
         */
        private String id;
        /**
         * 工具名称
         */
        private String name;
        /**
         * 工具入参
         */
        private String arguments;

    }

    /**
     * 一次模型请求里的一条消息：各制品把自己框架的消息规整成它
     */
    @Data
    public static class RequestMessage {

        /**
         * 角色：system、user、assistant、tool
         */
        private String role;
        /**
         * 消息内容
         */
        private String text;
        /**
         * assistant 消息带的工具调用
         */
        private List<RequestToolCall> toolCalls;
        /**
         * tool 消息对应的调用编号
         */
        private String toolCallId;
        /**
         * tool 消息对应的工具名
         */
        private String toolName;

    }

    /**
     * 模型请求里回放的工具调用：调用编号的字段名不叫 id，避免被当成分块编号规整掉
     */
    @Data
    public static class RequestToolCall {

        /**
         * 工具调用编号
         */
        private String callId;
        /**
         * 工具名称
         */
        private String name;
        /**
         * 工具入参
         */
        private String arguments;

    }

    /**
     * 实际结果
     */
    @Data
    public static class Actual {

        /**
         * 每次模型请求收到的消息
         */
        private List<List<RequestMessage>> requests = new ArrayList<>();
        /**
         * 每次模型请求可用的工具名
         */
        private List<List<String>> requestTools = new ArrayList<>();
        /**
         * 结果流事件：type + data（data 为 JSON 时解析成对象）
         */
        private List<Map<String, Object>> events = new ArrayList<>();
        /**
         * 回填的助手消息
         */
        private Object message;
        /**
         * 请求日志
         */
        private Map<String, Object> requestLog = new LinkedHashMap<>();
        /**
         * 各工具的实际执行次数
         */
        private Map<String, Integer> toolExecutions = new LinkedHashMap<>();

    }

    /**
     * 获得全部场景名
     *
     * @return 场景名
     */
    public static List<String> listNames() {
        File dir = new File(ResourceUtil.getResource(RESOURCE_DIR).getPath());
        List<String> names = new ArrayList<>();
        for (File file : FileUtil.loopFiles(dir, file -> file.getName().endsWith(".json"))) {
            names.add(StrUtil.removeSuffix(file.getName(), ".json"));
        }
        names.sort(String::compareTo);
        return names;
    }

    /**
     * 读取场景
     *
     * @param name 场景名
     * @return 场景
     */
    public static AiSessionStreamContractScenario load(String name) {
        try {
            return MAPPER.readValue(ResourceUtil.readStr(RESOURCE_DIR + name + ".json", StandardCharsets.UTF_8),
                    AiSessionStreamContractScenario.class);
        } catch (Exception e) {
            throw new IllegalStateException("读取契约场景失败：" + name, e);
        }
    }

    /**
     * 是否处于录制模式
     *
     * @return 是否录制
     */
    public static boolean isRecording() {
        return Boolean.getBoolean(RECORD_PROPERTY);
    }

    /**
     * 把实际结果规整成稳定的 JSON：随机的分块编号按首次出现的顺序替换成 p1、p2…，去掉时间、请求编号
     *
     * @param actual 实际结果
     * @return 规整后的 JSON
     */
    public static JsonNode normalize(Actual actual) {
        JsonNode node = MAPPER.valueToTree(actual);
        Map<String, String> partIds = new LinkedHashMap<>();
        normalizeNode(node, partIds);
        return node;
    }

    /**
     * 把规整后的实际结果写回源码目录里的场景文件（只在录制模式下调用）
     *
     * @param name       场景名
     * @param normalized 规整后的实际结果
     */
    public static void record(String name, JsonNode normalized) {
        try {
            // target/test-classes/contract/session/x.json → src/test/resources/contract/session/x.json
            String compiled = ResourceUtil.getResource(RESOURCE_DIR + name + ".json").getPath();
            File source = new File(StrUtil.replace(compiled, "/target/test-classes/", "/src/test/resources/"));
            ObjectNode root = (ObjectNode) MAPPER.readTree(source);
            root.set("expect", normalized);
            FileUtil.writeString(MAPPER.writeValueAsString(root) + "\n", source, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("录制契约场景失败：" + name, e);
        }
    }

    /**
     * 转成缩进的 JSON 字符串，便于比对失败时阅读差异
     *
     * @param node JSON
     * @return 字符串
     */
    public static String toPrettyString(JsonNode node) {
        try {
            return MAPPER.writeValueAsString(node);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void normalizeNode(JsonNode node, Map<String, String> partIds) {
        if (node instanceof ObjectNode) {
            ObjectNode object = (ObjectNode) node;
            // 时间、请求编号每次不同，不属于契约
            object.remove(ImmutableList.of("startTime", "endTime", "requestId", "createTime", "updateTime"));
            for (String field : ImmutableList.of("id", "partId")) {
                JsonNode value = object.get(field);
                if (value != null && value.isTextual()) {
                    object.put(field, partIds.computeIfAbsent(value.asText(), key -> "p" + (partIds.size() + 1)));
                }
            }
            // 值为 null 的字段不参与比对：各制品的序列化可能一个输出 null、一个不输出
            Iterator<Map.Entry<String, JsonNode>> fields = object.properties().iterator();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                if (field.getValue().isNull()) {
                    fields.remove();
                } else {
                    normalizeNode(field.getValue(), partIds);
                }
            }
        } else if (node instanceof ArrayNode) {
            ArrayNode array = (ArrayNode) node;
            for (JsonNode item : array) {
                normalizeNode(item, partIds);
            }
        }
    }

}
