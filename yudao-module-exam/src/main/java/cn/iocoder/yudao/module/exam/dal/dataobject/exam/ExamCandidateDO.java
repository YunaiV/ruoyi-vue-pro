package cn.iocoder.yudao.module.exam.dal.dataobject.exam;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.enums.exam.ExamCandidateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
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
 * 考试考生 DO
 *
 * @author 芋道源码
 */
@TableName("exam_candidate")
@KeySequence("exam_candidate_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamCandidateDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 考试编号
     *
     * 关联 {@link ExamExaminationDO#getId()}
     */
    private Long examinationId;
    /**
     * 考生用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 名单状态
     *
     * 枚举 {@link ExamCandidateStatusEnum}
     */
    private Integer status;
    /**
     * 个人加时时长，单位：分钟
     */
    private Integer extraMinutes;
    /**
     * 个人额外考试次数
     */
    private Integer extraAttempts;
    /**
     * 个人截止时间；为空时使用 {@link ExamExaminationDO#getEndTime()}
     */
    private LocalDateTime customEndTime;
    /**
     * 调整原因
     */
    private String adjustReason;
    /**
     * 已考次数
     */
    private Integer attemptCount;
    /**
     * 有效答卷编号
     *
     * 关联 {@link ExamAnswerDO#getId()}
     */
    private Long validAnswerId;
    /**
     * 最终成绩
     */
    private BigDecimal finalScore;
    /**
     * 考核结果
     *
     * 枚举 {@link ExamPassStatusEnum}
     */
    private Integer passStatus;

}
