package cn.iocoder.yudao.module.erp.service.product;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.category.ErpProductCategoryImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.category.ErpProductCategorySaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductCategoryDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductCategoryMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link ErpProductCategoryServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpProductCategoryServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpProductCategoryServiceImpl productCategoryService;

    @Mock
    private ErpProductCategoryMapper productCategoryMapper;
    @Mock
    private ErpProductService productService;

    @Test
    public void testCreateProductCategory_parentNotExists() {
        // 准备参数
        ErpProductCategorySaveReqVO reqVO = new ErpProductCategorySaveReqVO().setParentId(5L).setName("分类");

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.createProductCategory(reqVO),
                PRODUCT_CATEGORY_PARENT_NOT_EXITS);
        // 断言：没有插入分类
        verify(productCategoryMapper, never()).insert(any(ErpProductCategoryDO.class));
    }

    @Test
    public void testCreateProductCategory_nameDuplicate() {
        // 准备参数
        ErpProductCategorySaveReqVO reqVO = new ErpProductCategorySaveReqVO()
                .setParentId(ErpProductCategoryDO.PARENT_ID_ROOT).setName("分类");
        // mock 方法（根节点下已有同名分类）
        when(productCategoryMapper.selectByParentIdAndName(ErpProductCategoryDO.PARENT_ID_ROOT, "分类"))
                .thenReturn(new ErpProductCategoryDO().setId(9L));

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.createProductCategory(reqVO),
                PRODUCT_CATEGORY_NAME_DUPLICATE);
        // 断言：没有插入分类
        verify(productCategoryMapper, never()).insert(any(ErpProductCategoryDO.class));
    }

    @Test
    public void testUpdateProductCategory_success() {
        // 准备参数
        ErpProductCategorySaveReqVO reqVO = new ErpProductCategorySaveReqVO().setId(1L).setParentId(2L).setName("分类");
        // mock 方法（分类、父分类存在；同名分类就是自己）
        when(productCategoryMapper.selectById(1L)).thenReturn(new ErpProductCategoryDO().setId(1L));
        when(productCategoryMapper.selectById(2L)).thenReturn(new ErpProductCategoryDO().setId(2L)
                .setParentId(ErpProductCategoryDO.PARENT_ID_ROOT));
        when(productCategoryMapper.selectByParentIdAndName(2L, "分类")).thenReturn(new ErpProductCategoryDO().setId(1L));

        // 调用
        productCategoryService.updateProductCategory(reqVO);
        // 断言
        ArgumentCaptor<ErpProductCategoryDO> updateCaptor = ArgumentCaptor.forClass(ErpProductCategoryDO.class);
        verify(productCategoryMapper).updateById(updateCaptor.capture());
        assertEquals(1L, updateCaptor.getValue().getId());
        assertEquals(2L, updateCaptor.getValue().getParentId());
    }

    @Test
    public void testUpdateProductCategory_parentIsSelf() {
        // 准备参数
        ErpProductCategorySaveReqVO reqVO = new ErpProductCategorySaveReqVO().setId(1L).setParentId(1L).setName("分类");
        // mock 方法（分类存在）
        when(productCategoryMapper.selectById(1L)).thenReturn(new ErpProductCategoryDO().setId(1L));

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.updateProductCategory(reqVO), PRODUCT_CATEGORY_PARENT_ERROR);
    }

    @Test
    public void testUpdateProductCategory_parentIsChild() {
        // 准备参数：把分类 1 的父分类改成它的孙分类 3
        ErpProductCategorySaveReqVO reqVO = new ErpProductCategorySaveReqVO().setId(1L).setParentId(3L).setName("分类");
        // mock 方法（分类 3 的父分类是 2，分类 2 的父分类是 1）
        when(productCategoryMapper.selectById(1L)).thenReturn(new ErpProductCategoryDO().setId(1L));
        when(productCategoryMapper.selectById(3L)).thenReturn(new ErpProductCategoryDO().setId(3L).setParentId(2L));
        when(productCategoryMapper.selectById(2L)).thenReturn(new ErpProductCategoryDO().setId(2L).setParentId(1L));

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.updateProductCategory(reqVO),
                PRODUCT_CATEGORY_PARENT_IS_CHILD);
        // 断言：分类不更新
        verify(productCategoryMapper, never()).updateById(any(ErpProductCategoryDO.class));
    }

    @Test
    public void testUpdateProductCategory_nameDuplicate() {
        // 准备参数
        ErpProductCategorySaveReqVO reqVO = new ErpProductCategorySaveReqVO().setId(1L)
                .setParentId(ErpProductCategoryDO.PARENT_ID_ROOT).setName("分类");
        // mock 方法（分类存在；根节点下的同名分类是另一条）
        when(productCategoryMapper.selectById(1L)).thenReturn(new ErpProductCategoryDO().setId(1L));
        when(productCategoryMapper.selectByParentIdAndName(ErpProductCategoryDO.PARENT_ID_ROOT, "分类"))
                .thenReturn(new ErpProductCategoryDO().setId(9L));

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.updateProductCategory(reqVO),
                PRODUCT_CATEGORY_NAME_DUPLICATE);
    }

    @Test
    public void testDeleteProductCategory_success() {
        // mock 方法（分类存在，没有子分类和产品）
        when(productCategoryMapper.selectById(1L)).thenReturn(new ErpProductCategoryDO().setId(1L));
        when(productCategoryMapper.selectCountByParentId(1L)).thenReturn(0L);

        // 调用
        productCategoryService.deleteProductCategory(1L);
        // 断言
        verify(productCategoryMapper).deleteById(1L);
    }

    @Test
    public void testDeleteProductCategory_existsChildren() {
        // mock 方法（分类存在子分类）
        when(productCategoryMapper.selectById(1L)).thenReturn(new ErpProductCategoryDO().setId(1L));
        when(productCategoryMapper.selectCountByParentId(1L)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.deleteProductCategory(1L), PRODUCT_CATEGORY_EXITS_CHILDREN);
        // 断言：分类未删除
        verify(productCategoryMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testDeleteProductCategory_existsProduct() {
        // mock 方法（分类下存在产品）
        when(productCategoryMapper.selectById(1L)).thenReturn(new ErpProductCategoryDO().setId(1L));
        when(productCategoryMapper.selectCountByParentId(1L)).thenReturn(0L);
        when(productService.getProductCountByCategoryId(1L)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.deleteProductCategory(1L), PRODUCT_CATEGORY_EXITS_PRODUCT);
        // 断言：分类未删除
        verify(productCategoryMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testImportProductCategoryList() {
        // 准备参数：根分类可创建；父分类编码不存在的失败
        List<ErpProductCategoryImportExcelVO> importList = Arrays.asList(
                ErpProductCategoryImportExcelVO.builder().name("分类A").code("FL001").sort(1).build(),
                ErpProductCategoryImportExcelVO.builder().name("分类B").code("FL002").parentCode("NONE").sort(2).build());
        // mock 方法（编码 FL001 未被占用，根节点下没有同名分类，父分类编码 NONE 不存在）
        when(productCategoryMapper.selectByCode("FL001")).thenReturn(null);
        when(productCategoryMapper.selectByCode("NONE")).thenReturn(null);
        when(productCategoryMapper.selectByParentIdAndName(ErpProductCategoryDO.PARENT_ID_ROOT, "分类A")).thenReturn(null);

        // 调用
        ErpImportRespVO respVO = productCategoryService.importProductCategoryList(importList, false);
        // 断言
        assertEquals(Collections.singletonList("分类A"), respVO.getCreateNames());
        assertEquals(Collections.singletonMap("分类B", "父分类编码[NONE]不存在"), respVO.getFailureNames());
        // 断言：父分类编码为空时挂在根节点下，状态默认启用
        ArgumentCaptor<ErpProductCategoryDO> insertCaptor = ArgumentCaptor.forClass(ErpProductCategoryDO.class);
        verify(productCategoryMapper).insert(insertCaptor.capture());
        assertEquals("FL001", insertCaptor.getValue().getCode());
        assertEquals(ErpProductCategoryDO.PARENT_ID_ROOT, insertCaptor.getValue().getParentId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), insertCaptor.getValue().getStatus());
    }

    @Test
    public void testInjectProductCategoryMapper_mallEnabled() {
        // mock 方法（ERP 分类）
        ErpProductCategoryDO category = new ErpProductCategoryDO().setId(1L);
        when(productCategoryMapper.selectById(1L)).thenReturn(category);

        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            // 调用：同时启用商城时，容器里有名为 productCategoryMapper 的商城 ProductCategoryMapper
            context.registerBean("productCategoryMapper", Object.class, Object::new);
            context.registerBean(ErpProductCategoryMapper.class, () -> productCategoryMapper);
            context.registerBean(ErpProductService.class, () -> productService);
            context.registerBean(ErpProductCategoryServiceImpl.class);
            context.refresh();
            // 断言：@Resource 按字段名注入时取到的是 ERP 的 Mapper
            assertSame(category, context.getBean(ErpProductCategoryService.class).getProductCategory(1L));
        }
    }

}
