package cn.iocoder.yudao.module.crm.service.statistics;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.funnel.CrmStatisticFunnelSummaryRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.funnel.CrmStatisticsFunnelReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.business.CrmBusinessDO;
import cn.iocoder.yudao.module.crm.dal.mysql.statistics.CrmStatisticsFunnelMapper;
import cn.iocoder.yudao.module.crm.enums.business.CrmBusinessEndStatusEnum;
import cn.iocoder.yudao.module.crm.service.business.CrmBusinessService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmStatisticsFunnelServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmStatisticsFunnelServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmStatisticsFunnelServiceImpl funnelService;

    @Mock
    private CrmStatisticsFunnelMapper funnelMapper;
    @Mock
    private CrmBusinessService businessService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @Test
    public void testGetFunnelSummary() {
        // 准备参数：选中某个员工
        CrmStatisticsFunnelReqVO reqVO = buildReqVO().setUserId(100L);
        // mock 方法（客户数、商机数、赢单数）
        when(funnelMapper.selectCustomerCountByDate(reqVO)).thenReturn(10L);
        when(funnelMapper.selectBusinessCountByDateAndEndStatus(reqVO, null)).thenReturn(6L);
        when(funnelMapper.selectBusinessCountByDateAndEndStatus(reqVO, CrmBusinessEndStatusEnum.WIN.getStatus())).thenReturn(2L);

        // 调用
        CrmStatisticFunnelSummaryRespVO summary = funnelService.getFunnelSummary(reqVO);
        // 断言：商机数不限结束状态，赢单数只统计赢单
        assertEquals(Collections.singletonList(100L), reqVO.getUserIds());
        assertEquals(10L, summary.getCustomerCount());
        assertEquals(6L, summary.getBusinessCount());
        assertEquals(2L, summary.getBusinessWinCount());
    }

    @Test
    public void testGetFunnelSummary_noUser() {
        // 准备参数：部门下没有员工
        CrmStatisticsFunnelReqVO reqVO = buildReqVO();

        // 调用
        CrmStatisticFunnelSummaryRespVO summary = funnelService.getFunnelSummary(reqVO);
        // 断言：直接返回空，不查询
        assertNull(summary);
        verifyNoInteractions(funnelMapper);
    }

    @Test
    public void testGetBusinessPageByDate() {
        // 准备参数：选中某个员工
        CrmStatisticsFunnelReqVO reqVO = buildReqVO().setUserId(100L);
        // mock 方法（商机分页）
        PageResult<CrmBusinessDO> pageResult = new PageResult<>(Collections.singletonList(new CrmBusinessDO().setId(1L)), 1L);
        when(businessService.getBusinessPageByDate(reqVO)).thenReturn(pageResult);

        // 调用
        PageResult<CrmBusinessDO> result = funnelService.getBusinessPageByDate(reqVO);
        // 断言：先确定员工范围，再查询商机
        assertSame(pageResult, result);
        assertEquals(Collections.singletonList(100L), reqVO.getUserIds());
    }

    @Test
    public void testGetBusinessPageByDate_noUser() {
        // 准备参数：部门下没有员工
        CrmStatisticsFunnelReqVO reqVO = buildReqVO();

        // 调用
        PageResult<CrmBusinessDO> result = funnelService.getBusinessPageByDate(reqVO);
        // 断言：直接返回空分页，不查询
        assertEquals(0, result.getTotal());
        verifyNoInteractions(businessService);
    }

    private static CrmStatisticsFunnelReqVO buildReqVO() {
        return new CrmStatisticsFunnelReqVO().setDeptId(10L).setTimes(new LocalDateTime[]{
                LocalDateTime.of(2024, 1, 1, 0, 0, 0), LocalDateTime.of(2024, 12, 31, 23, 59, 59)});
    }

}
