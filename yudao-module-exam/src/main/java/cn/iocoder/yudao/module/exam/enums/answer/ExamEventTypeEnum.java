package cn.iocoder.yudao.module.exam.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 考试事件类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamEventTypeEnum implements ArrayValuable<Integer> {

    SWITCH_SCREEN(1, "切屏"),
    BLUR(2, "失焦"),
    EXIT_FULLSCREEN(3, "退全屏"),
    SESSION_TAKEOVER(4, "会话接管"),
    WARN(11, "监考警告"),
    EXTEND(12, "监考补时"),
    FORCE_SUBMIT(13, "监考强收"),
    VIOLATION(14, "违纪作废");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamEventTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 类型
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
