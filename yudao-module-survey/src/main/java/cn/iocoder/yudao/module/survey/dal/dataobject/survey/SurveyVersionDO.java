package cn.iocoder.yudao.module.survey.dal.dataobject.survey;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.*;

/**
 * 问卷发布版本 DO
 *
 * 一份 {@link SurveyDO} 对应多个版本，每次发布新增一条；当前线上版本为 {@link SurveyDO#getVersion()}
 *
 * @author 芋道源码
 */
@TableName(value = "survey_version", autoResultMap = true)
@KeySequence("survey_version_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SurveyVersionDO extends TenantBaseDO {

    /**
     * 版本编号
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
     * 版本号
     *
     * 从 1 严格递增
     */
    private Integer version;
    /**
     * 问卷标题
     *
     * 发布时的快照，对应 {@link SurveyDO#getTitle()}
     */
    private String title;
    /**
     * 问卷简介
     *
     * 发布时的快照，对应 {@link SurveyDO#getDescription()}
     */
    private String description;
    /**
     * 是否匿名
     *
     * 发布时的快照，对应 {@link SurveyDO#getAnonymous()}；答卷是否匿名以本字段为准
     */
    private Boolean anonymous;
    /**
     * 问卷内容
     *
     * 发布时的快照，对应 {@link SurveyDO#getContent()}
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private SurveySchema content;

}
