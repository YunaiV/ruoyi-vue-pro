package cn.iocoder.yudao.module.exam.dal.dataobject.paper;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionDifficultyEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 试卷抽题规则 DO
 *
 * @author 芋道源码
 */
@TableName("exam_paper_rule")
@KeySequence("exam_paper_rule_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamPaperRuleDO extends TenantBaseDO {

    /**
     * 难度 - 不限
     */
    public static final Integer DIFFICULTY_UNLIMITED = 0;

    /**
     * 规则编号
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
     * 题库编号
     *
     * 关联 {@link ExamBankDO#getId()}
     */
    private Long bankId;
    /**
     * 知识点编号；{@link ExamQuestionDO#KNOWLEDGE_ID_NONE} 表示不限
     *
     * 关联 {@link ExamCategoryDO#getId()}
     */
    private Long knowledgeId;
    /**
     * 题型
     *
     * 枚举 {@link ExamQuestionTypeEnum}
     */
    private Integer questionType;
    /**
     * 难度；{@link #DIFFICULTY_UNLIMITED} 表示不限
     *
     * 枚举 {@link ExamQuestionDifficultyEnum}
     */
    private Integer difficulty;
    /**
     * 抽取题数
     */
    private Integer questionCount;
    /**
     * 每题分值
     */
    private BigDecimal score;
    /**
     * 显示顺序
     */
    private Integer sort;

}
