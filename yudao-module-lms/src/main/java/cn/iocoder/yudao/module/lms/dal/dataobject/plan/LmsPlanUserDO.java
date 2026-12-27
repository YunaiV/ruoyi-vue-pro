package cn.iocoder.yudao.module.lms.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.cert.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserSourceEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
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
 * LMS 培训计划学员 DO
 *
 * @author 芋道源码
 */
@TableName(value = "lms_plan_user", autoResultMap = true)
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
     * 入班时部门编号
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
     * 复训换证来源证书编号；{@link LmsCertificateDO#RETRAIN_FROM_CERT_ID_NONE} 表示非复训换证
     *
     * 关联 {@link LmsCertificateDO#getId()}
     */
    private Long retrainFromCertId;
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
     * 承诺书签署时间
     */
    private LocalDateTime commitmentTime;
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
    /**
     * 结业判定快照
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private FinishResult finishResult;

    /**
     * 结业判定快照
     */
    @Data
    public static class FinishResult {

        /**
         * 必修课程数
         */
        private Integer requiredCourseCount;
        /**
         * 已完成的必修课程数
         */
        private Integer finishedCourseCount;
        /**
         * 必到场次数
         */
        private Integer requiredScheduleCount;
        /**
         * 考勤达标的必到场次数
         */
        private Integer attendedScheduleCount;
        /**
         * 未达标的外部结业规则类型
         */
        private List<String> unmetRules;
        /**
         * 是否达到结业条件
         */
        private Boolean passed;
        /**
         * 判定时间
         */
        private LocalDateTime evaluateTime;

    }

}
