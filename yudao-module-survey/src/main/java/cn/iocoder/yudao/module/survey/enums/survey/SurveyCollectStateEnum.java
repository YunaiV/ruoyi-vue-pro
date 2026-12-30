package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷对外收集状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyCollectStateEnum implements ArrayValuable<Integer> {

    NOT_STARTED(0, "未开始"),
    OPEN(1, "收集中"),
    PAUSED(2, "已暂停"),
    FULL(3, "已满额"),
    ENDED(4, "已结束"),
    NEED_LOGIN(5, "需要登录后填写"),
    NOT_IN_PERIOD(6, "不在可填写时段");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyCollectStateEnum::getState).toArray(Integer[]::new);

    /**
     * 状态
     */
    private final Integer state;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
