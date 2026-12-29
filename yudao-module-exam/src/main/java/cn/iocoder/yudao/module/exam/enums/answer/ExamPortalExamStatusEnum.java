package cn.iocoder.yudao.module.exam.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 考试中心的考试状态枚举：由服务端按考试、考生与答卷实时计算，不落库
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamPortalExamStatusEnum implements ArrayValuable<Integer> {

    ANSWERING(1, "进行中"),
    NOT_STARTED(2, "未开始"),
    ENDED(3, "已结束"),
    WAIT_SCORE(4, "待出分"),
    READY(5, "待考"),
    RETAKE(6, "可补考"),
    FINISHED(7, "已完成");

    public static final Integer[] ARRAYS = Arrays.stream(values())
            .map(ExamPortalExamStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
     */
    private final Integer status;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
