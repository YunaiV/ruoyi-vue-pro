package cn.iocoder.yudao.module.infra.enums.job;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 任务日志的状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum JobLogStatusEnum implements ArrayValuable<Integer> {

    RUNNING(0), // 运行中
    SUCCESS(1), // 成功
    FAILURE(2); // 失败

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(JobLogStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
     */
    private final Integer status;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
