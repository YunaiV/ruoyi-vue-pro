package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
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
     * {@link #config} 的最大长度，与表字段长度一致
     */
    public static final int CONFIG_MAX_LENGTH = 2048;

    /**
     * {@link #config} 的键：驱动类名，关系型数据源使用
     */
    public static final String CONFIG_KEY_DRIVER_NAME = "driverName";
    /**
     * {@link #config} 的键：JDBC 地址，关系型数据源使用
     */
    public static final String CONFIG_KEY_JDBC_URL = "jdbcUrl";
    /**
     * {@link #config} 的键：用户名，关系型数据源使用
     */
    public static final String CONFIG_KEY_USERNAME = "username";
    /**
     * {@link #config} 的键：口令；详情接口一律置空
     */
    public static final String CONFIG_KEY_PASSWORD = "password";
    /**
     * {@link #config} 的键：请求地址，HTTP 类数据源使用
     */
    public static final String CONFIG_KEY_API_URL = "apiUrl";
    /**
     * {@link #config} 的键：请求方式，HTTP 类数据源使用
     */
    public static final String CONFIG_KEY_METHOD = "method";
    /**
     * {@link #config} 的键：请求头 JSON，HTTP 类数据源使用
     */
    public static final String CONFIG_KEY_HEADER = "header";
    /**
     * {@link #config} 的键：请求体，HTTP 类数据源使用
     */
    public static final String CONFIG_KEY_BODY = "body";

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
     * 结构随 {@link #type} 变化，键见 CONFIG_KEY_ 开头的常量；直接以 JSON 原文存储（不加密），详情接口不返回 password；
     * 长度不超过 {@link #CONFIG_MAX_LENGTH}，由请求 VO 校验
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
