package cn.iocoder.yudao.module.promotion.service.point;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.product.api.sku.ProductSkuApi;
import cn.iocoder.yudao.module.product.api.sku.dto.ProductSkuRespDTO;
import cn.iocoder.yudao.module.product.api.spu.ProductSpuApi;
import cn.iocoder.yudao.module.product.api.spu.dto.ProductSpuRespDTO;
import cn.iocoder.yudao.module.promotion.api.point.dto.PointValidateJoinRespDTO;
import cn.iocoder.yudao.module.promotion.controller.admin.point.vo.activity.PointActivitySaveReqVO;
import cn.iocoder.yudao.module.promotion.controller.admin.point.vo.product.PointProductSaveReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.point.PointActivityDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.point.PointProductDO;
import cn.iocoder.yudao.module.promotion.dal.mysql.point.PointActivityMapper;
import cn.iocoder.yudao.module.promotion.dal.mysql.point.PointProductMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.SKU_NOT_EXISTS;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.SPU_NOT_EXISTS;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.*;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link PointActivityServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class PointActivityServiceImplTest extends BaseMockitoUnitTest {

    /**
     * 积分商城活动编号
     */
    private static final Long ACTIVITY_ID = 100L;
    /**
     * 商品 SPU 编号
     */
    private static final Long SPU_ID = 200L;

    @InjectMocks
    private PointActivityServiceImpl pointActivityService;

    @Mock
    private PointActivityMapper pointActivityMapper;
    @Mock
    private PointProductMapper pointProductMapper;
    @Mock
    private ProductSpuApi productSpuApi;
    @Mock
    private ProductSkuApi productSkuApi;

    @Test
    @SuppressWarnings("unchecked")
    public void testCreatePointActivity_success() {
        // 准备参数
        PointActivitySaveReqVO reqVO = new PointActivitySaveReqVO().setSpuId(SPU_ID).setSort(1).setRemark("积分兑换")
                .setProducts(Arrays.asList(buildProductReqVO(11L, 3), buildProductReqVO(12L, 5)));
        // mock 方法（SPU 与 SKU 存在）
        mockSpuAndSkus(11L, 12L);
        // mock 方法（插入活动时回填编号）
        when(pointActivityMapper.insert(any(PointActivityDO.class))).thenAnswer(invocation -> {
            invocation.<PointActivityDO>getArgument(0).setId(ACTIVITY_ID);
            return 1;
        });

        // 调用
        Long id = pointActivityService.createPointActivity(reqVO);
        // 断言：活动默认开启，库存与总库存为各 SKU 库存之和
        assertEquals(ACTIVITY_ID, id);
        ArgumentCaptor<PointActivityDO> activityCaptor = ArgumentCaptor.forClass(PointActivityDO.class);
        verify(pointActivityMapper).insert(activityCaptor.capture());
        PointActivityDO activity = activityCaptor.getValue();
        assertEquals(SPU_ID, activity.getSpuId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), activity.getStatus());
        assertEquals(8, activity.getStock());
        assertEquals(8, activity.getTotalStock());
        // 断言：活动商品挂到新活动下
        ArgumentCaptor<Collection<PointProductDO>> productsCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(pointProductMapper).insertBatch(productsCaptor.capture());
        List<PointProductDO> products = new ArrayList<>(productsCaptor.getValue());
        assertEquals(2, products.size());
        products.forEach(product -> {
            assertEquals(ACTIVITY_ID, product.getActivityId());
            assertEquals(SPU_ID, product.getSpuId());
            assertEquals(CommonStatusEnum.ENABLE.getStatus(), product.getActivityStatus());
        });
    }

    @Test
    public void testCreatePointActivity_spuNotExists() {
        // 准备参数
        PointActivitySaveReqVO reqVO = new PointActivitySaveReqVO().setSpuId(SPU_ID)
                .setProducts(singletonList(buildProductReqVO(11L, 3)));
        // mock 方法（SPU 不存在）
        when(productSpuApi.getSpu(eq(SPU_ID))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.createPointActivity(reqVO), SPU_NOT_EXISTS);
        // 断言：不再查询 SKU，也不落库
        verify(productSkuApi, never()).getSkuListBySpuId(any());
        verify(pointActivityMapper, never()).insert(any(PointActivityDO.class));
    }

    @Test
    public void testCreatePointActivity_skuNotExists() {
        // 准备参数：SKU 99 不属于该 SPU
        PointActivitySaveReqVO reqVO = new PointActivitySaveReqVO().setSpuId(SPU_ID)
                .setProducts(Arrays.asList(buildProductReqVO(11L, 3), buildProductReqVO(99L, 5)));
        // mock 方法（SPU 下只有 SKU 11）
        mockSpuAndSkus(11L);

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.createPointActivity(reqVO), SKU_NOT_EXISTS);
        // 断言：活动与活动商品都未落库
        verify(pointActivityMapper, never()).insert(any(PointActivityDO.class));
        verify(pointProductMapper, never()).insertBatch(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testCreatePointActivity_spuConflicts() {
        // 准备参数
        PointActivitySaveReqVO reqVO = new PointActivitySaveReqVO().setSpuId(SPU_ID)
                .setProducts(singletonList(buildProductReqVO(11L, 3)));
        // mock 方法（SPU 与 SKU 存在）
        mockSpuAndSkus(11L);
        // mock 方法（同一 SPU 已参加另一个开启中的活动）
        when(pointActivityMapper.selectList(any(SFunction.class), eq(CommonStatusEnum.ENABLE.getStatus())))
                .thenReturn(new ArrayList<>(singletonList(new PointActivityDO().setId(300L))));
        when(pointProductMapper.selectListByActivityIds(eq(singletonList(300L))))
                .thenReturn(singletonList(new PointProductDO().setActivityId(300L).setSpuId(SPU_ID)));

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.createPointActivity(reqVO), POINT_ACTIVITY_SPU_CONFLICTS);
        // 断言：未落库
        verify(pointActivityMapper, never()).insert(any(PointActivityDO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testUpdatePointActivity_success() {
        // 准备参数：保留 SKU 11、新增 SKU 13、移除 SKU 12
        PointActivitySaveReqVO reqVO = new PointActivitySaveReqVO().setId(ACTIVITY_ID).setSpuId(SPU_ID)
                .setProducts(Arrays.asList(buildProductReqVO(11L, 4), buildProductReqVO(13L, 3)));
        // mock 方法（开启中的活动，原总库存 5）
        when(pointActivityMapper.selectById(eq(ACTIVITY_ID))).thenReturn(new PointActivityDO().setId(ACTIVITY_ID)
                .setSpuId(SPU_ID).setStatus(CommonStatusEnum.ENABLE.getStatus()).setStock(5).setTotalStock(5));
        mockSpuAndSkus(11L, 12L, 13L);
        // mock 方法（开启中的活动只有自己：未排除自己时，同 SPU 会判为冲突）
        when(pointActivityMapper.selectList(any(SFunction.class), eq(CommonStatusEnum.ENABLE.getStatus())))
                .thenReturn(new ArrayList<>(singletonList(new PointActivityDO().setId(ACTIVITY_ID))));
        when(pointProductMapper.selectListByActivityIds(any())).thenAnswer(invocation ->
                invocation.<Collection<Long>>getArgument(0).contains(ACTIVITY_ID)
                        ? singletonList(new PointProductDO().setActivityId(ACTIVITY_ID).setSpuId(SPU_ID))
                        : emptyList());
        // mock 方法（原活动商品：SKU 11、12）
        when(pointProductMapper.selectListByActivityId(eq(ACTIVITY_ID))).thenReturn(Arrays.asList(
                new PointProductDO().setId(1001L).setActivityId(ACTIVITY_ID).setSkuId(11L),
                new PointProductDO().setId(1002L).setActivityId(ACTIVITY_ID).setSkuId(12L)));

        // 调用
        pointActivityService.updatePointActivity(reqVO);
        // 断言：新库存 7 大于原总库存 5，总库存随之上调
        ArgumentCaptor<PointActivityDO> activityCaptor = ArgumentCaptor.forClass(PointActivityDO.class);
        verify(pointActivityMapper).updateById(activityCaptor.capture());
        assertEquals(7, activityCaptor.getValue().getStock());
        assertEquals(7, activityCaptor.getValue().getTotalStock());
        // 断言：SKU 13 新增，并继承原活动的开启状态
        ArgumentCaptor<Collection<PointProductDO>> insertCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(pointProductMapper).insertBatch(insertCaptor.capture());
        List<PointProductDO> insertList = new ArrayList<>(insertCaptor.getValue());
        assertEquals(1, insertList.size());
        assertEquals(13L, insertList.get(0).getSkuId());
        assertNull(insertList.get(0).getId());
        assertEquals(ACTIVITY_ID, insertList.get(0).getActivityId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), insertList.get(0).getActivityStatus());
        // 断言：SKU 11 按原编号更新
        ArgumentCaptor<Collection<PointProductDO>> updateCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(pointProductMapper).updateBatch(updateCaptor.capture());
        List<PointProductDO> updateList = new ArrayList<>(updateCaptor.getValue());
        assertEquals(1, updateList.size());
        assertEquals(1001L, updateList.get(0).getId());
        assertEquals(4, updateList.get(0).getStock());
        // 断言：SKU 12 删除
        verify(pointProductMapper).deleteByIds(eq(singletonList(1002L)));
    }

    @Test
    public void testUpdatePointActivity_keepTotalStock() {
        // 准备参数：新库存 3 小于原总库存 10
        PointActivitySaveReqVO reqVO = new PointActivitySaveReqVO().setId(ACTIVITY_ID).setSpuId(SPU_ID)
                .setProducts(singletonList(buildProductReqVO(11L, 3)));
        // mock 方法
        when(pointActivityMapper.selectById(eq(ACTIVITY_ID))).thenReturn(new PointActivityDO().setId(ACTIVITY_ID)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setStock(10).setTotalStock(10));
        mockSpuAndSkus(11L);

        // 调用
        pointActivityService.updatePointActivity(reqVO);
        // 断言：只更新剩余库存，不改总库存
        ArgumentCaptor<PointActivityDO> activityCaptor = ArgumentCaptor.forClass(PointActivityDO.class);
        verify(pointActivityMapper).updateById(activityCaptor.capture());
        assertEquals(3, activityCaptor.getValue().getStock());
        assertNull(activityCaptor.getValue().getTotalStock());
    }

    @Test
    public void testUpdatePointActivity_closed() {
        // 准备参数
        PointActivitySaveReqVO reqVO = new PointActivitySaveReqVO().setId(ACTIVITY_ID).setSpuId(SPU_ID)
                .setProducts(singletonList(buildProductReqVO(11L, 3)));
        // mock 方法（活动已关闭）
        when(pointActivityMapper.selectById(eq(ACTIVITY_ID))).thenReturn(new PointActivityDO().setId(ACTIVITY_ID)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.updatePointActivity(reqVO),
                POINT_ACTIVITY_UPDATE_FAIL_STATUS_CLOSED);
        // 断言：不校验商品，也不更新
        verify(productSpuApi, never()).getSpu(any());
        verify(pointActivityMapper, never()).updateById(any(PointActivityDO.class));
    }

    @Test
    public void testUpdatePointActivity_notExists() {
        // 准备参数
        PointActivitySaveReqVO reqVO = new PointActivitySaveReqVO().setId(ACTIVITY_ID).setSpuId(SPU_ID)
                .setProducts(singletonList(buildProductReqVO(11L, 3)));

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.updatePointActivity(reqVO), POINT_ACTIVITY_NOT_EXISTS);
        // 断言：未更新
        verify(pointActivityMapper, never()).updateById(any(PointActivityDO.class));
    }

    @Test
    public void testClosePointActivity_success() {
        // mock 方法（开启中的活动）
        when(pointActivityMapper.selectById(eq(ACTIVITY_ID))).thenReturn(new PointActivityDO().setId(ACTIVITY_ID)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));

        // 调用
        pointActivityService.closePointActivity(ACTIVITY_ID);
        // 断言：活动与活动商品的状态都改为关闭
        ArgumentCaptor<PointActivityDO> activityCaptor = ArgumentCaptor.forClass(PointActivityDO.class);
        verify(pointActivityMapper).updateById(activityCaptor.capture());
        assertEquals(ACTIVITY_ID, activityCaptor.getValue().getId());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), activityCaptor.getValue().getStatus());
        ArgumentCaptor<PointProductDO> productCaptor = ArgumentCaptor.forClass(PointProductDO.class);
        verify(pointProductMapper).updateListByActivityId(productCaptor.capture());
        assertEquals(ACTIVITY_ID, productCaptor.getValue().getActivityId());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), productCaptor.getValue().getActivityStatus());
    }

    @Test
    public void testClosePointActivity_closed() {
        // mock 方法（活动已关闭）
        when(pointActivityMapper.selectById(eq(ACTIVITY_ID))).thenReturn(new PointActivityDO().setId(ACTIVITY_ID)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.closePointActivity(ACTIVITY_ID),
                POINT_ACTIVITY_CLOSE_FAIL_STATUS_CLOSED);
        // 断言：不重复更新
        verify(pointActivityMapper, never()).updateById(any(PointActivityDO.class));
        verify(pointProductMapper, never()).updateListByActivityId(any());
    }

    @Test
    public void testClosePointActivity_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.closePointActivity(ACTIVITY_ID), POINT_ACTIVITY_NOT_EXISTS);
        // 断言：未更新
        verify(pointActivityMapper, never()).updateById(any(PointActivityDO.class));
    }

    @Test
    public void testDeletePointActivity_success() {
        // mock 方法（已关闭的活动，带两个活动商品）
        when(pointActivityMapper.selectById(eq(ACTIVITY_ID))).thenReturn(new PointActivityDO().setId(ACTIVITY_ID)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        when(pointProductMapper.selectListByActivityId(eq(ACTIVITY_ID))).thenReturn(Arrays.asList(
                new PointProductDO().setId(1001L), new PointProductDO().setId(1002L)));

        // 调用
        pointActivityService.deletePointActivity(ACTIVITY_ID);
        // 断言
        verify(pointActivityMapper).deleteById(eq(ACTIVITY_ID));
        verify(pointProductMapper).deleteByIds(eq(new HashSet<>(Arrays.asList(1001L, 1002L))));
    }

    @Test
    public void testDeletePointActivity_enabled() {
        // mock 方法（活动开启中）
        when(pointActivityMapper.selectById(eq(ACTIVITY_ID))).thenReturn(new PointActivityDO().setId(ACTIVITY_ID)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.deletePointActivity(ACTIVITY_ID),
                POINT_ACTIVITY_DELETE_FAIL_STATUS_NOT_CLOSED_OR_END);
        // 断言：未删除
        verify(pointActivityMapper, never()).deleteById(anyLong());
        verify(pointProductMapper, never()).deleteByIds(any());
    }

    @Test
    public void testValidateJoinPointActivity_success() {
        // mock 方法
        mockEnabledActivity(10);
        when(pointProductMapper.selectByActivityIdAndSkuId(eq(ACTIVITY_ID), eq(11L))).thenReturn(new PointProductDO()
                .setId(1001L).setSkuId(11L).setCount(3).setPoint(100).setPrice(500).setStock(3));

        // 调用：兑换数量正好等于限购与库存
        PointValidateJoinRespDTO result = pointActivityService.validateJoinPointActivity(ACTIVITY_ID, 11L, 3);
        // 断言
        assertEquals(3, result.getCount());
        assertEquals(100, result.getPoint());
        assertEquals(500, result.getPrice());
    }

    @Test
    public void testValidateJoinPointActivity_closed() {
        // mock 方法（活动已关闭）
        when(pointActivityMapper.selectById(eq(ACTIVITY_ID))).thenReturn(new PointActivityDO().setId(ACTIVITY_ID)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.validateJoinPointActivity(ACTIVITY_ID, 11L, 1),
                POINT_ACTIVITY_JOIN_ACTIVITY_STATUS_CLOSED);
        // 断言：不再查询活动商品
        verify(pointProductMapper, never()).selectByActivityIdAndSkuId(any(), any());
    }

    @Test
    public void testValidateJoinPointActivity_productNotExists() {
        // mock 方法（SKU 不在活动中）
        mockEnabledActivity(10);
        when(pointProductMapper.selectByActivityIdAndSkuId(eq(ACTIVITY_ID), eq(11L))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.validateJoinPointActivity(ACTIVITY_ID, 11L, 1),
                POINT_ACTIVITY_JOIN_ACTIVITY_PRODUCT_NOT_EXISTS);
    }

    @Test
    public void testValidateJoinPointActivity_singleLimitExceed() {
        // mock 方法（单次限兑 2 件，库存充足）
        mockEnabledActivity(10);
        when(pointProductMapper.selectByActivityIdAndSkuId(eq(ACTIVITY_ID), eq(11L))).thenReturn(new PointProductDO()
                .setId(1001L).setCount(2).setStock(10));

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.validateJoinPointActivity(ACTIVITY_ID, 11L, 3),
                POINT_ACTIVITY_JOIN_ACTIVITY_SINGLE_LIMIT_COUNT_EXCEED);
    }

    @Test
    public void testValidateJoinPointActivity_stockNotEnough() {
        // mock 方法（限兑 5 件，但只剩 2 件）
        mockEnabledActivity(10);
        when(pointProductMapper.selectByActivityIdAndSkuId(eq(ACTIVITY_ID), eq(11L))).thenReturn(new PointProductDO()
                .setId(1001L).setCount(5).setStock(2));

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.validateJoinPointActivity(ACTIVITY_ID, 11L, 3),
                POINT_ACTIVITY_UPDATE_STOCK_FAIL);
    }

    @Test
    public void testUpdatePointStockDecr_success() {
        // mock 方法
        mockEnabledActivity(10);
        when(pointProductMapper.selectByActivityIdAndSkuId(eq(ACTIVITY_ID), eq(11L))).thenReturn(new PointProductDO()
                .setId(1001L).setStock(5));
        when(pointProductMapper.updateStockDecr(eq(1001L), eq(5))).thenReturn(1);
        when(pointActivityMapper.updateStockDecr(eq(ACTIVITY_ID), eq(5))).thenReturn(1);

        // 调用：扣减数量正好等于商品库存
        pointActivityService.updatePointStockDecr(ACTIVITY_ID, 11L, 5);
        // 断言
        verify(pointProductMapper).updateStockDecr(eq(1001L), eq(5));
        verify(pointActivityMapper).updateStockDecr(eq(ACTIVITY_ID), eq(5));
    }

    @Test
    public void testUpdatePointStockDecr_activityStockNotEnough() {
        // mock 方法（活动只剩 2 件）
        mockEnabledActivity(2);

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.updatePointStockDecr(ACTIVITY_ID, 11L, 3),
                POINT_ACTIVITY_UPDATE_STOCK_FAIL);
        // 断言：不再查询活动商品，也不扣减
        verify(pointProductMapper, never()).selectByActivityIdAndSkuId(any(), any());
        verify(pointProductMapper, never()).updateStockDecr(anyLong(), anyInt());
    }

    @Test
    public void testUpdatePointStockDecr_productNotExists() {
        // mock 方法（SKU 不在活动中）
        mockEnabledActivity(10);
        when(pointProductMapper.selectByActivityIdAndSkuId(eq(ACTIVITY_ID), eq(11L))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.updatePointStockDecr(ACTIVITY_ID, 11L, 1),
                POINT_ACTIVITY_UPDATE_STOCK_FAIL);
        // 断言：未扣减
        verify(pointProductMapper, never()).updateStockDecr(anyLong(), anyInt());
        verify(pointActivityMapper, never()).updateStockDecr(anyLong(), anyInt());
    }

    @Test
    public void testUpdatePointStockDecr_productStockNotEnough() {
        // mock 方法（活动库存充足，但该 SKU 只剩 2 件）
        mockEnabledActivity(10);
        when(pointProductMapper.selectByActivityIdAndSkuId(eq(ACTIVITY_ID), eq(11L))).thenReturn(new PointProductDO()
                .setId(1001L).setStock(2));

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.updatePointStockDecr(ACTIVITY_ID, 11L, 3),
                POINT_ACTIVITY_UPDATE_STOCK_FAIL);
        // 断言：未扣减
        verify(pointProductMapper, never()).updateStockDecr(anyLong(), anyInt());
        verify(pointActivityMapper, never()).updateStockDecr(anyLong(), anyInt());
    }

    @Test
    public void testUpdatePointStockDecr_productDecrFail() {
        // mock 方法（读到的库存充足，但条件扣减时已被并发扣光）
        mockEnabledActivity(10);
        when(pointProductMapper.selectByActivityIdAndSkuId(eq(ACTIVITY_ID), eq(11L))).thenReturn(new PointProductDO()
                .setId(1001L).setStock(5));
        when(pointProductMapper.updateStockDecr(eq(1001L), eq(3))).thenReturn(0);

        // 调用，并断言异常
        assertServiceException(() -> pointActivityService.updatePointStockDecr(ACTIVITY_ID, 11L, 3),
                POINT_ACTIVITY_UPDATE_STOCK_FAIL);
        // 断言：不再扣减活动库存
        verify(pointActivityMapper, never()).updateStockDecr(anyLong(), anyInt());
    }

    @Test
    public void testUpdatePointStockDecr_activityDecrFail() {
        // mock 方法（商品扣减成功，活动条件扣减失败）
        mockEnabledActivity(10);
        when(pointProductMapper.selectByActivityIdAndSkuId(eq(ACTIVITY_ID), eq(11L))).thenReturn(new PointProductDO()
                .setId(1001L).setStock(5));
        when(pointProductMapper.updateStockDecr(eq(1001L), eq(3))).thenReturn(1);
        when(pointActivityMapper.updateStockDecr(eq(ACTIVITY_ID), eq(3))).thenReturn(0);

        // 调用，并断言异常：由事务回滚已扣减的商品库存
        assertServiceException(() -> pointActivityService.updatePointStockDecr(ACTIVITY_ID, 11L, 3),
                POINT_ACTIVITY_UPDATE_STOCK_FAIL);
        // 断言：两步扣减都已尝试
        verify(pointProductMapper).updateStockDecr(eq(1001L), eq(3));
        verify(pointActivityMapper).updateStockDecr(eq(ACTIVITY_ID), eq(3));
    }

    /**
     * 构建积分商品请求
     *
     * @param skuId SKU 编号
     * @param stock 可兑换库存
     * @return 积分商品请求
     */
    private static PointProductSaveReqVO buildProductReqVO(Long skuId, Integer stock) {
        return new PointProductSaveReqVO().setSkuId(skuId).setCount(1).setPoint(100).setPrice(0).setStock(stock);
    }

    /**
     * 打桩 SPU 存在，且其下有指定的 SKU
     *
     * @param skuIds SPU 下的 SKU 编号
     */
    private void mockSpuAndSkus(Long... skuIds) {
        when(productSpuApi.getSpu(eq(SPU_ID))).thenReturn(new ProductSpuRespDTO().setId(SPU_ID));
        List<ProductSkuRespDTO> skus = new ArrayList<>();
        for (Long skuId : skuIds) {
            skus.add(new ProductSkuRespDTO().setId(skuId).setSpuId(SPU_ID));
        }
        when(productSkuApi.getSkuListBySpuId(eq(singletonList(SPU_ID)))).thenReturn(skus);
    }

    /**
     * 打桩开启中的活动
     *
     * @param stock 活动剩余库存
     */
    private void mockEnabledActivity(Integer stock) {
        when(pointActivityMapper.selectById(eq(ACTIVITY_ID))).thenReturn(new PointActivityDO().setId(ACTIVITY_ID)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setStock(stock));
    }

}
