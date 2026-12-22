package cn.iocoder.yudao.module.infra.enums.codegen;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 代码生成器的字段过滤条件枚举
 */
@AllArgsConstructor
@Getter
public enum CodegenColumnListConditionEnum implements ArrayValuable<String> {

    EQ("="),
    NE("!="),
    GT(">"),
    GTE(">="),
    LT("<"),
    LTE("<="),
    LIKE("LIKE"),
    BETWEEN("BETWEEN");

    public static final String[] ARRAYS = Arrays.stream(values()).map(CodegenColumnListConditionEnum::getCondition).toArray(String[]::new);

    /**
     * 条件
     */
    private final String condition;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
