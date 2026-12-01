package cn.iocoder.yudao.module.ai1.dal.dataobject.agent;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.type.LongListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.mcp.AiMcpDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai1.enums.DictTypeConstants;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.*;

import java.util.List;

/**
 * AI Agent DO
 *
 * @author 芋道源码
 */
@TableName(value = "ai1_agent", autoResultMap = true)
@KeySequence("ai1_agent_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiAgentDO extends TenantBaseDO {

    /**
     * 预设问题的最大数量
     */
    public static final int PRESET_QUESTION_MAX_COUNT = 5;

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 内置 Agent 标识，例如说 default；同租户唯一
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
     * 关联 AdminUserDO 的 id 编号；创建时取登录用户，管理员上架不改变归属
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
     * 默认供应商编号
     *
     * 关联 {@link AiModelProviderDO#getId()}
     */
    private Long providerId;
    /**
     * 默认模型编号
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
    @TableField(typeHandler = JacksonTypeHandler.class)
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

}
