package cn.iocoder.yudao.module.ai1.dal.dataobject.workflow;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * AI 工作流版本 DO
 *
 * 每次发布插入一条，保存发布时的图快照；发布后不可修改。
 * 正式运行只记录版本号（{@link AiWorkflowRunDO#getVersion()}），运行图从这里读取，所以删除工作流时版本保留
 *
 * @author 芋道源码
 */
@TableName("ai1_workflow_version")
@KeySequence("ai1_workflow_version_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
public class AiWorkflowVersionDO extends BaseDO {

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
     * 版本号，从 1 开始，同一个工作流内递增
     */
    private Integer version;
    /**
     * 图 JSON：发布时的草稿快照，已通过完整校验
     */
    private String graph;
    /**
     * 发布说明
     */
    private String remark;

}
