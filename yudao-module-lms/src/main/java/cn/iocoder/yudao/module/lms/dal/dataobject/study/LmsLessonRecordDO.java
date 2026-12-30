package cn.iocoder.yudao.module.lms.dal.dataobject.study;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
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
 * LMS 课时学习记录 DO
 *
 * @author 芋道源码
 */
@TableName("lms_lesson_record")
@KeySequence("lms_lesson_record_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsLessonRecordDO extends TenantBaseDO {

    /**
     * 课时记录编号
     */
    @TableId
    private Long id;
    /**
     * 选课编号
     *
     * 关联 {@link LmsEnrollmentDO#getId()}
     */
    private Long enrollmentId;
    /**
     * 学员用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 课程编号
     *
     * 关联 {@link LmsCourseDO#getId()}
     */
    private Long courseId;
    /**
     * 计划编号；{@link LmsEnrollmentDO#PLAN_ID_NONE} 表示自主选课；{@link LmsEnrollmentDO#PLAN_ID_PREVIEW} 表示学员视角试学
     *
     * 关联 {@link LmsPlanDO#getId()}
     */
    private Long planId;
    /**
     * 课时编号
     *
     * 关联 {@link LmsCourseLessonDO#getId()}
     */
    private Long lessonId;
    /**
     * 课时时长，单位：秒
     *
     * 冗余 {@link LmsCourseLessonDO#getDuration()}
     */
    private Integer duration;
    /**
     * 最远观看位置，单位：秒
     */
    private Integer maxWatchedPosition;
    /**
     * 有效学习时长，单位：秒
     */
    private Integer effectiveDuration;
    /**
     * 学习进度百分比
     */
    private BigDecimal progress;
    /**
     * 续播位置，单位：秒
     */
    private Integer lastPosition;
    /**
     * 是否完成
     */
    private Boolean finished;
    /**
     * 完成时间
     */
    private LocalDateTime finishTime;
    /**
     * 最近有效心跳时间
     */
    private LocalDateTime lastHeartbeatTime;
    /**
     * 人工核销人用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long verifyUserId;
    /**
     * 人工核销时间
     */
    private LocalDateTime verifyTime;
    /**
     * 人工核销原因
     */
    private String verifyReason;

}
