package cn.iocoder.yudao.module.ai1.framework.ai.core.ocr;

import org.springframework.util.Assert;

import java.util.Collections;
import java.util.List;

/**
 * OCR 响应：首版只有 1 个结果，不按行拆分
 *
 * @author 芋道源码
 */
public class OcrResponse {

    private final List<OcrResult> results;

    public OcrResponse(OcrResult result) {
        Assert.notNull(result, "result 不能为空");
        this.results = Collections.singletonList(result);
    }

    public OcrResult getResult() {
        return results.get(0);
    }

    public List<OcrResult> getResults() {
        return results;
    }

}
