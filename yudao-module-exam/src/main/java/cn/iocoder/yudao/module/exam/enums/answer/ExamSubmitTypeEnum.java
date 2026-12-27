package cn.iocoder.yudao.module.exam.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 交卷方式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamSubmitTypeEnum implements ArrayValuable<Integer> {

    MANUAL(1, "主动交卷"),
    TIMEOUT(2, "超时自动收卷"),
    SWITCH(3, "切屏强收"),
    FORCE(4, "监考强收");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamSubmitTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 方式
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

}
