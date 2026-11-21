package cn.iocoder.yudao.module.report.dal.dataobject.ajreport;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.report.enums.ajreport.AjDataSetTransformTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * AJ 数据集数据转换 DO
 *
 * 独立子表：取数时按数据集编码查询，按 {@link #sort} 依次执行，脚本类转换单独做权限判断；
 * 随数据集整组替换（旧转换逻辑删除后重新插入），没有状态、版本号，由数据集的版本号保护
 *
 * @author 芋道源码
 */
@TableName("report_aj_data_set_transform")
@KeySequence("report_aj_data_set_transform_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@TenantIgnore
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AjDataSetTransformDO extends BaseDO {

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
     * 转换类型
     *
     * 枚举 {@link AjDataSetTransformTypeEnum}
     */
    private String type;
    /**
     * 转换内容：js、javaBean 类型为脚本，dict 类型为字典配置 JSON
     */
    private String script;
    /**
     * 排序，升序依次执行
     */
    private Integer sort;

}
