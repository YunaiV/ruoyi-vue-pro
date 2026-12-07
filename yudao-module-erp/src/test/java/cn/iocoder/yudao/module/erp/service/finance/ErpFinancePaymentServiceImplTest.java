package cn.iocoder.yudao.module.erp.service.finance;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.payment.ErpFinancePaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpFinancePaymentItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpFinancePaymentMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.common.ErpBizTypeEnum;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseInService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseReturnService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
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
 * {@link ErpFinancePaymentServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpFinancePaymentServiceImplTest extends BaseMockitoUnitTest {

    private static final Integer PURCHASE_IN = ErpBizTypeEnum.PURCHASE_IN.getType();
    private static final Integer PURCHASE_RETURN = ErpBizTypeEnum.PURCHASE_RETURN.getType();

    @InjectMocks
    private ErpFinancePaymentServiceImpl financePaymentService;

    @Mock
    private ErpFinancePaymentMapper financePaymentMapper;
    @Mock
    private ErpFinancePaymentItemMapper financePaymentItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpSupplierService supplierService;
    @Mock
    private ErpAccountService accountService;
    @Mock
    private ErpPurchaseInService purchaseInService;
    @Mock
    private ErpPurchaseReturnService purchaseReturnService;
    @Mock
    private AdminUserApi adminUserApi;

    @Captor
    private ArgumentCaptor<List<ErpFinancePaymentItemDO>> itemsCaptor;

    @Test
    public void testCreateFinancePayment_success() {
        // 准备参数：采购入库付款 60，采购退货冲减 10，优惠 1
        ErpFinancePaymentSaveReqVO reqVO = new ErpFinancePaymentSaveReqVO().setSupplierId(60L).setAccountId(20L)
                .setFinanceUserId(30L).setDiscountPrice(new BigDecimal("1"))
                .setItems(Arrays.asList(
                        new ErpFinancePaymentSaveReqVO.Item().setBizType(PURCHASE_IN).setBizId(100L)
                                .setPaidPrice(BigDecimal.ZERO).setPaymentPrice(new BigDecimal("60")),
                        new ErpFinancePaymentSaveReqVO.Item().setBizType(PURCHASE_RETURN).setBizId(200L)
                                .setPaidPrice(BigDecimal.ZERO).setPaymentPrice(new BigDecimal("-10"))));
        // mock 方法（已审核、同一供应商的采购入库、采购退货）
        when(purchaseInService.validatePurchaseIn(100L)).thenReturn(new ErpPurchaseInDO().setId(100L).setNo("CGRK001")
                .setSupplierId(60L).setTotalPrice(new BigDecimal("100")));
        when(purchaseReturnService.validatePurchaseReturn(200L)).thenReturn(new ErpPurchaseReturnDO().setId(200L)
                .setNo("CGTH001").setSupplierId(60L).setTotalPrice(new BigDecimal("30")));
        // mock 方法（单号、插入时分配编号）
        when(noRedisDAO.generate(ErpNoRedisDAO.FINANCE_PAYMENT_NO_PREFIX)).thenReturn("FKD001");
        doAnswer(invocation -> {
            invocation.<ErpFinancePaymentDO>getArgument(0).setId(1L);
            return 1;
        }).when(financePaymentMapper).insert(any(ErpFinancePaymentDO.class));
        // mock 方法（采购退货的累计付款）：现状是保存时就汇总并回写，采购退货一侧要对汇总结果取反，没有这个桩会空指针
        // 保存未审核的付款单要不要回写待确认（清单 ERP-34），回写本身不断言；用 lenient，口径改变后不会因为桩没用到而失败
        lenient().when(financePaymentItemMapper.selectPaymentPriceSumByBizIdAndBizType(200L, PURCHASE_RETURN))
                .thenReturn(new BigDecimal("-10"));

        // 调用
        Long id = financePaymentService.createFinancePayment(reqVO);
        // 断言：校验供应商、结算账户、财务人员
        assertEquals(1L, id);
        verify(supplierService).validateSupplier(60L);
        verify(accountService).validateAccount(20L);
        verify(adminUserApi).validateUser(30L);
        // 断言：付款单的单号、状态与金额（合计 60 - 10，实付再减去优惠 1）
        ArgumentCaptor<ErpFinancePaymentDO> paymentCaptor = ArgumentCaptor.forClass(ErpFinancePaymentDO.class);
        verify(financePaymentMapper).insert(paymentCaptor.capture());
        ErpFinancePaymentDO payment = paymentCaptor.getValue();
        assertEquals("FKD001", payment.getNo());
        assertEquals(ErpAuditStatus.PROCESS.getStatus(), payment.getStatus());
        assertEquals(new BigDecimal("50"), payment.getTotalPrice());
        assertEquals(new BigDecimal("49"), payment.getPaymentPrice());
        // 断言：付款项的应付金额、单号取自关联单据，采购退货记为负数
        verify(financePaymentItemMapper).insertBatch(itemsCaptor.capture());
        List<ErpFinancePaymentItemDO> items = itemsCaptor.getValue();
        assertEquals(Arrays.asList(1L, 1L), convertList(items, ErpFinancePaymentItemDO::getPaymentId));
        assertEquals(Arrays.asList("CGRK001", "CGTH001"), convertList(items, ErpFinancePaymentItemDO::getBizNo));
        assertEquals(new BigDecimal("100"), items.get(0).getTotalPrice());
        assertEquals(new BigDecimal("-30"), items.get(1).getTotalPrice());
    }

    @Test
    public void testUpdateFinancePayment_success() {
        // 准备参数：保留付款项 11（采购入库 100），移除付款项 12（采购入库 101）
        ErpFinancePaymentSaveReqVO reqVO = new ErpFinancePaymentSaveReqVO().setId(1L).setSupplierId(60L)
                .setDiscountPrice(BigDecimal.ZERO)
                .setItems(Collections.singletonList(new ErpFinancePaymentSaveReqVO.Item().setId(11L)
                        .setBizType(PURCHASE_IN).setBizId(100L).setPaidPrice(BigDecimal.ZERO)
                        .setPaymentPrice(new BigDecimal("70"))));
        // mock 方法（未审核的付款单、采购入库、已有付款项）
        when(financePaymentMapper.selectById(1L)).thenReturn(new ErpFinancePaymentDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(purchaseInService.validatePurchaseIn(100L)).thenReturn(new ErpPurchaseInDO().setId(100L).setNo("CGRK001")
                .setSupplierId(60L).setTotalPrice(new BigDecimal("100")));
        when(financePaymentItemMapper.selectListByPaymentId(1L)).thenReturn(Arrays.asList(
                new ErpFinancePaymentItemDO().setId(11L).setPaymentId(1L).setBizType(PURCHASE_IN).setBizId(100L),
                new ErpFinancePaymentItemDO().setId(12L).setPaymentId(1L).setBizType(PURCHASE_IN).setBizId(101L)));

        // 调用
        financePaymentService.updateFinancePayment(reqVO);
        // 断言：付款单的金额按新的付款项重算
        ArgumentCaptor<ErpFinancePaymentDO> updateCaptor = ArgumentCaptor.forClass(ErpFinancePaymentDO.class);
        verify(financePaymentMapper).updateById(updateCaptor.capture());
        assertEquals(new BigDecimal("70"), updateCaptor.getValue().getTotalPrice());
        assertEquals(new BigDecimal("70"), updateCaptor.getValue().getPaymentPrice());
        // 断言：付款项分别修改、删除
        verify(financePaymentItemMapper).updateBatch(itemsCaptor.capture());
        assertEquals(Collections.singletonList(11L), convertList(itemsCaptor.getValue(), ErpFinancePaymentItemDO::getId));
        verify(financePaymentItemMapper).deleteByIds(Collections.singletonList(12L));
        verify(financePaymentItemMapper, never()).insertBatch(any());
    }

    @Test
    public void testUpdateFinancePayment_approve() {
        // mock 方法（已审核的付款单）
        when(financePaymentMapper.selectById(1L)).thenReturn(new ErpFinancePaymentDO().setId(1L).setNo("FKD001")
                .setStatus(ErpAuditStatus.APPROVE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> financePaymentService.updateFinancePayment(
                new ErpFinancePaymentSaveReqVO().setId(1L)), FINANCE_PAYMENT_UPDATE_FAIL_APPROVE, "FKD001");
        // 断言：付款单不更新
        verify(financePaymentMapper, never()).updateById(any(ErpFinancePaymentDO.class));
    }

    @Test
    public void testUpdateFinancePaymentStatus_approve() {
        // mock 方法（未审核的付款单）
        when(financePaymentMapper.selectById(1L)).thenReturn(new ErpFinancePaymentDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(financePaymentMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any()))
                .thenReturn(1);

        // 调用
        financePaymentService.updateFinancePaymentStatus(1L, ErpAuditStatus.APPROVE.getStatus());
        // 断言
        ArgumentCaptor<ErpFinancePaymentDO> updateCaptor = ArgumentCaptor.forClass(ErpFinancePaymentDO.class);
        verify(financePaymentMapper).updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()),
                updateCaptor.capture());
        assertEquals(ErpAuditStatus.APPROVE.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testUpdateFinancePaymentStatus_sameStatus() {
        // mock 方法（未审核的付款单）
        when(financePaymentMapper.selectById(1L)).thenReturn(new ErpFinancePaymentDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> financePaymentService.updateFinancePaymentStatus(1L,
                ErpAuditStatus.PROCESS.getStatus()), FINANCE_PAYMENT_PROCESS_FAIL);
        // 断言：状态不变
        verify(financePaymentMapper, never()).updateByIdAndStatus(any(), any(), any());
    }

    @Test
    public void testUpdateFinancePaymentStatus_statusChanged() {
        // mock 方法（未审核的付款单，更新时状态已被其它请求修改）
        when(financePaymentMapper.selectById(1L)).thenReturn(new ErpFinancePaymentDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(financePaymentMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any()))
                .thenReturn(0);

        // 调用，并断言异常
        assertServiceException(() -> financePaymentService.updateFinancePaymentStatus(1L,
                ErpAuditStatus.APPROVE.getStatus()), FINANCE_PAYMENT_APPROVE_FAIL);
    }

    @Test
    public void testDeleteFinancePaymentList_success() {
        // mock 方法（未审核的付款单、付款项）
        when(financePaymentMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpFinancePaymentDO().setId(1L).setStatus(ErpAuditStatus.PROCESS.getStatus())));
        when(financePaymentItemMapper.selectListByPaymentId(1L)).thenReturn(Collections.singletonList(
                new ErpFinancePaymentItemDO().setId(11L).setPaymentId(1L).setBizType(PURCHASE_RETURN).setBizId(200L)));
        // mock 方法（删除后，关联单据没有其它付款）
        when(financePaymentItemMapper.selectPaymentPriceSumByBizIdAndBizType(200L, PURCHASE_RETURN))
                .thenReturn(BigDecimal.ZERO);

        // 调用
        financePaymentService.deleteFinancePaymentList(Collections.singletonList(1L));
        // 断言：删除付款单、付款项，并重新汇总采购退货的退款金额
        verify(financePaymentMapper).deleteById(1L);
        verify(financePaymentItemMapper).deleteByIds(Collections.singleton(11L));
        verify(purchaseReturnService).updatePurchaseReturnRefundPrice(200L, BigDecimal.ZERO);
    }

    @Test
    public void testDeleteFinancePaymentList_approve() {
        // mock 方法（已审核的付款单）
        when(financePaymentMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpFinancePaymentDO().setId(1L).setNo("FKD001").setStatus(ErpAuditStatus.APPROVE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> financePaymentService.deleteFinancePaymentList(Collections.singletonList(1L)),
                FINANCE_PAYMENT_DELETE_FAIL_APPROVE, "FKD001");
        // 断言：不删除
        verify(financePaymentMapper, never()).deleteById(any(Long.class));
    }

}
