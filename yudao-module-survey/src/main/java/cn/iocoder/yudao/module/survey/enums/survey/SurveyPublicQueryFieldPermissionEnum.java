package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷公开查询字段权限枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyPublicQueryFieldPermissionEnum implements ArrayValuable<Integer> {

    HIDDEN(0, "隐藏"),
    READ(1, "可见"),
    WRITE(2, "可修改");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyPublicQueryFieldPermissionEnum::getPermission).toArray(Integer[]::new);

    /**
     * 字段权限
     */
    private final Integer permission;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
