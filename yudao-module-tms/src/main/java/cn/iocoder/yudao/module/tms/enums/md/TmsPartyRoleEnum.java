package cn.iocoder.yudao.module.tms.enums.md;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 协同账号角色枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsPartyRoleEnum implements ArrayValuable<Integer> {

    DEFAULT(0, "默认"),
    BUSINESS(1, "业务"),
    FINANCE(2, "财务");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsPartyRoleEnum::getRole)
            .toArray(Integer[]::new);

    /**
     * 协同账号角色
     */
    private final Integer role;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
