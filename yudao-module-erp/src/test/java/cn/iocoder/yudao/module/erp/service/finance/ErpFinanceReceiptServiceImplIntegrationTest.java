package cn.iocoder.yudao.module.erp.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.receipt.ErpFinanceReceiptPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinanceReceiptDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinanceReceiptItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpFinanceReceiptItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpFinanceReceiptMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.common.ErpBizTypeEnum;
import cn.iocoder.yudao.module.erp.service.sale.ErpSaleOutService;
import cn.iocoder.yudao.module.erp.service.sale.ErpSaleReturnService;
import cn.iocoder.yudao.module.erp.service.sale.ErpCustomerService;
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
 * {@link ErpFinanceReceiptServiceImpl} 的数据库单元测试类：使用真实的 Mapper，核对分页按业务单号连表后的去重，以及删除后按关联单据汇总收款金额
 *
 * 编排、金额计算等分支见 {@link ErpFinanceReceiptServiceImplTest}
 *
 * @author 芋道源码
 */
@Import({ErpFinanceReceiptServiceImpl.class, ErpNoRedisDAO.class, MybatisPlusJoinAutoConfiguration.class})
public class ErpFinanceReceiptServiceImplIntegrationTest extends BaseDbAndRedisUnitTest {

    private static final Integer SALE_OUT = ErpBizTypeEnum.SALE_OUT.getType();
    private static final Integer SALE_RETURN = ErpBizTypeEnum.SALE_RETURN.getType();

    @Resource
    private ErpFinanceReceiptService financeReceiptService;

    @Resource
    private ErpFinanceReceiptMapper financeReceiptMapper;
    @Resource
    private ErpFinanceReceiptItemMapper financeReceiptItemMapper;

    @MockitoBean
    private ErpCustomerService customerService;
    @MockitoBean
    private ErpAccountService accountService;
    @MockitoBean
    private ErpSaleOutService saleOutService;
    @MockitoBean
    private ErpSaleReturnService saleReturnService;

    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testGetFinanceReceiptPage_bizNo() {
        // mock 数据：收款单 1 有两个业务单号相同的收款项，收款单 2 是其它业务单号
        ErpFinanceReceiptDO receipt = insertReceipt(ErpAuditStatus.PROCESS);
        ErpFinanceReceiptDO otherReceipt = insertReceipt(ErpAuditStatus.PROCESS);
        financeReceiptItemMapper.insertBatch(Arrays.asList(
                new ErpFinanceReceiptItemDO().setReceiptId(receipt.getId()).setBizNo("XSCK001"),
                new ErpFinanceReceiptItemDO().setReceiptId(receipt.getId()).setBizNo("XSCK001"),
                new ErpFinanceReceiptItemDO().setReceiptId(otherReceipt.getId()).setBizNo("XSCK002")));

        // 调用
        PageResult<ErpFinanceReceiptDO> pageResult = financeReceiptService.getFinanceReceiptPage(
                new ErpFinanceReceiptPageReqVO().setBizNo("XSCK001"));
        // 断言：按业务单号精确匹配；同一收款单命中多个收款项时，列表和总数都只算一次
        assertEquals(Collections.singletonList(receipt.getId()),
                convertList(pageResult.getList(), ErpFinanceReceiptDO::getId));
        assertEquals(1L, pageResult.getTotal());
    }

    @Test
    public void testDeleteFinanceReceiptList_success() {
        // mock 数据：销售出库 100 在两张已审核的收款单里各有一笔收款，合计 90071992547409.930001，超出 double 能精确表示的位数
        ErpFinanceReceiptDO approveReceipt1 = insertReceipt(ErpAuditStatus.APPROVE);
        ErpFinanceReceiptDO approveReceipt2 = insertReceipt(ErpAuditStatus.APPROVE);
        insertItem(approveReceipt1.getId(), SALE_OUT, 100L, "90071992547400.93");
        insertItem(approveReceipt2.getId(), SALE_OUT, 100L, "9.000001");
        // mock 数据：业务类型不同、业务编号不同、已删除的收款项，不参与汇总
        insertItem(approveReceipt1.getId(), SALE_RETURN, 100L, "-5");
        insertItem(approveReceipt1.getId(), SALE_OUT, 101L, "100");
        ErpFinanceReceiptItemDO deletedItem = insertItem(approveReceipt2.getId(), SALE_OUT, 100L, "1000");
        financeReceiptItemMapper.deleteById(deletedItem.getId());
        // mock 数据：要删除的未审核收款单，付了销售出库 100，冲减了销售退货 200
        ErpFinanceReceiptDO receipt = insertReceipt(ErpAuditStatus.PROCESS);
        ErpFinanceReceiptItemDO saleOutItem = insertItem(receipt.getId(), SALE_OUT, 100L, "7");
        ErpFinanceReceiptItemDO saleReturnItem = insertItem(receipt.getId(), SALE_RETURN, 200L, "-3");

        // 调用
        financeReceiptService.deleteFinanceReceiptList(Collections.singletonList(receipt.getId()));
        // 断言：收款单、收款项被删除
        assertNull(financeReceiptMapper.selectById(receipt.getId()));
        assertNull(financeReceiptItemMapper.selectById(saleOutItem.getId()));
        assertNull(financeReceiptItemMapper.selectById(saleReturnItem.getId()));
        // 断言：销售出库 100 按剩下的收款项重新汇总，不丢失精度
        verify(saleOutService).updateSaleOutReceiptPrice(eq(100L),
                argThat(price -> new BigDecimal("90071992547409.930001").compareTo(price) == 0));
        // 断言：销售退货 200 没有剩下的收款项，SUM 为空时汇总结果是 ZERO
        verify(saleReturnService).updateSaleReturnRefundPrice(200L, BigDecimal.ZERO);
    }

    private ErpFinanceReceiptDO insertReceipt(ErpAuditStatus status) {
        ErpFinanceReceiptDO receipt = new ErpFinanceReceiptDO().setStatus(status.getStatus());
        financeReceiptMapper.insert(receipt);
        return receipt;
    }

    private ErpFinanceReceiptItemDO insertItem(Long receiptId, Integer bizType, Long bizId, String receiptPrice) {
        ErpFinanceReceiptItemDO item = new ErpFinanceReceiptItemDO().setReceiptId(receiptId).setBizType(bizType)
                .setBizId(bizId).setReceiptPrice(new BigDecimal(receiptPrice));
        financeReceiptItemMapper.insert(item);
        return item;
    }

}
