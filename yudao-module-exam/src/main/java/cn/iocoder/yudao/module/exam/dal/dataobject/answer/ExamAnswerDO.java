package cn.iocoder.yudao.module.exam.dal.dataobject.answer;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerMarkStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamSubmitTypeEnum;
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
 * 考生答卷 DO
 *
 * @author 芋道源码
 */
@TableName("exam_answer")
@KeySequence("exam_answer_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamAnswerDO extends TenantBaseDO {

    /**
     * 答卷编号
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
     * 试卷编号
     *
     * 关联 {@link ExamPaperDO#getId()}
     */
    private Long paperId;
    /**
     * 考生名单编号
     *
     * 关联 {@link ExamCandidateDO#getId()}
     */
    private Long candidateId;
    /**
     * 考生用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 第几次作答序号，从 1 开始；与 ExamExaminationDO#maxAttempts 对应
     */
    private Integer attemptIndex;
    /**
     * 单设备作答令牌；开启 singleSession 时用于踢出旧设备
     */
    private String sessionToken;
    /**
     * 开考时间
     */
    private LocalDateTime startTime;
    /**
     * 答题截止时间
     */
    private LocalDateTime deadlineTime;
    /**
     * 交卷时间
     */
    private LocalDateTime submitTime;
    /**
     * 交卷方式
     *
     * 枚举 {@link ExamSubmitTypeEnum}
     */
    private Integer submitType;
    /**
     * 最近心跳时间
     */
    private LocalDateTime lastHeartbeatTime;
    /**
     * 切屏次数；包含切屏、失焦
     */
    private Integer switchCount;
    /**
     * 总题数
     *
     * 冗余 {@link ExamPaperDO#getQuestionCount()}
     */
    private Integer totalCount;
    /**
     * 试卷满分
     *
     * 冗余 {@link ExamExaminationDO#getFullScore()}
     */
    private BigDecimal fullScore;
    /**
     * 客观题得分
     */
    private BigDecimal objectiveScore;
    /**
     * 主观题得分
     */
    private BigDecimal subjectiveScore;
    /**
     * 总得分
     */
    private BigDecimal totalScore;
    /**
     * 是否及格；NULL 表示未出分
     */
    private Boolean passed;
    /**
     * 答卷状态
     *
     * 枚举 {@link ExamAnswerStatusEnum}
     */
    private Integer status;
    /**
     * 阅卷状态
     *
     * 枚举 {@link ExamAnswerMarkStatusEnum}
     */
    private Integer markStatus;
    /**
     * 阅卷人用户编号；待阅卷时为领取人；为空表示在公共待领卷池
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long markerUserId;
    /**
     * 阅卷完成时间
     */
    private LocalDateTime markTime;
    /**
     * 是否已单份公布成绩；整场公布的成绩，以 {@link ExamExaminationDO#getScorePublishTime()} 为准
     */
    private Boolean scorePublished;
    /**
     * 开考时的用户 IP
     */
    private String userIp;

}
