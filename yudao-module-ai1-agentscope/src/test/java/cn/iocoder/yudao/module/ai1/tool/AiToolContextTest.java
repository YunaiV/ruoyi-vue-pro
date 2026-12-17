package cn.iocoder.yudao.module.ai1.tool;

import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.enums.agent.AiToolChoiceStrategyEnum;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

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

    @Test
    public void testGetToolChoiceStrategy_toolBudgetExhausted() {
        // 准备参数：不限制轮数，只按工具调用预算判断
        AtomicBoolean exhausted = new AtomicBoolean();
        AiToolContext required = AiToolContext.builder().toolBudgetExhausted(exhausted::get)
                .agent(new AiAgentDO().setToolChoiceStrategy(AiToolChoiceStrategyEnum.REQUIRED.getStrategy())).build();
        AiToolContext specific = AiToolContext.builder().toolBudgetExhausted(exhausted::get).agent(new AiAgentDO()
                .setToolChoiceStrategy(AiToolChoiceStrategyEnum.SPECIFIC.getStrategy()).setToolChoiceName("order_query")).build();
        AiToolContext auto = AiToolContext.builder().toolBudgetExhausted(exhausted::get)
                .agent(new AiAgentDO().setToolChoiceStrategy(AiToolChoiceStrategyEnum.AUTO.getStrategy())).build();

        // 断言：预算未用完时照常
        assertEquals(AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), required.getToolChoiceStrategy());
        assertEquals(AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), specific.getToolChoiceStrategy());
        // 断言：预算用完后强制的策略改为不使用，自动不改
        exhausted.set(true);
        assertEquals(AiToolChoiceStrategyEnum.NONE.getStrategy(), required.getToolChoiceStrategy());
        assertEquals(AiToolChoiceStrategyEnum.NONE.getStrategy(), specific.getToolChoiceStrategy());
        assertEquals(AiToolChoiceStrategyEnum.AUTO.getStrategy(), auto.getToolChoiceStrategy());
    }

    @Test
    public void testToolThreads_interrupt() throws Exception {
        // 准备参数：工具线程登记后阻塞等待
        AiToolContext.ToolThreads toolThreads = new AiToolContext.ToolThreads();
        CountDownLatch entered = new CountDownLatch(1);
        AtomicBoolean interrupted = new AtomicBoolean();
        AtomicBoolean flagAfterExit = new AtomicBoolean(true);
        Thread toolThread = new Thread(() -> {
            toolThreads.enter();
            try {
                entered.countDown();
                Thread.sleep(10_000);
            } catch (InterruptedException e) {
                // 与工作流工具一致：恢复中断标志
                interrupted.set(true);
                Thread.currentThread().interrupt();
            } finally {
                toolThreads.exit();
            }
            flagAfterExit.set(Thread.currentThread().isInterrupted());
        });
        toolThread.start();
        assertTrue(entered.await(5, TimeUnit.SECONDS));

        // 调用
        toolThreads.interrupt();
        toolThread.join(5_000);

        // 断言：执行中的线程被中断；注销时清除由停止设置的中断标志，池化线程不带到下一个任务
        assertFalse(toolThread.isAlive());
        assertTrue(interrupted.get());
        assertFalse(flagAfterExit.get());
        // 断言：停止之后不再登记新线程
        assertThrows(CancellationException.class, toolThreads::enter);
    }

    @Test
    public void testToolThreads_keepExistingInterrupt() {
        // 准备参数：停止前已被中断的线程（如 worker 线程直接执行续接工具）
        AiToolContext.ToolThreads toolThreads = new AiToolContext.ToolThreads();
        toolThreads.enter();
        Thread.currentThread().interrupt();

        try {
            // 调用
            toolThreads.interrupt();
            toolThreads.exit();

            // 断言：不是这里设置的中断标志，注销时保留
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

}
