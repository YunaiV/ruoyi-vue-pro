package cn.iocoder.yudao.module.lms.enums.plan;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 签到方式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsSignTypeEnum implements ArrayValuable<Integer> {

    SCAN(1, "扫码"),
    MANUAL(2, "管理员代签"),
    IMPORT(3, "直播导入"),
    SYSTEM(4, "系统补缺"),
    CODE(5, "口令签到");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsSignTypeEnum::getType).toArray(Integer[]::new);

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
