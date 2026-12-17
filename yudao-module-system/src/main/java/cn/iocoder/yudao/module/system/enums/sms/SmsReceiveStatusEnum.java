package cn.iocoder.yudao.module.system.enums.sms;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 短信的接收状态枚举
 *
 * @author 芋道源码
 * @date 2021/2/1 13:39
 */
@Getter
@AllArgsConstructor
public enum SmsReceiveStatusEnum implements ArrayValuable<Integer> {

    INIT(0), // 初始化
    SUCCESS(10), // 接收成功
    FAILURE(20), // 接收失败
    ;

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SmsReceiveStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
     */
    private final int status;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
