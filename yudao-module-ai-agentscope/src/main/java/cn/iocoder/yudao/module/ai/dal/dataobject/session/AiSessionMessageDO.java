package cn.iocoder.yudao.module.ai.dal.dataobject.session;

import cn.iocoder.yudao.framework.mybatis.core.type.LongListTypeHandler;
import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessagePartTypeEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolConfirmStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchResponse;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.Jackson3TypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;
import java.util.Map;

/**
 * AI 会话消息 DO
 *
 * 1. 正文、思考、工具过程统一保存在 {@link #parts} 中，不再单独保存正文列与思考列
 * 2. 助手消息的编号同时作为 Redis 结果流标识，用于断线续传
 * 3. 上下文摘要也是一条消息：角色为 {@link AiSessionMessageRoleEnum#SUMMARY}，只在压缩成功后追加，之后不再修改；被摘要覆盖的原消息保留不动
 *
 * @author 芋道源码
 */
@TableName(value = "ai_session_message", autoResultMap = true)
@KeySequence("ai_session_message_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiSessionMessageDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 会话编号
     *
     * 关联 {@link AiSessionDO#getId()}
     */
    private Long sessionId;
    /**
     * 角色
     *
     * 枚举 {@link AiSessionMessageRoleEnum}
     */
    private String role;
    /**
     * 生成状态
     *
     * 枚举 {@link AiSessionMessageStatusEnum}
     */
    private Integer status;
    /**
     * 内容分块：按到达顺序保存正文、思考与工具调用
     */
    @TableField(typeHandler = Jackson3TypeHandler.class)
    private List<Part> parts;

    // ========== 附件与引用 ==========

    /**
     * 附件地址数组，仅用户消息
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> attachmentUrls;
    /**
     * 引用的知识库分块编号数组，由 knowledge_search 登记
     *
     * 关联 {@link AiKnowledgeChunkDO#getId()}
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> chunkIds;
    /**
     * 联网搜索的来源网页，由 web_search、web_fetch 登记
     */
    @TableField(typeHandler = Jackson3TypeHandler.class)
    private List<AiWebSearchResponse.WebPage> webSearchPages;

    // ========== 用户消息：本轮设置快照；助手消息：模型、请求与用量 ==========

    /**
     * 模型编号：用户消息为发送时解析的本轮模型，助手消息为实际使用的模型
     *
     * 关联 {@link AiModelDO#getId()}
     */
    private Long modelId;
    /**
     * 模型标识，冗余 {@link AiModelDO#getModel()}
     */
    private String model;
    /**
     * 本轮是否提供联网搜索，仅用户消息；为空时为没有快照的存量消息，按关闭处理
     */
    private Boolean webSearch;
    /**
     * 本轮思考档位，仅用户消息；为空时使用模型默认档位
     */
    private String reasoningLevel;
    /**
     * 请求编号，与 ai_request_log 的 request_id 一一对应
     */
    private String requestId;
    /**
     * 输入 Token 数，未知时为空
     */
    private Long inputTokens;
    /**
     * 输出 Token 数，未知时为空
     */
    private Long outputTokens;
    /**
     * 合计 Token 数：输入、输出都已知时才记录
     */
    private Long totalTokens;

    /**
     * 内容分块
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Part {

        /**
         * 消息内编号，例如说 p1、p2，不复用
         */
        private String id;
        /**
         * 类型
         *
         * 枚举 {@link AiSessionMessagePartTypeEnum}
         */
        private String type;
        /**
         * 文本，仅 text、reasoning 使用
         */
        private String text;
        /**
         * 工具调用，仅 tool 使用
         */
        private ToolCall toolCall;
        /**
         * 上下文压缩，仅 compaction 使用
         */
        private Compaction compaction;
        /**
         * 后台子 Agent 的结束通知，仅 notice 使用
         */
        private Notice notice;

    }

    /**
     * 后台子 Agent 的结束通知：记录本轮读到的子会话结果，供展示与历史回放
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Notice {

        /**
         * 子会话编号
         *
         * 关联 {@link AiSessionDO#getId()}
         */
        private Long sessionId;
        /**
         * 子会话的 assistant 消息编号
         */
        private Long messageId;
        /**
         * 发起 call_agent 的 tool call id
         */
        private String toolCallId;
        /**
         * 子 Agent 编号
         */
        private Long agentId;
        /**
         * 子 Agent 名称
         */
        private String agentName;
        /**
         * 任务描述
         */
        private String description;
        /**
         * 子会话 assistant 消息的终态
         *
         * 枚举 {@link AiSessionMessageStatusEnum}
         */
        private Integer status;
        /**
         * 发给模型的结果文本，有上限
         */
        private String text;

    }

    /**
     * 上下文压缩的记录：只存在于摘要消息上
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Compaction {

        /**
         * 触发方式
         *
         * 枚举 {@link cn.iocoder.yudao.module.ai.enums.session.AiSessionCompactionTriggerEnum}
         */
        private String trigger;
        /**
         * 覆盖边界：本摘要已代表到哪条消息（含）；发给模型的原文从它之后开始
         *
         * 注意：摘要消息自身的编号不是覆盖边界
         */
        private Long coveredThroughMessageId;
        /**
         * 生成本摘要时所依据的上一条摘要编号；没有时为 0
         */
        private Long baseSummaryMessageId;

    }

    /**
     * 工具调用的展示数据：已脱敏、有上限，不能用来回放模型的工具历史
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ToolCall {

        /**
         * 工具名，例如说 read_skill、knowledge_search、web_search、MCP 工具名
         */
        private String name;
        /**
         * 展示标题，为空时前端显示 name
         */
        private String title;
        /**
         * 状态
         *
         * 枚举 {@link AiSessionMessageToolStatusEnum}
         */
        private Integer status;
        /**
         * 入参：脱敏、有上限，始终是合法的 JSON 对象
         */
        private Map<String, Object> input;
        /**
         * 结果，仅成功时有值，有上限
         */
        private String output;
        /**
         * 错误信息，仅失败时有值
         */
        private String error;
        /**
         * 开始时间，毫秒时间戳
         */
        private Long startTime;
        /**
         * 结束时间，毫秒时间戳；结果未知时为空
         */
        private Long endTime;
        /**
         * 确认状态，只有调用前需要用户确认的工具才有值
         *
         * 枚举 {@link AiSessionMessageToolConfirmStatusEnum}
         */
        private Integer confirmStatus;

        // ========== 结构化数据：不经入参、结果的通用裁剪，各自有长度预算 ==========

        /**
         * 提问，或调用前的用户确认：ask_question、调用前需要用户确认的工具使用
         */
        private Ask ask;
        /**
         * 任务清单的快照，仅 todo_write 使用
         */
        private List<Todo> todos;
        /**
         * 子 Agent 的调用，仅 call_agent 使用
         */
        private SubAgent subAgent;

    }

    /**
     * call_agent 的子会话：用于下钻、停止；状态与 Token 在读取时按子会话补齐
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SubAgent {

        /**
         * 子会话编号
         *
         * 关联 {@link AiSessionDO#getId()}
         */
        private Long sessionId;
        /**
         * 子会话的 assistant 消息编号
         *
         * 关联 {@link AiSessionMessageDO#getId()}
         */
        private Long messageId;
        /**
         * 子 Agent 编号
         *
         * 关联 {@link cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO#getId()}
         */
        private Long agentId;
        /**
         * 子 Agent 名称
         *
         * 冗余 {@link cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO#getName()}：调用时的名称，Agent 改名、删除后仍按它展示
         */
        private String agentName;
        /**
         * 是否后台执行
         */
        private Boolean background;

        // ========== 非存储字段 ==========

        /**
         * 子会话 assistant 消息的状态
         *
         * 非存储字段：读取时按子会话补齐，见 AiSessionMessageServiceImpl#fillSubAgentList
         *
         * 枚举 {@link AiSessionMessageStatusEnum}
         */
        private Integer status;
        /**
         * 子会话消耗的 Token 数
         *
         * 非存储字段：读取时按子会话补齐，见 AiSessionMessageServiceImpl#fillSubAgentList
         */
        private Long totalTokens;

    }

    /**
     * 需要用户处理后才能继续的工具调用：ask_question 的提问（题目与回答），或调用前需要用户确认的工具（{@link #confirm}）
     *
     * 1. 登记后本轮回复结束，暂停状态随分块保存在库里；用户回答、确认后，另起续接占位按原 tool call 继续
     * 2. 原始调用（toolCallId、toolName、arguments）来自模型响应，用于续接时按原 tool call 回放，不能用分块编号代替
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Ask {

        /**
         * 模型给出的工具调用编号
         */
        private String toolCallId;
        /**
         * 模型调用的工具名
         */
        private String toolName;
        /**
         * 模型给出的原始入参（JSON 字符串）
         */
        private String arguments;
        /**
         * 题目
         */
        private List<AskQuestion> questions;
        /**
         * 回答，与 {@link #questions} 一一对应
         *
         * 为空时待回答；非空时已回答，不再改写
         */
        private List<AskAnswer> answers;
        /**
         * 回答、确认的时间，毫秒时间戳
         */
        private Long answerTime;
        /**
         * 续接的助手消息编号：回答、确认时创建，投递失败后按它恢复同一占位
         */
        private Long continuationMessageId;

        // ========== 工具调用前的用户确认：没有题目与回答 ==========

        /**
         * 是否为工具调用前的用户确认
         */
        private Boolean confirm;
        /**
         * 用户的决定：为空时待确认，true 已允许，false 已拒绝；决定后不再改写
         */
        private Boolean approved;
        /**
         * 已允许的工具开始执行的时间，毫秒时间戳：续接任务执行工具之前写入，同一次调用至多执行一次
         */
        private Long executeTime;
        /**
         * 已允许的工具返回给模型的结果，执行失败时是错误说明：续接与之后的历史回放按它还原，不重复执行
         *
         * 仅服务端使用：下发前端、结果流前去掉，见 AiAskQuestionUtils#removeResponsesItems；不参与 toString，不写日志
         */
        @ToString.Exclude
        private String result;

        // TODO @yunai：看看后续还有什么好的办法。
        /**
         * 本次生成中 OpenAI Responses 的输出项：按原顺序保存提问之前已执行完的工具批次（正文、工具调用及其结果、之后读到的通知位置），
         * 最后是发起提问的原始调用；发起提问那次模型响应的正文取消息的正文分块，不重复保存
         *
         * 1. 只在 Responses 路由（OpenAI 官方端点、Azure v1 接口地址，store=false）、且之前有执行完的工具批次时保存；其它平台为空
         * 2. 回答后续接时，同一模型仍走 Responses 才按原输出项回放，不丢之前的工具结果；其它情况按原始调用回放
         * 3. 不保存 reasoning：AgentScope 扩展暂不能完整取得加密 reasoning，见 OpenAiResponsesDelegateChatModel 的 TODO
         * 4. 仅服务端使用：下发前端、结果流前去掉，见 AiAskQuestionUtils#removeResponsesItems；不参与 toString，不写日志
         */
        @ToString.Exclude
        private List<ResponsesItem> responsesItems;

    }

    /**
     * OpenAI Responses 的单个输出项：回放时还原为 AgentScope 的消息分块，由扩展转换为 Responses 的 input item
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ResponsesItem {

        /**
         * 类型：text、tool_call、tool_result、notice，见 AiAskQuestionUtils 的 RESPONSES_ITEM_* 常量；reasoning 暂不保存
         */
        private String type;
        /**
         * reasoning 的原文（OpenAI 型号一般不返回），或 text 的正文
         */
        private String text;
        /**
         * reasoning 的摘要
         */
        private String summary;
        /**
         * reasoning 的加密内容（encrypted_content）
         */
        @ToString.Exclude
        private String encryptedContent;
        /**
         * 输出项属性：itemId、itemStatus、phase 等，与 Spring AI 的分块属性一致
         */
        private Map<String, String> attributes;
        /**
         * tool_call、tool_result 的调用编号（call_id）
         */
        private String toolCallId;
        /**
         * tool_call、tool_result 的工具名
         */
        private String toolName;
        /**
         * tool_call 的原始入参（JSON 字符串）
         */
        private String arguments;
        /**
         * tool_result 的工具结果：模型实际收到的内容
         */
        private String result;

    }

    /**
     * ask_question 的单个题目
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AskQuestion {

        /**
         * 题目
         */
        private String question;
        /**
         * 简短标签
         */
        private String header;
        /**
         * 选项
         */
        private List<AskOption> options;
        /**
         * 是否多选
         */
        private Boolean multiSelect;

    }

    /**
     * ask_question 的选项
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AskOption {

        /**
         * 选项文字
         */
        private String label;
        /**
         * 选项说明
         */
        private String description;

    }

    /**
     * ask_question 的单题回答
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AskAnswer {

        /**
         * 选中的选项文字；单选时最多一项
         */
        private List<String> options;
        /**
         * 自由输入
         */
        private String text;
        /**
         * 是否明确跳过本题：为 true 时没有选项、自由输入
         */
        private Boolean skipped;

    }

    /**
     * todo_write 的任务项
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Todo {

        /**
         * 事项
         */
        private String content;
        /**
         * 进行中的描述
         */
        private String activeForm;
        /**
         * 状态
         *
         * 枚举 {@link cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageTodoStatusEnum}
         */
        private String status;

    }

}
