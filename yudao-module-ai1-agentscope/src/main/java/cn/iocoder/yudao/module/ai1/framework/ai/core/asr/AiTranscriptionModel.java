package cn.iocoder.yudao.module.ai1.framework.ai.core.asr;

import org.springframework.core.io.Resource;

/**
 * AI 语音识别模型：一次请求发送完整音频，返回完整文本；不依赖 AI 框架，各平台按自己的协议实现
 *
 * @author 芋道源码
 */
@FunctionalInterface
public interface AiTranscriptionModel {

    /**
     * 识别：只调用服务商一次，不自动重试
     *
     * @param audio 完整音频
     * @return 识别出的文本
     * @throws IllegalArgumentException 音频不合法（格式、大小等），在付费调用之前抛出
     * @throws IllegalStateException    平台返回失败；消息已脱敏
     */
    String transcribe(Resource audio);

}
