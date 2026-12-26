package cn.iocoder.yudao.module.survey.enums.webhook;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * Webhook 渠道预设枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyWebhookPresetEnum implements ArrayValuable<Integer> {

    GENERIC(0, "通用"),
    WECOM(1, "企业微信"),
    DINGTALK(2, "钉钉"),
    FEISHU(3, "飞书");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyWebhookPresetEnum::getPreset).toArray(Integer[]::new);

    /**
     * 渠道预设
     */
    private final Integer preset;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
