package cn.iocoder.yudao.module.system.enums.mail;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 邮件的发送状态枚举
 *
 * @author wangjingyi
 * @since 2022/4/10 13:39
 */
@Getter
@AllArgsConstructor
public enum MailSendStatusEnum implements ArrayValuable<Integer> {

    INIT(0), // 初始化
    SUCCESS(10), // 发送成功
    FAILURE(20), // 发送失败
    IGNORE(30), // 忽略，即不发送
    ;

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(MailSendStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
     */
    private final int status;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
