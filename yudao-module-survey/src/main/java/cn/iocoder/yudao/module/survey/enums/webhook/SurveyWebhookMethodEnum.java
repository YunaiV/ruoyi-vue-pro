package cn.iocoder.yudao.module.survey.enums.webhook;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import cn.iocoder.yudao.module.survey.util.SurveyWebhookUtils;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * Webhook 请求方式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyWebhookMethodEnum implements ArrayValuable<String> {

    POST("POST", "POST"),
    PUT("PUT", "PUT"),
    GET("GET", "GET");

    public static final String[] ARRAYS = Arrays.stream(values()).map(SurveyWebhookMethodEnum::getMethod).toArray(String[]::new);

    /**
     * 请求方式
     */
    private final String method;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    /**
     * 规范化请求方式：群机器人只支持 POST；历史订阅没有保存请求方式，按 POST 处理
     *
     * @param preset 渠道预设，枚举 {@link SurveyWebhookPresetEnum}
     * @param method 请求方式，可为空
     * @return 请求方式
     */
    public static String normalize(Integer preset, String method) {
        if (SurveyWebhookUtils.isRobot(preset)) {
            return POST.getMethod();
        }
        SurveyWebhookMethodEnum methodEnum = ArrayUtil.firstMatch(
                item -> item.getMethod().equalsIgnoreCase(method), values());
        return methodEnum != null ? methodEnum.getMethod() : POST.getMethod();
    }

}
