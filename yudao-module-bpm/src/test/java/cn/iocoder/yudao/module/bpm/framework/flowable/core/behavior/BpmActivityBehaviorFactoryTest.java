package cn.iocoder.yudao.module.bpm.framework.flowable.core.behavior;

import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.impl.bpmn.behavior.UserTaskActivityBehavior;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * {@link BpmActivityBehaviorFactory} 的单元测试类
 *
 * 只验证工厂创建的是 BPM 自定义的行为类；行为自身的逻辑，由真实引擎的测试覆盖
 *
 * @author 芋道源码
 */
public class BpmActivityBehaviorFactoryTest {

    private final BpmActivityBehaviorFactory factory = new BpmActivityBehaviorFactory();

    @Test
    public void testCreateUserTaskActivityBehavior() {
        // 调用，并断言：普通用户任务使用自定义行为，而不是 Flowable 默认实现
        assertInstanceOf(BpmUserTaskActivityBehavior.class, factory.createUserTaskActivityBehavior(buildUserTask()));
    }

    @Test
    public void testCreateParallelMultiInstanceBehavior() {
        // 准备参数
        UserTask userTask = buildUserTask();
        UserTaskActivityBehavior innerBehavior = factory.createUserTaskActivityBehavior(userTask);

        // 调用
        Object behavior = factory.createParallelMultiInstanceBehavior(userTask, innerBehavior);
        // 断言：并行会签使用自定义行为，并包住传入的用户任务行为
        assertInstanceOf(BpmParallelMultiInstanceBehavior.class, behavior);
        assertSame(innerBehavior, ((BpmParallelMultiInstanceBehavior) behavior).getInnerActivityBehavior());
    }

    @Test
    public void testCreateSequentialMultiInstanceBehavior() {
        // 准备参数
        UserTask userTask = buildUserTask();
        UserTaskActivityBehavior innerBehavior = factory.createUserTaskActivityBehavior(userTask);

        // 调用
        Object behavior = factory.createSequentialMultiInstanceBehavior(userTask, innerBehavior);
        // 断言：串行会签使用自定义行为，并包住传入的用户任务行为
        assertInstanceOf(BpmSequentialMultiInstanceBehavior.class, behavior);
        assertSame(innerBehavior, ((BpmSequentialMultiInstanceBehavior) behavior).getInnerActivityBehavior());
    }

    private static UserTask buildUserTask() {
        UserTask userTask = new UserTask();
        userTask.setId("task1");
        userTask.setName("部门经理审批");
        return userTask;
    }

}
