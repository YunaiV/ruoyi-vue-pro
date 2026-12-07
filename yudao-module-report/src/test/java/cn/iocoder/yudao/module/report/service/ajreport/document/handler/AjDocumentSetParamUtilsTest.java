package cn.iocoder.yudao.module.report.service.ajreport.document.handler;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * {@link AjDocumentSetParamUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class AjDocumentSetParamUtilsTest {

    @Test
    public void testMergeSetParam_onlyOneSide() {
        JSONObject base = JSON.parseObject("{\"ds\":{\"a\":1}}");
        JSONObject overrides = JSON.parseObject("{\"ds\":{\"b\":2}}");
        // 都为空时返回 null；只有一方时直接返回该方
        assertNull(AjDocumentSetParamUtils.mergeSetParam(null, null));
        assertSame(base, AjDocumentSetParamUtils.mergeSetParam(base, null));
        assertSame(overrides, AjDocumentSetParamUtils.mergeSetParam(null, overrides));
    }

    @Test
    public void testMergeSetParam() {
        JSONObject base = JSON.parseObject("{\"ds1\":{\"a\":1,\"b\":2},\"ds2\":{\"c\":3},\"ds3\":\"bad\",\"ds4\":{\"d\":4}}");
        JSONObject overrides = JSON.parseObject("{\"ds1\":{\"b\":20,\"e\":5},\"ds3\":{\"f\":6},\"ds4\":null,\"ds5\":{\"g\":7}}");

        JSONObject merged = AjDocumentSetParamUtils.mergeSetParam(base, overrides);
        // 同一数据集按参数覆盖，没出现的参数沿用保存的
        assertEquals(JSON.parseObject("{\"a\":1,\"b\":20,\"e\":5}"), merged.getJSONObject("ds1"));
        // 请求没有的数据集沿用保存的；请求里值为 null 的数据集不覆盖
        assertEquals(JSON.parseObject("{\"c\":3}"), merged.getJSONObject("ds2"));
        assertEquals(JSON.parseObject("{\"d\":4}"), merged.getJSONObject("ds4"));
        // 保存的不是对象时直接用请求的；保存里没有的数据集用请求的
        assertEquals(JSON.parseObject("{\"f\":6}"), merged.getJSONObject("ds3"));
        assertEquals(JSON.parseObject("{\"g\":7}"), merged.getJSONObject("ds5"));
        // 不修改入参
        assertEquals(JSON.parseObject("{\"a\":1,\"b\":2}"), base.getJSONObject("ds1"));
        assertEquals("bad", base.get("ds3"));
    }

}
