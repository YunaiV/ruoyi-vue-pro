package cn.iocoder.yudao.module.ai1.enums.tool;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

// TODO @AI：看看我写的某个枚举，专门说了这个类型；
/**
 * AI 工具脚本语言的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiToolScriptLangEnum implements ArrayValuable<String> {

    JAVA("JAVA", "Java"), // 由 Groovy 加载，与宿主同一个 JVM，没有隔离
    JAVASCRIPT("JAVASCRIPT", "JavaScript"); // 由 Rhino 解释执行，只做 JSON 数据转换

    public static final String[] ARRAYS = Arrays.stream(values()).map(AiToolScriptLangEnum::getLang).toArray(String[]::new);

    /**
     * 语言
     */
    private final String lang;
    /**
     * 名称
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isJava(String lang) {
        return ObjUtil.equal(JAVA.lang, lang);
    }

}
