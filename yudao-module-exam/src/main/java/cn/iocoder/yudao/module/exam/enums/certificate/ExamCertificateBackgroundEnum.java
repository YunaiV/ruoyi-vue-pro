package cn.iocoder.yudao.module.exam.enums.certificate;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 证书底图枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamCertificateBackgroundEnum implements ArrayValuable<String> {

    CLASSIC("background-1", "经典蓝金荣誉"),
    ENTERPRISE("background-2", "企业红金结业"),
    TECHNOLOGY("background-3", "极简科技认证");

    public static final String[] ARRAYS = Arrays.stream(values()).map(ExamCertificateBackgroundEnum::getKey)
            .toArray(String[]::new);

    /**
     * 标识
     */
    private final String key;
    /**
     * 名称
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
