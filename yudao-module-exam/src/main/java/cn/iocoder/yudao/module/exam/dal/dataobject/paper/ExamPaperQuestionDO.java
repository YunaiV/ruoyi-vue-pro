package cn.iocoder.yudao.module.exam.dal.dataobject.paper;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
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

import java.math.BigDecimal;

/**
 * 试卷试题 DO
 *
 * @author 芋道源码
 */
@TableName(value = "exam_paper_question", autoResultMap = true)
@KeySequence("exam_paper_question_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamPaperQuestionDO extends TenantBaseDO {

    /**
     * 规则编号 - 固定题
     */
    public static final Long RULE_ID_FIXED = 0L;

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 试卷编号
     *
     * 关联 {@link ExamPaperDO#getId()}
     */
    private Long paperId;
    /**
     * 所属大题标识
     *
     * 关联 {@link ExamPaperDO.Section#getKey()}
     */
    private String sectionKey;
    /**
     * 抽题规则编号；{@link #RULE_ID_FIXED} 表示固定题。落库的都是固定题，随机试题在开考时实时抽取，只存在于答卷中
     *
     * 关联 {@link ExamPaperRuleDO#getId()}
     */
    private Long ruleId;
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
     * 本题分值
     */
    private BigDecimal score;
    /**
     * 大题内的显示顺序
     */
    private Integer sort;
    /**
     * 判分规则；为空时使用 {@link ExamQuestionDO#getScoreRule()}
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private ExamQuestionDO.ScoreRule scoreRule;
    /**
     * 试题快照；发布时冻结
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private ExamQuestionDO.Snapshot snapshot;

}
