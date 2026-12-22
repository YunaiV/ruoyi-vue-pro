package cn.iocoder.yudao.module.erp.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.payment.ErpFinancePaymentPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpFinancePaymentItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpFinancePaymentMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.common.ErpBizTypeEnum;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseInService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseReturnService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

/**
 * {@link ErpFinancePaymentServiceImpl} 的数据库单元测试类：使用真实的 Mapper，核对分页按业务单号连表后的去重，以及删除后按关联单据汇总付款金额
 *
 * 编排、金额计算等分支见 {@link ErpFinancePaymentServiceImplTest}
 *
 * @author 芋道源码
 */
@Import({ErpFinancePaymentServiceImpl.class, ErpNoRedisDAO.class, MybatisPlusJoinAutoConfiguration.class})
public class ErpFinancePaymentServiceImplIntegrationTest extends BaseDbAndRedisUnitTest {

    private static final Integer PURCHASE_IN = ErpBizTypeEnum.PURCHASE_IN.getType();
    private static final Integer PURCHASE_RETURN = ErpBizTypeEnum.PURCHASE_RETURN.getType();

    @Resource
    private ErpFinancePaymentService financePaymentService;

    @Resource
    private ErpFinancePaymentMapper financePaymentMapper;
    @Resource
    private ErpFinancePaymentItemMapper financePaymentItemMapper;

    @MockitoBean
    private ErpSupplierService supplierService;
    @MockitoBean
    private ErpAccountService accountService;
    @MockitoBean
    private ErpPurchaseInService purchaseInService;
    @MockitoBean
    private ErpPurchaseReturnService purchaseReturnService;

    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testGetFinancePaymentPage_bizNo() {
        // mock 数据：付款单 1 有两个业务单号相同的付款项，付款单 2 是其它业务单号
        ErpFinancePaymentDO payment = insertPayment(ErpAuditStatus.PROCESS);
        ErpFinancePaymentDO otherPayment = insertPayment(ErpAuditStatus.PROCESS);
        financePaymentItemMapper.insertBatch(Arrays.asList(
                new ErpFinancePaymentItemDO().setPaymentId(payment.getId()).setBizNo("CGRK001"),
                new ErpFinancePaymentItemDO().setPaymentId(payment.getId()).setBizNo("CGRK001"),
                new ErpFinancePaymentItemDO().setPaymentId(otherPayment.getId()).setBizNo("CGRK002")));

        // 调用
        PageResult<ErpFinancePaymentDO> pageResult = financePaymentService.getFinancePaymentPage(
                new ErpFinancePaymentPageReqVO().setBizNo("CGRK001"));
        // 断言：按业务单号精确匹配；同一付款单命中多个付款项时，列表和总数都只算一次
        assertEquals(Collections.singletonList(payment.getId()),
                convertList(pageResult.getList(), ErpFinancePaymentDO::getId));
        assertEquals(1L, pageResult.getTotal());
    }

    @Test
    public void testDeleteFinancePaymentList_success() {
        // mock 数据：采购入库 100 在两张已审核的付款单里各有一笔付款，合计 90071992547409.930001，超出 double 能精确表示的位数
        ErpFinancePaymentDO approvePayment1 = insertPayment(ErpAuditStatus.APPROVE);
        ErpFinancePaymentDO approvePayment2 = insertPayment(ErpAuditStatus.APPROVE);
        insertItem(approvePayment1.getId(), PURCHASE_IN, 100L, "90071992547400.93");
        insertItem(approvePayment2.getId(), PURCHASE_IN, 100L, "9.000001");
        // mock 数据：业务类型不同、业务编号不同、已删除的付款项，不参与汇总
        insertItem(approvePayment1.getId(), PURCHASE_RETURN, 100L, "-5");
        insertItem(approvePayment1.getId(), PURCHASE_IN, 101L, "100");
        ErpFinancePaymentItemDO deletedItem = insertItem(approvePayment2.getId(), PURCHASE_IN, 100L, "1000");
        financePaymentItemMapper.deleteById(deletedItem.getId());
        // mock 数据：要删除的未审核付款单，付了采购入库 100，冲减了采购退货 200
        ErpFinancePaymentDO payment = insertPayment(ErpAuditStatus.PROCESS);
        ErpFinancePaymentItemDO purchaseInItem = insertItem(payment.getId(), PURCHASE_IN, 100L, "7");
        ErpFinancePaymentItemDO purchaseReturnItem = insertItem(payment.getId(), PURCHASE_RETURN, 200L, "-3");

        // 调用
        financePaymentService.deleteFinancePaymentList(Collections.singletonList(payment.getId()));
        // 断言：付款单、付款项被删除
        assertNull(financePaymentMapper.selectById(payment.getId()));
        assertNull(financePaymentItemMapper.selectById(purchaseInItem.getId()));
        assertNull(financePaymentItemMapper.selectById(purchaseReturnItem.getId()));
        // 断言：采购入库 100 按剩下的付款项重新汇总，不丢失精度
        verify(purchaseInService).updatePurchaseInPaymentPrice(eq(100L),
                argThat(price -> new BigDecimal("90071992547409.930001").compareTo(price) == 0));
        // 断言：采购退货 200 没有剩下的付款项，SUM 为空时汇总结果是 ZERO
        verify(purchaseReturnService).updatePurchaseReturnRefundPrice(200L, BigDecimal.ZERO);
    }

    private ErpFinancePaymentDO insertPayment(ErpAuditStatus status) {
        ErpFinancePaymentDO payment = new ErpFinancePaymentDO().setStatus(status.getStatus());
        financePaymentMapper.insert(payment);
        return payment;
    }

    private ErpFinancePaymentItemDO insertItem(Long paymentId, Integer bizType, Long bizId, String paymentPrice) {
        ErpFinancePaymentItemDO item = new ErpFinancePaymentItemDO().setPaymentId(paymentId).setBizType(bizType)
                .setBizId(bizId).setPaymentPrice(new BigDecimal(paymentPrice));
        financePaymentItemMapper.insert(item);
        return item;
    }

}
