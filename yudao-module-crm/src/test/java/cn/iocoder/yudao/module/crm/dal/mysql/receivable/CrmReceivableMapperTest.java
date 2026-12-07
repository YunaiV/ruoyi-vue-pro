package cn.iocoder.yudao.module.crm.dal.mysql.receivable;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.crm.dal.dataobject.receivable.CrmReceivableDO;
import cn.iocoder.yudao.module.crm.enums.common.CrmAuditStatusEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link CrmReceivableMapper} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmReceivableMapperTest extends BaseDbUnitTest {

    private static final Long LOGIN_USER_ID = 100L;
    private static final Long OTHER_USER_ID = 200L;

    @Resource
    private CrmReceivableMapper receivableMapper;

    @Test
    public void testSelectSumPriceMapByContractIds() {
        // mock 数据：合同 1 下草稿、审批中、审批通过、审批不通过的回款；合同 2 下审批通过的回款；合同 3 下只有审批不通过的回款
        insertReceivable(1L, LOGIN_USER_ID, "100", CrmAuditStatusEnum.DRAFT);
        insertReceivable(1L, LOGIN_USER_ID, "200", CrmAuditStatusEnum.PROCESS);
        insertReceivable(1L, LOGIN_USER_ID, "300", CrmAuditStatusEnum.APPROVE);
        insertReceivable(1L, LOGIN_USER_ID, "400", CrmAuditStatusEnum.REJECT);
        insertReceivable(2L, OTHER_USER_ID, "50", CrmAuditStatusEnum.APPROVE);
        insertReceivable(3L, LOGIN_USER_ID, "70", CrmAuditStatusEnum.REJECT);

        // 调用
        Map<Long, BigDecimal> priceMap = receivableMapper.selectSumPriceMapByContractIds(Arrays.asList(1L, 2L, 3L));
        // 断言：只汇总草稿、审批中、审批通过；没有符合条件回款的合同不返回
        assertEquals(2, priceMap.size());
        assertEquals(0, new BigDecimal("600").compareTo(priceMap.get(1L)));
        assertEquals(0, new BigDecimal("50").compareTo(priceMap.get(2L)));
    }

    @Test
    public void testSelectSumPriceMapByContractIds_empty() {
        // 调用
        Map<Long, BigDecimal> priceMap = receivableMapper.selectSumPriceMapByContractIds(Collections.emptyList());
        // 断言
        assertTrue(priceMap.isEmpty());
    }

    private CrmReceivableDO insertReceivable(Long contractId, Long ownerUserId, String price, CrmAuditStatusEnum auditStatus) {
        CrmReceivableDO receivable = new CrmReceivableDO().setNo("HK").setContractId(contractId).setCustomerId(1L)
                .setOwnerUserId(ownerUserId).setPrice(new BigDecimal(price)).setAuditStatus(auditStatus.getStatus());
        receivableMapper.insert(receivable);
        return receivable;
    }

}
