package cn.iocoder.yudao.module.lms.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsLivePlatformEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * LMS 培训计划排课 DO
 *
 * @author 芋道源码
 */
@TableName("lms_plan_schedule")
@KeySequence("lms_plan_schedule_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsPlanScheduleDO extends TenantBaseDO {

    /**
     * 日程编号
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
     * 关联课程编号；0 表示无关联课程
     *
     * 关联 {@link LmsCourseDO#getId()}
     */
    private Long courseId;
    /**
     * 日程标题
     */
    private String title;
    /**
     * 类型
     *
     * 枚举 {@link LmsPlanScheduleTypeEnum}
     */
    private Integer type;
    /**
     * 是否必到场次
     */
    private Boolean required;
    /**
     * 开始时间
     */
    private LocalDateTime startTime;
    /**
     * 结束时间
     */
    private LocalDateTime endTime;
    /**
     * 讲师编号
     *
     * 关联 {@link LmsLecturerDO#getId()}
     */
    private Long lecturerId;
    /**
     * 讲师用户编号；0 表示外聘讲师
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long lecturerUserId;
    /**
     * 讲师姓名快照
     *
     * 冗余 {@link LmsLecturerDO#getName()}
     */
    private String lecturerName;
    /**
     * 线下地点
     */
    private String location;
    /**
     * 直播平台
     *
     * 枚举 {@link LmsLivePlatformEnum}
     */
    private Integer livePlatform;
    /**
     * 参会链接
     */
    private String joinUrl;
    /**
     * 回放地址
     */
    private String replayUrl;
    /**
     * 签到开放时间
     */
    private LocalDateTime signInStartTime;
    /**
     * 签到关闭时间
     */
    private LocalDateTime signInEndTime;
    /**
     * 迟到宽限时长，单位：分钟
     */
    private Integer lateMinutes;
    /**
     * 状态
     *
     * 枚举 {@link LmsPlanScheduleStatusEnum}
     */
    private Integer status;

}
