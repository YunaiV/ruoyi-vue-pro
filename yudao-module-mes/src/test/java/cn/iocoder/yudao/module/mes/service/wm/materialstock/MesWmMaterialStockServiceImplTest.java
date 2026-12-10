package cn.iocoder.yudao.module.mes.service.wm.materialstock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.materialstock.vo.MesWmMaterialStockPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.materialstock.MesWmMaterialStockDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.materialstock.MesWmMaterialStockMapper;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemTypeService;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseAreaService;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_MATERIAL_STOCK_INSUFFICIENT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmMaterialStockServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(MesWmMaterialStockServiceImpl.class)
public class MesWmMaterialStockServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesWmMaterialStockServiceImpl materialStockService;

    @Resource
    private MesWmMaterialStockMapper materialStockMapper;

    @MockitoBean
    private MesMdItemService itemService;
    @MockitoBean
    private MesMdItemTypeService itemTypeService;
    @MockitoBean
    private MesWmWarehouseAreaService areaService;
    @MockitoBean
    private MesWmWarehouseService warehouseService;

    @Test
    public void testGetMaterialStockPage_virtualFilterOnly() {
        // mock 数据：虚拟仓库存 + 普通仓库存
        Long virtualWarehouseId = 100L;
        Long normalWarehouseId = 200L;
        MesWmMaterialStockDO virtualStock = createMaterialStockPojo(o -> o.setWarehouseId(virtualWarehouseId));
        MesWmMaterialStockDO normalStock = createMaterialStockPojo(o -> o.setWarehouseId(normalWarehouseId));
        materialStockMapper.insert(virtualStock);
        materialStockMapper.insert(normalStock);
        // mock 方法（虚拟仓）
        mockVirtualWarehouse(virtualWarehouseId);
        // 准备参数：只看虚拟仓
        MesWmMaterialStockPageReqVO reqVO = new MesWmMaterialStockPageReqVO();
        reqVO.setVirtualFilter(MesWmMaterialStockPageReqVO.VIRTUAL_FILTER_ONLY);

        // 调用
        PageResult<MesWmMaterialStockDO> result = materialStockService.getMaterialStockPage(reqVO);
        // 断言：只返回虚拟仓库存，且 total 与列表一致
        assertEquals(1, result.getTotal());
        assertEquals(1, result.getList().size());
        assertEquals(virtualStock.getId(), result.getList().get(0).getId());
    }

    @Test
    public void testGetMaterialStockPage_virtualFilterExclude() {
        // mock 数据：虚拟仓库存 + 普通仓库存
        Long virtualWarehouseId = 100L;
        Long normalWarehouseId = 200L;
        MesWmMaterialStockDO virtualStock = createMaterialStockPojo(o -> o.setWarehouseId(virtualWarehouseId));
        MesWmMaterialStockDO normalStock = createMaterialStockPojo(o -> o.setWarehouseId(normalWarehouseId));
        materialStockMapper.insert(virtualStock);
        materialStockMapper.insert(normalStock);
        // mock 方法（虚拟仓）
        mockVirtualWarehouse(virtualWarehouseId);
        // 准备参数：排除虚拟仓
        MesWmMaterialStockPageReqVO reqVO = new MesWmMaterialStockPageReqVO();
        reqVO.setVirtualFilter(MesWmMaterialStockPageReqVO.VIRTUAL_FILTER_EXCLUDE);

        // 调用
        PageResult<MesWmMaterialStockDO> result = materialStockService.getMaterialStockPage(reqVO);
        // 断言：只返回普通仓库存，且 total 与列表一致
        assertEquals(1, result.getTotal());
        assertEquals(1, result.getList().size());
        assertEquals(normalStock.getId(), result.getList().get(0).getId());
    }

    @Test
    public void testUpdateMaterialStockQuantityIncr_increase() {
        // mock 数据（两条台账行，数量都是 10）
        MesWmMaterialStockDO stock = createMaterialStockPojo(o -> {});
        MesWmMaterialStockDO otherStock = createMaterialStockPojo(o -> {});
        materialStockMapper.insert(stock);
        materialStockMapper.insert(otherStock);

        // 调用
        materialStockService.updateMaterialStockQuantityIncr(stock.getId(), new BigDecimal("5.5"), true);
        // 断言：只有指定的台账行增加
        assertStockQuantity("15.5", stock.getId());
        assertStockQuantity("10", otherStock.getId());
    }

    @Test
    public void testUpdateMaterialStockQuantityIncr_decreaseToZero() {
        // mock 数据（两条台账行，数量都是 10）
        MesWmMaterialStockDO stock = createMaterialStockPojo(o -> {});
        MesWmMaterialStockDO otherStock = createMaterialStockPojo(o -> {});
        materialStockMapper.insert(stock);
        materialStockMapper.insert(otherStock);

        // 调用：扣减数量正好等于库存
        materialStockService.updateMaterialStockQuantityIncr(stock.getId(), new BigDecimal("-10"), true);
        // 断言：正好扣到 0，别的台账行不变
        assertStockQuantity("0", stock.getId());
        assertStockQuantity("10", otherStock.getId());
    }

    @Test
    public void testUpdateMaterialStockQuantityIncr_insufficient() {
        // mock 数据（要扣减的台账行数量 10；另一条台账行数量充足）
        MesWmMaterialStockDO stock = createMaterialStockPojo(o -> {});
        MesWmMaterialStockDO otherStock = createMaterialStockPojo(o -> o.setQuantity(new BigDecimal("100")));
        materialStockMapper.insert(stock);
        materialStockMapper.insert(otherStock);

        // 调用，并断言异常：扣减数量只比库存多 0.01
        assertServiceException(() -> materialStockService.updateMaterialStockQuantityIncr(
                stock.getId(), new BigDecimal("-10.01"), true), WM_MATERIAL_STOCK_INSUFFICIENT);
        // 断言：两条台账行的数量都不变
        assertStockQuantity("10", stock.getId());
        assertStockQuantity("100", otherStock.getId());
    }

    @Test
    public void testUpdateMaterialStockQuantityIncr_allowNegative() {
        // mock 数据（两条台账行，数量都是 10）
        MesWmMaterialStockDO stock = createMaterialStockPojo(o -> {});
        MesWmMaterialStockDO otherStock = createMaterialStockPojo(o -> {});
        materialStockMapper.insert(stock);
        materialStockMapper.insert(otherStock);

        // 调用：扣减数量比库存多 0.01，但明确不校验库存充足
        materialStockService.updateMaterialStockQuantityIncr(stock.getId(), new BigDecimal("-10.01"), false);
        // 断言：库存扣成负数，别的台账行不变
        assertStockQuantity("-0.01", stock.getId());
        assertStockQuantity("10", otherStock.getId());
    }

    private void assertStockQuantity(String expected, Long stockId) {
        assertEquals(0, new BigDecimal(expected).compareTo(materialStockMapper.selectById(stockId).getQuantity()));
    }

    private MesWmMaterialStockDO createMaterialStockPojo(Consumer<MesWmMaterialStockDO> consumer) {
        return randomPojo(MesWmMaterialStockDO.class, o -> {
            o.setQuantity(new BigDecimal("10.00"));
            o.setReceiptTime(LocalDateTime.of(2026, 1, 1, 0, 0));
            o.setFrozen(false);
            o.setDeleted(false);
            consumer.accept(o);
        });
    }

    private void mockVirtualWarehouse(Long virtualWarehouseId) {
        MesWmWarehouseDO virtualWarehouse = new MesWmWarehouseDO();
        virtualWarehouse.setId(virtualWarehouseId);
        when(warehouseService.getWarehouseByCode(MesWmWarehouseDO.WIP_VIRTUAL_WAREHOUSE))
                .thenReturn(virtualWarehouse);
    }

}
