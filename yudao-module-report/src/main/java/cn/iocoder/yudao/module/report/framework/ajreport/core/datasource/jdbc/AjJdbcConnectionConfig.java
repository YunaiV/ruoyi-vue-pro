package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import com.alibaba.fastjson2.JSONObject;
import lombok.AllArgsConstructor;
import lombok.Data;

import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_DRIVER_NAME;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_JDBC_URL;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_PASSWORD;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_USERNAME;

/**
 * AJ-Report 关系型数据源的连接配置
 *
 * 由 {@link #of} 从连接配置 JSON（{@code AjDataSourceDO.config}，或测试连接时提交的配置）转换，交给 {@link AjJdbcManager} 建连接池、测试连接。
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

    /**
     * 由连接配置 JSON 转换：驱动类、连接串去首尾空白；不校验必填项（保存、测试连接时由 {@link AjJdbcManager#validateConfig} 校验）
     *
     * @param type   数据源类型
     * @param config 连接配置 JSON
     * @return 连接配置
     */
    public static AjJdbcConnectionConfig of(AjDataSourceTypeEnum type, JSONObject config) {
        return new AjJdbcConnectionConfig(type.getType(), StrUtil.trim(config.getString(CONFIG_KEY_DRIVER_NAME)),
                StrUtil.trim(config.getString(CONFIG_KEY_JDBC_URL)), config.getString(CONFIG_KEY_USERNAME), config.getString(CONFIG_KEY_PASSWORD));
    }

    @Override
    public String toString() { // 不输出口令
        return "AjJdbcConnectionConfig(sourceType=" + sourceType + ", driverName=" + driverName + ")";
    }

}
