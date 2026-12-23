package cn.iocoder.yudao.module.pay.service.notify;

import cn.hutool.extra.spring.SpringUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.HttpUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.pay.api.notify.dto.PayTransferNotifyReqDTO;
import cn.iocoder.yudao.module.pay.controller.admin.notify.vo.PayNotifyTaskPageReqVO;
import cn.iocoder.yudao.module.pay.dal.dataobject.notify.PayNotifyLogDO;
import cn.iocoder.yudao.module.pay.dal.dataobject.notify.PayNotifyTaskDO;
import cn.iocoder.yudao.module.pay.dal.dataobject.order.PayOrderDO;
import cn.iocoder.yudao.module.pay.dal.dataobject.refund.PayRefundDO;
import cn.iocoder.yudao.module.pay.dal.dataobject.transfer.PayTransferDO;
import cn.iocoder.yudao.module.pay.dal.mysql.notify.PayNotifyLogMapper;
import cn.iocoder.yudao.module.pay.dal.mysql.notify.PayNotifyTaskMapper;
import cn.iocoder.yudao.module.pay.dal.redis.notify.PayNotifyLockRedisDAO;
import cn.iocoder.yudao.module.pay.enums.notify.PayNotifyStatusEnum;
import cn.iocoder.yudao.module.pay.enums.notify.PayNotifyTypeEnum;
import cn.iocoder.yudao.module.pay.service.order.PayOrderService;
import cn.iocoder.yudao.module.pay.service.refund.PayRefundService;
import cn.iocoder.yudao.module.pay.service.transfer.PayTransferService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildBetweenTime;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomString;
import static cn.iocoder.yudao.module.pay.framework.job.config.PayJobConfiguration.NOTIFY_THREAD_POOL_TASK_EXECUTOR;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link PayNotifyServiceImpl} 的单元测试类
 *
 * 通知任务、通知日志走 H2 + 真实 Mapper；对接入方的 HTTP 回调，统一使用测试替身隔离，不会真实发起
 *
 * @author 芋艿
 */
@Import({PayNotifyServiceImpl.class, PayNotifyLockRedisDAO.class})
public class PayNotifyServiceTest extends BaseDbUnitTest {

    /**
     * 通知地址：指向本机的丢弃端口。即使 HTTP 的测试替身失效，请求也不会发到外部
     */
    private static final String NOTIFY_URL = "http://127.0.0.1:9/pay/notify";

    @Resource
    private PayNotifyServiceImpl notifyService;

    @Resource
    private PayNotifyTaskMapper notifyTaskMapper;
    @Resource
    private PayNotifyLogMapper notifyLogMapper;

    @Resource
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private PayOrderService orderService;
    @MockitoBean
    private PayRefundService refundService;
    @MockitoBean
    private PayTransferService transferService;

    @MockitoBean
    private RedissonClient redissonClient;
    @MockitoBean(name = NOTIFY_THREAD_POOL_TASK_EXECUTOR)
    private ThreadPoolTaskExecutor threadPoolTaskExecutor;

    @Test
    public void testCreatePayNotifyTask_order() {
        PayNotifyServiceImpl self = mock(PayNotifyServiceImpl.class);
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PayNotifyServiceImpl.class)))
                    .thenReturn(self);

            // 准备参数
            Integer type = PayNotifyTypeEnum.ORDER.getType();
            Long dataId = 1L;
            // mock 方法（order）
            PayOrderDO order = randomPojo(PayOrderDO.class);
            when(orderService.getOrder(eq(1L))).thenReturn(order);

            // 调用
            notifyService.createPayNotifyTask(type, dataId);
            // 断言：通知任务只带商户订单编号
            PayNotifyTaskDO dbTask = assertCreatedTask(type, dataId, order.getAppId(), order.getNotifyUrl());
            assertEquals(order.getMerchantOrderId(), dbTask.getMerchantOrderId());
            assertNull(dbTask.getMerchantRefundId());
            assertNull(dbTask.getMerchantTransferId());
            // 断言：事务提交后，发起异步通知
            assertExecuteNotifyAsync(self, dbTask);
        }
    }

    @Test
    public void testCreatePayNotifyTask_refund() {
        PayNotifyServiceImpl self = mock(PayNotifyServiceImpl.class);
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PayNotifyServiceImpl.class)))
                    .thenReturn(self);

            // 准备参数
            Integer type = PayNotifyTypeEnum.REFUND.getType();
            Long dataId = 1L;
            // mock 方法（refund）
            PayRefundDO refund = randomPojo(PayRefundDO.class);
            when(refundService.getRefund(eq(1L))).thenReturn(refund);

            // 调用
            notifyService.createPayNotifyTask(type, dataId);
            // 断言：通知任务带商户订单编号、商户退款编号
            PayNotifyTaskDO dbTask = assertCreatedTask(type, dataId, refund.getAppId(), refund.getNotifyUrl());
            assertEquals(refund.getMerchantOrderId(), dbTask.getMerchantOrderId());
            assertEquals(refund.getMerchantRefundId(), dbTask.getMerchantRefundId());
            assertNull(dbTask.getMerchantTransferId());
            // 断言：事务提交后，发起异步通知
            assertExecuteNotifyAsync(self, dbTask);
        }
    }

    @Test
    public void testCreatePayNotifyTask_transfer() {
        PayNotifyServiceImpl self = mock(PayNotifyServiceImpl.class);
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PayNotifyServiceImpl.class)))
                    .thenReturn(self);

            // 准备参数
            Integer type = PayNotifyTypeEnum.TRANSFER.getType();
            Long dataId = 1L;
            // mock 方法（transfer）
            PayTransferDO transfer = randomPojo(PayTransferDO.class);
            when(transferService.getTransfer(eq(1L))).thenReturn(transfer);

            // 调用
            notifyService.createPayNotifyTask(type, dataId);
            // 断言：通知任务只带商户转账编号，商户订单编号为空也能落库
            PayNotifyTaskDO dbTask = assertCreatedTask(type, dataId, transfer.getAppId(), transfer.getNotifyUrl());
            assertEquals(transfer.getMerchantTransferId(), dbTask.getMerchantTransferId());
            assertNull(dbTask.getMerchantOrderId());
            assertNull(dbTask.getMerchantRefundId());
            // 断言：事务提交后，发起异步通知
            assertExecuteNotifyAsync(self, dbTask);
        }
    }

    @Test
    public void testCreatePayNotifyTask_transactionRollback() {
        PayNotifyServiceImpl self = mock(PayNotifyServiceImpl.class);
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PayNotifyServiceImpl.class)))
                    .thenReturn(self);

            // 准备参数
            Integer type = PayNotifyTypeEnum.ORDER.getType();
            Long dataId = 1L;
            // mock 方法（order）
            PayOrderDO order = randomPojo(PayOrderDO.class);
            when(orderService.getOrder(eq(1L))).thenReturn(order);

            // 调用：外层事务回滚
            new TransactionTemplate(transactionManager).execute(status -> {
                notifyService.createPayNotifyTask(type, dataId);
                status.setRollbackOnly();
                return null;
            });
            // 断言：通知任务没有落库，也没有发起异步通知
            assertEquals(0, notifyTaskMapper.selectCount());
            verify(self, never()).executeNotifyAsync(any());
        }
    }

    @Test
    public void testExecuteNotify() throws InterruptedException {
        PayNotifyServiceImpl self = mock(PayNotifyServiceImpl.class);
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PayNotifyServiceImpl.class)))
                    .thenReturn(self);

            // mock 数据（等待通知、请求成功但结果失败、请求失败：到达通知时间，需要通知）
            LocalDateTime beforeTime = LocalDateTime.now().minusMinutes(1);
            PayNotifyTaskDO dbTask01 = insertTask(PayNotifyStatusEnum.WAITING.getStatus(), 0, beforeTime);
            PayNotifyTaskDO dbTask02 = insertTask(PayNotifyStatusEnum.REQUEST_SUCCESS.getStatus(), 1, beforeTime);
            PayNotifyTaskDO dbTask03 = insertTask(PayNotifyStatusEnum.REQUEST_FAILURE.getStatus(), 2, beforeTime);
            // mock 数据（通知失败、通知成功：status 不匹配）
            insertTask(PayNotifyStatusEnum.FAILURE.getStatus(), 9, beforeTime);
            insertTask(PayNotifyStatusEnum.SUCCESS.getStatus(), 1, beforeTime);
            // mock 数据（等待通知，但是没到通知时间：nextNotifyTime 不匹配）
            insertTask(PayNotifyStatusEnum.WAITING.getStatus(), 0, LocalDateTime.now().plusMinutes(1));
            // mock 方法（线程池：在当前线程同步执行）
            doAnswer(invocation -> {
                invocation.<Runnable>getArgument(0).run();
                return null;
            }).when(threadPoolTaskExecutor).execute(any(Runnable.class));
            // mock 方法（lock）
            RLock lock01 = mockLock(dbTask01.getId());
            RLock lock02 = mockLock(dbTask02.getId());
            RLock lock03 = mockLock(dbTask03.getId());

            // 调用
            int count = notifyService.executeNotify();
            // 断言：只通知到达通知时间、还没到终态的任务
            assertEquals(3, count);
            ArgumentCaptor<PayNotifyTaskDO> taskCaptor = ArgumentCaptor.forClass(PayNotifyTaskDO.class);
            verify(self, times(3)).executeNotify0(taskCaptor.capture());
            assertEquals(asSet(dbTask01.getId(), dbTask02.getId(), dbTask03.getId()),
                    convertSet(taskCaptor.getAllValues(), PayNotifyTaskDO::getId));
            // 断言：每个任务都是加锁后执行，执行后释放
            for (RLock lock : new RLock[]{lock01, lock02, lock03}) {
                verify(lock).lock(eq(PayNotifyServiceImpl.NOTIFY_TIMEOUT_MILLIS), eq(TimeUnit.MILLISECONDS));
                verify(lock).unlock();
            }
        }
    }

    @Test
    public void testExecuteNotify_notifyTimesChanged() {
        PayNotifyServiceImpl self = mock(PayNotifyServiceImpl.class);
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PayNotifyServiceImpl.class)))
                    .thenReturn(self);

            // mock 数据（数据库里的任务，已经被通知过 1 次）
            PayNotifyTaskDO dbTask = insertTask(PayNotifyStatusEnum.REQUEST_FAILURE.getStatus(), 1,
                    LocalDateTime.now().minusMinutes(1));
            // 准备参数（加锁前读到的任务，还是第 0 次）
            PayNotifyTaskDO task = new PayNotifyTaskDO().setId(dbTask.getId()).setNotifyTimes(0);
            // mock 方法（lock）
            RLock lock = mockLock(dbTask.getId());

            // 调用
            notifyService.executeNotify(task);
            // 断言：通知次数对不上，不重复通知；锁正常释放
            verify(self, never()).executeNotify0(any());
            verify(lock).unlock();
        }
    }

    @Test
    public void testExecuteNotify0_transfer() {
        // mock 数据（转账的通知任务：没有商户订单编号）
        PayNotifyTaskDO task = new PayNotifyTaskDO().setAppId(1L).setType(PayNotifyTypeEnum.TRANSFER.getType())
                .setDataId(100L).setMerchantTransferId("T100").setStatus(PayNotifyStatusEnum.WAITING.getStatus())
                .setNextNotifyTime(buildTime(2023, 2, 3)).setNotifyTimes(0).setMaxNotifyTimes(9)
                .setNotifyUrl(NOTIFY_URL);
        task.setTenantId(1L);
        notifyTaskMapper.insert(task);
        // mock 数据（其它通知任务：不应该被波及）
        PayNotifyTaskDO otherTask = insertTask(PayNotifyStatusEnum.WAITING.getStatus(), 0, buildTime(2023, 2, 3));
        // mock 方法（HTTP 回调：接入方返回成功）
        HttpRequest request = mock(HttpRequest.class, RETURNS_SELF);
        when(request.addHeaders(any())).thenReturn(request); // 父类的泛型方法，RETURNS_SELF 识别不到
        HttpResponse response = mock(HttpResponse.class);
        when(request.execute()).thenReturn(response);
        when(response.body()).thenReturn("{\"code\":0,\"data\":true}");

        try (MockedStatic<HttpUtil> httpUtilMockedStatic = mockStatic(HttpUtil.class)) {
            httpUtilMockedStatic.when(() -> HttpUtil.createPost(eq(NOTIFY_URL))).thenReturn(request);

            // 调用
            notifyService.executeNotify0(task);
        }
        // 断言：回调的请求体是转账通知，请求头带租户编号
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(request).body(bodyCaptor.capture());
        PayTransferNotifyReqDTO notifyReqDTO = JsonUtils.parseObject(bodyCaptor.getValue(),
                PayTransferNotifyReqDTO.class);
        assertEquals("T100", notifyReqDTO.getMerchantTransferId());
        assertEquals(100L, notifyReqDTO.getPayTransferId());
        verify(request).addHeaders(argThat(headers -> "1".equals(headers.get("tenant-id"))));
        // 断言：通知任务更新为通知成功，下次通知时间不变
        PayNotifyTaskDO dbTask = notifyTaskMapper.selectById(task.getId());
        assertEquals(PayNotifyStatusEnum.SUCCESS.getStatus(), dbTask.getStatus());
        assertEquals(1, dbTask.getNotifyTimes());
        assertEquals(buildTime(2023, 2, 3), dbTask.getNextNotifyTime());
        assertNotNull(dbTask.getLastExecuteTime());
        assertEquals("T100", dbTask.getMerchantTransferId());
        assertNull(dbTask.getMerchantOrderId());
        // 断言：其它通知任务不变
        assertTask(otherTask.getId(), PayNotifyStatusEnum.WAITING.getStatus(), 0);
        // 断言：通知日志
        List<PayNotifyLogDO> dbLogs = notifyLogMapper.selectList();
        assertEquals(1, dbLogs.size());
        assertEquals(task.getId(), dbLogs.get(0).getTaskId());
        assertEquals(1, dbLogs.get(0).getNotifyTimes());
        assertEquals(PayNotifyStatusEnum.SUCCESS.getStatus(), dbLogs.get(0).getStatus());
    }

    @Test
    public void testExecuteNotify0_exception() {
        // mock 数据（task：通知类型不存在，在发起 HTTP 回调前就会抛出异常）
        PayNotifyTaskDO task = insertTask(PayNotifyStatusEnum.WAITING.getStatus(), 0, buildTime(2023, 2, 3));
        notifyTaskMapper.updateById(new PayNotifyTaskDO().setId(task.getId()).setType(-1));
        task.setType(-1);
        // 准备参数
        LocalDateTime beginTime = LocalDateTime.now();

        // 调用
        notifyService.executeNotify0(task);
        // 断言：通知任务更新为请求失败，15 秒后重试
        PayNotifyTaskDO dbTask = notifyTaskMapper.selectById(task.getId());
        assertEquals(PayNotifyStatusEnum.REQUEST_FAILURE.getStatus(), dbTask.getStatus());
        assertEquals(1, dbTask.getNotifyTimes());
        assertNextNotifyTime(dbTask, beginTime, 15);
        assertNotNull(dbTask.getLastExecuteTime());
        // 断言：通知日志
        List<PayNotifyLogDO> dbLogs = notifyLogMapper.selectList();
        assertEquals(1, dbLogs.size());
        assertEquals(task.getId(), dbLogs.get(0).getTaskId());
        assertEquals(1, dbLogs.get(0).getNotifyTimes());
        assertEquals(PayNotifyStatusEnum.REQUEST_FAILURE.getStatus(), dbLogs.get(0).getStatus());
        assertTrue(dbLogs.get(0).getResponse().contains("未知的通知任务类型："));
    }

    @Test
    public void testProcessNotifyResult_success() {
        // mock 数据（task）
        PayNotifyTaskDO task = insertTask(PayNotifyStatusEnum.WAITING.getStatus(), 0, buildTime(2023, 2, 3));
        // mock 数据（其它通知任务：不应该被波及）
        PayNotifyTaskDO otherTask = insertTask(PayNotifyStatusEnum.WAITING.getStatus(), 0, buildTime(2023, 2, 3));
        // 准备参数
        CommonResult<?> invokeResult = CommonResult.success(randomString());

        // 调用
        Integer status = notifyService.processNotifyResult(task, invokeResult, null);
        // 断言：通知成功，下次通知时间不变
        assertEquals(PayNotifyStatusEnum.SUCCESS.getStatus(), status);
        PayNotifyTaskDO dbTask = notifyTaskMapper.selectById(task.getId());
        assertEquals(PayNotifyStatusEnum.SUCCESS.getStatus(), dbTask.getStatus());
        assertEquals(1, dbTask.getNotifyTimes());
        assertEquals(buildTime(2023, 2, 3), dbTask.getNextNotifyTime());
        assertNotNull(dbTask.getLastExecuteTime());
        // 断言：其它通知任务不变
        assertTask(otherTask.getId(), PayNotifyStatusEnum.WAITING.getStatus(), 0);
    }

    @Test
    public void testProcessNotifyResult_failure() {
        // mock 数据（task：已经通知 8 次，本次是最后 1 次）
        PayNotifyTaskDO task = insertTask(PayNotifyStatusEnum.REQUEST_SUCCESS.getStatus(), 8, buildTime(2023, 2, 3));
        // mock 数据（其它通知任务：不应该被波及）
        PayNotifyTaskDO otherTask = insertTask(PayNotifyStatusEnum.REQUEST_SUCCESS.getStatus(), 8, buildTime(2023, 2, 3));
        // 准备参数
        CommonResult<?> invokeResult = CommonResult.error(BAD_REQUEST);

        // 调用
        Integer status = notifyService.processNotifyResult(task, invokeResult, null);
        // 断言：通知失败，不再安排下次通知
        assertEquals(PayNotifyStatusEnum.FAILURE.getStatus(), status);
        PayNotifyTaskDO dbTask = notifyTaskMapper.selectById(task.getId());
        assertEquals(PayNotifyStatusEnum.FAILURE.getStatus(), dbTask.getStatus());
        assertEquals(9, dbTask.getNotifyTimes());
        assertEquals(buildTime(2023, 2, 3), dbTask.getNextNotifyTime());
        assertNotNull(dbTask.getLastExecuteTime());
        // 断言：其它通知任务不变
        assertTask(otherTask.getId(), PayNotifyStatusEnum.REQUEST_SUCCESS.getStatus(), 8);
    }

    @Test
    public void testProcessNotifyResult_requestSuccess() {
        // mock 数据（task：已经通知 2 次）
        PayNotifyTaskDO task = insertTask(PayNotifyStatusEnum.REQUEST_FAILURE.getStatus(), 2, buildTime(2023, 2, 3));
        // 准备参数（请求成功，但是接入方返回失败）
        CommonResult<?> invokeResult = CommonResult.error(BAD_REQUEST);
        LocalDateTime beginTime = LocalDateTime.now();

        // 调用
        Integer status = notifyService.processNotifyResult(task, invokeResult, null);
        // 断言：请求成功但结果失败，第 3 次通知失败后，间隔 30 秒重试
        assertEquals(PayNotifyStatusEnum.REQUEST_SUCCESS.getStatus(), status);
        PayNotifyTaskDO dbTask = notifyTaskMapper.selectById(task.getId());
        assertEquals(PayNotifyStatusEnum.REQUEST_SUCCESS.getStatus(), dbTask.getStatus());
        assertEquals(3, dbTask.getNotifyTimes());
        assertNextNotifyTime(dbTask, beginTime, 30);
        assertNotNull(dbTask.getLastExecuteTime());
    }

    @Test
    public void testProcessNotifyResult_requestFailure() {
        // mock 数据（task：已经通知 3 次）
        PayNotifyTaskDO task = insertTask(PayNotifyStatusEnum.REQUEST_SUCCESS.getStatus(), 3, buildTime(2023, 2, 3));
        // 准备参数（请求异常）
        RuntimeException invokeException = new RuntimeException();
        LocalDateTime beginTime = LocalDateTime.now();

        // 调用
        Integer status = notifyService.processNotifyResult(task, null, invokeException);
        // 断言：请求失败，第 4 次通知失败后，间隔 180 秒重试
        assertEquals(PayNotifyStatusEnum.REQUEST_FAILURE.getStatus(), status);
        PayNotifyTaskDO dbTask = notifyTaskMapper.selectById(task.getId());
        assertEquals(PayNotifyStatusEnum.REQUEST_FAILURE.getStatus(), dbTask.getStatus());
        assertEquals(4, dbTask.getNotifyTimes());
        assertNextNotifyTime(dbTask, beginTime, 180);
        assertNotNull(dbTask.getLastExecuteTime());
    }

    @Test
    public void testGetNotifyTask() {
        // mock 数据（task）
        PayNotifyTaskDO task = randomPojo(PayNotifyTaskDO.class);
        notifyTaskMapper.insert(task);
        // 准备参数
        Long id = task.getId();

        // 调用
        PayNotifyTaskDO dbTask = notifyService.getNotifyTask(id);
        // 断言
        assertPojoEquals(dbTask, task);
    }

    @Test
    public void testGetNotifyTaskPage() {
        // mock 数据
        PayNotifyTaskDO dbTask = randomPojo(PayNotifyTaskDO.class, o -> { // 等会查询到
            o.setAppId(1L);
            o.setType(PayNotifyTypeEnum.REFUND.getType());
            o.setDataId(100L);
            o.setStatus(PayNotifyStatusEnum.SUCCESS.getStatus());
            o.setMerchantOrderId("P110");
            o.setMerchantRefundId("R110");
            o.setMerchantTransferId("T110");
            o.setCreateTime(buildTime(2023, 2, 3));
        });
        notifyTaskMapper.insert(dbTask);
        // 测试 appId 不匹配
        notifyTaskMapper.insert(cloneIgnoreId(dbTask, o -> o.setAppId(2L)));
        // 测试 type 不匹配
        notifyTaskMapper.insert(cloneIgnoreId(dbTask, o -> o.setType(PayNotifyTypeEnum.ORDER.getType())));
        // 测试 dataId 不匹配
        notifyTaskMapper.insert(cloneIgnoreId(dbTask, o -> o.setDataId(200L)));
        // 测试 status 不匹配
        notifyTaskMapper.insert(cloneIgnoreId(dbTask, o -> o.setStatus(PayNotifyStatusEnum.FAILURE.getStatus())));
        // 测试 merchantOrderId 不匹配
        notifyTaskMapper.insert(cloneIgnoreId(dbTask, o -> o.setMerchantOrderId("P111")));
        // 测试 merchantRefundId 不匹配
        notifyTaskMapper.insert(cloneIgnoreId(dbTask, o -> o.setMerchantRefundId("R111")));
        // 测试 merchantTransferId 不匹配
        notifyTaskMapper.insert(cloneIgnoreId(dbTask, o -> o.setMerchantTransferId("T111")));
        // 测试 createTime 不匹配
        notifyTaskMapper.insert(cloneIgnoreId(dbTask, o -> o.setCreateTime(buildTime(2023, 1, 1))));
        // 准备参数
        PayNotifyTaskPageReqVO reqVO = new PayNotifyTaskPageReqVO();
        reqVO.setAppId(1L);
        reqVO.setType(PayNotifyTypeEnum.REFUND.getType());
        reqVO.setDataId(100L);
        reqVO.setStatus(PayNotifyStatusEnum.SUCCESS.getStatus());
        reqVO.setMerchantOrderId("P110");
        reqVO.setMerchantRefundId("R110");
        reqVO.setMerchantTransferId("T110");
        reqVO.setCreateTime(buildBetweenTime(2023, 2, 1, 2023, 2, 28));

        // 调用
        PageResult<PayNotifyTaskDO> pageResult = notifyService.getNotifyTaskPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertPojoEquals(dbTask, pageResult.getList().get(0));
    }

    @Test
    public void testGetNotifyLogList() {
        // mock 数据
        PayNotifyLogDO dbLog = randomPojo(PayNotifyLogDO.class, o -> o.setTaskId(1L));
        notifyLogMapper.insert(dbLog);
        // 测试 taskId 不匹配
        notifyLogMapper.insert(randomPojo(PayNotifyLogDO.class, o -> o.setTaskId(2L)));
        // 准备参数
        Long taskId = 1L;

        // 调用
        List<PayNotifyLogDO> logList = notifyService.getNotifyLogList(taskId);
        // 断言
        assertEquals(1, logList.size());
        assertPojoEquals(dbLog, logList.get(0));
    }

    /**
     * 插入支付订单的通知任务
     */
    private PayNotifyTaskDO insertTask(Integer status, Integer notifyTimes, LocalDateTime nextNotifyTime) {
        PayNotifyTaskDO task = new PayNotifyTaskDO().setAppId(1L).setType(PayNotifyTypeEnum.ORDER.getType())
                .setDataId(100L).setMerchantOrderId("M100").setStatus(status)
                .setNextNotifyTime(nextNotifyTime).setNotifyTimes(notifyTimes).setMaxNotifyTimes(9)
                .setNotifyUrl(NOTIFY_URL);
        notifyTaskMapper.insert(task);
        return task;
    }

    /**
     * 断言数据库里只有一条新建的通知任务，并返回它
     */
    private PayNotifyTaskDO assertCreatedTask(Integer type, Long dataId, Long appId, String notifyUrl) {
        List<PayNotifyTaskDO> dbTasks = notifyTaskMapper.selectList();
        assertEquals(1, dbTasks.size());
        PayNotifyTaskDO dbTask = dbTasks.get(0);
        assertEquals(type, dbTask.getType());
        assertEquals(dataId, dbTask.getDataId());
        assertEquals(appId, dbTask.getAppId());
        assertEquals(notifyUrl, dbTask.getNotifyUrl());
        assertEquals(PayNotifyStatusEnum.WAITING.getStatus(), dbTask.getStatus());
        assertEquals(0, dbTask.getNotifyTimes());
        assertEquals(9, dbTask.getMaxNotifyTimes());
        assertNotNull(dbTask.getNextNotifyTime());
        return dbTask;
    }

    /**
     * 断言事务提交后，对落库的通知任务发起了一次异步通知
     */
    private void assertExecuteNotifyAsync(PayNotifyServiceImpl self, PayNotifyTaskDO dbTask) {
        ArgumentCaptor<PayNotifyTaskDO> taskCaptor = ArgumentCaptor.forClass(PayNotifyTaskDO.class);
        verify(self).executeNotifyAsync(taskCaptor.capture());
        assertEquals(dbTask.getId(), taskCaptor.getValue().getId());
        assertEquals(0, taskCaptor.getValue().getNotifyTimes());
        verify(self, never()).executeNotify0(any());
    }

    /**
     * 断言通知任务在数据库里的状态、通知次数
     */
    private void assertTask(Long id, Integer status, Integer notifyTimes) {
        PayNotifyTaskDO dbTask = notifyTaskMapper.selectById(id);
        assertEquals(status, dbTask.getStatus());
        assertEquals(notifyTimes, dbTask.getNotifyTimes());
    }

    /**
     * 断言下次通知时间，是 beginTime 之后的 seconds 秒
     *
     * 数据库的时间精度到秒，所以前后各放宽 1 秒
     */
    private void assertNextNotifyTime(PayNotifyTaskDO dbTask, LocalDateTime beginTime, int seconds) {
        LocalDateTime nextNotifyTime = dbTask.getNextNotifyTime();
        assertFalse(nextNotifyTime.isBefore(beginTime.plusSeconds(seconds - 1)));
        assertFalse(nextNotifyTime.isAfter(LocalDateTime.now().plusSeconds(seconds + 1)));
    }

    private RLock mockLock(Long id) {
        RLock lock = mock(RLock.class);
        when(redissonClient.getLock(eq("pay_notify:lock:" + id))).thenReturn(lock);
        return lock;
    }

    /**
     * 第 1 ~ 8 次通知失败后的通知间隔（秒），与业务约定的 15s、15s、30s、3m、30m、30m、30m、1h 一致
     */
    private static Stream<Arguments> retryIntervals() {
        Stream<Arguments> intervals = Stream.of(
                Arguments.of(1, 15L), Arguments.of(2, 15L), Arguments.of(3, 30L), Arguments.of(4, 180L),
                Arguments.of(5, 1800L), Arguments.of(6, 1800L), Arguments.of(7, 1800L), Arguments.of(8, 3600L));
        // 分别覆盖：业务返回失败、调用异常
        return intervals.flatMap(arguments -> Stream.of(false, true)
                .map(invokeException -> Arguments.of(arguments.get()[0], arguments.get()[1], invokeException)));
    }

    /**
     * 重点覆盖 {@link PayNotifyServiceImpl#processNotifyResult(PayNotifyTaskDO, CommonResult, Throwable)} 的通知次数与间隔：
     * 算上首次的通知，一共 1 + 8 = 9 次（与 maxNotifyTimes 一致）；第 1 ~ 8 次通知失败后，依次使用 8 个通知间隔；第 9 次通知失败后，标记为通知失败
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    class ProcessNotifyResultTest extends BaseMockitoUnitTest {

        private final Long TASK_ID = 1024L;
        /**
         * 最大通知次数，即 {@link PayNotifyServiceImpl#createPayNotifyTask(Integer, Long)} 写入的 maxNotifyTimes
         */
        private static final int MAX_NOTIFY_TIMES = 9;

        @InjectMocks
        private PayNotifyServiceImpl notifyService;

        @Mock
        private PayNotifyTaskMapper notifyTaskMapper;

        @ParameterizedTest(name = "第 {0} 次通知失败（异常：{2}），{1} 秒后重试")
        @MethodSource("cn.iocoder.yudao.module.pay.service.notify.PayNotifyServiceTest#retryIntervals")
        public void testProcessNotifyResult_retry(int notifyTimes, long expectedIntervalSeconds, boolean invokeException) {
            // 准备参数：本次是第 notifyTimes 次通知
            PayNotifyTaskDO task = buildTask(notifyTimes - 1);

            // 调用
            LocalDateTime before = LocalDateTime.now();
            Integer status = invokeFailure(task, invokeException);
            LocalDateTime after = LocalDateTime.now();
            // 断言：未超过最大通知次数，按照间隔安排下一次通知
            Integer expectedStatus = invokeException ? PayNotifyStatusEnum.REQUEST_FAILURE.getStatus()
                    : PayNotifyStatusEnum.REQUEST_SUCCESS.getStatus();
            assertEquals(expectedStatus, status);
            PayNotifyTaskDO updateTask = captureUpdateTask();
            assertEquals(TASK_ID, updateTask.getId());
            assertEquals(notifyTimes, updateTask.getNotifyTimes());
            assertEquals(expectedStatus, updateTask.getStatus());
            assertBetween(before, after, updateTask.getLastExecuteTime());
            assertBetween(before.plusSeconds(expectedIntervalSeconds), after.plusSeconds(expectedIntervalSeconds),
                    updateTask.getNextNotifyTime());
        }

        @ParameterizedTest(name = "第 9 次通知失败（异常：{0}），标记为通知失败")
        @ValueSource(booleans = {false, true})
        public void testProcessNotifyResult_lastFailure(boolean invokeException) {
            // 准备参数：本次是第 9 次（最后一次）通知
            PayNotifyTaskDO task = buildTask(MAX_NOTIFY_TIMES - 1);

            // 调用
            LocalDateTime before = LocalDateTime.now();
            Integer status = invokeFailure(task, invokeException);
            LocalDateTime after = LocalDateTime.now();
            // 断言：标记为通知失败，不再安排下一次通知
            assertEquals(PayNotifyStatusEnum.FAILURE.getStatus(), status);
            PayNotifyTaskDO updateTask = captureUpdateTask();
            assertEquals(TASK_ID, updateTask.getId());
            assertEquals(MAX_NOTIFY_TIMES, updateTask.getNotifyTimes());
            assertEquals(PayNotifyStatusEnum.FAILURE.getStatus(), updateTask.getStatus());
            assertBetween(before, after, updateTask.getLastExecuteTime());
            assertNull(updateTask.getNextNotifyTime());
        }

        @ParameterizedTest(name = "第 {0} 次通知成功")
        @ValueSource(ints = {1, 8, MAX_NOTIFY_TIMES})
        public void testProcessNotifyResult_success(int notifyTimes) {
            // 准备参数：本次是第 notifyTimes 次通知
            PayNotifyTaskDO task = buildTask(notifyTimes - 1);

            // 调用
            LocalDateTime before = LocalDateTime.now();
            Integer status = notifyService.processNotifyResult(task, CommonResult.success(true), null);
            LocalDateTime after = LocalDateTime.now();
            // 断言：标记为通知成功，不再安排下一次通知
            assertEquals(PayNotifyStatusEnum.SUCCESS.getStatus(), status);
            PayNotifyTaskDO updateTask = captureUpdateTask();
            assertEquals(TASK_ID, updateTask.getId());
            assertEquals(notifyTimes, updateTask.getNotifyTimes());
            assertEquals(PayNotifyStatusEnum.SUCCESS.getStatus(), updateTask.getStatus());
            assertBetween(before, after, updateTask.getLastExecuteTime());
            assertNull(updateTask.getNextNotifyTime());
        }

        /**
         * 构建通知任务
         *
         * @param notifyTimes 已经通知的次数
         * @return 通知任务
         */
        private PayNotifyTaskDO buildTask(int notifyTimes) {
            return new PayNotifyTaskDO().setId(TASK_ID).setNotifyTimes(notifyTimes).setMaxNotifyTimes(MAX_NOTIFY_TIMES)
                    .setStatus(notifyTimes == 0 ? PayNotifyStatusEnum.WAITING.getStatus()
                            : PayNotifyStatusEnum.REQUEST_FAILURE.getStatus());
        }

        /**
         * 处理一次失败的通知结果
         *
         * @param task 通知任务
         * @param invokeException true：调用异常；false：业务返回失败
         * @return 最终任务的状态
         */
        private Integer invokeFailure(PayNotifyTaskDO task, boolean invokeException) {
            if (invokeException) {
                return notifyService.processNotifyResult(task, null, new RuntimeException("模拟请求超时"));
            }
            return notifyService.processNotifyResult(task, CommonResult.error(500, "模拟业务处理失败"), null);
        }

        /**
         * 断言：只更新了一次通知任务，并返回更新的内容
         */
        private PayNotifyTaskDO captureUpdateTask() {
            ArgumentCaptor<PayNotifyTaskDO> updateTaskCaptor = ArgumentCaptor.forClass(PayNotifyTaskDO.class);
            verify(notifyTaskMapper).updateById(updateTaskCaptor.capture());
            verifyNoMoreInteractions(notifyTaskMapper);
            return updateTaskCaptor.getValue();
        }

        private void assertBetween(LocalDateTime expectedMin, LocalDateTime expectedMax, LocalDateTime actual) {
            assertNotNull(actual);
            assertFalse(actual.isBefore(expectedMin), () -> actual + " 早于 " + expectedMin);
            assertFalse(actual.isAfter(expectedMax), () -> actual + " 晚于 " + expectedMax);
        }

    }

}
