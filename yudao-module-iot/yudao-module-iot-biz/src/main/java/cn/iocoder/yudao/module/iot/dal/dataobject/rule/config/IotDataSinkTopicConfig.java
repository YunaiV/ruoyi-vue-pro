package cn.iocoder.yudao.module.iot.dal.dataobject.rule.config;

import cn.iocoder.yudao.module.iot.core.util.IotDeviceMessageUtils;
import cn.iocoder.yudao.module.iot.dal.dataobject.product.IotProductDO;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * IoT 转发到 Topic 配置 {@link IotAbstractDataSinkConfig} 实现类
 *
 * 将设备消息转发到公共 Topic，由同租户内订阅该 Topic 的 MQTT、EMQX 设备接收
 *
 * @author 芋道源码
 */
@Data
public class IotDataSinkTopicConfig extends IotAbstractDataSinkConfig {

    /**
     * Topic 所属的产品编号
     *
     * 关联 {@link IotProductDO#getId()}
     */
    @NotNull(message = "Topic 所属产品不能为空")
    private Long productId;
    /**
     * Topic 后缀
     *
     * 完整 Topic 见 {@link IotDeviceMessageUtils#buildBroadcastTopic(Long, String)}
     */
    @NotEmpty(message = "Topic 后缀不能为空")
    @Size(max = IotDeviceMessageUtils.BROADCAST_TOPIC_SUFFIX_MAX_LENGTH, message = "Topic 后缀长度不能超过 {max} 个字符")
    @Pattern(regexp = IotDeviceMessageUtils.BROADCAST_TOPIC_SUFFIX_REGEX,
            message = "Topic 后缀格式不正确，只允许字母、数字、下划线、中划线、点，多级之间使用 / 分隔")
    private String topicSuffix;

}
