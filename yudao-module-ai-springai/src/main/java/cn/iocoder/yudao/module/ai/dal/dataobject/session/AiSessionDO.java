package cn.iocoder.yudao.module.ai.dal.dataobject.session;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.ToString;
import lombok.EqualsAndHashCode;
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
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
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
     * 是否置顶
     */
    private Boolean pinned;
    /**
     * 置顶时间
     */
    private LocalDateTime pinnedTime;

}
