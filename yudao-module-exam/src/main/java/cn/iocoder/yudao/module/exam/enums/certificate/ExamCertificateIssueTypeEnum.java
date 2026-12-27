package cn.iocoder.yudao.module.exam.enums.certificate;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 证书颁发方式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamCertificateIssueTypeEnum implements ArrayValuable<Integer> {

    AUTO(1, "自动颁证"),
    MANUAL(2, "手动颁证");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamCertificateIssueTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 方式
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
