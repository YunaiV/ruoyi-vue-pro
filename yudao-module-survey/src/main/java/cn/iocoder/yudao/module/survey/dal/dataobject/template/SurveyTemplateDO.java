package cn.iocoder.yudao.module.survey.dal.dataobject.template;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.template.SurveyTemplateTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.util.List;

/**
 * 问卷模板 DO
 *
 * @author 芋道源码
 */
@TableName(value = "survey_template", autoResultMap = true)
@KeySequence("survey_template_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SurveyTemplateDO extends TenantBaseDO {

    /**
     * {@link #category} 的默认值：通用
     */
    public static final String CATEGORY_DEFAULT = "general";
    /**
     * {@link #name} 的最大长度
     */
    public static final Integer NAME_MAX_LENGTH = 100;

    /**
     * 模板编号
     */
    @TableId
    private Long id;
    /**
     * 类型
     *
     * 枚举 {@link SurveyTemplateTypeEnum}
     */
    private Integer type;
    /**
     * 业务分类
     *
     * 字典 survey_template_category
     */
    private String category;
    /**
     * 名称
     */
    private String name;
    /**
     * 简介说明
     */
    private String description;
    /**
     * 封面缩略图 URL
     */
    private String coverUrl;
    /**
     * 标签
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> tags;
    /**
     * 内容 JSON，根据不同 type 进行对应：
     *
     * 1. {@link SurveyTemplateTypeEnum#SURVEY} 时，对应 {@link SurveyDO#getContent()}（{@link SurveySchema}）
     * 2. {@link SurveyTemplateTypeEnum#THEME} 时，对应 {@link SurveyStyleConfig}
     * 3. {@link SurveyTemplateTypeEnum#QUESTION} 时，对应 {@link SurveyQuestion} 列表
     */
    private String content;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;
    /**
     * 排序号
     */
    private Integer sort;

}
