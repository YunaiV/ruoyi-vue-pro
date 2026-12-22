package cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.strategy.form;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.collection.ListUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import org.assertj.core.util.Sets;
import org.flowable.engine.delegate.DelegateExecution;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link BpmTaskCandidateFormUserStrategy} 的单元测试类
 *
 * @author 芋道源码
 */
public class BpmTaskCandidateFormUserStrategyTest extends BaseMockitoUnitTest {

    @InjectMocks
    private BpmTaskCandidateFormUserStrategy strategy;

    @Test
    public void testCalculateUsersByTask() {
        // 准备参数（param 是表单内的用户字段）
        String param = "userIds";
        // mock 方法（表单字段是多选用户）
        DelegateExecution execution = mock(DelegateExecution.class);
        when(execution.getVariable("userIds")).thenReturn(ListUtil.of(2L, 1L));

        // 调用
        Set<Long> userIds = strategy.calculateUsersByTask(execution, param);
        // 断言：保持表单内的顺序
        assertEquals(ListUtil.of(2L, 1L), ListUtil.toList(userIds));
    }

    @Test
    public void testCalculateUsersByActivity() {
        // 准备参数（表单字段是单选用户）
        Map<String, Object> processVariables = new HashMap<>();
        processVariables.put("userId", 1L);

        // 调用，并断言
        assertEquals(Sets.newLinkedHashSet(1L), strategy.calculateUsersByActivity(null, null, "userId",
                null, null, processVariables));

        // 调用，并断言：表单没有该字段、没有流程变量时，没有审批人
        assertTrue(CollUtil.isEmpty(strategy.calculateUsersByActivity(null, null, "deptId",
                null, null, processVariables)));
        assertTrue(CollUtil.isEmpty(strategy.calculateUsersByActivity(null, null, "userId",
                null, null, null)));
    }

}
