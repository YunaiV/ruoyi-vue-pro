package cn.iocoder.yudao.module.ai1.dal.dataobject.workflow;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.Jackson3TypeHandler;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * AI 工作流运行 DO
 *
 * 每次调试、运行都插入一条：草稿调试把请求中的图整份保存到 {@link #graph}，正式运行只记录 {@link #version}；
 * 之后修改、重新发布工作流都不影响已创建的运行。本次运行的图统一通过 AiWorkflowRunService#getWorkflowRunGraph 读取
 *
 * @author 芋道源码
 */
@TableName(value = "ai1_workflow_run", autoResultMap = true)
@KeySequence("ai1_workflow_run_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Accessors(chain = true)
public class AiWorkflowRunDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 工作流编号
     *
     * 关联 {@link AiWorkflowDO#getId()}
     */
    private Long workflowId;
    /**
     * 版本号：正式运行使用的工作流版本；为空表示草稿调试
     *
     * 关联 {@link AiWorkflowVersionDO#getVersion()}
     */
    private Integer version;
    /**
     * 图 JSON：只在草稿调试时保存请求中的画布；正式运行为空，运行图按 {@link #version} 读取 {@link AiWorkflowVersionDO#getGraph()}
     */
    private String graph;
    /**
     * 状态
     *
     * 枚举 {@link AiWorkflowRunStatusEnum}
     */
    private Integer status;
    /**
     * 触发用户编号，即触发本次运行的系统用户；显式保存，用于用量归属并保留历史
     *
     * 关联 {@link AdminUserRespDTO#getId()}
     */
    private Long userId;
    /**
     * 调用参数
     */
    @TableField(typeHandler = Jackson3TypeHandler.class)
    private Map<String, Object> inputs;
    /**
     * 结束节点输出，仅成功时有值
     */
    @TableField(typeHandler = Jackson3TypeHandler.class)
    private Map<String, Object> outputs;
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
    private Long duration;
    /**
     * 检查点 JSON：执行在人工确认节点前挂起时，在改为等待确认、插入等待确认的节点运行的同一事务中写入最新一个检查点
     * （AiWorkflowRunService#waitWorkflowRun）；恢复执行领取时按内容条件清空，停止、等待确认超时时一并清空
     */
    private String checkpoint;

}
