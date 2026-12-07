package cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.strategy.form;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.collection.ListUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import org.assertj.core.util.Sets;
import org.flowable.engine.delegate.DelegateExecution;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.stubbing.Answer;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link BpmTaskCandidateFormDeptLeaderStrategy} 的单元测试类
 *
 * @author 芋道源码
 */
public class BpmTaskCandidateFormDeptLeaderStrategyTest extends BaseMockitoUnitTest {

    @InjectMocks
    private BpmTaskCandidateFormDeptLeaderStrategy strategy;

    @Mock
    private DeptApi deptApi;

    @Test
    public void testValidateParam() {
        // 调用，无异常
        strategy.validateParam("deptId|2");
        // 调用，并断言异常：缺少部门层级、部门层级不大于 0
        assertThrows(IllegalArgumentException.class, () -> strategy.validateParam("deptId"));
        assertThrows(IllegalArgumentException.class, () -> strategy.validateParam("deptId|0"));
    }

    @Test
    public void testCalculateUsersByTask() {
        // 准备参数（表单内部门字段 deptId，向上取 2 级部门负责人）
        String param = "deptId|2";
        // mock 方法
        DelegateExecution execution = mock(DelegateExecution.class);
        when(execution.getVariable("deptId")).thenReturn(10L);
        mockDeptApi();

        // 调用
        Set<Long> userIds = strategy.calculateUsersByTask(execution, param);
        // 断言：本部门负责人、上级部门负责人
        assertEquals(Sets.newLinkedHashSet(11L, 1001L), userIds);
    }

    @Test
    public void testCalculateUsersByActivity() {
        // 准备参数（表单内部门字段是多选部门，只取 1 级部门负责人）
        String param = "deptIds|1";
        Map<String, Object> processVariables = new HashMap<>();
        processVariables.put("deptIds", ListUtil.of(10L, 20L));
        // mock 方法
        mockDeptApi();

        // 调用
        Set<Long> userIds = strategy.calculateUsersByActivity(null, null, param,
                null, null, processVariables);
        // 断言
        assertEquals(Sets.newLinkedHashSet(11L, 21L), userIds);
    }

    @Test
    public void testCalculateUsersByActivity_noVariable() {
        // 调用，并断言：表单没有该字段、没有流程变量时，没有审批人
        assertTrue(CollUtil.isEmpty(strategy.calculateUsersByActivity(null, null, "deptId|1",
                null, null, new HashMap<>())));
        assertTrue(CollUtil.isEmpty(strategy.calculateUsersByActivity(null, null, "deptId|1",
                null, null, null)));
    }

    private void mockDeptApi() {
        when(deptApi.getDept(any())).thenAnswer((Answer<DeptRespDTO>) invocationOnMock -> {
            Long deptId = invocationOnMock.getArgument(0);
            return randomPojo(DeptRespDTO.class, o -> o.setId(deptId).setParentId(deptId * 100).setLeaderUserId(deptId + 1));
        });
    }

}
