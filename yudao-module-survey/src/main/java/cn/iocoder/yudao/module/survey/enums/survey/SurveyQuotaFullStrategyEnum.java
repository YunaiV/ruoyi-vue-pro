package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 名额满额策略枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyQuotaFullStrategyEnum implements ArrayValuable<Integer> {

    DISABLE_OPTION(1, "禁选该项"),
    STOP_COLLECT(2, "提示停收");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyQuotaFullStrategyEnum::getStrategy).toArray(Integer[]::new);

    /**
     * 满额策略
     */
    private final Integer strategy;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
