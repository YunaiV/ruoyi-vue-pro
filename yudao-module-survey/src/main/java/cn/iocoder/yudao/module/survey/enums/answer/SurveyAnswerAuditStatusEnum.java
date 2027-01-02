package cn.iocoder.yudao.module.survey.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/**
 * 问卷答卷审核状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyAnswerAuditStatusEnum implements ArrayValuable<Integer> {

    NONE(0, "无需审核"),
    PENDING(1, "待审核"),
    APPROVED(2, "通过"),
    REJECTED(3, "不通过");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyAnswerAuditStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 允许展示核销码并核销的状态
     */
    public static final List<Integer> CHECK_IN_STATUSES = Arrays.asList(NONE.getStatus(), APPROVED.getStatus());

    /**
     * 状态
     */
    private final Integer status;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    /**
     * 是否为审核结论：通过或不通过
     *
     * @param status 状态
     * @return 是否为审核结论
     */
    public static boolean isAudited(Integer status) {
        return APPROVED.getStatus().equals(status) || REJECTED.getStatus().equals(status);
    }

    /**
     * 是否允许展示核销码并核销：无需审核或审核通过
     *
     * @param status 状态
     * @return 是否允许
     */
    public static boolean isCheckInAllowed(Integer status) {
        return CHECK_IN_STATUSES.contains(status);
    }

}
