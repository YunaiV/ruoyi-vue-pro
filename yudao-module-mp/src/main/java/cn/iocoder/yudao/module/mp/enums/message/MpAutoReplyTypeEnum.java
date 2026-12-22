package cn.iocoder.yudao.module.mp.enums.message;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 公众号消息自动回复的类型
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum MpAutoReplyTypeEnum implements ArrayValuable<Integer> {

    SUBSCRIBE(1, "关注时回复"),
    MESSAGE(2, "收到消息回复"),
    KEYWORD(3, "关键词回复"),
    ;

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(MpAutoReplyTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 类型
     */
    private final Integer type;
    /**
     * 类型的名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
