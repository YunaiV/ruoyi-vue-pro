package cn.iocoder.yudao.module.lms.dal.dataobject.teaching;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import cn.iocoder.yudao.module.lms.enums.teaching.LmsHomeworkStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * LMS 作业提交记录 DO
 *
 * @author 芋道源码
 */
@TableName(value = "lms_homework_record", autoResultMap = true)
@KeySequence("lms_homework_record_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsHomeworkRecordDO extends TenantBaseDO {

    /**
     * 作业记录编号
     */
    @TableId
    private Long id;
    /**
     * 课时学习记录编号
     *
     * 关联 {@link LmsLessonRecordDO#getId()}
     */
    private Long lessonRecordId;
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
     * 提交轮次；从 1 开始
     */
    private Integer attemptIndex;
    /**
     * 是否最新一轮
     */
    private Boolean latest;
    /**
     * 作业要求（HTML 格式）；课时修改后不变
     *
     * 冗余 {@link LmsCourseLessonDO#getContent()}
     */
    private String question;
    /**
     * 学员提交正文
     */
    private String content;
    /**
     * 提交附件数组
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<LmsCourseDO.Attachment> attachments;
    /**
     * 提交时间
     */
    private LocalDateTime submitTime;
    /**
     * 状态
     *
     * 枚举 {@link LmsHomeworkStatusEnum}
     */
    private Integer status;
    /**
     * 得分；范围 0 ~ 100
     */
    private Integer score;
    /**
     * 批改评语
     */
    private String comment;
    /**
     * 批改人用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long graderUserId;
    /**
     * 批改时间
     */
    private LocalDateTime gradeTime;

}
