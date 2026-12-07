package cn.iocoder.yudao.module.erp.service.product;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductCategoryDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseInService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseOrderService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseReturnService;
import cn.iocoder.yudao.module.erp.service.sale.ErpSaleOrderService;
import cn.iocoder.yudao.module.erp.service.sale.ErpSaleOutService;
import cn.iocoder.yudao.module.erp.service.sale.ErpSaleReturnService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockCheckService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockInService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockOutService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link ErpProductServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpProductServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpProductServiceImpl productService;

    @Mock
    private ErpProductMapper productMapper;
    @Mock
    private ErpProductCategoryService productCategoryService;
    @Mock
    private ErpProductUnitService productUnitService;
    @Mock
    private ErpPurchaseOrderService purchaseOrderService;
    @Mock
    private ErpPurchaseInService purchaseInService;
    @Mock
    private ErpPurchaseReturnService purchaseReturnService;
    @Mock
    private ErpSaleOrderService saleOrderService;
    @Mock
    private ErpSaleOutService saleOutService;
    @Mock
    private ErpSaleReturnService saleReturnService;
    @Mock
    private ErpStockInService stockInService;
    @Mock
    private ErpStockOutService stockOutService;
    @Mock
    private ErpStockCheckService stockCheckService;

    @Test
    public void testValidateProductList_success() {
        // mock 方法（两个启用的产品）
        List<ErpProductDO> products = Arrays.asList(
                new ErpProductDO().setId(1L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
                new ErpProductDO().setId(2L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(productMapper.selectByIds(Arrays.asList(1L, 2L))).thenReturn(products);

        // 调用
        List<ErpProductDO> result = productService.validateProductList(Arrays.asList(1L, 2L));
        // 断言
        assertEquals(products, result);
    }

    @Test
    public void testValidateProductList_empty() {
        // 调用
        List<ErpProductDO> result = productService.validateProductList(Collections.emptyList());
        // 断言：空编号不查询
        assertTrue(result.isEmpty());
        verify(productMapper, never()).selectByIds(any());
    }

    @Test
    public void testValidateProductList_notExists() {
        // mock 方法（只查到产品 1）
        when(productMapper.selectByIds(Arrays.asList(1L, 2L))).thenReturn(Collections.singletonList(
                new ErpProductDO().setId(1L).setStatus(CommonStatusEnum.ENABLE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> productService.validateProductList(Arrays.asList(1L, 2L)), PRODUCT_NOT_EXISTS);
    }

    @Test
    public void testValidateProductList_notEnable() {
        // mock 方法（已禁用的产品）
        when(productMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpProductDO().setId(1L).setName("商品").setStatus(CommonStatusEnum.DISABLE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> productService.validateProductList(Collections.singletonList(1L)),
                PRODUCT_NOT_ENABLE, "商品");
    }

    @Test
    public void testDeleteProduct_success() {
        // mock 方法（产品存在，没有被任何单据引用）
        when(productMapper.selectById(1L)).thenReturn(new ErpProductDO().setId(1L));

        // 调用
        productService.deleteProduct(1L);
        // 断言
        verify(productMapper).deleteById(1L);
    }

    @Test
    public void testDeleteProduct_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> productService.deleteProduct(1L), PRODUCT_NOT_EXISTS);
    }

    @Test
    public void testDeleteProduct_purchaseOrderExists() {
        // mock 方法（产品被采购订单引用）
        when(productMapper.selectById(1L)).thenReturn(new ErpProductDO().setId(1L));
        when(purchaseOrderService.getPurchaseOrderItemCountByProductId(1L)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> productService.deleteProduct(1L), PRODUCT_DELETE_FAIL_PURCHASE_ORDER_EXISTS);
        // 断言：产品未删除
        verify(productMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testDeleteProduct_stockCheckExists() {
        // mock 方法（产品只被库存盘点单引用）
        when(productMapper.selectById(1L)).thenReturn(new ErpProductDO().setId(1L));
        when(stockCheckService.getStockCheckItemCountByProductId(1L)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> productService.deleteProduct(1L), PRODUCT_DELETE_FAIL_STOCK_CHECK_EXISTS);
        // 断言：产品未删除
        verify(productMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testGetProductVOList() {
        // mock 方法（产品及其分类、单位）
        when(productMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpProductDO().setId(1L).setName("商品").setCategoryId(10L).setUnitId(20L)));
        when(productCategoryService.getProductCategoryMap(Collections.singleton(10L))).thenReturn(
                Collections.singletonMap(10L, new ErpProductCategoryDO().setId(10L).setName("分类")));
        when(productUnitService.getProductUnitMap(Collections.singleton(20L))).thenReturn(
                Collections.singletonMap(20L, new ErpProductUnitDO().setId(20L).setName("个")));

        // 调用
        List<ErpProductRespVO> list = productService.getProductVOList(Collections.singletonList(1L));
        // 断言：填充分类名、单位名
        assertEquals(1, list.size());
        assertEquals("商品", list.get(0).getName());
        assertEquals("分类", list.get(0).getCategoryName());
        assertEquals("个", list.get(0).getUnitName());
    }

    @Test
    public void testImportProductList_empty() {
        // 调用，并断言异常
        assertServiceException(() -> productService.importProductList(Collections.emptyList(), true),
                ERP_IMPORT_LIST_IS_EMPTY);
    }

    @Test
    public void testImportProductList_updateSupport() {
        // 准备参数：缺名称、新产品、已存在的产品、分类编码不存在
        List<ErpProductImportExcelVO> importList = Arrays.asList(
                ErpProductImportExcelVO.builder().barCode("A0").categoryCode("FL001").unitName("个").build(),
                ErpProductImportExcelVO.builder().name(" 产品A ").barCode("A1").categoryCode("FL001").unitName("个").build(),
                ErpProductImportExcelVO.builder().name("产品B").barCode("B1").categoryName("分类").unitName("个")
                        .status(CommonStatusEnum.DISABLE.getStatus()).build(),
                ErpProductImportExcelVO.builder().name("产品C").barCode("C1").categoryCode("NONE").unitName("个").build());
        // mock 方法（产品分类、产品单位）
        ErpProductCategoryDO category = new ErpProductCategoryDO().setId(10L).setName("分类");
        when(productCategoryService.getProductCategoryByCode("FL001")).thenReturn(category);
        when(productCategoryService.getProductCategoryByCode("NONE")).thenReturn(null);
        when(productCategoryService.getProductCategoryListByName("分类")).thenReturn(Collections.singletonList(category));
        when(productUnitService.getProductUnitByName("个")).thenReturn(new ErpProductUnitDO().setId(20L));
        // mock 方法（条码 A1 不存在，条码 B1 已存在）
        when(productMapper.selectByBarCode("A1")).thenReturn(null);
        when(productMapper.selectByBarCode("B1")).thenReturn(new ErpProductDO().setId(2L));
        when(productMapper.selectById(2L)).thenReturn(new ErpProductDO().setId(2L));

        // 调用
        ErpImportRespVO respVO = productService.importProductList(importList, true);
        // 断言：单行失败不影响其它行
        assertEquals(Collections.singletonList("产品A"), respVO.getCreateNames());
        assertEquals(Collections.singletonList("产品B"), respVO.getUpdateNames());
        Map<String, String> failureNames = new HashMap<>();
        failureNames.put("A0", "产品名称不能为空");
        failureNames.put("产品C", "产品分类编码[NONE]不存在");
        assertEquals(failureNames, respVO.getFailureNames());
        // 断言：新建的产品名称去掉首尾空格，分类、单位按编码和名称解析，状态默认启用
        ArgumentCaptor<ErpProductDO> insertCaptor = ArgumentCaptor.forClass(ErpProductDO.class);
        verify(productMapper).insert(insertCaptor.capture());
        assertEquals("产品A", insertCaptor.getValue().getName());
        assertEquals("A1", insertCaptor.getValue().getBarCode());
        assertEquals(10L, insertCaptor.getValue().getCategoryId());
        assertEquals(20L, insertCaptor.getValue().getUnitId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), insertCaptor.getValue().getStatus());
        // 断言：已存在的产品按条码更新
        ArgumentCaptor<ErpProductDO> updateCaptor = ArgumentCaptor.forClass(ErpProductDO.class);
        verify(productMapper).updateById(updateCaptor.capture());
        assertEquals(2L, updateCaptor.getValue().getId());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testImportProductList_notUpdateSupport() {
        // 准备参数
        List<ErpProductImportExcelVO> importList = Collections.singletonList(
                ErpProductImportExcelVO.builder().name("产品B").barCode("B1").categoryCode("FL001").unitName("个").build());
        // mock 方法（分类、单位存在，条码已存在）
        when(productCategoryService.getProductCategoryByCode("FL001")).thenReturn(new ErpProductCategoryDO().setId(10L));
        when(productUnitService.getProductUnitByName("个")).thenReturn(new ErpProductUnitDO().setId(20L));
        when(productMapper.selectByBarCode("B1")).thenReturn(new ErpProductDO().setId(2L));

        // 调用
        ErpImportRespVO respVO = productService.importProductList(importList, false);
        // 断言：不支持更新时，已存在的条码记为失败
        assertEquals(Collections.singletonMap("产品B", "产品条码已存在"), respVO.getFailureNames());
        verify(productMapper, never()).updateById(any(ErpProductDO.class));
        verify(productMapper, never()).insert(any(ErpProductDO.class));
    }

}
