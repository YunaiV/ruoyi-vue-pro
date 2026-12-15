package cn.iocoder.yudao.module.ai1.service.channel.sender;

import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config.AiChannelConfig;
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
     * 对应的凭证配置类：保存时按它解析提交的配置，推送前按它校验已保存的配置
     *
     * @return 凭证配置类
     */
    Class<? extends AiChannelConfig> getConfigClass();

    /**
     * 整理并校验凭证配置：只保留本类型使用的字段；不正确时抛出业务异常
     *
     * @param config 提交的凭证配置，类型为 {@link #getConfigClass()}
     * @return 整理后的凭证配置
     */
    AiChannelConfig buildConfig(AiChannelConfig config);

    /**
     * 检测连接
     *
     * Webhook 渠道没有单独的探测接口，检测就是往群里发一条测试消息；邮件只做 SMTP 连接与认证，不发信
     *
     * @param name   渠道名称
     * @param config 凭证配置，类型为 {@link #getConfigClass()}
     * @return 检测结果
     */
    AiChannelSendResult check(String name, AiChannelConfig config);

    /**
     * 推送一条消息
     *
     * @param config  凭证配置，类型为 {@link #getConfigClass()}
     * @param title   标题，可以为空
     * @param content 内容
     * @return 推送结果；失败不抛异常，原因在结果里
     */
    AiChannelSendResult send(AiChannelConfig config, String title, String content);

}
