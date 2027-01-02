package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷名额配额类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyOptionQuotaTypeEnum implements ArrayValuable<Integer> {

    OPTION(1, "选项"),
    MATRIX(2, "矩阵格"),
    BOOKING(3, "预约时段"),
    CROSS(4, "交叉配额");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyOptionQuotaTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 配额类型
     */
    private final Integer type;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
