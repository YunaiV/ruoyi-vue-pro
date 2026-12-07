package cn.iocoder.yudao.module.crm.service.statistics;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.performance.CrmStatisticsPerformanceReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.performance.CrmStatisticsPerformanceRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.performance.CrmStatisticsPerformanceSummaryRespVO;
import cn.iocoder.yudao.module.crm.dal.mysql.statistics.CrmStatisticsPerformanceMapper;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmStatisticsPerformanceServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmStatisticsPerformanceServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmStatisticsPerformanceServiceImpl performanceService;

    @Mock
    private CrmStatisticsPerformanceMapper performanceMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @Test
    public void testGetContractCountPerformance() {
        // 准备参数：选中某个员工，统计 2024 年
        CrmStatisticsPerformanceReqVO reqVO = buildReqVO().setUserId(100L);
        // mock 方法（2024 年 1 月、2023 年 12 月、2023 年 1 月的数据）
        when(performanceMapper.selectContractCountPerformance(reqVO)).thenReturn(Arrays.asList(
                buildPerformance("202401", "5"), buildPerformance("202312", "3"), buildPerformance("202301", "2")));

        // 调用
        List<CrmStatisticsPerformanceRespVO> list = performanceService.getContractCountPerformance(reqVO);
        // 断言：查询范围向前多取一年，用来计算上月、去年同月
        assertEquals(2023, reqVO.getTimes()[0].getYear());
        assertEquals(Collections.singletonList(100L), reqVO.getUserIds());
        // 断言：固定返回 12 个月；1 月的上月是去年 12 月
        assertEquals(12, list.size());
        assertEquals("202401", list.get(0).getTime());
        assertEquals(0, new BigDecimal("5").compareTo(list.get(0).getCurrentMonthCount()));
        assertEquals(0, new BigDecimal("3").compareTo(list.get(0).getLastMonthCount()));
        assertEquals(0, new BigDecimal("2").compareTo(list.get(0).getLastYearCount()));
        // 断言：2 月没有数据时补 0，上月是 1 月
        assertEquals("202402", list.get(1).getTime());
        assertEquals(0, BigDecimal.ZERO.compareTo(list.get(1).getCurrentMonthCount()));
        assertEquals(0, new BigDecimal("5").compareTo(list.get(1).getLastMonthCount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(list.get(1).getLastYearCount()));
    }

    @Test
    public void testGetContractSummary() {
        // 准备参数
        CrmStatisticsPerformanceReqVO reqVO = buildReqVO().setUserId(100L);
        // mock 方法（只有 3 月有数据）
        CrmStatisticsPerformanceSummaryRespVO march = new CrmStatisticsPerformanceSummaryRespVO().setTime("202403")
                .setContractCount(2).setContractPrice(new BigDecimal("1000"))
                .setReceivablePrice(new BigDecimal("400")).setUnreceivedPrice(new BigDecimal("600"));
        when(performanceMapper.selectContractSummary(reqVO)).thenReturn(Collections.singletonList(march));

        // 调用
        List<CrmStatisticsPerformanceSummaryRespVO> list = performanceService.getContractSummary(reqVO);
        // 断言：固定返回 12 个月，有数据的月份原样返回，没有数据的月份补 0
        assertEquals(12, list.size());
        assertSame(march, list.get(2));
        assertEquals("202401", list.get(0).getTime());
        assertEquals(0, list.get(0).getContractCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(list.get(0).getUnreceivedPrice()));
    }

    @Test
    public void testGetContractPricePerformance_noUser() {
        // 准备参数：部门下没有员工
        CrmStatisticsPerformanceReqVO reqVO = buildReqVO();

        // 调用
        List<CrmStatisticsPerformanceRespVO> list = performanceService.getContractPricePerformance(reqVO);
        // 断言：直接返回空，不查询
        assertTrue(list.isEmpty());
        verifyNoInteractions(performanceMapper);
    }

    private static CrmStatisticsPerformanceReqVO buildReqVO() {
        return new CrmStatisticsPerformanceReqVO().setDeptId(10L).setTimes(new LocalDateTime[]{
                LocalDateTime.of(2024, 1, 1, 0, 0, 0), LocalDateTime.of(2024, 12, 31, 23, 59, 59)});
    }

    private static CrmStatisticsPerformanceRespVO buildPerformance(String time, String count) {
        return new CrmStatisticsPerformanceRespVO().setTime(time).setCurrentMonthCount(new BigDecimal(count));
    }

}
