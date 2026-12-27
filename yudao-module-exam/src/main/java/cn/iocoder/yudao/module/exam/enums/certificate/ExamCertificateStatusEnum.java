package cn.iocoder.yudao.module.exam.enums.certificate;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 证书状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamCertificateStatusEnum implements ArrayValuable<Integer> {

    VALID(1, "生效"),
    REVOKED(2, "已吊销");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamCertificateStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 状态
     */
    private final Integer status;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
