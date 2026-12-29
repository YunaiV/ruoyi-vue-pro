package cn.iocoder.yudao.module.lms.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsAttendanceStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsSignTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * LMS 培训计划签到 DO
 *
 * @author 芋道源码
 */
@TableName("lms_plan_attendance")
@KeySequence("lms_plan_attendance_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsPlanAttendanceDO extends TenantBaseDO {

    /**
     * 考勤状态 - 未签到；没有考勤记录，只用于查询
     */
    public static final Integer STATUS_NONE = 0;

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
     * 日程编号
     *
     * 关联 {@link LmsPlanScheduleDO#getId()}
     */
    private Long scheduleId;
    /**
     * 学员用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 签到时部门编号；学员调岗后不变，用于历史统计
     *
     * 关联 DeptDO 的 id 字段
     */
    private Long deptId;
    /**
     * 状态
     *
     * 枚举 {@link LmsAttendanceStatusEnum}
     */
    private Integer status;
    /**
     * 签到时间
     */
    private LocalDateTime signInTime;
    /**
     * 签退时间
     */
    private LocalDateTime signOutTime;
    /**
     * 参与时长，单位：秒
     */
    private Integer duration;
    /**
     * 方式
     *
     * 枚举 {@link LmsSignTypeEnum}
     */
    private Integer signType;
    /**
     * 修正说明
     */
    private String remark;

}
