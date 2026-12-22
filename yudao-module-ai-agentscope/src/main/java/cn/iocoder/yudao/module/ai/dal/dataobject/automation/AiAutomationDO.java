package cn.iocoder.yudao.module.ai.dal.dataobject.automation;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.channel.AiChannelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai.enums.automation.AiAutomationLogStatusEnum;
import cn.iocoder.yudao.module.ai.enums.automation.AiAutomationTargetTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * AI 定时任务 DO
 *
 * 按 Cron 触发 Agent 或工作流，可选把结果推送到消息渠道
 *
 * @author 芋道源码
 */
@TableName("ai_automation")
@KeySequence("ai_automation_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiAutomationDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 任务名称
     */
    private String name;
    /**
     * 任务描述
     */
    private String description;
    /**
     * Cron 表达式
     */
    private String cronExpression;
    /**
     * 目标类型
     *
     * 枚举 {@link AiAutomationTargetTypeEnum}
     */
    private Integer targetType;
    /**
     * 目标编号
     *
     * 目标类型为 Agent 时，关联 {@link AiAgentDO#getId()}；为工作流时，关联 {@link AiWorkflowDO#getId()}
     */
    private Long targetId;
    /**
     * 触发输入
     *
     * Agent 为发送的消息文本；工作流为开始节点参数，JSON 对象
     */
    private String inputPayload;
    /**
     * 结果通知的消息渠道编号
     *
     * 关联 {@link AiChannelDO#getId()}；为空时不推送
     */
    private Long notifyChannelId;
    /**
     * 所属用户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO#getId()}；以该用户的身份执行
     */
    private Long userId;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}：0 运行中、1 已暂停
     */
    private Integer status;
    /**
     * 最近一次执行时间
     *
     * 调度 Job 以它为起点判断 Cron 是否到点，并用条件更新防止多实例重复触发
     */
    private LocalDateTime lastExecuteTime;
    /**
     * 最近一次执行状态
     *
     * 枚举 {@link AiAutomationLogStatusEnum}
     */
    private Integer lastExecuteStatus;

}
