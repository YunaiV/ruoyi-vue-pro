package cn.iocoder.yudao.module.crm.service.statistics;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.performance.CrmStatisticsPerformanceTargetActualRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.performance.CrmStatisticsPerformanceTargetReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.performance.CrmStatisticsPerformanceTargetRespVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.performance.CrmPerformanceConfigDO;
import cn.iocoder.yudao.module.crm.dal.mysql.statistics.CrmStatisticsPerformanceTargetMapper;
import cn.iocoder.yudao.module.crm.enums.performance.CrmPerformanceConfigBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.performance.CrmPerformanceConfigObjectTypeEnum;
import cn.iocoder.yudao.module.crm.service.performance.CrmPerformanceConfigService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmStatisticsPerformanceTargetServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmStatisticsPerformanceTargetServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmStatisticsPerformanceTargetServiceImpl performanceTargetService;

    @Mock
    private CrmStatisticsPerformanceTargetMapper performanceTargetMapper;
    @Mock
    private CrmPerformanceConfigService performanceConfigService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @Test
    public void testGetPerformanceTargetSummary_user() {
        // 准备参数：选中某个员工，统计合同金额
        CrmStatisticsPerformanceTargetReqVO reqVO = new CrmStatisticsPerformanceTargetReqVO().setDeptId(10L).setUserId(100L)
                .setYear(2024).setBizType(CrmPerformanceConfigBizTypeEnum.CRM_CONTRACT.getBizType());
        // mock 方法（员工的目标：1 月 1000，其它月份没有设置）
        when(performanceConfigService.getPerformanceConfig(100L, CrmPerformanceConfigObjectTypeEnum.USER.getObjectType(),
                2024, CrmPerformanceConfigBizTypeEnum.CRM_CONTRACT.getBizType()))
                .thenReturn(new CrmPerformanceConfigDO().setJanuaryTargetPrice(new BigDecimal("1000")));
        // mock 方法（实际完成：1 月 500，3 月 70）
        when(performanceTargetMapper.selectContractActualByMonth(reqVO)).thenReturn(Arrays.asList(
                new CrmStatisticsPerformanceTargetActualRespVO().setMonth(1).setCurrentPrice(new BigDecimal("500")),
                new CrmStatisticsPerformanceTargetActualRespVO().setMonth(3).setCurrentPrice(new BigDecimal("70"))));

        // 调用
        List<CrmStatisticsPerformanceTargetRespVO> list = performanceTargetService.getPerformanceTargetSummary(reqVO);
        // 断言：固定返回 12 个月
        assertEquals(12, list.size());
        assertEquals(Collections.singletonList(100L), reqVO.getUserIds());
        // 断言：1 月完成率 = 500 / 1000 = 50%
        assertEquals(1, list.get(0).getMonth());
        assertEquals(0, new BigDecimal("1000").compareTo(list.get(0).getTargetPrice()));
        assertEquals(0, new BigDecimal("500").compareTo(list.get(0).getCurrentPrice()));
        assertEquals(0, new BigDecimal("50").compareTo(list.get(0).getCompletionRate()));
        // 断言：3 月有完成金额，但没有目标，完成率为 0
        assertEquals(0, BigDecimal.ZERO.compareTo(list.get(2).getTargetPrice()));
        assertEquals(0, new BigDecimal("70").compareTo(list.get(2).getCurrentPrice()));
        assertEquals(0, BigDecimal.ZERO.compareTo(list.get(2).getCompletionRate()));
        // 断言：没有统计回款金额
        verify(performanceTargetMapper, never()).selectReceivableActualByMonth(any());
    }

    @Test
    public void testGetPerformanceTargetSummary_dept() {
        // 准备参数：选中某个部门，统计回款金额
        CrmStatisticsPerformanceTargetReqVO reqVO = new CrmStatisticsPerformanceTargetReqVO().setDeptId(10L)
                .setYear(2024).setBizType(CrmPerformanceConfigBizTypeEnum.CRM_RECEIVABLE.getBizType());
        // mock 方法（部门有一个子部门；部门下的员工）
        when(deptApi.getChildDeptList(10L)).thenReturn(Collections.singletonList(new DeptRespDTO().setId(11L)));
        when(adminUserApi.getUserListByDeptIds(Arrays.asList(11L, 10L))).thenReturn(Arrays.asList(
                new AdminUserRespDTO().setId(100L), new AdminUserRespDTO().setId(101L)));
        // mock 方法（部门、子部门的目标：1 月分别是 100、200）
        when(performanceConfigService.getPerformanceConfigList(Arrays.asList(11L, 10L),
                CrmPerformanceConfigObjectTypeEnum.DEPT.getObjectType(), 2024,
                CrmPerformanceConfigBizTypeEnum.CRM_RECEIVABLE.getBizType())).thenReturn(Arrays.asList(
                new CrmPerformanceConfigDO().setJanuaryTargetPrice(new BigDecimal("100")),
                new CrmPerformanceConfigDO().setJanuaryTargetPrice(new BigDecimal("200"))));
        // mock 方法（实际完成：1 月 150）
        when(performanceTargetMapper.selectReceivableActualByMonth(reqVO)).thenReturn(Collections.singletonList(
                new CrmStatisticsPerformanceTargetActualRespVO().setMonth(1).setCurrentPrice(new BigDecimal("150"))));

        // 调用
        List<CrmStatisticsPerformanceTargetRespVO> list = performanceTargetService.getPerformanceTargetSummary(reqVO);
        // 断言：按部门（包括子部门）下的员工统计
        assertEquals(Arrays.asList(100L, 101L), reqVO.getUserIds());
        // 断言：目标是部门、子部门之和，1 月完成率 = 150 / 300 = 50%
        assertEquals(0, new BigDecimal("300").compareTo(list.get(0).getTargetPrice()));
        assertEquals(0, new BigDecimal("50").compareTo(list.get(0).getCompletionRate()));
        // 断言：没有统计合同金额
        verify(performanceTargetMapper, never()).selectContractActualByMonth(any());
    }

    @Test
    public void testGetPerformanceTargetSummary_noUser() {
        // 准备参数：部门下没有员工
        CrmStatisticsPerformanceTargetReqVO reqVO = new CrmStatisticsPerformanceTargetReqVO().setDeptId(10L)
                .setYear(2024).setBizType(CrmPerformanceConfigBizTypeEnum.CRM_CONTRACT.getBizType());

        // 调用
        List<CrmStatisticsPerformanceTargetRespVO> list = performanceTargetService.getPerformanceTargetSummary(reqVO);
        // 断言：直接返回空，不查询目标和实际完成
        assertTrue(list.isEmpty());
        verifyNoInteractions(performanceConfigService, performanceTargetMapper);
    }

}
