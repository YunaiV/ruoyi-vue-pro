package cn.iocoder.yudao.module.erp.service.common;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpProductItemImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderItemImportExcelVO;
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

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.ERP_IMPORT_LIST_IS_EMPTY;
import static org.junit.jupiter.api.Assertions.*;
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
        // 准备参数：第 1 行可解析（条码带空格、未填单价），第 2 行缺条码，第 3 行条码不存在
        ErpPurchaseOrderItemImportExcelVO item = ErpPurchaseOrderItemImportExcelVO.builder().productBarCode(" A001 ")
                .count(new BigDecimal("3")).taxPercent(new BigDecimal("13")).remark("备注").build();
        ErpPurchaseOrderItemImportExcelVO blankBarCodeItem = ErpPurchaseOrderItemImportExcelVO.builder()
                .count(new BigDecimal("1")).build();
        ErpPurchaseOrderItemImportExcelVO unknownBarCodeItem = ErpPurchaseOrderItemImportExcelVO.builder()
                .productBarCode("X001").count(new BigDecimal("1")).build();
        // mock 方法（产品、产品的总库存）
        when(productService.getProductVOMapByBarCodes(new HashSet<>(Arrays.asList("A001", "X001"))))
                .thenReturn(Collections.singletonMap("A001", buildProduct()));
        when(stockService.getStockCount(1000L)).thenReturn(new BigDecimal("8"));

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
        when(productService.getProductVOMapByBarCodes(Collections.singleton("A001")))
                .thenReturn(Collections.singletonMap("A001", buildProduct()));
        when(warehouseService.getWarehouseMapByNames(new HashSet<>(Arrays.asList("一号仓", "不存在"))))
                .thenReturn(Collections.singletonMap("一号仓", new ErpWarehouseDO().setId(2L).setName("一号仓")));
        when(stockService.getStock(1000L, 2L)).thenReturn(new ErpStockDO().setCount(new BigDecimal("8")));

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
        when(productService.getProductVOMapByBarCodes(Collections.singleton("A001")))
                .thenReturn(Collections.singletonMap("A001", buildProduct()));
        Map<String, ErpWarehouseDO> warehouseMap = new HashMap<>();
        warehouseMap.put("一号仓", new ErpWarehouseDO().setId(2L).setName("一号仓"));
        warehouseMap.put("二号仓", new ErpWarehouseDO().setId(3L).setName("二号仓"));
        when(warehouseService.getWarehouseMapByNames(new HashSet<>(Arrays.asList("一号仓", "二号仓", "不存在"))))
                .thenReturn(warehouseMap);
        when(stockService.getStock(1000L, 2L)).thenReturn(null);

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

    private static ErpProductRespVO buildProduct() {
        return new ErpProductRespVO().setId(1000L).setBarCode("A001").setUnitId(7L).setUnitName("个")
                .setPurchasePrice(new BigDecimal("10.00"));
    }

    private static void assertDecimalEquals(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "actual: " + actual);
    }

}
