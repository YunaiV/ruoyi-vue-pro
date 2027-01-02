package cn.iocoder.yudao.module.survey.dal.dataobject.answer;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 问卷答卷 DO
 *
 * @author 芋道源码
 */
@TableName(value = "survey_answer", autoResultMap = true)
@KeySequence("survey_answer_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SurveyAnswerDO extends TenantBaseDO {

    /**
     * {@link #userAgent} 的最大长度
     */
    public static final Integer USER_AGENT_MAX_LENGTH = 255;
    /**
     * {@link #extValue} 的最大长度
     */
    public static final Integer EXT_VALUE_MAX_LENGTH = 255;

    /**
     * 答卷编号
     */
    @TableId
    private Long id;
    /**
     * 客户端答卷编号，用于提交幂等
     */
    private String clientAnswerId;
    /**
     * 问卷编号
     *
     * 关联 {@link SurveyDO#getId()}
     */
    private Long surveyId;
    /**
     * 提交时的问卷版本号
     *
     * 关联 {@link SurveyVersionDO#getVersion()}
     */
    private Integer version;
    /**
     * 渠道码
     */
    private String channelCode;
    /**
     * 状态
     *
     * 枚举 {@link SurveyAnswerStatusEnum}
     */
    private Integer status;
    /**
     * 审核状态；不影响答卷状态、统计与名额
     *
     * 枚举 {@link SurveyAnswerAuditStatusEnum}
     */
    private Integer auditStatus;
    /**
     * 审核/作废备注
     */
    private String reviewRemark;
    /**
     * 答卷答案
     *
     * key 为题目 Key，value 为各题型答案值
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> answers;
    /**
     * 轻测评总分
     */
    private BigDecimal totalScore;
    /**
     * 轻测评维度得分
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<SurveyScoreResult.Dimension> dimensionScores;
    /**
     * 随机抽中的题目 Key 列表，包含固定必出题
     *
     * NULL 表示没有开启随机抽题，或者是补录、导入与历史的答卷，此时按已作答的题目推断
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> drawnQuestionKeys;
    /**
     * 用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 部门编号
     *
     * 关联 DeptDO 的 id 字段
     */
    private Long deptId;
    /**
     * 填报对象编号
     *
     * 关联 {@link SurveyRespondentDO#getId()}
     */
    private Long respondentId;
    /**
     * 开始作答时间
     */
    private LocalDateTime startTime;
    /**
     * 结束作答时间
     */
    private LocalDateTime endTime;
    /**
     * 作答用时，单位：秒
     */
    private Integer duration;
    /**
     * 作答期间切屏次数；没有开启切屏监测时为 0
     */
    private Integer switchScreenCount;
    /**
     * 用户 IP
     */
    private String userIp;
    /**
     * 浏览器 UA
     */
    private String userAgent;
    /**
     * URL 透传外部参数（?ext=...）
     */
    private String extValue;
    /**
     * 是否匿名
     */
    private Boolean anonymous;
    /**
     * 核销签到码，问卷内唯一；NULL 表示没有开启核销，匿名与甄别淘汰的答卷不生成
     */
    private String checkInCode;
    /**
     * 核销签到时间；NULL 表示未核销
     */
    private LocalDateTime checkInTime;

}
