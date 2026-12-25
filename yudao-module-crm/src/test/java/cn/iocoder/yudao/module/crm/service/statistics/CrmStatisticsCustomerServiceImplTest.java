package cn.iocoder.yudao.module.crm.service.statistics;

import cn.iocoder.yudao.framework.common.enums.DateIntervalEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.customer.CrmStatisticsCustomerContractSummaryRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.customer.CrmStatisticsCustomerReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.customer.CrmStatisticsCustomerSummaryByDateRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.customer.CrmStatisticsCustomerSummaryByUserRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.customer.CrmStatisticsPoolSummaryByUserRespVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contract.CrmContractDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.customer.CrmCustomerDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.receivable.CrmReceivableDO;
import cn.iocoder.yudao.module.crm.dal.mysql.contract.CrmContractMapper;
import cn.iocoder.yudao.module.crm.dal.mysql.customer.CrmCustomerMapper;
import cn.iocoder.yudao.module.crm.dal.mysql.receivable.CrmReceivableMapper;
import cn.iocoder.yudao.module.crm.enums.common.CrmAuditStatusEnum;
import cn.iocoder.yudao.module.crm.service.permission.CrmOwnerRecordService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * {@link CrmStatisticsCustomerServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(CrmStatisticsCustomerServiceImpl.class)
public class CrmStatisticsCustomerServiceImplTest extends BaseDbUnitTest {

    private static final LocalDateTime BEGIN_TIME = LocalDateTime.of(2024, 1, 1, 0, 0, 0);
    private static final LocalDateTime END_TIME = LocalDateTime.of(2024, 12, 31, 23, 59, 59);

    @Resource
    private CrmStatisticsCustomerServiceImpl customerService;

    @Resource
    private CrmCustomerMapper customerMapper;
    @Resource
    private CrmContractMapper contractMapper;
    @Resource
    private CrmReceivableMapper receivableMapper;

    @MockitoBean
    private CrmOwnerRecordService ownerRecordService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    @Test
    public void testGetCustomerSummaryByDate() {
        // mock 数据（新建客户数：1 号 2 个、2 号 3 个；成交客户数：2 号 1 个）
        insertCustomer(100L, LocalDateTime.of(2024, 1, 1, 10, 0, 0));
        insertCustomer(100L, LocalDateTime.of(2024, 1, 1, 11, 0, 0));
        insertCustomer(100L, LocalDateTime.of(2024, 1, 2, 10, 0, 0));
        insertCustomer(100L, LocalDateTime.of(2024, 1, 2, 11, 0, 0));
        CrmCustomerDO dealCustomer = insertCustomer(100L, LocalDateTime.of(2024, 1, 2, 12, 0, 0));
        insertContract(dealCustomer.getId(), 100L, "合同", "500", CrmAuditStatusEnum.APPROVE);
        // 准备参数：选中某个员工，按天统计 2 天
        CrmStatisticsCustomerReqVO reqVO = new CrmStatisticsCustomerReqVO().setDeptId(10L).setUserId(100L)
                .setInterval(DateIntervalEnum.DAY.getInterval()).setTimes(new LocalDateTime[]{
                        LocalDateTime.of(2024, 1, 1, 0, 0, 0), LocalDateTime.of(2024, 1, 2, 23, 59, 59)});

        // 调用
        List<CrmStatisticsCustomerSummaryByDateRespVO> list = customerService.getCustomerSummaryByDate(reqVO);
        // 断言：每天一条，没有数据的补 0
        assertEquals(2, list.size());
        assertEquals("2024-01-01", list.get(0).getTime());
        assertEquals(2, list.get(0).getCustomerCreateCount());
        assertEquals(0, list.get(0).getCustomerDealCount());
        assertEquals("2024-01-02", list.get(1).getTime());
        assertEquals(3, list.get(1).getCustomerCreateCount());
        assertEquals(1, list.get(1).getCustomerDealCount());
    }

    @Test
    public void testGetCustomerSummaryByUser() {
        // mock 数据（员工 100 新建 2 个、成交 1 个客户；员工 101 合同 500、回款 300）
        insertCustomer(100L, BEGIN_TIME);
        CrmCustomerDO dealCustomer = insertCustomer(100L, BEGIN_TIME);
        CrmContractDO contract = insertContract(dealCustomer.getId(), 101L, "合同", "500", CrmAuditStatusEnum.APPROVE);
        insertReceivable(contract, "300", CrmAuditStatusEnum.APPROVE);
        // 准备参数：选中某个部门
        CrmStatisticsCustomerReqVO reqVO = buildDeptReqVO();
        // mock 方法（部门下的两个员工）
        AdminUserRespDTO user100 = new AdminUserRespDTO().setId(100L).setNickname("芋道");
        AdminUserRespDTO user101 = new AdminUserRespDTO().setId(101L).setNickname("源码");
        when(adminUserApi.getUserListByDeptIds(Collections.singletonList(10L))).thenReturn(Arrays.asList(user100, user101));
        // mock 方法（员工信息）
        Map<Long, AdminUserRespDTO> userMap = new HashMap<>();
        userMap.put(100L, user100);
        userMap.put(101L, user101);
        when(adminUserApi.getUserMap(new HashSet<>(Arrays.asList(100L, 101L)))).thenReturn(userMap);

        // 调用
        List<CrmStatisticsCustomerSummaryByUserRespVO> list = customerService.getCustomerSummaryByUser(reqVO);
        // 断言：每个员工一条，没有数据的补 0，并拼接昵称
        assertEquals(2, list.size());
        assertEquals(100L, list.get(0).getOwnerUserId());
        assertEquals("芋道", list.get(0).getOwnerUserName());
        assertEquals(2, list.get(0).getCustomerCreateCount());
        assertEquals(1, list.get(0).getCustomerDealCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(list.get(0).getContractPrice()));
        assertEquals(101L, list.get(1).getOwnerUserId());
        assertEquals("源码", list.get(1).getOwnerUserName());
        assertEquals(0, list.get(1).getCustomerCreateCount());
        assertEquals(0, new BigDecimal("500").compareTo(list.get(1).getContractPrice()));
        assertEquals(0, new BigDecimal("300").compareTo(list.get(1).getReceivablePrice()));
    }

    @Test
    public void testGetContractSummary() {
        // mock 数据：没有回款的合同
        CrmCustomerDO customer = insertCustomer(100L, BEGIN_TIME);
        insertContract(customer.getId(), 100L, "无回款合同", "1000", CrmAuditStatusEnum.APPROVE);
        // mock 数据：只有已删除、未审批通过回款的合同
        CrmContractDO invalidContract = insertContract(customer.getId(), 100L, "无有效回款合同", "2000", CrmAuditStatusEnum.APPROVE);
        receivableMapper.deleteById(insertReceivable(invalidContract, "10", CrmAuditStatusEnum.APPROVE).getId());
        insertReceivable(invalidContract, "20", CrmAuditStatusEnum.DRAFT);
        insertReceivable(invalidContract, "30", CrmAuditStatusEnum.PROCESS);
        insertReceivable(invalidContract, "40", CrmAuditStatusEnum.REJECT);
        insertReceivable(invalidContract, "50", CrmAuditStatusEnum.CANCEL);
        // mock 数据：两份同名合同，其中一份有多笔有效回款，并混有已删除、未审批通过的回款
        CrmContractDO multipleContract = insertContract(customer.getId(), 100L, "同名合同", "3000", CrmAuditStatusEnum.APPROVE);
        insertReceivable(multipleContract, "100.50", CrmAuditStatusEnum.APPROVE);
        insertReceivable(multipleContract, "200", CrmAuditStatusEnum.APPROVE);
        receivableMapper.deleteById(insertReceivable(multipleContract, "400", CrmAuditStatusEnum.APPROVE).getId());
        insertReceivable(multipleContract, "800", CrmAuditStatusEnum.PROCESS);
        CrmContractDO sameNameContract = insertContract(customer.getId(), 100L, "同名合同", "4000", CrmAuditStatusEnum.APPROVE);
        insertReceivable(sameNameContract, "60", CrmAuditStatusEnum.APPROVE);
        // 准备参数
        CrmStatisticsCustomerReqVO reqVO = buildDeptReqVO().setUserId(100L);
        // mock 方法（负责人、创建人信息）
        Map<Long, AdminUserRespDTO> userMap = new HashMap<>();
        userMap.put(100L, new AdminUserRespDTO().setId(100L).setNickname("芋道"));
        userMap.put(200L, new AdminUserRespDTO().setId(200L).setNickname("源码"));
        when(adminUserApi.getUserMap(new HashSet<>(Arrays.asList(100L, 200L)))).thenReturn(userMap);

        // 调用
        List<CrmStatisticsCustomerContractSummaryRespVO> list = customerService.getContractSummary(reqVO);
        // 断言：每份合同一行，只合计未删除且审批通过的回款，没有时为 0
        assertEquals(4, list.size());
        list.sort(Comparator.comparing(CrmStatisticsCustomerContractSummaryRespVO::getTotalPrice));
        assertContractSummary(list.get(0), "无回款合同", "1000", "0");
        assertContractSummary(list.get(1), "无有效回款合同", "2000", "0");
        assertContractSummary(list.get(2), "同名合同", "3000", "300.50");
        assertContractSummary(list.get(3), "同名合同", "4000", "60");
        // 断言：客户信息，并拼接昵称
        assertEquals("芋道客户", list.get(0).getCustomerName());
        assertEquals(BEGIN_TIME, list.get(0).getCreateTime());
        assertEquals("芋道", list.get(0).getOwnerUserName());
        assertEquals("源码", list.get(0).getCreatorUserName());
    }

    @Test
    public void testGetContractSummary_filter() {
        // mock 数据：客户在时间范围的边界上，合同的负责人不是选中的员工，按客户的负责人统计
        CrmCustomerDO customer = insertCustomer(100L, END_TIME);
        insertContract(customer.getId(), 101L, "匹配合同", "1000", CrmAuditStatusEnum.APPROVE);
        // mock 数据：未审批通过、已删除的合同
        insertContract(customer.getId(), 100L, "审批中合同", "2000", CrmAuditStatusEnum.PROCESS);
        contractMapper.deleteById(insertContract(customer.getId(), 100L, "已删除合同", "3000", CrmAuditStatusEnum.APPROVE).getId());
        // mock 数据：其他负责人、时间范围外、已删除的客户
        CrmCustomerDO otherCustomer = insertCustomer(101L, BEGIN_TIME);
        insertContract(otherCustomer.getId(), 100L, "其他负责人合同", "4000", CrmAuditStatusEnum.APPROVE);
        CrmCustomerDO expiredCustomer = insertCustomer(100L, BEGIN_TIME.minusSeconds(1));
        insertContract(expiredCustomer.getId(), 100L, "时间范围外合同", "5000", CrmAuditStatusEnum.APPROVE);
        CrmCustomerDO deletedCustomer = insertCustomer(100L, BEGIN_TIME);
        insertContract(deletedCustomer.getId(), 100L, "已删除客户合同", "6000", CrmAuditStatusEnum.APPROVE);
        customerMapper.deleteById(deletedCustomer.getId());
        // 准备参数
        CrmStatisticsCustomerReqVO reqVO = buildDeptReqVO().setUserId(100L);

        // 调用
        List<CrmStatisticsCustomerContractSummaryRespVO> list = customerService.getContractSummary(reqVO);
        // 断言
        assertEquals(1, list.size());
        assertContractSummary(list.get(0), "匹配合同", "1000", "0");
    }

    @Test
    public void testGetPoolSummaryByUser() {
        // 准备参数：选中某个员工
        CrmStatisticsCustomerReqVO reqVO = buildDeptReqVO().setUserId(100L);
        // mock 方法（员工 100 放入公海 2 次、领取 1 次）
        CrmStatisticsPoolSummaryByUserRespVO putCount = new CrmStatisticsPoolSummaryByUserRespVO().setCustomerPutCount(2);
        putCount.setOwnerUserId(100L);
        CrmStatisticsPoolSummaryByUserRespVO takeCount = new CrmStatisticsPoolSummaryByUserRespVO().setCustomerTakeCount(1);
        takeCount.setOwnerUserId(100L);
        when(ownerRecordService.getPoolCustomerPutCountByUser(reqVO)).thenReturn(Collections.singletonList(putCount));
        when(ownerRecordService.getPoolCustomerTakeCountByUser(reqVO)).thenReturn(Collections.singletonList(takeCount));

        // 调用
        List<CrmStatisticsPoolSummaryByUserRespVO> list = customerService.getPoolSummaryByUser(reqVO);
        // 断言
        assertEquals(1, list.size());
        assertEquals(100L, list.get(0).getOwnerUserId());
        assertEquals(2, list.get(0).getCustomerPutCount());
        assertEquals(1, list.get(0).getCustomerTakeCount());
    }

    @Test
    public void testGetCustomerSummaryByUser_noUser() {
        // 准备参数：部门下没有员工
        CrmStatisticsCustomerReqVO reqVO = buildDeptReqVO();

        // 调用
        List<CrmStatisticsCustomerSummaryByUserRespVO> list = customerService.getCustomerSummaryByUser(reqVO);
        // 断言：直接返回空；如果继续查询，空的 IN 条件会导致 SQL 报错
        assertTrue(list.isEmpty());
    }

    private static CrmStatisticsCustomerReqVO buildDeptReqVO() {
        return new CrmStatisticsCustomerReqVO().setDeptId(10L).setTimes(new LocalDateTime[]{BEGIN_TIME, END_TIME});
    }

    private static void assertContractSummary(CrmStatisticsCustomerContractSummaryRespVO summary, String contractName,
                                              String totalPrice, String receivablePrice) {
        assertEquals(contractName, summary.getContractName());
        assertEquals(0, new BigDecimal(totalPrice).compareTo(summary.getTotalPrice()));
        assertEquals(0, new BigDecimal(receivablePrice).compareTo(summary.getReceivablePrice()));
    }

    private CrmCustomerDO insertCustomer(Long ownerUserId, LocalDateTime createTime) {
        CrmCustomerDO customer = new CrmCustomerDO().setName("芋道客户").setOwnerUserId(ownerUserId);
        customer.setCreator("200");
        customer.setCreateTime(createTime);
        customerMapper.insert(customer);
        return customer;
    }

    private CrmContractDO insertContract(Long customerId, Long ownerUserId, String name, String totalPrice,
                                         CrmAuditStatusEnum auditStatus) {
        CrmContractDO contract = new CrmContractDO().setName(name).setNo("HT").setCustomerId(customerId)
                .setOwnerUserId(ownerUserId).setOrderDate(BEGIN_TIME).setTotalPrice(new BigDecimal(totalPrice))
                .setAuditStatus(auditStatus.getStatus());
        contractMapper.insert(contract);
        return contract;
    }

    private CrmReceivableDO insertReceivable(CrmContractDO contract, String price, CrmAuditStatusEnum auditStatus) {
        CrmReceivableDO receivable = new CrmReceivableDO().setNo("HK").setContractId(contract.getId())
                .setCustomerId(contract.getCustomerId()).setOwnerUserId(contract.getOwnerUserId())
                .setReturnTime(BEGIN_TIME).setPrice(new BigDecimal(price)).setAuditStatus(auditStatus.getStatus());
        receivableMapper.insert(receivable);
        return receivable;
    }

}
