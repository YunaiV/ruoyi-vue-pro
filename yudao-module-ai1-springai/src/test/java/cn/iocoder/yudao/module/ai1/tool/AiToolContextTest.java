package cn.iocoder.yudao.module.ai1.tool;

import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.enums.agent.AiToolChoiceStrategyEnum;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiToolContext} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiToolContextTest {

    @Test
    public void testIsIterationExceeded() {
        // 最大迭代 2 轮：第三轮超出
        AiToolContext context = AiToolContext.builder().maxIterations(2).build();
        assertFalse(context.isIterationExceeded());
        context.getIteration().set(2);
        assertFalse(context.isIterationExceeded());
        context.getIteration().set(3);
        assertTrue(context.isIterationExceeded());

        // 不限制（0）
        AiToolContext unlimited = AiToolContext.builder().build();
        unlimited.getIteration().set(100);
        assertFalse(unlimited.isIterationExceeded());
    }

    @Test
    public void testGetToolChoiceStrategy() {
        // 没有 Agent、Agent 没有设置：为空，按自动
        assertNull(AiToolContext.builder().build().getToolChoiceStrategy());
        assertNull(AiToolContext.builder().agent(new AiAgentDO()).build().getToolChoiceStrategy());
        assertNull(AiToolContext.builder().build().getToolChoiceName());

        // 必须使用：未达最大迭代轮数时照常；已达时改为不使用，让模型收尾
        AiToolContext required = AiToolContext.builder().maxIterations(2)
                .agent(new AiAgentDO().setToolChoiceStrategy(AiToolChoiceStrategyEnum.REQUIRED.getStrategy())).build();
        assertEquals(AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), required.getToolChoiceStrategy());
        required.getIteration().set(1);
        assertEquals(AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), required.getToolChoiceStrategy());
        required.getIteration().set(2);
        assertEquals(AiToolChoiceStrategyEnum.NONE.getStrategy(), required.getToolChoiceStrategy());

        // 指定工具：同上，并返回工具名称
        AiToolContext specific = AiToolContext.builder().maxIterations(1).agent(new AiAgentDO()
                .setToolChoiceStrategy(AiToolChoiceStrategyEnum.SPECIFIC.getStrategy()).setToolChoiceName("order_query")).build();
        assertEquals(AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), specific.getToolChoiceStrategy());
        assertEquals("order_query", specific.getToolChoiceName());
        specific.getIteration().set(1);
        assertEquals(AiToolChoiceStrategyEnum.NONE.getStrategy(), specific.getToolChoiceStrategy());

        // 自动：已达最大迭代轮数也不改；不限制轮数（0）时「必须使用」不改
        AiToolContext auto = AiToolContext.builder().maxIterations(1)
                .agent(new AiAgentDO().setToolChoiceStrategy(AiToolChoiceStrategyEnum.AUTO.getStrategy())).build();
        auto.getIteration().set(5);
        assertEquals(AiToolChoiceStrategyEnum.AUTO.getStrategy(), auto.getToolChoiceStrategy());
        AiToolContext unlimited = AiToolContext.builder()
                .agent(new AiAgentDO().setToolChoiceStrategy(AiToolChoiceStrategyEnum.REQUIRED.getStrategy())).build();
        unlimited.getIteration().set(100);
        assertEquals(AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), unlimited.getToolChoiceStrategy());
    }

}
