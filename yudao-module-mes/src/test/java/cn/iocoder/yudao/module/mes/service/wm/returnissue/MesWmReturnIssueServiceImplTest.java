package cn.iocoder.yudao.module.mes.service.wm.returnissue;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.returnissue.vo.MesWmReturnIssueSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnissue.MesWmReturnIssueDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnissue.MesWmReturnIssueDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnissue.MesWmReturnIssueLineDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseAreaDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseLocationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.returnissue.MesWmReturnIssueMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmQualityStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmReturnIssueStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransactionTypeEnum;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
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
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_WORK_ORDER_NOT_CONFIRMED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_RETURN_ISSUE_CANCEL_NOT_ALLOWED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_RETURN_ISSUE_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_RETURN_ISSUE_DETAIL_QUANTITY_MISMATCH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_RETURN_ISSUE_NOT_APPROVED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_RETURN_ISSUE_NOT_APPROVING;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_RETURN_ISSUE_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_RETURN_ISSUE_NOT_PREPARE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_RETURN_ISSUE_NO_LINE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmReturnIssueServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmReturnIssueServiceImplTest extends BaseMockitoUnitTest {

    /**
     * 虚拟线边库的仓库、库区、库位编号
     */
    private static final Long VIRTUAL_WAREHOUSE_ID = 900L;
    private static final Long VIRTUAL_LOCATION_ID = 901L;
    private static final Long VIRTUAL_AREA_ID = 902L;

    @InjectMocks
    private MesWmReturnIssueServiceImpl returnIssueService;

    @Mock
    private MesWmReturnIssueMapper issueMapper;
    @Mock
    private MesWmReturnIssueLineService issueLineService;
    @Mock
    private MesWmReturnIssueDetailService issueDetailService;
    @Mock
    private MesMdWorkstationService workstationService;
    @Mock
    private MesProWorkOrderService workOrderService;
    @Mock
    private MesMdItemService itemService;
    @Mock
    private MesWmTransactionService wmTransactionService;
    @Mock
    private MesWmWarehouseService warehouseService;
    @Mock
    private MesWmWarehouseLocationService locationService;
    @Mock
    private MesWmWarehouseAreaService areaService;

    @Test
    public void testCreateReturnIssue_success() {
        // 准备参数
        MesWmReturnIssueSaveReqVO reqVO = new MesWmReturnIssueSaveReqVO();
        reqVO.setCode("RI001");
        reqVO.setName("生产退料");
        reqVO.setWorkOrderId(201L);
        reqVO.setWorkstationId(301L);
        reqVO.setType(1);
        // mock 方法（编码未被占用）
        when(issueMapper.selectByCode(eq("RI001"))).thenReturn(null);
        // mock 方法（插入后分配编号 1）
        when(issueMapper.insert(any(MesWmReturnIssueDO.class))).thenAnswer(invocation -> {
            ((MesWmReturnIssueDO) invocation.getArgument(0)).setId(1L);
            return 1;
        });

        // 调用
        Long id = returnIssueService.createReturnIssue(reqVO);
        // 断言：校验工单已确认、工作站可用
        verify(workOrderService).validateWorkOrderConfirmed(eq(201L));
        verify(workstationService).validateWorkstationExistsAndEnable(eq(301L));
        // 断言：以草稿状态插入
        assertEquals(1L, id);
        ArgumentCaptor<MesWmReturnIssueDO> insertCaptor = ArgumentCaptor.forClass(MesWmReturnIssueDO.class);
        verify(issueMapper).insert(insertCaptor.capture());
        assertEquals("RI001", insertCaptor.getValue().getCode());
        assertEquals(201L, insertCaptor.getValue().getWorkOrderId());
        assertEquals(1, insertCaptor.getValue().getType());
        assertEquals(MesWmReturnIssueStatusEnum.PREPARE.getStatus(), insertCaptor.getValue().getStatus());
    }

    @Test
    public void testCreateReturnIssue_codeDuplicate() {
        // 准备参数
        MesWmReturnIssueSaveReqVO reqVO = new MesWmReturnIssueSaveReqVO();
        reqVO.setCode("RI001");
        reqVO.setWorkOrderId(201L);
        // mock 方法（编码已被退料单 2 占用）
        when(issueMapper.selectByCode(eq("RI001"))).thenReturn(MesWmReturnIssueDO.builder().id(2L).code("RI001").build());

        // 调用，并断言异常
        assertServiceException(() -> returnIssueService.createReturnIssue(reqVO), WM_RETURN_ISSUE_CODE_DUPLICATE);
        // 断言：不再校验工单，不插入
        verify(workOrderService, never()).validateWorkOrderConfirmed(anyLong());
        verify(issueMapper, never()).insert(any(MesWmReturnIssueDO.class));
    }

    @Test
    public void testCreateReturnIssue_workOrderNotConfirmed() {
        // 准备参数
        MesWmReturnIssueSaveReqVO reqVO = new MesWmReturnIssueSaveReqVO();
        reqVO.setCode("RI001");
        reqVO.setWorkOrderId(201L);
        reqVO.setWorkstationId(301L);
        // mock 方法（编码未被占用）
        when(issueMapper.selectByCode(eq("RI001"))).thenReturn(null);
        // mock 方法（工单未确认）
        when(workOrderService.validateWorkOrderConfirmed(eq(201L))).thenThrow(exception(PRO_WORK_ORDER_NOT_CONFIRMED));

        // 调用，并断言异常
        assertServiceException(() -> returnIssueService.createReturnIssue(reqVO), PRO_WORK_ORDER_NOT_CONFIRMED);
        // 断言：不再校验工作站，不插入
        verify(workstationService, never()).validateWorkstationExistsAndEnable(anyLong());
        verify(issueMapper, never()).insert(any(MesWmReturnIssueDO.class));
    }

    @Test
    public void testUpdateReturnIssue_typeChanged() {
        // 准备参数（未选工作站，退料类型 1 改为 2）
        MesWmReturnIssueSaveReqVO reqVO = new MesWmReturnIssueSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("RI001");
        reqVO.setWorkOrderId(201L);
        reqVO.setType(2);
        // mock 方法（草稿退料单）
        when(issueMapper.selectById(eq(1L))).thenReturn(MesWmReturnIssueDO.builder().id(1L).code("RI001")
                .type(1).status(MesWmReturnIssueStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（编码由本单占用）
        when(issueMapper.selectByCode(eq("RI001"))).thenReturn(MesWmReturnIssueDO.builder().id(1L).code("RI001").build());

        // 调用
        returnIssueService.updateReturnIssue(reqVO);
        // 断言：更新主表
        ArgumentCaptor<MesWmReturnIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmReturnIssueDO.class);
        verify(issueMapper).updateById(updateCaptor.capture());
        assertEquals(1L, updateCaptor.getValue().getId());
        assertEquals(2, updateCaptor.getValue().getType());
        // 断言：未选工作站时不校验工作站
        verify(workOrderService).validateWorkOrderConfirmed(eq(201L));
        verify(workstationService, never()).validateWorkstationExistsAndEnable(anyLong());
        // 断言：按新的退料类型刷新行的质量状态
        verify(issueLineService).updateReturnIssueQualityStatusByIssueId(eq(1L), eq(2));
    }

    @Test
    public void testUpdateReturnIssue_typeUnchanged() {
        // 准备参数（退料类型不变）
        MesWmReturnIssueSaveReqVO reqVO = new MesWmReturnIssueSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("RI001");
        reqVO.setWorkOrderId(201L);
        reqVO.setWorkstationId(301L);
        reqVO.setType(1);
        // mock 方法（草稿退料单）
        when(issueMapper.selectById(eq(1L))).thenReturn(MesWmReturnIssueDO.builder().id(1L).code("RI001")
                .type(1).status(MesWmReturnIssueStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（编码未被占用）
        when(issueMapper.selectByCode(eq("RI001"))).thenReturn(null);

        // 调用
        returnIssueService.updateReturnIssue(reqVO);
        // 断言：更新主表，校验工作站
        verify(issueMapper).updateById(any(MesWmReturnIssueDO.class));
        verify(workstationService).validateWorkstationExistsAndEnable(eq(301L));
        // 断言：不刷新行的质量状态
        verify(issueLineService, never()).updateReturnIssueQualityStatusByIssueId(anyLong(), anyInt());
    }

    @Test
    public void testUpdateReturnIssue_notPrepare() {
        // 准备参数
        MesWmReturnIssueSaveReqVO reqVO = new MesWmReturnIssueSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("RI001");
        reqVO.setType(2);
        // mock 方法（已提交、待上架的退料单）
        when(issueMapper.selectById(eq(1L))).thenReturn(MesWmReturnIssueDO.builder().id(1L).code("RI001")
                .type(1).status(MesWmReturnIssueStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnIssueService.updateReturnIssue(reqVO), WM_RETURN_ISSUE_NOT_PREPARE);
        // 断言：不校验关联数据、不更新
        verify(issueMapper, never()).selectByCode(anyString());
        verify(issueMapper, never()).updateById(any(MesWmReturnIssueDO.class));
        verify(issueLineService, never()).updateReturnIssueQualityStatusByIssueId(anyLong(), anyInt());
    }

    @Test
    public void testDeleteReturnIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿退料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmReturnIssueDO.builder()
                .id(id).code("RI001").status(MesWmReturnIssueStatusEnum.PREPARE.getStatus()).build());

        // 调用
        returnIssueService.deleteReturnIssue(id);
        // 断言：级联删除明细、行和主表
        verify(issueDetailService).deleteReturnIssueDetailByIssueId(eq(id));
        verify(issueLineService).deleteReturnIssueLineByIssueId(eq(id));
        verify(issueMapper).deleteById(eq(id));
    }

    @Test
    public void testDeleteReturnIssue_notExists() {
        // 准备参数
        Long id = 1L;

        // 调用，并断言异常
        assertServiceException(() -> returnIssueService.deleteReturnIssue(id), WM_RETURN_ISSUE_NOT_EXISTS);
        // 断言：不删除任何数据
        verify(issueDetailService, never()).deleteReturnIssueDetailByIssueId(anyLong());
        verify(issueLineService, never()).deleteReturnIssueLineByIssueId(anyLong());
        verify(issueMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testSubmitReturnIssue_notPrepare() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已提交、待检验的退料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmReturnIssueDO.builder()
                .id(id).code("RI001").status(MesWmReturnIssueStatusEnum.CONFIRMED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnIssueService.submitReturnIssue(id), WM_RETURN_ISSUE_NOT_PREPARE);
        // 断言：不查询行、不改状态
        verify(issueLineService, never()).getReturnIssueLineListByIssueId(anyLong());
        verify(issueMapper, never()).updateById(any(MesWmReturnIssueDO.class));
    }

    @Test
    public void testSubmitReturnIssue_noLine() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿退料单，没有行）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmReturnIssueDO.builder()
                .id(id).code("RI001").status(MesWmReturnIssueStatusEnum.PREPARE.getStatus()).build());
        when(issueLineService.getReturnIssueLineListByIssueId(eq(id))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> returnIssueService.submitReturnIssue(id), WM_RETURN_ISSUE_NO_LINE);
        // 断言：保持草稿
        verify(issueMapper, never()).updateById(any(MesWmReturnIssueDO.class));
    }

    @Test
    public void testSubmitReturnIssue_hasPendingQc() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿退料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmReturnIssueDO.builder()
                .id(id).code("RI001").status(MesWmReturnIssueStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（行 11 合格，行 12 待检验）
        when(issueLineService.getReturnIssueLineListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmReturnIssueLineDO.builder().id(11L).issueId(id).qualityStatus(MesWmQualityStatusEnum.PASS.getStatus()).build(),
                MesWmReturnIssueLineDO.builder().id(12L).issueId(id).qualityStatus(MesWmQualityStatusEnum.PENDING.getStatus()).build()));

        // 调用
        returnIssueService.submitReturnIssue(id);
        // 断言：有待检验物料，进入待检验状态
        ArgumentCaptor<MesWmReturnIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmReturnIssueDO.class);
        verify(issueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmReturnIssueStatusEnum.CONFIRMED.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testSubmitReturnIssue_noPendingQc() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿退料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmReturnIssueDO.builder()
                .id(id).code("RI001").status(MesWmReturnIssueStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（所有行均已合格）
        when(issueLineService.getReturnIssueLineListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmReturnIssueLineDO.builder().id(11L).issueId(id).qualityStatus(MesWmQualityStatusEnum.PASS.getStatus()).build(),
                MesWmReturnIssueLineDO.builder().id(12L).issueId(id).qualityStatus(MesWmQualityStatusEnum.PASS.getStatus()).build()));

        // 调用
        returnIssueService.submitReturnIssue(id);
        // 断言：无待检验物料，直接进入待上架状态
        ArgumentCaptor<MesWmReturnIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmReturnIssueDO.class);
        verify(issueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmReturnIssueStatusEnum.APPROVING.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testStockReturnIssue_notApproving() {
        // 准备参数
        Long id = 1L;
        // mock 方法（仍在待检验的退料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmReturnIssueDO.builder()
                .id(id).code("RI001").status(MesWmReturnIssueStatusEnum.CONFIRMED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnIssueService.stockReturnIssue(id), WM_RETURN_ISSUE_NOT_APPROVING);
        // 断言：不核对明细、不改状态
        verify(issueLineService, never()).getReturnIssueLineListByIssueId(anyLong());
        verify(issueDetailService, never()).getReturnIssueDetailListByIssueId(anyLong());
        verify(issueMapper, never()).updateById(any(MesWmReturnIssueDO.class));
    }

    @Test
    public void testStockReturnIssue_detailQuantityShortage() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待上架的退料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmReturnIssueDO.builder()
                .id(id).code("RI001").status(MesWmReturnIssueStatusEnum.APPROVING.getStatus()).build());
        // mock 方法（行 11 拆两个库位足量上架，行 12 还差 0.01）
        when(issueLineService.getReturnIssueLineListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmReturnIssueLineDO.builder().id(11L).issueId(id).itemId(101L).quantity(new BigDecimal("10")).build(),
                MesWmReturnIssueLineDO.builder().id(12L).issueId(id).itemId(102L).quantity(new BigDecimal("5.50")).build()));
        when(issueDetailService.getReturnIssueDetailListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmReturnIssueDetailDO.builder().id(21L).issueId(id).lineId(11L).quantity(new BigDecimal("4")).build(),
                MesWmReturnIssueDetailDO.builder().id(23L).issueId(id).lineId(12L).quantity(new BigDecimal("5.49")).build(),
                MesWmReturnIssueDetailDO.builder().id(22L).issueId(id).lineId(11L).quantity(new BigDecimal("6")).build()));
        // mock 方法（行 12 的物料，用于拼接提示）
        when(itemService.validateItemExistsAndEnable(eq(102L))).thenReturn(MesMdItemDO.builder()
                .id(102L).code("M102").name("物料 102").build());

        // 调用，并断言异常
        assertServiceExceptionCode(() -> returnIssueService.stockReturnIssue(id), WM_RETURN_ISSUE_DETAIL_QUANTITY_MISMATCH);
        // 断言：只查询未上架完成的行的物料，保持待上架
        verify(itemService, never()).validateItemExistsAndEnable(eq(101L));
        verify(issueMapper, never()).updateById(any(MesWmReturnIssueDO.class));
    }

    @Test
    public void testStockReturnIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待上架的退料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmReturnIssueDO.builder()
                .id(id).code("RI001").status(MesWmReturnIssueStatusEnum.APPROVING.getStatus()).build());
        // mock 方法（明细合计与行数量的小数位不同但数值相等）
        when(issueLineService.getReturnIssueLineListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmReturnIssueLineDO.builder().id(11L).issueId(id).itemId(101L).quantity(new BigDecimal("3")).build(),
                MesWmReturnIssueLineDO.builder().id(12L).issueId(id).itemId(102L).quantity(new BigDecimal("2")).build()));
        when(issueDetailService.getReturnIssueDetailListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmReturnIssueDetailDO.builder().id(21L).issueId(id).lineId(11L).quantity(new BigDecimal("1.250")).build(),
                MesWmReturnIssueDetailDO.builder().id(23L).issueId(id).lineId(12L).quantity(new BigDecimal("2.00")).build(),
                MesWmReturnIssueDetailDO.builder().id(22L).issueId(id).lineId(11L).quantity(new BigDecimal("1.75")).build()));

        // 调用
        returnIssueService.stockReturnIssue(id);
        // 断言：进入待执行退料状态，上架阶段不写库存流水
        ArgumentCaptor<MesWmReturnIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmReturnIssueDO.class);
        verify(issueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmReturnIssueStatusEnum.APPROVED.getStatus(), updateCaptor.getValue().getStatus());
        verify(itemService, never()).validateItemExistsAndEnable(anyLong());
        verify(wmTransactionService, never()).createTransaction(any());
    }

    @Test
    public void testFinishReturnIssue_notApproved() {
        // 准备参数
        Long id = 1L;
        // mock 方法（仍在待上架的退料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmReturnIssueDO.builder()
                .id(id).code("RI001").status(MesWmReturnIssueStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnIssueService.finishReturnIssue(id), WM_RETURN_ISSUE_NOT_APPROVED);
        // 断言：不写库存流水、不改状态
        verify(issueDetailService, never()).getReturnIssueDetailListByIssueId(anyLong());
        verify(wmTransactionService, never()).createTransaction(any());
        verify(issueMapper, never()).updateById(any(MesWmReturnIssueDO.class));
    }

    @Test
    public void testFinishReturnIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行退料的退料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmReturnIssueDO.builder()
                .id(id).code("RI001").status(MesWmReturnIssueStatusEnum.APPROVED.getStatus()).build());
        // mock 方法（虚拟线边库）
        mockVirtualWarehouse();
        // mock 方法（明细 21 带批次，明细 22 无批次，分别上架到不同库位）
        MesWmReturnIssueDetailDO detail21 = MesWmReturnIssueDetailDO.builder().id(21L).issueId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("4")).batchId(31L).batchCode("B31")
                .warehouseId(41L).locationId(51L).areaId(61L).build();
        MesWmReturnIssueDetailDO detail22 = MesWmReturnIssueDetailDO.builder().id(22L).issueId(id).lineId(12L)
                .itemId(102L).quantity(new BigDecimal("2.5"))
                .warehouseId(42L).locationId(52L).areaId(62L).build();
        when(issueDetailService.getReturnIssueDetailListByIssueId(eq(id))).thenReturn(Arrays.asList(detail21, detail22));
        // mock 方法（库存流水依次分配编号 1000、1001……）
        AtomicLong transactionIdSeq = new AtomicLong(1000L);
        when(wmTransactionService.createTransaction(any(MesWmTransactionSaveReqBO.class)))
                .thenAnswer(invocation -> transactionIdSeq.getAndIncrement());

        // 调用
        returnIssueService.finishReturnIssue(id);
        // 断言：每条明细先从虚拟线边库出库、再入实际库位，入库关联本条明细的出库流水
        ArgumentCaptor<MesWmTransactionSaveReqBO> transactionCaptor = ArgumentCaptor.forClass(MesWmTransactionSaveReqBO.class);
        verify(wmTransactionService, times(4)).createTransaction(transactionCaptor.capture());
        List<MesWmTransactionSaveReqBO> transactions = transactionCaptor.getAllValues();
        assertReturnIssuePair(transactions.get(0), transactions.get(1), detail21, 1000L);
        assertReturnIssuePair(transactions.get(2), transactions.get(3), detail22, 1002L);
        // 断言：退料单变为已完成
        ArgumentCaptor<MesWmReturnIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmReturnIssueDO.class);
        verify(issueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmReturnIssueStatusEnum.FINISHED.getStatus(), updateCaptor.getValue().getStatus());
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
     * 断言一条退料明细生成的出库、入库流水，并关联到退料单 RI001
     *
     * @param outTransaction 虚拟线边库出库流水
     * @param inTransaction 实际仓库入库流水
     * @param detail 退料明细
     * @param outTransactionId 出库流水创建后返回的编号
     */
    private static void assertReturnIssuePair(MesWmTransactionSaveReqBO outTransaction, MesWmTransactionSaveReqBO inTransaction,
                                              MesWmReturnIssueDetailDO detail, Long outTransactionId) {
        // 出库：从虚拟线边库扣减明细数量，允许负库存
        assertEquals(MesWmTransactionTypeEnum.OUT.getType(), outTransaction.getType());
        assertEquals(detail.getItemId(), outTransaction.getItemId());
        assertEquals(0, detail.getQuantity().negate().compareTo(outTransaction.getQuantity()));
        assertEquals(detail.getBatchId(), outTransaction.getBatchId());
        assertEquals(detail.getBatchCode(), outTransaction.getBatchCode());
        assertEquals(VIRTUAL_WAREHOUSE_ID, outTransaction.getWarehouseId());
        assertEquals(VIRTUAL_LOCATION_ID, outTransaction.getLocationId());
        assertEquals(VIRTUAL_AREA_ID, outTransaction.getAreaId());
        assertFalse(outTransaction.getCheckFlag());
        assertEquals(MesBizTypeConstants.WM_RETURN_ISSUE, outTransaction.getBizType());
        assertEquals(detail.getIssueId(), outTransaction.getBizId());
        assertEquals("RI001", outTransaction.getBizCode());
        assertEquals(detail.getLineId(), outTransaction.getBizLineId());
        assertNull(outTransaction.getRelatedTransactionId());
        // 入库：向明细的库位增加相同数量
        assertEquals(MesWmTransactionTypeEnum.IN.getType(), inTransaction.getType());
        assertEquals(detail.getItemId(), inTransaction.getItemId());
        assertEquals(0, detail.getQuantity().compareTo(inTransaction.getQuantity()));
        assertEquals(detail.getBatchId(), inTransaction.getBatchId());
        assertEquals(detail.getBatchCode(), inTransaction.getBatchCode());
        assertEquals(detail.getWarehouseId(), inTransaction.getWarehouseId());
        assertEquals(detail.getLocationId(), inTransaction.getLocationId());
        assertEquals(detail.getAreaId(), inTransaction.getAreaId());
        assertEquals(MesBizTypeConstants.WM_RETURN_ISSUE, inTransaction.getBizType());
        assertEquals(detail.getIssueId(), inTransaction.getBizId());
        assertEquals("RI001", inTransaction.getBizCode());
        assertEquals(detail.getLineId(), inTransaction.getBizLineId());
        assertEquals(outTransactionId, inTransaction.getRelatedTransactionId());
    }

    @Test
    public void testCancelReturnIssue_finished() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已完成的退料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmReturnIssueDO.builder()
                .id(id).code("RI001").status(MesWmReturnIssueStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnIssueService.cancelReturnIssue(id), WM_RETURN_ISSUE_CANCEL_NOT_ALLOWED);
        // 断言：不改状态
        verify(issueMapper, never()).updateById(any(MesWmReturnIssueDO.class));
    }

    @Test
    public void testCancelReturnIssue_canceled() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已取消的退料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmReturnIssueDO.builder()
                .id(id).code("RI001").status(MesWmReturnIssueStatusEnum.CANCELED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnIssueService.cancelReturnIssue(id), WM_RETURN_ISSUE_CANCEL_NOT_ALLOWED);
        // 断言：不改状态
        verify(issueMapper, never()).updateById(any(MesWmReturnIssueDO.class));
    }

    @Test
    public void testCancelReturnIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行退料的退料单）
        when(issueMapper.selectById(eq(id))).thenReturn(MesWmReturnIssueDO.builder()
                .id(id).code("RI001").status(MesWmReturnIssueStatusEnum.APPROVED.getStatus()).build());

        // 调用
        returnIssueService.cancelReturnIssue(id);
        // 断言：变为已取消，不写库存流水
        ArgumentCaptor<MesWmReturnIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmReturnIssueDO.class);
        verify(issueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmReturnIssueStatusEnum.CANCELED.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransaction(any());
    }

    @Test
    public void testUpdateReturnIssueStatus_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> returnIssueService.updateReturnIssueStatus(1L,
                MesWmReturnIssueStatusEnum.APPROVING.getStatus()), WM_RETURN_ISSUE_NOT_EXISTS);
        // 断言：不改状态
        verify(issueMapper, never()).updateById(any(MesWmReturnIssueDO.class));
    }

}
