package cn.iocoder.yudao.module.exam.dal.dataobject.exam;

import cn.iocoder.yudao.framework.mybatis.core.type.LongListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateTemplateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.mark.ExamMarkRecordDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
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
 * 考试 DO
 *
 * @author 芋道源码
 */
@TableName(value = "exam_examination", autoResultMap = true)
@KeySequence("exam_examination_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamExaminationDO extends TenantBaseDO {

    /**
     * 次数、时长等限制字段 - 不限
     */
    public static final Integer UNLIMITED = 0;
    /**
     * 考试名称的最大长度
     */
    public static final int NAME_MAX_LENGTH = 128;

    /**
     * 考试编号
     */
    @TableId
    private Long id;
    /**
     * 考试分类编号
     *
     * 关联 {@link ExamCategoryDO#getId()}
     */
    private Long categoryId;
    /**
     * 考试名称
     */
    private String name;
    /**
     * 试卷编号
     *
     * 关联 {@link ExamPaperDO#getId()}
     */
    private Long paperId;
    /**
     * 开考时间
     */
    private LocalDateTime startTime;
    /**
     * 截止时间
     */
    private LocalDateTime endTime;
    /**
     * 单次作答时长，单位：分钟；{@link #UNLIMITED} 表示不限
     */
    private Integer durationMinutes;
    /**
     * 允许迟到时长，单位：分钟；{@link #UNLIMITED} 表示不限
     */
    private Integer lateLimitMinutes;
    /**
     * 最短交卷时长，单位：分钟；{@link #UNLIMITED} 表示不限
     */
    private Integer minSubmitMinutes;
    /**
     * 试卷满分
     *
     * 冗余 {@link ExamPaperDO#getTotalScore()}
     */
    private BigDecimal fullScore;
    /**
     * 及格分数
     */
    private BigDecimal passScore;
    /**
     * 最多考试次数；{@link #UNLIMITED} 表示不限
     */
    private Integer maxAttempts;
    /**
     * 取分策略
     *
     * 枚举 {@link ExamScoreStrategyEnum}
     */
    private Integer scoreStrategy;
    /**
     * 参考范围类型
     *
     * 枚举 {@link ExamScopeTypeEnum}
     */
    private Integer scopeType;
    /**
     * 参考范围部门编号数组；包含下级部门
     *
     * 关联 DeptDO 的 id 字段
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> scopeDeptIds;
    /**
     * 参考范围用户编号数组
     *
     * 关联 AdminUserDO 的 id 字段
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> scopeUserIds;
    /**
     * 加密后的考场口令；为空表示无需口令
     */
    private String accessPassword;
    /**
     * 阅卷人用户编号数组
     *
     * 关联 AdminUserDO 的 id 字段
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> markerUserIds;
    /**
     * 是否匿名阅卷
     */
    private Boolean anonymousMark;
    /**
     * 防作弊配置
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private AntiCheatConfig antiCheatConfig;
    /**
     * 成绩公布策略
     *
     * 枚举 {@link ExamScoreVisibleTypeEnum}
     */
    private Integer scoreVisibleType;
    /**
     * 成绩公布时间
     */
    private LocalDateTime scorePublishTime;
    /**
     * 标准答案与解析可见策略
     *
     * 枚举 {@link ExamStandardAnswerVisibleTypeEnum}
     */
    private Integer standardAnswerVisibleType;
    /**
     * 是否公布成绩排名；成绩公布后，考生才能看到排名
     */
    private Boolean rankVisible;
    /**
     * 证书模板编号；为空表示不颁发证书
     *
     * 关联 {@link ExamCertificateTemplateDO#getId()}
     */
    private Long certificateTemplateId;
    /**
     * 试题勘误列表；同一道题只保留最后一次，交卷判分时使用
     *
     * 勘误的操作流水，记录在 {@link ExamMarkRecordDO}
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Correction> corrections;
    /**
     * 考试状态
     *
     * 枚举 {@link ExamExaminationStatusEnum}
     */
    private Integer status;
    /**
     * 发布时间
     */
    private LocalDateTime publishTime;
    /**
     * 是否已暂停；暂停期间不能开考、作答与交卷，也不会自动交卷
     */
    private Boolean paused;
    /**
     * 最近一次暂停时间；恢复后清空
     */
    private LocalDateTime pauseTime;
    /**
     * 阅卷开始时间；为空表示不限制
     */
    private LocalDateTime markStartTime;
    /**
     * 阅卷截止时间；为空表示不限制
     */
    private LocalDateTime markEndTime;
    /**
     * 考前须知
     */
    private String notice;

    /**
     * 防作弊配置
     */
    @Data
    public static class AntiCheatConfig {

        /**
         * 是否打乱大题内的试题顺序
         */
        private Boolean shuffleQuestion;
        /**
         * 是否打乱选项顺序
         */
        private Boolean shuffleOption;
        /**
         * 最多切屏次数；{@link #UNLIMITED} 表示不限
         */
        private Integer maxSwitchCount;
        /**
         * 是否只允许一个设备作答
         */
        private Boolean singleSession;
        /**
         * 是否开启考场防拍屏水印
         */
        private Boolean watermarkEnabled;
        /**
         * 是否禁止复制、右键与快捷键
         */
        // TODO @AI：这个单词对么？
        private Boolean forbidCopy;

    }

    /**
     * 试题勘误
     */
    @Data
    public static class Correction {

        /**
         * 试题编号
         *
         * 关联 {@link ExamQuestionDO#getId()}
         */
        private Long questionId;
        /**
         * 是否全员满分
         */
        private Boolean fullScore;
        /**
         * 修正后的标准答案
         */
        private ExamQuestionDO.StandardAnswer standardAnswer;

    }

}
