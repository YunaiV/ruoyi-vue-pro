package cn.iocoder.yudao.module.exam.dal.dataobject.mark;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.mark.ExamMarkActionTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 阅卷记录 DO
 *
 * @author 芋道源码
 */
@TableName("exam_mark_record")
@KeySequence("exam_mark_record_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamMarkRecordDO extends TenantBaseDO {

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
     * 答卷编号
     *
     * 关联 {@link ExamAnswerDO#getId()}
     */
    private Long answerId;
    /**
     * 答卷题目编号
     *
     * 关联 {@link ExamAnswerQuestionDO#getId()}
     */
    private Long answerQuestionId;
    /**
     * 试题编号
     *
     * 关联 {@link ExamQuestionDO#getId()}
     */
    private Long questionId;
    /**
     * 操作类型
     *
     * 枚举 {@link ExamMarkActionTypeEnum}
     */
    private Integer actionType;
    /**
     * 变更前得分；首次阅卷时为空
     */
    private BigDecimal oldScore;
    /**
     * 变更后得分
     */
    private BigDecimal newScore;
    /**
     * 评语或变更原因
     */
    private String reason;
    /**
     * 操作人用户编号；NULL 表示系统操作
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long operatorUserId;

}
