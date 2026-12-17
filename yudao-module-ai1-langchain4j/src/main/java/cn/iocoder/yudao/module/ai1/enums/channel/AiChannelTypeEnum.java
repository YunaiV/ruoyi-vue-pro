package cn.iocoder.yudao.module.ai1.enums.channel;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 消息渠道类型的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiChannelTypeEnum implements ArrayValuable<Integer> {

    FEISHU(1, "飞书"), // 群自定义机器人 Webhook
    DING_TALK(2, "钉钉"), // 群自定义机器人 Webhook
    WE_COM(3, "企业微信"), // 群机器人 Webhook
    MAIL(4, "邮件"); // SMTP

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiChannelTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 类型
     */
    private final Integer type;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static AiChannelTypeEnum valueOfType(Integer type) {
        return ArrayUtil.firstMatch(item -> ObjUtil.equal(item.type, type), values());
    }

    public static boolean isMail(Integer type) {
        return ObjUtil.equal(MAIL.type, type);
    }

}
