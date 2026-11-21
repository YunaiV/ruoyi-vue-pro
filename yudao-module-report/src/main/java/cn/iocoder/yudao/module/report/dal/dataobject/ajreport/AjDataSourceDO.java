package cn.iocoder.yudao.module.report.dal.dataobject.ajreport;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.report.enums.ajreport.AjDataSourceTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.*;

/**
 * AJ 数据源 DO
 *
 * 不带租户列，使用 {@link TenantIgnore}：AJ 报表只开放给一个租户（见 AjTenantScopeInterceptor），按编码全局引用
 * 编码唯一由应用层校验，不建数据库唯一索引；逻辑删除后同编码可以重新创建
 *
 * @author 芋道源码
 */
@TableName("report_aj_data_source")
@KeySequence("report_aj_data_source_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@TenantIgnore
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AjDataSourceDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 数据源编码，唯一，创建后不可修改
     */
    private String code;
    /**
     * 数据源名称
     */
    private String name;
    /**
     * 数据源描述
     */
    private String description;
    /**
     * 数据源类型
     *
     * 枚举 {@link AjDataSourceTypeEnum}
     */
    private String type;
    /**
     * 连接配置 JSON
     *
     * 结构随 {@link #type} 变化；password、header、body 加密存储
     */
    private String config;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}；关闭的数据源不出现在精简列表里
     */
    private Integer status;
    /**
     * 版本号，乐观锁
     */
    @Version
    private Integer version;

}
