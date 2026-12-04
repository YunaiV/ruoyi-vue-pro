package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.http;

import com.alibaba.fastjson2.JSONObject;
import lombok.AllArgsConstructor;
import lombok.Data;

import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_API_URL;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_BODY;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_HEADER;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_METHOD;

/**
 * AJ-Report HTTP 请求配置：请求地址、请求方式、请求头、请求体，交给 {@link AjHttpExecutor} 发请求
 *
 * 两个来源的键名相同：HTTP 数据集的请求信息（数据集的 query），HTTP 类数据源的连接配置（AjDataSourceDO.config）。
 * JSON 原文由调用方在解析边界用 fastjson 宽松解析（同源），再由 {@link #of(JSONObject)} 转成本类；
 * 只在内存里使用，{@link #toString()} 不输出地址、请求头、请求体（可能带令牌）
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class AjHttpRequestConfig {

    /**
     * 请求地址，可含 ${参数}
     */
    private String apiUrl;
    /**
     * 请求方式
     */
    private String method;
    /**
     * 请求头 JSON 文本，可含 ${参数}：先替换参数，再解析
     */
    private String header;
    /**
     * 请求体，可含 ${参数}；HTTP 类数据源取数时不用它，请求体是数据集的 query
     */
    private String body;

    /**
     * 由已解析的 JSON 对象转换：取值同源 {@link JSONObject#getString(String)}，
     * 请求头、请求体写成 JSON 对象时得到其 JSON 文本，写成字符串时原样
     *
     * @param config 请求配置 JSON 对象
     * @return 请求配置
     */
    public static AjHttpRequestConfig of(JSONObject config) {
        return new AjHttpRequestConfig(config.getString(CONFIG_KEY_API_URL), config.getString(CONFIG_KEY_METHOD),
                config.getString(CONFIG_KEY_HEADER), config.getString(CONFIG_KEY_BODY));
    }

    @Override
    public String toString() { // 不输出地址、请求头、请求体
        return "AjHttpRequestConfig(method=" + method + ")";
    }

}
