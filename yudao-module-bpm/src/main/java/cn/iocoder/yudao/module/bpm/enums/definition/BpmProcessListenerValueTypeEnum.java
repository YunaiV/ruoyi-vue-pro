package cn.iocoder.yudao.module.bpm.enums.definition;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * BPM 流程监听器的值类型
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum BpmProcessListenerValueTypeEnum implements ArrayValuable<String> {

    CLASS("class", "Java 类"),
    DELEGATE_EXPRESSION("delegateExpression", "代理表达式"),
    EXPRESSION("expression", "表达式");

    public static final String[] ARRAYS = Arrays.stream(values()).map(BpmProcessListenerValueTypeEnum::getType).toArray(String[]::new);

    /**
     * 类型
     */
    private final String type;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
