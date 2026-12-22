package cn.iocoder.yudao.module.mes.service.wm.productissue;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.productissue.vo.MesWmProductIssueSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productissue.MesWmProductIssueDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productissue.MesWmProductIssueDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productissue.MesWmProductIssueLineDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseAreaDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseLocationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.productissue.MesWmProductIssueMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmProductIssueStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransactionTypeEnum;
import cn.iocoder.yudao.module.mes.service.md.workstation.MesMdWorkstationService;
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
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_ISSUE_CANCEL_NOT_ALLOWED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_ISSUE_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_ISSUE_DETAIL_QUANTITY_MISMATCH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_ISSUE_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_ISSUE_NO_DETAIL;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_ISSUE_NO_LINE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_ISSUE_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmProductIssueServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmProductIssueServiceImplTest extends BaseMockitoUnitTest {

    /**
     * 虚拟线边库的仓库、库区、库位编号
     */
    private static final Long VIRTUAL_WAREHOUSE_ID = 900L;
    private static final Long VIRTUAL_LOCATION_ID = 901L;
    private static final Long VIRTUAL_AREA_ID = 902L;

    @InjectMocks
    private MesWmProductIssueServiceImpl productIssueService;

    @Mock
    private MesWmProductIssueMapper issueMapper;
    @Mock
    private MesWmProductIssueLineService issueLineService;
    @Mock
    private MesWmProductIssueDetailService issueDetailService;
    @Mock
    private MesMdWorkstationService workstationService;
    @Mock
    private MesProWorkOrderService workOrderService;
    @Mock
    private MesWmTransactionService wmTransactionService;
    @Mock
    private MesWmWarehouseService warehouseService;
    @Mock
    private MesWmWarehouseLocationService locationService;
    @Mock
    private MesWmWarehouseAreaService areaService;

    @Test
    public void testCreateProductIssue_success() {
        // 准备参数
        MesWmProductIssueSaveReqVO reqVO = new MesWmProductIssueSaveReqVO();
        reqVO.setCode("PI001");
        reqVO.setWorkOrderId(201L);
        reqVO.setWorkstationId(301L);
        // mock 方法（编码未被占用）
        when(issueMapper.selectByCode(eq("PI001"))).thenReturn(null);
        // mock 方法（插入后分配编号 1）
        when(issueMapper.insert(any(MesWmProductIssueDO.class))).thenAnswer(invocation -> {
            ((MesWmProductIssueDO) invocation.getArgument(0)).setId(1L);
            return 1;
        });

        // 调用
        Long id = productIssueService.createProductIssue(reqVO);
        // 断言：校验工单已确认、工作站可用
        verify(workOrderService).validateWorkOrderConfirmed(eq(201L));
        verify(workstationService).validateWorkstationExistsAndEnable(eq(301L));
        // 断言：以草稿状态插入
        assertEquals(1L, id);
        ArgumentCaptor<MesWmProductIssueDO> insertCaptor = ArgumentCaptor.forClass(MesWmProductIssueDO.class);
        verify(issueMapper).insert(insertCaptor.capture());
        assertEquals("PI001", insertCaptor.getValue().getCode());
        assertEquals(201L, insertCaptor.getValue().getWorkOrderId());
        assertEquals(301L, insertCaptor.getValue().getWorkstationId());
        assertEquals(MesWmProductIssueStatusEnum.PREPARE.getStatus(), insertCaptor.getValue().getStatus());
    }

    @Test
    public void testCreateProductIssue_codeDuplicate() {
        // 准备参数
        MesWmProductIssueSaveReqVO reqVO = new MesWmProductIssueSaveReqVO();
        reqVO.setCode("PI001");
        reqVO.setWorkOrderId(201L);
        // mock 方法（编码已被领料单 2 占用）
        when(issueMapper.selectByCode(eq("PI001"))).thenReturn(MesWmProductIssueDO.builder().id(2L).code("PI001").build());

        // 调用，并断言异常
        assertServiceException(() -> productIssueService.createProductIssue(reqVO), WM_PRODUCT_ISSUE_CODE_DUPLICATE);
        // 断言：不再校验工单，不插入
        verify(workOrderService, never()).validateWorkOrderConfirmed(anyLong());
        verify(issueMapper, never()).insert(any(MesWmProductIssueDO.class));
    }

    @Test
    public void testCreateProductIssue_workOrderNotConfirmed() {
        // 准备参数
        MesWmProductIssueSaveReqVO reqVO = new MesWmProductIssueSaveReqVO();
        reqVO.setCode("PI001");
        reqVO.setWorkOrderId(201L);
        reqVO.setWorkstationId(301L);
        // mock 方法（编码未被占用）
        when(issueMapper.selectByCode(eq("PI001"))).thenReturn(null);
        // mock 方法（工单未确认）
        when(workOrderService.validateWorkOrderConfirmed(eq(201L))).thenThrow(exception(PRO_WORK_ORDER_NOT_CONFIRMED));

        // 调用，并断言异常
        assertServiceException(() -> productIssueService.createProductIssue(reqVO), PRO_WORK_ORDER_NOT_CONFIRMED);
        // 断言：不再校验工作站，不插入
        verify(workstationService, never()).validateWorkstationExistsAndEnable(anyLong());
        verify(issueMapper, never()).insert(any(MesWmProductIssueDO.class));
    }

    @Test
    public void testUpdateProductIssue_success() {
        // 准备参数（未选工作站）
        MesWmProductIssueSaveReqVO reqVO = new MesWmProductIssueSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("PI001");
        reqVO.setWorkOrderId(202L);
        // mock 方法（草稿领料单）
        when(issueMapper.selectById(eq(1L))).thenReturn(MesWmProductIssueDO.builder().id(1L).code("PI001")
                .workOrderId(201L).status(MesWmProductIssueStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（编码由本单占用）
        when(issueMapper.selectByCode(eq("PI001"))).thenReturn(MesWmProductIssueDO.builder().id(1L).code("PI001").build());

        // 调用
        productIssueService.updateProductIssue(reqVO);
        // 断言：未选工作站时不校验工作站
        verify(workOrderService).validateWorkOrderConfirmed(eq(202L));
        verify(workstationService, never()).validateWorkstationExistsAndEnable(anyLong());
        // 断言：更新主表
        ArgumentCaptor<MesWmProductIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductIssueDO.class);
        verify(issueMapper).updateById(updateCaptor.capture());
        assertEquals(1L, updateCaptor.getValue().getId());
        assertEquals(202L, updateCaptor.getValue().getWorkOrderId());
    }

    @Test
    public void testUpdateProductIssue_notPrepare() {
        // 准备参数
        MesWmProductIssueSaveReqVO reqVO = new MesWmProductIssueSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("PI001");
        reqVO.setWorkOrderId(201L);
        // mock 方法（已提交、待拣货的领料单）
        when(issueMapper.selectById(eq(1L))).thenReturn(MesWmProductIssueDO.builder().id(1L).code("PI001")
                .status(MesWmProductIssueStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productIssueService.updateProductIssue(reqVO), WM_PRODUCT_ISSUE_STATUS_INVALID);
        // 断言：不校验关联数据、不更新
        verify(issueMapper, never()).selectByCode(anyString());
        verify(workOrderService, never()).validateWorkOrderConfirmed(anyLong());
        verify(issueMapper, never()).updateById(any(MesWmProductIssueDO.class));
    }

    @Test
    public void testDeleteProductIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿领料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.PREPARE.getStatus()).build());

        // 调用
        productIssueService.deleteProductIssue(id);
        // 断言：级联删除明细、行和主表
        verify(issueDetailService).deleteProductIssueDetailByIssueId(eq(id));
        verify(issueLineService).deleteProductIssueLineByIssueId(eq(id));
        verify(issueMapper).deleteById(eq(id));
    }

    @Test
    public void testDeleteProductIssue_notPrepare() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已完成的领料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productIssueService.deleteProductIssue(id), WM_PRODUCT_ISSUE_STATUS_INVALID);
        // 断言：不删除任何数据
        verify(issueDetailService, never()).deleteProductIssueDetailByIssueId(anyLong());
        verify(issueLineService, never()).deleteProductIssueLineByIssueId(anyLong());
        verify(issueMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testSubmitProductIssue_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> productIssueService.submitProductIssue(1L), WM_PRODUCT_ISSUE_NOT_EXISTS);
        // 断言：不查询行、不改状态
        verify(issueLineService, never()).getProductIssueLineListByIssueId(anyLong());
        verify(issueMapper, never()).updateById(any(MesWmProductIssueDO.class));
    }

    @Test
    public void testSubmitProductIssue_noLine() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿领料单，没有行）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.PREPARE.getStatus()).build());
        when(issueLineService.getProductIssueLineListByIssueId(eq(id))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> productIssueService.submitProductIssue(id), WM_PRODUCT_ISSUE_NO_LINE);
        // 断言：保持草稿
        verify(issueMapper, never()).updateById(any(MesWmProductIssueDO.class));
    }

    @Test
    public void testSubmitProductIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿领料单，有一条行）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.PREPARE.getStatus()).build());
        when(issueLineService.getProductIssueLineListByIssueId(eq(id))).thenReturn(Collections.singletonList(
                MesWmProductIssueLineDO.builder().id(11L).issueId(id).quantity(new BigDecimal("10")).build()));

        // 调用
        productIssueService.submitProductIssue(id);
        // 断言：进入待拣货状态
        ArgumentCaptor<MesWmProductIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductIssueDO.class);
        verify(issueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductIssueStatusEnum.APPROVING.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testStockProductIssue_notApproving() {
        // 准备参数
        Long id = 1L;
        // mock 方法（仍是草稿的领料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.PREPARE.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productIssueService.stockProductIssue(id), WM_PRODUCT_ISSUE_STATUS_INVALID);
        // 断言：不核对明细、不改状态
        verify(issueLineService, never()).getProductIssueLineListByIssueId(anyLong());
        verify(issueMapper, never()).updateById(any(MesWmProductIssueDO.class));
    }

    @Test
    public void testStockProductIssue_detailQuantityMismatch() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待拣货的领料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.APPROVING.getStatus()).build());
        // mock 方法（行 11 拆两个库位足量拣货，行 12 还差 0.01）
        when(issueLineService.getProductIssueLineListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmProductIssueLineDO.builder().id(11L).issueId(id).quantity(new BigDecimal("10")).build(),
                MesWmProductIssueLineDO.builder().id(12L).issueId(id).quantity(new BigDecimal("5.50")).build()));
        when(issueDetailService.getProductIssueDetailListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmProductIssueDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("4")).build(),
                MesWmProductIssueDetailDO.builder().id(22L).lineId(11L).quantity(new BigDecimal("6")).build()));
        when(issueDetailService.getProductIssueDetailListByLineId(eq(12L))).thenReturn(Collections.singletonList(
                MesWmProductIssueDetailDO.builder().id(23L).lineId(12L).quantity(new BigDecimal("5.49")).build()));

        // 调用，并断言异常
        assertServiceException(() -> productIssueService.stockProductIssue(id), WM_PRODUCT_ISSUE_DETAIL_QUANTITY_MISMATCH);
        // 断言：保持待拣货
        verify(issueMapper, never()).updateById(any(MesWmProductIssueDO.class));
    }

    @Test
    public void testStockProductIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待拣货的领料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.APPROVING.getStatus()).build());
        // mock 方法（行 11 的明细合计与行数量小数位不同但数值相等，行 12 未填数量不参与核对）
        when(issueLineService.getProductIssueLineListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmProductIssueLineDO.builder().id(11L).issueId(id).quantity(new BigDecimal("3")).build(),
                MesWmProductIssueLineDO.builder().id(12L).issueId(id).build()));
        when(issueDetailService.getProductIssueDetailListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmProductIssueDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("1.250")).build(),
                MesWmProductIssueDetailDO.builder().id(22L).lineId(11L).quantity(new BigDecimal("1.75")).build()));
        when(issueDetailService.getProductIssueDetailListByLineId(eq(12L))).thenReturn(Collections.singletonList(
                MesWmProductIssueDetailDO.builder().id(23L).lineId(12L).quantity(new BigDecimal("7")).build()));

        // 调用
        productIssueService.stockProductIssue(id);
        // 断言：进入待执行领出状态，拣货阶段不写库存流水
        ArgumentCaptor<MesWmProductIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductIssueDO.class);
        verify(issueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductIssueStatusEnum.APPROVED.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransaction(any());
    }

    @Test
    public void testFinishProductIssue_notApproved() {
        // 准备参数
        Long id = 1L;
        // mock 方法（仍在待拣货的领料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productIssueService.finishProductIssue(id), WM_PRODUCT_ISSUE_STATUS_INVALID);
        // 断言：不写库存流水、不改状态
        verify(issueDetailService, never()).getProductIssueDetailListByIssueId(anyLong());
        verify(wmTransactionService, never()).createTransaction(any());
        verify(issueMapper, never()).updateById(any(MesWmProductIssueDO.class));
    }

    @Test
    public void testFinishProductIssue_noDetail() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行领出的领料单，没有拣货明细）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.APPROVED.getStatus()).build());
        when(issueDetailService.getProductIssueDetailListByIssueId(eq(id))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> productIssueService.finishProductIssue(id), WM_PRODUCT_ISSUE_NO_DETAIL);
        // 断言：不核对数量、不查虚拟线边库、不写库存流水、不改状态
        verify(issueLineService, never()).getProductIssueLineListByIssueId(anyLong());
        verify(warehouseService, never()).getWarehouseByCode(anyString());
        verify(wmTransactionService, never()).createTransaction(any());
        verify(issueMapper, never()).updateById(any(MesWmProductIssueDO.class));
    }

    @Test
    public void testFinishProductIssue_detailQuantityMismatch() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行领出的领料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.APPROVED.getStatus()).build());
        // mock 方法（行 11 需领 5，明细只拣了 4）
        MesWmProductIssueDetailDO detail = MesWmProductIssueDetailDO.builder().id(21L).issueId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("4")).build();
        when(issueDetailService.getProductIssueDetailListByIssueId(eq(id))).thenReturn(Collections.singletonList(detail));
        when(issueLineService.getProductIssueLineListByIssueId(eq(id))).thenReturn(Collections.singletonList(
                MesWmProductIssueLineDO.builder().id(11L).issueId(id).quantity(new BigDecimal("5")).build()));
        when(issueDetailService.getProductIssueDetailListByLineId(eq(11L))).thenReturn(Collections.singletonList(detail));

        // 调用，并断言异常
        assertServiceException(() -> productIssueService.finishProductIssue(id), WM_PRODUCT_ISSUE_DETAIL_QUANTITY_MISMATCH);
        // 断言：不写库存流水、不改状态
        verify(wmTransactionService, never()).createTransaction(any());
        verify(issueMapper, never()).updateById(any(MesWmProductIssueDO.class));
    }

    @Test
    public void testFinishProductIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行领出的领料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.APPROVED.getStatus()).build());
        // mock 方法（明细 21 带批次，明细 22 无批次，分别从不同库位拣货）
        MesWmProductIssueDetailDO detail21 = MesWmProductIssueDetailDO.builder().id(21L).issueId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("4")).batchId(31L).batchCode("B31")
                .warehouseId(41L).locationId(51L).areaId(61L).build();
        MesWmProductIssueDetailDO detail22 = MesWmProductIssueDetailDO.builder().id(22L).issueId(id).lineId(12L)
                .itemId(102L).quantity(new BigDecimal("2.5"))
                .warehouseId(42L).locationId(52L).areaId(62L).build();
        when(issueDetailService.getProductIssueDetailListByIssueId(eq(id))).thenReturn(Arrays.asList(detail21, detail22));
        // mock 方法（行数量与明细数量一致）
        when(issueLineService.getProductIssueLineListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmProductIssueLineDO.builder().id(11L).issueId(id).quantity(new BigDecimal("4")).build(),
                MesWmProductIssueLineDO.builder().id(12L).issueId(id).quantity(new BigDecimal("2.50")).build()));
        when(issueDetailService.getProductIssueDetailListByLineId(eq(11L))).thenReturn(Collections.singletonList(detail21));
        when(issueDetailService.getProductIssueDetailListByLineId(eq(12L))).thenReturn(Collections.singletonList(detail22));
        // mock 方法（虚拟线边库）
        mockVirtualWarehouse();
        // mock 方法（库存流水依次分配编号 1000、1001……）
        AtomicLong transactionIdSeq = new AtomicLong(1000L);
        when(wmTransactionService.createTransaction(any(MesWmTransactionSaveReqBO.class)))
                .thenAnswer(invocation -> transactionIdSeq.getAndIncrement());

        // 调用
        productIssueService.finishProductIssue(id);
        // 断言：每条明细先从实际库位出库、再入虚拟线边库，入库关联本条明细的出库流水
        ArgumentCaptor<MesWmTransactionSaveReqBO> transactionCaptor = ArgumentCaptor.forClass(MesWmTransactionSaveReqBO.class);
        verify(wmTransactionService, times(4)).createTransaction(transactionCaptor.capture());
        List<MesWmTransactionSaveReqBO> transactions = transactionCaptor.getAllValues();
        assertProductIssuePair(transactions.get(0), transactions.get(1), detail21, 1000L);
        assertProductIssuePair(transactions.get(2), transactions.get(3), detail22, 1002L);
        // 断言：领料单变为已完成，并记录领料日期
        ArgumentCaptor<MesWmProductIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductIssueDO.class);
        verify(issueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductIssueStatusEnum.FINISHED.getStatus(), updateCaptor.getValue().getStatus());
        assertNotNull(updateCaptor.getValue().getIssueDate());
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
     * 断言一条领料明细生成的出库、入库流水，并关联到领料单 PI001
     *
     * @param outTransaction 实际仓库出库流水
     * @param inTransaction 虚拟线边库入库流水
     * @param detail 领料明细
     * @param outTransactionId 出库流水创建后返回的编号
     */
    private static void assertProductIssuePair(MesWmTransactionSaveReqBO outTransaction, MesWmTransactionSaveReqBO inTransaction,
                                               MesWmProductIssueDetailDO detail, Long outTransactionId) {
        // 出库：从明细的实际库位扣减数量（负数）
        assertEquals(MesWmTransactionTypeEnum.OUT.getType(), outTransaction.getType());
        assertEquals(detail.getItemId(), outTransaction.getItemId());
        assertEquals(0, detail.getQuantity().negate().compareTo(outTransaction.getQuantity()));
        assertEquals(detail.getBatchId(), outTransaction.getBatchId());
        assertEquals(detail.getBatchCode(), outTransaction.getBatchCode());
        assertEquals(detail.getWarehouseId(), outTransaction.getWarehouseId());
        assertEquals(detail.getLocationId(), outTransaction.getLocationId());
        assertEquals(detail.getAreaId(), outTransaction.getAreaId());
        assertEquals(MesBizTypeConstants.WM_ISSUE, outTransaction.getBizType());
        assertEquals(detail.getIssueId(), outTransaction.getBizId());
        assertEquals("PI001", outTransaction.getBizCode());
        assertEquals(detail.getLineId(), outTransaction.getBizLineId());
        assertNull(outTransaction.getRelatedTransactionId());
        // 入库：向虚拟线边库增加相同数量（正数）
        assertEquals(MesWmTransactionTypeEnum.IN.getType(), inTransaction.getType());
        assertEquals(detail.getItemId(), inTransaction.getItemId());
        assertEquals(0, detail.getQuantity().compareTo(inTransaction.getQuantity()));
        assertEquals(detail.getBatchId(), inTransaction.getBatchId());
        assertEquals(detail.getBatchCode(), inTransaction.getBatchCode());
        assertEquals(VIRTUAL_WAREHOUSE_ID, inTransaction.getWarehouseId());
        assertEquals(VIRTUAL_LOCATION_ID, inTransaction.getLocationId());
        assertEquals(VIRTUAL_AREA_ID, inTransaction.getAreaId());
        assertEquals(MesBizTypeConstants.WM_ISSUE, inTransaction.getBizType());
        assertEquals(detail.getIssueId(), inTransaction.getBizId());
        assertEquals("PI001", inTransaction.getBizCode());
        assertEquals(detail.getLineId(), inTransaction.getBizLineId());
        assertEquals(outTransactionId, inTransaction.getRelatedTransactionId());
    }

    @Test
    public void testCancelProductIssue_finished() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已完成的领料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productIssueService.cancelProductIssue(id), WM_PRODUCT_ISSUE_CANCEL_NOT_ALLOWED);
        // 断言：不改状态
        verify(issueMapper, never()).updateById(any(MesWmProductIssueDO.class));
    }

    @Test
    public void testCancelProductIssue_canceled() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已取消的领料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.CANCELED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productIssueService.cancelProductIssue(id), WM_PRODUCT_ISSUE_CANCEL_NOT_ALLOWED);
        // 断言：不改状态
        verify(issueMapper, never()).updateById(any(MesWmProductIssueDO.class));
    }

    @Test
    public void testCancelProductIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行领出的领料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmProductIssueDO.builder()
                .id(id).code("PI001").status(MesWmProductIssueStatusEnum.APPROVED.getStatus()).build());

        // 调用
        productIssueService.cancelProductIssue(id);
        // 断言：变为已取消，不写库存流水
        ArgumentCaptor<MesWmProductIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductIssueDO.class);
        verify(issueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductIssueStatusEnum.CANCELED.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransaction(any());
    }

}
