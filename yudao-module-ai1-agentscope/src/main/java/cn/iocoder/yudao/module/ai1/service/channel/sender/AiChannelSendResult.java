package cn.iocoder.yudao.module.ai1.service.channel.sender;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * AI 消息渠道的推送、检测结果
 *
 * 检测成功时也要把信息（例如说 errcode 0 · ok）返回给用户，所以用结果而不是异常表达
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public class AiChannelSendResult {

    /**
     * 是否成功
     */
    private final boolean success;
    /**
     * 结果信息，例如说 errcode 0 · ok；已去掉凭证里的秘密值
     */
    private final String message;

}
