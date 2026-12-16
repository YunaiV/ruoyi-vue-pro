package cn.iocoder.yudao.module.ai1.enums.hook;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI Hook 类型的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiHookTypeEnum implements ArrayValuable<Integer> {

    // TODO @AI：是不是 hook、工作流的代码，公用一个？内置（bean）、js（）、groovy；更加统一点；
    BUILTIN(1, "内置"), // 代码里的 Spring Bean，由系统同步，只能开启、停用
    CUSTOM(2, "自定义"); // JAVA 脚本，由 Groovy 加载

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiHookTypeEnum::getType).toArray(Integer[]::new);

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

    public static boolean isBuiltin(Integer type) {
        return ObjUtil.equal(BUILTIN.type, type);
    }

    public static boolean isCustom(Integer type) {
        return ObjUtil.equal(CUSTOM.type, type);
    }

}
