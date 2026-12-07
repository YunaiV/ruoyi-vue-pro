package cn.iocoder.yudao.module.erp.service.product;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.unit.ErpProductUnitSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductUnitMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link ErpProductUnitServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpProductUnitServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpProductUnitServiceImpl productUnitService;

    @Mock
    private ErpProductUnitMapper productUnitMapper;
    @Mock
    private ErpProductService productService;

    @Test
    public void testCreateProductUnit_nameDuplicate() {
        // mock 方法（已有同名单位）
        when(productUnitMapper.selectByName("个")).thenReturn(new ErpProductUnitDO().setId(9L).setName("个"));

        // 调用，并断言异常
        assertServiceException(() -> productUnitService.createProductUnit(new ErpProductUnitSaveReqVO().setName("个")),
                PRODUCT_UNIT_NAME_DUPLICATE);
        // 断言：没有插入单位
        verify(productUnitMapper, never()).insert(any(ErpProductUnitDO.class));
    }

    @Test
    public void testUpdateProductUnit_success() {
        // mock 方法（单位存在；同名单位就是自己）
        when(productUnitMapper.selectById(1L)).thenReturn(new ErpProductUnitDO().setId(1L));
        when(productUnitMapper.selectByName("个")).thenReturn(new ErpProductUnitDO().setId(1L).setName("个"));

        // 调用
        productUnitService.updateProductUnit(new ErpProductUnitSaveReqVO().setId(1L).setName("个"));
        // 断言
        ArgumentCaptor<ErpProductUnitDO> updateCaptor = ArgumentCaptor.forClass(ErpProductUnitDO.class);
        verify(productUnitMapper).updateById(updateCaptor.capture());
        assertEquals(1L, updateCaptor.getValue().getId());
        assertEquals("个", updateCaptor.getValue().getName());
    }

    @Test
    public void testUpdateProductUnit_nameDuplicate() {
        // mock 方法（单位存在；同名单位是另一条）
        when(productUnitMapper.selectById(1L)).thenReturn(new ErpProductUnitDO().setId(1L));
        when(productUnitMapper.selectByName("个")).thenReturn(new ErpProductUnitDO().setId(9L).setName("个"));

        // 调用，并断言异常
        assertServiceException(() -> productUnitService.updateProductUnit(
                new ErpProductUnitSaveReqVO().setId(1L).setName("个")), PRODUCT_UNIT_NAME_DUPLICATE);
        // 断言：单位不更新
        verify(productUnitMapper, never()).updateById(any(ErpProductUnitDO.class));
    }

    @Test
    public void testDeleteProductUnit_success() {
        // mock 方法（单位存在，没有产品使用）
        when(productUnitMapper.selectById(1L)).thenReturn(new ErpProductUnitDO().setId(1L));

        // 调用
        productUnitService.deleteProductUnit(1L);
        // 断言
        verify(productUnitMapper).deleteById(1L);
    }

    @Test
    public void testDeleteProductUnit_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> productUnitService.deleteProductUnit(1L), PRODUCT_UNIT_NOT_EXISTS);
    }

    @Test
    public void testDeleteProductUnit_existsProduct() {
        // mock 方法（单位被产品使用）
        when(productUnitMapper.selectById(1L)).thenReturn(new ErpProductUnitDO().setId(1L));
        when(productService.getProductCountByUnitId(1L)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> productUnitService.deleteProductUnit(1L), PRODUCT_UNIT_EXITS_PRODUCT);
        // 断言：单位未删除
        verify(productUnitMapper, never()).deleteById(any(Long.class));
    }

}
