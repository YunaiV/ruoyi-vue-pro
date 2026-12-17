package cn.iocoder.yudao.module.ai1.enums.safety;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 敏感词命中动作的枚举
 *
 * 1. 阻断：用户输入命中时拒绝发送，并要求模型拒答相关话题
 * 2. 替换：用户输入里命中的词替换成替换文本后再发送，并要求模型回复时用替换文本代替
 * 3. 仅告警：只记录日志，照常发送
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSensitiveWordActionEnum implements ArrayValuable<Integer> {

    BLOCK(1, "阻断"),
    REPLACE(2, "替换"),
    WARN(3, "仅告警");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiSensitiveWordActionEnum::getAction).toArray(Integer[]::new);

    /**
     * 动作
     */
    private final Integer action;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static AiSensitiveWordActionEnum valueOf(Integer action) {
        return ArrayUtil.firstMatch(item -> item.getAction().equals(action), values());
    }

}
