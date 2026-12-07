package cn.iocoder.yudao.module.report.service.ajreport.document.handler;

import com.alibaba.fastjson2.JSONObject;
import lombok.experimental.UtilityClass;

import java.util.Map;

/**
 * AJ 文档报表查询参数的工具类：Word、PDF 预览时合并库里保存的与请求的查询参数
 *
 * 查询参数的解析与校验各格式仍在自己的处理类里完成，错误码按格式区分
 *
 * @author 芋道源码
 */
@UtilityClass
public class AjDocumentSetParamUtils {

    /**
     * 合并查询参数：overrides 里的数据集参数逐个覆盖 base 里的；都为空时返回 null（按没有查询参数取数，同 Excel）
     *
     * @param base 库里保存的查询参数，形如 {数据集编码: {参数名: 值}}，可为空
     * @param overrides 请求的查询参数，结构同 base，可为空
     * @return 合并后的查询参数；只有一方时直接返回该方，不复制
     */
    public static JSONObject mergeSetParam(JSONObject base, JSONObject overrides) {
        // 1. 只有一方时直接用它
        if (base == null || overrides == null) {
            return base != null ? base : overrides;
        }
        // 2. 按数据集合并：请求里的数据集参数逐个覆盖保存的，没出现的参数沿用保存的
        JSONObject merged = new JSONObject(base);
        for (Map.Entry<String, Object> entry : overrides.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            JSONObject params = new JSONObject();
            if (merged.get(entry.getKey()) instanceof Map) {
                params.putAll(merged.getJSONObject(entry.getKey()));
            }
            params.putAll(overrides.getJSONObject(entry.getKey()));
            merged.put(entry.getKey(), params);
        }
        return merged;
    }

}
