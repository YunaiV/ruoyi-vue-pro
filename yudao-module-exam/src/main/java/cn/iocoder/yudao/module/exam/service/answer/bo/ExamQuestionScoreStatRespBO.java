package cn.iocoder.yudao.module.exam.service.answer.bo;

import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 单题得分统计 BO：按试题、判分结果分组
 *
 * @author 芋道源码
 */
@Data
public class ExamQuestionScoreStatRespBO {

    /**
     * 试题编号
     */
    private Long questionId;
    /**
     * 题型
     *
     * 枚举 {@link ExamQuestionTypeEnum}
     */
    private Integer questionType;
    /**
     * 判分结果
     *
     * 枚举 {@link ExamAnswerResultEnum}
     */
    private Integer result;
    /**
     * 作答数
     */
    private Long count;
    /**
     * 得分之和
     */
    private BigDecimal finalScore;
    /**
     * 满分之和
     */
    private BigDecimal fullScore;

}
