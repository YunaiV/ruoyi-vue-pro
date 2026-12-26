package cn.iocoder.yudao.module.survey.enums.webhook;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * Webhook 投递状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyWebhookLogStatusEnum implements ArrayValuable<Integer> {

    PENDING(0, "待发送"),
    SENDING(10, "发送中"),
    SUCCESS(20, "成功"),
    FAILED(30, "失败");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyWebhookLogStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 投递状态
     */
    private final Integer status;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
