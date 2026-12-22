package cn.iocoder.yudao.module.mes.service.wm.productreceipt;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.productreceipt.vo.MesWmProductReceiptSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productreceipt.MesWmProductReceiptDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productreceipt.MesWmProductReceiptDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productreceipt.MesWmProductReceiptLineDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseAreaDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseLocationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.productreceipt.MesWmProductReceiptMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmProductReceiptStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransactionTypeEnum;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderService;
import cn.iocoder.yudao.module.mes.service.wm.transaction.MesWmTransactionService;
import cn.iocoder.yudao.module.mes.service.wm.transaction.bo.MesWmTransactionSaveReqBO;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseAreaService;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseLocationService;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_WORK_ORDER_NOT_CONFIRMED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_RECPT_CANCEL_NOT_ALLOWED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_RECPT_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_RECPT_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_RECPT_NO_DETAIL;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_RECPT_NO_LINE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_RECPT_STATUS_ERROR;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_RECPT_STATUS_NOT_PREPARE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmProductReceiptServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmProductReceiptServiceImplTest extends BaseMockitoUnitTest {

    /**
     * 虚拟线边库的仓库、库区、库位编号
     */
    private static final Long VIRTUAL_WAREHOUSE_ID = 900L;
    private static final Long VIRTUAL_LOCATION_ID = 901L;
    private static final Long VIRTUAL_AREA_ID = 902L;

    @InjectMocks
    private MesWmProductReceiptServiceImpl productReceiptService;

    @Mock
    private MesWmProductReceiptMapper productReceiptMapper;
    @Mock
    private MesWmProductReceiptLineService productReceiptLineService;
    @Mock
    private MesWmProductReceiptDetailService productReceiptDetailService;
    @Mock
    private MesWmTransactionService wmTransactionService;
    @Mock
    private MesProWorkOrderService workOrderService;
    @Mock
    private MesWmWarehouseService warehouseService;
    @Mock
    private MesWmWarehouseLocationService locationService;
    @Mock
    private MesWmWarehouseAreaService areaService;

    @Test
    public void testCreateProductReceipt_withWorkOrder() {
        // 准备参数
        MesWmProductReceiptSaveReqVO reqVO = new MesWmProductReceiptSaveReqVO();
        reqVO.setCode("PR001");
        reqVO.setName("产品收货");
        reqVO.setWorkOrderId(201L);
        // mock 方法（编码未被占用）
        when(productReceiptMapper.selectByCode(eq("PR001"))).thenReturn(null);
        // mock 方法（已确认的工单，产品为物料 501）
        when(workOrderService.validateWorkOrderConfirmed(eq(201L))).thenReturn(MesProWorkOrderDO.builder()
                .id(201L).productId(501L).build());
        // mock 方法（插入后分配编号 1）
        when(productReceiptMapper.insert(any(MesWmProductReceiptDO.class))).thenAnswer(invocation -> {
            ((MesWmProductReceiptDO) invocation.getArgument(0)).setId(1L);
            return 1;
        });

        // 调用
        Long id = productReceiptService.createProductReceipt(reqVO);
        // 断言：以草稿状态插入，产品物料取自工单
        assertEquals(1L, id);
        ArgumentCaptor<MesWmProductReceiptDO> insertCaptor = ArgumentCaptor.forClass(MesWmProductReceiptDO.class);
        verify(productReceiptMapper).insert(insertCaptor.capture());
        assertEquals("PR001", insertCaptor.getValue().getCode());
        assertEquals(201L, insertCaptor.getValue().getWorkOrderId());
        assertEquals(501L, insertCaptor.getValue().getItemId());
        assertEquals(MesWmProductReceiptStatusEnum.PREPARE.getStatus(), insertCaptor.getValue().getStatus());
    }

    @Test
    public void testCreateProductReceipt_withoutWorkOrder() {
        // 准备参数（未关联工单）
        MesWmProductReceiptSaveReqVO reqVO = new MesWmProductReceiptSaveReqVO();
        reqVO.setCode("PR001");
        reqVO.setName("产品收货");
        // mock 方法（编码未被占用）
        when(productReceiptMapper.selectByCode(eq("PR001"))).thenReturn(null);

        // 调用
        productReceiptService.createProductReceipt(reqVO);
        // 断言：不校验工单，以草稿状态插入
        verify(workOrderService, never()).validateWorkOrderConfirmed(anyLong());
        ArgumentCaptor<MesWmProductReceiptDO> insertCaptor = ArgumentCaptor.forClass(MesWmProductReceiptDO.class);
        verify(productReceiptMapper).insert(insertCaptor.capture());
        assertNull(insertCaptor.getValue().getItemId());
        assertEquals(MesWmProductReceiptStatusEnum.PREPARE.getStatus(), insertCaptor.getValue().getStatus());
    }

    @Test
    public void testCreateProductReceipt_codeDuplicate() {
        // 准备参数
        MesWmProductReceiptSaveReqVO reqVO = new MesWmProductReceiptSaveReqVO();
        reqVO.setCode("PR001");
        reqVO.setWorkOrderId(201L);
        // mock 方法（编码已被收货单 2 占用）
        when(productReceiptMapper.selectByCode(eq("PR001"))).thenReturn(MesWmProductReceiptDO.builder()
                .id(2L).code("PR001").build());

        // 调用，并断言异常
        assertServiceException(() -> productReceiptService.createProductReceipt(reqVO), WM_PRODUCT_RECPT_CODE_DUPLICATE);
        // 断言：不再校验工单，不插入
        verify(workOrderService, never()).validateWorkOrderConfirmed(anyLong());
        verify(productReceiptMapper, never()).insert(any(MesWmProductReceiptDO.class));
    }

    @Test
    public void testCreateProductReceipt_workOrderNotConfirmed() {
        // 准备参数
        MesWmProductReceiptSaveReqVO reqVO = new MesWmProductReceiptSaveReqVO();
        reqVO.setCode("PR001");
        reqVO.setWorkOrderId(201L);
        // mock 方法（编码未被占用）
        when(productReceiptMapper.selectByCode(eq("PR001"))).thenReturn(null);
        // mock 方法（工单未确认）
        when(workOrderService.validateWorkOrderConfirmed(eq(201L))).thenThrow(exception(PRO_WORK_ORDER_NOT_CONFIRMED));

        // 调用，并断言异常
        assertServiceException(() -> productReceiptService.createProductReceipt(reqVO), PRO_WORK_ORDER_NOT_CONFIRMED);
        // 断言：不插入
        verify(productReceiptMapper, never()).insert(any(MesWmProductReceiptDO.class));
    }

    @Test
    public void testUpdateProductReceipt_success() {
        // 准备参数
        MesWmProductReceiptSaveReqVO reqVO = new MesWmProductReceiptSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("PR001");
        reqVO.setWorkOrderId(202L);
        // mock 方法（草稿收货单）
        when(productReceiptMapper.selectById(eq(1L))).thenReturn(MesWmProductReceiptDO.builder()
                .id(1L).code("PR001").workOrderId(201L).itemId(501L)
                .status(MesWmProductReceiptStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（编码由本单占用）
        when(productReceiptMapper.selectByCode(eq("PR001"))).thenReturn(MesWmProductReceiptDO.builder()
                .id(1L).code("PR001").build());
        // mock 方法（改选的工单，产品为物料 502）
        when(workOrderService.validateWorkOrderConfirmed(eq(202L))).thenReturn(MesProWorkOrderDO.builder()
                .id(202L).productId(502L).build());

        // 调用
        productReceiptService.updateProductReceipt(reqVO);
        // 断言：产品物料随工单刷新
        ArgumentCaptor<MesWmProductReceiptDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductReceiptDO.class);
        verify(productReceiptMapper).updateById(updateCaptor.capture());
        assertEquals(1L, updateCaptor.getValue().getId());
        assertEquals(202L, updateCaptor.getValue().getWorkOrderId());
        assertEquals(502L, updateCaptor.getValue().getItemId());
    }

    @Test
    public void testUpdateProductReceipt_notPrepare() {
        // 准备参数
        MesWmProductReceiptSaveReqVO reqVO = new MesWmProductReceiptSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("PR001");
        reqVO.setWorkOrderId(201L);
        // mock 方法（已提交、待上架的收货单）
        when(productReceiptMapper.selectById(eq(1L))).thenReturn(MesWmProductReceiptDO.builder()
                .id(1L).code("PR001").status(MesWmProductReceiptStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productReceiptService.updateProductReceipt(reqVO), WM_PRODUCT_RECPT_STATUS_NOT_PREPARE);
        // 断言：不校验工单、不更新
        verify(workOrderService, never()).validateWorkOrderConfirmed(anyLong());
        verify(productReceiptMapper, never()).updateById(any(MesWmProductReceiptDO.class));
    }

    @Test
    public void testDeleteProductReceipt_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿收货单）
        when(productReceiptMapper.selectById(eq(id))).thenReturn(MesWmProductReceiptDO.builder()
                .id(id).code("PR001").status(MesWmProductReceiptStatusEnum.PREPARE.getStatus()).build());

        // 调用
        productReceiptService.deleteProductReceipt(id);
        // 断言：级联删除明细、行和主表
        verify(productReceiptDetailService).deleteProductReceiptDetailByReceiptId(eq(id));
        verify(productReceiptLineService).deleteProductReceiptLineByReceiptId(eq(id));
        verify(productReceiptMapper).deleteById(eq(id));
    }

    @Test
    public void testDeleteProductReceipt_notPrepare() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行入库的收货单）
        when(productReceiptMapper.selectById(eq(id))).thenReturn(MesWmProductReceiptDO.builder()
                .id(id).code("PR001").status(MesWmProductReceiptStatusEnum.APPROVED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productReceiptService.deleteProductReceipt(id), WM_PRODUCT_RECPT_STATUS_NOT_PREPARE);
        // 断言：不删除任何数据
        verify(productReceiptDetailService, never()).deleteProductReceiptDetailByReceiptId(anyLong());
        verify(productReceiptLineService, never()).deleteProductReceiptLineByReceiptId(anyLong());
        verify(productReceiptMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testSubmitProductReceipt_notExists() {
        // 准备参数
        Long id = 1L;

        // 调用，并断言异常
        assertServiceException(() -> productReceiptService.submitProductReceipt(id), WM_PRODUCT_RECPT_NOT_EXISTS);
        // 断言：不查询行、不改状态
        verify(productReceiptLineService, never()).getProductReceiptLineListByReceiptId(anyLong());
        verify(productReceiptMapper, never()).updateById(any(MesWmProductReceiptDO.class));
    }

    @Test
    public void testSubmitProductReceipt_noLine() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿收货单，没有行）
        when(productReceiptMapper.selectById(eq(id))).thenReturn(MesWmProductReceiptDO.builder()
                .id(id).code("PR001").status(MesWmProductReceiptStatusEnum.PREPARE.getStatus()).build());
        when(productReceiptLineService.getProductReceiptLineListByReceiptId(eq(id))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> productReceiptService.submitProductReceipt(id), WM_PRODUCT_RECPT_NO_LINE);
        // 断言：保持草稿
        verify(productReceiptMapper, never()).updateById(any(MesWmProductReceiptDO.class));
    }

    @Test
    public void testSubmitProductReceipt_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿收货单，有一条行）
        when(productReceiptMapper.selectById(eq(id))).thenReturn(MesWmProductReceiptDO.builder()
                .id(id).code("PR001").status(MesWmProductReceiptStatusEnum.PREPARE.getStatus()).build());
        when(productReceiptLineService.getProductReceiptLineListByReceiptId(eq(id))).thenReturn(Collections.singletonList(
                MesWmProductReceiptLineDO.builder().id(11L).receiptId(id).quantity(new BigDecimal("10")).build()));

        // 调用
        productReceiptService.submitProductReceipt(id);
        // 断言：进入待上架状态
        ArgumentCaptor<MesWmProductReceiptDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductReceiptDO.class);
        verify(productReceiptMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductReceiptStatusEnum.APPROVING.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testStockProductReceipt_statusError() {
        // 准备参数
        Long id = 1L;
        // mock 方法（仍是草稿的收货单）
        when(productReceiptMapper.selectById(eq(id))).thenReturn(MesWmProductReceiptDO.builder()
                .id(id).code("PR001").status(MesWmProductReceiptStatusEnum.PREPARE.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productReceiptService.stockProductReceipt(id), WM_PRODUCT_RECPT_STATUS_ERROR);
        // 断言：不改状态
        verify(productReceiptMapper, never()).updateById(any(MesWmProductReceiptDO.class));
    }

    @Test
    public void testStockProductReceipt_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待上架的收货单）
        when(productReceiptMapper.selectById(eq(id))).thenReturn(MesWmProductReceiptDO.builder()
                .id(id).code("PR001").status(MesWmProductReceiptStatusEnum.APPROVING.getStatus()).build());

        // 调用
        productReceiptService.stockProductReceipt(id);
        // 断言：进入待执行入库状态，上架阶段不写库存流水
        ArgumentCaptor<MesWmProductReceiptDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductReceiptDO.class);
        verify(productReceiptMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductReceiptStatusEnum.APPROVED.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransaction(any());
    }

    @Test
    public void testCheckProductReceiptQuantity_shortage() {
        // 准备参数
        Long id = 1L;
        // mock 方法（行 11 拆两个库位足量上架，行 12 还差 0.01）
        when(productReceiptLineService.getProductReceiptLineListByReceiptId(eq(id))).thenReturn(Arrays.asList(
                MesWmProductReceiptLineDO.builder().id(11L).receiptId(id).quantity(new BigDecimal("10")).build(),
                MesWmProductReceiptLineDO.builder().id(12L).receiptId(id).quantity(new BigDecimal("5.50")).build()));
        when(productReceiptDetailService.getProductReceiptDetailListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmProductReceiptDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("4")).build(),
                MesWmProductReceiptDetailDO.builder().id(22L).lineId(11L).quantity(new BigDecimal("6")).build()));
        when(productReceiptDetailService.getProductReceiptDetailListByLineId(eq(12L))).thenReturn(Collections.singletonList(
                MesWmProductReceiptDetailDO.builder().id(23L).lineId(12L).quantity(new BigDecimal("5.49")).build()));

        // 调用
        Boolean result = productReceiptService.checkProductReceiptQuantity(id);
        // 断言
        assertFalse(result);
    }

    @Test
    public void testCheckProductReceiptQuantity_match() {
        // 准备参数
        Long id = 1L;
        // mock 方法（明细合计与行数量的小数位不同但数值相等）
        when(productReceiptLineService.getProductReceiptLineListByReceiptId(eq(id))).thenReturn(Collections.singletonList(
                MesWmProductReceiptLineDO.builder().id(11L).receiptId(id).quantity(new BigDecimal("3")).build()));
        when(productReceiptDetailService.getProductReceiptDetailListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmProductReceiptDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("1.250")).build(),
                MesWmProductReceiptDetailDO.builder().id(22L).lineId(11L).quantity(new BigDecimal("1.75")).build()));

        // 调用
        Boolean result = productReceiptService.checkProductReceiptQuantity(id);
        // 断言
        assertTrue(result);
    }

    @Test
    public void testFinishProductReceipt_statusNotApproved() {
        // 准备参数
        Long id = 1L;
        // mock 方法（仍在待上架的收货单）
        when(productReceiptMapper.selectById(eq(id))).thenReturn(MesWmProductReceiptDO.builder()
                .id(id).code("PR001").status(MesWmProductReceiptStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productReceiptService.finishProductReceipt(id), WM_PRODUCT_RECPT_STATUS_ERROR);
        // 断言：不查明细、不写库存流水、不改状态
        verify(productReceiptDetailService, never()).getProductReceiptDetailListByReceiptId(anyLong());
        verify(wmTransactionService, never()).createTransaction(any());
        verify(productReceiptMapper, never()).updateById(any(MesWmProductReceiptDO.class));
    }

    @Test
    public void testFinishProductReceipt_noDetail() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行入库的收货单，没有上架明细）
        when(productReceiptMapper.selectById(eq(id))).thenReturn(MesWmProductReceiptDO.builder()
                .id(id).code("PR001").status(MesWmProductReceiptStatusEnum.APPROVED.getStatus()).build());
        when(productReceiptDetailService.getProductReceiptDetailListByReceiptId(eq(id))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> productReceiptService.finishProductReceipt(id), WM_PRODUCT_RECPT_NO_DETAIL);
        // 断言：不查虚拟线边库、不写库存流水、不改状态
        verify(warehouseService, never()).getWarehouseByCode(any());
        verify(wmTransactionService, never()).createTransaction(any());
        verify(productReceiptMapper, never()).updateById(any(MesWmProductReceiptDO.class));
    }

    @Test
    public void testFinishProductReceipt_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行入库的收货单）
        when(productReceiptMapper.selectById(eq(id))).thenReturn(MesWmProductReceiptDO.builder()
                .id(id).code("PR001").status(MesWmProductReceiptStatusEnum.APPROVED.getStatus()).build());
        // mock 方法（行 11 带批次拆到两个库位，行 12 无批次一个库位）
        MesWmProductReceiptDetailDO detail21 = MesWmProductReceiptDetailDO.builder().id(21L).receiptId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("4")).batchId(31L)
                .warehouseId(41L).locationId(51L).areaId(61L).build();
        MesWmProductReceiptDetailDO detail22 = MesWmProductReceiptDetailDO.builder().id(22L).receiptId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("6")).batchId(31L)
                .warehouseId(42L).locationId(52L).areaId(62L).build();
        MesWmProductReceiptDetailDO detail23 = MesWmProductReceiptDetailDO.builder().id(23L).receiptId(id).lineId(12L)
                .itemId(102L).quantity(new BigDecimal("2.5"))
                .warehouseId(43L).locationId(53L).areaId(63L).build();
        when(productReceiptDetailService.getProductReceiptDetailListByReceiptId(eq(id)))
                .thenReturn(Arrays.asList(detail21, detail22, detail23));
        // mock 方法（虚拟线边库）
        mockVirtualWarehouse();
        // mock 方法（库存流水依次分配编号 1000、1001……）
        AtomicLong transactionIdSeq = new AtomicLong(1000L);
        when(wmTransactionService.createTransaction(any(MesWmTransactionSaveReqBO.class)))
                .thenAnswer(invocation -> transactionIdSeq.getAndIncrement());

        // 调用
        productReceiptService.finishProductReceipt(id);
        // 断言：每条明细先从虚拟线边库出库、再入实际库位，入库关联本条明细的出库流水
        ArgumentCaptor<MesWmTransactionSaveReqBO> transactionCaptor = ArgumentCaptor.forClass(MesWmTransactionSaveReqBO.class);
        verify(wmTransactionService, times(6)).createTransaction(transactionCaptor.capture());
        List<MesWmTransactionSaveReqBO> transactions = transactionCaptor.getAllValues();
        assertProductReceiptPair(transactions.get(0), transactions.get(1), detail21, 1000L);
        assertProductReceiptPair(transactions.get(2), transactions.get(3), detail22, 1002L);
        assertProductReceiptPair(transactions.get(4), transactions.get(5), detail23, 1004L);
        // 断言：收货单变为已完成
        ArgumentCaptor<MesWmProductReceiptDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductReceiptDO.class);
        verify(productReceiptMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductReceiptStatusEnum.FINISHED.getStatus(), updateCaptor.getValue().getStatus());
    }

    /**
     * 打桩虚拟线边库的仓库、库区、库位
     */
    private void mockVirtualWarehouse() {
        when(warehouseService.getWarehouseByCode(eq(MesWmWarehouseDO.WIP_VIRTUAL_WAREHOUSE)))
                .thenReturn(MesWmWarehouseDO.builder().id(VIRTUAL_WAREHOUSE_ID).build());
        when(locationService.getWarehouseLocationByCode(eq(MesWmWarehouseLocationDO.WIP_VIRTUAL_LOCATION)))
                .thenReturn(MesWmWarehouseLocationDO.builder().id(VIRTUAL_LOCATION_ID).build());
        when(areaService.getWarehouseAreaByCode(eq(MesWmWarehouseAreaDO.WIP_VIRTUAL_AREA)))
                .thenReturn(MesWmWarehouseAreaDO.builder().id(VIRTUAL_AREA_ID).build());
    }

    /**
     * 断言一条收货明细生成的出库、入库流水，并关联到收货单 PR001
     *
     * @param outTransaction 虚拟线边库出库流水
     * @param inTransaction 实际仓库入库流水
     * @param detail 收货明细
     * @param outTransactionId 出库流水创建后返回的编号
     */
    private static void assertProductReceiptPair(MesWmTransactionSaveReqBO outTransaction, MesWmTransactionSaveReqBO inTransaction,
                                                 MesWmProductReceiptDetailDO detail, Long outTransactionId) {
        // 出库：从虚拟线边库扣减明细数量，允许负库存
        assertEquals(MesWmTransactionTypeEnum.OUT.getType(), outTransaction.getType());
        assertEquals(detail.getItemId(), outTransaction.getItemId());
        assertEquals(0, detail.getQuantity().negate().compareTo(outTransaction.getQuantity()));
        assertEquals(detail.getBatchId(), outTransaction.getBatchId());
        assertEquals(VIRTUAL_WAREHOUSE_ID, outTransaction.getWarehouseId());
        assertEquals(VIRTUAL_LOCATION_ID, outTransaction.getLocationId());
        assertEquals(VIRTUAL_AREA_ID, outTransaction.getAreaId());
        assertFalse(outTransaction.getCheckFlag());
        assertEquals(MesBizTypeConstants.WM_PRODUCT_RECPT, outTransaction.getBizType());
        assertEquals(detail.getReceiptId(), outTransaction.getBizId());
        assertEquals("PR001", outTransaction.getBizCode());
        assertEquals(detail.getLineId(), outTransaction.getBizLineId());
        assertNull(outTransaction.getRelatedTransactionId());
        // 入库：向明细的库位增加相同数量
        assertEquals(MesWmTransactionTypeEnum.IN.getType(), inTransaction.getType());
        assertEquals(detail.getItemId(), inTransaction.getItemId());
        assertEquals(0, detail.getQuantity().compareTo(inTransaction.getQuantity()));
        assertEquals(detail.getBatchId(), inTransaction.getBatchId());
        assertEquals(detail.getWarehouseId(), inTransaction.getWarehouseId());
        assertEquals(detail.getLocationId(), inTransaction.getLocationId());
        assertEquals(detail.getAreaId(), inTransaction.getAreaId());
        assertEquals(MesBizTypeConstants.WM_PRODUCT_RECPT, inTransaction.getBizType());
        assertEquals(detail.getReceiptId(), inTransaction.getBizId());
        assertEquals("PR001", inTransaction.getBizCode());
        assertEquals(detail.getLineId(), inTransaction.getBizLineId());
        assertEquals(outTransactionId, inTransaction.getRelatedTransactionId());
    }

    @Test
    public void testCancelProductReceipt_finished() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已完成的收货单）
        when(productReceiptMapper.selectById(eq(id))).thenReturn(MesWmProductReceiptDO.builder()
                .id(id).code("PR001").status(MesWmProductReceiptStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productReceiptService.cancelProductReceipt(id), WM_PRODUCT_RECPT_CANCEL_NOT_ALLOWED);
        // 断言：不改状态
        verify(productReceiptMapper, never()).updateById(any(MesWmProductReceiptDO.class));
    }

    @Test
    public void testCancelProductReceipt_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行入库的收货单）
        when(productReceiptMapper.selectById(eq(id))).thenReturn(MesWmProductReceiptDO.builder()
                .id(id).code("PR001").status(MesWmProductReceiptStatusEnum.APPROVED.getStatus()).build());

        // 调用
        productReceiptService.cancelProductReceipt(id);
        // 断言：变为已取消，不写库存流水
        ArgumentCaptor<MesWmProductReceiptDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductReceiptDO.class);
        verify(productReceiptMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductReceiptStatusEnum.CANCELED.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransaction(any());
    }

    @Test
    public void testValidateProductReceiptEditable_approving() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待上架的收货单）
        MesWmProductReceiptDO receipt = MesWmProductReceiptDO.builder()
                .id(id).code("PR001").status(MesWmProductReceiptStatusEnum.APPROVING.getStatus()).build();
        when(productReceiptMapper.selectById(eq(id))).thenReturn(receipt);

        // 调用
        MesWmProductReceiptDO result = productReceiptService.validateProductReceiptEditable(id);
        // 断言
        assertSame(receipt, result);
    }

    @Test
    public void testValidateProductReceiptEditable_approved() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行入库的收货单）
        when(productReceiptMapper.selectById(eq(id))).thenReturn(MesWmProductReceiptDO.builder()
                .id(id).code("PR001").status(MesWmProductReceiptStatusEnum.APPROVED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productReceiptService.validateProductReceiptEditable(id),
                WM_PRODUCT_RECPT_STATUS_NOT_PREPARE);
    }

}
