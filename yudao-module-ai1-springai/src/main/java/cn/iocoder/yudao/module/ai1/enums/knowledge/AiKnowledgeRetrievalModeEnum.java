package cn.iocoder.yudao.module.ai1.enums.knowledge;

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

    // TODO DONE @AI：我们的习惯，是不是 1，,2，,3 哈？！是的；但该值已存入 ai1_knowledge.retrieval_mode，前端也按字符串传，改成数字要同时改 SQL、历史数据与前端，本轮不动这三处，先保留字符串
    // TODO @AI：改，我们还没上线噢；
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
