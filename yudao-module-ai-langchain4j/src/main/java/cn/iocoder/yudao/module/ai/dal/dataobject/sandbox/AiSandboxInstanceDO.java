package cn.iocoder.yudao.module.ai.dal.dataobject.sandbox;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxInstanceStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * AI 沙箱实例 DO：一行是一个容器槽位，记录容器与最后活跃时间，不是执行历史
 *
 * 1. 归属只由 ai_session.sandbox_instance_id 表达，实例不存 Agent、用户、会话，也没有唯一约束：
 *    独立实例只被一个会话引用；共享实例（配置开启复用）被同一用户、同一 Agent 的多个会话引用，见 {@link cn.iocoder.yudao.module.ai.util.AiSandboxWorkspaceUtils}
 * 2. 回收只回收容器：状态置为「已回收」并清空 container_id，行保留；之后在同一行恢复、挂回原目录
 * 3. 只按事件做字段级更新，不用整行覆盖；update_time 是通用审计时间，与 last_active_time 无关
 *
 * @author 芋道源码
 */
@TableName("ai_sandbox_instance")
@KeySequence("ai_sandbox_instance_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiSandboxInstanceDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 实际使用的沙箱配置编号：创建时写入，之后不改；回收 Job 靠它找到后端
     *
     * 关联 {@link AiSandboxConfigDO#getId()}
     */
    private Long sandboxConfigId;
    /**
     * 挂到 /workspace 的宿主目录快照：独立实例为「工作目录根/租户编号/实例编号」，共享实例为「工作目录根/租户编号/shared/实例编号」；
     * 目录清理完成后置空
     */
    private String workspacePath;
    /**
     * 当前容器编号：docker run 成功后写入，回收成功后清空；每代容器不同
     */
    private String containerId;
    /**
     * 状态
     *
     * 枚举 {@link AiSandboxInstanceStatusEnum}
     */
    private Integer status;
    /**
     * 最后活跃时间：进入初始化、开始使用、本轮执行收尾时写入；闲置从这次写入算起
     */
    private LocalDateTime lastActiveTime;

}
