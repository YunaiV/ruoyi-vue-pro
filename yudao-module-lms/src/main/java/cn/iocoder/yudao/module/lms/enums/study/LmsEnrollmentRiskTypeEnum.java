package cn.iocoder.yudao.module.lms.enums.study;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 选课风险类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsEnrollmentRiskTypeEnum implements ArrayValuable<Integer> {

    SILENT(1, "静默未学"),
    OVERDUE(2, "已逾期"),
    EXPIRING(3, "临期预警");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsEnrollmentRiskTypeEnum::getType).toArray(Integer[]::new);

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
