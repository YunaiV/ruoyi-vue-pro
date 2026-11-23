package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTypeEnum;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.*;

/**
 * AJ 数据集 DO
 *
 * 不带租户列，使用 {@link TenantIgnore}：AJ 报表只开放给一个租户（见 AjTenantScopeInterceptor），按编码全局引用
 * 编码唯一由应用层校验，不建数据库唯一索引；逻辑删除时连带删除参数、转换，删除后同编码可以重新创建
 * 参数、转换是独立子表，见 {@link AjDataSetParamDO}、{@link AjDataSetTransformDO}
 *
 * @author 芋道源码
 */
@TableName("report_aj_data_set")
@KeySequence("report_aj_data_set_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@TenantIgnore
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AjDataSetDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 数据集编码，唯一，创建后不可修改
     */
    private String code;
    /**
     * 数据集名称
     */
    private String name;
    /**
     * 数据集描述
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;
    /**
     * 数据集类型
     *
     * 枚举 {@link AjDataSetTypeEnum}；决定 {@link #query} 的格式和取数方式
     */
    private String type;
    /**
     * 数据源编码，http 类型为空
     *
     * 关联 {@link AjDataSourceDO#getCode()}
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    // TODO @AI：搞类似 updateForSave 这样的方法；
    private String sourceCode;
    /**
     * 查询内容
     *
     * sql 类型为查询 SQL，可含 ${参数名}；
     * http 类型为请求信息 JSON（apiUrl、method、header、body）
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    // TODO @AI：搞类似 updateForSave 这样的方法；
    private String query;
    /**
     * 结果样例 JSON，只保留第一行，用于设计器列出可选字段
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    // TODO @AI：搞类似 updateForSave 这样的方法；
    private String sampleResult;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}；关闭的数据集不出现在精简列表里
     */
    private Integer status;
    /**
     * 版本号，乐观锁
     */
    @Version
    private Integer version;

}
