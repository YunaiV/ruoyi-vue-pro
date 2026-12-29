package cn.iocoder.yudao.module.exam.dal.dataobject.practice;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.practice.ExamWrongSourceTypeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 用户错题与收藏 DO
 *
 * @author 芋道源码
 */
@TableName("exam_user_question")
@KeySequence("exam_user_question_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamUserQuestionDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 试题编号
     *
     * 关联 {@link ExamQuestionDO#getId()}
     */
    private Long questionId;
    /**
     * 题库编号
     *
     * 关联 {@link ExamBankDO#getId()}
     */
    private Long bankId;
    /**
     * 题型
     *
     * 枚举 {@link ExamQuestionTypeEnum}
     */
    private Integer questionType;
    /**
     * 是否在错题本中
     */
    private Boolean wrong;
    /**
     * 累计答错次数
     */
    private Integer wrongCount;
    /**
     * 错题重练的连续答对次数
     */
    private Integer rightStreak;
    /**
     * 最近答错时间
     */
    private LocalDateTime lastWrongTime;
    /**
     * 最近答错来源
     *
     * 枚举 {@link ExamWrongSourceTypeEnum}
     */
    private Integer lastWrongSourceType;
    /**
     * 最近答错来源编号
     *
     * 1. {@link ExamWrongSourceTypeEnum#EXAM} 时，关联 {@link ExamAnswerDO#getId()}
     * 2. {@link ExamWrongSourceTypeEnum#PRACTICE} 时，关联 {@link ExamPracticeRecordDO#getId()}
     */
    private Long lastWrongSourceId;
    /**
     * 是否收藏
     */
    private Boolean favorite;
    /**
     * 收藏时间
     */
    private LocalDateTime favoriteTime;

}
