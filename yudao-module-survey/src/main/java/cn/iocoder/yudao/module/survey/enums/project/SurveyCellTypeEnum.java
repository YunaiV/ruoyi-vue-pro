package cn.iocoder.yudao.module.survey.enums.project;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷单元格类型枚举，用于矩阵列与填空项
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyCellTypeEnum implements ArrayValuable<String> {

    TEXT("text", "文本"),
    NUMBER("number", "数字"),
    SELECT("select", "下拉"),
    RADIO("radio", "单选"),
    CHECKBOX("checkbox", "多选"),
    DATE("date", "日期");

    public static final String[] ARRAYS = Arrays.stream(values()).map(SurveyCellTypeEnum::getType).toArray(String[]::new);

    /**
     * 类型
     */
    private final String type;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static SurveyCellTypeEnum of(String type) {
        return ArrayUtil.firstMatch(item -> item.getType().equals(type), values());
    }

    /**
     * 是否从选项中选择
     *
     * @return 是否选择类
     */
    public boolean isChoice() {
        return this == SELECT || this == RADIO || this == CHECKBOX;
    }

}
