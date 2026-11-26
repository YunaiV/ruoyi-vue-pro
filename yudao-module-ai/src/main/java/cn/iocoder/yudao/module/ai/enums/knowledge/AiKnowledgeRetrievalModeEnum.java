package cn.iocoder.yudao.module.ai.enums.knowledge;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 知识库检索模式的枚举
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum AiKnowledgeRetrievalModeEnum implements ArrayValuable<String> {

    // TODO @AI：我们的习惯，是不是 1，,2，,3 哈？！
    VECTOR("VECTOR", "向量"),
    KEYWORD("KEYWORD", "全文"),
    HYBRID("HYBRID", "混合");

    public static final String[] ARRAYS = Arrays.stream(values()).map(AiKnowledgeRetrievalModeEnum::getValue).toArray(String[]::new);

    /**
     * 值
     */
    private final String value;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static AiKnowledgeRetrievalModeEnum ofValue(String value) {
        return Arrays.stream(values()).filter(item -> ObjUtil.equal(item.getValue(), value)).findFirst().orElse(null);
    }

}
