package cn.iocoder.yudao.module.ai1.framework.ai.core.image;

/**
 * 绘图模型：按文字（与参考图）生成一张图片
 *
 * 不依赖任何 AI 框架：各平台按自己的协议通过 HTTP 调用
 *
 * @author 芋道源码
 */
public interface AiImageModel {

    /**
     * 生成图片
     *
     * @param request 绘图请求
     * @return 绘图结果；图片以 URL 还是 Base64 返回，由平台决定
     */
    AiImageResponse call(AiImageRequest request);

}
