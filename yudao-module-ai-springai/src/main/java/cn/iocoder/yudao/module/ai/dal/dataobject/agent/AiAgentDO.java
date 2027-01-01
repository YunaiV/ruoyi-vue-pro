package cn.iocoder.yudao.module.ai.dal.dataobject.agent;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.type.LongListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.hook.AiHookDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.mcp.AiMcpDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.safety.AiSensitiveWordConfigDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai.enums.DictTypeConstants;
import cn.iocoder.yudao.module.ai.enums.agent.AiA2aTypeEnum;
import cn.iocoder.yudao.module.ai.enums.agent.AiAgentModeEnum;
import cn.iocoder.yudao.module.ai.enums.agent.AiToolChoiceStrategyEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.Jackson3TypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * AI Agent DO：Agent 的归属、模型参数、能力挂载与运行配置
 *
 * @author 芋道源码
 */
@TableName(value = "ai_agent", autoResultMap = true)
@KeySequence("ai_agent_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiAgentDO extends TenantBaseDO {

    /**
     * 预设问题的最大数量
     */
    public static final int PRESET_QUESTION_MAX_COUNT = 5;

    /**
     * 默认的版本号
     */
    public static final String VERSION_DEFAULT = "1.0.0";
    /**
     * 默认的最大迭代轮数
     */
    public static final int MAX_ITERATIONS_DEFAULT = 10;

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 内置 Agent 标识，例如说 default
     *
     * 只由初始化 SQL 写入，普通 Agent 为空，创建、更新不修改
     */
    private String code;
    /**
     * 名称
     */
    private String name;
    /**
     * 描述
     */
    private String description;
    /**
     * 头像
     */
    private String avatar;
    /**
     * 分类
     *
     * 字典 {@link DictTypeConstants#AI_AGENT_CATEGORY}，0 为通用
     */
    private Integer category;
    /**
     * 排序
     */
    private Integer sort;
    /**
     * 所属用户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO#getId()}；创建时取登录用户，管理员上架不改变归属
     */
    private Long userId;
    /**
     * 是否公开到市场
     *
     * 只有公开且启用的 Agent 出现在市场；私有 Agent 仅所属用户可见
     */
    private Boolean publicStatus;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;

    // ========== 模型与行为 ==========

    /**
     * 系统指令
     */
    private String systemPrompt;
    /**
     * 默认供应商编号；远端 A2A 的 Agent 可为空
     *
     * 关联 {@link AiModelProviderDO#getId()}
     */
    private Long providerId;
    /**
     * 默认模型编号；远端 A2A 的 Agent 可为空
     *
     * 关联 {@link AiModelDO#getId()}，必须属于 {@link #providerId}
     */
    private Long modelId;
    /**
     * 温度参数，为空时使用模型配置
     */
    private Double temperature;
    /**
     * 单条回复的最大 Token 数，为空时使用模型配置
     */
    private Integer maxTokens;

    // ========== 对话开场 ==========

    /**
     * 欢迎语，新会话空态展示；为空表示不显示
     */
    private String welcomeMessage;
    /**
     * 预设问题，新会话空态的快捷问题，最多 {@link #PRESET_QUESTION_MAX_COUNT} 条
     */
    @TableField(typeHandler = Jackson3TypeHandler.class)
    private List<String> presetQuestions;

    // ========== 能力挂载 ==========

    /**
     * 是否启用 Skills：关闭时保留绑定，运行时不挂载 read_skill
     */
    private Boolean skillEnabled;
    /**
     * Skills 编号集合
     *
     * 关联 {@link AiSkillDO#getId()}
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> skillIds;
    /**
     * 是否启用 MCP：关闭时保留绑定，运行时不挂载
     */
    private Boolean mcpEnabled;
    /**
     * MCP 编号集合
     *
     * 关联 {@link AiMcpDO#getId()}
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> mcpIds;
    /**
     * 是否启用工具：关闭时保留绑定，运行时不挂载
     */
    private Boolean toolEnabled;
    /**
     * 工具编号集合
     *
     * 关联 {@link cn.iocoder.yudao.module.ai.dal.dataobject.tool.AiToolDO#getId()}
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> toolIds;
    /**
     * 是否启用工作流：关闭时保留绑定，运行时不挂载
     */
    private Boolean workflowEnabled;
    /**
     * 工作流编号集合：已发布的工作流挂载为可调用的工具
     *
     * 关联 {@link cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowDO#getId()}
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> workflowIds;
    /**
     * 是否启用知识库：控制是否注册 knowledge_search 工具
     */
    private Boolean knowledgeEnabled;
    /**
     * 知识库编号集合
     *
     * 关联 {@link AiKnowledgeDO#getId()}
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> knowledgeBaseIds;
    /**
     * 是否启用联网搜索：开启后对话输入框显示联网按钮，按钮决定本轮是否提供 web_search、web_fetch
     */
    private Boolean webSearchEnabled;
    /**
     * 是否开启长期记忆：开启后对话时注入记忆，并由 Job 归档已完成的消息
     */
    private Boolean memoryEnabled;
    /**
     * 是否启用子 Agent：开启后对话时注册 call_agent 工具，委派任务给 {@link #subAgentIds}
     */
    private Boolean subAgentEnabled;
    /**
     * 子 Agent 编号集合
     *
     * 关联 {@link AiAgentDO#getId()}；运行时只保留当前用户可用的 Agent
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> subAgentIds;
    /**
     * 沙箱配置编号：为空表示无沙箱（默认），技能走 read_skill；非空时执行前确保本会话的容器就绪，并挂载容器内执行的 Shell 工具
     *
     * 关联 {@link AiSandboxConfigDO#getId()}
     */
    private Long sandboxConfigId;
    /**
     * 是否开启敏感词过滤
     */
    private Boolean sensitiveFilterEnabled;
    /**
     * 敏感词配置编号：开启敏感词过滤时必填；关闭时保留已选的配置，运行时只按开关决定是否过滤
     *
     * 关联 {@link AiSensitiveWordConfigDO#getId()}
     */
    private Long sensitiveWordConfigId;
    /**
     * Hook 编号数组：按选择顺序执行；已停用、已删除的 Hook 运行时跳过
     *
     * 关联 {@link AiHookDO#getId()}
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> hookIds;
    /**
     * 版本号，例如 1.0.0；只用于展示与人工维护，不做版本快照
     */
    private String version;
    /**
     * 最大迭代轮数：一条回复里工具循环的轮数上限，一轮是模型的一次工具调用请求及其执行；
     * 超出后工具不再执行，由模型基于已有结果收尾
     */
    private Integer maxIterations;
    /**
     * 是否在对话里展示工具调用的入参与结果
     */
    private Boolean showToolProcess;
    /**
     * 工具选择策略：作用于本条回复的每次模型请求
     *
     * 枚举 {@link AiToolChoiceStrategyEnum}
     */
    private Integer toolChoiceStrategy;
    /**
     * 指定的工具名称（模型看到的函数名）：工具选择策略为「指定工具」时必填，只能是已选用的工具；其它策略为空
     */
    private String toolChoiceName;
    /**
     * 是否启用任务：提供 todo_write，把复杂任务拆成任务清单逐项推进
     */
    private Boolean taskEnabled;
    /**
     * 是否启用向用户提问：提供 ask_question
     */
    private Boolean askQuestionEnabled;
    /**
     * 是否启用上下文压缩
     */
    private Boolean compactionEnabled;
    /**
     * 上下文压缩参数：为空或缺省的项沿用全局配置 yudao.ai.session.compaction
     */
    @TableField(typeHandler = Jackson3TypeHandler.class)
    private CompactionConfig compactionConfig;
    /**
     * Agent 类型
     *
     * 枚举 {@link AiAgentModeEnum}
     */
    private Integer agentMode;
    /**
     * 远端 A2A 的连接配置：Agent 类型为远端 A2A 时必填，否则为空
     */
    @TableField(typeHandler = Jackson3TypeHandler.class)
    private A2aConfig a2aConfig;

    /**
     * 上下文压缩参数：四项都可以不填；0 表示自动，Token 数按模型的上下文窗口计算，消息条数不限制
     */
    @Data
    public static class CompactionConfig {

        /**
         * Token 数的上限
         */
        public static final int TOKENS_MAX = 2000000;
        /**
         * 消息条数的上限
         */
        public static final int MESSAGES_MAX = 10000;

        /**
         * 主动压缩的 Token 阈值（估算值）
         */
        private Integer triggerTokens;
        /**
         * 主动压缩的消息条数阈值
         */
        private Integer triggerMessages;
        /**
         * 压缩后原样保留的近期原文 Token 预算（估算值）
         */
        private Integer keepTokens;
        /**
         * 压缩后原样保留的近期原文条数上限
         */
        private Integer keepMessages;

    }

    /**
     * 远端 A2A 的连接配置：按连接方式，只使用其中一组
     */
    @Data
    public static class A2aConfig {

        /**
         * 默认的 Agent Card 路径
         */
        public static final String RELATIVE_CARD_PATH_DEFAULT = "/.well-known/agent-card.json";

        /**
         * 连接方式
         *
         * 枚举 {@link AiA2aTypeEnum}
         */
        private Integer type;
        /**
         * 远端 Agent 的名称：Nacos 注册中心按它查找；Well-Known 地址只用于展示
         */
        private String agentName;

        // ========== Well-Known 地址 ==========

        /**
         * 服务地址
         */
        private String baseUrl;
        /**
         * Agent Card 路径：接在服务地址之后，以 / 开头
         */
        private String relativeCardPath;
        /**
         * 鉴权请求头：读取 Agent Card、发送消息时都带上
         */
        private Map<String, String> authHeaders;

        // ========== Nacos 注册中心 ==========

        /**
         * Nacos 连接参数，例如 serverAddr、namespace、username、password
         */
        private Map<String, String> nacosProperties;

    }

}
