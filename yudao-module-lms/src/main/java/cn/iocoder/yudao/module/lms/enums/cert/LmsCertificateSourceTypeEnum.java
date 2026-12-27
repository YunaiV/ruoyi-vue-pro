package cn.iocoder.yudao.module.lms.enums.cert;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 证书来源类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsCertificateSourceTypeEnum implements ArrayValuable<Integer> {

    COURSE(1, "课程证书"),
    PLAN(2, "计划证书"),
    REISSUE(3, "撤销后补发");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsCertificateSourceTypeEnum::getType).toArray(Integer[]::new);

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
