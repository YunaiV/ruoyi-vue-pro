package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierImportExcelVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpSupplierMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link ErpSupplierServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpSupplierServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpSupplierServiceImpl supplierService;

    @Mock
    private ErpSupplierMapper supplierMapper;

    @Test
    public void testValidateSupplier_success() {
        // mock 方法（启用的供应商）
        ErpSupplierDO supplier = new ErpSupplierDO().setId(1L).setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(supplierMapper.selectById(1L)).thenReturn(supplier);

        // 调用
        ErpSupplierDO result = supplierService.validateSupplier(1L);
        // 断言
        assertSame(supplier, result);
    }

    @Test
    public void testValidateSupplier_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> supplierService.validateSupplier(1L), SUPPLIER_NOT_EXISTS);
    }

    @Test
    public void testValidateSupplier_notEnable() {
        // mock 方法（已禁用的供应商）
        when(supplierMapper.selectById(1L)).thenReturn(new ErpSupplierDO().setId(1L).setName("芋道")
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> supplierService.validateSupplier(1L), SUPPLIER_NOT_ENABLE, "芋道");
    }

    @Test
    public void testGetSupplierList_empty() {
        // 调用
        List<ErpSupplierDO> list = supplierService.getSupplierList(Collections.emptySet());
        // 断言：空集合不查库
        assertTrue(list.isEmpty());
        verify(supplierMapper, never()).selectByIds(any());
    }

    @Test
    public void testDeleteSupplier_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> supplierService.deleteSupplier(1L), SUPPLIER_NOT_EXISTS);
        // 断言：没有删除
        verify(supplierMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testImportSupplierList_empty() {
        // 调用，并断言异常
        assertServiceException(() -> supplierService.importSupplierList(Collections.emptyList(), true),
                ERP_IMPORT_LIST_IS_EMPTY);
    }

    @Test
    public void testImportSupplierList_updateSupport() {
        // 准备参数：缺名称、新供应商、已存在的供应商
        List<ErpSupplierImportExcelVO> importList = Arrays.asList(
                ErpSupplierImportExcelVO.builder().contact("张三").build(),
                ErpSupplierImportExcelVO.builder().name(" 供应商A ").sort(1).build(),
                ErpSupplierImportExcelVO.builder().name("供应商B").sort(2)
                        .status(CommonStatusEnum.DISABLE.getStatus()).build());
        // mock 方法（供应商A 不存在，供应商B 已存在）
        when(supplierMapper.selectByName("供应商A")).thenReturn(null);
        when(supplierMapper.selectByName("供应商B")).thenReturn(new ErpSupplierDO().setId(2L));
        when(supplierMapper.selectById(2L)).thenReturn(new ErpSupplierDO().setId(2L));

        // 调用
        ErpImportRespVO respVO = supplierService.importSupplierList(importList, true);
        // 断言：单行失败不影响其它行
        assertEquals(Collections.singletonList("供应商A"), respVO.getCreateNames());
        assertEquals(Collections.singletonList("供应商B"), respVO.getUpdateNames());
        assertEquals(Collections.singletonMap("第1行", "供应商名称不能为空"), respVO.getFailureNames());
        // 断言：新建的供应商名称去掉首尾空格，状态默认启用
        ArgumentCaptor<ErpSupplierDO> insertCaptor = ArgumentCaptor.forClass(ErpSupplierDO.class);
        verify(supplierMapper).insert(insertCaptor.capture());
        assertEquals("供应商A", insertCaptor.getValue().getName());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), insertCaptor.getValue().getStatus());
        // 断言：已存在的供应商按名称更新
        ArgumentCaptor<ErpSupplierDO> updateCaptor = ArgumentCaptor.forClass(ErpSupplierDO.class);
        verify(supplierMapper).updateById(updateCaptor.capture());
        assertEquals(2L, updateCaptor.getValue().getId());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testImportSupplierList_notUpdateSupport() {
        // 准备参数
        List<ErpSupplierImportExcelVO> importList = Collections.singletonList(
                ErpSupplierImportExcelVO.builder().name("供应商B").sort(2).build());
        // mock 方法（供应商B 已存在）
        when(supplierMapper.selectByName("供应商B")).thenReturn(new ErpSupplierDO().setId(2L));

        // 调用
        ErpImportRespVO respVO = supplierService.importSupplierList(importList, false);
        // 断言：不支持更新时，已存在的供应商记为失败
        assertEquals(Collections.singletonMap("供应商B", "供应商已存在"), respVO.getFailureNames());
        verify(supplierMapper, never()).updateById(any(ErpSupplierDO.class));
        verify(supplierMapper, never()).insert(any(ErpSupplierDO.class));
    }

}
