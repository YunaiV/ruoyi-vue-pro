package cn.iocoder.yudao.module.ai1.enums.knowledge;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 知识库全文索引状态的枚举
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum AiKnowledgeSearchIndexStatusEnum implements ArrayValuable<Integer> {

    NOT_BUILT(0, "未构建"),
    BUILDING(10, "构建中"),
    READY(20, "就绪"),
    FAILED(30, "失败");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiKnowledgeSearchIndexStatusEnum::getValue).toArray(Integer[]::new);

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

    public static AiKnowledgeSearchIndexStatusEnum ofValue(Integer value) {
        return Arrays.stream(values()).filter(item -> ObjUtil.equal(item.getValue(), value)).findFirst().orElse(null);
    }

}
