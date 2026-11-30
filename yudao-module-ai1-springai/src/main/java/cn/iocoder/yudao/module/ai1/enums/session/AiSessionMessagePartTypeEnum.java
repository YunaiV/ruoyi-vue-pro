package cn.iocoder.yudao.module.ai1.enums.session;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 会话消息内容分块类型的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSessionMessagePartTypeEnum implements ArrayValuable<String> {

    TEXT("text", "正文"),
    REASONING("reasoning", "思考"),
    TOOL("tool", "工具调用"),
    COMPACTION("compaction", "上下文压缩"); // 仅摘要消息使用，记录触发方式与覆盖边界

    public static final String[] ARRAYS = Arrays.stream(values()).map(AiSessionMessagePartTypeEnum::getType).toArray(String[]::new);

    /**
     * 类型
     */
    private final String type;
    /**
     * 名称
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isText(String type) {
        return ObjUtil.equal(TEXT.type, type);
    }

    public static boolean isReasoning(String type) {
        return ObjUtil.equal(REASONING.type, type);
    }

    public static boolean isTool(String type) {
        return ObjUtil.equal(TOOL.type, type);
    }

    public static boolean isCompaction(String type) {
        return ObjUtil.equal(COMPACTION.type, type);
    }

}
