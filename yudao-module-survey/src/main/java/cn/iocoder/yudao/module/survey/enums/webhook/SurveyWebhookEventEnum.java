package cn.iocoder.yudao.module.survey.enums.webhook;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * Webhook 事件枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyWebhookEventEnum implements ArrayValuable<Integer> {

    RECORD_SUBMIT(0, "答卷提交"),
    RECORD_STATUS_CHANGE(1, "答卷状态变更");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyWebhookEventEnum::getType).toArray(Integer[]::new);

    /**
     * 事件类型
     */
    private final Integer type;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
