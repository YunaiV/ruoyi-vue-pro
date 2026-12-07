package cn.iocoder.yudao.module.crm.service.statistics;

import cn.iocoder.yudao.framework.common.enums.DateIntervalEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.customer.CrmStatisticsCustomerReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.customer.CrmStatisticsCustomerSummaryByDateRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.customer.CrmStatisticsCustomerSummaryByUserRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.customer.CrmStatisticsPoolSummaryByUserRespVO;
import cn.iocoder.yudao.module.crm.dal.mysql.statistics.CrmStatisticsCustomerMapper;
import cn.iocoder.yudao.module.crm.service.permission.CrmOwnerRecordService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmStatisticsCustomerServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmStatisticsCustomerServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmStatisticsCustomerServiceImpl customerService;

    @Mock
    private CrmStatisticsCustomerMapper customerMapper;
    @Mock
    private CrmOwnerRecordService ownerRecordService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @Test
    public void testGetCustomerSummaryByDate() {
        // 准备参数：选中某个员工，按天统计 2 天
        CrmStatisticsCustomerReqVO reqVO = new CrmStatisticsCustomerReqVO().setDeptId(10L).setUserId(100L)
                .setInterval(DateIntervalEnum.DAY.getInterval()).setTimes(new LocalDateTime[]{
                        LocalDateTime.of(2024, 1, 1, 0, 0, 0), LocalDateTime.of(2024, 1, 2, 23, 59, 59)});
        // mock 方法（新建客户数：1 号 2 个、2 号 3 个；成交客户数：2 号 1 个）
        when(customerMapper.selectCustomerCreateCountGroupByDate(reqVO)).thenReturn(Arrays.asList(
                new CrmStatisticsCustomerSummaryByDateRespVO().setTime("2024-01-01").setCustomerCreateCount(2),
                new CrmStatisticsCustomerSummaryByDateRespVO().setTime("2024-01-02").setCustomerCreateCount(3)));
        when(customerMapper.selectCustomerDealCountGroupByDate(reqVO)).thenReturn(Collections.singletonList(
                new CrmStatisticsCustomerSummaryByDateRespVO().setTime("2024-01-02").setCustomerDealCount(1)));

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
        // 准备参数：选中某个部门
        CrmStatisticsCustomerReqVO reqVO = buildDeptReqVO();
        // mock 方法（部门下的两个员工）
        AdminUserRespDTO user100 = new AdminUserRespDTO().setId(100L).setNickname("芋道");
        AdminUserRespDTO user101 = new AdminUserRespDTO().setId(101L).setNickname("源码");
        when(adminUserApi.getUserListByDeptIds(Collections.singletonList(10L))).thenReturn(Arrays.asList(user100, user101));
        // mock 方法（员工 100 新建 2 个、成交 1 个客户；员工 101 合同 500、回款 300）
        CrmStatisticsCustomerSummaryByUserRespVO createCount = new CrmStatisticsCustomerSummaryByUserRespVO().setCustomerCreateCount(2);
        createCount.setOwnerUserId(100L);
        CrmStatisticsCustomerSummaryByUserRespVO dealCount = new CrmStatisticsCustomerSummaryByUserRespVO().setCustomerDealCount(1);
        dealCount.setOwnerUserId(100L);
        CrmStatisticsCustomerSummaryByUserRespVO contractPrice = new CrmStatisticsCustomerSummaryByUserRespVO()
                .setContractPrice(new BigDecimal("500"));
        contractPrice.setOwnerUserId(101L);
        CrmStatisticsCustomerSummaryByUserRespVO receivablePrice = new CrmStatisticsCustomerSummaryByUserRespVO()
                .setReceivablePrice(new BigDecimal("300"));
        receivablePrice.setOwnerUserId(101L);
        when(customerMapper.selectCustomerCreateCountGroupByUser(reqVO)).thenReturn(Collections.singletonList(createCount));
        when(customerMapper.selectCustomerDealCountGroupByUser(reqVO)).thenReturn(Collections.singletonList(dealCount));
        when(customerMapper.selectContractPriceGroupByUser(reqVO)).thenReturn(Collections.singletonList(contractPrice));
        when(customerMapper.selectReceivablePriceGroupByUser(reqVO)).thenReturn(Collections.singletonList(receivablePrice));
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
        // 断言：直接返回空，不查询
        assertTrue(list.isEmpty());
        verifyNoInteractions(customerMapper);
    }

    private static CrmStatisticsCustomerReqVO buildDeptReqVO() {
        return new CrmStatisticsCustomerReqVO().setDeptId(10L).setTimes(new LocalDateTime[]{
                LocalDateTime.of(2024, 1, 1, 0, 0, 0), LocalDateTime.of(2024, 12, 31, 23, 59, 59)});
    }

}
