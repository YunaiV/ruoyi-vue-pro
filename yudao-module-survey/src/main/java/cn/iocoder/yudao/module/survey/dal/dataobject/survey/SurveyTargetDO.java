package cn.iocoder.yudao.module.survey.dal.dataobject.survey;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyExtKeyTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetTypeEnum;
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
@TableName("survey_target")
@KeySequence("survey_target_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SurveyTargetDO extends TenantBaseDO {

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
     * 枚举 {@link SurveyTargetTypeEnum}
     */
    private Integer targetType;
    /**
     * 来源
     *
     * 枚举 {@link SurveyTargetSourceEnum}
     */
    private Integer source;
    /**
     * 内部员工用户编号
     *
     * 关联 AdminUserDO 的 id 字段，对象类型为 {@link SurveyTargetTypeEnum#INTERNAL} 时非空
     */
    private Long userId;
    /**
     * 外部凭证类型
     *
     * 枚举 {@link SurveyExtKeyTypeEnum}
     */
    private Integer extKeyType;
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
     *
     * 含甄别淘汰按配置计次
     */
    private Integer submitCount;
    /**
     * 最后提交时间
     */
    private LocalDateTime lastSubmitTime;

}
