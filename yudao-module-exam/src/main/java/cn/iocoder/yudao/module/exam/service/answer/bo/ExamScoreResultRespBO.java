package cn.iocoder.yudao.module.exam.service.answer.bo;

import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 单题判分结果 BO
 *
 * @author 芋道源码
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ExamScoreResultRespBO {

    /**
     * 判分结果
     *
     * 枚举 {@link ExamAnswerResultEnum}
     */
    private Integer result;
    /**
     * 得分
     */
    private BigDecimal score;
    /**
     * 判分说明
     */
    private String scoreRemark;
    /**
     * 是否需要人工阅卷
     */
    private Boolean manual;

}
