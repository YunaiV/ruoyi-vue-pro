package cn.iocoder.yudao.module.mes.service.wm.transfer;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.materialstock.vo.MesWmMaterialStockFreezeReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.batch.MesWmBatchDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.materialstock.MesWmMaterialStockDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.stocktaking.task.MesWmStockTakingTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.stocktaking.task.MesWmStockTakingTaskLineDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transaction.MesWmTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferLineDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseAreaDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseLocationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.materialstock.MesWmMaterialStockMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.stocktaking.task.MesWmStockTakingTaskLineMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.stocktaking.task.MesWmStockTakingTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.transaction.MesWmTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.transfer.MesWmTransferDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.transfer.MesWmTransferLineMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.transfer.MesWmTransferMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmStockTakingTaskLineStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmStockTakingTaskStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransactionTypeEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransferStatusEnum;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemTypeService;
import cn.iocoder.yudao.module.mes.service.wm.batch.MesWmBatchService;
import cn.iocoder.yudao.module.mes.service.wm.materialstock.MesWmMaterialStockServiceImpl;
import cn.iocoder.yudao.module.mes.service.wm.stocktaking.plan.MesWmStockTakingPlanParamService;
import cn.iocoder.yudao.module.mes.service.wm.stocktaking.plan.MesWmStockTakingPlanService;
import cn.iocoder.yudao.module.mes.service.wm.stocktaking.task.MesWmStockTakingTaskLineServiceImpl;
import cn.iocoder.yudao.module.mes.service.wm.stocktaking.task.MesWmStockTakingTaskResultService;
import cn.iocoder.yudao.module.mes.service.wm.stocktaking.task.MesWmStockTakingTaskServiceImpl;
import cn.iocoder.yudao.module.mes.service.wm.transaction.MesWmTransactionServiceImpl;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseAreaService;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseLocationService;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmTransferServiceImpl} 的单元测试类
 *
 * 冻结归属由转移单、盘点任务和库存台账共同决定，所以它们和库存流水都用真实实现，落库后回查
 *
 * @author 芋道源码
 */
@Import({MesWmTransferServiceImpl.class, MesWmTransferLineServiceImpl.class, MesWmTransferDetailServiceImpl.class,
        MesWmMaterialStockServiceImpl.class, MesWmTransactionServiceImpl.class,
        MesWmStockTakingTaskServiceImpl.class, MesWmStockTakingTaskLineServiceImpl.class})
public class MesWmTransferServiceImplTest extends BaseDbUnitTest {

    /**
     * 物料编号
     */
    private static final Long ITEM_ID = 101L;
    /**
     * 批次编号
     */
    private static final Long BATCH_ID = 31L;
    /**
     * 移出仓库编号
     */
    private static final Long FROM_WAREHOUSE_ID = 41L;
    /**
     * 移出库区编号
     */
    private static final Long FROM_LOCATION_ID = 51L;
    /**
     * 移入仓库编号
     */
    private static final Long TO_WAREHOUSE_ID = 42L;
    /**
     * 移入库区编号
     */
    private static final Long TO_LOCATION_ID = 52L;

    @Resource
    private MesWmTransferServiceImpl transferService;
    @Resource
    private MesWmTransferLineServiceImpl transferLineService;
    @Resource
    private MesWmMaterialStockServiceImpl materialStockService;
    @Resource
    private MesWmStockTakingTaskServiceImpl stockTakingTaskService;

    @Resource
    private MesWmTransferMapper transferMapper;
    @Resource
    private MesWmTransferLineMapper transferLineMapper;
    @Resource
    private MesWmTransferDetailMapper transferDetailMapper;
    @Resource
    private MesWmMaterialStockMapper materialStockMapper;
    @Resource
    private MesWmTransactionMapper transactionMapper;
    @Resource
    private MesWmStockTakingTaskMapper stockTakingTaskMapper;
    @Resource
    private MesWmStockTakingTaskLineMapper stockTakingTaskLineMapper;

    @MockitoBean
    private MesMdItemService itemService;
    @MockitoBean
    private MesMdItemTypeService itemTypeService;
    @MockitoBean
    private MesWmBatchService batchService;
    @MockitoBean
    private MesWmWarehouseService warehouseService;
    @MockitoBean
    private MesWmWarehouseLocationService locationService;
    @MockitoBean
    private MesWmWarehouseAreaService areaService;
    @MockitoBean
    private MesWmStockTakingPlanService stockTakingPlanService;
    @MockitoBean
    private MesWmStockTakingPlanParamService stockTakingPlanParamService;
    @MockitoBean
    private MesWmStockTakingTaskResultService stockTakingTaskResultService;
    @MockitoBean
    private AdminUserApi adminUserApi;

    /**
     * mock 主数据：物料、批次存在，仓库、库区、库位都未冻结且不限制混放
     */
    @BeforeEach
    public void setUp() {
        when(itemService.validateItemExists(anyLong())).thenAnswer(invocation ->
                new MesMdItemDO().setId(invocation.getArgument(0)).setItemTypeId(7L).setBatchFlag(false));
        when(batchService.getBatch(BATCH_ID)).thenReturn(new MesWmBatchDO().setId(BATCH_ID).setCode("B031"));
        when(warehouseService.validateWarehouseExists(anyLong())).thenAnswer(invocation ->
                new MesWmWarehouseDO().setId(invocation.getArgument(0)).setName("仓库").setFrozen(false));
        when(locationService.validateWarehouseLocationExists(anyLong())).thenAnswer(invocation ->
                new MesWmWarehouseLocationDO().setId(invocation.getArgument(0)).setName("库区").setFrozen(false));
        when(areaService.validateWarehouseAreaExists(anyLong())).thenAnswer(invocation ->
                new MesWmWarehouseAreaDO().setId(invocation.getArgument(0)).setName("库位").setFrozen(false));
    }

    @Test
    public void testSubmitTransfer_delivery() {
        // mock 数据（两行来自同一条库存；另一条库存不属于本单）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmMaterialStockDO otherStock = insertStock(BATCH_ID, 62L, "10", false);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.PREPARE);
        insertLine(transfer, stock, "4");
        insertLine(transfer, stock, "6");

        // 调用
        transferService.submitTransfer(transfer.getId());
        // 断言：进入待确认状态，只冻结本单的来源库存
        assertTransferStatus(MesWmTransferStatusEnum.UNCONFIRMED, transfer);
        assertFalse(transferMapper.selectById(transfer.getId()).getConfirmFlag());
        assertStock("10", true, stock);
        assertStock("10", false, otherStock);
    }

    @Test
    public void testSubmitTransfer_notDelivery() {
        // mock 数据
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmTransferDO transfer = insertTransfer("TR001", false, MesWmTransferStatusEnum.PREPARE);
        insertLine(transfer, stock, "10");

        // 调用
        transferService.submitTransfer(transfer.getId());
        // 断言：直接进入待上架状态，不冻结库存
        assertTransferStatus(MesWmTransferStatusEnum.APPROVING, transfer);
        assertStock("10", false, stock);
    }

    @Test
    public void testSubmitTransfer_stockFrozen() {
        // mock 数据（第二行的库存已被手工冻结）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmMaterialStockDO frozenStock = insertStock(BATCH_ID, 62L, "10", true);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.PREPARE);
        insertLine(transfer, stock, "10");
        insertLine(transfer, frozenStock, "10");

        // 调用，并断言异常
        assertServiceException(() -> transferService.submitTransfer(transfer.getId()), WM_MATERIAL_STOCK_FROZEN);
        // 断言：保持草稿，第一行的库存也没有被冻结，手工冻结不变
        assertTransferStatus(MesWmTransferStatusEnum.PREPARE, transfer);
        assertStock("10", false, stock);
        assertStock("10", true, frozenStock);
    }

    @Test
    public void testSubmitTransfer_stockMismatch() {
        // mock 数据（行上的批次和库存记录不一致）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.PREPARE);
        MesWmTransferLineDO line = insertLine(transfer, stock, "10");
        transferLineMapper.updateById(new MesWmTransferLineDO().setId(line.getId()).setBatchId(32L));

        // 调用，并断言异常
        assertServiceException(() -> transferService.submitTransfer(transfer.getId()), WM_MATERIAL_STOCK_SELECTION_MISMATCH);
        // 断言：冻结已回滚，保持草稿
        assertTransferStatus(MesWmTransferStatusEnum.PREPARE, transfer);
        assertStock("10", false, stock);
    }

    @Test
    public void testSubmitTransfer_stockRequired() {
        // mock 数据（第二行没有关联库存记录）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.PREPARE);
        insertLine(transfer, stock, "5");
        transferLineMapper.insert(createLine(transfer, stock, "5").setMaterialStockId(null));

        // 调用，并断言异常
        assertServiceException(() -> transferService.submitTransfer(transfer.getId()), WM_MATERIAL_STOCK_REQUIRED);
        // 断言：冻结已回滚，保持草稿
        assertTransferStatus(MesWmTransferStatusEnum.PREPARE, transfer);
        assertStock("10", false, stock);
    }

    @Test
    public void testDeleteTransferLine_submitted() {
        // mock 数据
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.PREPARE);
        MesWmTransferLineDO line = insertLine(transfer, stock, "10");
        transferService.submitTransfer(transfer.getId());

        // 调用，并断言异常
        assertServiceException(() -> transferLineService.deleteTransferLine(line.getId()), WM_TRANSFER_NOT_EDITABLE);
        // 断言：行仍在，冻结归属不丢失
        assertNotNull(transferLineMapper.selectById(line.getId()));
        assertStock("10", true, stock);
    }

    @Test
    public void testStockTransfer_statusNotApproving() {
        // mock 数据（已上架完成、处于待执行的转移单）
        MesWmTransferDO transfer = insertTransfer("TR001", false, MesWmTransferStatusEnum.APPROVED);

        // 调用，并断言异常
        assertServiceException(() -> transferService.stockTransfer(transfer.getId()), WM_TRANSFER_NOT_APPROVING);
        // 断言：状态不变
        assertTransferStatus(MesWmTransferStatusEnum.APPROVED, transfer);
    }

    @Test
    public void testStockTransfer_detailQuantityMismatch() {
        // mock 数据（第一行拆两个库位足量上架，第二行还差 0.01）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "20", false);
        MesWmTransferDO transfer = insertTransfer("TR001", false, MesWmTransferStatusEnum.APPROVING);
        MesWmTransferLineDO line = insertLine(transfer, stock, "10");
        insertDetail(line, 71L, "4");
        insertDetail(line, 72L, "6");
        insertDetail(insertLine(transfer, stock, "5.50"), 73L, "5.49");

        // 调用，并断言异常
        assertServiceException(() -> transferService.stockTransfer(transfer.getId()), WM_TRANSFER_DETAIL_QUANTITY_MISMATCH);
        // 断言：保持待上架，不写库存流水
        assertTransferStatus(MesWmTransferStatusEnum.APPROVING, transfer);
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testStockTransfer_success() {
        // mock 数据
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmTransferDO transfer = insertTransfer("TR001", false, MesWmTransferStatusEnum.APPROVING);
        MesWmTransferLineDO line = insertLine(transfer, stock, "3");
        insertDetail(line, 71L, "1.25");
        insertDetail(line, 72L, "1.75");

        // 调用
        transferService.stockTransfer(transfer.getId());
        // 断言：进入待执行状态，上架阶段不写库存流水
        assertTransferStatus(MesWmTransferStatusEnum.APPROVED, transfer);
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testFinishTransfer_statusNotApproved() {
        // mock 数据（仍在待上架的配送转移单）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", true);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.APPROVING);
        insertDetail(insertLine(transfer, stock, "10"), 71L, "10");

        // 调用，并断言异常
        assertServiceException(() -> transferService.finishTransfer(transfer.getId()), WM_TRANSFER_NOT_APPROVED);
        // 断言：不写库存流水、不解冻、不改状态
        assertTransferStatus(MesWmTransferStatusEnum.APPROVING, transfer);
        assertStock("10", true, stock);
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testFinishTransfer_delivery() {
        // mock 数据（第一行带批次，拆到两个目标库位；第二行无批次；另有手工冻结、其它配送单冻结的库存）
        MesWmMaterialStockDO stock1 = insertStock(BATCH_ID, 61L, "15", false);
        MesWmMaterialStockDO stock2 = insertStock(null, 62L, "3", false);
        MesWmMaterialStockDO manualStock = insertStock(BATCH_ID, 63L, "10", true);
        MesWmMaterialStockDO otherStock = insertStock(BATCH_ID, 64L, "10", false);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.PREPARE);
        MesWmTransferLineDO line1 = insertLine(transfer, stock1, "10");
        MesWmTransferLineDO line2 = insertLine(transfer, stock2, "3");
        insertDetail(line1, 71L, "4");
        insertDetail(line2, 73L, "3");
        insertDetail(line1, 72L, "6");
        MesWmTransferDO otherTransfer = insertTransfer("TR002", true, MesWmTransferStatusEnum.PREPARE);
        insertLine(otherTransfer, otherStock, "10");
        // mock 数据（两张单都已提交，本单走到待执行）
        transferService.submitTransfer(otherTransfer.getId());
        transferService.submitTransfer(transfer.getId());
        transferService.confirmTransfer(transfer.getId());
        transferService.stockTransfer(transfer.getId());
        assertStock("15", true, stock1);
        assertStock("3", true, stock2);

        // 调用
        transferService.finishTransfer(transfer.getId());
        // 断言：转移单已完成，来源库存扣减并解冻
        assertTransferStatus(MesWmTransferStatusEnum.FINISHED, transfer);
        assertStock("5", false, stock1);
        assertStock("0", false, stock2);
        // 断言：每条明细一笔移出、一笔移入
        assertEquals(6, transactionMapper.selectCount());
        assertTransferPair(line1, 71L, "4");
        assertTransferPair(line1, 72L, "6");
        assertTransferPair(line2, 73L, "3");
        // 断言：手工冻结、其它配送单的冻结都不受影响
        assertStock("10", true, manualStock);
        assertStock("10", true, otherStock);
        assertTransferStatus(MesWmTransferStatusEnum.UNCONFIRMED, otherTransfer);
    }

    @Test
    public void testFinishTransfer_notDeliveryStockFrozen() {
        // mock 数据（非配送转移单的来源库存被手工冻结）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", true);
        MesWmTransferDO transfer = insertTransfer("TR001", false, MesWmTransferStatusEnum.APPROVED);
        insertDetail(insertLine(transfer, stock, "10"), 71L, "10");

        // 调用，并断言异常
        assertServiceException(() -> transferService.finishTransfer(transfer.getId()),
                WM_TRANSACTION_STOCK_FROZEN, "仓库", "库区", "库位");
        // 断言：手工冻结不变，不出库
        assertTransferStatus(MesWmTransferStatusEnum.APPROVED, transfer);
        assertStock("10", true, stock);
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testFinishTransfer_rollback() {
        // mock 数据（目标库位的库存被手工冻结，移出成功后移入会失败）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmMaterialStockDO toStock = createStock(BATCH_ID, 71L, "2", true)
                .setWarehouseId(TO_WAREHOUSE_ID).setLocationId(TO_LOCATION_ID);
        materialStockMapper.insert(toStock);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.PREPARE);
        insertDetail(insertLine(transfer, stock, "10"), 71L, "10");
        transferService.submitTransfer(transfer.getId());
        transferService.confirmTransfer(transfer.getId());
        transferService.stockTransfer(transfer.getId());

        // 调用，并断言异常
        assertServiceException(() -> transferService.finishTransfer(transfer.getId()),
                WM_TRANSACTION_STOCK_FROZEN, "仓库", "库区", "库位");
        // 断言：解冻、移出、流水、状态整体回滚
        assertTransferStatus(MesWmTransferStatusEnum.APPROVED, transfer);
        assertStock("10", true, stock);
        assertStock("2", true, toStock);
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testFinishTransfer_stockNotFrozen() {
        // mock 数据（配送转移单走到待执行）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.PREPARE);
        insertDetail(insertLine(transfer, stock, "10"), 71L, "10");
        transferService.submitTransfer(transfer.getId());
        transferService.confirmTransfer(transfer.getId());
        transferService.stockTransfer(transfer.getId());
        assertStock("10", true, stock);

        // mock 数据（来源库存的冻结异常丢失）
        materialStockMapper.updateById(new MesWmMaterialStockDO().setId(stock.getId()).setFrozen(false));

        // 调用，并断言异常
        assertServiceException(() -> transferService.finishTransfer(transfer.getId()), WM_TRANSFER_STOCK_NOT_FROZEN);
        // 断言：保持待执行，库存不变，不写库存流水
        assertTransferStatus(MesWmTransferStatusEnum.APPROVED, transfer);
        assertStock("10", false, stock);
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testFinishTransfer_deliveryDetailMismatch() {
        // mock 数据（上架完成后，明细数量又被改小）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", true);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.APPROVED);
        MesWmTransferDetailDO detail = insertDetail(insertLine(transfer, stock, "10"), 71L, "9");

        // 调用，并断言异常：数量不足
        assertServiceException(() -> transferService.finishTransfer(transfer.getId()), WM_TRANSFER_DETAIL_QUANTITY_MISMATCH);
        // 断言：仍然冻结，不出库
        assertStock("10", true, stock);

        // mock 数据：数量相等，但批次和实际出库的行不一致
        transferDetailMapper.updateById(new MesWmTransferDetailDO().setId(detail.getId())
                .setQuantity(new BigDecimal("10")).setBatchId(32L));

        // 调用，并断言异常：批次不一致
        assertServiceException(() -> transferService.finishTransfer(transfer.getId()), WM_MATERIAL_STOCK_SELECTION_MISMATCH);
        // 断言：仍然冻结，不出库
        assertTransferStatus(MesWmTransferStatusEnum.APPROVED, transfer);
        assertStock("10", true, stock);
        assertEquals(0, transactionMapper.selectCount());
    }

    @Test
    public void testFinishTransfer_stockTakingConflict() {
        // mock 数据（历史数据：同一条库存同时被配送转移单、盘点中的任务冻结）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", true);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.APPROVED);
        insertDetail(insertLine(transfer, stock, "10"), 71L, "10");
        insertStockTakingTask(stock, MesWmStockTakingTaskStatusEnum.APPROVING);

        // 调用，并断言异常
        assertServiceException(() -> transferService.finishTransfer(transfer.getId()), WM_TRANSFER_STOCK_FROZEN_CONFLICT);
        // 断言：盘点的冻结不变，不出库
        assertTransferStatus(MesWmTransferStatusEnum.APPROVED, transfer);
        assertStock("10", true, stock);
        assertEquals(0, transactionMapper.selectCount());

        // 调用：取消转移单
        transferService.cancelTransfer(transfer.getId());
        // 断言：可以取消，但盘点的冻结仍保留
        assertTransferStatus(MesWmTransferStatusEnum.CANCELED, transfer);
        assertStock("10", true, stock);
    }

    @Test
    public void testCancelTransfer_delivery() {
        // mock 数据（本单、另一张配送单各冻结一条库存，还有一条手工冻结的库存）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmMaterialStockDO otherStock = insertStock(BATCH_ID, 62L, "10", false);
        MesWmMaterialStockDO manualStock = insertStock(BATCH_ID, 63L, "10", true);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.PREPARE);
        insertLine(transfer, stock, "10");
        MesWmTransferDO otherTransfer = insertTransfer("TR002", true, MesWmTransferStatusEnum.PREPARE);
        insertLine(otherTransfer, otherStock, "10");
        transferService.submitTransfer(transfer.getId());
        transferService.submitTransfer(otherTransfer.getId());

        // 调用
        transferService.cancelTransfer(transfer.getId());
        // 断言：只解冻本单的库存
        assertTransferStatus(MesWmTransferStatusEnum.CANCELED, transfer);
        assertStock("10", false, stock);
        assertStock("10", true, otherStock);
        assertStock("10", true, manualStock);
    }

    @Test
    public void testCancelTransfer_draft() {
        // mock 数据（两张配送单选了同一条库存，第一张已提交）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.PREPARE);
        insertLine(transfer, stock, "10");
        MesWmTransferDO draftTransfer = insertTransfer("TR002", true, MesWmTransferStatusEnum.PREPARE);
        insertLine(draftTransfer, stock, "10");
        transferService.submitTransfer(transfer.getId());

        // 调用，并断言异常：第二张不能重复冻结
        assertServiceException(() -> transferService.submitTransfer(draftTransfer.getId()), WM_MATERIAL_STOCK_FROZEN);
        // 断言：第二张保持草稿
        assertTransferStatus(MesWmTransferStatusEnum.PREPARE, draftTransfer);

        // 调用：取消第二张草稿
        transferService.cancelTransfer(draftTransfer.getId());
        // 断言：第一张的冻结不变
        assertTransferStatus(MesWmTransferStatusEnum.CANCELED, draftTransfer);
        assertStock("10", true, stock);
    }

    @Test
    public void testCancelTransfer_stockMismatch() {
        // mock 数据（历史数据：行关联的库存记录，和行上的库位不是同一条）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", true);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.UNCONFIRMED);
        transferLineMapper.insert(createLine(transfer, stock, "10").setFromAreaId(62L));

        // 调用
        transferService.cancelTransfer(transfer.getId());
        // 断言：可以取消，但不解冻归属不明的库存
        assertTransferStatus(MesWmTransferStatusEnum.CANCELED, transfer);
        assertStock("10", true, stock);
    }

    @Test
    public void testCancelTransfer_alreadyFinished() {
        // mock 数据（已完成的配送转移单；完成后库存又被手工冻结）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", true);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.FINISHED);
        insertLine(transfer, stock, "10");

        // 调用，并断言异常
        assertServiceException(() -> transferService.cancelTransfer(transfer.getId()), WM_TRANSFER_ALREADY_FINISHED);
        // 断言：不解冻、不改状态
        assertTransferStatus(MesWmTransferStatusEnum.FINISHED, transfer);
        assertStock("10", true, stock);
    }

    @Test
    public void testUpdateMaterialStockFrozen_transferFrozen() {
        // mock 数据（库存被已提交的配送转移单冻结）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.PREPARE);
        insertLine(transfer, stock, "10");
        transferService.submitTransfer(transfer.getId());
        // 准备参数
        MesWmMaterialStockFreezeReqVO freezeReqVO = createFreezeReqVO(stock, true);
        MesWmMaterialStockFreezeReqVO unfreezeReqVO = createFreezeReqVO(stock, false);

        // 调用，并断言异常：不能手工冻结、解冻
        assertServiceException(() -> materialStockService.updateMaterialStockFrozen(freezeReqVO), WM_MATERIAL_STOCK_TRANSFER_FROZEN);
        assertServiceException(() -> materialStockService.updateMaterialStockFrozen(unfreezeReqVO), WM_MATERIAL_STOCK_TRANSFER_FROZEN);
        // 断言：仍由转移单冻结
        assertStock("10", true, stock);

        // 调用：转移单取消后，再手工冻结
        transferService.cancelTransfer(transfer.getId());
        materialStockService.updateMaterialStockFrozen(freezeReqVO);
        // 断言：手工冻结成功
        assertStock("10", true, stock);

        // 调用：手工解冻
        materialStockService.updateMaterialStockFrozen(unfreezeReqVO);
        // 断言：手工解冻成功
        assertStock("10", false, stock);
    }

    @Test
    public void testSubmitStockTakingTask_transferFrozen() {
        // mock 数据（盘点任务和已提交的配送转移单，选了同一条库存）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.PREPARE);
        insertLine(transfer, stock, "10");
        transferService.submitTransfer(transfer.getId());
        MesWmStockTakingTaskDO task = insertStockTakingTask(stock, MesWmStockTakingTaskStatusEnum.PREPARE);

        // 调用，并断言异常：盘点不能重复冻结
        assertServiceException(() -> stockTakingTaskService.submitStockTakingTask(task.getId()), WM_MATERIAL_STOCK_TRANSFER_FROZEN);
        // 断言：盘点任务保持草稿
        assertEquals(MesWmStockTakingTaskStatusEnum.PREPARE.getStatus(),
                stockTakingTaskMapper.selectById(task.getId()).getStatus());

        // 调用：取消盘点任务
        stockTakingTaskService.cancelStockTakingTask(task.getId());
        // 断言：转移单的冻结不变
        assertStock("10", true, stock);
    }

    @Test
    public void testSubmitTransfer_stockTakingFrozen() {
        // mock 数据（库存被盘点中的任务冻结）
        MesWmMaterialStockDO stock = insertStock(BATCH_ID, 61L, "10", false);
        MesWmStockTakingTaskDO task = insertStockTakingTask(stock, MesWmStockTakingTaskStatusEnum.PREPARE);
        stockTakingTaskService.submitStockTakingTask(task.getId());
        MesWmTransferDO transfer = insertTransfer("TR001", true, MesWmTransferStatusEnum.PREPARE);
        insertLine(transfer, stock, "10");

        // 调用，并断言异常
        assertServiceException(() -> transferService.submitTransfer(transfer.getId()), WM_MATERIAL_STOCK_FROZEN);
        // 断言：盘点的冻结不变
        assertTransferStatus(MesWmTransferStatusEnum.PREPARE, transfer);
        assertStock("10", true, stock);

        // 调用：盘点完成后，再提交转移单
        stockTakingTaskService.finishStockTakingTask(task.getId());
        assertStock("10", false, stock);
        transferService.submitTransfer(transfer.getId());
        // 断言：由转移单冻结
        assertTransferStatus(MesWmTransferStatusEnum.UNCONFIRMED, transfer);
        assertStock("10", true, stock);
    }

    /**
     * 断言一条明细生成的移出、移入流水，并关联到转移单行
     *
     * @param line 明细所属的转移单行
     * @param toAreaId 明细的目标库位，在用例内唯一
     * @param quantity 明细数量
     */
    private void assertTransferPair(MesWmTransferLineDO line, Long toAreaId, String quantity) {
        List<MesWmTransactionDO> transactions = transactionMapper.selectList();
        // 移入：向明细的目标库位增加相同数量
        MesWmTransactionDO inTransaction = findFirst(transactions, o -> toAreaId.equals(o.getAreaId()));
        assertNotNull(inTransaction);
        assertEquals(MesWmTransactionTypeEnum.MOVE_IN.getType(), inTransaction.getType());
        assertEquals(0, new BigDecimal(quantity).compareTo(inTransaction.getQuantity()));
        assertEquals(line.getItemId(), inTransaction.getItemId());
        assertEquals(line.getBatchId(), inTransaction.getBatchId());
        assertEquals(TO_WAREHOUSE_ID, inTransaction.getWarehouseId());
        assertEquals(TO_LOCATION_ID, inTransaction.getLocationId());
        assertEquals(MesBizTypeConstants.WM_TRANSFER_IN, inTransaction.getBizType());
        assertEquals(line.getTransferId(), inTransaction.getBizId());
        assertEquals("TR001", inTransaction.getBizCode());
        assertEquals(line.getId(), inTransaction.getBizLineId());
        MesWmMaterialStockDO toStock = materialStockMapper.selectById(inTransaction.getMaterialStockId());
        assertEquals(0, new BigDecimal(quantity).compareTo(toStock.getQuantity()));
        assertFalse(toStock.getFrozen());
        // 移出：从行关联的那条库存扣减明细数量
        MesWmTransactionDO outTransaction = transactionMapper.selectById(inTransaction.getRelatedTransactionId());
        assertEquals(MesWmTransactionTypeEnum.MOVE_OUT.getType(), outTransaction.getType());
        assertEquals(0, new BigDecimal(quantity).negate().compareTo(outTransaction.getQuantity()));
        assertEquals(line.getMaterialStockId(), outTransaction.getMaterialStockId());
        assertEquals(MesBizTypeConstants.WM_TRANSFER_OUT, outTransaction.getBizType());
        assertEquals(line.getTransferId(), outTransaction.getBizId());
        assertEquals("TR001", outTransaction.getBizCode());
        assertEquals(line.getId(), outTransaction.getBizLineId());
        assertNull(outTransaction.getRelatedTransactionId());
    }

    private void assertTransferStatus(MesWmTransferStatusEnum expected, MesWmTransferDO transfer) {
        assertEquals(expected.getStatus(), transferMapper.selectById(transfer.getId()).getStatus());
    }

    private void assertStock(String expectedQuantity, boolean expectedFrozen, MesWmMaterialStockDO stock) {
        MesWmMaterialStockDO dbStock = materialStockMapper.selectById(stock.getId());
        assertEquals(0, new BigDecimal(expectedQuantity).compareTo(dbStock.getQuantity()));
        assertEquals(expectedFrozen, dbStock.getFrozen());
    }

    /**
     * 创建来源仓库、库区下的库存，批次和库位由调用方指定
     */
    private static MesWmMaterialStockDO createStock(Long batchId, Long areaId, String quantity, boolean frozen) {
        return new MesWmMaterialStockDO().setItemId(ITEM_ID).setItemTypeId(7L)
                .setBatchId(batchId).setBatchCode(batchId != null ? "B031" : null)
                .setWarehouseId(FROM_WAREHOUSE_ID).setLocationId(FROM_LOCATION_ID).setAreaId(areaId)
                .setQuantity(new BigDecimal(quantity)).setFrozen(frozen)
                .setReceiptTime(LocalDateTime.of(2026, 1, 1, 0, 0));
    }

    private MesWmMaterialStockDO insertStock(Long batchId, Long areaId, String quantity, boolean frozen) {
        MesWmMaterialStockDO stock = createStock(batchId, areaId, quantity, frozen);
        materialStockMapper.insert(stock);
        return stock;
    }

    private MesWmTransferDO insertTransfer(String code, boolean deliveryFlag, MesWmTransferStatusEnum status) {
        MesWmTransferDO transfer = new MesWmTransferDO().setCode(code).setName("转移单").setType(1)
                .setDeliveryFlag(deliveryFlag).setConfirmFlag(false).setStatus(status.getStatus());
        transferMapper.insert(transfer);
        return transfer;
    }

    /**
     * 创建和库存完全一致的转移单行
     */
    private static MesWmTransferLineDO createLine(MesWmTransferDO transfer, MesWmMaterialStockDO stock, String quantity) {
        return new MesWmTransferLineDO().setTransferId(transfer.getId()).setMaterialStockId(stock.getId())
                .setItemId(stock.getItemId()).setBatchId(stock.getBatchId()).setQuantity(new BigDecimal(quantity))
                .setFromWarehouseId(stock.getWarehouseId()).setFromLocationId(stock.getLocationId())
                .setFromAreaId(stock.getAreaId());
    }

    private MesWmTransferLineDO insertLine(MesWmTransferDO transfer, MesWmMaterialStockDO stock, String quantity) {
        MesWmTransferLineDO line = createLine(transfer, stock, quantity);
        transferLineMapper.insert(line);
        return line;
    }

    private MesWmTransferDetailDO insertDetail(MesWmTransferLineDO line, Long toAreaId, String quantity) {
        MesWmTransferDetailDO detail = new MesWmTransferDetailDO().setTransferId(line.getTransferId()).setLineId(line.getId())
                .setItemId(line.getItemId()).setQuantity(new BigDecimal(quantity))
                .setToWarehouseId(TO_WAREHOUSE_ID).setToLocationId(TO_LOCATION_ID).setToAreaId(toAreaId);
        transferDetailMapper.insert(detail);
        return detail;
    }

    /**
     * 插入开启冻结的盘点任务，盘点指定的库存
     */
    private MesWmStockTakingTaskDO insertStockTakingTask(MesWmMaterialStockDO stock, MesWmStockTakingTaskStatusEnum status) {
        MesWmStockTakingTaskDO task = new MesWmStockTakingTaskDO().setCode("ST001").setName("盘点任务").setType(1)
                .setTakingDate(LocalDateTime.of(2026, 1, 1, 0, 0)).setPlanId(1L).setBlindFlag(false)
                .setFrozen(true).setStatus(status.getStatus());
        stockTakingTaskMapper.insert(task);
        stockTakingTaskLineMapper.insert(new MesWmStockTakingTaskLineDO().setTaskId(task.getId())
                .setMaterialStockId(stock.getId()).setItemId(stock.getItemId()).setQuantity(stock.getQuantity())
                .setWarehouseId(stock.getWarehouseId()).setStatus(MesWmStockTakingTaskLineStatusEnum.LOSS.getStatus()));
        return task;
    }

    private static MesWmMaterialStockFreezeReqVO createFreezeReqVO(MesWmMaterialStockDO stock, boolean frozen) {
        return new MesWmMaterialStockFreezeReqVO().setId(stock.getId()).setFrozen(frozen);
    }

}
