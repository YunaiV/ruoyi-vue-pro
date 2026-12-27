package cn.iocoder.yudao.module.tms.enums.md;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * TMS 证照类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsCertTypeEnum implements ArrayValuable<Integer> {

    CARRIER_LICENSE(11, "道路运输经营许可证", TmsCertOwnerTypeEnum.CARRIER, false),
    VEHICLE_LICENSE(21, "行驶证", TmsCertOwnerTypeEnum.VEHICLE, true),
    VEHICLE_TRANSPORT(22, "道路运输证", TmsCertOwnerTypeEnum.VEHICLE, false),
    VEHICLE_COMPULSORY(23, "交强险", TmsCertOwnerTypeEnum.VEHICLE, false),
    VEHICLE_COMMERCIAL(24, "商业险", TmsCertOwnerTypeEnum.VEHICLE, false),
    DRIVER_LICENSE(31, "驾驶证", TmsCertOwnerTypeEnum.DRIVER, true),
    DRIVER_QUALIFICATION(32, "从业资格证", TmsCertOwnerTypeEnum.DRIVER, false);

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsCertTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 类型
     */
    private final Integer type;
    /**
     * 名称
     */
    private final String name;
    /**
     * 归属类型
     */
    private final TmsCertOwnerTypeEnum ownerType;
    /**
     * 未录入时是否禁派
     */
    private final boolean missingBlocked;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    /**
     * 按类型查找证照类型
     *
     * @param type 类型
     * @return 证照类型，不存在时返回 null
     */
    public static TmsCertTypeEnum valueOfType(Integer type) {
        return Arrays.stream(values()).filter(item -> item.getType().equals(type)).findFirst().orElse(null);
    }

    /**
     * 获得派车时需要检查的证照类型
     *
     * @param ownerType 归属类型
     * @param trailer 是否挂车，挂车不检查保险
     * @return 证照类型列表
     */
    public static List<TmsCertTypeEnum> getCheckTypes(TmsCertOwnerTypeEnum ownerType, boolean trailer) {
        return Arrays.stream(values()).filter(item -> item.getOwnerType() == ownerType)
                .filter(item -> !trailer || (item != VEHICLE_COMPULSORY && item != VEHICLE_COMMERCIAL))
                .collect(Collectors.toList());
    }

}
