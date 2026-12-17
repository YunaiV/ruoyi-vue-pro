package cn.iocoder.yudao.module.ai1.framework.ai.core.ocr;

import org.springframework.util.Assert;

/**
 * OCR 请求：单张图片
 *
 * 图片由服务端用已校验的字节构造：{@code new OcrImage(mimeType, bytes)}，不接受 URL。
 * 首版没有请求级参数；模型标识 / 服务代码在构造 {@link OcrModel} 时绑定，请求里不能覆盖。
 *
 * @author 芋道源码
 */
public class OcrPrompt {

    private final OcrImage image;

    public OcrPrompt(OcrImage image) {
        Assert.notNull(image, "image 不能为空");
        this.image = image;
    }

    public OcrImage getInstructions() {
        return image;
    }

}
