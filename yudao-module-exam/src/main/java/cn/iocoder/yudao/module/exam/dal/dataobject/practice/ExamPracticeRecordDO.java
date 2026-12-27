package cn.iocoder.yudao.module.exam.dal.dataobject.practice;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.practice.ExamPracticeModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 刷题记录 DO
 *
 * @author 芋道源码
 */
@TableName(value = "exam_practice_record", autoResultMap = true)
@KeySequence("exam_practice_record_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamPracticeRecordDO extends TenantBaseDO {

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
     * 刷题分组 UUID；同一分组与用户、试题唯一
     */
    private String groupUuid;
    /**
     * 刷题模式
     *
     * 枚举 {@link ExamPracticeModeEnum}
     */
    private Integer mode;
    /**
     * 题库编号
     *
     * 关联 {@link ExamBankDO#getId()}
     */
    private Long bankId;
    /**
     * 试题编号
     *
     * 关联 {@link ExamQuestionDO#getId()}
     */
    private Long questionId;
    /**
     * 题型
     *
     * 枚举 {@link ExamQuestionTypeEnum}
     */
    private Integer questionType;
    /**
     * 作答内容
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> userAnswer;
    /**
     * 判分结果
     *
     * 枚举 {@link ExamAnswerResultEnum}
     */
    private Integer result;
    /**
     * 作答用时，单位：秒
     */
    private Integer durationSeconds;

}
