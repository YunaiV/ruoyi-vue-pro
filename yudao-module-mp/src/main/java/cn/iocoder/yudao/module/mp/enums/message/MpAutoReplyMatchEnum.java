package cn.iocoder.yudao.module.mp.enums.message;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 公众号消息自动回复的匹配模式
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum MpAutoReplyMatchEnum implements ArrayValuable<Integer> {

    ALL(1, "完全匹配"),
    LIKE(2, "半匹配"),
    ;

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(MpAutoReplyMatchEnum::getMatch).toArray(Integer[]::new);

    /**
     * 匹配
     */
    private final Integer match;
    /**
     * 匹配的名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
