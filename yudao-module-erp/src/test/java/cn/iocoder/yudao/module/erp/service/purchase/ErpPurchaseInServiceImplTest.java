package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockRecordService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockRecordCreateReqBO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link ErpPurchaseInServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpPurchaseInServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpPurchaseInServiceImpl purchaseInService;

    @Mock
    private ErpPurchaseInMapper purchaseInMapper;
    @Mock
    private ErpPurchaseInItemMapper purchaseInItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpProductService productService;
    @Mock
    private ErpPurchaseOrderService purchaseOrderService;
    @Mock
    private ErpAccountService accountService;
    @Mock
    private ErpWarehouseService warehouseService;
    @Mock
    private ErpStockRecordService stockRecordService;

    @Captor
    private ArgumentCaptor<List<ErpPurchaseInItemDO>> itemsCaptor;
    @Captor
    private ArgumentCaptor<List<Long>> idsCaptor;

    @Test
    public void testValidatePurchaseInItems_warehouseNotEnable() {
        // 准备参数
        List<ErpPurchaseInSaveReqVO.Item> items = Collections.singletonList(
                new ErpPurchaseInSaveReqVO.Item().setProductId(1000L).setWarehouseId(2L));
        // mock 方法（仓库已停用）
        when(warehouseService.validateWarehouseList(Collections.singleton(2L)))
                .thenThrow(exception(WAREHOUSE_NOT_ENABLE, "原料仓"));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.validatePurchaseInItems(items),
                WAREHOUSE_NOT_ENABLE, "原料仓");
    }

    @Test
    public void testCreatePurchaseIn_success() {
        // 准备参数
        ErpPurchaseInSaveReqVO reqVO = new ErpPurchaseInSaveReqVO().setOrderId(10L).setAccountId(20L)
                .setDiscountPercent(new BigDecimal("10")).setOtherPrice(new BigDecimal("5"))
                .setItems(Collections.singletonList(new ErpPurchaseInSaveReqVO.Item().setOrderItemId(101L)
                        .setWarehouseId(2L).setProductId(1000L).setProductUnitId(99L)
                        .setProductPrice(new BigDecimal("10.00")).setCount(new BigDecimal("3"))
                        .setTaxPercent(new BigDecimal("13"))));
        // mock 方法（采购订单、产品、单号）
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenReturn(
                new ErpPurchaseOrderDO().setId(10L).setNo("CGDD001").setSupplierId(60L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_IN_NO_PREFIX)).thenReturn("CGRK001");
        // mock 方法（采购订单项）
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(10L)).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L).setCount(new BigDecimal("3"))));
        // mock 方法（插入时分配编号）
        doAnswer(invocation -> {
            invocation.<ErpPurchaseInDO>getArgument(0).setId(1L);
            return 1;
        }).when(purchaseInMapper).insert(any(ErpPurchaseInDO.class));

        // 调用
        Long id = purchaseInService.createPurchaseIn(reqVO);
        // 断言：校验结算账户
        assertEquals(1L, id);
        verify(accountService).validateAccount(20L);
        // 断言：校验入库项与订单项匹配
        verify(purchaseOrderService).validatePurchaseOrderItemList(10L, Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L)));
        // 断言：入库单的单号、状态、来源订单与金额（30.00 + 3.90 税额 - 3.39 优惠 + 5 其它费用）
        ArgumentCaptor<ErpPurchaseInDO> purchaseInCaptor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).insert(purchaseInCaptor.capture());
        ErpPurchaseInDO purchaseIn = purchaseInCaptor.getValue();
        assertEquals("CGRK001", purchaseIn.getNo());
        assertEquals(ErpAuditStatus.PROCESS.getStatus(), purchaseIn.getStatus());
        assertEquals("CGDD001", purchaseIn.getOrderNo());
        assertEquals(60L, purchaseIn.getSupplierId());
        assertEquals(new BigDecimal("3"), purchaseIn.getTotalCount());
        assertEquals(new BigDecimal("30.00"), purchaseIn.getTotalProductPrice());
        assertEquals(new BigDecimal("3.90"), purchaseIn.getTotalTaxPrice());
        assertEquals(new BigDecimal("3.39"), purchaseIn.getDiscountPrice());
        assertEquals(new BigDecimal("35.51"), purchaseIn.getTotalPrice());
        // 断言：入库项的单位取自产品，金额、税额由后端计算
        verify(purchaseInItemMapper).insertBatch(itemsCaptor.capture());
        ErpPurchaseInItemDO item = itemsCaptor.getValue().get(0);
        assertEquals(1L, item.getInId());
        assertEquals(7L, item.getProductUnitId());
        assertEquals(new BigDecimal("30.00"), item.getTotalPrice());
        assertEquals(new BigDecimal("3.90"), item.getTaxPrice());
    }

    @Test
    public void testCreatePurchaseIn_otherPriceNull() {
        // 准备参数：不传优惠率、其它费用
        ErpPurchaseInSaveReqVO reqVO = new ErpPurchaseInSaveReqVO().setOrderId(10L).setAccountId(20L)
                .setItems(Collections.singletonList(new ErpPurchaseInSaveReqVO.Item().setOrderItemId(101L)
                        .setWarehouseId(2L).setProductId(1000L).setProductPrice(new BigDecimal("10.00"))
                        .setCount(new BigDecimal("3")).setTaxPercent(new BigDecimal("13"))));
        // mock 方法（采购订单、产品、单号）
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenReturn(new ErpPurchaseOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_IN_NO_PREFIX)).thenReturn("CGRK001");
        // mock 方法（采购订单项）
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(10L)).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L).setCount(new BigDecimal("3"))));

        // 调用
        purchaseInService.createPurchaseIn(reqVO);
        // 断言：优惠率、其它费用按 0 落库，总金额 = 30.00 + 3.90 税额
        ArgumentCaptor<ErpPurchaseInDO> purchaseInCaptor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).insert(purchaseInCaptor.capture());
        ErpPurchaseInDO purchaseIn = purchaseInCaptor.getValue();
        assertEquals(BigDecimal.ZERO, purchaseIn.getDiscountPercent());
        assertEquals(BigDecimal.ZERO, purchaseIn.getOtherPrice());
        assertEquals(new BigDecimal("0.00"), purchaseIn.getDiscountPrice());
        assertEquals(new BigDecimal("33.90"), purchaseIn.getTotalPrice());
    }

    @Test
    public void testCreatePurchaseIn_negativeOtherPrice() {
        // 准备参数：其它费用为负数
        ErpPurchaseInSaveReqVO reqVO = new ErpPurchaseInSaveReqVO().setOrderId(10L).setAccountId(20L)
                .setDiscountPercent(new BigDecimal("10")).setOtherPrice(new BigDecimal("-5"))
                .setItems(Collections.singletonList(new ErpPurchaseInSaveReqVO.Item().setOrderItemId(101L)
                        .setWarehouseId(2L).setProductId(1000L).setProductPrice(new BigDecimal("10.00"))
                        .setCount(new BigDecimal("3")).setTaxPercent(new BigDecimal("13"))));
        // mock 方法（采购订单、产品、单号）
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenReturn(new ErpPurchaseOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_IN_NO_PREFIX)).thenReturn("CGRK001");
        // mock 方法（采购订单项）
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(10L)).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L).setCount(new BigDecimal("3"))));

        // 调用
        purchaseInService.createPurchaseIn(reqVO);
        // 断言：其它费用保持负数，总金额 = 30.00 + 3.90 税额 - 3.39 优惠 - 5
        ArgumentCaptor<ErpPurchaseInDO> purchaseInCaptor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).insert(purchaseInCaptor.capture());
        ErpPurchaseInDO purchaseIn = purchaseInCaptor.getValue();
        assertEquals(new BigDecimal("-5"), purchaseIn.getOtherPrice());
        assertEquals(new BigDecimal("25.51"), purchaseIn.getTotalPrice());
    }

    @Test
    public void testCreatePurchaseIn_exceedOrderItemCount() {
        // 准备参数
        ErpPurchaseInSaveReqVO reqVO = new ErpPurchaseInSaveReqVO().setOrderId(10L).setAccountId(20L)
                .setOtherPrice(BigDecimal.ZERO)
                .setItems(Collections.singletonList(new ErpPurchaseInSaveReqVO.Item().setOrderItemId(101L)
                        .setWarehouseId(2L).setProductId(1000L).setCount(new BigDecimal("2"))));
        // mock 方法（采购订单、产品、单号）
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenReturn(new ErpPurchaseOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_IN_NO_PREFIX)).thenReturn("CGRK001");
        // mock 方法（该订单下全部入库单的数量之和 4，超过订单项数量 3。上限按全部入库单汇总是现状，见清单 ERP-14；回滚由数据库用例验证）
        when(purchaseInItemMapper.selectOrderItemCountSumMapByInIds(Collections.emptyList()))
                .thenReturn(Collections.emptyMap());
        when(purchaseInMapper.selectListByOrderId(10L)).thenReturn(Arrays.asList(
                new ErpPurchaseInDO().setId(1L), new ErpPurchaseInDO().setId(2L)));
        when(purchaseInItemMapper.selectOrderItemCountSumMapByInIds(Arrays.asList(1L, 2L)))
                .thenReturn(Collections.singletonMap(101L, new BigDecimal("4")));
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(10L)).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L).setCount(new BigDecimal("3"))));
        when(productService.getProduct(1000L)).thenReturn(new ErpProductDO().setId(1000L).setName("商品"));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.createPurchaseIn(reqVO),
                PURCHASE_ORDER_ITEM_IN_FAIL_PRODUCT_EXCEED, "商品", new BigDecimal("3"));
        // 断言：没有回写采购订单的入库数量
        verify(purchaseOrderService, never()).updatePurchaseOrderInCount(any(), any());
    }

    @Test
    public void testCreatePurchaseIn_splitOrderItem() {
        // 准备参数：同一订单项分到两个仓库入库
        ErpPurchaseInSaveReqVO reqVO = new ErpPurchaseInSaveReqVO().setOrderId(10L).setAccountId(20L)
                .setItems(Arrays.asList(
                        new ErpPurchaseInSaveReqVO.Item().setOrderItemId(101L).setWarehouseId(2L)
                                .setProductId(1000L).setCount(new BigDecimal("1")),
                        new ErpPurchaseInSaveReqVO.Item().setOrderItemId(101L).setWarehouseId(3L)
                                .setProductId(1000L).setCount(new BigDecimal("2"))));
        // mock 方法（采购订单、订单项、产品、单号）
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenReturn(new ErpPurchaseOrderDO().setId(10L));
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(10L)).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L).setCount(new BigDecimal("3"))));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_IN_NO_PREFIX)).thenReturn("CGRK001");

        // 调用
        purchaseInService.createPurchaseIn(reqVO);
        // 断言：两条入库项都参与校验
        verify(purchaseOrderService).validatePurchaseOrderItemList(10L, Arrays.asList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L),
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L)));
        // 断言：两条入库项都保留
        verify(purchaseInItemMapper).insertBatch(itemsCaptor.capture());
        List<ErpPurchaseInItemDO> items = itemsCaptor.getValue();
        assertEquals(Arrays.asList(101L, 101L), convertList(items, ErpPurchaseInItemDO::getOrderItemId));
        assertEquals(Arrays.asList(2L, 3L), convertList(items, ErpPurchaseInItemDO::getWarehouseId));
    }

    @Test
    public void testCreatePurchaseIn_orderItemNotBelong() {
        // 准备参数：订单项 201 不属于采购订单 10
        ErpPurchaseInSaveReqVO reqVO = new ErpPurchaseInSaveReqVO().setOrderId(10L).setAccountId(20L)
                .setItems(Collections.singletonList(new ErpPurchaseInSaveReqVO.Item().setOrderItemId(201L)
                        .setWarehouseId(2L).setProductId(1000L).setCount(new BigDecimal("1"))));
        // mock 方法（采购订单、产品）
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenReturn(new ErpPurchaseOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        // mock 方法（订单项不属于所选订单）
        doThrow(exception(PURCHASE_ORDER_ITEM_NOT_BELONG, 201L)).when(purchaseOrderService)
                .validatePurchaseOrderItemList(10L, Collections.singletonList(
                        new ErpPurchaseOrderItemDO().setId(201L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.createPurchaseIn(reqVO),
                PURCHASE_ORDER_ITEM_NOT_BELONG, 201L);
        // 断言：没有插入入库单
        verify(purchaseInMapper, never()).insert(any(ErpPurchaseInDO.class));
    }

    @Test
    public void testUpdatePurchaseIn_orderChanged() {
        // 准备参数：改为采购订单 11；保留入库项 100，新增一个入库项，移除入库项 101
        ErpPurchaseInSaveReqVO reqVO = new ErpPurchaseInSaveReqVO().setId(1L).setOrderId(11L).setAccountId(20L)
                .setOtherPrice(BigDecimal.ZERO)
                .setItems(Arrays.asList(
                        new ErpPurchaseInSaveReqVO.Item().setId(100L).setOrderItemId(201L).setProductId(1000L)
                                .setCount(new BigDecimal("3")),
                        new ErpPurchaseInSaveReqVO.Item().setOrderItemId(201L).setProductId(1000L)
                                .setCount(new BigDecimal("1"))));
        // mock 方法（未审核、原属采购订单 10 的入库单）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L).setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(purchaseOrderService.validatePurchaseOrder(11L)).thenReturn(
                new ErpPurchaseOrderDO().setId(11L).setNo("CGDD002").setSupplierId(61L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(purchaseInItemMapper.selectListByInId(1L)).thenReturn(Arrays.asList(
                new ErpPurchaseInItemDO().setId(100L).setInId(1L), new ErpPurchaseInItemDO().setId(101L).setInId(1L)));
        // mock 方法（新订单 11：没有已审核的入库单；连同本单共占用订单项 201 的 4 个，订单项数量 5，未超量）
        when(purchaseInMapper.selectListByOrderIdAndStatus(11L, ErpAuditStatus.APPROVE.getStatus()))
                .thenReturn(Collections.emptyList());
        when(purchaseInItemMapper.selectOrderItemCountSumMapByInIds(Collections.emptyList()))
                .thenReturn(Collections.emptyMap());
        when(purchaseInMapper.selectListByOrderId(11L)).thenReturn(
                Collections.singletonList(new ErpPurchaseInDO().setId(1L)));
        when(purchaseInItemMapper.selectOrderItemCountSumMapByInIds(Collections.singletonList(1L)))
                .thenReturn(Collections.singletonMap(201L, new BigDecimal("4")));
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(11L)).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(201L).setProductId(1000L).setCount(new BigDecimal("5"))));
        // mock 方法（老订单 10：本单移走后，只剩已审核的入库单 8，订单项 101 已入库 2 个）
        List<ErpPurchaseInDO> oldOrderPurchaseIns = Collections.singletonList(new ErpPurchaseInDO().setId(8L));
        when(purchaseInMapper.selectListByOrderIdAndStatus(10L, ErpAuditStatus.APPROVE.getStatus()))
                .thenReturn(oldOrderPurchaseIns);
        when(purchaseInMapper.selectListByOrderId(10L)).thenReturn(oldOrderPurchaseIns);
        Map<Long, BigDecimal> oldOrderInCountMap = Collections.singletonMap(101L, new BigDecimal("2"));
        when(purchaseInItemMapper.selectOrderItemCountSumMapByInIds(Collections.singletonList(8L)))
                .thenReturn(oldOrderInCountMap);
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(10L)).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L).setCount(new BigDecimal("3"))));

        // 调用
        purchaseInService.updatePurchaseIn(reqVO);
        // 断言：按新的采购订单校验入库项
        verify(purchaseOrderService).validatePurchaseOrderItemList(11L, Arrays.asList(
                new ErpPurchaseOrderItemDO().setId(201L).setProductId(1000L),
                new ErpPurchaseOrderItemDO().setId(201L).setProductId(1000L)));
        // 断言：入库单的来源订单、供应商随新的采购订单更新
        ArgumentCaptor<ErpPurchaseInDO> updateCaptor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).updateById(updateCaptor.capture());
        assertEquals("CGDD002", updateCaptor.getValue().getOrderNo());
        assertEquals(61L, updateCaptor.getValue().getSupplierId());
        assertEquals(new BigDecimal("4"), updateCaptor.getValue().getTotalCount());
        // 断言：入库项分别新增、修改、删除
        verify(purchaseInItemMapper).insertBatch(itemsCaptor.capture());
        assertEquals(Collections.singletonList(1L), convertList(itemsCaptor.getValue(), ErpPurchaseInItemDO::getInId));
        verify(purchaseInItemMapper).updateBatch(itemsCaptor.capture());
        assertEquals(Collections.singletonList(100L), convertList(itemsCaptor.getValue(), ErpPurchaseInItemDO::getId));
        verify(purchaseInItemMapper).deleteByIds(idsCaptor.capture());
        assertEquals(Collections.singletonList(101L), idsCaptor.getValue());
        // 断言：老订单按剩下的入库单重新汇总；新订单也重新汇总，本单未审核，它算不算进新订单的入库数量待确认（清单 ERP-14）
        verify(purchaseOrderService).updatePurchaseOrderInCount(10L, oldOrderInCountMap);
        verify(purchaseOrderService).updatePurchaseOrderInCount(eq(11L), anyMap());
    }

    @Test
    public void testUpdatePurchaseIn_orderItemProductNotMatch() {
        // 准备参数：产品 1001 与订单项 101 的产品不一致
        ErpPurchaseInSaveReqVO reqVO = new ErpPurchaseInSaveReqVO().setId(1L).setOrderId(10L).setAccountId(20L)
                .setItems(Collections.singletonList(new ErpPurchaseInSaveReqVO.Item().setId(100L).setOrderItemId(101L)
                        .setWarehouseId(2L).setProductId(1001L).setCount(new BigDecimal("1"))));
        // mock 方法（未审核的入库单、采购订单、产品）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L).setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenReturn(new ErpPurchaseOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1001L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1001L).setUnitId(7L)));
        // mock 方法（产品与订单项不一致）
        doThrow(exception(PURCHASE_ORDER_ITEM_PRODUCT_NOT_MATCH, 101L)).when(purchaseOrderService)
                .validatePurchaseOrderItemList(10L, Collections.singletonList(
                        new ErpPurchaseOrderItemDO().setId(101L).setProductId(1001L)));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.updatePurchaseIn(reqVO),
                PURCHASE_ORDER_ITEM_PRODUCT_NOT_MATCH, 101L);
        // 断言：入库单不更新
        verify(purchaseInMapper, never()).updateById(any(ErpPurchaseInDO.class));
    }

    @Test
    public void testUpdatePurchaseIn_approve() {
        // mock 方法（已审核的入库单）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L).setNo("CGRK001")
                .setStatus(ErpAuditStatus.APPROVE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.updatePurchaseIn(new ErpPurchaseInSaveReqVO().setId(1L)),
                PURCHASE_IN_UPDATE_FAIL_APPROVE, "CGRK001");
        // 断言：入库单不更新
        verify(purchaseInMapper, never()).updateById(any(ErpPurchaseInDO.class));
    }

    @Test
    public void testUpdatePurchaseInStatus_approve() {
        // mock 方法（未审核的入库单、入库项）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L).setNo("CGRK001")
                .setOrderId(10L).setStatus(ErpAuditStatus.PROCESS.getStatus()).setPaymentPrice(BigDecimal.ZERO));
        when(purchaseInMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);
        when(purchaseInItemMapper.selectListByInId(1L)).thenReturn(Collections.singletonList(new ErpPurchaseInItemDO()
                .setId(11L).setInId(1L).setOrderItemId(101L).setProductId(1000L).setWarehouseId(2L)
                .setCount(new BigDecimal("3"))));
        // mock 方法（审核后，该入库单计入采购订单的入库数量）
        when(purchaseInMapper.selectListByOrderIdAndStatus(10L, ErpAuditStatus.APPROVE.getStatus())).thenReturn(
                Collections.singletonList(new ErpPurchaseInDO().setId(1L)));
        when(purchaseInMapper.selectListByOrderId(10L)).thenReturn(
                Collections.singletonList(new ErpPurchaseInDO().setId(1L)));
        Map<Long, BigDecimal> inCountMap = Collections.singletonMap(101L, new BigDecimal("3"));
        when(purchaseInItemMapper.selectOrderItemCountSumMapByInIds(Collections.singletonList(1L))).thenReturn(inCountMap);
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(10L)).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L).setCount(new BigDecimal("3"))));

        // 调用
        purchaseInService.updatePurchaseInStatus(1L, ErpAuditStatus.APPROVE.getStatus());
        // 断言：状态改为已审核
        ArgumentCaptor<ErpPurchaseInDO> updateCaptor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()),
                updateCaptor.capture());
        assertEquals(ErpAuditStatus.APPROVE.getStatus(), updateCaptor.getValue().getStatus());
        // 断言：审核时重新校验采购订单已审核，且已保存的入库项与订单项匹配
        verify(purchaseOrderService).validatePurchaseOrder(10L);
        verify(purchaseOrderService).validatePurchaseOrderItemList(10L, Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L)));
        // 断言：审核时增加库存
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("3"),
                ErpStockRecordBizTypeEnum.PURCHASE_IN.getType(), 1L, 11L, "CGRK001"));
        // 断言：回写采购订单的入库数量
        verify(purchaseOrderService).updatePurchaseOrderInCount(10L, inCountMap);
    }

    @Test
    public void testUpdatePurchaseInStatus_approveOrderNotApprove() {
        // mock 方法（未审核的入库单，采购订单已被反审核）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L).setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenThrow(exception(PURCHASE_ORDER_NOT_APPROVE));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.updatePurchaseInStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                PURCHASE_ORDER_NOT_APPROVE);
        // 断言：状态、库存都不变
        verify(purchaseInMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdatePurchaseInStatus_approveOrderItemDeleted() {
        // mock 方法（未审核的入库单，入库项关联的订单项 101 已被删除）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L).setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(purchaseInItemMapper.selectListByInId(1L)).thenReturn(Collections.singletonList(
                new ErpPurchaseInItemDO().setId(11L).setInId(1L).setOrderItemId(101L).setProductId(1000L)));
        doThrow(exception(PURCHASE_ORDER_ITEM_NOT_BELONG, 101L)).when(purchaseOrderService)
                .validatePurchaseOrderItemList(10L, Collections.singletonList(
                        new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.updatePurchaseInStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                PURCHASE_ORDER_ITEM_NOT_BELONG, 101L);
        // 断言：状态、库存都不变
        verify(purchaseInMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdatePurchaseInStatus_approveProductNotMatch() {
        // mock 方法（未审核的入库单，订单项 101 的产品已改为 1001）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L).setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(purchaseInItemMapper.selectListByInId(1L)).thenReturn(Collections.singletonList(
                new ErpPurchaseInItemDO().setId(11L).setInId(1L).setOrderItemId(101L).setProductId(1000L)));
        doThrow(exception(PURCHASE_ORDER_ITEM_PRODUCT_NOT_MATCH, 101L)).when(purchaseOrderService)
                .validatePurchaseOrderItemList(10L, Collections.singletonList(
                        new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.updatePurchaseInStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                PURCHASE_ORDER_ITEM_PRODUCT_NOT_MATCH, 101L);
        // 断言：状态、库存都不变
        verify(purchaseInMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdatePurchaseInStatus_process() {
        // mock 方法（已审核、未付款的入库单、入库项）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L).setNo("CGRK001")
                .setOrderId(10L).setStatus(ErpAuditStatus.APPROVE.getStatus()).setPaymentPrice(BigDecimal.ZERO));
        when(purchaseInMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.APPROVE.getStatus()), any())).thenReturn(1);
        when(purchaseInItemMapper.selectListByInId(1L)).thenReturn(Collections.singletonList(new ErpPurchaseInItemDO()
                .setId(11L).setInId(1L).setProductId(1000L).setWarehouseId(2L).setCount(new BigDecimal("3"))));

        // 调用
        purchaseInService.updatePurchaseInStatus(1L, ErpAuditStatus.PROCESS.getStatus());
        // 断言：反审核不校验采购订单和订单项，入库项没有关联订单项的历史单据也能冲回
        verify(purchaseOrderService, never()).validatePurchaseOrder(any());
        verify(purchaseOrderService, never()).validatePurchaseOrderItemList(any(), any());
        // 断言：反审核时扣回库存
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("-3"),
                ErpStockRecordBizTypeEnum.PURCHASE_IN_CANCEL.getType(), 1L, 11L, "CGRK001"));
        // 断言：采购订单的入库数量重新汇总。反审核后的入库单是否还占入库数量待确认（清单 ERP-14），这里不断言汇总结果
        verify(purchaseOrderService).updatePurchaseOrderInCount(eq(10L), anyMap());
    }

    @Test
    public void testUpdatePurchaseInStatus_sameStatus() {
        // mock 方法（已审核的入库单）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setPaymentPrice(BigDecimal.ZERO));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.updatePurchaseInStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                PURCHASE_IN_APPROVE_FAIL);
        // 断言：状态、库存都不变
        verify(purchaseInMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdatePurchaseInStatus_processExistsPayment() {
        // mock 方法（已审核、已付款的入库单）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setPaymentPrice(new BigDecimal("0.01")));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.updatePurchaseInStatus(1L, ErpAuditStatus.PROCESS.getStatus()),
                PURCHASE_IN_PROCESS_FAIL_EXISTS_PAYMENT);
        // 断言：状态、库存都不变
        verify(purchaseInMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdatePurchaseInStatus_statusChanged() {
        // mock 方法（未审核的入库单，更新时状态已被其它请求修改）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()).setPaymentPrice(BigDecimal.ZERO));
        when(purchaseInMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(0);

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.updatePurchaseInStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                PURCHASE_IN_APPROVE_FAIL);
        // 断言：库存不变
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdatePurchaseInPaymentPrice_changed() {
        // mock 方法（入库单）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L)
                .setTotalPrice(new BigDecimal("10.00")).setPaymentPrice(new BigDecimal("1.00")));

        // 调用
        purchaseInService.updatePurchaseInPaymentPrice(1L, new BigDecimal("10.00"));
        // 断言
        ArgumentCaptor<ErpPurchaseInDO> captor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).updateById(captor.capture());
        assertEquals(1L, captor.getValue().getId());
        assertEquals(new BigDecimal("10.00"), captor.getValue().getPaymentPrice());
    }

    @Test
    public void testUpdatePurchaseInPaymentPrice_sameValueDifferentScale() {
        // mock 方法（入库单，库里的金额按 6 位小数存储）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L)
                .setTotalPrice(new BigDecimal("10.000000")).setPaymentPrice(new BigDecimal("1.000000")));

        // 调用（数值相同、标度不同）
        purchaseInService.updatePurchaseInPaymentPrice(1L, new BigDecimal("1.00"));
        // 断言：付款金额没有变化，不更新
        verify(purchaseInMapper, never()).updateById(any(ErpPurchaseInDO.class));
    }

    @Test
    public void testUpdatePurchaseInPaymentPrice_exceed() {
        // mock 方法（入库单）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L)
                .setTotalPrice(new BigDecimal("10.00")).setPaymentPrice(new BigDecimal("1.00")));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.updatePurchaseInPaymentPrice(1L, new BigDecimal("10.01")),
                PURCHASE_IN_FAIL_PAYMENT_PRICE_EXCEED, new BigDecimal("10.01"), new BigDecimal("10.00"));
        // 断言：付款金额不更新
        verify(purchaseInMapper, never()).updateById(any(ErpPurchaseInDO.class));
    }

    @Test
    public void testDeletePurchaseInList_success() {
        // mock 方法（未审核的入库单）
        when(purchaseInMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpPurchaseInDO().setId(1L).setOrderId(10L).setStatus(ErpAuditStatus.PROCESS.getStatus())));
        // mock 方法（删除后，采购订单下只剩已审核的入库单 8，订单项 101 已入库 2 个）
        List<ErpPurchaseInDO> remainPurchaseIns = Collections.singletonList(new ErpPurchaseInDO().setId(8L));
        when(purchaseInMapper.selectListByOrderIdAndStatus(10L, ErpAuditStatus.APPROVE.getStatus()))
                .thenReturn(remainPurchaseIns);
        when(purchaseInMapper.selectListByOrderId(10L)).thenReturn(remainPurchaseIns);
        Map<Long, BigDecimal> inCountMap = Collections.singletonMap(101L, new BigDecimal("2"));
        when(purchaseInItemMapper.selectOrderItemCountSumMapByInIds(Collections.singletonList(8L))).thenReturn(inCountMap);
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(10L)).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L).setCount(new BigDecimal("3"))));

        // 调用
        purchaseInService.deletePurchaseInList(Collections.singletonList(1L));
        // 断言：删除入库单、入库项，并按剩下的入库单重新汇总采购订单的入库数量
        verify(purchaseInMapper).deleteById(1L);
        verify(purchaseInItemMapper).deleteListByInId(1L);
        verify(purchaseOrderService).updatePurchaseOrderInCount(10L, inCountMap);
    }

    @Test
    public void testDeletePurchaseInList_approve() {
        // mock 方法（已审核的入库单）
        when(purchaseInMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpPurchaseInDO().setId(1L).setNo("CGRK001").setStatus(ErpAuditStatus.APPROVE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.deletePurchaseInList(Collections.singletonList(1L)),
                PURCHASE_IN_DELETE_FAIL_APPROVE, "CGRK001");
        // 断言：不删除
        verify(purchaseInMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testValidatePurchaseIn_notApprove() {
        // mock 方法（未审核的入库单）
        when(purchaseInMapper.selectById(1L)).thenReturn(new ErpPurchaseInDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.validatePurchaseIn(1L), PURCHASE_IN_NOT_APPROVE);
    }

}
