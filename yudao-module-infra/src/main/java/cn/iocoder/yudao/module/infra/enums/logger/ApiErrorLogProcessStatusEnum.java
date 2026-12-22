package cn.iocoder.yudao.module.infra.enums.logger;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * API 异常数据的处理状态
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum ApiErrorLogProcessStatusEnum implements ArrayValuable<Integer> {

    INIT(0, "未处理"),
    DONE(1, "已处理"),
    IGNORE(2, "已忽略");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ApiErrorLogProcessStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
     */
    private final Integer status;
    /**
     * 状态名
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
