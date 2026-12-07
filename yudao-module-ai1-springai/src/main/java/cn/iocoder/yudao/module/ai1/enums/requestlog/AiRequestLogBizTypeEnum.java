package cn.iocoder.yudao.module.ai1.enums.requestlog;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 请求日志业务类型的枚举
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum AiRequestLogBizTypeEnum implements ArrayValuable<Integer> {

    CHAT(1, "聊天"),
    WRITE(2, "写作"),
    MIND_MAP(3, "思维导图"),
    AGENT_DRAFT(4, "Agent 草稿"),
    MEMORY(5, "长期记忆"),
    SESSION_SUMMARY(6, "会话摘要"),
    WORKFLOW(7, "工作流");

    /**
     * 类型
     */
    private final Integer type;
    /**
     * 类型名
     */
    private final String name;

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiRequestLogBizTypeEnum::getType).toArray(Integer[]::new);

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
