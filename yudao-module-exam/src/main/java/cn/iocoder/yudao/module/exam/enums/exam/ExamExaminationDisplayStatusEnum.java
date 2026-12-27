package cn.iocoder.yudao.module.exam.enums.exam;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Arrays;

/**
 * 考试展示状态枚举：由生命周期状态与考试时间实时计算，不落库
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamExaminationDisplayStatusEnum implements ArrayValuable<Integer> {

    DRAFT(1, "草稿"),
    NOT_STARTED(2, "未开始"),
    ONGOING(3, "进行中"),
    ENDED(4, "已结束"),
    ARCHIVED(5, "已归档");

    public static final Integer[] ARRAYS = Arrays.stream(values())
            .map(ExamExaminationDisplayStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
     */
    private final Integer status;
    /**
     * 名称
     */
    private final String name;

    /**
     * 计算展示状态
     *
     * @param status 生命周期状态
     * @param startTime 开考时间
     * @param endTime 截止时间
     * @param now 当前时间
     * @return 展示状态
     */
    public static ExamExaminationDisplayStatusEnum valueOf(Integer status, LocalDateTime startTime,
                                                    LocalDateTime endTime, LocalDateTime now) {
        if (ObjUtil.equal(status, ExamExaminationStatusEnum.DRAFT.getStatus())) {
            return DRAFT;
        }
        if (ObjUtil.equal(status, ExamExaminationStatusEnum.ARCHIVED.getStatus())) {
            return ARCHIVED;
        }
        if (now.isBefore(startTime)) {
            return NOT_STARTED;
        }
        return now.isBefore(endTime) ? ONGOING : ENDED;
    }

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
