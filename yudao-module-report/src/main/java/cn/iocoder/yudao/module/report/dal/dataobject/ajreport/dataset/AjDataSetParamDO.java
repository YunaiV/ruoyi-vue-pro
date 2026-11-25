package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * AJ 数据集查询参数 DO
 *
 * 独立子表：取数、预览、设计器按数据集编码查询参数，校验脚本单独做权限判断；
 * 随数据集保存：按编号和库里的比对，匹配的修改、其余新增、提交里没有的逻辑删除，排序按提交顺序重排；
 * 没有状态、版本号，由数据集的版本号保护
 *
 * @author 芋道源码
 */
@TableName("report_aj_data_set_param")
@KeySequence("report_aj_data_set_param_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@TenantIgnore
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AjDataSetParamDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 数据集编码
     *
     * 关联 {@link AjDataSetDO#getCode()}
     */
    private String setCode;
    /**
     * 参数名，对应 SQL 里的 ${参数名}，也是取数时 contextData 的键
     */
    private String name;
    /**
     * 参数描述
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;
    /**
     * 参数类型，例如 int
     *
     * 页面可手工输入其他值，保持开放字符串；取数只认 sql：校验脚本的返回值作为 SQL 片段拼入（AjSqlTemplate），其余类型不影响取数；
     * 带校验脚本的参数改为或改离 sql 需要脚本权限
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String type;
    /**
     * 示例值，预览取数和设计器的默认参数值
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String sampleValue;
    /**
     * 是否必填
     */
    private Boolean required;
    /**
     * 校验脚本（JS），返回 true 表示通过，也可以返回转换后的参数值
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String validationScript;
    /**
     * 排序，升序
     */
    private Integer sort;

}
