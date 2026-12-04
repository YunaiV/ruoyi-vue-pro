package cn.iocoder.yudao.module.report.framework.ajreport.core.script;

import com.alibaba.fastjson2.JSONObject;

import java.util.List;

/**
 * Groovy 数据转换处理器，替代 AJ-Report 源的 IGroovyHandler
 *
 * @author 芋道源码
 */
public interface AjGroovyHandler {

    /**
     * 转换数据
     *
     * @param data 上一步转换后的数据行
     * @return 转换后的数据行
     */
    List<JSONObject> transform(List<JSONObject> data);

}
