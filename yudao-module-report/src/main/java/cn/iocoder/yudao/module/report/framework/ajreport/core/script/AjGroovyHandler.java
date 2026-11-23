package cn.iocoder.yudao.module.report.framework.ajreport.core.script;

import com.alibaba.fastjson.JSONObject;

import java.util.List;

/**
 * Groovy 数据转换处理器，替代 AJ-Report 源的 IGroovyHandler
 *
 * 源脚本里的旧导入 com.anjiplus.template.gaea.business.modules.datasettransform.service.IGroovyHandler
 * 会在编译前被替换成本接口，旧脚本不用修改，见 {@link AjScriptExecutor#rewriteGroovy(String)}
 *
 * @author 芋道源码
 */
// TODO @AI：groovy 貌似没实现？？？
public interface AjGroovyHandler {

    List<JSONObject> transform(List<JSONObject> data);

}
