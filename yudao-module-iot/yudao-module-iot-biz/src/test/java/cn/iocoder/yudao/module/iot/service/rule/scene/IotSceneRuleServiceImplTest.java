package cn.iocoder.yudao.module.iot.service.rule.scene;

import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.util.ReflectUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.spring.SpringExpressionUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.controller.admin.rule.vo.scene.IotSceneRuleSaveReqVO;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.enums.device.IotDeviceStateEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDevicePropertyDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.product.IotProductDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.IotSceneRuleDO;
import cn.iocoder.yudao.module.iot.enums.rule.IotSceneRuleActionTypeEnum;
import cn.iocoder.yudao.module.iot.enums.rule.IotSceneRuleConditionOperatorEnum;
import cn.iocoder.yudao.module.iot.enums.rule.IotSceneRuleConditionTypeEnum;
import cn.iocoder.yudao.module.iot.enums.rule.IotSceneRuleTriggerTypeEnum;
import cn.iocoder.yudao.module.iot.dal.mysql.rule.IotSceneRuleMapper;
import cn.iocoder.yudao.module.iot.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.service.device.property.IotDevicePropertyService;
import cn.iocoder.yudao.module.iot.service.product.IotProductService;
import cn.iocoder.yudao.module.iot.service.rule.scene.action.IotSceneRuleAction;
import cn.iocoder.yudao.module.iot.service.rule.scene.matcher.IotSceneRuleMatcherManager;
import cn.iocoder.yudao.module.iot.service.rule.scene.timer.IotSceneRuleTimerHandler;
import cn.iocoder.yudao.module.iot.service.rule.scene.timer.IotTimerConditionEvaluator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.RULE_SCENE_IS_DISABLE;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.RULE_SCENE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link IotSceneRuleServiceImpl} 的简化单元测试类
 * 使用 Mockito 进行纯单元测试，不依赖 Spring 容器；定时触发器条件组的用例见 {@link TimerConditionTest}
 *
 * @author 芋道源码
 */
public class IotSceneRuleServiceImplTest extends BaseMockitoUnitTest {

    /**
     * 场景规则编号
     */
    private static final Long SCENE_RULE_ID = 1L;
    /**
     * 租户编号
     */
    private static final Long TENANT_ID = 1L;
    /**
     * 设备编号
     */
    private static final Long DEVICE_ID = 100L;
    /**
     * 属性标识符
     */
    private static final String PROPERTY_IDENTIFIER = "temperature";

    @InjectMocks
    private IotSceneRuleServiceImpl sceneRuleService;

    @Mock
    private IotSceneRuleMapper sceneRuleMapper;
    @Mock
    private List<IotSceneRuleAction> sceneRuleActions;
    @Mock
    private IotSceneRuleTimerHandler timerHandler;
    @Mock
    private IotTimerConditionEvaluator timerConditionEvaluator;
    @Mock
    private IotSceneRuleMatcherManager sceneRuleMatcherManager;
    @Mock
    private IotProductService productService;
    @Mock
    private IotDeviceService deviceService;
    @Mock
    private IotSceneRuleAction sceneRuleAction;

    @Test
    public void testCreateScene_rule_success() {
        // 准备参数
        IotSceneRuleSaveReqVO createReqVO = randomPojo(IotSceneRuleSaveReqVO.class, o -> {
            o.setId(null);
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setTriggers(Collections.singletonList(randomPojo(IotSceneRuleDO.Trigger.class)));
            o.setActions(Collections.singletonList(randomPojo(IotSceneRuleDO.Action.class)));
        });

        // Mock 行为
        Long expectedId = randomLongId();
        when(sceneRuleMapper.insert(any(IotSceneRuleDO.class))).thenAnswer(invocation -> {
            IotSceneRuleDO sceneRule = invocation.getArgument(0);
            sceneRule.setId(expectedId);
            return 1;
        });

        // 调用
        Long sceneRuleId = sceneRuleService.createSceneRule(createReqVO);
        // 断言
        assertEquals(expectedId, sceneRuleId);
        verify(sceneRuleMapper, times(1)).insert(any(IotSceneRuleDO.class));
    }

    @Test
    public void testUpdateScene_rule_success() {
        // 准备参数
        Long id = randomLongId();
        IotSceneRuleSaveReqVO updateReqVO = randomPojo(IotSceneRuleSaveReqVO.class, o -> {
            o.setId(id);
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setTriggers(Collections.singletonList(randomPojo(IotSceneRuleDO.Trigger.class)));
            o.setActions(Collections.singletonList(randomPojo(IotSceneRuleDO.Action.class)));
        });

        // Mock 行为
        IotSceneRuleDO existingSceneRule = randomPojo(IotSceneRuleDO.class, o -> o.setId(id));
        when(sceneRuleMapper.selectById(id)).thenReturn(existingSceneRule);
        when(sceneRuleMapper.updateById(any(IotSceneRuleDO.class))).thenReturn(1);

        // 调用，并断言
        assertDoesNotThrow(() -> sceneRuleService.updateSceneRule(updateReqVO));

        // 验证
        verify(sceneRuleMapper, times(1)).selectById(id);
        verify(sceneRuleMapper, times(1)).updateById(any(IotSceneRuleDO.class));
    }

    @Test
    public void testDeleteSceneRule_success() {
        // 准备参数
        Long id = randomLongId();

        // Mock 行为
        IotSceneRuleDO existingSceneRule = randomPojo(IotSceneRuleDO.class, o -> o.setId(id));
        when(sceneRuleMapper.selectById(id)).thenReturn(existingSceneRule);
        when(sceneRuleMapper.deleteById(id)).thenReturn(1);

        // 调用，并断言
        assertDoesNotThrow(() -> sceneRuleService.deleteSceneRule(id));

        // 验证
        verify(sceneRuleMapper, times(1)).selectById(id);
        verify(sceneRuleMapper, times(1)).deleteById(id);
    }

    @Test
    public void testGetSceneRule() {
        // 准备参数
        Long id = randomLongId();
        IotSceneRuleDO expectedSceneRule = randomPojo(IotSceneRuleDO.class, o -> o.setId(id));

        // Mock 行为
        when(sceneRuleMapper.selectById(id)).thenReturn(expectedSceneRule);

        // 调用
        IotSceneRuleDO result = sceneRuleService.getSceneRule(id);
        // 断言
        assertEquals(expectedSceneRule, result);
        verify(sceneRuleMapper, times(1)).selectById(id);
    }

    @Test
    public void testValidateSceneRuleList_duplicateIds() {
        // 准备参数
        List<Long> ids = Arrays.asList(1L, 1L);
        // mock 方法：重复编号只查出一条
        when(sceneRuleMapper.selectByIds(ids)).thenReturn(Collections.singletonList(
                new IotSceneRuleDO().setId(1L).setStatus(CommonStatusEnum.ENABLE.getStatus())));

        // 调用，并断言
        assertDoesNotThrow(() -> sceneRuleService.validateSceneRuleList(ids));
    }

    @Test
    public void testValidateSceneRuleList_notExists() {
        // 准备参数
        List<Long> ids = Arrays.asList(1L, 2L);
        // mock 方法：编号 2 不存在
        when(sceneRuleMapper.selectByIds(ids)).thenReturn(Collections.singletonList(new IotSceneRuleDO().setId(1L)));

        // 调用，并断言异常
        assertServiceException(() -> sceneRuleService.validateSceneRuleList(ids), RULE_SCENE_NOT_EXISTS);
    }

    @Test
    public void testValidateSceneRuleList_disabled() {
        // 准备参数
        List<Long> ids = Arrays.asList(1L, 2L);
        // mock 方法：编号 2 已停用
        when(sceneRuleMapper.selectByIds(ids)).thenReturn(Arrays.asList(
                new IotSceneRuleDO().setId(1L).setName("启用规则").setStatus(CommonStatusEnum.ENABLE.getStatus()),
                new IotSceneRuleDO().setId(2L).setName("停用规则").setStatus(CommonStatusEnum.DISABLE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> sceneRuleService.validateSceneRuleList(ids), RULE_SCENE_IS_DISABLE, "停用规则");
    }

    @Test
    public void testUpdateSceneRuleStatus_success() {
        // 准备参数
        Long id = randomLongId();
        Integer status = CommonStatusEnum.DISABLE.getStatus();

        // Mock 行为
        IotSceneRuleDO existingSceneRule = randomPojo(IotSceneRuleDO.class, o -> {
            o.setId(id);
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        when(sceneRuleMapper.selectById(id)).thenReturn(existingSceneRule);
        when(sceneRuleMapper.updateById(any(IotSceneRuleDO.class))).thenReturn(1);

        // 调用，并断言
        assertDoesNotThrow(() -> sceneRuleService.updateSceneRuleStatus(id, status));

        // 验证
        verify(sceneRuleMapper, times(1)).selectById(id);
        verify(sceneRuleMapper, times(1)).updateById(any(IotSceneRuleDO.class));
    }

    @Test
    public void testExecuteSceneRuleByTimer_success() {
        // 准备参数
        Long id = randomLongId();

        // Mock 行为
        IotSceneRuleDO sceneRule = randomPojo(IotSceneRuleDO.class, o -> {
            o.setId(id);
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        when(sceneRuleMapper.selectById(id)).thenReturn(sceneRule);

        // 调用，并断言
        assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(id));

        // 验证
        verify(sceneRuleMapper, times(1)).selectById(id);
    }

    @Test
    public void testExecuteSceneRuleByTimer_notExists() {
        // 准备参数
        Long id = randomLongId();

        // Mock 行为
        when(sceneRuleMapper.selectById(id)).thenReturn(null);

        // 调用，并断言
        // 调用 - 不存在的场景规则应该不会抛异常，只是记录日志
        assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(id));

        // 验证
        verify(sceneRuleMapper, times(1)).selectById(id);
    }

    @Test
    public void testExecuteSceneRuleByTimer_disabled() {
        // 准备参数
        Long id = randomLongId();

        // Mock 行为
        IotSceneRuleDO sceneRule = randomPojo(IotSceneRuleDO.class, o -> {
            o.setId(id);
            o.setStatus(CommonStatusEnum.DISABLE.getStatus());
        });
        when(sceneRuleMapper.selectById(id)).thenReturn(sceneRule);

        // 调用，并断言
        // 调用 - 禁用的场景规则应该不会执行，只是记录日志
        assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(id));

        // 验证
        verify(sceneRuleMapper, times(1)).selectById(id);
    }

    @Test
    public void testExecuteSceneRuleByDevice_deviceNotExists() {
        // 准备参数：设备已删除时，消息仍在途
        IotDeviceMessage message = new IotDeviceMessage().setDeviceId(randomLongId())
                .setMethod(IotDeviceMessageMethodEnum.PROPERTY_POST.getMethod());

        // Mock 行为
        when(deviceService.getDeviceFromCache(message.getDeviceId())).thenReturn(null);

        // 调用，并断言
        // 调用 - 设备不存在时跳过，不抛出异常
        assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByDevice(message));

        // 验证：不再匹配、执行场景规则
        verify(deviceService, times(1)).getDeviceFromCache(message.getDeviceId());
        verifyNoInteractions(sceneRuleMapper, productService, sceneRuleMatcherManager, sceneRuleActions);
    }

    @Test
    public void testExecuteSceneRuleByDevice_queryException() {
        // 准备参数
        IotDeviceMessage message = new IotDeviceMessage().setDeviceId(randomLongId())
                .setMethod(IotDeviceMessageMethodEnum.PROPERTY_POST.getMethod());

        // Mock 行为：查询设备时 Redis 超时
        when(deviceService.getDeviceFromCache(message.getDeviceId()))
                .thenThrow(new QueryTimeoutException("Redis 超时"));

        // 调用，并断言异常：可恢复异常继续抛出，由消息重投重试
        assertThrows(QueryTimeoutException.class, () -> sceneRuleService.executeSceneRuleByDevice(message));
        verifyNoInteractions(sceneRuleMapper, productService, sceneRuleMatcherManager, sceneRuleActions);
    }

    // executeSceneRuleByDevice：状态事务内的数据访问异常
    // 说明：以下用例只标记“存在实际事务”，验证各 catch 的判断与原语义；不是真实的数据库事务，
    //      真实的回滚由 IotDeviceServiceImplTest 覆盖

    @Test
    public void testExecuteSceneRuleByDevice_triggerMatchDataAccessException() {
        // 准备参数
        IotDeviceMessage message = buildPropertyPostMessage();
        IotSceneRuleDO sceneRule = buildSceneRule(null);
        // mock 方法：触发器匹配时访问数据失败
        when(sceneRuleMatcherManager.isMatched(eq(message), any())).thenThrow(new QueryTimeoutException("matcher failed"));

        try (MockedStatic<SpringUtil> ignored = mockMatchedSceneRule(message, sceneRule)) {
            // 调用，并断言异常：状态事务内，不吞掉
            assertThrows(QueryTimeoutException.class,
                    () -> executeInActualTransaction(() -> sceneRuleService.executeSceneRuleByDevice(message)));
            // 调用：非事务内，与原逻辑一致，记录日志后视为不匹配
            assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByDevice(message));
        }
        // 断言：没有执行动作
        verifyNoInteractions(sceneRuleAction);
        verify(sceneRuleMatcherManager, never()).isConditionMatched(any(), any());
    }

    @Test
    public void testExecuteSceneRuleByDevice_conditionMatchDataAccessException() {
        // 准备参数：触发器带一个条件
        IotDeviceMessage message = buildPropertyPostMessage();
        IotSceneRuleDO sceneRule = buildSceneRule(Collections.singletonList(
                Collections.singletonList(new IotSceneRuleDO.TriggerCondition())));
        // mock 方法：触发器匹配；条件匹配时访问数据失败
        when(sceneRuleMatcherManager.isMatched(eq(message), any())).thenReturn(true);
        when(sceneRuleMatcherManager.isConditionMatched(eq(message), any())).thenThrow(new QueryTimeoutException("condition failed"));

        try (MockedStatic<SpringUtil> ignored = mockMatchedSceneRule(message, sceneRule)) {
            // 调用，并断言异常：状态事务内，不吞掉
            assertThrows(QueryTimeoutException.class,
                    () -> executeInActualTransaction(() -> sceneRuleService.executeSceneRuleByDevice(message)));
            // 调用：非事务内，与原逻辑一致，视为条件不满足
            assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByDevice(message));
        }
        // 断言：没有执行动作
        verifyNoInteractions(sceneRuleAction);
    }

    @Test
    public void testExecuteSceneRuleByDevice_actionDataAccessException() throws Exception {
        // 准备参数
        IotDeviceMessage message = buildPropertyPostMessage();
        IotSceneRuleDO sceneRule = buildSceneRule(null);
        // mock 方法：触发器匹配；动作执行时访问数据失败
        when(sceneRuleMatcherManager.isMatched(eq(message), any())).thenReturn(true);
        mockSceneRuleAction();
        doThrow(new QueryTimeoutException("action failed")).when(sceneRuleAction).execute(any(), any(), any());

        try (MockedStatic<SpringUtil> ignored = mockMatchedSceneRule(message, sceneRule)) {
            // 调用，并断言异常：状态事务内，不吞掉，也不再更新最后触发时间
            assertThrows(QueryTimeoutException.class,
                    () -> executeInActualTransaction(() -> sceneRuleService.executeSceneRuleByDevice(message)));
            verify(sceneRuleMapper, never()).updateById(any(IotSceneRuleDO.class));
            // 调用：非事务内，与原逻辑一致，记录日志后继续更新最后触发时间
            assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByDevice(message));
        }
        verify(sceneRuleMapper, times(1)).updateById(any(IotSceneRuleDO.class));
    }

    @Test
    public void testExecuteSceneRuleByDevice_updateLastTriggerTimeDataAccessException() throws Exception {
        // 准备参数
        IotDeviceMessage message = buildPropertyPostMessage();
        IotSceneRuleDO sceneRule = buildSceneRule(null);
        // mock 方法：动作执行成功；更新最后触发时间失败（例如说热点行的锁等待超时）
        when(sceneRuleMatcherManager.isMatched(eq(message), any())).thenReturn(true);
        mockSceneRuleAction();
        when(sceneRuleMapper.updateById(any(IotSceneRuleDO.class))).thenThrow(new QueryTimeoutException("update failed"));

        try (MockedStatic<SpringUtil> ignored = mockMatchedSceneRule(message, sceneRule)) {
            // 调用，并断言异常：状态事务内，不吞掉
            assertThrows(QueryTimeoutException.class,
                    () -> executeInActualTransaction(() -> sceneRuleService.executeSceneRuleByDevice(message)));
            // 调用：非事务内，与原逻辑一致，记录日志后结束
            assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByDevice(message));
        }
        verify(sceneRuleAction, times(2)).execute(same(message), same(sceneRule), any());
    }

    /**
     * 标记“存在实际事务”后执行：只用于验证 catch 的判断条件，不是真实的数据库事务
     */
    private static void executeInActualTransaction(Executable executable) throws Throwable {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            executable.execute();
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    /**
     * mock 消息对应的设备、产品，以及匹配的规则场景（getSelf 的缓存方法）
     */
    private MockedStatic<SpringUtil> mockMatchedSceneRule(IotDeviceMessage message, IotSceneRuleDO sceneRule) {
        IotDeviceDO device = IotDeviceDO.builder().id(message.getDeviceId()).productId(randomLongId()).build();
        device.setTenantId(1L);
        when(deviceService.getDeviceFromCache(message.getDeviceId())).thenReturn(device);
        when(productService.getProductFromCache(device.getProductId()))
                .thenReturn(IotProductDO.builder().id(device.getProductId()).build());
        IotSceneRuleServiceImpl self = mock(IotSceneRuleServiceImpl.class);
        when(self.getSceneRuleListByProductIdAndDeviceIdFromCache(device.getProductId(), device.getId()))
                .thenReturn(Collections.singletonList(sceneRule));
        MockedStatic<SpringUtil> springUtilMock = mockStatic(SpringUtil.class);
        springUtilMock.when(() -> SpringUtil.getBean(IotSceneRuleServiceImpl.class)).thenReturn(self);
        return springUtilMock;
    }

    private void mockSceneRuleAction() {
        when(sceneRuleAction.getType()).thenReturn(IotSceneRuleActionTypeEnum.ALERT_TRIGGER);
        ReflectUtil.setFieldValue(sceneRuleService, "sceneRuleActions", Collections.singletonList(sceneRuleAction));
    }

    private static IotDeviceMessage buildPropertyPostMessage() {
        return new IotDeviceMessage().setDeviceId(randomLongId())
                .setMethod(IotDeviceMessageMethodEnum.PROPERTY_POST.getMethod());
    }

    private static IotSceneRuleDO buildSceneRule(List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups) {
        IotSceneRuleDO.Trigger trigger = new IotSceneRuleDO.Trigger()
                .setType(IotSceneRuleTriggerTypeEnum.DEVICE_PROPERTY_POST.getType()).setConditionGroups(conditionGroups);
        IotSceneRuleDO.Action action = new IotSceneRuleDO.Action().setType(IotSceneRuleActionTypeEnum.ALERT_TRIGGER.getType());
        return new IotSceneRuleDO().setId(randomLongId()).setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setTriggers(Collections.singletonList(trigger)).setActions(Collections.singletonList(action));
    }

    /**
     * 注入一下 SpringUtil，解析 EL 表达式时需要
     * {@link SpringExpressionUtils#parseExpression}
     */
    @Configuration
    static class TestConfig {

        @Bean
        public SpringUtil springUtil() {
            return new SpringUtil();
        }

    }

    /**
     * {@link IotSceneRuleServiceImpl} 定时触发器条件组集成测试
     * <p>
     * 测试定时触发器的条件组评估功能：
     * - 空条件组直接执行动作
     * - 条件组评估后决定是否执行动作
     * - 条件组之间的 OR 逻辑
     * - 条件组内的 AND 逻辑
     * - 所有条件组不满足时跳过执行
     * <p>
     * Validates: Requirements 2.1, 2.2, 2.3, 2.4, 2.5
     *
     * @author HUIHUI
     */
    @Nested
    @SpringJUnitConfig(classes = IotSceneRuleServiceImplTest.TestConfig.class)
    class TimerConditionTest {

        @InjectMocks
        private IotSceneRuleServiceImpl sceneRuleService;

        @Mock
        private IotSceneRuleMapper sceneRuleMapper;

        @Mock
        private IotDeviceService deviceService;

        @Mock
        private IotDevicePropertyService devicePropertyService;

        @Mock
        private List<IotSceneRuleAction> sceneRuleActions;

        @Mock
        private IotSceneRuleTimerHandler timerHandler;

        @Mock
        private IotSceneRuleMatcherManager sceneRuleMatcherManager;

        @Mock
        private IotProductService productService;

        /**
         * 定时条件的评估器
         */
        private IotTimerConditionEvaluator timerConditionEvaluator;

        @BeforeEach
        void setUp() {
            // 创建并注入 timerConditionEvaluator 的依赖
            timerConditionEvaluator = new IotTimerConditionEvaluator();
            try {
                Field devicePropertyServiceField = IotTimerConditionEvaluator.class.getDeclaredField("devicePropertyService");
                devicePropertyServiceField.setAccessible(true);
                devicePropertyServiceField.set(timerConditionEvaluator, devicePropertyService);

                Field deviceServiceField = IotTimerConditionEvaluator.class.getDeclaredField("deviceService");
                deviceServiceField.setAccessible(true);
                deviceServiceField.set(timerConditionEvaluator, deviceService);

                Field evaluatorField = IotSceneRuleServiceImpl.class.getDeclaredField("timerConditionEvaluator");
                evaluatorField.setAccessible(true);
                evaluatorField.set(sceneRuleService, timerConditionEvaluator);
            } catch (Exception e) {
                throw new RuntimeException("Failed to inject dependencies", e);
            }
        }

        private IotSceneRuleDO createBaseSceneRule() {
            IotSceneRuleDO sceneRule = new IotSceneRuleDO();
            sceneRule.setId(SCENE_RULE_ID);
            sceneRule.setTenantId(TENANT_ID);
            sceneRule.setName("测试定时触发器");
            sceneRule.setStatus(CommonStatusEnum.ENABLE.getStatus());
            sceneRule.setActions(Collections.emptyList());
            return sceneRule;
        }

        private IotSceneRuleDO.Trigger createTimerTrigger(String cronExpression,
                                                          List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups) {
            IotSceneRuleDO.Trigger trigger = new IotSceneRuleDO.Trigger();
            trigger.setType(IotSceneRuleTriggerTypeEnum.TIMER.getType());
            trigger.setCronExpression(cronExpression);
            trigger.setConditionGroups(conditionGroups);
            return trigger;
        }

        private IotSceneRuleDO.TriggerCondition createDevicePropertyCondition(Long deviceId, String identifier,
                                                                              String operator, String param) {
            IotSceneRuleDO.TriggerCondition condition = new IotSceneRuleDO.TriggerCondition();
            condition.setType(IotSceneRuleConditionTypeEnum.DEVICE_PROPERTY.getType());
            condition.setDeviceId(deviceId);
            condition.setIdentifier(identifier);
            condition.setOperator(operator);
            condition.setParam(param);
            return condition;
        }

        private IotSceneRuleDO.TriggerCondition createDeviceStateCondition(Long deviceId, String operator, String param) {
            IotSceneRuleDO.TriggerCondition condition = new IotSceneRuleDO.TriggerCondition();
            condition.setType(IotSceneRuleConditionTypeEnum.DEVICE_STATE.getType());
            condition.setDeviceId(deviceId);
            condition.setOperator(operator);
            condition.setParam(param);
            return condition;
        }

        private void mockDeviceProperty(Long deviceId, String identifier, Object value) {
            Map<String, IotDevicePropertyDO> properties = new HashMap<>();
            IotDevicePropertyDO property = new IotDevicePropertyDO();
            property.setValue(value);
            properties.put(identifier, property);
            // 使用 lenient：当首个条件组就匹配时，后续条件组的设备属性查询会被跳过，此 stubbing 可能未被使用
            lenient().when(devicePropertyService.getLatestDeviceProperties(deviceId)).thenReturn(properties);
        }

        private void mockDeviceState(Long deviceId, Integer state) {
            IotDeviceDO device = new IotDeviceDO();
            device.setId(deviceId);
            device.setState(state);
            when(deviceService.getDevice(deviceId)).thenReturn(device);
        }

        /**
         * 创建单条件的条件组列表
         */
        private List<List<IotSceneRuleDO.TriggerCondition>> createSingleConditionGroups(
                IotSceneRuleDO.TriggerCondition condition) {
            List<IotSceneRuleDO.TriggerCondition> group = new ArrayList<>();
            group.add(condition);
            List<List<IotSceneRuleDO.TriggerCondition>> groups = new ArrayList<>();
            groups.add(group);
            return groups;
        }

        /**
         * 创建两个单条件组的条件组列表
         */
        private List<List<IotSceneRuleDO.TriggerCondition>> createTwoSingleConditionGroups(
                IotSceneRuleDO.TriggerCondition cond1, IotSceneRuleDO.TriggerCondition cond2) {
            List<IotSceneRuleDO.TriggerCondition> group1 = new ArrayList<>();
            group1.add(cond1);
            List<IotSceneRuleDO.TriggerCondition> group2 = new ArrayList<>();
            group2.add(cond2);
            List<List<IotSceneRuleDO.TriggerCondition>> groups = new ArrayList<>();
            groups.add(group1);
            groups.add(group2);
            return groups;
        }

        /**
         * 创建单个多条件组的条件组列表
         */
        private List<List<IotSceneRuleDO.TriggerCondition>> createSingleGroupWithMultipleConditions(
                IotSceneRuleDO.TriggerCondition... conditions) {
            List<IotSceneRuleDO.TriggerCondition> group = new ArrayList<>(Arrays.asList(conditions));
            List<List<IotSceneRuleDO.TriggerCondition>> groups = new ArrayList<>();
            groups.add(group);
            return groups;
        }

        @Nested
        @DisplayName("空条件组测试 - Validates: Requirement 2.1")
        class EmptyConditionGroupsTest {

            @Test
            @DisplayName("定时触发器无条件组时，应直接执行动作")
            void testTimerTrigger_withNullConditionGroups_shouldExecuteActions() {
                // 准备数据
                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", null);
                sceneRule.setTriggers(ListUtil.toList(trigger));

                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(sceneRuleMapper, times(1)).selectById(SCENE_RULE_ID);
                verify(devicePropertyService, never()).getLatestDeviceProperties(any());
                verify(deviceService, never()).getDevice(any());
            }

            @Test
            @DisplayName("定时触发器条件组为空列表时，应直接执行动作")
            void testTimerTrigger_withEmptyConditionGroups_shouldExecuteActions() {
                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", Collections.emptyList());
                sceneRule.setTriggers(ListUtil.toList(trigger));

                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(sceneRuleMapper, times(1)).selectById(SCENE_RULE_ID);
                verify(devicePropertyService, never()).getLatestDeviceProperties(any());
            }
        }

        @Nested
        @DisplayName("条件组 OR 逻辑测试 - Validates: Requirements 2.2, 2.3")
        class ConditionGroupOrLogicTest {

            @Test
            @DisplayName("多个条件组中第一个满足时，应执行动作")
            void testMultipleConditionGroups_firstGroupMatches_shouldExecuteActions() {
                IotSceneRuleDO.TriggerCondition condition1 = createDevicePropertyCondition(
                        DEVICE_ID, PROPERTY_IDENTIFIER, IotSceneRuleConditionOperatorEnum.GREATER_THAN.getOperator(), "20");
                IotSceneRuleDO.TriggerCondition condition2 = createDevicePropertyCondition(
                        DEVICE_ID + 1, PROPERTY_IDENTIFIER, IotSceneRuleConditionOperatorEnum.GREATER_THAN.getOperator(), "50");

                List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups =
                        createTwoSingleConditionGroups(condition1, condition2);

                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", conditionGroups);
                sceneRule.setTriggers(ListUtil.toList(trigger));

                mockDeviceProperty(DEVICE_ID, PROPERTY_IDENTIFIER, 30);
                mockDeviceProperty(DEVICE_ID + 1, PROPERTY_IDENTIFIER, 30);
                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(devicePropertyService, atLeastOnce()).getLatestDeviceProperties(DEVICE_ID);
            }

            @Test
            @DisplayName("多个条件组中第二个满足时，应执行动作")
            void testMultipleConditionGroups_secondGroupMatches_shouldExecuteActions() {
                IotSceneRuleDO.TriggerCondition condition1 = createDevicePropertyCondition(
                        DEVICE_ID, PROPERTY_IDENTIFIER, IotSceneRuleConditionOperatorEnum.GREATER_THAN.getOperator(), "50");
                IotSceneRuleDO.TriggerCondition condition2 = createDevicePropertyCondition(
                        DEVICE_ID + 1, PROPERTY_IDENTIFIER, IotSceneRuleConditionOperatorEnum.GREATER_THAN.getOperator(), "20");

                List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups =
                        createTwoSingleConditionGroups(condition1, condition2);

                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", conditionGroups);
                sceneRule.setTriggers(ListUtil.toList(trigger));

                mockDeviceProperty(DEVICE_ID, PROPERTY_IDENTIFIER, 30);
                mockDeviceProperty(DEVICE_ID + 1, PROPERTY_IDENTIFIER, 30);
                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(devicePropertyService, atLeastOnce()).getLatestDeviceProperties(DEVICE_ID);
                verify(devicePropertyService, atLeastOnce()).getLatestDeviceProperties(DEVICE_ID + 1);
            }
        }

        @Nested
        @DisplayName("条件组内 AND 逻辑测试 - Validates: Requirement 2.4")
        class ConditionGroupAndLogicTest {

            @Test
            @DisplayName("条件组内所有条件都满足时，该组应匹配成功")
            void testSingleConditionGroup_allConditionsMatch_shouldPass() {
                IotSceneRuleDO.TriggerCondition condition1 = createDevicePropertyCondition(
                        DEVICE_ID, "temperature", IotSceneRuleConditionOperatorEnum.GREATER_THAN.getOperator(), "20");
                IotSceneRuleDO.TriggerCondition condition2 = createDevicePropertyCondition(
                        DEVICE_ID, "humidity", IotSceneRuleConditionOperatorEnum.LESS_THAN.getOperator(), "80");

                List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups =
                        createSingleGroupWithMultipleConditions(condition1, condition2);

                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", conditionGroups);
                sceneRule.setTriggers(ListUtil.toList(trigger));

                Map<String, IotDevicePropertyDO> properties = new HashMap<>();
                IotDevicePropertyDO tempProperty = new IotDevicePropertyDO();
                tempProperty.setValue(30);
                properties.put("temperature", tempProperty);
                IotDevicePropertyDO humidityProperty = new IotDevicePropertyDO();
                humidityProperty.setValue(60);
                properties.put("humidity", humidityProperty);
                when(devicePropertyService.getLatestDeviceProperties(DEVICE_ID)).thenReturn(properties);
                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(devicePropertyService, atLeastOnce()).getLatestDeviceProperties(DEVICE_ID);
            }

            @Test
            @DisplayName("条件组内有一个条件不满足时，该组应匹配失败")
            void testSingleConditionGroup_oneConditionFails_shouldFail() {
                IotSceneRuleDO.TriggerCondition condition1 = createDevicePropertyCondition(
                        DEVICE_ID, "temperature", IotSceneRuleConditionOperatorEnum.GREATER_THAN.getOperator(), "20");
                IotSceneRuleDO.TriggerCondition condition2 = createDevicePropertyCondition(
                        DEVICE_ID, "humidity", IotSceneRuleConditionOperatorEnum.LESS_THAN.getOperator(), "50");

                List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups =
                        createSingleGroupWithMultipleConditions(condition1, condition2);

                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", conditionGroups);
                sceneRule.setTriggers(ListUtil.toList(trigger));

                Map<String, IotDevicePropertyDO> properties = new HashMap<>();
                IotDevicePropertyDO tempProperty = new IotDevicePropertyDO();
                tempProperty.setValue(30);
                properties.put("temperature", tempProperty);
                IotDevicePropertyDO humidityProperty = new IotDevicePropertyDO();
                humidityProperty.setValue(60); // 不满足 < 50
                properties.put("humidity", humidityProperty);
                when(devicePropertyService.getLatestDeviceProperties(DEVICE_ID)).thenReturn(properties);
                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(devicePropertyService, atLeastOnce()).getLatestDeviceProperties(DEVICE_ID);
            }
        }

        @Nested
        @DisplayName("所有条件组不满足测试 - Validates: Requirement 2.5")
        class AllConditionGroupsFailTest {

            @Test
            @DisplayName("所有条件组都不满足时，应跳过动作执行")
            void testAllConditionGroups_allFail_shouldSkipExecution() {
                IotSceneRuleDO.TriggerCondition condition1 = createDevicePropertyCondition(
                        DEVICE_ID, PROPERTY_IDENTIFIER, IotSceneRuleConditionOperatorEnum.GREATER_THAN.getOperator(), "50");
                IotSceneRuleDO.TriggerCondition condition2 = createDevicePropertyCondition(
                        DEVICE_ID + 1, PROPERTY_IDENTIFIER, IotSceneRuleConditionOperatorEnum.GREATER_THAN.getOperator(), "50");

                List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups =
                        createTwoSingleConditionGroups(condition1, condition2);

                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", conditionGroups);
                sceneRule.setTriggers(ListUtil.toList(trigger));

                mockDeviceProperty(DEVICE_ID, PROPERTY_IDENTIFIER, 30);
                mockDeviceProperty(DEVICE_ID + 1, PROPERTY_IDENTIFIER, 30);
                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(devicePropertyService, atLeastOnce()).getLatestDeviceProperties(DEVICE_ID);
                verify(devicePropertyService, atLeastOnce()).getLatestDeviceProperties(DEVICE_ID + 1);
            }
        }

        @Nested
        @DisplayName("设备状态条件测试 - Validates: Requirements 4.1, 4.2")
        class DeviceStateConditionTest {

            @Test
            @DisplayName("设备在线状态条件满足时，应匹配成功")
            void testDeviceStateCondition_online_shouldMatch() {
                IotSceneRuleDO.TriggerCondition condition = createDeviceStateCondition(
                        DEVICE_ID, IotSceneRuleConditionOperatorEnum.EQUALS.getOperator(),
                        String.valueOf(IotDeviceStateEnum.ONLINE.getState()));

                List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups = createSingleConditionGroups(condition);

                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", conditionGroups);
                sceneRule.setTriggers(ListUtil.toList(trigger));

                mockDeviceState(DEVICE_ID, IotDeviceStateEnum.ONLINE.getState());
                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(deviceService, atLeastOnce()).getDevice(DEVICE_ID);
            }

            @Test
            @DisplayName("设备不存在时，条件应不匹配")
            void testDeviceStateCondition_deviceNotExists_shouldNotMatch() {
                IotSceneRuleDO.TriggerCondition condition = createDeviceStateCondition(
                        DEVICE_ID, IotSceneRuleConditionOperatorEnum.EQUALS.getOperator(),
                        String.valueOf(IotDeviceStateEnum.ONLINE.getState()));

                List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups = createSingleConditionGroups(condition);

                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", conditionGroups);
                sceneRule.setTriggers(ListUtil.toList(trigger));

                when(deviceService.getDevice(DEVICE_ID)).thenReturn(null);
                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(deviceService, atLeastOnce()).getDevice(DEVICE_ID);
            }
        }

        @Nested
        @DisplayName("设备属性条件测试 - Validates: Requirements 3.1, 3.2, 3.3")
        class DevicePropertyConditionTest {

            @Test
            @DisplayName("设备属性条件满足时，应匹配成功")
            void testDevicePropertyCondition_match_shouldPass() {
                IotSceneRuleDO.TriggerCondition condition = createDevicePropertyCondition(
                        DEVICE_ID, PROPERTY_IDENTIFIER, IotSceneRuleConditionOperatorEnum.GREATER_THAN.getOperator(), "25");

                List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups = createSingleConditionGroups(condition);

                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", conditionGroups);
                sceneRule.setTriggers(ListUtil.toList(trigger));

                mockDeviceProperty(DEVICE_ID, PROPERTY_IDENTIFIER, 30);
                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(devicePropertyService, atLeastOnce()).getLatestDeviceProperties(DEVICE_ID);
            }

            @Test
            @DisplayName("设备属性不存在时，条件应不匹配")
            void testDevicePropertyCondition_propertyNotExists_shouldNotMatch() {
                IotSceneRuleDO.TriggerCondition condition = createDevicePropertyCondition(
                        DEVICE_ID, "nonexistent", IotSceneRuleConditionOperatorEnum.GREATER_THAN.getOperator(), "25");

                List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups = createSingleConditionGroups(condition);

                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", conditionGroups);
                sceneRule.setTriggers(ListUtil.toList(trigger));

                when(devicePropertyService.getLatestDeviceProperties(DEVICE_ID)).thenReturn(Collections.emptyMap());
                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(devicePropertyService, atLeastOnce()).getLatestDeviceProperties(DEVICE_ID);
            }

            @Test
            @DisplayName("设备属性等于条件测试")
            void testDevicePropertyCondition_equals_shouldMatch() {
                IotSceneRuleDO.TriggerCondition condition = createDevicePropertyCondition(
                        DEVICE_ID, PROPERTY_IDENTIFIER, IotSceneRuleConditionOperatorEnum.EQUALS.getOperator(), "30");

                List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups = createSingleConditionGroups(condition);

                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", conditionGroups);
                sceneRule.setTriggers(ListUtil.toList(trigger));

                mockDeviceProperty(DEVICE_ID, PROPERTY_IDENTIFIER, 30);
                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(devicePropertyService, atLeastOnce()).getLatestDeviceProperties(DEVICE_ID);
            }
        }

        @Nested
        @DisplayName("场景规则状态测试")
        class SceneRuleStatusTest {

            @Test
            @DisplayName("场景规则不存在时，应直接返回")
            void testSceneRule_notExists_shouldReturn() {
                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(null);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(devicePropertyService, never()).getLatestDeviceProperties(any());
            }

            @Test
            @DisplayName("场景规则已禁用时，应直接返回")
            void testSceneRule_disabled_shouldReturn() {
                IotSceneRuleDO sceneRule = createBaseSceneRule();
                sceneRule.setStatus(CommonStatusEnum.DISABLE.getStatus());

                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(devicePropertyService, never()).getLatestDeviceProperties(any());
            }

            @Test
            @DisplayName("场景规则无定时触发器时，应直接返回")
            void testSceneRule_noTimerTrigger_shouldReturn() {
                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger deviceTrigger = new IotSceneRuleDO.Trigger();
                deviceTrigger.setType(IotSceneRuleTriggerTypeEnum.DEVICE_PROPERTY_POST.getType());
                sceneRule.setTriggers(ListUtil.toList(deviceTrigger));

                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(devicePropertyService, never()).getLatestDeviceProperties(any());
            }
        }

        @Nested
        @DisplayName("复杂条件组合测试")
        class ComplexConditionCombinationTest {

            @Test
            @DisplayName("混合条件类型测试：设备属性 + 设备状态")
            void testMixedConditionTypes_propertyAndState() {
                IotSceneRuleDO.TriggerCondition propertyCondition = createDevicePropertyCondition(
                        DEVICE_ID, PROPERTY_IDENTIFIER, IotSceneRuleConditionOperatorEnum.GREATER_THAN.getOperator(), "20");
                IotSceneRuleDO.TriggerCondition stateCondition = createDeviceStateCondition(
                        DEVICE_ID, IotSceneRuleConditionOperatorEnum.EQUALS.getOperator(),
                        String.valueOf(IotDeviceStateEnum.ONLINE.getState()));

                List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups =
                        createSingleGroupWithMultipleConditions(propertyCondition, stateCondition);

                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", conditionGroups);
                sceneRule.setTriggers(ListUtil.toList(trigger));

                mockDeviceProperty(DEVICE_ID, PROPERTY_IDENTIFIER, 30);
                mockDeviceState(DEVICE_ID, IotDeviceStateEnum.ONLINE.getState());
                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(devicePropertyService, atLeastOnce()).getLatestDeviceProperties(DEVICE_ID);
                verify(deviceService, atLeastOnce()).getDevice(DEVICE_ID);
            }

            @Test
            @DisplayName("多条件组 OR 逻辑 + 组内 AND 逻辑综合测试")
            void testComplexOrAndLogic() {
                // 条件组 1：温度 > 30 AND 湿度 < 50（不满足）
                // 条件组2：温度 > 20 AND 设备在线（满足）
                IotSceneRuleDO.TriggerCondition group1Cond1 = createDevicePropertyCondition(
                        DEVICE_ID, "temperature", IotSceneRuleConditionOperatorEnum.GREATER_THAN.getOperator(), "30");
                IotSceneRuleDO.TriggerCondition group1Cond2 = createDevicePropertyCondition(
                        DEVICE_ID, "humidity", IotSceneRuleConditionOperatorEnum.LESS_THAN.getOperator(), "50");

                IotSceneRuleDO.TriggerCondition group2Cond1 = createDevicePropertyCondition(
                        DEVICE_ID, "temperature", IotSceneRuleConditionOperatorEnum.GREATER_THAN.getOperator(), "20");
                IotSceneRuleDO.TriggerCondition group2Cond2 = createDeviceStateCondition(
                        DEVICE_ID, IotSceneRuleConditionOperatorEnum.EQUALS.getOperator(),
                        String.valueOf(IotDeviceStateEnum.ONLINE.getState()));

                // 创建两个条件组
                List<IotSceneRuleDO.TriggerCondition> group1 = new ArrayList<>();
                group1.add(group1Cond1);
                group1.add(group1Cond2);
                List<IotSceneRuleDO.TriggerCondition> group2 = new ArrayList<>();
                group2.add(group2Cond1);
                group2.add(group2Cond2);
                List<List<IotSceneRuleDO.TriggerCondition>> conditionGroups = new ArrayList<>();
                conditionGroups.add(group1);
                conditionGroups.add(group2);

                IotSceneRuleDO sceneRule = createBaseSceneRule();
                IotSceneRuleDO.Trigger trigger = createTimerTrigger("0 0 12 * * ?", conditionGroups);
                sceneRule.setTriggers(ListUtil.toList(trigger));

                // Mock：温度 25，湿度 60，设备在线
                Map<String, IotDevicePropertyDO> properties = new HashMap<>();
                IotDevicePropertyDO tempProperty = new IotDevicePropertyDO();
                tempProperty.setValue(25);
                properties.put("temperature", tempProperty);
                IotDevicePropertyDO humidityProperty = new IotDevicePropertyDO();
                humidityProperty.setValue(60);
                properties.put("humidity", humidityProperty);
                when(devicePropertyService.getLatestDeviceProperties(DEVICE_ID)).thenReturn(properties);
                mockDeviceState(DEVICE_ID, IotDeviceStateEnum.ONLINE.getState());
                when(sceneRuleMapper.selectById(SCENE_RULE_ID)).thenReturn(sceneRule);

                assertDoesNotThrow(() -> sceneRuleService.executeSceneRuleByTimer(SCENE_RULE_ID));

                verify(devicePropertyService, atLeastOnce()).getLatestDeviceProperties(DEVICE_ID);
            }
        }

    }

}
