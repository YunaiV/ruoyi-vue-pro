package cn.iocoder.yudao.module.survey.dal.dataobject.survey;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 问卷填报对象 DO
 *
 * @author 芋道源码
 */
@TableName("survey_respondent")
@KeySequence("survey_respondent_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SurveyRespondentDO extends TenantBaseDO {

    /**
     * 对象编号
     */
    @TableId
    private Long id;
    /**
     * 问卷编号
     *
     * 关联 {@link SurveyDO#getId()}
     */
    private Long surveyId;
    /**
     * 对象类型
     *
     * 枚举 {@link SurveyRespondentTypeEnum}
     */
    private Integer type;
    /**
     * 来源
     *
     * 枚举 {@link SurveyRespondentSourceEnum}
     */
    private Integer source;
    /**
     * 内部员工用户编号
     *
     * 关联 AdminUserDO 的 id 字段，对象类型为 {@link SurveyRespondentTypeEnum#INTERNAL} 时非空
     */
    private Long userId;
    /**
     * 外部凭证原文
     *
     * 归一化去首尾空格
     */
    private String extKey;
    /**
     * 外部姓名
     */
    private String extName;
    /**
     * 外部邮箱
     *
     * 邮件邀请/催填用
     */
    private String extEmail;
    /**
     * 已提交次数
     */
    private Integer submitCount;
    /**
     * 首次访问表单时间；NULL 表示没有访问过，匿名问卷始终不记录
     */
    private LocalDateTime visitedTime;
    /**
     * 最后提交时间
     */
    private LocalDateTime lastSubmitTime;

}
