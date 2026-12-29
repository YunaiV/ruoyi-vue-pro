package cn.iocoder.yudao.module.lms.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserSourceEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * LMS 培训计划学员 DO
 *
 * @author 芋道源码
 */
@TableName("lms_plan_user")
@KeySequence("lms_plan_user_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsPlanUserDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 计划编号
     *
     * 关联 {@link LmsPlanDO#getId()}
     */
    private Long planId;
    /**
     * 学员用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 入班时部门编号；学员调岗后不变，用于历史统计
     *
     * 关联 DeptDO 的 id 字段
     */
    private Long deptId;
    /**
     * 来源
     *
     * 枚举 {@link LmsPlanUserSourceEnum}
     */
    private Integer source;
    /**
     * 状态
     *
     * 枚举 {@link LmsPlanUserStatusEnum}
     */
    private Integer status;
    /**
     * 最近入班时间
     */
    private LocalDateTime enrollTime;
    /**
     * 退班时间
     */
    private LocalDateTime quitTime;
    /**
     * 退班原因
     */
    private String quitReason;
    /**
     * 最近催学时间
     */
    private LocalDateTime lastRemindTime;
    /**
     * 必修进度；范围 0 ~ 100
     */
    private Integer progress;
    /**
     * 结业时间
     */
    private LocalDateTime finishTime;

}
