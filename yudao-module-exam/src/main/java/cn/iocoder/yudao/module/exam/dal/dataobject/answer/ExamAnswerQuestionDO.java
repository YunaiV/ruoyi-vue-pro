package cn.iocoder.yudao.module.exam.dal.dataobject.answer;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamQuestionMarkStatusEnum;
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
import java.time.LocalDateTime;
import java.util.List;

/**
 * 答卷题目 DO
 *
 * @author 芋道源码
 */
@TableName(value = "exam_answer_question", autoResultMap = true)
@KeySequence("exam_answer_question_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamAnswerQuestionDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 答卷编号
     *
     * 关联 {@link ExamAnswerDO#getId()}
     */
    private Long answerId;
    /**
     * 考试编号
     *
     * 关联 {@link ExamExaminationDO#getId()}
     */
    private Long examinationId;
    /**
     * 试题编号
     *
     * 关联 {@link ExamQuestionDO#getId()}
     */
    private Long questionId;
    /**
     * 所属大题标识
     *
     * 关联 {@link ExamPaperDO.Section#getKey()}
     */
    private String sectionKey;
    /**
     * 题型
     *
     * 枚举 {@link ExamQuestionTypeEnum}
     */
    private Integer questionType;
    /**
     * 显示顺序
     */
    private Integer sort;
    /**
     * 本题满分
     */
    private BigDecimal fullScore;
    /**
     * 试题快照
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private ExamQuestionDO.Snapshot snapshot;
    /**
     * 选项的展示顺序；选项标识数组，例如 ["C","A","D","B"]
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> optionOrder;
    /**
     * 考生答案；未作答时为空数组；简答题的首个元素为文本，其余为附件地址
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> userAnswer;
    /**
     * 答案修订号；前端每次修改加 1，服务端只接受更大的值，防网络乱序旧请求覆盖新答案
     */
    private Long revision;
    /**
     * 是否标记疑难
     */
    private Boolean flagged;
    /**
     * 判分结果
     *
     * 枚举 {@link ExamAnswerResultEnum}
     */
    private Integer result;
    /**
     * 自动判分
     */
    private BigDecimal autoScore;
    /**
     * 最终得分
     */
    private BigDecimal finalScore;
    /**
     * 判分说明
     */
    private String scoreRemark;
    /**
     * 阅卷状态
     *
     * 枚举 {@link ExamQuestionMarkStatusEnum}
     */
    private Integer markStatus;
    /**
     * 阅卷人用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long markerUserId;
    /**
     * 阅卷时间
     */
    private LocalDateTime markTime;
    /**
     * 阅卷评语
     */
    private String markRemark;
    /**
     * 乐观锁版本号
     */
    private Integer version;

}
