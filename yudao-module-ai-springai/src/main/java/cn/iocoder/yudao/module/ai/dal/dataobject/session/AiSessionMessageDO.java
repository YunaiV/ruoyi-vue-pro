package cn.iocoder.yudao.module.ai.dal.dataobject.session;

import cn.iocoder.yudao.framework.mybatis.core.type.LongListTypeHandler;
import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessagePartTypeEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchResponse;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.EqualsAndHashCode;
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
 *
 * @author 芋道源码
 */
@TableName(value = "ai_session_message", autoResultMap = true)
@KeySequence("ai_session_message_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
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
    @TableField(typeHandler = JacksonTypeHandler.class)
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
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<AiWebSearchResponse.WebPage> webSearchPages;

    // ========== 助手消息：模型、请求与用量 ==========

    /**
     * 实际使用的模型编号
     *
     * 关联 {@link AiModelDO#getId()}
     */
    private Long modelId;
    /**
     * 实际使用的模型标识，冗余 {@link AiModelDO#getModel()}
     */
    private String model;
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

    }

}
