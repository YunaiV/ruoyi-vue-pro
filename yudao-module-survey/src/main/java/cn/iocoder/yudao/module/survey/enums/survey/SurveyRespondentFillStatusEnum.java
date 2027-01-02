package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 填报对象的填写状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyRespondentFillStatusEnum implements ArrayValuable<Integer> {

    UNFILLED(0, "未填写"),
    DRAFT(1, "暂存中"), // 没有提交过，且存在未过期的云端暂存草稿
    FILLED(2, "已填写"),
    VISITED(3, "已访问"); // 打开过表单，但没有提交过，也没有暂存草稿

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyRespondentFillStatusEnum::getStatus).toArray(Integer[]::new);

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
