package cn.iocoder.yudao.module.mes.service.wm.outsourceissue;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.outsourceissue.vo.MesWmOutsourceIssueSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.outsourceissue.MesWmOutsourceIssueDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.outsourceissue.MesWmOutsourceIssueDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.outsourceissue.MesWmOutsourceIssueLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.outsourceissue.MesWmOutsourceIssueMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.md.autocode.MesMdAutoCodeRuleCodeEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderTypeEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmOutsourceIssueStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransactionTypeEnum;
import cn.iocoder.yudao.module.mes.service.md.autocode.MesMdAutoCodeRecordService;
import cn.iocoder.yudao.module.mes.service.md.vendor.MesMdVendorService;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderService;
import cn.iocoder.yudao.module.mes.service.wm.transaction.MesWmTransactionService;
import cn.iocoder.yudao.module.mes.service.wm.transaction.bo.MesWmTransactionSaveReqBO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_VENDOR_IS_DISABLE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_WORK_ORDER_NOT_CONFIRMED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_OUTSOURCE_ISSUE_CANCEL_NOT_ALLOWED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_OUTSOURCE_ISSUE_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_OUTSOURCE_ISSUE_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_OUTSOURCE_ISSUE_NO_LINE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_OUTSOURCE_ISSUE_QUANTITY_MISMATCH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_OUTSOURCE_ISSUE_STATUS_NOT_APPROVED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_OUTSOURCE_ISSUE_STATUS_NOT_APPROVING;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_OUTSOURCE_ISSUE_STATUS_NOT_PREPARE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_OUTSOURCE_ISSUE_WORK_ORDER_TYPE_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmOutsourceIssueServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmOutsourceIssueServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesWmOutsourceIssueServiceImpl outsourceIssueService;

    @Mock
    private MesWmOutsourceIssueMapper outsourceIssueMapper;
    @Mock
    private MesWmOutsourceIssueLineService outsourceIssueLineService;
    @Mock
    private MesWmOutsourceIssueDetailService outsourceIssueDetailService;
    @Mock
    private MesMdVendorService vendorService;
    @Mock
    private MesProWorkOrderService workOrderService;
    @Mock
    private MesWmTransactionService wmTransactionService;
    @Mock
    private MesMdAutoCodeRecordService autoCodeRecordService;

    @Test
    public void testCreateOutsourceIssue_autoCode() {
        // 准备参数（未填编码，选了供应商 501）
        MesWmOutsourceIssueSaveReqVO reqVO = new MesWmOutsourceIssueSaveReqVO();
        reqVO.setName("外协发料");
        reqVO.setVendorId(501L);
        reqVO.setWorkOrderId(201L);
        // mock 方法（自动生成编码 OI001，未被占用）
        when(autoCodeRecordService.generateAutoCode(eq(MesMdAutoCodeRuleCodeEnum.WM_OUTSOURCE_ISSUE_CODE.getCode())))
                .thenReturn("OI001");
        when(outsourceIssueMapper.selectByCode(eq("OI001"))).thenReturn(null);
        // mock 方法（已确认的代工工单）
        when(workOrderService.validateWorkOrderConfirmed(eq(201L))).thenReturn(MesProWorkOrderDO.builder()
                .id(201L).type(MesProWorkOrderTypeEnum.OUTSOURCE.getType()).build());
        // mock 方法（插入后分配编号 1）
        when(outsourceIssueMapper.insert(any(MesWmOutsourceIssueDO.class))).thenAnswer(invocation -> {
            ((MesWmOutsourceIssueDO) invocation.getArgument(0)).setId(1L);
            return 1;
        });

        // 调用
        Long id = outsourceIssueService.createOutsourceIssue(reqVO);
        // 断言：校验供应商可用
        verify(vendorService).validateVendorExistsAndEnable(eq(501L));
        // 断言：以生成的编码、草稿状态插入
        assertEquals(1L, id);
        ArgumentCaptor<MesWmOutsourceIssueDO> insertCaptor = ArgumentCaptor.forClass(MesWmOutsourceIssueDO.class);
        verify(outsourceIssueMapper).insert(insertCaptor.capture());
        assertEquals("OI001", insertCaptor.getValue().getCode());
        assertEquals(501L, insertCaptor.getValue().getVendorId());
        assertEquals(201L, insertCaptor.getValue().getWorkOrderId());
        assertEquals(MesWmOutsourceIssueStatusEnum.PREPARE.getStatus(), insertCaptor.getValue().getStatus());
    }

    @Test
    public void testCreateOutsourceIssue_withCodeNoVendor() {
        // 准备参数（手填编码，未选供应商）
        MesWmOutsourceIssueSaveReqVO reqVO = new MesWmOutsourceIssueSaveReqVO();
        reqVO.setCode("OI002");
        reqVO.setWorkOrderId(201L);
        // mock 方法（编码未被占用）
        when(outsourceIssueMapper.selectByCode(eq("OI002"))).thenReturn(null);
        // mock 方法（已确认的代工工单）
        when(workOrderService.validateWorkOrderConfirmed(eq(201L))).thenReturn(MesProWorkOrderDO.builder()
                .id(201L).type(MesProWorkOrderTypeEnum.OUTSOURCE.getType()).build());

        // 调用
        outsourceIssueService.createOutsourceIssue(reqVO);
        // 断言：不生成编码，不校验供应商
        verify(autoCodeRecordService, never()).generateAutoCode(anyString());
        verify(vendorService, never()).validateVendorExistsAndEnable(anyLong());
        // 断言：以手填编码插入
        ArgumentCaptor<MesWmOutsourceIssueDO> insertCaptor = ArgumentCaptor.forClass(MesWmOutsourceIssueDO.class);
        verify(outsourceIssueMapper).insert(insertCaptor.capture());
        assertEquals("OI002", insertCaptor.getValue().getCode());
        assertNull(insertCaptor.getValue().getVendorId());
    }

    @Test
    public void testCreateOutsourceIssue_codeDuplicate() {
        // 准备参数
        MesWmOutsourceIssueSaveReqVO reqVO = new MesWmOutsourceIssueSaveReqVO();
        reqVO.setCode("OI001");
        reqVO.setVendorId(501L);
        reqVO.setWorkOrderId(201L);
        // mock 方法（编码已被发料单 2 占用）
        when(outsourceIssueMapper.selectByCode(eq("OI001"))).thenReturn(MesWmOutsourceIssueDO.builder().id(2L).code("OI001").build());

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.createOutsourceIssue(reqVO), WM_OUTSOURCE_ISSUE_CODE_DUPLICATE);
        // 断言：不再校验供应商、工单，不插入
        verify(vendorService, never()).validateVendorExistsAndEnable(anyLong());
        verify(workOrderService, never()).validateWorkOrderConfirmed(anyLong());
        verify(outsourceIssueMapper, never()).insert(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testCreateOutsourceIssue_vendorDisabled() {
        // 准备参数
        MesWmOutsourceIssueSaveReqVO reqVO = new MesWmOutsourceIssueSaveReqVO();
        reqVO.setCode("OI001");
        reqVO.setVendorId(501L);
        reqVO.setWorkOrderId(201L);
        // mock 方法（编码未被占用）
        when(outsourceIssueMapper.selectByCode(eq("OI001"))).thenReturn(null);
        // mock 方法（供应商已禁用）
        when(vendorService.validateVendorExistsAndEnable(eq(501L))).thenThrow(exception(MD_VENDOR_IS_DISABLE));

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.createOutsourceIssue(reqVO), MD_VENDOR_IS_DISABLE);
        // 断言：不再校验工单，不插入
        verify(workOrderService, never()).validateWorkOrderConfirmed(anyLong());
        verify(outsourceIssueMapper, never()).insert(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testCreateOutsourceIssue_workOrderNotConfirmed() {
        // 准备参数
        MesWmOutsourceIssueSaveReqVO reqVO = new MesWmOutsourceIssueSaveReqVO();
        reqVO.setCode("OI001");
        reqVO.setWorkOrderId(201L);
        // mock 方法（编码未被占用）
        when(outsourceIssueMapper.selectByCode(eq("OI001"))).thenReturn(null);
        // mock 方法（工单未确认）
        when(workOrderService.validateWorkOrderConfirmed(eq(201L))).thenThrow(exception(PRO_WORK_ORDER_NOT_CONFIRMED));

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.createOutsourceIssue(reqVO), PRO_WORK_ORDER_NOT_CONFIRMED);
        // 断言：不插入
        verify(outsourceIssueMapper, never()).insert(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testCreateOutsourceIssue_workOrderTypeInvalid() {
        // 准备参数
        MesWmOutsourceIssueSaveReqVO reqVO = new MesWmOutsourceIssueSaveReqVO();
        reqVO.setCode("OI001");
        reqVO.setWorkOrderId(201L);
        // mock 方法（编码未被占用）
        when(outsourceIssueMapper.selectByCode(eq("OI001"))).thenReturn(null);
        // mock 方法（已确认，但是自行生产的工单）
        when(workOrderService.validateWorkOrderConfirmed(eq(201L))).thenReturn(MesProWorkOrderDO.builder()
                .id(201L).type(MesProWorkOrderTypeEnum.SELF.getType()).build());

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.createOutsourceIssue(reqVO), WM_OUTSOURCE_ISSUE_WORK_ORDER_TYPE_INVALID);
        // 断言：不插入
        verify(outsourceIssueMapper, never()).insert(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testUpdateOutsourceIssue_success() {
        // 准备参数
        MesWmOutsourceIssueSaveReqVO reqVO = new MesWmOutsourceIssueSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("OI001");
        reqVO.setName("外协发料-改");
        reqVO.setWorkOrderId(202L);
        // mock 方法（草稿发料单）
        when(outsourceIssueMapper.selectById(eq(1L))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(1L).code("OI001").status(MesWmOutsourceIssueStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（编码由本单占用）
        when(outsourceIssueMapper.selectByCode(eq("OI001"))).thenReturn(MesWmOutsourceIssueDO.builder().id(1L).code("OI001").build());
        // mock 方法（已确认的代工工单）
        when(workOrderService.validateWorkOrderConfirmed(eq(202L))).thenReturn(MesProWorkOrderDO.builder()
                .id(202L).type(MesProWorkOrderTypeEnum.OUTSOURCE.getType()).build());

        // 调用
        outsourceIssueService.updateOutsourceIssue(reqVO);
        // 断言：更新主表
        ArgumentCaptor<MesWmOutsourceIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmOutsourceIssueDO.class);
        verify(outsourceIssueMapper).updateById(updateCaptor.capture());
        assertEquals(1L, updateCaptor.getValue().getId());
        assertEquals("外协发料-改", updateCaptor.getValue().getName());
        assertEquals(202L, updateCaptor.getValue().getWorkOrderId());
    }

    @Test
    public void testUpdateOutsourceIssue_workOrderTypeInvalid() {
        // 准备参数
        MesWmOutsourceIssueSaveReqVO reqVO = new MesWmOutsourceIssueSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("OI001");
        reqVO.setWorkOrderId(202L);
        // mock 方法（草稿发料单）
        when(outsourceIssueMapper.selectById(eq(1L))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(1L).code("OI001").status(MesWmOutsourceIssueStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（编码未被占用）
        when(outsourceIssueMapper.selectByCode(eq("OI001"))).thenReturn(null);
        // mock 方法（已确认，但是采购类型的工单）
        when(workOrderService.validateWorkOrderConfirmed(eq(202L))).thenReturn(MesProWorkOrderDO.builder()
                .id(202L).type(MesProWorkOrderTypeEnum.PURCHASE.getType()).build());

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.updateOutsourceIssue(reqVO), WM_OUTSOURCE_ISSUE_WORK_ORDER_TYPE_INVALID);
        // 断言：不更新
        verify(outsourceIssueMapper, never()).updateById(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testUpdateOutsourceIssue_notPrepare() {
        // 准备参数
        MesWmOutsourceIssueSaveReqVO reqVO = new MesWmOutsourceIssueSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("OI001");
        reqVO.setWorkOrderId(202L);
        // mock 方法（待拣货的发料单）
        when(outsourceIssueMapper.selectById(eq(1L))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(1L).code("OI001").status(MesWmOutsourceIssueStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.updateOutsourceIssue(reqVO), WM_OUTSOURCE_ISSUE_STATUS_NOT_PREPARE);
        // 断言：不校验关联数据、不更新
        verify(outsourceIssueMapper, never()).selectByCode(anyString());
        verify(workOrderService, never()).validateWorkOrderConfirmed(anyLong());
        verify(outsourceIssueMapper, never()).updateById(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testDeleteOutsourceIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿发料单）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").status(MesWmOutsourceIssueStatusEnum.PREPARE.getStatus()).build());

        // 调用
        outsourceIssueService.deleteOutsourceIssue(id);
        // 断言：级联删除行、明细和主表
        verify(outsourceIssueLineService).deleteOutsourceIssueLineByIssueId(eq(id));
        verify(outsourceIssueDetailService).deleteOutsourceIssueDetailByIssueId(eq(id));
        verify(outsourceIssueMapper).deleteById(eq(id));
    }

    @Test
    public void testDeleteOutsourceIssue_notPrepare() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已完成的发料单）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").status(MesWmOutsourceIssueStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.deleteOutsourceIssue(id), WM_OUTSOURCE_ISSUE_STATUS_NOT_PREPARE);
        // 断言：不删除任何数据
        verify(outsourceIssueLineService, never()).deleteOutsourceIssueLineByIssueId(anyLong());
        verify(outsourceIssueDetailService, never()).deleteOutsourceIssueDetailByIssueId(anyLong());
        verify(outsourceIssueMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testSubmitOutsourceIssue_notExists() {
        // 准备参数
        Long id = 1L;

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.submitOutsourceIssue(id), WM_OUTSOURCE_ISSUE_NOT_EXISTS);
        // 断言：不查询行、不改状态
        verify(outsourceIssueLineService, never()).getOutsourceIssueLineListByIssueId(anyLong());
        verify(outsourceIssueMapper, never()).updateById(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testSubmitOutsourceIssue_noLine() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿发料单，没有行）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").status(MesWmOutsourceIssueStatusEnum.PREPARE.getStatus()).build());
        when(outsourceIssueLineService.getOutsourceIssueLineListByIssueId(eq(id))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.submitOutsourceIssue(id), WM_OUTSOURCE_ISSUE_NO_LINE);
        // 断言：保持草稿
        verify(outsourceIssueMapper, never()).updateById(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testSubmitOutsourceIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿发料单，有一条行）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").status(MesWmOutsourceIssueStatusEnum.PREPARE.getStatus()).build());
        when(outsourceIssueLineService.getOutsourceIssueLineListByIssueId(eq(id))).thenReturn(Collections.singletonList(
                MesWmOutsourceIssueLineDO.builder().id(11L).issueId(id).quantity(new BigDecimal("3")).build()));

        // 调用
        outsourceIssueService.submitOutsourceIssue(id);
        // 断言：进入待拣货
        ArgumentCaptor<MesWmOutsourceIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmOutsourceIssueDO.class);
        verify(outsourceIssueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmOutsourceIssueStatusEnum.APPROVING.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testStockOutsourceIssue_notApproving() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿发料单，尚未提交）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").status(MesWmOutsourceIssueStatusEnum.PREPARE.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.stockOutsourceIssue(id), WM_OUTSOURCE_ISSUE_STATUS_NOT_APPROVING);
        // 断言：不核对明细、不改状态
        verify(outsourceIssueLineService, never()).getOutsourceIssueLineListByIssueId(anyLong());
        verify(outsourceIssueDetailService, never()).getOutsourceIssueDetailListByIssueId(anyLong());
        verify(outsourceIssueMapper, never()).updateById(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testStockOutsourceIssue_quantityMismatch() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待拣货的发料单）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").status(MesWmOutsourceIssueStatusEnum.APPROVING.getStatus()).build());
        // mock 方法（行 11 拆两个库位足量拣货，行 12 还差 0.01）
        when(outsourceIssueLineService.getOutsourceIssueLineListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmOutsourceIssueLineDO.builder().id(11L).issueId(id).quantity(new BigDecimal("10")).build(),
                MesWmOutsourceIssueLineDO.builder().id(12L).issueId(id).quantity(new BigDecimal("5.50")).build()));
        when(outsourceIssueDetailService.getOutsourceIssueDetailListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmOutsourceIssueDetailDO.builder().id(21L).issueId(id).lineId(11L).quantity(new BigDecimal("4")).build(),
                MesWmOutsourceIssueDetailDO.builder().id(23L).issueId(id).lineId(12L).quantity(new BigDecimal("5.49")).build(),
                MesWmOutsourceIssueDetailDO.builder().id(22L).issueId(id).lineId(11L).quantity(new BigDecimal("6")).build()));

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.stockOutsourceIssue(id), WM_OUTSOURCE_ISSUE_QUANTITY_MISMATCH);
        // 断言：保持待拣货
        verify(outsourceIssueMapper, never()).updateById(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testStockOutsourceIssue_lineWithoutDetail() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待拣货的发料单）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").status(MesWmOutsourceIssueStatusEnum.APPROVING.getStatus()).build());
        // mock 方法（行 11 足量拣货，行 12 没有任何明细）
        when(outsourceIssueLineService.getOutsourceIssueLineListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmOutsourceIssueLineDO.builder().id(11L).issueId(id).quantity(new BigDecimal("2")).build(),
                MesWmOutsourceIssueLineDO.builder().id(12L).issueId(id).quantity(new BigDecimal("1")).build()));
        when(outsourceIssueDetailService.getOutsourceIssueDetailListByIssueId(eq(id))).thenReturn(Collections.singletonList(
                MesWmOutsourceIssueDetailDO.builder().id(21L).issueId(id).lineId(11L).quantity(new BigDecimal("2")).build()));

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.stockOutsourceIssue(id), WM_OUTSOURCE_ISSUE_QUANTITY_MISMATCH);
        // 断言：保持待拣货
        verify(outsourceIssueMapper, never()).updateById(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testStockOutsourceIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待拣货的发料单）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").status(MesWmOutsourceIssueStatusEnum.APPROVING.getStatus()).build());
        // mock 方法（明细按行归集，合计与行数量的小数位不同但数值相等）
        when(outsourceIssueLineService.getOutsourceIssueLineListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmOutsourceIssueLineDO.builder().id(11L).issueId(id).quantity(new BigDecimal("3")).build(),
                MesWmOutsourceIssueLineDO.builder().id(12L).issueId(id).quantity(new BigDecimal("2")).build()));
        when(outsourceIssueDetailService.getOutsourceIssueDetailListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmOutsourceIssueDetailDO.builder().id(21L).issueId(id).lineId(11L).quantity(new BigDecimal("1.250")).build(),
                MesWmOutsourceIssueDetailDO.builder().id(23L).issueId(id).lineId(12L).quantity(new BigDecimal("2.00")).build(),
                MesWmOutsourceIssueDetailDO.builder().id(22L).issueId(id).lineId(11L).quantity(new BigDecimal("1.75")).build()));

        // 调用
        outsourceIssueService.stockOutsourceIssue(id);
        // 断言：进入待执行出库，拣货阶段不写库存流水
        ArgumentCaptor<MesWmOutsourceIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmOutsourceIssueDO.class);
        verify(outsourceIssueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmOutsourceIssueStatusEnum.APPROVED.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransactionList(anyList());
    }

    @Test
    public void testStockOutsourceIssue_noLine() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待拣货的发料单，没有行）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").status(MesWmOutsourceIssueStatusEnum.APPROVING.getStatus()).build());
        when(outsourceIssueLineService.getOutsourceIssueLineListByIssueId(eq(id))).thenReturn(Collections.emptyList());

        // 调用
        outsourceIssueService.stockOutsourceIssue(id);
        // 断言：没有行时不查询明细，直接进入待执行出库
        verify(outsourceIssueDetailService, never()).getOutsourceIssueDetailListByIssueId(anyLong());
        ArgumentCaptor<MesWmOutsourceIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmOutsourceIssueDO.class);
        verify(outsourceIssueMapper).updateById(updateCaptor.capture());
        assertEquals(MesWmOutsourceIssueStatusEnum.APPROVED.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testFinishOutsourceIssue_notApproved() {
        // 准备参数
        Long id = 1L;
        // mock 方法（还在待拣货的发料单）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").status(MesWmOutsourceIssueStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.finishOutsourceIssue(id), WM_OUTSOURCE_ISSUE_STATUS_NOT_APPROVED);
        // 断言：不扣库存、不改状态
        verify(outsourceIssueDetailService, never()).getOutsourceIssueDetailListByIssueId(anyLong());
        verify(wmTransactionService, never()).createTransactionList(anyList());
        verify(outsourceIssueMapper, never()).updateById(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testFinishOutsourceIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行出库的发料单，供应商 501）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").vendorId(501L).status(MesWmOutsourceIssueStatusEnum.APPROVED.getStatus()).build());
        // mock 方法（行 11 的两条明细从不同库位出库，行 12 一条无批次明细）
        MesWmOutsourceIssueDetailDO detail21 = MesWmOutsourceIssueDetailDO.builder().id(21L).issueId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("4")).batchId(31L)
                .warehouseId(41L).locationId(51L).areaId(61L).build();
        MesWmOutsourceIssueDetailDO detail22 = MesWmOutsourceIssueDetailDO.builder().id(22L).issueId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("1.5")).batchId(31L)
                .warehouseId(42L).locationId(52L).areaId(62L).build();
        MesWmOutsourceIssueDetailDO detail23 = MesWmOutsourceIssueDetailDO.builder().id(23L).issueId(id).lineId(12L)
                .itemId(102L).quantity(new BigDecimal("2.00"))
                .warehouseId(43L).locationId(53L).areaId(63L).build();
        when(outsourceIssueDetailService.getOutsourceIssueDetailListByIssueId(eq(id)))
                .thenReturn(Arrays.asList(detail21, detail22, detail23));

        // 调用
        outsourceIssueService.finishOutsourceIssue(id);
        // 断言：每条明细一笔负数出库流水，批量写入，关联发料单行和供应商
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MesWmTransactionSaveReqBO>> transactionCaptor = ArgumentCaptor.forClass(List.class);
        verify(wmTransactionService).createTransactionList(transactionCaptor.capture());
        List<MesWmTransactionSaveReqBO> transactions = transactionCaptor.getValue();
        assertEquals(3, transactions.size());
        assertOutTransaction(transactions.get(0), detail21);
        assertOutTransaction(transactions.get(1), detail22);
        assertOutTransaction(transactions.get(2), detail23);
        assertNull(transactions.get(2).getBatchId());
        // 断言：发料单变为已完成
        ArgumentCaptor<MesWmOutsourceIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmOutsourceIssueDO.class);
        verify(outsourceIssueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmOutsourceIssueStatusEnum.FINISHED.getStatus(), updateCaptor.getValue().getStatus());
    }

    /**
     * 断言一条外协发料明细生成的出库流水，并关联到供应商 501 的发料单 OI001
     *
     * @param transaction 出库流水
     * @param detail 发料明细
     */
    private static void assertOutTransaction(MesWmTransactionSaveReqBO transaction, MesWmOutsourceIssueDetailDO detail) {
        assertEquals(MesWmTransactionTypeEnum.OUT.getType(), transaction.getType());
        assertEquals(detail.getItemId(), transaction.getItemId());
        assertEquals(0, detail.getQuantity().negate().compareTo(transaction.getQuantity()));
        assertEquals(detail.getBatchId(), transaction.getBatchId());
        assertEquals(detail.getWarehouseId(), transaction.getWarehouseId());
        assertEquals(detail.getLocationId(), transaction.getLocationId());
        assertEquals(detail.getAreaId(), transaction.getAreaId());
        assertEquals(501L, transaction.getVendorId());
        assertEquals(MesBizTypeConstants.WM_OUTSOURCE_ISSUE, transaction.getBizType());
        assertEquals(detail.getIssueId(), transaction.getBizId());
        assertEquals("OI001", transaction.getBizCode());
        assertEquals(detail.getLineId(), transaction.getBizLineId());
    }

    @Test
    public void testCancelOutsourceIssue_finished() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已完成的发料单）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").status(MesWmOutsourceIssueStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.cancelOutsourceIssue(id), WM_OUTSOURCE_ISSUE_CANCEL_NOT_ALLOWED);
        // 断言：不改状态
        verify(outsourceIssueMapper, never()).updateById(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testCancelOutsourceIssue_cancelled() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已取消的发料单）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").status(MesWmOutsourceIssueStatusEnum.CANCELLED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> outsourceIssueService.cancelOutsourceIssue(id), WM_OUTSOURCE_ISSUE_CANCEL_NOT_ALLOWED);
        // 断言：不改状态
        verify(outsourceIssueMapper, never()).updateById(any(MesWmOutsourceIssueDO.class));
    }

    @Test
    public void testCancelOutsourceIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行出库的发料单）
        when(outsourceIssueMapper.selectById(eq(id))).thenReturn(MesWmOutsourceIssueDO.builder()
                .id(id).code("OI001").status(MesWmOutsourceIssueStatusEnum.APPROVED.getStatus()).build());

        // 调用
        outsourceIssueService.cancelOutsourceIssue(id);
        // 断言：变为已取消，不写库存流水
        ArgumentCaptor<MesWmOutsourceIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmOutsourceIssueDO.class);
        verify(outsourceIssueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmOutsourceIssueStatusEnum.CANCELLED.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransactionList(anyList());
    }

    @Test
    public void testCheckOutsourceIssueQuantity_noLine() {
        // 准备参数
        Long id = 1L;
        // mock 方法（没有行）
        when(outsourceIssueLineService.getOutsourceIssueLineListByIssueId(eq(id))).thenReturn(Collections.emptyList());

        // 调用
        Boolean result = outsourceIssueService.checkOutsourceIssueQuantity(id);
        // 断言：没有行视为一致，不查询明细
        assertTrue(result);
        verify(outsourceIssueDetailService, never()).getOutsourceIssueDetailListByIssueId(anyLong());
    }

    @Test
    public void testCheckOutsourceIssueQuantity_match() {
        // 准备参数
        Long id = 1L;
        // mock 方法（行 11 两条明细合计 3，行 12 一条明细 2）
        when(outsourceIssueLineService.getOutsourceIssueLineListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmOutsourceIssueLineDO.builder().id(11L).issueId(id).quantity(new BigDecimal("3")).build(),
                MesWmOutsourceIssueLineDO.builder().id(12L).issueId(id).quantity(new BigDecimal("2.0")).build()));
        when(outsourceIssueDetailService.getOutsourceIssueDetailListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmOutsourceIssueDetailDO.builder().id(21L).issueId(id).lineId(11L).quantity(new BigDecimal("1")).build(),
                MesWmOutsourceIssueDetailDO.builder().id(22L).issueId(id).lineId(12L).quantity(new BigDecimal("2")).build(),
                MesWmOutsourceIssueDetailDO.builder().id(23L).issueId(id).lineId(11L).quantity(new BigDecimal("2.00")).build()));

        // 调用
        Boolean result = outsourceIssueService.checkOutsourceIssueQuantity(id);
        // 断言
        assertTrue(result);
    }

    @Test
    public void testCheckOutsourceIssueQuantity_mismatch() {
        // 准备参数
        Long id = 1L;
        // mock 方法（行 11 足量，行 12 的明细挂在别的行上）
        when(outsourceIssueLineService.getOutsourceIssueLineListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmOutsourceIssueLineDO.builder().id(11L).issueId(id).quantity(new BigDecimal("3")).build(),
                MesWmOutsourceIssueLineDO.builder().id(12L).issueId(id).quantity(new BigDecimal("2")).build()));
        when(outsourceIssueDetailService.getOutsourceIssueDetailListByIssueId(eq(id))).thenReturn(Arrays.asList(
                MesWmOutsourceIssueDetailDO.builder().id(21L).issueId(id).lineId(11L).quantity(new BigDecimal("3")).build(),
                MesWmOutsourceIssueDetailDO.builder().id(22L).issueId(id).lineId(99L).quantity(new BigDecimal("2")).build()));

        // 调用
        Boolean result = outsourceIssueService.checkOutsourceIssueQuantity(id);
        // 断言
        assertFalse(result);
    }

}
