package cn.iocoder.yudao.module.mes.service.wm.transaction;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.materialstock.MesWmMaterialStockDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transaction.MesWmTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseAreaDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseLocationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.materialstock.MesWmMaterialStockMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.transaction.MesWmTransactionMapper;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransactionTypeEnum;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemTypeService;
import cn.iocoder.yudao.module.mes.service.wm.batch.MesWmBatchService;
import cn.iocoder.yudao.module.mes.service.wm.materialstock.MesWmMaterialStockServiceImpl;
import cn.iocoder.yudao.module.mes.service.wm.transaction.bo.MesWmTransactionSaveReqBO;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseAreaService;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseLocationService;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmTransactionServiceImpl} 的单元测试类
 *
 * 流水和库存台账是一起写的，所以库存台账 Service 也用真实实现，两张表都落库后回查
 *
 * @author 芋道源码
 */
@Import({MesWmTransactionServiceImpl.class, MesWmMaterialStockServiceImpl.class})
public class MesWmTransactionServiceImplTest extends BaseDbUnitTest {

    /**
     * 物料编号
     */
    private static final Long ITEM_ID = 2L;
    /**
     * 物料分类编号
     */
    private static final Long ITEM_TYPE_ID = 7L;
    /**
     * 仓库编号
     */
    private static final Long WAREHOUSE_ID = 10L;
    /**
     * 库区编号
     */
    private static final Long LOCATION_ID = 20L;
    /**
     * 库位编号
     */
    private static final Long AREA_ID = 30L;

    @Resource
    private MesWmTransactionServiceImpl transactionService;

    @Resource
    private MesWmTransactionMapper transactionMapper;
    @Resource
    private MesWmMaterialStockMapper materialStockMapper;

    @MockitoBean
    private MesWmBatchService batchService;
    @MockitoBean
    private MesMdItemService itemService;
    @MockitoBean
    private MesMdItemTypeService itemTypeService;
    @MockitoBean
    private MesWmWarehouseService warehouseService;
    @MockitoBean
    private MesWmWarehouseLocationService locationService;
    @MockitoBean
    private MesWmWarehouseAreaService areaService;

    @Test
    public void testCreateTransaction_inbound() {
        // 准备参数
        BigDecimal quantity = new BigDecimal("5");
        MesWmTransactionSaveReqBO reqBO = createReqBO(MesWmTransactionTypeEnum.IN.getType(), quantity);
        // mock 数据（同维度已有台账行 10；另一个库位上有别的物料的台账行 10）
        MesWmMaterialStockDO stock = insertMaterialStock(ITEM_ID, AREA_ID, new BigDecimal("10"), false);
        MesWmMaterialStockDO otherStock = insertMaterialStock(3L, 31L, new BigDecimal("10"), false);
        // mock 方法（物料不启用批次管理；仓库、库区、库位都未冻结）
        mockItem(false);
        mockWarehouse(false);
        mockLocation();
        mockArea(null);
        LocalDateTime startTime = LocalDateTime.now();

        // 调用
        Long transactionId = transactionService.createTransaction(reqBO);
        // 断言：台账行增加 5，别的台账行不变，没有新建台账行
        assertStockQuantity("15", stock.getId());
        assertStockQuantity("10", otherStock.getId());
        assertEquals(2, materialStockMapper.selectCount());
        // 断言：流水记录了类型、数量、库存维度、来源单据和台账行
        assertEquals(1, transactionMapper.selectCount());
        MesWmTransactionDO transaction = transactionMapper.selectById(transactionId);
        assertEquals(MesWmTransactionTypeEnum.IN.getType(), transaction.getType());
        assertEquals(0, quantity.compareTo(transaction.getQuantity()));
        assertEquals(ITEM_ID, transaction.getItemId());
        assertNull(transaction.getBatchId());
        assertEquals(WAREHOUSE_ID, transaction.getWarehouseId());
        assertEquals(LOCATION_ID, transaction.getLocationId());
        assertEquals(AREA_ID, transaction.getAreaId());
        assertEquals(stock.getId(), transaction.getMaterialStockId());
        assertEquals(1, transaction.getBizType());
        assertEquals(1000L, transaction.getBizId());
        assertEquals("BIZ001", transaction.getBizCode());
        assertEquals(1001L, transaction.getBizLineId());
        assertNotNull(transaction.getTransactionTime());
        assertFalse(transaction.getTransactionTime().isBefore(startTime.truncatedTo(ChronoUnit.SECONDS)));
        assertFalse(transaction.getTransactionTime().isAfter(LocalDateTime.now().plusSeconds(1)));
    }

    @Test
    public void testCreateTransaction_inboundCreateMaterialStock() {
        // 准备参数
        BigDecimal quantity = new BigDecimal("5");
        MesWmTransactionSaveReqBO reqBO = createReqBO(MesWmTransactionTypeEnum.IN.getType(), quantity);
        // mock 方法（物料不启用批次管理；仓库、库区、库位都未冻结；该维度还没有台账行）
        mockItem(false);
        mockWarehouse(false);
        mockLocation();
        mockArea(null);

        // 调用
        Long transactionId = transactionService.createTransaction(reqBO);
        // 断言：按库存维度新建了一条台账行，数量就是本次入库数量
        List<MesWmMaterialStockDO> stocks = materialStockMapper.selectList();
        assertEquals(1, stocks.size());
        MesWmMaterialStockDO stock = stocks.get(0);
        assertEquals(ITEM_ID, stock.getItemId());
        assertEquals(ITEM_TYPE_ID, stock.getItemTypeId());
        assertEquals(WAREHOUSE_ID, stock.getWarehouseId());
        assertEquals(LOCATION_ID, stock.getLocationId());
        assertEquals(AREA_ID, stock.getAreaId());
        assertNull(stock.getBatchId());
        assertEquals(0, quantity.compareTo(stock.getQuantity()));
        assertFalse(stock.getFrozen());
        // 断言：流水挂在新建的台账行上
        assertEquals(1, transactionMapper.selectCount());
        assertEquals(stock.getId(), transactionMapper.selectById(transactionId).getMaterialStockId());
    }

    @Test
    public void testCreateTransaction_inboundItemMixingNotAllowed() {
        // 准备参数
        MesWmTransactionSaveReqBO reqBO = createReqBO(MesWmTransactionTypeEnum.IN.getType(), BigDecimal.ONE);
        // mock 数据（库位上已有别的物料）
        MesWmMaterialStockDO otherStock = insertMaterialStock(3L, AREA_ID, new BigDecimal("10"), false);
        // mock 方法（物料不启用批次管理；库位不允许物料混放）
        mockItem(false);
        mockArea(false);

        // 调用，并断言异常
        assertServiceException(() -> transactionService.createTransaction(reqBO),
                WM_MATERIAL_STOCK_AREA_ITEM_MIXING_NOT_ALLOWED, "库位C");
        // 断言：没有新建台账行，原台账行不变，也没有写流水
        assertEquals(1, materialStockMapper.selectCount());
        assertStockQuantity("10", otherStock.getId());
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testCreateTransaction_outbound() {
        // 准备参数：出库数量正好等于库存
        BigDecimal quantity = new BigDecimal("-10");
        MesWmTransactionSaveReqBO reqBO = createReqBO(MesWmTransactionTypeEnum.OUT.getType(), quantity);
        // mock 数据（同维度台账行 10）
        MesWmMaterialStockDO stock = insertMaterialStock(ITEM_ID, AREA_ID, new BigDecimal("10"), false);
        // mock 方法（仓库、库区、库位都未冻结）
        mockWarehouse(false);
        mockLocation();
        mockArea(null);

        // 调用
        Long transactionId = transactionService.createTransaction(reqBO);
        // 断言：库存扣到 0，流水记录负数数量
        assertStockQuantity("0", stock.getId());
        assertEquals(1, transactionMapper.selectCount());
        MesWmTransactionDO transaction = transactionMapper.selectById(transactionId);
        assertEquals(MesWmTransactionTypeEnum.OUT.getType(), transaction.getType());
        assertEquals(0, quantity.compareTo(transaction.getQuantity()));
        assertEquals(stock.getId(), transaction.getMaterialStockId());
        // 断言：出库不查物料批次配置
        verifyNoInteractions(itemService);
    }

    @Test
    public void testCreateTransaction_outboundInsufficient() {
        // 准备参数：出库数量比库存多 1，默认校验库存充足
        MesWmTransactionSaveReqBO reqBO = createReqBO(MesWmTransactionTypeEnum.OUT.getType(), new BigDecimal("-3"));
        // mock 数据（同维度台账行 2）
        MesWmMaterialStockDO stock = insertMaterialStock(ITEM_ID, AREA_ID, new BigDecimal("2"), false);
        // mock 方法（仓库、库区、库位都未冻结）
        mockWarehouse(false);
        mockLocation();
        mockArea(null);

        // 调用，并断言异常
        assertServiceException(() -> transactionService.createTransaction(reqBO), WM_MATERIAL_STOCK_INSUFFICIENT);
        // 断言：库存不变，也没有写流水
        assertStockQuantity("2", stock.getId());
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testCreateTransaction_outboundAllowNegative() {
        // 准备参数：出库数量比库存多 1，且不校验库存充足（线边库场景）
        BigDecimal quantity = new BigDecimal("-3");
        MesWmTransactionSaveReqBO reqBO = createReqBO(MesWmTransactionTypeEnum.OUT.getType(), quantity)
                .setCheckFlag(false);
        // mock 数据（同维度台账行 2）
        MesWmMaterialStockDO stock = insertMaterialStock(ITEM_ID, AREA_ID, new BigDecimal("2"), false);
        // mock 方法（仓库、库区、库位都未冻结）
        mockWarehouse(false);
        mockLocation();
        mockArea(null);

        // 调用
        Long transactionId = transactionService.createTransaction(reqBO);
        // 断言：库存扣成负数，流水照常写入
        assertStockQuantity("-1", stock.getId());
        assertEquals(1, transactionMapper.selectCount());
        assertEquals(0, quantity.compareTo(transactionMapper.selectById(transactionId).getQuantity()));
    }

    @Test
    public void testCreateTransaction_quantitySignMismatch() {
        // 准备参数：出库事务传了正数
        MesWmTransactionSaveReqBO reqBO = createReqBO(MesWmTransactionTypeEnum.OUT.getType(), BigDecimal.ONE);
        // mock 数据（同维度台账行 10）
        MesWmMaterialStockDO stock = insertMaterialStock(ITEM_ID, AREA_ID, new BigDecimal("10"), false);

        // 调用，并断言异常
        assertThrows(IllegalArgumentException.class, () -> transactionService.createTransaction(reqBO));
        // 断言：库存不变，也没有写流水
        assertStockQuantity("10", stock.getId());
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testCreateTransaction_inboundBatchRequired() {
        // 准备参数：入库没有传批次
        MesWmTransactionSaveReqBO reqBO = createReqBO(MesWmTransactionTypeEnum.IN.getType(), BigDecimal.ONE);
        // mock 方法（物料启用批次管理）
        mockItem(true);

        // 调用，并断言异常
        assertServiceException(() -> transactionService.createTransaction(reqBO), WM_TRANSACTION_BATCH_REQUIRED);
        // 断言：没有新建台账行，也没有写流水
        assertEquals(0, materialStockMapper.selectCount());
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testCreateTransaction_warehouseFrozen() {
        // 准备参数
        MesWmTransactionSaveReqBO reqBO = createReqBO(MesWmTransactionTypeEnum.OUT.getType(), new BigDecimal("-1"));
        // mock 数据（同维度台账行 10）
        MesWmMaterialStockDO stock = insertMaterialStock(ITEM_ID, AREA_ID, new BigDecimal("10"), false);
        // mock 方法（仓库已冻结）
        mockWarehouse(true);

        // 调用，并断言异常
        assertServiceException(() -> transactionService.createTransaction(reqBO),
                WM_TRANSACTION_WAREHOUSE_FROZEN, "仓库A");
        // 断言：库存不变，也没有写流水
        assertStockQuantity("10", stock.getId());
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testCreateTransaction_materialStockFrozen() {
        // 准备参数
        MesWmTransactionSaveReqBO reqBO = createReqBO(MesWmTransactionTypeEnum.OUT.getType(), new BigDecimal("-1"));
        // mock 数据（同维度台账行 10，已冻结）
        MesWmMaterialStockDO stock = insertMaterialStock(ITEM_ID, AREA_ID, new BigDecimal("10"), true);
        // mock 方法（仓库、库区、库位都未冻结）
        mockWarehouse(false);
        mockLocation();
        mockArea(null);

        // 调用，并断言异常
        assertServiceException(() -> transactionService.createTransaction(reqBO),
                WM_TRANSACTION_STOCK_FROZEN, "仓库A", "库区B", "库位C");
        // 断言：库存不变，也没有写流水
        assertStockQuantity("10", stock.getId());
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testCreateTransactionList_success() {
        // 准备参数：先入库 5，再出库 3
        MesWmTransactionSaveReqBO inReqBO = createReqBO(MesWmTransactionTypeEnum.IN.getType(), new BigDecimal("5"));
        MesWmTransactionSaveReqBO outReqBO = createReqBO(MesWmTransactionTypeEnum.OUT.getType(), new BigDecimal("-3"));
        // mock 数据（同维度台账行 10）
        MesWmMaterialStockDO stock = insertMaterialStock(ITEM_ID, AREA_ID, new BigDecimal("10"), false);
        // mock 方法（物料不启用批次管理；仓库、库区、库位都未冻结）
        mockItem(false);
        mockWarehouse(false);
        mockLocation();
        mockArea(null);

        // 调用
        transactionService.createTransactionList(Arrays.asList(inReqBO, outReqBO));
        // 断言：库存是两笔的净变化，两笔流水都写入
        assertStockQuantity("12", stock.getId());
        assertEquals(2, transactionMapper.selectCount());
    }

    @Test
    public void testCreateTransactionList_rollback() {
        // 准备参数：第一笔出库 4 可以成功，第二笔出库 7 时库存只剩 6
        MesWmTransactionSaveReqBO firstReqBO = createReqBO(MesWmTransactionTypeEnum.OUT.getType(), new BigDecimal("-4"));
        MesWmTransactionSaveReqBO secondReqBO = createReqBO(MesWmTransactionTypeEnum.OUT.getType(), new BigDecimal("-7"));
        // mock 数据（同维度台账行 10）
        MesWmMaterialStockDO stock = insertMaterialStock(ITEM_ID, AREA_ID, new BigDecimal("10"), false);
        // mock 方法（仓库、库区、库位都未冻结）
        mockWarehouse(false);
        mockLocation();
        mockArea(null);

        // 调用，并断言异常
        assertServiceException(() -> transactionService.createTransactionList(Arrays.asList(firstReqBO, secondReqBO)),
                WM_MATERIAL_STOCK_INSUFFICIENT);
        // 断言：第一笔也一起回滚，库存不变，没有流水
        assertStockQuantity("10", stock.getId());
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testCreateTransactionList_empty() {
        // 调用，并断言异常
        assertServiceException(() -> transactionService.createTransactionList(Collections.emptyList()),
                WM_TRANSACTION_LIST_EMPTY);
        // 断言：没有写流水
        assertEquals(0, transactionMapper.selectCount());
    }

    private static MesWmTransactionSaveReqBO createReqBO(Integer type, BigDecimal quantity) {
        return new MesWmTransactionSaveReqBO().setType(type).setQuantity(quantity)
                .setItemId(ITEM_ID)
                .setWarehouseId(WAREHOUSE_ID).setLocationId(LOCATION_ID).setAreaId(AREA_ID)
                .setBizType(1).setBizId(1000L).setBizCode("BIZ001").setBizLineId(1001L);
    }

    /**
     * 插入一条不带批次的台账行，仓库、库区固定，物料和库位由调用方指定
     */
    private MesWmMaterialStockDO insertMaterialStock(Long itemId, Long areaId, BigDecimal quantity, boolean frozen) {
        MesWmMaterialStockDO stock = new MesWmMaterialStockDO().setItemId(itemId).setItemTypeId(ITEM_TYPE_ID)
                .setWarehouseId(WAREHOUSE_ID).setLocationId(LOCATION_ID).setAreaId(areaId)
                .setQuantity(quantity).setReceiptTime(LocalDateTime.of(2026, 1, 1, 0, 0)).setFrozen(frozen);
        materialStockMapper.insert(stock);
        return stock;
    }

    private void assertStockQuantity(String expected, Long stockId) {
        assertEquals(0, new BigDecimal(expected).compareTo(materialStockMapper.selectById(stockId).getQuantity()));
    }

    private void mockItem(boolean batchFlag) {
        when(itemService.validateItemExists(ITEM_ID)).thenReturn(
                new MesMdItemDO().setId(ITEM_ID).setItemTypeId(ITEM_TYPE_ID).setBatchFlag(batchFlag));
    }

    private void mockWarehouse(boolean frozen) {
        when(warehouseService.validateWarehouseExists(WAREHOUSE_ID))
                .thenReturn(new MesWmWarehouseDO().setId(WAREHOUSE_ID).setName("仓库A").setFrozen(frozen));
    }

    private void mockLocation() {
        when(locationService.validateWarehouseLocationExists(LOCATION_ID))
                .thenReturn(new MesWmWarehouseLocationDO().setId(LOCATION_ID).setName("库区B").setFrozen(false));
    }

    /**
     * mock 未冻结的库位
     *
     * @param allowItemMixing 是否允许物料混放；null 表示不限制
     */
    private void mockArea(Boolean allowItemMixing) {
        when(areaService.validateWarehouseAreaExists(AREA_ID)).thenReturn(new MesWmWarehouseAreaDO().setId(AREA_ID)
                .setName("库位C").setFrozen(false).setAllowItemMixing(allowItemMixing));
    }

}
