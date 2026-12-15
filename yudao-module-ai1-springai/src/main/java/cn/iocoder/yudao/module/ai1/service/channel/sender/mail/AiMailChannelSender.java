package cn.iocoder.yudao.module.ai1.service.channel.sender.mail;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.lang.Validator;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config.AiChannelConfig;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config.AiMailChannelConfig;
import cn.iocoder.yudao.module.ai1.enums.channel.AiChannelTypeEnum;
import cn.iocoder.yudao.module.ai1.service.channel.sender.AiChannelSendResult;
import cn.iocoder.yudao.module.ai1.service.channel.sender.AiChannelSender;
import cn.iocoder.yudao.module.ai1.util.AiChannelUtils;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import lombok.extern.slf4j.Slf4j;
import org.dromara.hutool.extra.mail.MailAccount;
import org.dromara.hutool.extra.mail.MailUtil;
import org.springframework.stereotype.Component;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.CHANNEL_CONFIG_INVALID;

/**
 * 邮件（SMTP）的发送器
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiMailChannelSender implements AiChannelSender {

    /**
     * 连接、读写超时，单位：毫秒
     */
    private static final long TIMEOUT_MILLIS = 10_000;
    /**
     * 收件人数量上限
     */
    private static final int RECEIVER_MAX_COUNT = 20;
    /**
     * 主机、账号、密码、邮箱的最大长度
     */
    private static final int FIELD_MAX_LENGTH = 255;
    /**
     * 没有标题时使用的邮件主题
     */
    private static final String DEFAULT_SUBJECT = "AI 消息通知";

    @Override
    public Integer getType() {
        return AiChannelTypeEnum.MAIL.getType();
    }

    @Override
    public Class<AiMailChannelConfig> getConfigClass() {
        return AiMailChannelConfig.class;
    }

    @Override
    public AiMailChannelConfig buildConfig(AiChannelConfig channelConfig) {
        AiMailChannelConfig config = (AiMailChannelConfig) channelConfig;
        AiMailChannelConfig result = new AiMailChannelConfig();
        // SMTP 服务器
        result.setHost(validateField("SMTP 主机", config.getHost()));
        if (config.getPort() == null || config.getPort() < 1 || config.getPort() > 65535) {
            throw exception(CHANNEL_CONFIG_INVALID, "SMTP 端口需要在 1 ~ 65535 之间");
        }
        result.setPort(config.getPort());
        result.setUsername(validateField("SMTP 账号", config.getUsername()));
        if (StrUtil.isEmpty(config.getPassword())) {
            throw exception(CHANNEL_CONFIG_INVALID, "SMTP 密码不能为空");
        }
        if (config.getPassword().length() > FIELD_MAX_LENGTH) {
            throw exception(CHANNEL_CONFIG_INVALID, "SMTP 密码长度不能超过 " + FIELD_MAX_LENGTH + " 个字符");
        }
        result.setPassword(config.getPassword()).setSslEnable(Boolean.TRUE.equals(config.getSslEnable()));
        // 发件人：没有填写时使用 SMTP 账号，此时账号必须是邮箱
        String from = StrUtil.trim(config.getFrom());
        if (StrUtil.isNotEmpty(from)) {
            result.setFrom(validateMail("发件人邮箱", from));
        } else if (!Validator.isEmail(result.getUsername())) {
            throw exception(CHANNEL_CONFIG_INVALID, "SMTP 账号不是邮箱时，需要填写发件人邮箱");
        }
        // 收件人
        List<String> receivers = CollUtil.distinct(CollUtil.removeBlank(
                convertList(config.getReceivers(), StrUtil::trim)));
        if (CollUtil.isEmpty(receivers)) {
            throw exception(CHANNEL_CONFIG_INVALID, "收件人邮箱不能为空");
        }
        if (receivers.size() > RECEIVER_MAX_COUNT) {
            throw exception(CHANNEL_CONFIG_INVALID, "收件人邮箱不能超过 " + RECEIVER_MAX_COUNT + " 个");
        }
        receivers.forEach(receiver -> validateMail("收件人邮箱", receiver));
        result.setReceivers(receivers);
        return result;
    }

    /**
     * 校验必填的文本字段：去掉首尾空白后不能为空，且不超过长度上限
     *
     * @param label 字段名，用于提示
     * @param value 字段值
     * @return 去掉首尾空白后的值
     */
    private static String validateField(String label, String value) {
        String text = StrUtil.trim(value);
        if (StrUtil.isEmpty(text)) {
            throw exception(CHANNEL_CONFIG_INVALID, label + "不能为空");
        }
        if (text.length() > FIELD_MAX_LENGTH) {
            throw exception(CHANNEL_CONFIG_INVALID, label + "长度不能超过 " + FIELD_MAX_LENGTH + " 个字符");
        }
        return text;
    }

    /**
     * 校验邮箱格式与长度
     *
     * @param label 字段名，用于提示
     * @param mail  邮箱
     * @return 原邮箱
     */
    private static String validateMail(String label, String mail) {
        if (mail.length() > FIELD_MAX_LENGTH || !Validator.isEmail(mail)) {
            throw exception(CHANNEL_CONFIG_INVALID, label + "格式不正确：" + StrUtil.maxLength(mail, 64));
        }
        return mail;
    }

    @Override
    public AiChannelSendResult check(String name, AiChannelConfig config) {
        // 只做 SMTP 连接与认证，不发信
        try {
            Session session = MailUtil.getSession(buildMailAccount((AiMailChannelConfig) config), false);
            try (Transport transport = session.getTransport("smtp")) {
                transport.connect();
            }
            return new AiChannelSendResult(true, "SMTP 连接与认证通过");
        } catch (Exception e) {
            return buildFailResult("SMTP 连接失败：", e, config);
        }
    }

    @Override
    public AiChannelSendResult send(AiChannelConfig channelConfig, String title, String content) {
        AiMailChannelConfig config = (AiMailChannelConfig) channelConfig;
        try {
            MailUtil.send(buildMailAccount(config), config.getReceivers(),
                    StrUtil.blankToDefault(title, DEFAULT_SUBJECT), StrUtil.nullToEmpty(content), false);
            return new AiChannelSendResult(true, "已发送给 " + config.getReceivers().size() + " 个收件人");
        } catch (Exception e) {
            return buildFailResult("邮件发送失败：", e, config);
        }
    }

    /**
     * 构建失败结果：失败原因取根因，并去掉其中的凭证
     *
     * @param prefix 失败原因的前缀
     * @param e      异常
     * @param config 凭证配置
     * @return 失败结果
     */
    private AiChannelSendResult buildFailResult(String prefix, Exception e, AiChannelConfig config) {
        String message = AiChannelUtils.buildMessage(prefix + ExceptionUtil.getRootCauseMessage(e), config);
        log.warn("[buildFailResult][邮件渠道 {}]", message);
        return new AiChannelSendResult(false, message);
    }

    /**
     * 构建 SMTP 账号：发件人为空时使用 SMTP 账号，连接与读写使用同一个超时
     *
     * @param config 凭证配置
     * @return SMTP 账号
     */
    private static MailAccount buildMailAccount(AiMailChannelConfig config) {
        return new MailAccount().setFrom(StrUtil.blankToDefault(config.getFrom(), config.getUsername())).setAuth(true)
                .setUser(config.getUsername()).setPass(config.getPassword().toCharArray())
                .setHost(config.getHost()).setPort(config.getPort())
                .setSslEnable(Boolean.TRUE.equals(config.getSslEnable()))
                .setTimeout(TIMEOUT_MILLIS).setConnectionTimeout(TIMEOUT_MILLIS);
    }

}
