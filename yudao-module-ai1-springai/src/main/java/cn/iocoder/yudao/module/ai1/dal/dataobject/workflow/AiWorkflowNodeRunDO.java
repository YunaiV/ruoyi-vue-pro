package cn.iocoder.yudao.module.ai1.dal.dataobject.workflow;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeRunStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.Jackson3TypeHandler;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * AI 工作流节点运行 DO
 *
 * 每个实际开始执行的节点插入一条；没有执行到的节点（条件未命中、运行已结束）不写记录。
 * 节点名称、类型不入库，按 {@link #nodeKey} 从本次运行的图中取
 *
 * @author 芋道源码
 */
@TableName(value = "ai1_workflow_node_run", autoResultMap = true)
@KeySequence("ai1_workflow_node_run_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
public class AiWorkflowNodeRunDO extends TenantBaseDO {

    /**
     * 循环外节点的轮次
     */
    public static final Integer ITERATION_INDEX_NONE = -1;

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 运行编号
     *
     * 关联 {@link AiWorkflowRunDO#getId()}
     */
    private Long runId;
    /**
     * 节点编号
     *
     * 没有关联表：先通过 {@link #runId} 找到运行记录，再对应其 {@link AiWorkflowRunDO#getGraph()} 中 nodes[].id
     */
    private String nodeKey;
    /**
     * 循环轮次，从 0 开始；循环外为 {@link #ITERATION_INDEX_NONE}
     */
    private Integer iterationIndex;
    /**
     * 状态
     *
     * 枚举 {@link AiWorkflowNodeRunStatusEnum}
     */
    private Integer status;
    /**
     * 解析引用后的输入，完整保存
     */
    @TableField(typeHandler = Jackson3TypeHandler.class)
    private Map<String, Object> inputs;
    /**
     * 输出，完整保存
     */
    @TableField(typeHandler = Jackson3TypeHandler.class)
    private Map<String, Object> outputs;
    /**
     * 失败 / 取消原因
     */
    private String errorMessage;
    /**
     * 已重试次数
     */
    private Integer retryCount;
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

}
