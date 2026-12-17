package cn.iocoder.yudao.module.ai1.framework.ai.core.ocr;

/**
 * OCR 文字识别模型：不依赖 AI 框架，各平台按自己的协议实现
 *
 * 调用方式：{@code ocrModel.call(new OcrPrompt(image)).getResult().getOutput()}
 *
 * @author 芋道源码
 */
@FunctionalInterface
public interface OcrModel {

    /**
     * 识别单张图片中的文字
     *
     * @param prompt 请求（单张图片）
     * @return 响应（整张图片的纯文本）
     * @throws OcrException 图片不合法、鉴权失败、限流、超时、上游错误等；消息已脱敏
     */
    OcrResponse call(OcrPrompt prompt);

}
