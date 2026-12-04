package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.redis;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSONObject;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_DATABASE;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_HOST;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_PASSWORD;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_PORT;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_SSL;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_USERNAME;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SOURCE_CONFIG_INVALID;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_PARAM_REQUIRED;

/**
 * AJ-Report Redis 数据源的连接配置：单实例
 *
 * 由 {@link #of} 从连接配置 JSON（{@code AjDataSourceDO.config}，或保存、测试连接时提交的配置）转换并校验，交给 {@link AjRedisExecutor}。
 * 只在内存里使用，{@link #toString()} 不输出口令
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class AjRedisConnectionConfig {

    /**
     * Redis 主机：域名、IPv4、IPv6
     */
    private static final Pattern HOST_PATTERN = Pattern.compile("[\\w.\\-:\\[\\]]+");

    /**
     * 主机
     */
    private String host;
    /**
     * 端口
     */
    private Integer port;
    /**
     * 库编号
     */
    private Integer database;
    /**
     * 用户名（Redis 6 起的 ACL）；为空时只用口令认证
     */
    private String username;
    /**
     * 口令明文；为空时不认证
     */
    private String password;
    /**
     * 是否 SSL：校验服务端证书，同 Lettuce 的默认
     */
    private Boolean ssl;

    /**
     * 由连接配置 JSON 转换并校验：保存、测试连接、取数都按同一规则。
     * 主机必填；端口 1 ~ 65535；库编号为空时为 0；ssl 为空时为 false，否则只能是 true、false
     *
     * @param config 连接配置 JSON
     * @return 连接配置
     */
    public static AjRedisConnectionConfig of(JSONObject config) {
        String host = StrUtil.trim(config.getString(CONFIG_KEY_HOST));
        if (StrUtil.isBlank(host)) {
            throw exception(AJ_PARAM_REQUIRED, CONFIG_KEY_HOST);
        }
        if (!HOST_PATTERN.matcher(host).matches()) { // 主机会拼进 redis:// 地址，不能带用户名、路径等
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "主机只能是域名或 IP");
        }
        Integer port = parseInteger(config.getString(CONFIG_KEY_PORT), null);
        if (port == null || port < 1 || port > 65535) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "端口须是 1 ~ 65535 的整数");
        }
        Integer database = parseInteger(config.getString(CONFIG_KEY_DATABASE), 0);
        if (database == null || database < 0) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "数据库编号须是不小于 0 的整数");
        }
        String ssl = StrUtil.trim(config.getString(CONFIG_KEY_SSL));
        if (StrUtil.isNotEmpty(ssl) && !"true".equals(ssl) && !"false".equals(ssl)) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "ssl 只能是 true 或 false");
        }
        return new AjRedisConnectionConfig(host, port, database, config.getString(CONFIG_KEY_USERNAME),
                config.getString(CONFIG_KEY_PASSWORD), "true".equals(ssl));
    }

    /**
     * 解析整数：为空时返回默认值，不是整数时返回 null
     */
    private static Integer parseInteger(String text, Integer defaultValue) {
        String value = StrUtil.trim(text);
        if (StrUtil.isEmpty(value)) {
            return defaultValue;
        }
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    @Override
    public String toString() { // 不输出口令
        return "AjRedisConnectionConfig(host=" + host + ", port=" + port + ", database=" + database + ", ssl=" + ssl + ")";
    }

}
