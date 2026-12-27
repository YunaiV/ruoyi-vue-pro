package cn.iocoder.yudao.module.tms.enums.transit;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 在途节点类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsTrackEventTypeEnum implements ArrayValuable<Integer> {

    LOAD(10, "装货"),
    DEPART(20, "发车"),
    PASS(30, "途经"),
    ARRIVE(40, "到达"),
    UNLOAD(50, "卸货"),
    SIGN(60, "签收");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsTrackEventTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 在途节点类型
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

    /**
     * 获得在途节点类型的名称，不存在时返回空字符串
     *
     * @param type 在途节点类型
     * @return 名称
     */
    public static String getName(Integer type) {
        return Arrays.stream(values()).filter(item -> item.getType().equals(type))
                .map(TmsTrackEventTypeEnum::getName).findFirst().orElse("");
    }

}
