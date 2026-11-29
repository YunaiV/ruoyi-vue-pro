package cn.iocoder.yudao.module.ai1.enums.knowledge;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 知识库检索融合策略的枚举
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum AiKnowledgeFusionStrategyEnum implements ArrayValuable<Integer> {

    RRF(1, "RRF"),
    WEIGHTED_SUM(2, "加权和");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiKnowledgeFusionStrategyEnum::getValue).toArray(Integer[]::new);

    /**
     * 值
     */
    private final Integer value;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static AiKnowledgeFusionStrategyEnum ofValue(Integer value) {
        return Arrays.stream(values()).filter(item -> ObjUtil.equal(item.getValue(), value)).findFirst().orElse(null);
    }

}
