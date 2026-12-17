package cn.iocoder.yudao.module.ai1.framework.ai.core.ocr;

import org.springframework.util.Assert;
import org.springframework.util.MimeType;

/**
 * OCR 的图片：MIME 类型 + 服务端已校验的图片字节
 *
 * @author 芋道源码
 */
public class OcrImage {

    private final MimeType mimeType;
    private final byte[] data;

    public OcrImage(MimeType mimeType, byte[] data) {
        Assert.notNull(mimeType, "mimeType 不能为空");
        this.mimeType = mimeType;
        this.data = data;
    }

    public MimeType getMimeType() {
        return mimeType;
    }

    public byte[] getData() {
        return data;
    }

}
