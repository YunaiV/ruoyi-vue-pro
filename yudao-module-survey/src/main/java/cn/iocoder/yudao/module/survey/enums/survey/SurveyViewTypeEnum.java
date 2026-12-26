package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷列表视角枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyViewTypeEnum implements ArrayValuable<Integer> {

    OWNED(1, "我创建的"),
    COLLABORATED(2, "我协作的"),
    ALL(3, "全部"),
    RECYCLE(4, "回收站");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyViewTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 视角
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
