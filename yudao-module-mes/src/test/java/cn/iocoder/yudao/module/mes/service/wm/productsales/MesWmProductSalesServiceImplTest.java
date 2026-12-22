package cn.iocoder.yudao.module.mes.service.wm.productsales;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.productsales.vo.MesWmProductSalesSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.wm.productsales.vo.MesWmProductSalesShippingReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productsales.MesWmProductSalesDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productsales.MesWmProductSalesDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productsales.MesWmProductSalesLineDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.salesnotice.MesWmSalesNoticeDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.productsales.MesWmProductSalesMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmProductSalesStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmQualityStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmSalesNoticeStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransactionTypeEnum;
import cn.iocoder.yudao.module.mes.service.md.client.MesMdClientService;
import cn.iocoder.yudao.module.mes.service.wm.salesnotice.MesWmSalesNoticeService;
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
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_CLIENT_IS_DISABLE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_SALES_CANNOT_CANCEL;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_SALES_CANNOT_CONFIRM;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_SALES_CANNOT_FINISH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_SALES_CANNOT_PICK;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_SALES_CANNOT_SHIPPING;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_SALES_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_SALES_DETAILS_EMPTY;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_SALES_LINES_EMPTY;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_SALES_LINE_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_SALES_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_SALES_NOT_PREPARE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_SALES_NOTICE_CLIENT_MISMATCH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_SALES_NOTICE_STATUS_NOT_APPROVED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmProductSalesServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmProductSalesServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesWmProductSalesServiceImpl productSalesService;

    @Mock
    private MesWmProductSalesMapper productSalesMapper;
    @Mock
    private MesWmProductSalesLineService productSalesLineService;
    @Mock
    private MesWmProductSalesDetailService productSalesDetailService;
    @Mock
    private MesMdClientService clientService;
    @Mock
    private MesWmSalesNoticeService salesNoticeService;
    @Mock
    private MesWmTransactionService wmTransactionService;

    @Test
    public void testCreateProductSales_success() {
        // 准备参数（关联客户 301 的发货通知单 401）
        MesWmProductSalesSaveReqVO reqVO = new MesWmProductSalesSaveReqVO();
        reqVO.setCode("PS001");
        reqVO.setName("销售出库");
        reqVO.setClientId(301L);
        reqVO.setNoticeId(401L);
        // mock 方法（编码未被占用）
        when(productSalesMapper.selectByCode(eq("PS001"))).thenReturn(null);
        // mock 方法（通知单待出库，客户一致）
        when(salesNoticeService.validateSalesNoticeExists(eq(401L))).thenReturn(MesWmSalesNoticeDO.builder()
                .id(401L).clientId(301L).status(MesWmSalesNoticeStatusEnum.APPROVED.getStatus()).build());
        // mock 方法（插入后分配编号 1）
        when(productSalesMapper.insert(any(MesWmProductSalesDO.class))).thenAnswer(invocation -> {
            ((MesWmProductSalesDO) invocation.getArgument(0)).setId(1L);
            return 1;
        });

        // 调用
        Long id = productSalesService.createProductSales(reqVO);
        // 断言：校验客户可用
        verify(clientService).validateClientExistsAndEnable(eq(301L));
        // 断言：以草稿状态插入
        assertEquals(1L, id);
        ArgumentCaptor<MesWmProductSalesDO> insertCaptor = ArgumentCaptor.forClass(MesWmProductSalesDO.class);
        verify(productSalesMapper).insert(insertCaptor.capture());
        assertEquals("PS001", insertCaptor.getValue().getCode());
        assertEquals(301L, insertCaptor.getValue().getClientId());
        assertEquals(401L, insertCaptor.getValue().getNoticeId());
        assertEquals(MesWmProductSalesStatusEnum.PREPARE.getStatus(), insertCaptor.getValue().getStatus());
    }

    @Test
    public void testCreateProductSales_codeDuplicate() {
        // 准备参数
        MesWmProductSalesSaveReqVO reqVO = new MesWmProductSalesSaveReqVO();
        reqVO.setCode("PS001");
        reqVO.setClientId(301L);
        // mock 方法（编码已被出库单 2 占用）
        when(productSalesMapper.selectByCode(eq("PS001"))).thenReturn(MesWmProductSalesDO.builder().id(2L).code("PS001").build());

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.createProductSales(reqVO), WM_PRODUCT_SALES_CODE_DUPLICATE);
        // 断言：不再校验客户，不插入
        verify(clientService, never()).validateClientExistsAndEnable(anyLong());
        verify(productSalesMapper, never()).insert(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testCreateProductSales_clientDisabled() {
        // 准备参数
        MesWmProductSalesSaveReqVO reqVO = new MesWmProductSalesSaveReqVO();
        reqVO.setCode("PS001");
        reqVO.setClientId(301L);
        reqVO.setNoticeId(401L);
        // mock 方法（编码未被占用）
        when(productSalesMapper.selectByCode(eq("PS001"))).thenReturn(null);
        // mock 方法（客户已禁用）
        doThrow(exception(MD_CLIENT_IS_DISABLE)).when(clientService).validateClientExistsAndEnable(eq(301L));

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.createProductSales(reqVO), MD_CLIENT_IS_DISABLE);
        // 断言：不再校验通知单，不插入
        verify(salesNoticeService, never()).validateSalesNoticeExists(anyLong());
        verify(productSalesMapper, never()).insert(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testCreateProductSales_noticeNotApproved() {
        // 准备参数
        MesWmProductSalesSaveReqVO reqVO = new MesWmProductSalesSaveReqVO();
        reqVO.setCode("PS001");
        reqVO.setClientId(301L);
        reqVO.setNoticeId(401L);
        // mock 方法（编码未被占用）
        when(productSalesMapper.selectByCode(eq("PS001"))).thenReturn(null);
        // mock 方法（通知单仍是草稿）
        when(salesNoticeService.validateSalesNoticeExists(eq(401L))).thenReturn(MesWmSalesNoticeDO.builder()
                .id(401L).clientId(301L).status(MesWmSalesNoticeStatusEnum.PREPARE.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.createProductSales(reqVO), WM_SALES_NOTICE_STATUS_NOT_APPROVED);
        // 断言：不插入
        verify(productSalesMapper, never()).insert(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testCreateProductSales_noticeClientMismatch() {
        // 准备参数（出库单客户 301）
        MesWmProductSalesSaveReqVO reqVO = new MesWmProductSalesSaveReqVO();
        reqVO.setCode("PS001");
        reqVO.setClientId(301L);
        reqVO.setNoticeId(401L);
        // mock 方法（编码未被占用）
        when(productSalesMapper.selectByCode(eq("PS001"))).thenReturn(null);
        // mock 方法（通知单待出库，但客户是 302）
        when(salesNoticeService.validateSalesNoticeExists(eq(401L))).thenReturn(MesWmSalesNoticeDO.builder()
                .id(401L).clientId(302L).status(MesWmSalesNoticeStatusEnum.APPROVED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.createProductSales(reqVO), WM_SALES_NOTICE_CLIENT_MISMATCH);
        // 断言：不插入
        verify(productSalesMapper, never()).insert(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testUpdateProductSales_success() {
        // 准备参数（不关联通知单）
        MesWmProductSalesSaveReqVO reqVO = new MesWmProductSalesSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("PS001");
        reqVO.setName("销售出库-改");
        reqVO.setClientId(301L);
        // mock 方法（草稿出库单）
        when(productSalesMapper.selectById(eq(1L))).thenReturn(MesWmProductSalesDO.builder()
                .id(1L).code("PS001").status(MesWmProductSalesStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（编码由本单占用）
        when(productSalesMapper.selectByCode(eq("PS001"))).thenReturn(MesWmProductSalesDO.builder().id(1L).code("PS001").build());

        // 调用
        productSalesService.updateProductSales(reqVO);
        // 断言：校验客户，未关联通知单时不校验通知单
        verify(clientService).validateClientExistsAndEnable(eq(301L));
        verify(salesNoticeService, never()).validateSalesNoticeExists(anyLong());
        // 断言：更新主表
        ArgumentCaptor<MesWmProductSalesDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductSalesDO.class);
        verify(productSalesMapper).updateById(updateCaptor.capture());
        assertEquals(1L, updateCaptor.getValue().getId());
        assertEquals("销售出库-改", updateCaptor.getValue().getName());
    }

    @Test
    public void testUpdateProductSales_notPrepare() {
        // 准备参数
        MesWmProductSalesSaveReqVO reqVO = new MesWmProductSalesSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("PS001");
        reqVO.setClientId(301L);
        // mock 方法（待拣货的出库单）
        when(productSalesMapper.selectById(eq(1L))).thenReturn(MesWmProductSalesDO.builder()
                .id(1L).code("PS001").status(MesWmProductSalesStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.updateProductSales(reqVO), WM_PRODUCT_SALES_NOT_PREPARE);
        // 断言：不校验关联数据、不更新
        verify(productSalesMapper, never()).selectByCode(anyString());
        verify(productSalesMapper, never()).updateById(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testDeleteProductSales_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.PREPARE.getStatus()).build());

        // 调用
        productSalesService.deleteProductSales(id);
        // 断言：级联删除明细、行和主表
        verify(productSalesDetailService).deleteProductSalesDetailBySalesId(eq(id));
        verify(productSalesLineService).deleteProductSalesLineBySalesId(eq(id));
        verify(productSalesMapper).deleteById(eq(id));
    }

    @Test
    public void testDeleteProductSales_notExists() {
        // 准备参数
        Long id = 1L;

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.deleteProductSales(id), WM_PRODUCT_SALES_NOT_EXISTS);
        // 断言：不删除任何数据
        verify(productSalesDetailService, never()).deleteProductSalesDetailBySalesId(anyLong());
        verify(productSalesLineService, never()).deleteProductSalesLineBySalesId(anyLong());
        verify(productSalesMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testSubmitProductSales_notPrepare() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待检测的出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.CONFIRMED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.submitProductSales(id), WM_PRODUCT_SALES_NOT_PREPARE);
        // 断言：不查询行、不改状态
        verify(productSalesLineService, never()).getProductSalesLineListBySalesId(anyLong());
        verify(productSalesMapper, never()).updateById(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testSubmitProductSales_linesEmpty() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿出库单，没有行）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.PREPARE.getStatus()).build());
        when(productSalesLineService.getProductSalesLineListBySalesId(eq(id))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.submitProductSales(id), WM_PRODUCT_SALES_LINES_EMPTY);
        // 断言：保持草稿
        verify(productSalesMapper, never()).updateById(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testSubmitProductSales_lineQuantityZero() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（行 11 数量正常，行 12 数量为 0）
        when(productSalesLineService.getProductSalesLineListBySalesId(eq(id))).thenReturn(Arrays.asList(
                MesWmProductSalesLineDO.builder().id(11L).salesId(id).quantity(new BigDecimal("5")).oqcCheckFlag(true).build(),
                MesWmProductSalesLineDO.builder().id(12L).salesId(id).quantity(new BigDecimal("0.00")).build()));

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.submitProductSales(id), WM_PRODUCT_SALES_LINE_QUANTITY_INVALID);
        // 断言：不初始化质量状态、保持草稿
        verify(productSalesLineService, never()).updateProductSalesLineListQualityStatus(anyList(), anyInt());
        verify(productSalesMapper, never()).updateById(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testSubmitProductSales_lineQuantityNull() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（行 11 未填数量）
        when(productSalesLineService.getProductSalesLineListBySalesId(eq(id))).thenReturn(Collections.singletonList(
                MesWmProductSalesLineDO.builder().id(11L).salesId(id).build()));

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.submitProductSales(id), WM_PRODUCT_SALES_LINE_QUANTITY_INVALID);
        // 断言：保持草稿
        verify(productSalesMapper, never()).updateById(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testSubmitProductSales_needOqc() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（行 11、13 需要 OQC，行 12 不需要）
        when(productSalesLineService.getProductSalesLineListBySalesId(eq(id))).thenReturn(Arrays.asList(
                MesWmProductSalesLineDO.builder().id(11L).salesId(id).quantity(new BigDecimal("5")).oqcCheckFlag(true).build(),
                MesWmProductSalesLineDO.builder().id(12L).salesId(id).quantity(new BigDecimal("3")).oqcCheckFlag(false).build(),
                MesWmProductSalesLineDO.builder().id(13L).salesId(id).quantity(new BigDecimal("1")).oqcCheckFlag(true).build()));

        // 调用
        productSalesService.submitProductSales(id);
        // 断言：只把需要 OQC 的行置为待检验
        verify(productSalesLineService).updateProductSalesLineListQualityStatus(eq(Arrays.asList(11L, 13L)),
                eq(MesWmQualityStatusEnum.PENDING.getStatus()));
        // 断言：进入待检测
        ArgumentCaptor<MesWmProductSalesDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductSalesDO.class);
        verify(productSalesMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductSalesStatusEnum.CONFIRMED.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testSubmitProductSales_noOqc() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（所有行都不需要 OQC，其中行 12 未设置标记）
        when(productSalesLineService.getProductSalesLineListBySalesId(eq(id))).thenReturn(Arrays.asList(
                MesWmProductSalesLineDO.builder().id(11L).salesId(id).quantity(new BigDecimal("5")).oqcCheckFlag(false).build(),
                MesWmProductSalesLineDO.builder().id(12L).salesId(id).quantity(new BigDecimal("3")).build()));

        // 调用
        productSalesService.submitProductSales(id);
        // 断言：不初始化质量状态，直接进入待拣货
        verify(productSalesLineService, never()).updateProductSalesLineListQualityStatus(anyList(), anyInt());
        ArgumentCaptor<MesWmProductSalesDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductSalesDO.class);
        verify(productSalesMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductSalesStatusEnum.APPROVING.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testIsProductSalesQuantityMatched_match() {
        // 准备参数
        Long id = 1L;
        // mock 方法（行 11 数量 3，行 12 未填数量）
        when(productSalesLineService.getProductSalesLineListBySalesId(eq(id))).thenReturn(Arrays.asList(
                MesWmProductSalesLineDO.builder().id(11L).salesId(id).quantity(new BigDecimal("3")).build(),
                MesWmProductSalesLineDO.builder().id(12L).salesId(id).build()));
        // mock 方法（行 11 明细合计与行数量小数位不同但数值相等，行 12 有明细）
        when(productSalesDetailService.getProductSalesDetailListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmProductSalesDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("1.250")).build(),
                MesWmProductSalesDetailDO.builder().id(22L).lineId(11L).quantity(new BigDecimal("1.75")).build()));
        when(productSalesDetailService.getProductSalesDetailListByLineId(eq(12L))).thenReturn(Collections.singletonList(
                MesWmProductSalesDetailDO.builder().id(23L).lineId(12L).quantity(new BigDecimal("2")).build()));

        // 调用
        boolean result = productSalesService.isProductSalesQuantityMatched(id);
        // 断言：行数量为空时不比较合计
        assertTrue(result);
    }

    @Test
    public void testIsProductSalesQuantityMatched_detailsEmpty() {
        // 准备参数
        Long id = 1L;
        // mock 方法（行 11 没有拣货明细）
        when(productSalesLineService.getProductSalesLineListBySalesId(eq(id))).thenReturn(Collections.singletonList(
                MesWmProductSalesLineDO.builder().id(11L).salesId(id).quantity(new BigDecimal("3")).build()));
        when(productSalesDetailService.getProductSalesDetailListByLineId(eq(11L))).thenReturn(Collections.emptyList());

        // 调用
        boolean result = productSalesService.isProductSalesQuantityMatched(id);
        // 断言
        assertFalse(result);
    }

    @Test
    public void testIsProductSalesQuantityMatched_mismatch() {
        // 准备参数
        Long id = 1L;
        // mock 方法（行 11 数量 3，明细只拣了 2.99）
        when(productSalesLineService.getProductSalesLineListBySalesId(eq(id))).thenReturn(Collections.singletonList(
                MesWmProductSalesLineDO.builder().id(11L).salesId(id).quantity(new BigDecimal("3")).build()));
        when(productSalesDetailService.getProductSalesDetailListByLineId(eq(11L))).thenReturn(Collections.singletonList(
                MesWmProductSalesDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("2.99")).build()));

        // 调用
        boolean result = productSalesService.isProductSalesQuantityMatched(id);
        // 断言
        assertFalse(result);
    }

    @Test
    public void testStockProductSales_notApproving() {
        // 准备参数
        Long id = 1L;
        // mock 方法（仍在待检测的出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.CONFIRMED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.stockProductSales(id), WM_PRODUCT_SALES_CANNOT_PICK);
        // 断言：不核对明细、不改状态
        verify(productSalesLineService, never()).getProductSalesLineListBySalesId(anyLong());
        verify(productSalesMapper, never()).updateById(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testStockProductSales_detailsEmpty() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待拣货的出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.APPROVING.getStatus()).build());
        // mock 方法（行 11 已拣货，行 12 没有拣货明细）
        when(productSalesLineService.getProductSalesLineListBySalesId(eq(id))).thenReturn(Arrays.asList(
                MesWmProductSalesLineDO.builder().id(11L).salesId(id).quantity(new BigDecimal("3")).build(),
                MesWmProductSalesLineDO.builder().id(12L).salesId(id).quantity(new BigDecimal("2")).build()));
        when(productSalesDetailService.getProductSalesDetailListByLineId(eq(11L))).thenReturn(Collections.singletonList(
                MesWmProductSalesDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("3")).build()));
        when(productSalesDetailService.getProductSalesDetailListByLineId(eq(12L))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.stockProductSales(id), WM_PRODUCT_SALES_DETAILS_EMPTY);
        // 断言：保持待拣货
        verify(productSalesMapper, never()).updateById(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testStockProductSales_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待拣货的出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.APPROVING.getStatus()).build());
        // mock 方法（行 11 已拣货）
        when(productSalesLineService.getProductSalesLineListBySalesId(eq(id))).thenReturn(Collections.singletonList(
                MesWmProductSalesLineDO.builder().id(11L).salesId(id).quantity(new BigDecimal("3")).build()));
        when(productSalesDetailService.getProductSalesDetailListByLineId(eq(11L))).thenReturn(Collections.singletonList(
                MesWmProductSalesDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("3")).build()));

        // 调用
        productSalesService.stockProductSales(id);
        // 断言：进入待填写运单，拣货阶段不写库存流水
        ArgumentCaptor<MesWmProductSalesDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductSalesDO.class);
        verify(productSalesMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductSalesStatusEnum.SHIPPING.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransactionList(anyList());
    }

    @Test
    public void testShippingProductSales_success() {
        // 准备参数
        MesWmProductSalesShippingReqVO reqVO = new MesWmProductSalesShippingReqVO();
        reqVO.setId(1L);
        reqVO.setCarrier("顺丰");
        reqVO.setShippingNumber("SF1001");
        // mock 方法（待填写运单的出库单）
        when(productSalesMapper.selectById(eq(1L))).thenReturn(MesWmProductSalesDO.builder()
                .id(1L).code("PS001").status(MesWmProductSalesStatusEnum.SHIPPING.getStatus()).build());

        // 调用
        productSalesService.shippingProductSales(reqVO);
        // 断言：写入承运商、运单号，进入待执行出库
        ArgumentCaptor<MesWmProductSalesDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductSalesDO.class);
        verify(productSalesMapper).updateById(updateCaptor.capture());
        assertEquals(1L, updateCaptor.getValue().getId());
        assertEquals("顺丰", updateCaptor.getValue().getCarrier());
        assertEquals("SF1001", updateCaptor.getValue().getShippingNumber());
        assertEquals(MesWmProductSalesStatusEnum.APPROVED.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testShippingProductSales_notShipping() {
        // 准备参数
        MesWmProductSalesShippingReqVO reqVO = new MesWmProductSalesShippingReqVO();
        reqVO.setId(1L);
        reqVO.setCarrier("顺丰");
        reqVO.setShippingNumber("SF1001");
        // mock 方法（还在待拣货的出库单）
        when(productSalesMapper.selectById(eq(1L))).thenReturn(MesWmProductSalesDO.builder()
                .id(1L).code("PS001").status(MesWmProductSalesStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.shippingProductSales(reqVO), WM_PRODUCT_SALES_CANNOT_SHIPPING);
        // 断言：不写运单
        verify(productSalesMapper, never()).updateById(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testShippingProductSales_notExists() {
        // 准备参数
        MesWmProductSalesShippingReqVO reqVO = new MesWmProductSalesShippingReqVO();
        reqVO.setId(1L);

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.shippingProductSales(reqVO), WM_PRODUCT_SALES_NOT_EXISTS);
        // 断言：不写运单
        verify(productSalesMapper, never()).updateById(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testFinishProductSales_notApproved() {
        // 准备参数
        Long id = 1L;
        // mock 方法（还在待填写运单的出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.SHIPPING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.finishProductSales(id), WM_PRODUCT_SALES_CANNOT_FINISH);
        // 断言：不扣库存、不改状态
        verify(productSalesDetailService, never()).getProductSalesDetailListBySalesId(anyLong());
        verify(wmTransactionService, never()).createTransactionList(anyList());
        verify(productSalesMapper, never()).updateById(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testFinishProductSales_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行出库的出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.APPROVED.getStatus()).build());
        // mock 方法（明细 21 带批次，明细 22 无批次，分别从不同库位出库）
        MesWmProductSalesDetailDO detail21 = MesWmProductSalesDetailDO.builder().id(21L).salesId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("4")).batchId(31L).batchCode("B31")
                .warehouseId(41L).locationId(51L).areaId(61L).build();
        MesWmProductSalesDetailDO detail22 = MesWmProductSalesDetailDO.builder().id(22L).salesId(id).lineId(12L)
                .itemId(102L).quantity(new BigDecimal("2.50"))
                .warehouseId(42L).locationId(52L).areaId(62L).build();
        when(productSalesDetailService.getProductSalesDetailListBySalesId(eq(id))).thenReturn(Arrays.asList(detail21, detail22));

        // 调用
        productSalesService.finishProductSales(id);
        // 断言：每条明细生成一笔负数出库流水，关联到出库单行
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MesWmTransactionSaveReqBO>> transactionCaptor = ArgumentCaptor.forClass(List.class);
        verify(wmTransactionService).createTransactionList(transactionCaptor.capture());
        List<MesWmTransactionSaveReqBO> transactions = transactionCaptor.getValue();
        assertEquals(2, transactions.size());
        assertOutTransaction(transactions.get(0), detail21);
        assertOutTransaction(transactions.get(1), detail22);
        assertNull(transactions.get(1).getBatchId());
        // 断言：出库单变为已完成
        ArgumentCaptor<MesWmProductSalesDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductSalesDO.class);
        verify(productSalesMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductSalesStatusEnum.FINISHED.getStatus(), updateCaptor.getValue().getStatus());
    }

    /**
     * 断言一条销售出库明细生成的出库流水，并关联到出库单 PS001
     *
     * @param transaction 出库流水
     * @param detail 出库明细
     */
    private static void assertOutTransaction(MesWmTransactionSaveReqBO transaction, MesWmProductSalesDetailDO detail) {
        assertEquals(MesWmTransactionTypeEnum.OUT.getType(), transaction.getType());
        assertEquals(detail.getItemId(), transaction.getItemId());
        assertEquals(0, detail.getQuantity().negate().compareTo(transaction.getQuantity()));
        assertEquals(detail.getBatchId(), transaction.getBatchId());
        assertEquals(detail.getBatchCode(), transaction.getBatchCode());
        assertEquals(detail.getWarehouseId(), transaction.getWarehouseId());
        assertEquals(detail.getLocationId(), transaction.getLocationId());
        assertEquals(detail.getAreaId(), transaction.getAreaId());
        assertEquals(MesBizTypeConstants.WM_PRODUCT_SALES, transaction.getBizType());
        assertEquals(detail.getSalesId(), transaction.getBizId());
        assertEquals("PS001", transaction.getBizCode());
        assertEquals(detail.getLineId(), transaction.getBizLineId());
    }

    @Test
    public void testCancelProductSales_finished() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已完成的出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.cancelProductSales(id), WM_PRODUCT_SALES_CANNOT_CANCEL);
        // 断言：不改状态
        verify(productSalesMapper, never()).updateById(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testCancelProductSales_canceled() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已取消的出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.CANCELED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.cancelProductSales(id), WM_PRODUCT_SALES_CANNOT_CANCEL);
        // 断言：不改状态
        verify(productSalesMapper, never()).updateById(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testCancelProductSales_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待填写运单的出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.SHIPPING.getStatus()).build());

        // 调用
        productSalesService.cancelProductSales(id);
        // 断言：变为已取消，不写库存流水
        ArgumentCaptor<MesWmProductSalesDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductSalesDO.class);
        verify(productSalesMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductSalesStatusEnum.CANCELED.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransactionList(anyList());
    }

    @Test
    public void testConfirmProductSales_notConfirmed() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.PREPARE.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> productSalesService.confirmProductSales(id), WM_PRODUCT_SALES_CANNOT_CONFIRM);
        // 断言：不改状态
        verify(productSalesMapper, never()).updateById(any(MesWmProductSalesDO.class));
    }

    @Test
    public void testConfirmProductSales_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待检测的出库单）
        when(productSalesMapper.selectById(eq(id))).thenReturn(MesWmProductSalesDO.builder()
                .id(id).code("PS001").status(MesWmProductSalesStatusEnum.CONFIRMED.getStatus()).build());

        // 调用
        productSalesService.confirmProductSales(id);
        // 断言：OQC 完成，进入待拣货
        ArgumentCaptor<MesWmProductSalesDO> updateCaptor = ArgumentCaptor.forClass(MesWmProductSalesDO.class);
        verify(productSalesMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmProductSalesStatusEnum.APPROVING.getStatus(), updateCaptor.getValue().getStatus());
    }

}
