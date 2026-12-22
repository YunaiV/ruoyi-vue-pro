package cn.iocoder.yudao.module.hrm.service.insurance.monthrecord;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.hrm.controller.admin.insurance.vo.monthrecord.HrmInsuranceMonthRecordCreateReqVO;
import cn.iocoder.yudao.module.hrm.dal.dataobject.insurance.monthrecord.HrmInsuranceMonthEmployeeRecordDO;
import cn.iocoder.yudao.module.hrm.dal.dataobject.insurance.monthrecord.HrmInsuranceMonthRecordDO;
import cn.iocoder.yudao.module.hrm.dal.mysql.insurance.monthrecord.HrmInsuranceMonthRecordMapper;
import cn.iocoder.yudao.module.hrm.dal.redis.insurance.HrmInsuranceMonthRecordLockRedisDAO;
import cn.iocoder.yudao.module.hrm.enums.insurance.employee.HrmInsuranceEmployeeStatusEnum;
import cn.iocoder.yudao.module.hrm.enums.insurance.monthrecord.HrmInsuranceMonthStatusEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.LOCKED;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.hrm.dal.redis.RedisKeyConstants.INSURANCE_MONTH_RECORD_MUTATION_LOCK;
import static cn.iocoder.yudao.module.hrm.enums.ErrorCodeConstants.INSURANCE_FIRST_MONTH_RECORD_EXISTS;
import static cn.iocoder.yudao.module.hrm.enums.ErrorCodeConstants.INSURANCE_MONTH_RECORD_CANNOT_DELETE_ONLY;
import static cn.iocoder.yudao.module.hrm.enums.ErrorCodeConstants.INSURANCE_MONTH_RECORD_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link HrmInsuranceMonthRecordServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({HrmInsuranceMonthRecordServiceImpl.class, HrmInsuranceMonthRecordLockRedisDAO.class})
public class HrmInsuranceMonthRecordServiceImplTest extends BaseDbAndRedisUnitTest {

    @Resource
    private HrmInsuranceMonthRecordServiceImpl monthRecordService;

    @Resource
    private HrmInsuranceMonthRecordMapper monthRecordMapper;
    @Resource
    private RedissonClient redissonClient;

    @MockitoBean
    private HrmInsuranceMonthEmployeeRecordService monthEmployeeRecordService;

    @Test
    public void testCreateFirstMonthRecord_success() {
        // 准备参数
        HrmInsuranceMonthRecordCreateReqVO reqVO =
                new HrmInsuranceMonthRecordCreateReqVO().setYear(2026).setMonth(7);
        // mock 方法：生成员工月记录时，记录是否持有变更锁，并在事务提交前再记录一次
        when(monthEmployeeRecordService.getMonthEmployeeRecordListByMonthRecordId(anyLong()))
                .thenReturn(Collections.emptyList());
        AtomicBoolean lockedWhenCreate = new AtomicBoolean();
        AtomicBoolean lockedBeforeCommit = new AtomicBoolean();
        doAnswer(invocation -> {
            lockedWhenCreate.set(getMutationLock().isHeldByCurrentThread());
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void beforeCommit(boolean readOnly) {
                    lockedBeforeCommit.set(getMutationLock().isHeldByCurrentThread());
                }

            });
            return null;
        }).when(monthEmployeeRecordService).createMonthEmployeeRecordList(any(HrmInsuranceMonthRecordDO.class));

        // 调用
        Long id = monthRecordService.createFirstMonthRecord(reqVO);
        // 断言
        assertNotNull(id);
        HrmInsuranceMonthRecordDO monthRecord = monthRecordMapper.selectById(id);
        assertEquals("2026年7月社保表", monthRecord.getTitle());
        assertEquals(HrmInsuranceMonthStatusEnum.UNARCHIVED.getStatus(), monthRecord.getStatus());
        assertEquals(0, monthRecord.getInsuredEmployeeCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(monthRecord.getPersonalInsuranceAmount()));
        // 断言：持有变更锁生成员工月记录，事务提交后才释放锁
        assertTrue(lockedWhenCreate.get());
        assertTrue(lockedBeforeCommit.get());
        assertFalse(getMutationLock().isLocked());
    }

    @Test
    public void testCreateFirstMonthRecord_locked() throws Exception {
        // 准备参数
        HrmInsuranceMonthRecordCreateReqVO reqVO =
                new HrmInsuranceMonthRecordCreateReqVO().setYear(2026).setMonth(7);
        // mock 数据（其它请求持有变更锁）
        try (AutoCloseable ignored = lockByOtherRequest()) {
            // 调用，并断言异常
            assertServiceException(() -> monthRecordService.createFirstMonthRecord(reqVO), LOCKED);
        }
        // 断言：未创建社保表
        assertEquals(0L, monthRecordMapper.selectCount());
        verify(monthEmployeeRecordService, never()).createMonthEmployeeRecordList(any(HrmInsuranceMonthRecordDO.class));
    }

    @Test
    public void testCreateNextMonthRecord_locked() throws Exception {
        // mock 数据
        HrmInsuranceMonthRecordDO currentMonthRecord = randomMonthRecord(2026, 6,
                HrmInsuranceMonthStatusEnum.UNARCHIVED.getStatus());
        monthRecordMapper.insert(currentMonthRecord);
        // mock 数据（其它请求持有变更锁）
        try (AutoCloseable ignored = lockByOtherRequest()) {
            // 调用，并断言异常
            assertServiceException(() -> monthRecordService.createNextMonthRecord(), LOCKED);
        }
        // 断言：未归档、未创建次月
        assertEquals(HrmInsuranceMonthStatusEnum.UNARCHIVED.getStatus(),
                monthRecordMapper.selectById(currentMonthRecord.getId()).getStatus());
        assertEquals(1L, monthRecordMapper.selectCount());
    }

    @Test
    public void testDeleteMonthRecord_locked() throws Exception {
        // mock 数据
        HrmInsuranceMonthRecordDO previousMonthRecord = randomMonthRecord(2026, 6,
                HrmInsuranceMonthStatusEnum.ARCHIVED.getStatus());
        monthRecordMapper.insert(previousMonthRecord);
        HrmInsuranceMonthRecordDO currentMonthRecord = randomMonthRecord(2026, 7,
                HrmInsuranceMonthStatusEnum.UNARCHIVED.getStatus());
        monthRecordMapper.insert(currentMonthRecord);
        // mock 数据（其它请求持有变更锁）
        try (AutoCloseable ignored = lockByOtherRequest()) {
            // 调用，并断言异常
            assertServiceException(() -> monthRecordService.deleteMonthRecord(currentMonthRecord.getId()), LOCKED);
        }
        // 断言：未删除
        assertNotNull(monthRecordMapper.selectById(currentMonthRecord.getId()));
        verify(monthEmployeeRecordService, never()).deleteMonthEmployeeRecordListByMonthRecordId(anyLong());
    }

    @Test
    public void testCreateFirstMonthRecord_recordExists() {
        // mock 数据
        monthRecordMapper.insert(randomMonthRecord(2026, 6,
                HrmInsuranceMonthStatusEnum.UNARCHIVED.getStatus()));
        // 准备参数
        HrmInsuranceMonthRecordCreateReqVO reqVO =
                new HrmInsuranceMonthRecordCreateReqVO().setYear(2026).setMonth(7);

        // 调用，并断言异常
        assertServiceException(() -> monthRecordService.createFirstMonthRecord(reqVO),
                INSURANCE_FIRST_MONTH_RECORD_EXISTS);
        // 断言：事务回滚后释放变更锁
        assertFalse(getMutationLock().isLocked());
    }

    @Test
    public void testCreateNextMonthRecord_firstMonthNotExists() {
        // 调用，并断言异常
        assertServiceException(() -> monthRecordService.createNextMonthRecord(),
                INSURANCE_MONTH_RECORD_NOT_EXISTS);
    }

    @Test
    public void testCreateNextMonthRecord_emptyMonthSuccess() {
        // mock 数据
        HrmInsuranceMonthRecordDO currentMonthRecord = randomMonthRecord(2026, 6,
                HrmInsuranceMonthStatusEnum.UNARCHIVED.getStatus());
        monthRecordMapper.insert(currentMonthRecord);
        // mock 方法
        when(monthEmployeeRecordService.getMonthEmployeeRecordListByMonthRecordId(anyLong()))
                .thenReturn(Collections.emptyList());

        // 调用
        Long nextMonthRecordId = monthRecordService.createNextMonthRecord();
        // 断言
        assertEquals(HrmInsuranceMonthStatusEnum.ARCHIVED.getStatus(),
                monthRecordMapper.selectById(currentMonthRecord.getId()).getStatus());
        assertEquals(7, monthRecordMapper.selectById(nextMonthRecordId).getMonth());
    }

    @Test
    public void testCreateNextMonthRecord_success() {
        // mock 数据
        HrmInsuranceMonthRecordDO currentMonthRecord = randomMonthRecord(2026, 12,
                HrmInsuranceMonthStatusEnum.UNARCHIVED.getStatus());
        monthRecordMapper.insert(currentMonthRecord);
        // mock 方法：生成员工月记录时，记录是否持有变更锁
        when(monthEmployeeRecordService.getMonthEmployeeRecordListByMonthRecordId(anyLong()))
                .thenReturn(Collections.emptyList());
        AtomicBoolean lockedWhenCreate = new AtomicBoolean();
        doAnswer(invocation -> {
            lockedWhenCreate.set(getMutationLock().isHeldByCurrentThread());
            return null;
        }).when(monthEmployeeRecordService).createMonthEmployeeRecordList(any(HrmInsuranceMonthRecordDO.class));

        // 调用
        Long nextMonthRecordId = monthRecordService.createNextMonthRecord();
        // 断言
        assertEquals(HrmInsuranceMonthStatusEnum.ARCHIVED.getStatus(),
                monthRecordMapper.selectById(currentMonthRecord.getId()).getStatus());
        HrmInsuranceMonthRecordDO nextMonthRecord = monthRecordMapper.selectById(nextMonthRecordId);
        assertEquals(2027, nextMonthRecord.getYear());
        assertEquals(1, nextMonthRecord.getMonth());
        // 断言：持有变更锁生成员工月记录，事务完成后释放锁
        assertTrue(lockedWhenCreate.get());
        assertFalse(getMutationLock().isLocked());
    }

    @Test
    public void testDeleteMonthRecord_success() {
        // mock 数据
        HrmInsuranceMonthRecordDO previousMonthRecord = randomMonthRecord(2026, 6,
                HrmInsuranceMonthStatusEnum.ARCHIVED.getStatus());
        monthRecordMapper.insert(previousMonthRecord);
        HrmInsuranceMonthRecordDO currentMonthRecord = randomMonthRecord(2026, 7,
                HrmInsuranceMonthStatusEnum.UNARCHIVED.getStatus());
        monthRecordMapper.insert(currentMonthRecord);
        // mock 方法：删除员工月记录时，记录是否持有变更锁
        AtomicBoolean lockedWhenDelete = new AtomicBoolean();
        doAnswer(invocation -> {
            lockedWhenDelete.set(getMutationLock().isHeldByCurrentThread());
            return null;
        }).when(monthEmployeeRecordService).deleteMonthEmployeeRecordListByMonthRecordId(eq(currentMonthRecord.getId()));

        // 调用
        monthRecordService.deleteMonthRecord(currentMonthRecord.getId());
        // 断言
        assertNull(monthRecordMapper.selectById(currentMonthRecord.getId()));
        assertEquals(HrmInsuranceMonthStatusEnum.UNARCHIVED.getStatus(),
                monthRecordMapper.selectById(previousMonthRecord.getId()).getStatus());
        // 断言：持有变更锁删除员工月记录，事务完成后释放锁
        assertTrue(lockedWhenDelete.get());
        assertFalse(getMutationLock().isLocked());
    }

    @Test
    public void testDeleteMonthRecord_onlyOne() {
        // mock 数据
        HrmInsuranceMonthRecordDO monthRecord = randomMonthRecord(2026, 7,
                HrmInsuranceMonthStatusEnum.UNARCHIVED.getStatus());
        monthRecordMapper.insert(monthRecord);

        // 调用，并断言异常
        assertServiceException(() -> monthRecordService.deleteMonthRecord(monthRecord.getId()),
                INSURANCE_MONTH_RECORD_CANNOT_DELETE_ONLY);
    }

    private HrmInsuranceMonthRecordDO randomMonthRecord(Integer year, Integer month, Integer status) {
        return randomPojo(HrmInsuranceMonthRecordDO.class, record -> record
                .setId(null).setTitle(year + "年" + month + "月社保表")
                .setYear(year).setMonth(month)
                .setInsuredEmployeeCount(1).setStoppedEmployeeCount(0).setStatus(status)
                .setPersonalInsuranceAmount(BigDecimal.valueOf(100))
                .setPersonalProvidentFundAmount(BigDecimal.valueOf(50))
                .setCorporateInsuranceAmount(BigDecimal.valueOf(200))
                .setCorporateProvidentFundAmount(BigDecimal.valueOf(50)));
    }

    /**
     * 获得月度社保表变更锁，与被测 DAO 使用同一个 key
     */
    private RLock getMutationLock() {
        return redissonClient.getLock(INSURANCE_MONTH_RECORD_MUTATION_LOCK);
    }

    /**
     * 由另一个线程持有变更锁，模拟其它请求正在变更月度社保表
     *
     * 被测请求要等满 DAO 的等待时间（10 秒）才超时拒绝；关闭返回值时强制释放锁
     *
     * @return 释放锁的句柄
     */
    private AutoCloseable lockByOtherRequest() throws Exception {
        RLock lock = getMutationLock();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            executor.submit(() -> lock.lock()).get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            executor.shutdownNow();
            throw e;
        }
        return () -> {
            lock.forceUnlock();
            executor.shutdownNow();
        };
    }

}
