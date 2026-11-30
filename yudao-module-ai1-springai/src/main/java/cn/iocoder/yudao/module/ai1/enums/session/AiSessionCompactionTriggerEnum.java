package cn.iocoder.yudao.module.ai1.enums.session;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * AI 会话上下文压缩触发方式的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSessionCompactionTriggerEnum {

    AUTO("auto", "请求前压缩"), // 首个对话请求之前，估算达到阈值
    REACTIVE("reactive", "超窗后补救"); // 首个对话请求被供应商明确拒为输入超窗后的补救

    /**
     * 触发方式
     */
    private final String trigger;
    /**
     * 名称
     */
    private final String name;

}
