package cn.iocoder.yudao.module.erp.service.common;

import cn.hutool.core.lang.Pair;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpProductItemImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderItemImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.sale.vo.order.ErpSaleOrderItemImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.check.ErpStockCheckItemImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.move.ErpStockMoveItemImportExcelVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.ERP_IMPORT_LIST_IS_EMPTY;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpProductItemImportServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpProductItemImportServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpProductItemImportServiceImpl productItemImportService;

    @Mock
    private ErpProductService productService;
    @Mock
    private ErpStockService stockService;
    @Mock
    private ErpWarehouseService warehouseService;

    @Test
    public void testImportProductItemList_empty() {
        // 调用，并断言异常
        assertServiceException(() -> productItemImportService.importProductItemList(Collections.emptyList()),
                ERP_IMPORT_LIST_IS_EMPTY);
    }

    @Test
    public void testImportProductItemList_purchaseOrder() {
        // 准备参数：第 1 行可解析（未填单价），第 2 行缺条码，第 3 行条码不存在
        ErpPurchaseOrderItemImportExcelVO item = ErpPurchaseOrderItemImportExcelVO.builder().productBarCode("A001")
                .count(new BigDecimal("3")).taxPercent(new BigDecimal("13")).remark("备注").build();
        ErpPurchaseOrderItemImportExcelVO blankBarCodeItem = ErpPurchaseOrderItemImportExcelVO.builder()
                .count(new BigDecimal("1")).build();
        ErpPurchaseOrderItemImportExcelVO unknownBarCodeItem = ErpPurchaseOrderItemImportExcelVO.builder()
                .productBarCode("X001").count(new BigDecimal("1")).build();
        // mock 方法（产品、产品的总库存）
        when(productService.getProductVOListByBarCodes(new HashSet<>(Arrays.asList("A001", "X001"))))
                .thenReturn(Collections.singletonList(buildProduct()));
        when(stockService.getStockCountMap(Collections.singleton(1000L)))
                .thenReturn(Collections.singletonMap(1000L, new BigDecimal("8")));

        // 调用
        ErpImportRespVO respVO = productItemImportService.importProductItemList(
                Arrays.asList(item, blankBarCodeItem, unknownBarCodeItem));
        // 断言：失败行按条码或行号记录原因
        assertEquals(Collections.singletonList("A001"), respVO.getCreateNames());
        Map<String, String> failureNames = new HashMap<>();
        failureNames.put("第2行", "产品条码不能为空");
        failureNames.put("X001", "产品条码[X001]不存在");
        assertEquals(failureNames, respVO.getFailureNames());
        // 断言：回填行的单价取产品采购价，订单类不带仓库，金额含税额
        assertEquals(1, respVO.getRows().size());
        ErpProductItemImportRespVO row = respVO.getRows().get(0);
        assertEquals(1000L, row.getProductId());
        assertEquals(7L, row.getProductUnitId());
        assertEquals("个", row.getProductUnitName());
        assertEquals("A001", row.getProductBarCode());
        assertEquals("备注", row.getRemark());
        assertNull(row.getWarehouseId());
        assertDecimalEquals("10", row.getProductPrice());
        assertDecimalEquals("8", row.getStockCount());
        assertDecimalEquals("3", row.getCount());
        assertDecimalEquals("13", row.getTaxPercent());
        assertDecimalEquals("30", row.getTotalProductPrice());
        assertDecimalEquals("3.9", row.getTaxPrice());
        assertDecimalEquals("33.9", row.getTotalPrice());
    }

    @Test
    public void testImportProductItemList_stockCheck() {
        // 准备参数：第 1 行可解析，第 2 行仓库不存在
        ErpStockCheckItemImportExcelVO item = ErpStockCheckItemImportExcelVO.builder().warehouseName("一号仓")
                .productBarCode("A001").productPrice(new BigDecimal("5")).actualCount(new BigDecimal("10")).build();
        ErpStockCheckItemImportExcelVO unknownWarehouseItem = ErpStockCheckItemImportExcelVO.builder()
                .warehouseName("不存在").productBarCode("A001").actualCount(new BigDecimal("1")).build();
        // mock 方法（产品、仓库、产品在该仓库的账面库存）
        when(productService.getProductVOListByBarCodes(Collections.singleton("A001")))
                .thenReturn(Collections.singletonList(buildProduct()));
        when(warehouseService.getWarehouseMapByNames(new HashSet<>(Arrays.asList("一号仓", "不存在"))))
                .thenReturn(Collections.singletonMap("一号仓", new ErpWarehouseDO().setId(2L).setName("一号仓")));
        when(stockService.getStockMap(Collections.singleton(Pair.of(1000L, 2L))))
                .thenReturn(Collections.singletonMap(Pair.of(1000L, 2L), new ErpStockDO().setCount(new BigDecimal("8"))));

        // 调用
        ErpImportRespVO respVO = productItemImportService.importProductItemList(Arrays.asList(item, unknownWarehouseItem));
        // 断言
        assertEquals(Collections.singletonMap("A001", "仓库不存在"), respVO.getFailureNames());
        // 断言：盈亏数量 = 实际库存 - 账面库存，盘点类不带税额
        assertEquals(1, respVO.getRows().size());
        ErpProductItemImportRespVO row = respVO.getRows().get(0);
        assertEquals(2L, row.getWarehouseId());
        assertDecimalEquals("5", row.getProductPrice());
        assertDecimalEquals("8", row.getStockCount());
        assertDecimalEquals("10", row.getActualCount());
        assertDecimalEquals("2", row.getCount());
        assertNull(row.getTaxPercent());
        assertNull(row.getTaxPrice());
        assertDecimalEquals("10", row.getTotalPrice());
    }

    @Test
    public void testImportProductItemList_stockMove() {
        // 准备参数：第 1 行可解析，第 2 行调入仓库不存在
        ErpStockMoveItemImportExcelVO item = ErpStockMoveItemImportExcelVO.builder().fromWarehouseName("一号仓")
                .toWarehouseName("二号仓").productBarCode("A001").count(new BigDecimal("4")).build();
        ErpStockMoveItemImportExcelVO unknownWarehouseItem = ErpStockMoveItemImportExcelVO.builder()
                .fromWarehouseName("一号仓").toWarehouseName("不存在").productBarCode("A001")
                .count(new BigDecimal("1")).build();
        // mock 方法（产品、仓库；调出仓库没有该产品的库存记录）
        when(productService.getProductVOListByBarCodes(Collections.singleton("A001")))
                .thenReturn(Collections.singletonList(buildProduct()));
        Map<String, ErpWarehouseDO> warehouseMap = new HashMap<>();
        warehouseMap.put("一号仓", new ErpWarehouseDO().setId(2L).setName("一号仓"));
        warehouseMap.put("二号仓", new ErpWarehouseDO().setId(3L).setName("二号仓"));
        when(warehouseService.getWarehouseMapByNames(new HashSet<>(Arrays.asList("一号仓", "二号仓", "不存在"))))
                .thenReturn(warehouseMap);
        when(stockService.getStockMap(Collections.singleton(Pair.of(1000L, 2L)))).thenReturn(Collections.emptyMap());

        // 调用
        ErpImportRespVO respVO = productItemImportService.importProductItemList(Arrays.asList(item, unknownWarehouseItem));
        // 断言
        assertEquals(Collections.singletonMap("A001", "调出/调入仓库不存在"), respVO.getFailureNames());
        // 断言：账面库存取调出仓库，没有库存记录时为 0
        assertEquals(1, respVO.getRows().size());
        ErpProductItemImportRespVO row = respVO.getRows().get(0);
        assertEquals(2L, row.getFromWarehouseId());
        assertEquals(3L, row.getToWarehouseId());
        assertNull(row.getWarehouseId());
        assertDecimalEquals("0", row.getStockCount());
        assertDecimalEquals("4", row.getCount());
    }

    @Test
    public void testImportProductItemList_barCodeDuplicate() {
        // 准备参数：前三行的条码匹配多个产品，第 4 行只匹配一个
        ErpPurchaseOrderItemImportExcelVO item1 = ErpPurchaseOrderItemImportExcelVO.builder()
                .productBarCode("A001").count(new BigDecimal("1")).build();
        ErpPurchaseOrderItemImportExcelVO item2 = ErpPurchaseOrderItemImportExcelVO.builder()
                .productBarCode("A001").count(new BigDecimal("2")).build();
        ErpPurchaseOrderItemImportExcelVO item3 = ErpPurchaseOrderItemImportExcelVO.builder()
                .productBarCode("A001").count(new BigDecimal("3")).build();
        ErpPurchaseOrderItemImportExcelVO item4 = ErpPurchaseOrderItemImportExcelVO.builder()
                .productBarCode("B001").count(new BigDecimal("4")).build();
        // mock 方法（条码 A001 匹配两个产品，条码 B001 只匹配一个产品）
        when(productService.getProductVOListByBarCodes(new HashSet<>(Arrays.asList("A001", "B001"))))
                .thenReturn(Arrays.asList(buildProduct(), buildProduct().setId(1001L),
                        buildProduct().setId(1002L).setBarCode("B001")));
        when(stockService.getStockCountMap(Collections.singleton(1002L)))
                .thenReturn(Collections.singletonMap(1002L, new BigDecimal("8")));

        // 调用
        ErpImportRespVO respVO = productItemImportService.importProductItemList(
                Arrays.asList(item1, item2, item3, item4));
        // 断言：多个匹配的行都失败，且失败信息不互相覆盖
        Map<String, String> failureNames = new HashMap<>();
        failureNames.put("A001", "产品条码[A001]存在多个产品，请先处理重复条码");
        failureNames.put("A001（第2行）", "产品条码[A001]存在多个产品，请先处理重复条码");
        failureNames.put("A001（第3行）", "产品条码[A001]存在多个产品，请先处理重复条码");
        assertEquals(failureNames, respVO.getFailureNames());
        // 断言：唯一匹配的行正常解析
        assertEquals(Collections.singletonList("B001"), respVO.getCreateNames());
        assertEquals(1, respVO.getRows().size());
        assertEquals(1002L, respVO.getRows().get(0).getProductId());
    }

    @Test
    public void testImportProductItemList_sameBarCodeRows() {
        // 准备参数：前两行是同一产品的条码，第 3 行多一个前导零，第 4 行的条码原值不同
        ErpPurchaseOrderItemImportExcelVO item1 = ErpPurchaseOrderItemImportExcelVO.builder()
                .productBarCode("AB01").count(new BigDecimal("1")).build();
        ErpPurchaseOrderItemImportExcelVO item2 = ErpPurchaseOrderItemImportExcelVO.builder()
                .productBarCode("AB01").count(new BigDecimal("2")).build();
        ErpPurchaseOrderItemImportExcelVO item3 = ErpPurchaseOrderItemImportExcelVO.builder()
                .productBarCode("0AB01").count(new BigDecimal("3")).build();
        ErpPurchaseOrderItemImportExcelVO item4 = ErpPurchaseOrderItemImportExcelVO.builder()
                .productBarCode(" ab01 ").count(new BigDecimal("4")).build();
        // mock 方法（只有一个匹配的产品）
        when(productService.getProductVOListByBarCodes(new HashSet<>(Arrays.asList("AB01", "0AB01", " ab01 "))))
                .thenReturn(Collections.singletonList(buildProduct().setBarCode("AB01")));
        when(stockService.getStockCountMap(Collections.singleton(1000L)))
                .thenReturn(Collections.singletonMap(1000L, new BigDecimal("8")));

        // 调用
        ErpImportRespVO respVO = productItemImportService.importProductItemList(
                Arrays.asList(item1, item2, item3, item4));
        // 断言：同条码的多行都保留，原值不同视为不同条码
        assertEquals(Arrays.asList("AB01", "AB01"), respVO.getCreateNames());
        Map<String, String> failureNames = new HashMap<>();
        failureNames.put("0AB01", "产品条码[0AB01]不存在");
        failureNames.put(" ab01 ", "产品条码[ ab01 ]不存在");
        assertEquals(failureNames, respVO.getFailureNames());
        assertEquals(2, respVO.getRows().size());
        assertEquals(1000L, respVO.getRows().get(0).getProductId());
        assertDecimalEquals("1", respVO.getRows().get(0).getCount());
        assertEquals(1000L, respVO.getRows().get(1).getProductId());
        assertDecimalEquals("2", respVO.getRows().get(1).getCount());
    }

    @Test
    public void testImportProductItemList_batchStockByProductAndWarehouse() {
        // 同一产品跨仓调拨和盘点，重复行保留。销售订单取总库存，未建库存的产品为 0
        ErpStockMoveItemImportExcelVO move = ErpStockMoveItemImportExcelVO.builder().productBarCode("A001")
                .fromWarehouseName("一号仓").toWarehouseName("二号仓").count(BigDecimal.ONE).build();
        ErpStockCheckItemImportExcelVO check = ErpStockCheckItemImportExcelVO.builder()
                .productBarCode("A001").warehouseName("二号仓").actualCount(new BigDecimal("3")).build();
        ErpSaleOrderItemImportExcelVO sale = ErpSaleOrderItemImportExcelVO.builder()
                .productBarCode("A001").count(BigDecimal.ONE).build();
        ErpSaleOrderItemImportExcelVO noStock = ErpSaleOrderItemImportExcelVO.builder()
                .productBarCode("B001").count(BigDecimal.ONE).build();
        when(productService.getProductVOListByBarCodes(new HashSet<>(Arrays.asList("A001", "B001"))))
                .thenReturn(Arrays.asList(buildProduct(), buildProduct().setId(1001L).setBarCode("B001")));
        Map<String, ErpWarehouseDO> warehouses = new HashMap<>();
        warehouses.put("一号仓", new ErpWarehouseDO().setId(2L));
        warehouses.put("二号仓", new ErpWarehouseDO().setId(3L));
        when(warehouseService.getWarehouseMapByNames(warehouses.keySet())).thenReturn(warehouses);
        Map<Pair<Long, Long>, ErpStockDO> stocks = new HashMap<>();
        stocks.put(Pair.of(1000L, 2L), new ErpStockDO().setCount(new BigDecimal("2.5")));
        stocks.put(Pair.of(1000L, 3L), new ErpStockDO().setCount(new BigDecimal("5.5")));
        when(stockService.getStockMap(stocks.keySet())).thenReturn(stocks);
        Set<Long> productIds = new HashSet<>(Arrays.asList(1000L, 1001L));
        when(stockService.getStockCountMap(productIds)).thenReturn(Collections.singletonMap(1000L, new BigDecimal("8")));

        ErpImportRespVO respVO = productItemImportService.importProductItemList(
                Arrays.asList(move, check, move, sale, noStock, sale));

        assertEquals(6, respVO.getRows().size());
        assertDecimalEquals("2.5", respVO.getRows().get(0).getStockCount());
        assertDecimalEquals("5.5", respVO.getRows().get(1).getStockCount());
        assertDecimalEquals("-2.5", respVO.getRows().get(1).getCount());
        assertDecimalEquals("-25", respVO.getRows().get(1).getTotalPrice());
        assertDecimalEquals("2.5", respVO.getRows().get(2).getStockCount());
        assertDecimalEquals("8", respVO.getRows().get(3).getStockCount());
        assertDecimalEquals("0", respVO.getRows().get(4).getStockCount());
        assertDecimalEquals("8", respVO.getRows().get(5).getStockCount());
        verify(stockService).getStockMap(stocks.keySet());
        verify(stockService).getStockCountMap(productIds);
        verifyNoMoreInteractions(stockService);
    }

    @Test
    public void testImportProductItemList_invalidQuantitiesSkipStockQueries() {
        ErpStockCheckItemImportExcelVO check = ErpStockCheckItemImportExcelVO.builder()
                .productBarCode("A001").warehouseName("一号仓").build();
        ErpPurchaseOrderItemImportExcelVO purchase = ErpPurchaseOrderItemImportExcelVO.builder()
                .productBarCode("A001").build();
        when(productService.getProductVOListByBarCodes(Collections.singleton("A001")))
                .thenReturn(Collections.singletonList(buildProduct()));
        when(warehouseService.getWarehouseMapByNames(Collections.singleton("一号仓")))
                .thenReturn(Collections.singletonMap("一号仓", new ErpWarehouseDO().setId(2L)));

        ErpImportRespVO respVO = productItemImportService.importProductItemList(Arrays.asList(check, purchase));

        assertTrue(respVO.getRows().isEmpty());
        assertEquals("实际库存不能为空", respVO.getFailureNames().get("A001"));
        assertEquals("数量不能为空", respVO.getFailureNames().get("A001（第2行）"));
        verifyNoInteractions(stockService);
    }

    private static ErpProductRespVO buildProduct() {
        return new ErpProductRespVO().setId(1000L).setBarCode("A001").setUnitId(7L).setUnitName("个")
                .setPurchasePrice(new BigDecimal("10.00"));
    }

    private static void assertDecimalEquals(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "actual: " + actual);
    }

}
