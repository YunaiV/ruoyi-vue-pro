package cn.iocoder.yudao.module.erp.service.product;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ProductSaveReqVO;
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

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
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
    public void testCreateProduct_success() {
        // 准备参数
        ProductSaveReqVO reqVO = new ProductSaveReqVO().setName("商品").setBarCode(" 001A ")
                .setCategoryId(10L).setUnitId(20L);
        // mock 方法（分类、单位都启用）
        when(productCategoryService.getProductCategory(10L)).thenReturn(
                new ErpProductCategoryDO().setId(10L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(productUnitService.getProductUnit(20L)).thenReturn(
                new ErpProductUnitDO().setId(20L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(productMapper.insert(any(ErpProductDO.class))).thenAnswer(invocation -> {
            ErpProductDO product = invocation.getArgument(0);
            product.setId(1L);
            return 1;
        });

        // 调用
        Long id = productService.createProduct(reqVO);
        // 断言
        assertEquals(1L, id);
        ArgumentCaptor<ErpProductDO> insertCaptor = ArgumentCaptor.forClass(ErpProductDO.class);
        verify(productMapper).insert(insertCaptor.capture());
        assertEquals("商品", insertCaptor.getValue().getName());
        // 断言：条码按原值保存，保留前导零
        assertEquals(" 001A ", insertCaptor.getValue().getBarCode());
        assertEquals(10L, insertCaptor.getValue().getCategoryId());
        assertEquals(20L, insertCaptor.getValue().getUnitId());
    }

    @Test
    public void testCreateProduct_categoryNotExists() {
        // 准备参数
        ProductSaveReqVO reqVO = new ProductSaveReqVO().setCategoryId(10L).setUnitId(20L);

        // 调用，并断言异常
        assertServiceException(() -> productService.createProduct(reqVO), PRODUCT_CATEGORY_NOT_EXISTS);
        // 断言：产品未新增
        verify(productMapper, never()).insert(any(ErpProductDO.class));
    }

    @Test
    public void testCreateProduct_categoryNotEnable() {
        // 准备参数
        ProductSaveReqVO reqVO = new ProductSaveReqVO().setCategoryId(10L).setUnitId(20L);
        // mock 方法（分类已停用）
        when(productCategoryService.getProductCategory(10L)).thenReturn(
                new ErpProductCategoryDO().setId(10L).setName("分类").setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> productService.createProduct(reqVO), PRODUCT_CATEGORY_NOT_ENABLE, "分类");
        // 断言：产品未新增
        verify(productMapper, never()).insert(any(ErpProductDO.class));
    }

    @Test
    public void testCreateProduct_unitNotExists() {
        // 准备参数
        ProductSaveReqVO reqVO = new ProductSaveReqVO().setCategoryId(10L).setUnitId(20L);
        // mock 方法（分类启用，单位不存在）
        when(productCategoryService.getProductCategory(10L)).thenReturn(
                new ErpProductCategoryDO().setId(10L).setStatus(CommonStatusEnum.ENABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> productService.createProduct(reqVO), PRODUCT_UNIT_NOT_EXISTS);
        // 断言：产品未新增
        verify(productMapper, never()).insert(any(ErpProductDO.class));
    }

    @Test
    public void testCreateProduct_unitNotEnable() {
        // 准备参数
        ProductSaveReqVO reqVO = new ProductSaveReqVO().setCategoryId(10L).setUnitId(20L);
        // mock 方法（分类启用，单位已停用）
        when(productCategoryService.getProductCategory(10L)).thenReturn(
                new ErpProductCategoryDO().setId(10L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(productUnitService.getProductUnit(20L)).thenReturn(
                new ErpProductUnitDO().setId(20L).setName("个").setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> productService.createProduct(reqVO), PRODUCT_UNIT_NOT_ENABLE, "个");
        // 断言：产品未新增
        verify(productMapper, never()).insert(any(ErpProductDO.class));
    }

    @Test
    public void testCreateProduct_barCodeBlank() {
        // 准备参数
        ProductSaveReqVO reqVO = new ProductSaveReqVO().setBarCode("   ").setCategoryId(10L).setUnitId(20L);
        // mock 方法（分类、单位都启用）
        when(productCategoryService.getProductCategory(10L)).thenReturn(
                new ErpProductCategoryDO().setId(10L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(productUnitService.getProductUnit(20L)).thenReturn(
                new ErpProductUnitDO().setId(20L).setStatus(CommonStatusEnum.ENABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> productService.createProduct(reqVO), PRODUCT_BAR_CODE_EMPTY);
        // 断言：产品未新增
        verify(productMapper, never()).insert(any(ErpProductDO.class));
    }

    @Test
    public void testCreateProduct_barCodeDuplicate() {
        // 准备参数
        ProductSaveReqVO reqVO = new ProductSaveReqVO().setBarCode(" a1 ").setCategoryId(10L).setUnitId(20L);
        // mock 方法（分类、单位都启用）
        when(productCategoryService.getProductCategory(10L)).thenReturn(
                new ErpProductCategoryDO().setId(10L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(productUnitService.getProductUnit(20L)).thenReturn(
                new ErpProductUnitDO().setId(20L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        // mock 方法（条码被停用的产品占用）
        when(productMapper.selectByBarCode(" a1 ")).thenReturn(
                new ErpProductDO().setId(2L).setBarCode(" a1 ").setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> productService.createProduct(reqVO), PRODUCT_BAR_CODE_DUPLICATE, " a1 ");
        // 断言：产品未新增
        verify(productMapper, never()).insert(any(ErpProductDO.class));
    }

    @Test
    public void testValidateProductBarCode_empty() {
        // 调用，并断言异常
        assertServiceException(() -> productService.validateProductBarCode(null, null), PRODUCT_BAR_CODE_EMPTY);
        assertServiceException(() -> productService.validateProductBarCode(1L, ""), PRODUCT_BAR_CODE_EMPTY);
        // 断言：空条码不查询
        verify(productMapper, never()).selectByBarCode(any());
    }

    @Test
    public void testUpdateProduct_success() {
        // 准备参数
        ProductSaveReqVO reqVO = new ProductSaveReqVO().setId(1L).setName("商品").setBarCode(" A1 ")
                .setCategoryId(10L).setUnitId(20L);
        // mock 方法（条码被自己占用）
        when(productMapper.selectByBarCode(" A1 ")).thenReturn(new ErpProductDO().setId(1L).setBarCode(" A1 "));
        // mock 方法（产品存在，分类、单位都启用）
        when(productMapper.selectById(1L)).thenReturn(new ErpProductDO().setId(1L));
        when(productCategoryService.getProductCategory(10L)).thenReturn(
                new ErpProductCategoryDO().setId(10L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(productUnitService.getProductUnit(20L)).thenReturn(
                new ErpProductUnitDO().setId(20L).setStatus(CommonStatusEnum.ENABLE.getStatus()));

        // 调用
        productService.updateProduct(reqVO);
        // 断言
        ArgumentCaptor<ErpProductDO> updateCaptor = ArgumentCaptor.forClass(ErpProductDO.class);
        verify(productMapper).updateById(updateCaptor.capture());
        assertEquals(1L, updateCaptor.getValue().getId());
        assertEquals("商品", updateCaptor.getValue().getName());
        assertEquals(" A1 ", updateCaptor.getValue().getBarCode());
        assertEquals(10L, updateCaptor.getValue().getCategoryId());
        assertEquals(20L, updateCaptor.getValue().getUnitId());
    }

    @Test
    public void testUpdateProduct_categoryNotEnable() {
        // 准备参数
        ProductSaveReqVO reqVO = new ProductSaveReqVO().setId(1L).setCategoryId(10L).setUnitId(20L);
        // mock 方法（分类没有修改，但已停用）
        when(productMapper.selectById(1L)).thenReturn(new ErpProductDO().setId(1L).setCategoryId(10L).setUnitId(20L));
        when(productCategoryService.getProductCategory(10L)).thenReturn(
                new ErpProductCategoryDO().setId(10L).setName("分类").setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> productService.updateProduct(reqVO), PRODUCT_CATEGORY_NOT_ENABLE, "分类");
        // 断言：产品未更新
        verify(productMapper, never()).updateById(any(ErpProductDO.class));
    }

    @Test
    public void testUpdateProduct_unitNotEnable() {
        // 准备参数
        ProductSaveReqVO reqVO = new ProductSaveReqVO().setId(1L).setCategoryId(10L).setUnitId(20L);
        // mock 方法（单位没有修改，但已停用）
        when(productMapper.selectById(1L)).thenReturn(new ErpProductDO().setId(1L).setCategoryId(10L).setUnitId(20L));
        when(productCategoryService.getProductCategory(10L)).thenReturn(
                new ErpProductCategoryDO().setId(10L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(productUnitService.getProductUnit(20L)).thenReturn(
                new ErpProductUnitDO().setId(20L).setName("个").setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> productService.updateProduct(reqVO), PRODUCT_UNIT_NOT_ENABLE, "个");
        // 断言：产品未更新
        verify(productMapper, never()).updateById(any(ErpProductDO.class));
    }

    @Test
    public void testUpdateProduct_barCodeDuplicate() {
        // 准备参数
        ProductSaveReqVO reqVO = new ProductSaveReqVO().setId(1L).setBarCode("A1").setCategoryId(10L).setUnitId(20L);
        // mock 方法（产品存在，分类、单位都启用）
        when(productMapper.selectById(1L)).thenReturn(new ErpProductDO().setId(1L).setBarCode("A1"));
        when(productCategoryService.getProductCategory(10L)).thenReturn(
                new ErpProductCategoryDO().setId(10L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(productUnitService.getProductUnit(20L)).thenReturn(
                new ErpProductUnitDO().setId(20L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        // mock 方法（条码被其它产品占用）
        when(productMapper.selectByBarCode("A1")).thenReturn(new ErpProductDO().setId(2L).setBarCode("A1"));

        // 调用，并断言异常
        assertServiceException(() -> productService.updateProduct(reqVO), PRODUCT_BAR_CODE_DUPLICATE, "A1");
        // 断言：产品未更新
        verify(productMapper, never()).updateById(any(ErpProductDO.class));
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
    public void testGetProductVOListByBarCodes_duplicate() {
        // mock 方法（存量重复的两个产品）
        when(productMapper.selectListByBarCodes(Collections.singleton("A1"))).thenReturn(Arrays.asList(
                new ErpProductDO().setId(1L).setBarCode("A1").setCategoryId(10L).setUnitId(20L),
                new ErpProductDO().setId(2L).setBarCode("A1").setCategoryId(10L).setUnitId(20L)));

        // 调用
        List<ErpProductRespVO> list = productService.getProductVOListByBarCodes(Collections.singleton("A1"));
        // 断言：同条码的产品都返回
        assertEquals(Arrays.asList(1L, 2L), convertList(list, ErpProductRespVO::getId));
    }

    @Test
    public void testGetProductVOListByBarCodes_empty() {
        // 调用
        List<ErpProductRespVO> list = productService.getProductVOListByBarCodes(Collections.emptySet());
        // 断言：空条码不查询
        assertTrue(list.isEmpty());
        verify(productMapper, never()).selectListByBarCodes(any());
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
        when(productMapper.selectListByBarCodes(Collections.singleton("A1"))).thenReturn(Collections.emptyList());
        when(productMapper.selectListByBarCodes(Collections.singleton("B1"))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(2L)));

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
    public void testImportProductList_notEnable() {
        // 准备参数：分类停用、单位停用、新产品、已存在的产品
        List<ErpProductImportExcelVO> importList = Arrays.asList(
                ErpProductImportExcelVO.builder().name("产品A").barCode("A1").categoryCode("FL002").unitName("个").build(),
                ErpProductImportExcelVO.builder().name("产品B").barCode("B1").categoryCode("FL001").unitName("箱").build(),
                ErpProductImportExcelVO.builder().name("产品C").barCode("C1").categoryCode("FL001").unitName("个").build(),
                ErpProductImportExcelVO.builder().name("产品D").barCode("D1").categoryCode("FL001").unitName("个").build());
        // mock 方法（产品分类、产品单位各有一个启用、一个停用）
        when(productCategoryService.getProductCategoryByCode("FL001")).thenReturn(
                new ErpProductCategoryDO().setId(10L).setName("分类").setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(productCategoryService.getProductCategoryByCode("FL002")).thenReturn(
                new ErpProductCategoryDO().setId(11L).setName("停用分类").setStatus(CommonStatusEnum.DISABLE.getStatus()));
        when(productUnitService.getProductUnitByName("个")).thenReturn(
                new ErpProductUnitDO().setId(20L).setName("个").setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(productUnitService.getProductUnitByName("箱")).thenReturn(
                new ErpProductUnitDO().setId(21L).setName("箱").setStatus(CommonStatusEnum.DISABLE.getStatus()));
        // mock 方法（条码 C1 不存在，条码 D1 已存在）
        when(productMapper.selectListByBarCodes(Collections.singleton("C1"))).thenReturn(Collections.emptyList());
        when(productMapper.selectListByBarCodes(Collections.singleton("D1"))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(4L)));

        // 调用
        ErpImportRespVO respVO = productService.importProductList(importList, true);
        // 断言：停用的行记为失败，后续行正常新增、更新
        assertEquals(Collections.singletonList("产品C"), respVO.getCreateNames());
        assertEquals(Collections.singletonList("产品D"), respVO.getUpdateNames());
        Map<String, String> failureNames = new HashMap<>();
        failureNames.put("产品A", "产品分类(停用分类)未启用");
        failureNames.put("产品B", "产品单位(箱)未启用");
        assertEquals(failureNames, respVO.getFailureNames());
        // 断言：只写入正常行
        ArgumentCaptor<ErpProductDO> insertCaptor = ArgumentCaptor.forClass(ErpProductDO.class);
        verify(productMapper).insert(insertCaptor.capture());
        assertEquals("C1", insertCaptor.getValue().getBarCode());
        ArgumentCaptor<ErpProductDO> updateCaptor = ArgumentCaptor.forClass(ErpProductDO.class);
        verify(productMapper).updateById(updateCaptor.capture());
        assertEquals(4L, updateCaptor.getValue().getId());
        // 断言：不再按编号重复查询分类、单位
        verify(productCategoryService, never()).getProductCategory(any());
        verify(productUnitService, never()).getProductUnit(any());
    }

    @Test
    public void testImportProductList_fileBarCodeDuplicate() {
        // 准备参数：前三行条码重复且同名，第 4、5 行只差前导零，第 6 行与首行的条码原值不同
        List<ErpProductImportExcelVO> importList = Arrays.asList(
                ErpProductImportExcelVO.builder().name("产品A").barCode("A1").categoryCode("FL001").unitName("个").build(),
                ErpProductImportExcelVO.builder().name("产品A").barCode("A1").categoryCode("FL001").unitName("个").build(),
                ErpProductImportExcelVO.builder().name("产品A").barCode("A1").categoryCode("FL001").unitName("个").build(),
                ErpProductImportExcelVO.builder().name("产品B").barCode("0012").categoryCode("FL001").unitName("个").build(),
                ErpProductImportExcelVO.builder().name("产品C").barCode("12").categoryCode("FL001").unitName("个").build(),
                ErpProductImportExcelVO.builder().name("产品D").barCode(" a1 ").categoryCode("FL001").unitName("个").build());
        // mock 方法（分类、单位存在，条码都不存在）
        when(productCategoryService.getProductCategoryByCode("FL001")).thenReturn(new ErpProductCategoryDO().setId(10L));
        when(productUnitService.getProductUnitByName("个")).thenReturn(new ErpProductUnitDO().setId(20L));

        // 调用
        ErpImportRespVO respVO = productService.importProductList(importList, true);
        // 断言：首行优先，后续重复行失败，同名的失败信息都保留
        assertEquals(Arrays.asList("产品A", "产品B", "产品C", "产品D"), respVO.getCreateNames());
        assertTrue(respVO.getUpdateNames().isEmpty());
        Map<String, String> failureNames = new HashMap<>();
        failureNames.put("产品A", "产品条码[A1]与第1行重复");
        failureNames.put("产品A（第3行）", "产品条码[A1]与第1行重复");
        assertEquals(failureNames, respVO.getFailureNames());
        // 断言：条码按原值保存，保留前导零，重复行不写入
        ArgumentCaptor<ErpProductDO> insertCaptor = ArgumentCaptor.forClass(ErpProductDO.class);
        verify(productMapper, times(4)).insert(insertCaptor.capture());
        assertEquals(Arrays.asList("A1", "0012", "12", " a1 "),
                convertList(insertCaptor.getAllValues(), ErpProductDO::getBarCode));
        verify(productMapper, never()).updateById(any(ErpProductDO.class));
    }

    @Test
    public void testImportProductList_fileBarCodeDuplicate_firstRowFail() {
        // 准备参数：首行分类不存在，第 2 行与首行同名、同条码
        List<ErpProductImportExcelVO> importList = Arrays.asList(
                ErpProductImportExcelVO.builder().name("产品A").barCode("A1").categoryCode("NONE").unitName("个").build(),
                ErpProductImportExcelVO.builder().name("产品A").barCode("A1").categoryCode("FL001").unitName("个").build());

        // 调用
        ErpImportRespVO respVO = productService.importProductList(importList, true);
        // 断言：首行失败也占用条码，两行的失败信息都保留
        Map<String, String> failureNames = new HashMap<>();
        failureNames.put("产品A", "产品分类编码[NONE]不存在");
        failureNames.put("产品A（第2行）", "产品条码[A1]与第1行重复");
        assertEquals(failureNames, respVO.getFailureNames());
        verify(productMapper, never()).insert(any(ErpProductDO.class));
        verify(productMapper, never()).updateById(any(ErpProductDO.class));
    }

    @Test
    public void testImportProductList_existBarCodeDuplicate() {
        // 准备参数
        List<ErpProductImportExcelVO> importList = Arrays.asList(
                ErpProductImportExcelVO.builder().name("产品A").barCode("A1").categoryCode("FL001").unitName("个").build(),
                ErpProductImportExcelVO.builder().name("产品B").barCode("B1").categoryCode("FL001").unitName("个").build());
        // mock 方法（分类、单位存在）
        when(productCategoryService.getProductCategoryByCode("FL001")).thenReturn(new ErpProductCategoryDO().setId(10L));
        when(productUnitService.getProductUnitByName("个")).thenReturn(new ErpProductUnitDO().setId(20L));
        // mock 方法（条码 A1 匹配两个产品，条码 B1 只匹配一个产品）
        when(productMapper.selectListByBarCodes(Collections.singleton("A1"))).thenReturn(Arrays.asList(
                new ErpProductDO().setId(1L).setBarCode("A1"), new ErpProductDO().setId(2L).setBarCode("A1")));
        when(productMapper.selectListByBarCodes(Collections.singleton("B1"))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(3L).setBarCode("B1")));

        // 调用
        ErpImportRespVO respVO = productService.importProductList(importList, true);
        // 断言：多个匹配的行失败，不影响后续行
        assertEquals(Collections.singletonMap("产品A", "产品条码[A1]存在多个产品，请先处理重复条码"),
                respVO.getFailureNames());
        assertEquals(Collections.singletonList("产品B"), respVO.getUpdateNames());
        // 断言：只更新唯一匹配的产品
        ArgumentCaptor<ErpProductDO> updateCaptor = ArgumentCaptor.forClass(ErpProductDO.class);
        verify(productMapper).updateById(updateCaptor.capture());
        assertEquals(3L, updateCaptor.getValue().getId());
        assertEquals("B1", updateCaptor.getValue().getBarCode());
        verify(productMapper, never()).insert(any(ErpProductDO.class));
    }

    @Test
    public void testImportProductList_notUpdateSupport() {
        // 准备参数
        List<ErpProductImportExcelVO> importList = Collections.singletonList(
                ErpProductImportExcelVO.builder().name("产品B").barCode("B1").categoryCode("FL001").unitName("个").build());
        // mock 方法（分类、单位存在，条码已存在）
        when(productCategoryService.getProductCategoryByCode("FL001")).thenReturn(new ErpProductCategoryDO().setId(10L));
        when(productUnitService.getProductUnitByName("个")).thenReturn(new ErpProductUnitDO().setId(20L));
        when(productMapper.selectListByBarCodes(Collections.singleton("B1"))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(2L)));

        // 调用
        ErpImportRespVO respVO = productService.importProductList(importList, false);
        // 断言：不支持更新时，已存在的条码记为失败
        assertEquals(Collections.singletonMap("产品B", "产品条码已存在"), respVO.getFailureNames());
        verify(productMapper, never()).updateById(any(ErpProductDO.class));
        verify(productMapper, never()).insert(any(ErpProductDO.class));
    }

}
