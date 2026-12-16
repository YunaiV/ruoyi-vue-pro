package cn.iocoder.yudao.module.ai1.enums.agent;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI Agent 类型的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiAgentModeEnum implements ArrayValuable<Integer> {

    LOCAL(1, "本地 ReAct"), // 使用本地的模型、系统指令与挂载的资源
    A2A(2, "远端 A2A"); // 把用户的提问转发给远端的 A2A 智能体；本地的模型、系统指令、挂载的资源都不生效

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiAgentModeEnum::getMode).toArray(Integer[]::new);

    /**
     * 类型
     */
    private final Integer mode;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static boolean isA2a(Integer mode) {
        return ObjUtil.equal(A2A.mode, mode);
    }

}
