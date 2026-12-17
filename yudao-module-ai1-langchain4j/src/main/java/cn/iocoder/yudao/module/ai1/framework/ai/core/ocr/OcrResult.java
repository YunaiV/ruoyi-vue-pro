package cn.iocoder.yudao.module.ai1.framework.ai.core.ocr;

import org.springframework.util.Assert;

/**
 * OCR 结果：整张图片的纯文本
 *
 * 厂商成功返回但图片中没有文字时，{@link #getOutput()} 为空字符串（不是 null）。
 *
 * @author 芋道源码
 */
public class OcrResult {

    private final String text;

    public OcrResult(String text) {
        Assert.notNull(text, "text 不能为 null");
        this.text = text;
    }

    public String getOutput() {
        return text;
    }

}
