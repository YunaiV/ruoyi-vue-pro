package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

// TODO DONE @AI：有没哪个，是我们 yy 出来的？；PURGING 是我们 yy 的，已删除
/**
 * 问卷状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyStatusEnum implements ArrayValuable<Integer> {

    DRAFT(0, "草稿"),
    COLLECTING(1, "收集中"),
    PAUSED(2, "已暂停");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyStatusEnum::getStatus).toArray(Integer[]::new);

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

}
