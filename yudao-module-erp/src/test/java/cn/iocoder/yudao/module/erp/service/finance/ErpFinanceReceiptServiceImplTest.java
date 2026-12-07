package cn.iocoder.yudao.module.erp.service.finance;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.receipt.ErpFinanceReceiptSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinanceReceiptDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinanceReceiptItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOutDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpFinanceReceiptItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpFinanceReceiptMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.common.ErpBizTypeEnum;
import cn.iocoder.yudao.module.erp.service.sale.ErpSaleOutService;
import cn.iocoder.yudao.module.erp.service.sale.ErpSaleReturnService;
import cn.iocoder.yudao.module.erp.service.sale.ErpCustomerService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link ErpFinanceReceiptServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpFinanceReceiptServiceImplTest extends BaseMockitoUnitTest {

    private static final Integer SALE_OUT = ErpBizTypeEnum.SALE_OUT.getType();
    private static final Integer SALE_RETURN = ErpBizTypeEnum.SALE_RETURN.getType();

    @InjectMocks
    private ErpFinanceReceiptServiceImpl financeReceiptService;

    @Mock
    private ErpFinanceReceiptMapper financeReceiptMapper;
    @Mock
    private ErpFinanceReceiptItemMapper financeReceiptItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpCustomerService customerService;
    @Mock
    private ErpAccountService accountService;
    @Mock
    private ErpSaleOutService saleOutService;
    @Mock
    private ErpSaleReturnService saleReturnService;
    @Mock
    private AdminUserApi adminUserApi;

    @Captor
    private ArgumentCaptor<List<ErpFinanceReceiptItemDO>> itemsCaptor;

    @Test
    public void testCreateFinanceReceipt_success() {
        // 准备参数：销售出库收款 60，销售退货冲减 10，优惠 1
        ErpFinanceReceiptSaveReqVO reqVO = new ErpFinanceReceiptSaveReqVO().setCustomerId(60L).setAccountId(20L)
                .setFinanceUserId(30L).setDiscountPrice(new BigDecimal("1"))
                .setItems(Arrays.asList(
                        new ErpFinanceReceiptSaveReqVO.Item().setBizType(SALE_OUT).setBizId(100L)
                                .setReceiptedPrice(BigDecimal.ZERO).setReceiptPrice(new BigDecimal("60")),
                        new ErpFinanceReceiptSaveReqVO.Item().setBizType(SALE_RETURN).setBizId(200L)
                                .setReceiptedPrice(BigDecimal.ZERO).setReceiptPrice(new BigDecimal("-10"))));
        // mock 方法（已审核、同一客户的销售出库、销售退货）
        when(saleOutService.validateSaleOut(100L)).thenReturn(new ErpSaleOutDO().setId(100L).setNo("XSCK001")
                .setCustomerId(60L).setTotalPrice(new BigDecimal("100")));
        when(saleReturnService.validateSaleReturn(200L)).thenReturn(new ErpSaleReturnDO().setId(200L)
                .setNo("XSTH001").setCustomerId(60L).setTotalPrice(new BigDecimal("30")));
        // mock 方法（单号、插入时分配编号）
        when(noRedisDAO.generate(ErpNoRedisDAO.FINANCE_RECEIPT_NO_PREFIX)).thenReturn("SKD001");
        doAnswer(invocation -> {
            invocation.<ErpFinanceReceiptDO>getArgument(0).setId(1L);
            return 1;
        }).when(financeReceiptMapper).insert(any(ErpFinanceReceiptDO.class));
        // mock 方法（销售退货的累计收款）：现状是保存时就汇总并回写，销售退货一侧要对汇总结果取反，没有这个桩会空指针
        // 保存未审核的收款单要不要回写待确认（清单 ERP-34），回写本身不断言；用 lenient，口径改变后不会因为桩没用到而失败
        lenient().when(financeReceiptItemMapper.selectReceiptPriceSumByBizIdAndBizType(200L, SALE_RETURN))
                .thenReturn(new BigDecimal("-10"));

        // 调用
        Long id = financeReceiptService.createFinanceReceipt(reqVO);
        // 断言：校验客户、结算账户、财务人员
        assertEquals(1L, id);
        verify(customerService).validateCustomer(60L);
        verify(accountService).validateAccount(20L);
        verify(adminUserApi).validateUser(30L);
        // 断言：收款单的单号、状态与金额（合计 60 - 10，实收再减去优惠 1）
        ArgumentCaptor<ErpFinanceReceiptDO> receiptCaptor = ArgumentCaptor.forClass(ErpFinanceReceiptDO.class);
        verify(financeReceiptMapper).insert(receiptCaptor.capture());
        ErpFinanceReceiptDO receipt = receiptCaptor.getValue();
        assertEquals("SKD001", receipt.getNo());
        assertEquals(ErpAuditStatus.PROCESS.getStatus(), receipt.getStatus());
        assertEquals(new BigDecimal("50"), receipt.getTotalPrice());
        assertEquals(new BigDecimal("49"), receipt.getReceiptPrice());
        // 断言：收款项的应付金额、单号取自关联单据，销售退货记为负数
        verify(financeReceiptItemMapper).insertBatch(itemsCaptor.capture());
        List<ErpFinanceReceiptItemDO> items = itemsCaptor.getValue();
        assertEquals(Arrays.asList(1L, 1L), convertList(items, ErpFinanceReceiptItemDO::getReceiptId));
        assertEquals(Arrays.asList("XSCK001", "XSTH001"), convertList(items, ErpFinanceReceiptItemDO::getBizNo));
        assertEquals(new BigDecimal("100"), items.get(0).getTotalPrice());
        assertEquals(new BigDecimal("-30"), items.get(1).getTotalPrice());
    }

    @Test
    public void testUpdateFinanceReceipt_success() {
        // 准备参数：保留收款项 11（销售出库 100），移除收款项 12（销售出库 101）
        ErpFinanceReceiptSaveReqVO reqVO = new ErpFinanceReceiptSaveReqVO().setId(1L).setCustomerId(60L)
                .setDiscountPrice(BigDecimal.ZERO)
                .setItems(Collections.singletonList(new ErpFinanceReceiptSaveReqVO.Item().setId(11L)
                        .setBizType(SALE_OUT).setBizId(100L).setReceiptedPrice(BigDecimal.ZERO)
                        .setReceiptPrice(new BigDecimal("70"))));
        // mock 方法（未审核的收款单、销售出库、已有收款项）
        when(financeReceiptMapper.selectById(1L)).thenReturn(new ErpFinanceReceiptDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(saleOutService.validateSaleOut(100L)).thenReturn(new ErpSaleOutDO().setId(100L).setNo("XSCK001")
                .setCustomerId(60L).setTotalPrice(new BigDecimal("100")));
        when(financeReceiptItemMapper.selectListByReceiptId(1L)).thenReturn(Arrays.asList(
                new ErpFinanceReceiptItemDO().setId(11L).setReceiptId(1L).setBizType(SALE_OUT).setBizId(100L),
                new ErpFinanceReceiptItemDO().setId(12L).setReceiptId(1L).setBizType(SALE_OUT).setBizId(101L)));

        // 调用
        financeReceiptService.updateFinanceReceipt(reqVO);
        // 断言：收款单的金额按新的收款项重算
        ArgumentCaptor<ErpFinanceReceiptDO> updateCaptor = ArgumentCaptor.forClass(ErpFinanceReceiptDO.class);
        verify(financeReceiptMapper).updateById(updateCaptor.capture());
        assertEquals(new BigDecimal("70"), updateCaptor.getValue().getTotalPrice());
        assertEquals(new BigDecimal("70"), updateCaptor.getValue().getReceiptPrice());
        // 断言：收款项分别修改、删除
        verify(financeReceiptItemMapper).updateBatch(itemsCaptor.capture());
        assertEquals(Collections.singletonList(11L), convertList(itemsCaptor.getValue(), ErpFinanceReceiptItemDO::getId));
        verify(financeReceiptItemMapper).deleteByIds(Collections.singletonList(12L));
        verify(financeReceiptItemMapper, never()).insertBatch(any());
    }

    @Test
    public void testUpdateFinanceReceipt_approve() {
        // mock 方法（已审核的收款单）
        when(financeReceiptMapper.selectById(1L)).thenReturn(new ErpFinanceReceiptDO().setId(1L).setNo("SKD001")
                .setStatus(ErpAuditStatus.APPROVE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> financeReceiptService.updateFinanceReceipt(
                new ErpFinanceReceiptSaveReqVO().setId(1L)), FINANCE_RECEIPT_UPDATE_FAIL_APPROVE, "SKD001");
        // 断言：收款单不更新
        verify(financeReceiptMapper, never()).updateById(any(ErpFinanceReceiptDO.class));
    }

    @Test
    public void testUpdateFinanceReceiptStatus_approve() {
        // mock 方法（未审核的收款单）
        when(financeReceiptMapper.selectById(1L)).thenReturn(new ErpFinanceReceiptDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(financeReceiptMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any()))
                .thenReturn(1);

        // 调用
        financeReceiptService.updateFinanceReceiptStatus(1L, ErpAuditStatus.APPROVE.getStatus());
        // 断言
        ArgumentCaptor<ErpFinanceReceiptDO> updateCaptor = ArgumentCaptor.forClass(ErpFinanceReceiptDO.class);
        verify(financeReceiptMapper).updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()),
                updateCaptor.capture());
        assertEquals(ErpAuditStatus.APPROVE.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testUpdateFinanceReceiptStatus_sameStatus() {
        // mock 方法（未审核的收款单）
        when(financeReceiptMapper.selectById(1L)).thenReturn(new ErpFinanceReceiptDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> financeReceiptService.updateFinanceReceiptStatus(1L,
                ErpAuditStatus.PROCESS.getStatus()), FINANCE_RECEIPT_PROCESS_FAIL);
        // 断言：状态不变
        verify(financeReceiptMapper, never()).updateByIdAndStatus(any(), any(), any());
    }

    @Test
    public void testUpdateFinanceReceiptStatus_statusChanged() {
        // mock 方法（未审核的收款单，更新时状态已被其它请求修改）
        when(financeReceiptMapper.selectById(1L)).thenReturn(new ErpFinanceReceiptDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(financeReceiptMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any()))
                .thenReturn(0);

        // 调用，并断言异常
        assertServiceException(() -> financeReceiptService.updateFinanceReceiptStatus(1L,
                ErpAuditStatus.APPROVE.getStatus()), FINANCE_RECEIPT_APPROVE_FAIL);
    }

    @Test
    public void testDeleteFinanceReceiptList_success() {
        // mock 方法（未审核的收款单、收款项）
        when(financeReceiptMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpFinanceReceiptDO().setId(1L).setStatus(ErpAuditStatus.PROCESS.getStatus())));
        when(financeReceiptItemMapper.selectListByReceiptId(1L)).thenReturn(Collections.singletonList(
                new ErpFinanceReceiptItemDO().setId(11L).setReceiptId(1L).setBizType(SALE_RETURN).setBizId(200L)));
        // mock 方法（删除后，关联单据没有其它收款）
        when(financeReceiptItemMapper.selectReceiptPriceSumByBizIdAndBizType(200L, SALE_RETURN))
                .thenReturn(BigDecimal.ZERO);

        // 调用
        financeReceiptService.deleteFinanceReceiptList(Collections.singletonList(1L));
        // 断言：删除收款单、收款项，并重新汇总销售退货的退款金额
        verify(financeReceiptMapper).deleteById(1L);
        verify(financeReceiptItemMapper).deleteByIds(Collections.singleton(11L));
        verify(saleReturnService).updateSaleReturnRefundPrice(200L, BigDecimal.ZERO);
    }

    @Test
    public void testDeleteFinanceReceiptList_approve() {
        // mock 方法（已审核的收款单）
        when(financeReceiptMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpFinanceReceiptDO().setId(1L).setNo("SKD001").setStatus(ErpAuditStatus.APPROVE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> financeReceiptService.deleteFinanceReceiptList(Collections.singletonList(1L)),
                FINANCE_RECEIPT_DELETE_FAIL_APPROVE, "SKD001");
        // 断言：不删除
        verify(financeReceiptMapper, never()).deleteById(any(Long.class));
    }

}
