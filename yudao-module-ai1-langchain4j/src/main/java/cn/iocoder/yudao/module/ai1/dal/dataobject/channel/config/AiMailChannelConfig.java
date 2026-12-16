package cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.util.List;

/**
 * 邮件（SMTP）渠道的凭证配置
 *
 * @author 芋道源码
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AiMailChannelConfig implements AiChannelConfig {

    /**
     * SMTP 主机
     */
    private String host;
    /**
     * SMTP 端口
     */
    private Integer port;
    /**
     * SMTP 账号
     */
    private String username;
    /**
     * SMTP 密码、授权码
     */
    private String password;
    /**
     * 是否开启 SSL
     */
    private Boolean sslEnable;
    /**
     * 发件人邮箱；为空时使用 SMTP 账号
     */
    private String from;
    /**
     * 收件人邮箱
     */
    private List<String> receivers;

}
