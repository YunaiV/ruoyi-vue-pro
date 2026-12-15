package cn.iocoder.yudao.module.ai1.dal.dataobject.channel;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai1.enums.channel.AiChannelTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * AI 消息渠道 DO：属于创建它的用户；只用于推送（工作流「渠道消息」节点、定时任务结果），不接收入站消息
 *
 * @author 芋道源码
 */
@TableName(value = "ai1_channel", autoResultMap = true)
@KeySequence("ai1_channel_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiChannelDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 渠道名称，同一用户下唯一
     */
    private String name;
    /**
     * 渠道类型
     *
     * 枚举 {@link AiChannelTypeEnum}；创建后不能修改
     */
    private Integer type;
    /**
     * 凭证配置
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Config config;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}；停用后不再推送
     */
    private Integer status;
    /**
     * 所属用户编号
     *
     * 关联 AdminUserDO 的 id 编号
     */
    private Long userId;
    /**
     * 备注
     */
    private String remark;

    /**
     * 凭证配置：按渠道类型使用其中一部分字段，没有用到的字段不保存
     */
    // TODO @AI：这个是不是对齐 file config 的做法噢？
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Config {

        // ========== 飞书、钉钉、企业微信 ==========

        /**
         * 群机器人 Webhook 地址；地址本身带有令牌，按密钥对待
         */
        private String webhookUrl;
        /**
         * 加签密钥，只有飞书、钉钉使用；为空表示机器人没有开启加签
         */
        private String secret;

        // ========== 邮件 ==========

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

}
