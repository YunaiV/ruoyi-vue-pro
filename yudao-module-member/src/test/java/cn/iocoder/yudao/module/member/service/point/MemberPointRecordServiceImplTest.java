package cn.iocoder.yudao.module.member.service.point;

import cn.iocoder.yudao.framework.common.biz.system.oauth2.OAuth2TokenCommonApi;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.member.controller.admin.point.vo.recrod.MemberPointRecordPageReqVO;
import cn.iocoder.yudao.module.member.controller.app.point.vo.AppMemberPointRecordPageReqVO;
import cn.iocoder.yudao.module.member.dal.dataobject.point.MemberPointRecordDO;
import cn.iocoder.yudao.module.member.dal.dataobject.user.MemberUserDO;
import cn.iocoder.yudao.module.member.dal.mysql.point.MemberPointRecordMapper;
import cn.iocoder.yudao.module.member.dal.mysql.user.MemberUserMapper;
import cn.iocoder.yudao.module.member.mq.producer.user.MemberUserProducer;
import cn.iocoder.yudao.module.member.service.user.MemberUserService;
import cn.iocoder.yudao.module.member.service.user.MemberUserServiceImpl;
import cn.iocoder.yudao.module.system.api.sms.SmsCodeApi;
import cn.iocoder.yudao.module.system.api.social.SocialClientApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildBetweenTime;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomString;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.USER_POINT_NOT_ENOUGH;
import static cn.iocoder.yudao.module.member.enums.point.MemberPointBizTypeEnum.ORDER_GIVE_CANCEL;
import static cn.iocoder.yudao.module.member.enums.point.MemberPointBizTypeEnum.ORDER_USE;
import static cn.iocoder.yudao.module.member.enums.point.MemberPointBizTypeEnum.SIGN;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@link MemberPointRecordServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({MemberPointRecordServiceImpl.class, MemberUserServiceImpl.class})
public class MemberPointRecordServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MemberPointRecordServiceImpl memberPointRecordService;

    @Resource
    private MemberUserMapper memberUserMapper;
    @Resource
    private MemberPointRecordMapper memberPointRecordMapper;
    @Resource
    private PlatformTransactionManager transactionManager;

    @MockitoSpyBean
    private MemberUserService memberUserService;
    @MockitoBean
    private SmsCodeApi smsCodeApi;
    @MockitoBean
    private SocialClientApi socialClientApi;
    @MockitoBean
    private OAuth2TokenCommonApi oauth2TokenApi;
    @MockitoBean
    private PasswordEncoder passwordEncoder;
    @MockitoBean
    private MemberUserProducer memberUserProducer;

    // ========== createPointRecord ==========

    @Test
    public void testCreatePointRecord_concurrentDecrNotEnough() throws Exception {
        // mock 数据
        MemberUserDO user = createUser(100);

        // 调用：两笔并发各扣 80 积分
        List<Throwable> errors = concurrentCreatePointRecord(user.getId(), -80);
        // 断言：两笔都通过了预检查，但只有一笔扣减成功
        verify(memberUserService, times(2)).updateUserPoint(eq(user.getId()), eq(-80));
        assertEquals(1, errors.size());
        assertServiceException(() -> {
            throw errors.get(0);
        }, USER_POINT_NOT_ENOUGH);
        assertEquals(20, memberUserMapper.selectById(user.getId()).getPoint());
        // 断言：失败的一笔整体回滚，只有成功的一笔流水
        List<MemberPointRecordDO> records = getPointRecordList(user.getId());
        assertEquals(1, records.size());
        assertEquals(-80, records.get(0).getPoint());
        assertEquals(20, records.get(0).getTotalPoint());
    }

    @Test
    public void testCreatePointRecord_concurrentDecr() throws Exception {
        // mock 数据
        MemberUserDO user = createUser(100);

        // 调用：两笔并发各扣 40 积分
        List<Throwable> errors = concurrentCreatePointRecord(user.getId(), -40);
        // 断言：流水按实际扣减先后记录变动后的积分
        assertEquals(0, errors.size());
        assertEquals(20, memberUserMapper.selectById(user.getId()).getPoint());
        List<MemberPointRecordDO> records = getPointRecordList(user.getId());
        assertEquals(Arrays.asList(-40, -40), convertList(records, MemberPointRecordDO::getPoint));
        assertEquals(Arrays.asList(60, 20), convertList(records, MemberPointRecordDO::getTotalPoint));
    }

    @Test
    public void testCreatePointRecord_concurrentIncr() throws Exception {
        // mock 数据
        MemberUserDO user = createUser(100);

        // 调用：两笔并发各加 40 积分
        List<Throwable> errors = concurrentCreatePointRecord(user.getId(), 40);
        // 断言：流水按实际增加先后记录变动后的积分
        assertEquals(0, errors.size());
        assertEquals(180, memberUserMapper.selectById(user.getId()).getPoint());
        List<MemberPointRecordDO> records = getPointRecordList(user.getId());
        assertEquals(Arrays.asList(40, 40), convertList(records, MemberPointRecordDO::getPoint));
        assertEquals(Arrays.asList(140, 180), convertList(records, MemberPointRecordDO::getTotalPoint));
    }

    @Test
    public void testCreatePointRecord_notEnough() {
        // mock 数据
        MemberUserDO user = createUser(20);

        // 调用：预检查积分不足，打印日志后直接返回
        memberPointRecordService.createPointRecord(user.getId(), -80, SIGN, randomString());
        // 断言
        verify(memberUserService, never()).updateUserPoint(anyLong(), anyInt());
        assertEquals(20, memberUserMapper.selectById(user.getId()).getPoint());
        assertEquals(0, getPointRecordList(user.getId()).size());
    }

    @Test
    public void testCreatePointRecord_orderUseNotEnough() {
        // mock 数据：例如说，并发下单时，前一笔已扣减积分
        MemberUserDO user = createUser(20);

        // 调用，并断言异常：下单抵扣积分不足，需抛出异常，使订单一起回滚
        assertServiceException(() -> memberPointRecordService.createPointRecord(user.getId(), -80, ORDER_USE,
                randomString()), USER_POINT_NOT_ENOUGH);
        // 断言
        verify(memberUserService, never()).updateUserPoint(anyLong(), anyInt());
        assertEquals(20, memberUserMapper.selectById(user.getId()).getPoint());
        assertEquals(0, getPointRecordList(user.getId()).size());
    }

    @Test
    public void testCreatePointRecord_orderGiveCancelNotEnough() {
        // mock 数据：赠送的积分，已经被使用
        MemberUserDO user = createUser(20);

        // 调用：取消订单扣除赠送积分时，积分不足，保持打印日志后直接返回，不阻塞取消订单
        memberPointRecordService.createPointRecord(user.getId(), -80, ORDER_GIVE_CANCEL, randomString());
        // 断言
        verify(memberUserService, never()).updateUserPoint(anyLong(), anyInt());
        assertEquals(20, memberUserMapper.selectById(user.getId()).getPoint());
        assertEquals(0, getPointRecordList(user.getId()).size());
    }

    @Test
    public void testCreatePointRecord_orderUseSuccess() {
        // mock 数据
        MemberUserDO user = createUser(100);

        // 调用：下单抵扣积分，积分充足
        memberPointRecordService.createPointRecord(user.getId(), -100, ORDER_USE, randomString());
        // 断言
        assertEquals(0, memberUserMapper.selectById(user.getId()).getPoint());
        List<MemberPointRecordDO> records = getPointRecordList(user.getId());
        assertEquals(1, records.size());
        assertEquals(-100, records.get(0).getPoint());
        assertEquals(0, records.get(0).getTotalPoint());
    }

    @Test
    public void testCreatePointRecord_sameSqlSession() {
        // mock 数据
        MemberUserDO user = createUser(100);

        // 调用：同一事务（SqlSession）内，先查询，再变动积分，再查询
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            MemberUserDO cachedUser = memberUserMapper.selectById(user.getId());
            assertSame(cachedUser, memberUserMapper.selectById(user.getId())); // 命中一级缓存
            assertEquals(100, cachedUser.getPoint());

            memberPointRecordService.createPointRecord(user.getId(), -30, SIGN, randomString());

            // 断言：UPDATE 清空了一级缓存，查询到自身写入的积分
            MemberUserDO latestUser = memberUserMapper.selectById(user.getId());
            assertNotSame(cachedUser, latestUser);
            assertEquals(70, latestUser.getPoint());
        });
        // 断言：流水使用 UPDATE 后重新读取的积分
        verify(memberUserService, times(2)).getUser(eq(user.getId()));
        List<MemberPointRecordDO> records = getPointRecordList(user.getId());
        assertEquals(1, records.size());
        assertEquals(70, records.get(0).getTotalPoint());
        assertEquals(70, memberUserMapper.selectById(user.getId()).getPoint());
    }

    @Test
    public void testCreatePointRecord_insertFailRollback() {
        // mock 数据
        MemberUserDO user = createUser(100);
        // mock 方法：记录每次读取到的积分
        List<Integer> readPoints = new CopyOnWriteArrayList<>();
        doAnswer(invocation -> {
            MemberUserDO result = (MemberUserDO) invocation.callRealMethod();
            readPoints.add(result.getPoint());
            return result;
        }).when(memberUserService).getUser(eq(user.getId()));

        // 调用：bizId 为空，违反 biz_id 非空约束，插入流水失败
        assertThrows(DataIntegrityViolationException.class,
                () -> memberPointRecordService.createPointRecord(user.getId(), -30, SIGN, null));
        // 断言：事务内积分已扣减为 70，随插入流水失败一起回滚
        assertEquals(Arrays.asList(100, 70), readPoints);
        assertEquals(100, memberUserMapper.selectById(user.getId()).getPoint());
        assertEquals(0, getPointRecordList(user.getId()).size());
    }

    // ========== getPointRecordPage ==========

    @Test
    public void testGetPointRecordPage_app() {
        // mock 数据（当前用户：一条增加、一条减少；另一个用户：一条增加）
        MemberUserDO user = createUser(100);
        MemberUserDO otherUser = createUser(100);
        MemberPointRecordDO addRecord = insertPointRecord(user.getId(), 10);
        MemberPointRecordDO reduceRecord = insertPointRecord(user.getId(), -5);
        insertPointRecord(otherUser.getId(), 7);

        // 调用：不筛选增减
        PageResult<MemberPointRecordDO> pageResult = memberPointRecordService.getPointRecordPage(user.getId(),
                new AppMemberPointRecordPageReqVO());
        // 断言：只有当前用户的记录，按编号倒序
        assertEquals(2, pageResult.getTotal());
        assertEquals(Arrays.asList(reduceRecord.getId(), addRecord.getId()),
                convertList(pageResult.getList(), MemberPointRecordDO::getId));

        // 调用：只看增加
        pageResult = memberPointRecordService.getPointRecordPage(user.getId(),
                new AppMemberPointRecordPageReqVO().setAddStatus(true));
        // 断言
        assertEquals(Collections.singletonList(addRecord.getId()),
                convertList(pageResult.getList(), MemberPointRecordDO::getId));

        // 调用：只看减少
        pageResult = memberPointRecordService.getPointRecordPage(user.getId(),
                new AppMemberPointRecordPageReqVO().setAddStatus(false));
        // 断言
        assertEquals(Collections.singletonList(reduceRecord.getId()),
                convertList(pageResult.getList(), MemberPointRecordDO::getId));
    }

    @Test
    public void testGetPointRecordPage_admin_nickname() {
        // mock 数据（两个用户各一条记录）
        MemberUserDO user = createUser(100, "芋道源码");
        MemberUserDO otherUser = createUser(100, "土豆");
        MemberPointRecordDO record = insertPointRecord(user.getId(), 10);
        insertPointRecord(otherUser.getId(), 7);

        // 调用：昵称模糊匹配到一个用户
        PageResult<MemberPointRecordDO> pageResult = memberPointRecordService.getPointRecordPage(
                new MemberPointRecordPageReqVO().setNickname("芋道"));
        // 断言：只有这个用户的记录
        assertEquals(1, pageResult.getTotal());
        assertEquals(record.getId(), pageResult.getList().get(0).getId());

        // 调用：昵称没有匹配的用户
        pageResult = memberPointRecordService.getPointRecordPage(
                new MemberPointRecordPageReqVO().setNickname("不存在"));
        // 断言：返回空分页
        assertEquals(0, pageResult.getTotal());
        assertTrue(pageResult.getList().isEmpty());
    }

    @Test
    public void testGetPointRecordPage_admin_createTime() {
        // mock 数据（范围内、范围外各一条记录）
        MemberUserDO user = createUser(100);
        MemberPointRecordDO record = insertPointRecord(user.getId(), 10, buildTime(2020, 12, 12));
        insertPointRecord(user.getId(), 7, buildTime(2020, 11, 11));

        // 调用
        PageResult<MemberPointRecordDO> pageResult = memberPointRecordService.getPointRecordPage(
                new MemberPointRecordPageReqVO().setCreateTime(buildBetweenTime(2020, 12, 1, 2020, 12, 24)));
        // 断言：只有创建时间在范围内的记录
        assertEquals(1, pageResult.getTotal());
        assertEquals(record.getId(), pageResult.getList().get(0).getId());
    }

    // ========== 私有方法 ==========

    /**
     * 两个线程各自开启事务，都读取到变动前的积分后，再并发变动积分
     *
     * @return 失败线程的异常
     */
    private List<Throwable> concurrentCreatePointRecord(Long userId, Integer point) throws Exception {
        // 首次读取积分后，等待另一个线程也读取完成；UPDATE 后的重新读取不再等待
        CountDownLatch latch = new CountDownLatch(2);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            latch.countDown();
            assertTrue(latch.await(10, TimeUnit.SECONDS));
            return result;
        }).when(memberUserService).getUser(eq(userId));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futures.add(executor.submit(() -> memberPointRecordService.createPointRecord(
                        userId, point, SIGN, randomString())));
            }
            List<Throwable> errors = new ArrayList<>();
            for (Future<?> future : futures) {
                try {
                    future.get(30, TimeUnit.SECONDS);
                } catch (ExecutionException ex) {
                    errors.add(ex.getCause());
                }
            }
            return errors;
        } finally {
            executor.shutdownNow();
        }
    }

    private MemberUserDO createUser(Integer point) {
        MemberUserDO user = MemberUserDO.builder().mobile("15601691300").status(CommonStatusEnum.ENABLE.getStatus())
                .registerIp("127.0.0.1").point(point).build();
        memberUserMapper.insert(user);
        return user;
    }

    private MemberUserDO createUser(Integer point, String nickname) {
        MemberUserDO user = MemberUserDO.builder().mobile("15601691300").status(CommonStatusEnum.ENABLE.getStatus())
                .registerIp("127.0.0.1").point(point).nickname(nickname).build();
        memberUserMapper.insert(user);
        return user;
    }

    private MemberPointRecordDO insertPointRecord(Long userId, Integer point) {
        MemberPointRecordDO record = new MemberPointRecordDO().setUserId(userId).setBizId(randomString())
                .setBizType(SIGN.getType()).setTitle(SIGN.getName()).setPoint(point).setTotalPoint(100);
        memberPointRecordMapper.insert(record);
        return record;
    }

    private MemberPointRecordDO insertPointRecord(Long userId, Integer point, LocalDateTime createTime) {
        MemberPointRecordDO record = new MemberPointRecordDO().setUserId(userId).setBizId(randomString())
                .setBizType(SIGN.getType()).setTitle(SIGN.getName()).setPoint(point).setTotalPoint(100);
        record.setCreateTime(createTime);
        memberPointRecordMapper.insert(record);
        return record;
    }

    private List<MemberPointRecordDO> getPointRecordList(Long userId) {
        return memberPointRecordMapper.selectList(new LambdaQueryWrapperX<MemberPointRecordDO>()
                .eq(MemberPointRecordDO::getUserId, userId)
                .orderByAsc(MemberPointRecordDO::getId));
    }

}
