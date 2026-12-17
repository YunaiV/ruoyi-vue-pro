package cn.iocoder.yudao.module.ai1.enums.knowledge;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 知识库上传去重策略的枚举
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum AiKnowledgeDedupStrategyEnum implements ArrayValuable<Integer> {

    NONE(0, "不判重"),
    BY_NAME(1, "按文件名"),
    BY_CONTENT(2, "按内容"),
    BY_NAME_OR_CONTENT(3, "按文件名或内容");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiKnowledgeDedupStrategyEnum::getValue).toArray(Integer[]::new);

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

    public static AiKnowledgeDedupStrategyEnum ofValue(Integer value) {
        return Arrays.stream(values()).filter(item -> ObjUtil.equal(item.getValue(), value)).findFirst().orElse(null);
    }

}
