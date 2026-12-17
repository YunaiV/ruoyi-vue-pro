package cn.iocoder.yudao.module.ai1.enums.knowledge;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 知识库文档导入结果的枚举
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum AiKnowledgeDocumentImportResultEnum implements ArrayValuable<Integer> {

    IMPORT(0, "正常导入"),
    REJECT(1, "拒绝"), // 整批不能提交
    SKIP(2, "跳过"),
    OVERWRITE(3, "覆盖"), // 覆盖旧文档
    CONFLICT(4, "不导入"); // 覆盖有歧义、旧文档处理中、批内重复

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiKnowledgeDocumentImportResultEnum::getValue).toArray(Integer[]::new);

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

    public static AiKnowledgeDocumentImportResultEnum ofValue(Integer value) {
        return Arrays.stream(values()).filter(item -> ObjUtil.equal(item.getValue(), value)).findFirst().orElse(null);
    }

}
