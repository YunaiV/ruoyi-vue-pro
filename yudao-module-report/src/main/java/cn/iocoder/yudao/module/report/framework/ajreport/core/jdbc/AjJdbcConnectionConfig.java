package cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * AJ-Report 关系型数据源的连接配置
 *
 * 取数时由 AjDataSourceService#resolveJdbcConfig 从 {@code AjDataSourceDO.config} 解析出来，交给 {@link AjJdbcManager} 建连接池、测试连接。
 * 只在内存里使用：不落库、不返回前端、不写日志（{@link #toString()} 不输出连接串和口令）。
 * 不放进 DO：DO 的 config 是 JSON 原文，结构随类型变化；本类只是运行时的连接参数
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class AjJdbcConnectionConfig {

    /**
     * 数据源类型，AjDataSourceTypeEnum 的 type
     */
    private String sourceType;
    /**
     * JDBC 驱动类名
     */
    private String driverName;
    /**
     * JDBC 连接串
     */
    private String jdbcUrl;
    /**
     * 用户名
     */
    private String username;
    /**
     * 口令明文
     */
    private String password;

    @Override
    public String toString() { // 不输出口令
        return "AjJdbcConnectionConfig(sourceType=" + sourceType + ", driverName=" + driverName + ")";
    }

}
