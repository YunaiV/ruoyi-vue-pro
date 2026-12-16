package cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * AI 消息渠道的凭证配置：不同渠道类型使用不同的实现类
 *
 * 1. 保存时由服务端按渠道类型解析，不读取客户端传入的类型信息
 * 2. 库里存扁平 JSON，不带类型字段；读取时按各实现类独有的字段推断，推断不出时为 null。
 *    所以各实现类的字段名不能重复，新增实现类时也要保证有独有的必填字段
 *
 * @author 芋道源码
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION, defaultImpl = Void.class)
@JsonSubTypes({
        @JsonSubTypes.Type(AiWebhookChannelConfig.class),
        @JsonSubTypes.Type(AiMailChannelConfig.class)
})
public interface AiChannelConfig {
}
