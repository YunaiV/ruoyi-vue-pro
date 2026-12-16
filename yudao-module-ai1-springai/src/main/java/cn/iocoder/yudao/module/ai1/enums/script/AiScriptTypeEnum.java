package cn.iocoder.yudao.module.ai1.enums.script;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

// TODO @AI：新建一个 enums/common，拿过去哈；
/**
 * AI 脚本类型的枚举：Hook、工具共用，对应字典 ai1_script_type
 *
 * 1. Hook：只支持 {@link #BEAN}（内置）、{@link #GROOVY}（自定义）
 * 2. 工具：三种都支持
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiScriptTypeEnum implements ArrayValuable<Integer> {

    BEAN(1, "Spring Bean"), // 代码里的 Spring Bean：内置 Hook 按类全名、内置工具按 beanName 引用
    GROOVY(2, "Groovy"), // 由 Groovy 加载的类，与宿主同一个 JVM、没有隔离；平台开启 java-enabled 后可用
    JAVASCRIPT(3, "JavaScript"); // Rhino 解释执行 function main(input)，只做 JSON 数据转换

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiScriptTypeEnum::getType).toArray(Integer[]::new);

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

    public static boolean isBean(Integer type) {
        return ObjUtil.equal(BEAN.type, type);
    }

    public static boolean isGroovy(Integer type) {
        return ObjUtil.equal(GROOVY.type, type);
    }

    public static boolean isJavaScript(Integer type) {
        return ObjUtil.equal(JAVASCRIPT.type, type);
    }

}
