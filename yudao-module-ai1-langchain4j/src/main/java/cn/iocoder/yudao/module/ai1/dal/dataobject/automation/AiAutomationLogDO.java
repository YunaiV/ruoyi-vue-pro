package cn.iocoder.yudao.module.ai1.dal.dataobject.automation;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationLogStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationTriggerModeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * AI 定时任务执行记录 DO
 *
 * @author 芋道源码
 */
@TableName("ai1_automation_log")
@KeySequence("ai1_automation_log_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiAutomationLogDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 定时任务编号
     *
     * 关联 {@link AiAutomationDO#getId()}
     */
    private Long automationId;
    /**
     * 触发方式
     *
     * 枚举 {@link AiAutomationTriggerModeEnum}
     */
    private Integer triggerMode;
    /**
     * 执行状态
     *
     * 枚举 {@link AiAutomationLogStatusEnum}
     */
    private Integer status;
    /**
     * 生成的会话编号：目标为 Agent 时
     *
     * 关联 {@link AiSessionDO#getId()}
     */
    private Long refSessionId;
    /**
     * 生成的运行编号：目标为工作流时
     *
     * 关联 {@link AiWorkflowRunDO#getId()}
     */
    private Long refWorkflowRunId;
    /**
     * 输出摘要
     *
     * Agent 为最终回复；工作流为输出的 JSON；通知推送失败时，失败原因追加在末尾
     */
    private String outputSummary;
    /**
     * 失败原因
     */
    private String errorMessage;
    /**
     * 开始时间
     */
    private LocalDateTime startTime;
    /**
     * 结束时间
     */
    private LocalDateTime endTime;
    /**
     * 耗时，单位：毫秒
     */
    private Long durationMs;

}
