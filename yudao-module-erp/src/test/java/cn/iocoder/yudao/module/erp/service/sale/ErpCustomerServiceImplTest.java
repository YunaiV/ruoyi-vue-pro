package cn.iocoder.yudao.module.erp.service.sale;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.sale.vo.customer.ErpCustomerImportExcelVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpCustomerMapper;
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
 * {@link ErpCustomerServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpCustomerServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpCustomerServiceImpl customerService;

    @Mock
    private ErpCustomerMapper customerMapper;

    @Test
    public void testValidateCustomer_success() {
        // mock 方法（启用的客户）
        ErpCustomerDO customer = new ErpCustomerDO().setId(1L).setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(customerMapper.selectById(1L)).thenReturn(customer);

        // 调用
        ErpCustomerDO result = customerService.validateCustomer(1L);
        // 断言
        assertSame(customer, result);
    }

    @Test
    public void testValidateCustomer_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> customerService.validateCustomer(1L), CUSTOMER_NOT_EXISTS);
    }

    @Test
    public void testValidateCustomer_notEnable() {
        // mock 方法（已禁用的客户）
        when(customerMapper.selectById(1L)).thenReturn(new ErpCustomerDO().setId(1L).setName("芋道")
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> customerService.validateCustomer(1L), CUSTOMER_NOT_ENABLE, "芋道");
    }

    @Test
    public void testGetCustomerList_empty() {
        // 调用
        List<ErpCustomerDO> list = customerService.getCustomerList(Collections.emptySet());
        // 断言：空集合不查库
        assertTrue(list.isEmpty());
        verify(customerMapper, never()).selectByIds(any());
    }

    @Test
    public void testDeleteCustomer_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> customerService.deleteCustomer(1L), CUSTOMER_NOT_EXISTS);
        // 断言：没有删除
        verify(customerMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testImportCustomerList_empty() {
        // 调用，并断言异常
        assertServiceException(() -> customerService.importCustomerList(Collections.emptyList(), true),
                ERP_IMPORT_LIST_IS_EMPTY);
    }

    @Test
    public void testImportCustomerList_updateSupport() {
        // 准备参数：缺名称、新客户、已存在的客户
        List<ErpCustomerImportExcelVO> importList = Arrays.asList(
                ErpCustomerImportExcelVO.builder().contact("张三").build(),
                ErpCustomerImportExcelVO.builder().name(" 客户A ").sort(1).build(),
                ErpCustomerImportExcelVO.builder().name("客户B").sort(2)
                        .status(CommonStatusEnum.DISABLE.getStatus()).build());
        // mock 方法（客户A 不存在，客户B 已存在）
        when(customerMapper.selectByName("客户A")).thenReturn(null);
        when(customerMapper.selectByName("客户B")).thenReturn(new ErpCustomerDO().setId(2L));
        when(customerMapper.selectById(2L)).thenReturn(new ErpCustomerDO().setId(2L));

        // 调用
        ErpImportRespVO respVO = customerService.importCustomerList(importList, true);
        // 断言：单行失败不影响其它行
        assertEquals(Collections.singletonList("客户A"), respVO.getCreateNames());
        assertEquals(Collections.singletonList("客户B"), respVO.getUpdateNames());
        assertEquals(Collections.singletonMap("第1行", "客户名称不能为空"), respVO.getFailureNames());
        // 断言：新建的客户名称去掉首尾空格，状态默认启用
        ArgumentCaptor<ErpCustomerDO> insertCaptor = ArgumentCaptor.forClass(ErpCustomerDO.class);
        verify(customerMapper).insert(insertCaptor.capture());
        assertEquals("客户A", insertCaptor.getValue().getName());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), insertCaptor.getValue().getStatus());
        // 断言：已存在的客户按名称更新
        ArgumentCaptor<ErpCustomerDO> updateCaptor = ArgumentCaptor.forClass(ErpCustomerDO.class);
        verify(customerMapper).updateById(updateCaptor.capture());
        assertEquals(2L, updateCaptor.getValue().getId());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testImportCustomerList_notUpdateSupport() {
        // 准备参数
        List<ErpCustomerImportExcelVO> importList = Collections.singletonList(
                ErpCustomerImportExcelVO.builder().name("客户B").sort(2).build());
        // mock 方法（客户B 已存在）
        when(customerMapper.selectByName("客户B")).thenReturn(new ErpCustomerDO().setId(2L));

        // 调用
        ErpImportRespVO respVO = customerService.importCustomerList(importList, false);
        // 断言：不支持更新时，已存在的客户记为失败
        assertEquals(Collections.singletonMap("客户B", "客户已存在"), respVO.getFailureNames());
        verify(customerMapper, never()).updateById(any(ErpCustomerDO.class));
        verify(customerMapper, never()).insert(any(ErpCustomerDO.class));
    }

}
