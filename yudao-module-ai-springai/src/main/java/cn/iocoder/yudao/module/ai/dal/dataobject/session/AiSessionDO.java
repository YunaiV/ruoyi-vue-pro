package cn.iocoder.yudao.module.ai.dal.dataobject.session;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxInstanceDO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionNoticeStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * AI 会话 DO
 *
 * 管理后台登录用户与 Agent 的一次会话
 *
 * @author 芋道源码
 */
@TableName("ai_session")
@KeySequence("ai_session_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiSessionDO extends TenantBaseDO {

    /**
     * 默认标题：首条消息发送后，自动替换为提问内容
     */
    public static final String TITLE_DEFAULT = "新会话";
    /**
     * 自动生成的会话标题最大长度：首条提问内容超出时截断
     */
    public static final int TITLE_MAX_LENGTH = 50;

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * Agent 编号
     *
     * 关联 {@link AiAgentDO#getId()}
     */
    private Long agentId;
    /**
     * 用户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO#getId()}
     */
    private Long userId;
    /**
     * 标题
     */
    private String title;
    /**
     * 会话模型编号
     *
     * 关联 {@link AiModelDO#getId()}；为空时使用 Agent 的默认模型。
     * 有值时按该模型关联的供应商路由，可跨供应商，只影响当前会话
     */
    private Long modelId;
    /**
     * 是否联网搜索：输入框的联网开关，默认关闭；发送时仍需 Agent 开启联网
     */
    private Boolean webSearch;
    /**
     * 思考档位：为空时使用模型默认档位；切换模型时清空
     */
    private String reasoningLevel;
    /**
     * 是否置顶
     */
    private Boolean pinned;
    /**
     * 置顶时间
     */
    private LocalDateTime pinnedTime;

    // ========== 子 Agent ==========

    /**
     * 父会话编号：为空表示用户创建的会话；有值表示 call_agent 创建的子会话，只读
     *
     * 关联 {@link AiSessionDO#getId()}
     */
    private Long parentSessionId;
    /**
     * 父消息编号：发起 call_agent 的 assistant 消息
     *
     * 关联 {@link AiSessionMessageDO#getId()}
     */
    private Long parentMessageId;
    /**
     * 父工具调用编号：发起 call_agent 的 tool call id
     */
    private String parentToolCallId;
    // TODO @yunai：后续想想，还有没更干净的设计。
    /**
     * 后台通知状态：为空表示同步子会话，结果是原工具结果
     *
     * 枚举 {@link AiSessionNoticeStatusEnum}
     */
    private Integer noticeStatus;

    // ========== 沙箱 ==========

    /**
     * 本会话绑定的沙箱配置编号：首次执行绑定沙箱的 Agent 时，取 Agent 当时的配置，与实例同一事务写入，之后不随 Agent 改配而改
     *
     * 关联 {@link AiSandboxConfigDO#getId()}；执行入口据此判断 Agent 是否已改配
     */
    private Long sandboxConfigId;
    /**
     * 本会话的沙箱实例编号：首次初始化时写入，容器回收、恢复都不改；会话删除且目录清理完成后置空
     *
     * 关联 {@link AiSandboxInstanceDO#getId()}
     */
    private Long sandboxInstanceId;

}
