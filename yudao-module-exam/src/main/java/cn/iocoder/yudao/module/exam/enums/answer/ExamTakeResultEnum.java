package cn.iocoder.yudao.module.exam.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 考场请求结果枚举
 *
 * 被接管、已收卷等属于正常的业务分支，前端需要按结果处理，因此不抛出业务异常
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamTakeResultEnum implements ArrayValuable<Integer> {

    OK(0, "成功"),
    KICKED(1, "已被其它设备接管"),
    SUBMITTED(2, "已收卷"),
    STALE(3, "服务端已有更新的答案"),
    NEED_CONFIRM(4, "其它设备正在答题，需要确认接管");

    public static final Integer[] ARRAYS = Arrays.stream(values())
            .map(ExamTakeResultEnum::getResult).toArray(Integer[]::new);

    /**
     * 结果
     */
    private final Integer result;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
