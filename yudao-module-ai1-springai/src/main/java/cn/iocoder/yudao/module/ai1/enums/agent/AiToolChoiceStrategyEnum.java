package cn.iocoder.yudao.module.ai1.enums.agent;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI Agent 工具选择策略的枚举
 *
 * 对应模型请求的 tool_choice，作用于一条回复里的每次模型请求；没有可用工具时不发送
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiToolChoiceStrategyEnum implements ArrayValuable<Integer> {

    NONE(0, "不使用"), // 带着工具定义，但要求模型不调用工具
    AUTO(1, "自动"), // 由模型决定是否调用工具；不发送 tool_choice
    REQUIRED(2, "必须使用"), // 要求模型调用工具；达到最大迭代轮数后改为不使用，由模型收尾 TODO @AI：是不是 REQUIRED 可以去掉？感觉不是很主流呀。先讨论，这块投入了多少代码量？？？
    SPECIFIC(3, "指定工具"); // 要求模型调用指定的工具；达到最大迭代轮数后改为不使用，由模型收尾

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiToolChoiceStrategyEnum::getStrategy).toArray(Integer[]::new);

    /**
     * 策略
     */
    private final Integer strategy;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static boolean isNone(Integer strategy) {
        return ObjUtil.equal(NONE.strategy, strategy);
    }

    public static boolean isRequired(Integer strategy) {
        return ObjUtil.equal(REQUIRED.strategy, strategy);
    }

    public static boolean isSpecific(Integer strategy) {
        return ObjUtil.equal(SPECIFIC.strategy, strategy);
    }

}
