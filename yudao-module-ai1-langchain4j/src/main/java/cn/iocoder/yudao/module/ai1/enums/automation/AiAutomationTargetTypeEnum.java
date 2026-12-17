package cn.iocoder.yudao.module.ai1.enums.automation;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 定时任务目标类型的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiAutomationTargetTypeEnum implements ArrayValuable<Integer> {

    AGENT(1, "Agent"), // 新建会话，发送触发输入
    WORKFLOW(2, "工作流"); // 正式运行线上版本，触发输入作为开始节点参数

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiAutomationTargetTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 类型
     */
    private final Integer type;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static boolean isAgent(Integer type) {
        return ObjUtil.equal(AGENT.type, type);
    }

    public static boolean isWorkflow(Integer type) {
        return ObjUtil.equal(WORKFLOW.type, type);
    }

}
