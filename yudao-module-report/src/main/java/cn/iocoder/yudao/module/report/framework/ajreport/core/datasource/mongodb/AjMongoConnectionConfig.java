package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.mongodb;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSONObject;
import lombok.AllArgsConstructor;
import lombok.Data;

import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_CONNECT_URL;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_DATABASE;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_PASSWORD;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_USERNAME;

/**
 * AJ-Report MongoDB 数据源的连接配置
 *
 * 由 {@link #of} 从连接配置 JSON（{@code AjDataSourceDO.config}，或测试连接时提交的配置）转换，交给 {@link AjMongoExecutor}。
 * 连接地址不带用户名、口令（保存、测试时校验），账号、口令分字段保存；只在内存里使用，{@link #toString()} 不输出连接地址和口令
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class AjMongoConnectionConfig {

    /**
     * 连接地址，mongodb:// 或 mongodb+srv:// 开头，不带用户名、口令
     */
    private String connectUrl;
    /**
     * 查询的数据库
     */
    private String database;
    /**
     * 用户名；为空时不认证
     */
    private String username;
    /**
     * 口令明文
     */
    private String password;

    /**
     * 由连接配置 JSON 转换：连接地址、数据库去首尾空白；不校验（保存、测试连接时由 {@link AjMongoExecutor#validateConfig} 校验）
     *
     * @param config 连接配置 JSON
     * @return 连接配置
     */
    public static AjMongoConnectionConfig of(JSONObject config) {
        return new AjMongoConnectionConfig(StrUtil.trim(config.getString(CONFIG_KEY_CONNECT_URL)),
                StrUtil.trim(config.getString(CONFIG_KEY_DATABASE)), config.getString(CONFIG_KEY_USERNAME),
                config.getString(CONFIG_KEY_PASSWORD));
    }

    @Override
    public String toString() { // 不输出连接地址、口令
        return "AjMongoConnectionConfig(database=" + database + ")";
    }

}
