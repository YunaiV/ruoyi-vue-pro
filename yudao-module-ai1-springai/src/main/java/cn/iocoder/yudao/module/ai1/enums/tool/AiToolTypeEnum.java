package cn.iocoder.yudao.module.ai1.enums.tool;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

// TODO @AI：如果这样，是不是就不用区分这个了？各种实现方式。
/**
 * AI 工具类型的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiToolTypeEnum implements ArrayValuable<String> {

    BUILTIN("BUILTIN", "内置"),
    CUSTOM("CUSTOM", "自定义脚本");

    public static final String[] ARRAYS = Arrays.stream(values()).map(AiToolTypeEnum::getType).toArray(String[]::new);

    /**
     * 类型
     */
    private final String type;
    /**
     * 名称
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isBuiltin(String type) {
        return ObjUtil.equal(BUILTIN.type, type);
    }

    public static boolean isCustom(String type) {
        return ObjUtil.equal(CUSTOM.type, type);
    }

}
