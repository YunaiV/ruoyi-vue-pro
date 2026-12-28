package cn.iocoder.yudao.module.survey.enums.survey;

import cn.hutool.core.collection.ListUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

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
    PAUSED(2, "已暂停"),
    RECYCLED(3, "回收站");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 有效状态：草稿、收集中、已暂停，不含回收站
     */
    public static final List<Integer> ACTIVE_STATUSES = ListUtil.of(
            DRAFT.getStatus(), COLLECTING.getStatus(), PAUSED.getStatus());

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
