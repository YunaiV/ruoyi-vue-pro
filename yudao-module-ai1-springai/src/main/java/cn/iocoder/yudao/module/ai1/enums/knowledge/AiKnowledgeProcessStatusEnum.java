package cn.iocoder.yudao.module.ai1.enums.knowledge;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 知识库文档处理状态的枚举
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum AiKnowledgeProcessStatusEnum implements ArrayValuable<Integer> {

    PENDING(0, "待处理"),
    PARSING(1, "解析中"),
    PROCESSING(2, "处理中"),
    COMPLETED(3, "处理完成"),
    FAILED(4, "处理失败");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiKnowledgeProcessStatusEnum::getValue).toArray(Integer[]::new);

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

    public static AiKnowledgeProcessStatusEnum ofValue(Integer value) {
        return Arrays.stream(values()).filter(item -> ObjUtil.equal(item.getValue(), value)).findFirst().orElse(null);
    }

}
