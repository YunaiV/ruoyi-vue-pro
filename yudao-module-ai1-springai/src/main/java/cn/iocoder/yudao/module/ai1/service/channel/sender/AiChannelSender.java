package cn.iocoder.yudao.module.ai1.service.channel.sender;

import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.AiChannelDO;
import cn.iocoder.yudao.module.ai1.enums.channel.AiChannelTypeEnum;

/**
 * AI 消息渠道的发送器：一种渠道类型对应一个实现；只推送，不接收入站消息
 *
 * @author 芋道源码
 */
public interface AiChannelSender {

    /**
     * 对应的渠道类型
     *
     * @return 渠道类型，枚举 {@link AiChannelTypeEnum}
     */
    Integer getType();

    /**
     * 整理并校验凭证配置：只保留本类型使用的字段；不正确时抛出业务异常
     *
     * @param config 提交的凭证配置
     * @return 整理后的凭证配置
     */
    AiChannelDO.Config buildConfig(AiChannelDO.Config config);

    /**
     * 检测连接
     *
     * Webhook 渠道没有单独的探测接口，检测就是往群里发一条测试消息；邮件只做 SMTP 连接与认证，不发信
     *
     * @param name   渠道名称
     * @param config 凭证配置
     * @return 检测结果
     */
    AiChannelSendResult check(String name, AiChannelDO.Config config);

    /**
     * 推送一条消息
     *
     * @param config  凭证配置
     * @param title   标题，可以为空
     * @param content 内容
     * @return 推送结果；失败不抛异常，原因在结果里
     */
    AiChannelSendResult send(AiChannelDO.Config config, String title, String content);

}
