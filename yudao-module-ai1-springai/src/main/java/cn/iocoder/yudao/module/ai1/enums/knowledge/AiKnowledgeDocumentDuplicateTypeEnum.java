package cn.iocoder.yudao.module.ai1.enums.knowledge;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 知识库文档导入重复类型的枚举
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum AiKnowledgeDocumentDuplicateTypeEnum implements ArrayValuable<Integer> {

    // TODO DONE @AI：使用 int 来搞；按照我们的风格；已改为数字，导入预览 VO 的 duplicateType 同步改为 Integer
    NAME(1, "按文件名重复"),
    CONTENT(2, "按内容重复"),
    NAME_AND_CONTENT(3, "文件名和内容均重复"),
    BATCH(4, "与本批其他文件重复");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiKnowledgeDocumentDuplicateTypeEnum::getValue).toArray(Integer[]::new);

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

    public static AiKnowledgeDocumentDuplicateTypeEnum ofValue(Integer value) {
        return Arrays.stream(values()).filter(item -> ObjUtil.equal(item.getValue(), value)).findFirst().orElse(null);
    }

}
