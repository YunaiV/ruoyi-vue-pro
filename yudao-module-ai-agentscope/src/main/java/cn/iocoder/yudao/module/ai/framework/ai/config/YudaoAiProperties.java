package cn.iocoder.yudao.module.ai.framework.ai.config;

import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchPlatformEnum;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// TODO DONE @AI：其它属性也要注释下；对话、Midjourney、联网搜索、Elasticsearch 等原先没有注释的属性已补充
/**
 * 芋道 AI 配置类
 *
 * 配置项按「提供方 + 能力」分层，与 Spring AI 的 spring.ai.{provider}.{capability} 保持一致，例如说 yudao.ai.bytedance.chat。
 * 提供方与 {@link cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum} 一一对应；能力与模型类型对应。
 * 凭据放在能力层，因为同一提供方的不同能力，密钥可能不同（例如说腾讯混元的 API Key、腾讯文字识别的 SecretId|SecretKey）
 *
 * @author fansili
 * @since 1.0
 */
@ConfigurationProperties(prefix = "yudao.ai")
@Validated
@Data
public class YudaoAiProperties {

    /**
     * 谷歌：Gemini
     */
    private ChatProvider gemini;

    /**
     * 字节跳动：豆包
     */
    private ChatProvider bytedance;

    /**
     * 腾讯：混元
     */
    private ChatProvider tencent;

    /**
     * 硅基流动
     */
    private ChatProvider siliconflow;

    /**
     * 科大讯飞：星火
     */
    private ChatProvider iflytek;

    /**
     * 百川智能
     */
    private ChatProvider baichuan;

    /**
     * 百度：文心一言
     */
    private ChatProvider baidu;

    /**
     * 智谱
     */
    private ChatProvider zhipu;

    /**
     * MiniMax
     */
    private ChatProvider minimax;

    /**
     * 月之暗面
     */
    private ChatProvider moonshot;

    /**
     * 阶跃星辰
     */
    private ChatProvider stepfun;

    /**
     * 小米：MiMo
     */
    private ChatProvider xiaomi;

    /**
     * Grok
     */
    private ChatProvider grok;

    /**
     * Midjourney
     */
    private Midjourney midjourney;

    /**
     * 网络搜索
     */
    private WebSearch webSearch;

    /**
     * Agent 会话（Session）运行时
     */
    private Session session = new Session();

    /**
     * MCP 服务
     */
    private Mcp mcp = new Mcp();

    /**
     * 自定义工具（工具管理菜单）
     */
    private CustomTool customTool = new CustomTool();

    /**
     * 长期记忆
     */
    private Memory memory = new Memory();

    /**
     * 知识库：Docling 独立解析服务、文档图片、Elasticsearch 全文检索（部署级配置，默认全部关闭）
     */
    @Valid
    private Knowledge knowledge = new Knowledge();

    /**
     * 工作流运行
     */
    @Valid
    private Workflow workflow = new Workflow();

    /**
     * 定时任务
     */
    @Valid
    private Automation automation = new Automation();

    /**
     * 工作流运行的配置
     *
     * 每个运行中的工作流占用一个运行线程，直到结束；有超时的节点在节点线程中执行与判定，并行分支在本运行的分支线程中执行。
     * 各项默认 0，表示不限；配置为正数时，运行、并行分支超出的按提交顺序（FIFO）排队等待，节点线程满时节点直接失败
     */
    @Data
    public static class Workflow {

        /**
         * 单实例同时执行的运行数（多实例部署时为每个实例的数量）
         *
         * 0 表示不限；配置为正数时，超出的运行按提交顺序排队，排队时间计入运行最长时长。对照：Dify 的 APP_MAX_ACTIVE_REQUESTS（按应用限制活跃请求）；
         * n8n 的 N8N_CONCURRENCY_PRODUCTION_LIMIT（仅限生产执行），或队列模式 worker 的 --concurrency
         */
        @NotNull(message = "工作流运行并发数不能为空")
        @Min(value = 0, message = "工作流运行并发数不能为负数，0 表示不限")
        private Integer workerCount = 0;
        /**
         * 单实例同时执行的节点线程数：大模型、知识检索等有超时的节点在节点线程中执行
         *
         * 0 表示不限；配置为正数时不排队，节点线程已满则该节点直接失败（“节点线程已满”）。
         * 对照：Dify 的 MAX_SUBMIT_COUNT（近似，为并行节点线程池的提交上限）；
         * n8n 没有直接同口径的参数
         */
        @NotNull(message = "工作流节点线程数不能为空")
        @Min(value = 0, message = "工作流节点线程数不能为负数，0 表示不限")
        private Integer nodeThreadMax = 0;
        /**
         * 单个运行内同时执行的并行分支数
         *
         * 0 表示不限。对照：Dify 的 GRAPH_ENGINE_MAX_WORKERS（每个图引擎的 worker 数）；n8n 没有直接同口径的参数
         */
        @NotNull(message = "工作流并行分支并发数不能为空")
        @Min(value = 0, message = "工作流并行分支并发数不能为负数，0 表示不限")
        private Integer branchConcurrency = 0;
        /**
         * 单次运行的最长执行时长，从运行开始时间起算（含排队），超出时运行失败；也用于判定执行实例中断后残留的运行
         *
         * 0 表示不限：不计算截止时间，也不按时长判定残留运行。对照：Dify 的 WORKFLOW_MAX_EXECUTION_TIME；
         * n8n 的 EXECUTIONS_TIMEOUT（-1 表示无超时）
         */
        @NotNull(message = "工作流运行最长时长不能为空")
        private Duration runTimeout = Duration.ZERO;

        /**
         * JS 代码节点的执行限制
         */
        @Valid
        private Code code = new Code();
        /**
         * HTTP 请求节点的执行限制
         */
        @Valid
        private Http http = new Http();
        /**
         * 联网搜索节点的默认值
         */
        @Valid
        private Search search = new Search();
        /**
         * 人工确认节点的默认值
         */
        @Valid
        private Confirm confirm = new Confirm();
        /**
         * 生图节点的默认值
         */
        @Valid
        private Image image = new Image();
        /**
         * 语音合成节点的执行设置
         */
        @Valid
        private Speech speech = new Speech();
        /**
         * 生成视频节点的执行设置
         */
        @Valid
        private Video video = new Video();
        /**
         * 生成音乐节点的执行设置
         */
        @Valid
        private Music music = new Music();

        @AssertTrue(message = "工作流运行最长时长不能为负数，0 表示不限")
        public boolean isRunTimeoutValid() {
            return runTimeout == null || !runTimeout.isNegative();
        }

        /**
         * HTTP 请求节点的执行限制。对照：Dify 的 HTTP_REQUEST_NODE_MAX_TEXT_SIZE
         */
        @Data
        public static class Http {

            /**
             * 响应体的最大字节数：超出时节点失败，不读取剩余内容
             */
            @NotNull(message = "HTTP 请求节点响应体最大字节数不能为空")
            @Min(value = 1, message = "HTTP 请求节点响应体最大字节数不能小于 1")
            private Integer maxResponseBytes = 1024 * 1024;

        }

        /**
         * 联网搜索节点的默认值：节点未配置时使用
         */
        @Data
        public static class Search {

            /**
             * 默认超时秒数；节点可配置的上限为 30 秒
             */
            @NotNull(message = "联网搜索节点默认超时秒数不能为空")
            @Min(value = 1, message = "联网搜索节点默认超时秒数不能小于 1")
            @Max(value = 30, message = "联网搜索节点默认超时秒数不能大于 30")
            private Integer timeoutSeconds = 15;
            /**
             * 默认结果条数；节点可配置的上限为 10 条
             */
            @NotNull(message = "联网搜索节点默认结果条数不能为空")
            @Min(value = 1, message = "联网搜索节点默认结果条数不能小于 1")
            @Max(value = 10, message = "联网搜索节点默认结果条数不能大于 10")
            private Integer count = 5;

        }

        /**
         * 人工确认节点的默认值：节点未配置时使用
         */
        @Data
        public static class Confirm {

            /**
             * 默认超时小时数；节点可配置的上限为 720 小时
             */
            @NotNull(message = "人工确认节点默认超时小时数不能为空")
            @Min(value = 1, message = "人工确认节点默认超时小时数不能小于 1")
            @Max(value = 720, message = "人工确认节点默认超时小时数不能大于 720")
            private Integer timeoutHours = 72;

        }

        /**
         * 生图节点的默认值：节点未配置时使用
         */
        @Data
        public static class Image {

            /**
             * 默认超时秒数；节点可配置的上限为 600 秒
             */
            @NotNull(message = "生图节点默认超时秒数不能为空")
            @Min(value = 1, message = "生图节点默认超时秒数不能小于 1")
            @Max(value = 600, message = "生图节点默认超时秒数不能大于 600")
            private Integer timeoutSeconds = 300;
            /**
             * 查询生图结果的间隔
             */
            @NotNull(message = "生图节点查询结果间隔不能为空")
            private Duration pollInterval = Duration.ofSeconds(3);

            @AssertTrue(message = "生图节点查询结果间隔必须大于 0")
            public boolean isPollIntervalValid() {
                return pollInterval == null || pollInterval.compareTo(Duration.ZERO) > 0;
            }

        }

        /**
         * 语音合成节点的执行设置：提交后在节点线程中等待结果；结果由语音的合成线程产生，腾讯云长文本由每次查询时按任务编号同步
         */
        @Data
        public static class Speech {

            /**
             * 查询结果的间隔
             */
            @NotNull(message = "语音合成节点查询结果间隔不能为空")
            private Duration pollInterval = Duration.ofSeconds(5);

            @AssertTrue(message = "语音合成节点查询结果间隔必须大于 0")
            public boolean isPollIntervalValid() {
                return pollInterval == null || pollInterval.compareTo(Duration.ZERO) > 0;
            }

        }

        /**
         * 生成视频节点的执行设置：提交后在节点线程中等待结果；结果由视频的同步任务（AiVideoSyncJob）查询、转存
         */
        @Data
        public static class Video {

            /**
             * 查询结果的间隔
             */
            @NotNull(message = "生成视频节点查询结果间隔不能为空")
            private Duration pollInterval = Duration.ofSeconds(5);

            @AssertTrue(message = "生成视频节点查询结果间隔必须大于 0")
            public boolean isPollIntervalValid() {
                return pollInterval == null || pollInterval.compareTo(Duration.ZERO) > 0;
            }

        }

        /**
         * 生成音乐节点的执行设置：提交后在节点线程中等待结果；结果由音乐的同步任务（AiMusicSyncJob）查询、拆分、转存
         */
        @Data
        public static class Music {

            /**
             * 查询结果的间隔
             */
            @NotNull(message = "生成音乐节点查询结果间隔不能为空")
            private Duration pollInterval = Duration.ofSeconds(5);

            @AssertTrue(message = "生成音乐节点查询结果间隔必须大于 0")
            public boolean isPollIntervalValid() {
                return pollInterval == null || pollInterval.compareTo(Duration.ZERO) > 0;
            }

        }

        /**
         * JS 代码节点（Rhino）的执行限制。对照：Dify 的 CODE_MAX_STRING_LENGTH、CODE_MAX_DEPTH 等代码执行限制
         */
        @Data
        public static class Code {

            /**
             * 默认超时秒数：节点未配置 timeoutSeconds 时使用；节点可配置的上限仍为 5 秒
             */
            @NotNull(message = "JS 代码节点默认超时秒数不能为空")
            @Min(value = 1, message = "JS 代码节点默认超时秒数不能小于 1")
            private Integer timeoutSeconds = 5;
            /**
             * 单次执行的解释器指令上限（含正则回溯）
             */
            @NotNull(message = "JS 代码节点指令上限不能为空")
            @Min(value = 1, message = "JS 代码节点指令上限不能小于 1")
            private Long maxInstructions = 50_000_000L;
            /**
             * 解释器最大栈深（递归深度）
             */
            @NotNull(message = "JS 代码节点最大栈深不能为空")
            @Min(value = 1, message = "JS 代码节点最大栈深不能小于 1")
            private Integer maxStackDepth = 64;
            /**
             * main 返回值序列化为 JSON 后的最大字符数
             */
            @NotNull(message = "JS 代码节点返回值最大长度不能为空")
            @Min(value = 1, message = "JS 代码节点返回值最大长度不能小于 1")
            private Integer maxResultLength = 65536;

        }

    }

    /**
     * 定时任务的配置
     */
    @Data
    public static class Automation {

        /**
         * 单次执行的超时分钟数：工作流运行、Agent 回复超过该时长仍没有结束时停止，记为失败。
         * 执行中的记录超过「超时 + 5 分钟余量」仍没有回写（实例重启等原因），收尾为失败，不再阻止下一次执行
         */
        @NotNull(message = "定时任务执行超时分钟数不能为空")
        @Min(value = 1, message = "定时任务执行超时分钟数不能小于 1")
        private Integer executeTimeoutMinutes = 30;
        /**
         * 错过触发的补偿分钟数：调度 Job 停止、宕机后恢复时，只补触发这段时间内错过的触发点，更早的不再补。
         * 不能小于调度 Job 的执行间隔，否则两次扫描之间的触发点会漏掉
         */
        @NotNull(message = "定时任务补偿分钟数不能为空")
        @Min(value = 1, message = "定时任务补偿分钟数不能小于 1")
        private Integer misfireWindowMinutes = 5;
        /**
         * 执行线程数：同时执行的定时任务上限。执行期间线程一直等待 Agent 回复、工作流运行结束，
         * 使用独立的线程池，不占用公共的 @Async 线程池
         */
        @NotNull(message = "定时任务执行线程数不能为空")
        @Min(value = 1, message = "定时任务执行线程数不能小于 1")
        private Integer executeThreadCount = 8;
        /**
         * 执行排队数：执行线程都在执行时，最多排队等待的执行数；超过时本次执行回写为失败，不阻塞调度
         */
        @NotNull(message = "定时任务执行排队数不能为空")
        @Min(value = 1, message = "定时任务执行排队数不能小于 1")
        private Integer executeQueueCapacity = 100;

    }

    /**
     * 提供对话能力的提供方
     */
    @Data
    public static class ChatProvider {

        /**
         * 对话
         */
        private Chat chat;

    }

    /**
     * 对话能力的配置
     */
    @Data
    public static class Chat {

        /**
         * 是否启用
         */
        private String enable;
        /**
         * API 地址，为空时使用各平台的默认地址（部分平台支持自定义）
         */
        private String baseUrl;
        /**
         * API 密钥
         */
        private String apiKey;

        /**
         * 模型标识
         */
        private String model;
        /**
         * 温度参数，用于调整生成回复的随机性和多样性程度
         */
        private Double temperature;
        /**
         * 单条回复的最大 Token 数量
         */
        private Integer maxTokens;
        /**
         * Top P 采样参数
         */
        private Double topP;

    }

    @Data
    public static class Midjourney {

        /**
         * 绘图
         */
        private MidjourneyImage image;

    }

    @Data
    public static class MidjourneyImage {

        /**
         * 是否启用
         */
        private String enable;
        /**
         * API 地址
         */
        private String baseUrl;

        /**
         * API 密钥
         */
        private String apiKey;
        /**
         * 绘图结果的回调地址
         */
        private String notifyUrl;

    }

    @Data
    public static class WebSearch {

        /**
         * 是否启用
         */
        private boolean enable;

        /**
         * 平台，默认 DeepSeek
         */
        private AiWebSearchPlatformEnum platform = AiWebSearchPlatformEnum.DEEPSEEK;

        /**
         * API 密钥
         */
        private String apiKey;

    }

    @Data
    public static class Session {

        /**
         * 默认系统指令中的 Agent 名称占位符
         */
        public static final String AGENT_NAME_PLACEHOLDER = "{agentName}";

        /**
         * 默认系统指令：Agent 未配置系统指令时使用，{agentName} 占位符替换为 Agent 名称
         */
        private String defaultSystemPrompt = "你是 " + AGENT_NAME_PLACEHOLDER + " 的智能助手。";
        /**
         * 结果流
         */
        private Stream stream = new Stream();
        /**
         * 生成 worker
         */
        private Worker worker = new Worker();
        /**
         * SSE 连接
         */
        private Sse sse = new Sse();
        /**
         * 工具调用
         */
        private Tool tool = new Tool();
        /**
         * 上下文压缩
         */
        private Compaction compaction = new Compaction();
        /**
         * 子 Agent
         */
        private SubAgent subAgent = new SubAgent();

        @Data
        public static class Stream {

            /**
             * 单次生成 / 单 SSE 连接最长时长，单位：毫秒
             */
            private Long timeoutMs = 180000L;
            /**
             * 结果流保留时长，单位：秒；决定断线、刷新后可续传的时间窗
             */
            private Long ttlSeconds = 3600L;

        }

        @Data
        public static class Worker {

            /**
             * 单节点生成 worker 线程数（多实例部署时为每个实例的数量）
             */
            private Integer count = 4;

        }

        @Data
        public static class Sse {

            /**
             * 单节点 SSE 最大并发连接数，超出时拒绝新连接
             */
            private Integer maxConnections = 64;

        }

        /**
         * 上下文压缩的配置
         *
         * 历史不设固定的 Token、条数上限，也不截断：从最新摘要的覆盖边界之后完整读取，能不能发送只看实际模型的输入预算。
         * 输入预算 = 模型的上下文窗口 - 本轮的输出预留 - 本轮的固定内容（系统指令、工具定义、当前提问、附件正文）：
         * 1. 固定内容已经超出输入上限，或历史超出输入预算（压缩之后仍然超出）：本轮以“上下文过长”结束
         * 2. 主动压缩的 Token 阈值、保留的近期原文预算：取各自的配置值与输入预算中较小的
         * 模型没有配置上下文窗口（历史数据）时，只按这里的配置值触发压缩；实际超窗由供应商的精确错误码识别，再补救一次
         */
        @Data
        public static class Compaction {

            /**
             * 是否开启：关闭后不再生成新的摘要，已有的摘要照常使用
             */
            private Boolean enabled = true;
            /**
             * 主动压缩的 Token 阈值（估算值）：摘要加其后的原文达到时，在首个对话请求之前压缩。
             * 实际模型的输入预算更小时取输入预算，见类注释
             */
            private Integer triggerTokens = 18000;
            /**
             * 主动压缩的消息条数阈值：覆盖边界之后的原文达到时同样触发
             */
            private Integer triggerMessages = 160;
            /**
             * 压缩后原样保留的近期原文 Token 预算（估算值），按整轮保留，最近一轮始终保留
             */
            private Integer keepTokens = 10000;
            /**
             * 压缩后原样保留的近期原文条数上限
             */
            private Integer keepMessages = 80;
            /**
             * 单次摘要调用的输入 Token 上限（估算值）：系统指令、已有摘要、待整理的对话都计入；超出时缩短本次覆盖的上界，不跳过任何一轮
             */
            private Integer inputMaxTokens = 16000;
            /**
             * 单次摘要调用的输出 Token 上限：对话模型配置的上限更小时取更小的
             */
            private Integer outputMaxTokens = 1024;
            /**
             * 摘要正文的最大长度（字符），超出截断；要求模型控制的字数取它与输出 Token 上限中较小的
             */
            private Integer summaryMaxLength = 3000;
            /**
             * 单次摘要调用的超时，单位：毫秒；超时按摘要失败处理
             */
            private Long timeoutMs = 60000L;

        }

        @Data
        public static class Tool {

            /**
             * 每条回复的工具调用上限，达到后拒绝继续调用，由模型基于已有结果收尾
             */
            private Integer maxCallsPerReply = 20;
            /**
             * knowledge_search 每条回复的调用上限
             */
            private Integer knowledgeSearchMaxCalls = 3;
            /**
             * 工具结果返回给模型的最大字符数，超出截断并保留来源
             */
            private Integer resultMaxLength = 8000;
            /**
             * 是否提供 ask_question：向用户提问，回答后按原 tool call 续接
             */
            private Boolean askQuestionEnabled = true;
            /**
             * 是否提供 todo_write：维护本条回复的任务清单
             */
            private Boolean taskEnabled = true;
            /**
             * Agent 挂载的工作流：每次调用等待运行结束的最长秒数，超时后停止这次运行
             */
            private Integer workflowTimeoutSeconds = 300;

        }

        /**
         * 子 Agent 的配置：call_agent 不单独限制次数、并发与超时，沿用每条回复的工具调用上限与生成超时
         */
        @Data
        public static class SubAgent {

            /**
             * 最大嵌套深度：用户会话为第 0 层，达到后不再提供 call_agent
             */
            private Integer maxDepth = 5;
            /**
             * 子 Agent 结果返回给上层模型的最大字符数，超出截断；完整结果保留在子会话
             */
            private Integer resultMaxLength = 8000;
            /**
             * 根会话因后台通知自动续轮的连续上限：自上一条用户消息起达到后不再自动续轮，通知仍保留到下一轮
             */
            private Integer maxConsecutiveWakes = 5;

        }

    }

    @Data
    public static class Mcp {

        /**
         * 是否允许本地进程（STDIO）MCP；默认关闭，仅平台管理员开启
         */
        private Boolean stdioEnabled = false;
        /**
         * 连接失败后的短期跳过时长，单位：秒
         */
        private Integer failureSkipSeconds = 45;
        /**
         * 工具数量达到该阈值时，改为 Tool Search 按需检索工具
         */
        private Integer toolSearchThreshold = 10;
        /**
         * MCP 配置（地址、请求头、命令、参数、环境变量）里 ${NAME} 占位符允许引用的变量名前缀；
         * 限制前缀，避免用户通过占位符读取数据库密码等服务端其他配置
         */
        private List<String> placeholderPrefixes = new ArrayList<>(Arrays.asList("MCP_"));
        /**
         * 工具调用结果返回给模型的最大字符数，超出截断
         */
        private Integer maxResultLength = 100_000;
        /**
         * 单次请求超时时间上限，单位：毫秒
         */
        private Long maxRequestTimeoutMs = 600_000L;

    }

    @Data
    public static class CustomTool {

        /**
         * 是否允许 Groovy 脚本（自定义工具、自定义 Hook）；默认关闭，仅平台管理员开启。
         * Groovy 脚本与宿主同一个 JVM、没有隔离
         */
        private Boolean groovyEnabled = false;
        /**
         * 是否允许 JavaScript 脚本（自定义工具）；默认开启。
         * JavaScript 在 Rhino 中解释执行，只做 JSON 数据转换，不能访问 Java 类、文件、网络
         */
        private Boolean javascriptEnabled = true;
        /**
         * 单次脚本执行的超时时间，单位：秒
         */
        private Integer timeoutSeconds = 30;
        /**
         * 工具结果返回给模型的最大字符数，超出截断
         */
        private Integer maxResultLength = 65536;

    }

    @Data
    public static class Memory {

        /**
         * 默认记忆正文最大长度（字符）
         */
        public static final int DEFAULT_MAX_LENGTH = 2000;

        /**
         * 记忆正文最大长度（字符）：用户编辑、管理端编辑超出时拒绝；自动归档生成的记忆超出时截断
         */
        private Integer maxLength = DEFAULT_MAX_LENGTH;

    }

    @Data
    public static class Knowledge {

        /**
         * 文档处理超时：处理中的文档超过该时长没有更新（例如服务重启导致任务丢失），不再视为处理中，允许重试、删除
         *
         * 处理流程在解析、分段、图片 OCR、向量化各阶段开始前都会刷新更新时间（心跳），所以长耗时的 Docling 解析不会被误判为丢失
         */
        @NotNull(message = "文档处理超时不能为空")
        private Duration documentProcessTimeout = Duration.ofMinutes(30);

        /**
         * Docling 独立解析服务
         */
        @Valid
        private Docling docling = new Docling();
        /**
         * 文档图片
         */
        @Valid
        private Image image = new Image();
        /**
         * Elasticsearch 全文检索
         */
        @Valid
        private Elasticsearch elasticsearch = new Elasticsearch();
        /**
         * 向量存储：默认本地文件，可选 Redis Stack、Qdrant、Milvus
         */
        @Valid
        private VectorStore vectorStore = new VectorStore();

        @Data
        public static class Docling {

            /**
             * 总开关；关闭时 Docling 引擎不可选
             */
            private Boolean enabled = false;
            /**
             * docling-serve 地址，开启时必填
             */
            @NotEmpty(message = "Docling 地址不能为空")
            private String url = "http://localhost:5001";
            /**
             * API Key，可空；非空时每个请求带 X-Api-Key 头。只来自部署配置（环境变量 / Secret），不入库、不写日志、不返回前端
             */
            private String apiKey;
            /**
             * 连接超时：所有请求建立连接
             */
            @NotNull(message = "Docling 连接超时不能为空")
            private Duration connectTimeout = Duration.ofSeconds(5);
            /**
             * 读取超时：提交、轮询、取结果的单个请求
             */
            @NotNull(message = "Docling 读取超时不能为空")
            private Duration readTimeout = Duration.ofSeconds(30);
            /**
             * 健康检查的读取超时：/health、/ready、/version
             */
            @NotNull(message = "Docling 健康检查读取超时不能为空")
            private Duration healthReadTimeout = Duration.ofSeconds(3);
            /**
             * 任务总超时：从提交到取回结果
             */
            @NotNull(message = "Docling 任务总超时不能为空")
            private Duration timeout = Duration.ofMinutes(5);
            /**
             * 同时提交给 Docling 的文档数
             */
            @NotNull(message = "Docling 并发数不能为空")
            @Min(value = 1, message = "Docling 并发数不能小于 1")
            private Integer concurrency = 3;
            /**
             * PDF 解析后端；为空时不传，使用所部署 docling-serve 版本的默认后端
             */
            private String pdfBackend;
            /**
             * OCR 语言代码，仅扫描页 OCR 开启时发送；取决于所部署的 OCR 引擎（例如 EasyOCR 的 ch_sim、en）
             */
            private List<String> ocrLang = new ArrayList<>(Arrays.asList("ch_sim", "en"));

        }

        @Data
        public static class Image {

            /**
             * 单份文档保存图片数上限
             */
            @NotNull(message = "文档图片数上限不能为空")
            @Min(value = 1, message = "文档图片数上限不能小于 1")
            private Integer maxCount = 100;
            /**
             * 单张图片最大字节数，默认 10 MB
             */
            @NotNull(message = "单张图片最大字节数不能为空")
            @Min(value = 1, message = "单张图片最大字节数不能小于 1")
            private Long maxBytes = 10L * 1024 * 1024;

        }

        @Data
        public static class Elasticsearch {

            /**
             * 总开关；关闭时全文与混合检索不可用
             */
            private Boolean enabled = false;
            /**
             * ES 地址，多个用逗号分隔，仅使用第一个可达的
             */
            @NotEmpty(message = "Elasticsearch 地址不能为空")
            private String uris = "http://127.0.0.1:9200";
            /**
             * 用户名，可空；非空时使用 Basic 认证
             */
            private String username;
            /**
             * 密码
             */
            private String password;
            /**
             * 索引名前缀；实际索引为 {indexPrefix}_chunk，全部知识库共用一个索引，按 tenant_id + knowledge_id 过滤隔离
             */
            @NotEmpty(message = "Elasticsearch 索引名前缀不能为空")
            private String indexPrefix = "yudao_ai_knowledge";
            /**
             * 分词器：AUTO 优先 ik（已安装 analysis-ik 插件时）否则 standard；也可强制 IK、STANDARD
             */
            @NotEmpty(message = "Elasticsearch 分词器不能为空")
            private String analyzer = "AUTO";
            /**
             * 连接超时
             */
            @NotNull(message = "Elasticsearch 连接超时不能为空")
            private Duration connectTimeout = Duration.ofSeconds(3);
            /**
             * 读取超时：单个请求
             */
            @NotNull(message = "Elasticsearch 读取超时不能为空")
            private Duration readTimeout = Duration.ofSeconds(10);
            /**
             * 创建索引时的主分片数
             */
            @NotNull(message = "Elasticsearch 主分片数不能为空")
            @Min(value = 1, message = "Elasticsearch 主分片数不能小于 1")
            private Integer shards = 1;
            /**
             * 创建索引时的副本数
             */
            @NotNull(message = "Elasticsearch 副本数不能为空")
            @Min(value = 0, message = "Elasticsearch 副本数不能小于 0")
            private Integer replicas = 0;

        }

        /**
         * 向量存储
         *
         * 每个向量模型一个集合（Redis 为索引），名称为 {collectionPrefix}_{模型编号}_{平台}_{型号}，非字母数字替换为下划线：
         * 不同模型、不同维度的向量互不混用；集合在首次写入时按向量维度创建。检索按元数据等值过滤，由向量库在服务端执行
         */
        @Data
        public static class VectorStore {

            /**
             * 类型；默认 SIMPLE，即本地文件（~/vector_store），仅适合本地测试、小数据量
             */
            @NotNull(message = "向量存储类型不能为空")
            private VectorStoreType type = VectorStoreType.SIMPLE;
            /**
             * 集合（索引）名前缀
             */
            @NotEmpty(message = "向量存储集合名前缀不能为空")
            private String collectionPrefix = "yudao_ai_knowledge";

            /**
             * Redis Stack（需要 RediSearch 模块），数据以 HASH 存储，key 为 {索引名}:{文档编号}
             */
            @Valid
            private Redis redis = new Redis();
            /**
             * Qdrant，使用 gRPC 端口
             */
            @Valid
            private Qdrant qdrant = new Qdrant();
            /**
             * Milvus
             */
            @Valid
            private Milvus milvus = new Milvus();

            @Data
            public static class Redis {

                @NotEmpty(message = "Redis 向量存储地址不能为空")
                private String host = "localhost";
                @NotNull(message = "Redis 向量存储端口不能为空")
                private Integer port = 6379;
                /**
                 * 用户名，可空
                 */
                private String username;
                /**
                 * 密码，可空
                 */
                private String password;

            }

            @Data
            public static class Qdrant {

                @NotEmpty(message = "Qdrant 地址不能为空")
                private String host = "localhost";
                /**
                 * gRPC 端口
                 */
                @NotNull(message = "Qdrant 端口不能为空")
                private Integer port = 6334;
                /**
                 * API Key，可空
                 */
                private String apiKey;
                /**
                 * 是否使用 TLS
                 */
                private Boolean useTls = false;

            }

            @Data
            public static class Milvus {

                @NotEmpty(message = "Milvus 地址不能为空")
                private String host = "localhost";
                @NotNull(message = "Milvus 端口不能为空")
                private Integer port = 19530;
                /**
                 * 用户名，可空；开启鉴权时填写
                 */
                private String username;
                /**
                 * 密码，可空
                 */
                private String password;
                /**
                 * 数据库名
                 */
                @NotEmpty(message = "Milvus 数据库名不能为空")
                private String databaseName = "default";

            }

        }

        /**
         * 向量存储类型
         */
        public enum VectorStoreType {

            /**
             * 本地文件
             */
            SIMPLE,
            /**
             * Redis Stack
             */
            REDIS,
            QDRANT,
            MILVUS

        }

    }

}
