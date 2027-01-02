package cn.iocoder.yudao.module.survey.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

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

}
