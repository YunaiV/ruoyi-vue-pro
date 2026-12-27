package cn.iocoder.yudao.module.lms.enums.cert;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 证书模板类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsCertTemplateTypeEnum implements ArrayValuable<Integer> {

    TRAINING(1, "培训结业"),
    COMPLIANCE(2, "合规上岗"),
    HONOR(3, "荣誉表彰");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsCertTemplateTypeEnum::getType).toArray(Integer[]::new);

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
