package cn.iocoder.yudao.module.system.enums.sms;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 短信的模板类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SmsTemplateTypeEnum implements ArrayValuable<Integer> {

    VERIFICATION_CODE(1), // 验证码
    NOTICE(2), // 通知
    PROMOTION(3), // 营销
    ;

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SmsTemplateTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 类型
     */
    private final int type;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
