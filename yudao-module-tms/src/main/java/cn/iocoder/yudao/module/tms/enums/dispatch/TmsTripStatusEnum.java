package cn.iocoder.yudao.module.tms.enums.dispatch;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/**
 * TMS 派车单状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsTripStatusEnum implements ArrayValuable<Integer> {

    PENDING_DEPART(10, "待发车"),
    RUNNING(20, "运输中"),
    FINISHED(30, "已完成"),
    CANCELED(40, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsTripStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 未作废的派车单状态
     */
    public static final List<Integer> ACTIVE_STATUSES = Arrays.asList(
            PENDING_DEPART.getStatus(), RUNNING.getStatus(), FINISHED.getStatus());

    /**
     * 派车单状态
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

    /**
     * 获得派车单状态的名称，不存在时返回空字符串
     *
     * @param status 派车单状态
     * @return 名称
     */
    public static String getName(Integer status) {
        return Arrays.stream(values()).filter(item -> item.getStatus().equals(status))
                .map(TmsTripStatusEnum::getName).findFirst().orElse("");
    }

}
