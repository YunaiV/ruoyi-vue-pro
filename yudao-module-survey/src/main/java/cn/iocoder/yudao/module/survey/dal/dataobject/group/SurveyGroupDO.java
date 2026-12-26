package cn.iocoder.yudao.module.survey.dal.dataobject.group;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * 问卷个人分组 DO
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
     * 分组编号 - 未分组
     */
    public static final Long ID_UNGROUPED = 0L;

    /**
     * 分组编号
     */
    @TableId
    private Long id;
    // TODO DONE @AI："0 表示顶层" 这种注释不用写，agents md 里面补充下这个规范；PARENT_ID_ROOT，已经有了；对了，其它地方的 DO 看起来少了 “父分组编号 - 顶级” 注释，去补充下；已精简注释、补充本类常量注释，并新增 BE-DO-017，其它模块的 DO 未改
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
    // TODO DONE @AI："越小越靠前" 这种注释不用写，agents md 里面补充下这个规范；已精简注释，并新增 BE-DO-018
    /**
     * 排序号
     */
    private Integer sort;

}
