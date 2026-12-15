package cn.iocoder.yudao.module.ai1.service.channel.sender;

// TODO @AI：jdk 兼容性；
/**
 * AI 消息渠道的推送、检测结果
 *
 * @param success 是否成功
 * @param message 结果信息，例如说 errcode 0 · ok；已去掉凭证里的秘密值
 * @author 芋道源码
 */
// TODO @AI：是不是走 runtime exception 这种？这样不用 result 更符合项目的风格噢？
public record AiChannelSendResult(boolean success, String message) {
}
