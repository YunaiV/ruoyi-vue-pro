package cn.iocoder.yudao.module.ai1.enums.knowledge;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 知识库上传去重冲突动作的枚举
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum AiKnowledgeDedupActionEnum implements ArrayValuable<Integer> {

    REJECT(0, "拒绝"),
    SKIP(1, "跳过"),
    OVERWRITE(2, "覆盖");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiKnowledgeDedupActionEnum::getValue).toArray(Integer[]::new);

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

    public static AiKnowledgeDedupActionEnum ofValue(Integer value) {
        return Arrays.stream(values()).filter(item -> ObjUtil.equal(item.getValue(), value)).findFirst().orElse(null);
    }

}
