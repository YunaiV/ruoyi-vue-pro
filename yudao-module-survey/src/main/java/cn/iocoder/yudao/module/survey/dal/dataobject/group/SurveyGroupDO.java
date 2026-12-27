package cn.iocoder.yudao.module.survey.dal.dataobject.group;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * 问卷分组 DO
 *
 * @author 芋道源码
 */
@TableName("survey_group")
@KeySequence("survey_group_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SurveyGroupDO extends TenantBaseDO {

    /**
     * 父分组编号 - 顶级
     */
    public static final Long PARENT_ID_ROOT = 0L;

    /**
     * 分组编号
     */
    @TableId
    private Long id;
    /**
     * 父分组编号
     *
     * 关联 {@link SurveyGroupDO#getId()}
     */
    private Long parentId;
    /**
     * 分组名称
     */
    private String name;
    /**
     * 排序号
     */
    private Integer sort;

}
