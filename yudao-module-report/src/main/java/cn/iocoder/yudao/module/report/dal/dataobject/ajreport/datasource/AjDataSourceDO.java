package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AJ 数据源 DO
 *
 * @author 芋道源码
 */
@TableName("report_aj_data_source")
@KeySequence("report_aj_data_source_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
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
     * {@link #config} 的键：第三方鉴权，HTTP 数据源可选，没有时同源直接发请求。
     *
     * JSON 对象：请求地址、请求方式、请求头、请求体同上面的 apiUrl、method、header、body，另有 AUTH_KEY_ 开头的键；
     * 取数、测试连接时先发鉴权请求，从 JSON 响应中取出令牌，写入业务请求的请求头。详情接口不返回其中的 header、body
     */
    public static final String CONFIG_KEY_AUTH = "auth";
    /**
     * {@link #CONFIG_KEY_AUTH} 的键：令牌在鉴权响应中的路径，例如说 data.token、data.list[0].token
     */
    public static final String AUTH_KEY_TOKEN_PATH = "tokenPath";
    /**
     * {@link #CONFIG_KEY_AUTH} 的键：写入令牌的请求头名称，例如说 Authorization
     */
    public static final String AUTH_KEY_TOKEN_HEADER = "tokenHeader";
    /**
     * {@link #CONFIG_KEY_AUTH} 的键：令牌前缀，可空，例如说「Bearer 」
     */
    public static final String AUTH_KEY_TOKEN_PREFIX = "tokenPrefix";
    /**
     * {@link #config} 的键：连接地址，MongoDB 使用；不能带用户名、口令
     */
    public static final String CONFIG_KEY_CONNECT_URL = "connectUrl";
    /**
     * {@link #config} 的键：数据库，MongoDB 为库名，Redis 为库编号
     */
    public static final String CONFIG_KEY_DATABASE = "database";
    /**
     * {@link #config} 的键：主机，Redis 使用
     */
    public static final String CONFIG_KEY_HOST = "host";
    /**
     * {@link #config} 的键：端口，Redis 使用
     */
    public static final String CONFIG_KEY_PORT = "port";
    /**
     * {@link #config} 的键：是否 SSL（true、false），Redis 使用
     */
    public static final String CONFIG_KEY_SSL = "ssl";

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
