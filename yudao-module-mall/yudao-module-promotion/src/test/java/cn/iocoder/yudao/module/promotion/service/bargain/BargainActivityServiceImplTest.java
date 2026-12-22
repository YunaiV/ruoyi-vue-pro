package cn.iocoder.yudao.module.promotion.service.bargain;

import cn.hutool.core.collection.ListUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.product.api.sku.ProductSkuApi;
import cn.iocoder.yudao.module.product.api.sku.dto.ProductSkuRespDTO;
import cn.iocoder.yudao.module.promotion.controller.admin.bargain.vo.activity.BargainActivitySaveReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.bargain.BargainActivityDO;
import cn.iocoder.yudao.module.promotion.dal.mysql.bargain.BargainActivityMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.SKU_NOT_EXISTS;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link BargainActivityServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class BargainActivityServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private BargainActivityServiceImpl bargainActivityService;

    @Mock
    private BargainActivityMapper bargainActivityMapper;
    @Mock
    private ProductSkuApi productSkuApi;

    @Test
    public void testCreateBargainActivity_success() {
        // 准备参数
        BargainActivitySaveReqVO reqVO = buildSaveReqVO().setId(99L).setSpuId(1L).setSkuId(11L).setStock(20);
        // mock 方法（开启中的活动是其它 SPU）
        when(bargainActivityMapper.selectListByStatus(eq(CommonStatusEnum.ENABLE.getStatus())))
                .thenReturn(ListUtil.toList(new BargainActivityDO().setId(2L).setSpuId(2L)));
        when(productSkuApi.getSku(eq(11L))).thenReturn(new ProductSkuRespDTO().setId(11L));
        doAnswer(invocation -> {
            BargainActivityDO activity = invocation.getArgument(0);
            assertNull(activity.getId()); // 入参里的编号被忽略
            activity.setId(100L);
            return 1;
        }).when(bargainActivityMapper).insert(any(BargainActivityDO.class));

        // 调用
        Long id = bargainActivityService.createBargainActivity(reqVO);
        // 断言
        assertEquals(100L, id);
        ArgumentCaptor<BargainActivityDO> captor = ArgumentCaptor.forClass(BargainActivityDO.class);
        verify(bargainActivityMapper).insert(captor.capture());
        BargainActivityDO activity = captor.getValue();
        assertEquals(1L, activity.getSpuId());
        assertEquals(11L, activity.getSkuId());
        assertEquals(20, activity.getStock());
        assertEquals(20, activity.getTotalStock());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), activity.getStatus());
    }

    @Test
    public void testCreateBargainActivity_spuConflict() {
        // 准备参数
        BargainActivitySaveReqVO reqVO = buildSaveReqVO().setSpuId(1L).setSkuId(11L);
        // mock 方法（同 SPU 已有开启中的活动）
        when(bargainActivityMapper.selectListByStatus(eq(CommonStatusEnum.ENABLE.getStatus())))
                .thenReturn(ListUtil.toList(new BargainActivityDO().setId(2L).setSpuId(1L)));

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.createBargainActivity(reqVO),
                BARGAIN_ACTIVITY_SPU_CONFLICTS);
        // 断言：未校验 SKU，也未写入
        verifyNoInteractions(productSkuApi);
        verify(bargainActivityMapper, never()).insert(any(BargainActivityDO.class));
    }

    @Test
    public void testCreateBargainActivity_skuNotExists() {
        // 准备参数
        BargainActivitySaveReqVO reqVO = buildSaveReqVO().setSpuId(1L).setSkuId(11L);
        // mock 方法
        when(bargainActivityMapper.selectListByStatus(eq(CommonStatusEnum.ENABLE.getStatus())))
                .thenReturn(ListUtil.toList());
        when(productSkuApi.getSku(eq(11L))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.createBargainActivity(reqVO), SKU_NOT_EXISTS);
        // 断言：未写入
        verify(bargainActivityMapper, never()).insert(any(BargainActivityDO.class));
    }

    @Test
    public void testUpdateBargainActivity_increaseTotalStock() {
        // 准备参数
        BargainActivitySaveReqVO reqVO = buildSaveReqVO().setId(1L).setSpuId(10L).setSkuId(11L).setStock(30);
        // mock 方法（活动开启，原总库存 20；开启列表里只有自己）
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(new BargainActivityDO().setId(1L)
                .setSpuId(10L).setTotalStock(20).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(bargainActivityMapper.selectListByStatus(eq(CommonStatusEnum.ENABLE.getStatus())))
                .thenReturn(ListUtil.toList(new BargainActivityDO().setId(1L).setSpuId(10L)));
        when(productSkuApi.getSku(eq(11L))).thenReturn(new ProductSkuRespDTO().setId(11L));

        // 调用
        bargainActivityService.updateBargainActivity(reqVO);
        // 断言：库存超过原总库存时同步总库存
        ArgumentCaptor<BargainActivityDO> captor = ArgumentCaptor.forClass(BargainActivityDO.class);
        verify(bargainActivityMapper).updateById(captor.capture());
        assertEquals(1L, captor.getValue().getId());
        assertEquals(30, captor.getValue().getStock());
        assertEquals(30, captor.getValue().getTotalStock());
    }

    @Test
    public void testUpdateBargainActivity_keepTotalStock() {
        // 准备参数
        BargainActivitySaveReqVO reqVO = buildSaveReqVO().setId(1L).setSpuId(10L).setSkuId(11L).setStock(5);
        // mock 方法（原总库存 20）
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(new BargainActivityDO().setId(1L)
                .setSpuId(10L).setTotalStock(20).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(bargainActivityMapper.selectListByStatus(eq(CommonStatusEnum.ENABLE.getStatus())))
                .thenReturn(ListUtil.toList());
        when(productSkuApi.getSku(eq(11L))).thenReturn(new ProductSkuRespDTO().setId(11L));

        // 调用
        bargainActivityService.updateBargainActivity(reqVO);
        // 断言：库存未超过原总库存时不改总库存
        ArgumentCaptor<BargainActivityDO> captor = ArgumentCaptor.forClass(BargainActivityDO.class);
        verify(bargainActivityMapper).updateById(captor.capture());
        assertEquals(5, captor.getValue().getStock());
        assertNull(captor.getValue().getTotalStock());
    }

    @Test
    public void testUpdateBargainActivity_idNull() {
        // 准备参数
        BargainActivitySaveReqVO reqVO = buildSaveReqVO().setId(null);

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.updateBargainActivity(reqVO),
                new ErrorCode(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), "活动编号不能为空"));
        // 断言：未查询、未写入
        verifyNoInteractions(bargainActivityMapper, productSkuApi);
    }

    @Test
    public void testUpdateBargainActivity_notExists() {
        // 准备参数
        BargainActivitySaveReqVO reqVO = buildSaveReqVO().setId(1L);
        // mock 方法
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.updateBargainActivity(reqVO),
                BARGAIN_ACTIVITY_NOT_EXISTS);
        // 断言：未写入
        verify(bargainActivityMapper, never()).updateById(any(BargainActivityDO.class));
    }

    @Test
    public void testUpdateBargainActivity_closed() {
        // 准备参数
        BargainActivitySaveReqVO reqVO = buildSaveReqVO().setId(1L);
        // mock 方法（活动已关闭）
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(new BargainActivityDO().setId(1L)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.updateBargainActivity(reqVO),
                BARGAIN_ACTIVITY_STATUS_DISABLE);
        // 断言：未写入
        verify(bargainActivityMapper, never()).updateById(any(BargainActivityDO.class));
        verifyNoInteractions(productSkuApi);
    }

    @Test
    public void testUpdateBargainActivity_spuConflict() {
        // 准备参数
        BargainActivitySaveReqVO reqVO = buildSaveReqVO().setId(1L).setSpuId(10L).setSkuId(11L);
        // mock 方法（另一个开启中的活动占用了同一 SPU）
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(new BargainActivityDO().setId(1L)
                .setSpuId(10L).setTotalStock(20).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(bargainActivityMapper.selectListByStatus(eq(CommonStatusEnum.ENABLE.getStatus())))
                .thenReturn(ListUtil.toList(new BargainActivityDO().setId(1L).setSpuId(10L),
                        new BargainActivityDO().setId(2L).setSpuId(10L)));

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.updateBargainActivity(reqVO),
                BARGAIN_ACTIVITY_SPU_CONFLICTS);
        // 断言：未写入
        verify(bargainActivityMapper, never()).updateById(any(BargainActivityDO.class));
    }

    @Test
    public void testUpdateBargainActivityStock_decrSuccess() {
        // mock 方法
        when(bargainActivityMapper.updateStock(eq(1L), eq(-2))).thenReturn(1);

        // 调用
        bargainActivityService.updateBargainActivityStock(1L, -2);
        // 断言
        verify(bargainActivityMapper).updateStock(eq(1L), eq(-2));
    }

    @Test
    public void testUpdateBargainActivityStock_decrNotEnough() {
        // mock 方法（库存不足，扣减影响 0 行）
        when(bargainActivityMapper.updateStock(eq(1L), eq(-2))).thenReturn(0);

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.updateBargainActivityStock(1L, -2),
                BARGAIN_ACTIVITY_STOCK_NOT_ENOUGH);
    }

    @Test
    public void testUpdateBargainActivityStock_incr() {
        // 调用
        bargainActivityService.updateBargainActivityStock(1L, 3);
        // 断言：归还库存不校验影响行数
        verify(bargainActivityMapper).updateStock(eq(1L), eq(3));
    }

    @Test
    public void testUpdateBargainActivityStock_zero() {
        // 调用
        bargainActivityService.updateBargainActivityStock(1L, 0);
        // 断言
        verifyNoInteractions(bargainActivityMapper);
    }

    @Test
    public void testCloseBargainActivity_success() {
        // mock 方法
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(new BargainActivityDO().setId(1L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));

        // 调用
        bargainActivityService.closeBargainActivity(1L);
        // 断言
        ArgumentCaptor<BargainActivityDO> captor = ArgumentCaptor.forClass(BargainActivityDO.class);
        verify(bargainActivityMapper).updateById(captor.capture());
        assertEquals(1L, captor.getValue().getId());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), captor.getValue().getStatus());
    }

    @Test
    public void testCloseBargainActivity_alreadyClosed() {
        // mock 方法
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(new BargainActivityDO().setId(1L)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.closeBargainActivity(1L),
                BARGAIN_ACTIVITY_STATUS_DISABLE);
        // 断言：未写入
        verify(bargainActivityMapper, never()).updateById(any(BargainActivityDO.class));
    }

    @Test
    public void testCloseBargainActivity_notExists() {
        // mock 方法
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.closeBargainActivity(1L),
                BARGAIN_ACTIVITY_NOT_EXISTS);
        // 断言：未写入
        verify(bargainActivityMapper, never()).updateById(any(BargainActivityDO.class));
    }

    @Test
    public void testDeleteBargainActivity_success() {
        // mock 方法（活动已关闭）
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(new BargainActivityDO().setId(1L)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用
        bargainActivityService.deleteBargainActivity(1L);
        // 断言
        verify(bargainActivityMapper).deleteById(eq(1L));
    }

    @Test
    public void testDeleteBargainActivity_enabled() {
        // mock 方法（活动开启中）
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(new BargainActivityDO().setId(1L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.deleteBargainActivity(1L),
                BARGAIN_ACTIVITY_DELETE_FAIL_STATUS_NOT_CLOSED_OR_END);
        // 断言：未删除
        verify(bargainActivityMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testValidateBargainActivityCanJoin_success() {
        // mock 方法
        BargainActivityDO activity = buildJoinableActivity();
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(activity);

        // 调用
        BargainActivityDO result = bargainActivityService.validateBargainActivityCanJoin(1L);
        // 断言
        assertSame(activity, result);
    }

    @Test
    public void testValidateBargainActivityCanJoin_notExists() {
        // mock 方法
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.validateBargainActivityCanJoin(1L),
                BARGAIN_ACTIVITY_NOT_EXISTS);
    }

    @Test
    public void testValidateBargainActivityCanJoin_closed() {
        // mock 方法
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(buildJoinableActivity()
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.validateBargainActivityCanJoin(1L),
                BARGAIN_ACTIVITY_STATUS_CLOSED);
    }

    @Test
    public void testValidateBargainActivityCanJoin_soldOut() {
        // mock 方法（库存为 0）
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(buildJoinableActivity().setStock(0));

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.validateBargainActivityCanJoin(1L),
                BARGAIN_ACTIVITY_STOCK_NOT_ENOUGH);
    }

    @Test
    public void testValidateBargainActivityCanJoin_ended() {
        // mock 方法（活动已结束）
        LocalDateTime now = LocalDateTime.now();
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(buildJoinableActivity()
                .setStartTime(now.minusDays(2)).setEndTime(now.minusDays(1)));

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.validateBargainActivityCanJoin(1L),
                BARGAIN_ACTIVITY_TIME_END);
    }

    @Test
    public void testValidateBargainActivityCanJoin_notStarted() {
        // mock 方法（活动未开始）
        LocalDateTime now = LocalDateTime.now();
        when(bargainActivityMapper.selectById(eq(1L))).thenReturn(buildJoinableActivity()
                .setStartTime(now.plusDays(1)).setEndTime(now.plusDays(2)));

        // 调用，并断言异常
        assertServiceException(() -> bargainActivityService.validateBargainActivityCanJoin(1L),
                BARGAIN_ACTIVITY_TIME_END);
    }

    private static BargainActivitySaveReqVO buildSaveReqVO() {
        BargainActivitySaveReqVO reqVO = new BargainActivitySaveReqVO();
        reqVO.setName("砍价活动").setSpuId(10L).setSkuId(11L).setBargainFirstPrice(1000).setBargainMinPrice(100)
                .setStock(10).setTotalLimitCount(1).setHelpMaxCount(5).setBargainCount(2)
                .setRandomMinPrice(10).setRandomMaxPrice(100)
                .setStartTime(LocalDateTime.now().minusDays(1)).setEndTime(LocalDateTime.now().plusDays(1));
        return reqVO;
    }

    private static BargainActivityDO buildJoinableActivity() {
        LocalDateTime now = LocalDateTime.now();
        return new BargainActivityDO().setId(1L).setStatus(CommonStatusEnum.ENABLE.getStatus()).setStock(5)
                .setStartTime(now.minusDays(1)).setEndTime(now.plusDays(1));
    }

}
