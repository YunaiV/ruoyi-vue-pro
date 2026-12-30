package cn.iocoder.yudao.module.lms.dal.dataobject.study;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * LMS 选课记录 DO
 *
 * @author 芋道源码
 */
@TableName("lms_enrollment")
@KeySequence("lms_enrollment_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsEnrollmentDO extends TenantBaseDO {

    /**
     * 计划编号 - 自主选课
     */
    public static final Long PLAN_ID_NONE = 0L;
    /**
     * 计划编号 - 学员视角试学
     */
    public static final Long PLAN_ID_PREVIEW = -1L;

    /**
     * 选课编号
     */
    @TableId
    private Long id;
    /**
     * 学员用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 选课时部门编号；学员调岗后不变，用于学习档案的部门筛选与统计
     *
     * 关联 DeptDO 的 id 字段
     */
    private Long deptId;
    /**
     * 课程编号
     *
     * 关联 {@link LmsCourseDO#getId()}
     */
    private Long courseId;
    /**
     * 计划编号；{@link #PLAN_ID_NONE} 表示自主选课；{@link #PLAN_ID_PREVIEW} 表示学员视角试学
     *
     * 关联 {@link LmsPlanDO#getId()}
     */
    private Long planId;
    /**
     * 状态
     *
     * 枚举 {@link LmsEnrollmentStatusEnum}
     */
    private Integer status;
    /**
     * 进度百分比
     */
    private BigDecimal progress;
    /**
     * 完成课时数
     */
    private Integer finishedLessonCount;
    /**
     * 有效学习时长，单位：秒
     */
    private Integer effectiveDuration;
    /**
     * 最近学习课时编号
     *
     * 关联 {@link LmsCourseLessonDO#getId()}
     */
    private Long lastLessonId;
    /**
     * 截止时间
     */
    private LocalDateTime deadline;
    /**
     * 首次学习时间
     */
    private LocalDateTime startTime;
    /**
     * 最近学习时间
     */
    private LocalDateTime lastStudyTime;
    /**
     * 完成时间
     */
    private LocalDateTime finishTime;
    /**
     * 学员合规承诺确认时间
     */
    private LocalDateTime acknowledgeTime;
    /**
     * 讲师签字核验人用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long signOffUserId;
    /**
     * 讲师签字核验时间
     */
    private LocalDateTime signOffTime;
    /**
     * 退课时间
     */
    private LocalDateTime withdrawTime;

}
