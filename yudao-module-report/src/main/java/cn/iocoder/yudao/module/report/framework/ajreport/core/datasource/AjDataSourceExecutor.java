package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import com.alibaba.fastjson2.JSONObject;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_PARAM_REQUIRED;

/**
 * AJ-Report 数据源执行器：按 {@link AjDataSourceTypeEnum.Family} 各有一个实现，负责该类数据源的配置校验、测试连接、取数
 *
 * 由 AjDataSourceService 按 family 路由调用；执行器不依赖任何 Service，类型校验、字典启停由调用方负责。
 * 没有安装驱动的执行器（如 MongoDB）不创建 Bean，调用方找不到执行器时统一提示缺驱动
 *
 * @author 芋道源码
 */
public interface AjDataSourceExecutor {

    /**
     * @return 负责的数据源大类
     */
    AjDataSourceTypeEnum.Family getFamily();

    /**
     * 校验保存、测试连接时提交的连接配置：必填项、格式等；不建立连接，不发请求
     *
     * @param type   数据源类型，属于 {@link #getFamily()}
     * @param config 提交的连接配置
     */
    void validateConfig(AjDataSourceTypeEnum type, JSONObject config);

    /**
     * 按提交的连接配置测试连接，失败时抛出业务异常；调用前已经 {@link #validateConfig}
     *
     * @param type   数据源类型，属于 {@link #getFamily()}
     * @param config 提交的连接配置
     */
    void testConnection(AjDataSourceTypeEnum type, JSONObject config);

    /**
     * 取数：按连接配置执行数据集的查询，分页按各类型自己的规则
     *
     * @param dataSourceId 数据源编号，关系型按它复用连接池；HTTP 数据集没有数据源，为 null
     * @param type         数据源类型，属于 {@link #getFamily()}
     * @param config       连接配置：已保存的数据源配置，不调用 {@link #validateConfig}（只有 Redis 转换时同保存时校验）；
     *                     HTTP 数据集为数据集自身的请求信息
     * @param query        取数请求
     * @return 数据；分页时 total 为总数
     */
    PageResult<JSONObject> query(Long dataSourceId, AjDataSourceTypeEnum type, JSONObject config, AjDataSourceQuery query);

    /**
     * 校验配置的必填项：值不能为空白
     *
     * @param config 连接配置
     * @param key    键
     */
    static void requireKey(JSONObject config, String key) {
        if (StrUtil.isBlank(config.getString(key))) {
            throw exception(AJ_PARAM_REQUIRED, key);
        }
    }

}
