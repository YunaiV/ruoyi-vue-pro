package cn.iocoder.yudao.module.promotion.service.bargain;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.promotion.api.bargain.dto.BargainValidateJoinRespDTO;
import cn.iocoder.yudao.module.promotion.controller.app.bargain.vo.record.AppBargainRecordCreateReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.bargain.BargainActivityDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.bargain.BargainRecordDO;
import cn.iocoder.yudao.module.promotion.dal.mysql.bargain.BargainRecordMapper;
import cn.iocoder.yudao.module.promotion.enums.bargain.BargainRecordStatusEnum;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Collections;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link BargainRecordServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class BargainRecordServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private BargainRecordServiceImpl bargainRecordService;

    @Mock
    private BargainRecordMapper bargainRecordMapper;
    @Mock
    private BargainActivityService bargainActivityService;

    @Test
    public void testCreateBargainRecord_success() {
        // 准备参数
        Long userId = 1L;
        AppBargainRecordCreateReqVO reqVO = new AppBargainRecordCreateReqVO().setActivityId(10L);
        // mock 方法（活动可参与，已成功 1 次，上限 2 次）
        when(bargainActivityService.validateBargainActivityCanJoin(eq(10L))).thenReturn(buildActivity());
        when(bargainRecordMapper.selectListByUserIdAndActivityIdAndStatus(eq(userId), eq(10L),
                eq(BargainRecordStatusEnum.IN_PROGRESS.getStatus()))).thenReturn(Collections.emptyList());
        when(bargainRecordMapper.selectCountByUserIdAndActivityIdAndStatus(eq(userId), eq(10L),
                eq(BargainRecordStatusEnum.SUCCESS.getStatus()))).thenReturn(1L);
        doAnswer(invocation -> {
            invocation.<BargainRecordDO>getArgument(0).setId(100L);
            return 1;
        }).when(bargainRecordMapper).insert(any(BargainRecordDO.class));

        // 调用
        Long id = bargainRecordService.createBargainRecord(userId, reqVO);
        // 断言
        assertEquals(100L, id);
        ArgumentCaptor<BargainRecordDO> captor = ArgumentCaptor.forClass(BargainRecordDO.class);
        verify(bargainRecordMapper).insert(captor.capture());
        BargainRecordDO record = captor.getValue();
        assertEquals(userId, record.getUserId());
        assertEquals(10L, record.getActivityId());
        assertEquals(20L, record.getSpuId());
        assertEquals(21L, record.getSkuId());
        assertEquals(1000, record.getBargainFirstPrice());
        assertEquals(1000, record.getBargainPrice()); // 初始砍价金额等于起始价
        assertEquals(BargainRecordStatusEnum.IN_PROGRESS.getStatus(), record.getStatus());
    }

    @Test
    public void testCreateBargainRecord_activityCannotJoin() {
        // 准备参数
        AppBargainRecordCreateReqVO reqVO = new AppBargainRecordCreateReqVO().setActivityId(10L);
        // mock 方法（活动已关闭）
        when(bargainActivityService.validateBargainActivityCanJoin(eq(10L)))
                .thenThrow(exception(BARGAIN_ACTIVITY_STATUS_CLOSED));

        // 调用，并断言异常
        assertServiceException(() -> bargainRecordService.createBargainRecord(1L, reqVO),
                BARGAIN_ACTIVITY_STATUS_CLOSED);
        // 断言：未查询、未写入
        verifyNoInteractions(bargainRecordMapper);
    }

    @Test
    public void testCreateBargainRecord_inProgressExists() {
        // 准备参数
        Long userId = 1L;
        AppBargainRecordCreateReqVO reqVO = new AppBargainRecordCreateReqVO().setActivityId(10L);
        // mock 方法（已有进行中的砍价）
        when(bargainActivityService.validateBargainActivityCanJoin(eq(10L))).thenReturn(buildActivity());
        when(bargainRecordMapper.selectListByUserIdAndActivityIdAndStatus(eq(userId), eq(10L),
                eq(BargainRecordStatusEnum.IN_PROGRESS.getStatus())))
                .thenReturn(Collections.singletonList(new BargainRecordDO().setId(5L)));

        // 调用，并断言异常
        assertServiceException(() -> bargainRecordService.createBargainRecord(userId, reqVO),
                BARGAIN_RECORD_CREATE_FAIL_EXISTS);
        // 断言：未写入
        verify(bargainRecordMapper, never()).insert(any(BargainRecordDO.class));
    }

    @Test
    public void testCreateBargainRecord_limit() {
        // 准备参数
        Long userId = 1L;
        AppBargainRecordCreateReqVO reqVO = new AppBargainRecordCreateReqVO().setActivityId(10L);
        // mock 方法（已成功次数达到上限 2）
        when(bargainActivityService.validateBargainActivityCanJoin(eq(10L))).thenReturn(buildActivity());
        when(bargainRecordMapper.selectListByUserIdAndActivityIdAndStatus(eq(userId), eq(10L),
                eq(BargainRecordStatusEnum.IN_PROGRESS.getStatus()))).thenReturn(Collections.emptyList());
        when(bargainRecordMapper.selectCountByUserIdAndActivityIdAndStatus(eq(userId), eq(10L),
                eq(BargainRecordStatusEnum.SUCCESS.getStatus()))).thenReturn(2L);

        // 调用，并断言异常
        assertServiceException(() -> bargainRecordService.createBargainRecord(userId, reqVO),
                BARGAIN_RECORD_CREATE_FAIL_LIMIT);
        // 断言：未写入
        verify(bargainRecordMapper, never()).insert(any(BargainRecordDO.class));
    }

    @Test
    public void testUpdateBargainRecordBargainPrice_success() {
        // mock 方法
        when(bargainRecordMapper.updateByIdAndBargainPrice(eq(1L), eq(1000), any(BargainRecordDO.class)))
                .thenReturn(1);

        // 调用
        Boolean result = bargainRecordService.updateBargainRecordBargainPrice(1L, 1000, 100, true);
        // 断言：扣减后的金额，并标记为砍价成功
        assertTrue(result);
        ArgumentCaptor<BargainRecordDO> captor = ArgumentCaptor.forClass(BargainRecordDO.class);
        verify(bargainRecordMapper).updateByIdAndBargainPrice(eq(1L), eq(1000), captor.capture());
        assertEquals(900, captor.getValue().getBargainPrice());
        assertEquals(BargainRecordStatusEnum.SUCCESS.getStatus(), captor.getValue().getStatus());
    }

    @Test
    public void testUpdateBargainRecordBargainPrice_stillInProgress() {
        // mock 方法
        when(bargainRecordMapper.updateByIdAndBargainPrice(eq(1L), eq(1000), any(BargainRecordDO.class)))
                .thenReturn(1);

        // 调用
        Boolean result = bargainRecordService.updateBargainRecordBargainPrice(1L, 1000, 100, false);
        // 断言：只更新金额，不改状态
        assertTrue(result);
        ArgumentCaptor<BargainRecordDO> captor = ArgumentCaptor.forClass(BargainRecordDO.class);
        verify(bargainRecordMapper).updateByIdAndBargainPrice(eq(1L), eq(1000), captor.capture());
        assertEquals(900, captor.getValue().getBargainPrice());
        assertNull(captor.getValue().getStatus());
    }

    @Test
    public void testUpdateBargainRecordBargainPrice_conflict() {
        // mock 方法（金额已被并发修改，影响 0 行）
        when(bargainRecordMapper.updateByIdAndBargainPrice(eq(1L), eq(1000), any(BargainRecordDO.class)))
                .thenReturn(0);

        // 调用
        Boolean result = bargainRecordService.updateBargainRecordBargainPrice(1L, 1000, 100, true);
        // 断言
        assertFalse(result);
    }

    @Test
    public void testValidateJoinBargain_success() {
        // mock 方法
        when(bargainRecordMapper.selectByIdAndUserId(eq(100L), eq(1L))).thenReturn(buildSuccessRecord());
        when(bargainActivityService.validateBargainActivityCanJoin(eq(10L))).thenReturn(buildActivity());

        // 调用
        BargainValidateJoinRespDTO result = bargainRecordService.validateJoinBargain(1L, 100L, 21L);
        // 断言
        assertEquals(10L, result.getActivityId());
        assertEquals("砍价活动", result.getName());
        assertEquals(300, result.getBargainPrice());
    }

    @Test
    public void testValidateJoinBargain_recordNotExists() {
        // mock 方法
        when(bargainRecordMapper.selectByIdAndUserId(eq(100L), eq(1L))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> bargainRecordService.validateJoinBargain(1L, 100L, 21L),
                BARGAIN_RECORD_NOT_EXISTS);
        // 断言
        verifyNoInteractions(bargainActivityService);
    }

    @Test
    public void testValidateJoinBargain_notSuccess() {
        // mock 方法（仍在砍价中）
        when(bargainRecordMapper.selectByIdAndUserId(eq(100L), eq(1L))).thenReturn(buildSuccessRecord()
                .setStatus(BargainRecordStatusEnum.IN_PROGRESS.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> bargainRecordService.validateJoinBargain(1L, 100L, 21L),
                BARGAIN_JOIN_RECORD_NOT_SUCCESS);
        // 断言
        verifyNoInteractions(bargainActivityService);
    }

    @Test
    public void testValidateJoinBargain_alreadyOrder() {
        // mock 方法（已绑定订单）
        when(bargainRecordMapper.selectByIdAndUserId(eq(100L), eq(1L))).thenReturn(buildSuccessRecord()
                .setOrderId(200L));

        // 调用，并断言异常
        assertServiceException(() -> bargainRecordService.validateJoinBargain(1L, 100L, 21L),
                BARGAIN_JOIN_RECORD_ALREADY_ORDER);
        // 断言
        verifyNoInteractions(bargainActivityService);
    }

    @Test
    public void testValidateJoinBargain_activityCannotJoin() {
        // mock 方法（活动已售罄）
        when(bargainRecordMapper.selectByIdAndUserId(eq(100L), eq(1L))).thenReturn(buildSuccessRecord());
        when(bargainActivityService.validateBargainActivityCanJoin(eq(10L)))
                .thenThrow(exception(BARGAIN_ACTIVITY_STOCK_NOT_ENOUGH));

        // 调用，并断言异常
        assertServiceException(() -> bargainRecordService.validateJoinBargain(1L, 100L, 21L),
                BARGAIN_ACTIVITY_STOCK_NOT_ENOUGH);
    }

    @Test
    public void testValidateJoinBargain_skuMismatch() {
        // mock 方法
        when(bargainRecordMapper.selectByIdAndUserId(eq(100L), eq(1L))).thenReturn(buildSuccessRecord());
        when(bargainActivityService.validateBargainActivityCanJoin(eq(10L))).thenReturn(buildActivity());

        // 调用，并断言异常
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> bargainRecordService.validateJoinBargain(1L, 100L, 99L));
        // 断言
        assertEquals("砍价商品不匹配", ex.getMessage());
    }

    @Test
    public void testUpdateBargainRecordOrderId_success() {
        // mock 方法
        when(bargainRecordMapper.updateOrderIdById(eq(100L), eq(200L))).thenReturn(1);

        // 调用
        bargainRecordService.updateBargainRecordOrderId(100L, 200L);
        // 断言
        verify(bargainRecordMapper).updateOrderIdById(eq(100L), eq(200L));
    }

    @Test
    public void testUpdateBargainRecordOrderId_alreadyOrder() {
        // mock 方法（已被其它订单绑定，影响 0 行）
        when(bargainRecordMapper.updateOrderIdById(eq(100L), eq(200L))).thenReturn(0);

        // 调用，并断言异常
        assertServiceException(() -> bargainRecordService.updateBargainRecordOrderId(100L, 200L),
                BARGAIN_JOIN_RECORD_ALREADY_ORDER);
    }

    private static BargainActivityDO buildActivity() {
        return new BargainActivityDO().setId(10L).setName("砍价活动").setSpuId(20L).setSkuId(21L)
                .setBargainFirstPrice(1000).setTotalLimitCount(2);
    }

    private static BargainRecordDO buildSuccessRecord() {
        return new BargainRecordDO().setId(100L).setUserId(1L).setActivityId(10L).setSkuId(21L)
                .setBargainPrice(300).setStatus(BargainRecordStatusEnum.SUCCESS.getStatus());
    }

}
