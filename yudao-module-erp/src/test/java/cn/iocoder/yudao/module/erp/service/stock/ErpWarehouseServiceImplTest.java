package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.warehouse.ErpWarehouseImportExcelVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpWarehouseMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link ErpWarehouseServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpWarehouseServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpWarehouseServiceImpl warehouseService;

    @Mock
    private ErpWarehouseMapper warehouseMapper;

    @Test
    public void testValidateWarehouseList_success() {
        // mock 方法（启用的仓库）
        List<ErpWarehouseDO> warehouses = Collections.singletonList(
                new ErpWarehouseDO().setId(1L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(warehouseMapper.selectByIds(Collections.singleton(1L))).thenReturn(warehouses);

        // 调用
        List<ErpWarehouseDO> result = warehouseService.validateWarehouseList(Collections.singleton(1L));
        // 断言
        assertEquals(warehouses, result);
    }

    @Test
    public void testValidateWarehouseList_empty() {
        // 调用
        List<ErpWarehouseDO> result = warehouseService.validateWarehouseList(Collections.emptyList());
        // 断言：空编号不查询
        assertTrue(result.isEmpty());
        verify(warehouseMapper, never()).selectByIds(any());
    }

    @Test
    public void testValidateWarehouseList_notExists() {
        // mock 方法（只查到仓库 1）
        when(warehouseMapper.selectByIds(Arrays.asList(1L, 2L))).thenReturn(Collections.singletonList(
                new ErpWarehouseDO().setId(1L).setStatus(CommonStatusEnum.ENABLE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> warehouseService.validateWarehouseList(Arrays.asList(1L, 2L)),
                WAREHOUSE_NOT_EXISTS);
    }

    @Test
    public void testValidateWarehouseList_notEnable() {
        // mock 方法（已禁用的仓库）
        when(warehouseMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpWarehouseDO().setId(1L).setName("一号仓").setStatus(CommonStatusEnum.DISABLE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> warehouseService.validateWarehouseList(Collections.singletonList(1L)),
                WAREHOUSE_NOT_ENABLE, "一号仓");
    }

    @Test
    public void testUpdateWarehouseDefaultStatus_enable() {
        // mock 方法（仓库 1 存在，当前默认仓库是 2）
        when(warehouseMapper.selectById(1L)).thenReturn(new ErpWarehouseDO().setId(1L));
        when(warehouseMapper.selectByDefaultStatus()).thenReturn(new ErpWarehouseDO().setId(2L).setDefaultStatus(true));

        // 调用
        warehouseService.updateWarehouseDefaultStatus(1L, true);
        // 断言：先取消原默认仓库，再把仓库 1 设为默认
        ArgumentCaptor<ErpWarehouseDO> updateCaptor = ArgumentCaptor.forClass(ErpWarehouseDO.class);
        verify(warehouseMapper, times(2)).updateById(updateCaptor.capture());
        List<ErpWarehouseDO> updates = updateCaptor.getAllValues();
        assertEquals(Arrays.asList(2L, 1L), convertList(updates, ErpWarehouseDO::getId));
        assertEquals(Arrays.asList(false, true), convertList(updates, ErpWarehouseDO::getDefaultStatus));
    }

    @Test
    public void testUpdateWarehouseDefaultStatus_disable() {
        // mock 方法（仓库 1 存在）
        when(warehouseMapper.selectById(1L)).thenReturn(new ErpWarehouseDO().setId(1L));

        // 调用
        warehouseService.updateWarehouseDefaultStatus(1L, false);
        // 断言：只更新仓库 1，不影响其它仓库
        verify(warehouseMapper, never()).selectByDefaultStatus();
        ArgumentCaptor<ErpWarehouseDO> updateCaptor = ArgumentCaptor.forClass(ErpWarehouseDO.class);
        verify(warehouseMapper).updateById(updateCaptor.capture());
        assertEquals(1L, updateCaptor.getValue().getId());
        assertEquals(false, updateCaptor.getValue().getDefaultStatus());
    }

    @Test
    public void testUpdateWarehouseDefaultStatus_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> warehouseService.updateWarehouseDefaultStatus(1L, true), WAREHOUSE_NOT_EXISTS);
    }

    @Test
    public void testImportWarehouseList() {
        // 准备参数：缺名称、新仓库、已存在的仓库
        List<ErpWarehouseImportExcelVO> importList = Arrays.asList(
                ErpWarehouseImportExcelVO.builder().address("地址").build(),
                ErpWarehouseImportExcelVO.builder().name(" 一号仓 ").sort(1L).build(),
                ErpWarehouseImportExcelVO.builder().name("二号仓").sort(2L).build());
        // mock 方法（一号仓不存在，二号仓已存在）
        when(warehouseMapper.selectByName("一号仓")).thenReturn(null);
        when(warehouseMapper.selectByName("二号仓")).thenReturn(new ErpWarehouseDO().setId(2L));

        // 调用
        ErpImportRespVO respVO = warehouseService.importWarehouseList(importList, false);
        // 断言：单行失败不影响其它行
        assertEquals(Collections.singletonList("一号仓"), respVO.getCreateNames());
        assertTrue(respVO.getUpdateNames().isEmpty());
        assertEquals("仓库名称不能为空", respVO.getFailureNames().get("第1行"));
        assertEquals("仓库已存在", respVO.getFailureNames().get("二号仓"));
        // 断言：新建的仓库名称去掉首尾空格，状态默认启用
        ArgumentCaptor<ErpWarehouseDO> insertCaptor = ArgumentCaptor.forClass(ErpWarehouseDO.class);
        verify(warehouseMapper).insert(insertCaptor.capture());
        assertEquals("一号仓", insertCaptor.getValue().getName());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), insertCaptor.getValue().getStatus());
    }

}
